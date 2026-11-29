"""Reusable VAD candidates for the SF-307 selection spike.

Everything here runs on 16 kHz mono float audio and is deliberately small:
the Android port has to stay in Kotlin, so no torch/scipy/webrtcvad at runtime.
Only the offline evaluation uses these Python reference implementations.
"""
from __future__ import annotations

import math
import wave
from dataclasses import dataclass

import numpy as np


def load_wav(path: str) -> tuple[int, np.ndarray]:
    with wave.open(path, "rb") as w:
        sr, ch, width, n = w.getframerate(), w.getnchannels(), w.getsampwidth(), w.getnframes()
        raw = w.readframes(n)
    if width != 2:
        raise ValueError(f"expected 16-bit PCM, got {width * 8}-bit: {path}")
    x = np.frombuffer(raw, dtype=np.int16).astype(np.float32) / 32768.0
    if ch > 1:
        x = x.reshape(-1, ch).mean(axis=1)
    return sr, x


def write_wav(path: str, sr: int, x: np.ndarray) -> None:
    pcm = np.clip(x, -1.0, 1.0)
    pcm = (pcm * 32767.0).astype(np.int16)
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(pcm.tobytes())


def frame_rms(x: np.ndarray, frame: int, hop: int | None = None) -> np.ndarray:
    hop = hop or frame
    n = max(0, 1 + (len(x) - frame) // hop)
    if n <= 0:
        return np.zeros(0, dtype=np.float32)
    idx = np.arange(frame)[None, :] + hop * np.arange(n)[:, None]
    frames = x[idx]
    return np.sqrt((frames * frames).mean(axis=1) + 1e-12).astype(np.float32)


@dataclass
class DetectorResult:
    name: str
    hop_ms: int
    probs: np.ndarray  # speech score per hop, 0..1
    speech: np.ndarray  # boolean decision per hop


def adaptive_energy_threshold(energies: np.ndarray) -> float:
    """Kotlin parity: quietest 5% * 3, clamped to [0.005, 0.012]."""
    if len(energies) == 0:
        return 0.012
    s = np.sort(energies)
    idx = min(len(s) - 1, max(0, int(len(s) * 0.05)))
    return float(np.clip(s[idx] * 3.0, 0.005, 0.012))


def run_energy(x: np.ndarray, sr: int, frame_ms: int = 100, threshold: float | None = None) -> DetectorResult:
    frame = max(400, sr * frame_ms // 1000)
    energies = frame_rms(x, frame)
    gate = adaptive_energy_threshold(energies) if threshold is None else threshold
    return DetectorResult("energy", frame_ms, energies, energies > gate)


def run_webrtc(x: np.ndarray, sr: int, mode: int = 2, frame_ms: int = 30) -> DetectorResult:
    import webrtcvad

    vad = webrtcvad.Vad(mode)
    frame = sr * frame_ms // 1000
    n = len(x) // frame
    probs = np.zeros(n, dtype=np.float32)
    for i in range(n):
        chunk = np.clip(x[i * frame:(i + 1) * frame], -1, 1)
        pcm = (chunk * 32767.0).astype(np.int16).tobytes()
        probs[i] = 1.0 if vad.is_speech(pcm, sr) else 0.0
    return DetectorResult(f"webrtc-m{mode}", frame_ms, probs, probs > 0.5)


class SileroOnnx:
    """Silero VAD v5 (16 kHz, 512-sample windows + 64-sample context)."""

    def __init__(self, model_path: str):
        import onnxruntime as ort

        opts = ort.SessionOptions()
        opts.intra_op_num_threads = 1
        opts.inter_op_num_threads = 1
        self.sess = ort.InferenceSession(model_path, sess_options=opts, providers=["CPUExecutionProvider"])
        self.state = np.zeros((2, 1, 128), dtype=np.float32)
        self.context = np.zeros((1, 64), dtype=np.float32)
        self.sr = np.array(16000, dtype=np.int64)

    def reset(self) -> None:
        self.state = np.zeros((2, 1, 128), dtype=np.float32)
        self.context = np.zeros((1, 64), dtype=np.float32)

    def probs(self, x: np.ndarray, win: int = 512) -> np.ndarray:
        n = len(x) // win
        out = np.zeros(n, dtype=np.float32)
        for i in range(n):
            chunk = x[i * win:(i + 1) * win].astype(np.float32)[None, :]
            inp = np.concatenate([self.context, chunk], axis=1)
            p, self.state = self.sess.run(None, {"input": inp, "state": self.state, "sr": self.sr})
            out[i] = float(p.reshape(-1)[0])
            self.context = inp[:, -64:]
        return out


def run_silero(x: np.ndarray, sr: int, model_path: str, onset: float = 0.5, release: float = 0.35,
               release_frames: int = 8) -> DetectorResult:
    assert sr == 16000
    p = SileroOnnx(model_path).probs(x)
    decision = np.zeros(len(p), dtype=bool)
    active = False
    quiet = 0
    for i, v in enumerate(p):
        if not active:
            if v >= onset:
                active = True
                quiet = 0
                decision[i] = True
        else:
            if v < release:
                quiet += 1
            else:
                quiet = 0
            decision[i] = quiet < release_frames
            if quiet >= release_frames:
                active = False
    return DetectorResult("silero", 32, p, decision)


def spectral_features(x: np.ndarray, sr: int, win_ms: int = 32, hop_ms: int = 16) -> dict[str, np.ndarray]:
    """Cheap features a Kotlin FFT port could compute without a model.

    flatness  -- geometric/arithmetic mean of the power spectrum (music vs voice)
    flux      -- positive magnitude change, normalised by magnitude (non-stationarity)
    band      -- 300-3400 Hz energy share (telephone voice band)
    harmonic  -- normalised autocorrelation peak in the 80-400 Hz pitch range
    """
    win = sr * win_ms // 1000
    hop = sr * hop_ms // 1000
    n = max(0, 1 + (len(x) - win) // hop)
    window = np.hanning(win).astype(np.float32)
    freqs = np.fft.rfftfreq(win, 1.0 / sr)
    band_mask = (freqs >= 300) & (freqs <= 3400)
    flat = np.zeros(n, dtype=np.float32)
    flux = np.zeros(n, dtype=np.float32)
    band = np.zeros(n, dtype=np.float32)
    harmonic = np.zeros(n, dtype=np.float32)
    energy = np.zeros(n, dtype=np.float32)
    prev = None
    for i in range(n):
        f = x[i * hop:i * hop + win] * window
        spec = np.abs(np.fft.rfft(f)) + 1e-8
        power = spec * spec
        flat[i] = math.exp(float(np.mean(np.log(power)))) / float(np.mean(power))
        band[i] = float(power[band_mask].sum() / (power.sum() + 1e-12))
        if prev is not None:
            flux[i] = float(np.maximum(spec - prev, 0).sum() / (spec.sum() + 1e-12))
        prev = spec
        # autocorrelation of the 20 ms centre, normalised by zero-lag energy
        seg = f[: min(len(f), sr // 50)]
        ac = np.correlate(seg, seg, mode="full")[len(seg) - 1:]
        lo, hi = sr // 400, sr // 80
        if ac[0] > 1e-9 and hi < len(ac):
            harmonic[i] = float(np.max(ac[lo:hi]) / ac[0])
        energy[i] = float(np.sqrt(np.mean(seg * seg)))
    return {"flatness": flat, "flux": flux, "band": band, "harmonic": harmonic, "energy": energy}


def run_spectral(x: np.ndarray, sr: int, gate: float = 0.0) -> DetectorResult:
    """Heuristic voice-vs-music score; coefficients are fitted by `fit_spectral`.

    Until fitted, `gate` is applied to a hand-set combination that favours
    non-stationary voice-band energy with harmonic structure.
    """
    f = spectral_features(x, sr)
    z = (f["flux"] - 0.10) * 4.0 + (f["band"] - 0.55) * 2.0 + (f["harmonic"] - 0.30) * 2.0 - (f["flatness"] - 0.30) * 2.0
    probs = 1.0 / (1.0 + np.exp(-z))
    energy_gate = f["energy"] > np.clip(np.percentile(f["energy"], 5) * 3.0, 0.002, 0.012)
    speech = (probs > 0.5) & energy_gate
    return DetectorResult("spectral", 16, probs, speech)


def run_silero_at(x: np.ndarray, sr: int, model_path: str, hop_ms: int = 100,
                  onset: float = 0.5, release: float = 0.35,
                  release_frames: int = 8) -> tuple[np.ndarray, np.ndarray]:
    """Silero decisions resampled to an arbitrary 100 ms grid, plus raw probs."""
    r = run_silero(x, sr, model_path, onset=onset, release=release, release_frames=release_frames)
    total_ms = len(x) / sr * 1000
    n = int(math.floor(total_ms / hop_ms))
    out = np.zeros(n, dtype=bool)
    for i in range(n):
        a = int(i * hop_ms / r.hop_ms)
        b = min(len(r.speech), max(a + 1, int((i + 1) * hop_ms / r.hop_ms)))
        out[i] = r.speech[a:b].mean() > 0.5
    return out, r.probs


def run_hybrid(x: np.ndarray, sr: int, model_path: str, onset: float = 0.5) -> DetectorResult:
    """Energy gate AND Silero speech.

    Music keeps the energy gate open but Silero closes it; clean dialogue keeps
    the energy VAD's sharper boundaries because it is still the outer gate.
    """
    e = run_energy(x, sr)
    sil, _ = run_silero_at(x, sr, model_path, hop_ms=e.hop_ms, onset=onset)
    n = min(len(e.speech), len(sil))
    speech = e.speech[:n] & sil[:n]
    probs = np.where(speech, 1.0, 0.0).astype(np.float32)
    return DetectorResult("hybrid", e.hop_ms, probs, speech)


def mask_from_segments(segments: list[tuple[float, float]], hop_ms: int, total_ms: float) -> np.ndarray:
    n = int(math.ceil(total_ms / hop_ms))
    m = np.zeros(n, dtype=np.float32)
    for s, e in segments:
        a = max(0, int(s // hop_ms))
        b = min(n, int(math.ceil(e / hop_ms)))
        m[a:b] = 1.0
    return m


def segments_from_mask(mask: np.ndarray, hop_ms: int, min_speech_ms: int = 250,
                       min_silence_ms: int = 500) -> list[tuple[float, float]]:
    segs: list[tuple[float, float]] = []
    start = None
    silence = 0
    last = None
    for i, v in enumerate(mask):
        if v:
            if start is None:
                start = i
            last = i
            silence = 0
        elif start is not None:
            silence += 1
            if silence * hop_ms >= min_silence_ms:
                segs.append((start * hop_ms, (last + 1) * hop_ms))
                start = None
                silence = 0
    if start is not None:
        segs.append((start * hop_ms, (last + 1) * hop_ms))
    return [(s, e) for s, e in segs if e - s >= min_speech_ms]


def resample_to(mask: np.ndarray, src_hop_ms: int, dst_hop_ms: int, total_ms: float) -> np.ndarray:
    """Nearest-neighbour resampling of a per-frame decision mask."""
    n = int(math.ceil(total_ms / dst_hop_ms))
    t = (np.arange(n) * dst_hop_ms + dst_hop_ms / 2) / src_hop_ms
    idx = np.clip(t.astype(int), 0, len(mask) - 1)
    return mask[idx].astype(np.float32)


def frame_metrics(ref: np.ndarray, pred: np.ndarray) -> dict[str, float]:
    n = min(len(ref), len(pred))
    ref = ref[:n] > 0.5
    pred = pred[:n] > 0.5
    tp = float(np.sum(ref & pred))
    fp = float(np.sum(~ref & pred))
    fn = float(np.sum(ref & ~pred))
    tn = float(np.sum(~ref & ~pred))
    recall = tp / (tp + fn) if tp + fn else 1.0
    precision = tp / (tp + fp) if tp + fp else 1.0
    f1 = 2 * precision * recall / (precision + recall) if precision + recall else 0.0
    return {
        "recall": recall,
        "precision": precision,
        "f1": f1,
        "false_alarm": fp / (fp + tn) if fp + tn else 0.0,
        "missing": fn / (tp + fn) if tp + fn else 0.0,
    }