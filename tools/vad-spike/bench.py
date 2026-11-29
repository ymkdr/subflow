"""SF-307 spike: compare energy / WebRTC / Silero / spectral VAD on real clips.

References:
  ja60  -- faster-whisper word timestamps on the clean clip (independent of VAD)
  game  -- manual labels for the two voice lines, verified with SenseVoice
Mixtures: ja60 speech + game BGM at 0 / -5 / -10 dB SNR, labels = clean reference.
"""
import sys, os, json, math, time
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import vadlib

SAMPLES = r'D:\字幕生成\.tmp-videos'
OUT = r'D:\字幕生成\.tmp-spike'
MODEL = os.path.join(OUT, 'silero_vad.onnx')
HOP = 100

def whisper_mask(name, total_ms, min_prob=0.2, gap_s=0.40, pad_s=0.10):
    with open(os.path.join(OUT, f'ref_{name}.json'), encoding='utf-8') as f:
        data = json.load(f)
    intervals = []
    for seg in data['segments']:
        for w in seg['words']:
            if w.get('prob', 1.0) >= min_prob and w['end'] > w['start']:
                intervals.append((w['start'], w['end']))
    intervals.sort()
    merged = []
    for s, e in intervals:
        if merged and s - merged[-1][1] <= gap_s:
            merged[-1] = (merged[-1][0], max(merged[-1][1], e))
        else:
            merged.append((s, e))
    merged = [(max(0.0, s - pad_s) * 1000, (e + pad_s) * 1000) for s, e in merged]
    return merged

def majority(mask, src_hop_ms, total_ms, dst_hop=100):
    n = int(math.floor(total_ms / dst_hop))
    out = np.zeros(n, dtype=np.float32)
    per = max(1, dst_hop // src_hop_ms)
    for i in range(n):
        a = int(i * dst_hop / src_hop_ms)
        b = min(len(mask), max(a + 1, int((i + 1) * dst_hop / src_hop_ms)))
        out[i] = 1.0 if mask[a:b].mean() > 0.5 else 0.0
    return out

def music_bed():
    sr, g = vadlib.load_wav(os.path.join(SAMPLES, 'game.wav'))
    # drop the two voice lines so the bed is music only
    keep = np.ones(len(g), dtype=bool)
    for s, e in [(7.5, 10.8), (28.8, 30.7)]:
        keep[int(s * sr):int(e * sr)] = False
    bed = g[keep]
    bed = np.tile(bed, int(np.ceil(61.0 * sr / len(bed))))[: 61 * sr]
    # 30 ms fades where the source was cut/tiled
    return sr, bed

def mix(clean, bed, snr_db):
    with open(os.path.join(OUT, 'ref_ja60.json'), encoding='utf-8') as f:
        d = json.load(f)
    mask = np.zeros(len(clean), dtype=bool)
    for seg in d['segments']:
        for w in seg['words']:
            if w.get('prob', 1) >= 0.2:
                mask[int(w['start'] * 16000):int(w['end'] * 16000)] = True
    sp = float(np.mean(clean[mask] ** 2))
    mp = float(np.mean(bed ** 2))
    gain = math.sqrt(sp / mp / (10 ** (snr_db / 10.0)))
    bed = bed[: len(clean)]
    if len(bed) < len(clean):
        bed = np.pad(bed, (0, len(clean) - len(bed)))
    return np.clip(clean + bed * gain, -1, 1)

def split_long_cues(segs, x, sr, max_ms=10000, min_part_ms=900):
    """Mirror of VadSegmenter: no cue longer than 10 s; split at the quietest frame."""
    out = []
    step = sr // 10
    for s, e in segs:
        stack = [(s, e)]
        while stack:
            s, e = stack.pop()
            if e - s <= max_ms:
                out.append((s, e))
                continue
            a = int((s + min_part_ms) * sr / 1000)
            b = int((e - min_part_ms) * sr / 1000)
            if b <= a:
                out.append((s, e))
                continue
            best = None
            best_v = 1e9
            for p in range(a, b - step, step):
                v = float(np.sqrt(np.mean(x[p:p + step] ** 2)))
                if v < best_v:
                    best_v, best = v, p + step // 2
            cut = best * 1000.0 / sr
            stack.append((cut, e))
            stack.append((s, cut))
    return sorted(out)


def segment_quality(ref_intervals, segs):
    """How usable the segments are as subtitle cues.

    A cue that contains several reference utterances is the 'drift / speaker
    mixing' failure: one subtitle stays on screen through a whole exchange.
    A cue that contains none is a false alarm. Onset error is only meaningful
    for cues that start at the utterance they cover.
    """
    merged = 0
    matched = 0
    missing = 0
    onset_errs = []
    inflations = []
    for rs, re in ref_intervals:
        mid = (rs + re) / 2
        owner = None
        for i, (ps, pe) in enumerate(segs):
            if ps <= mid < pe:
                owner = i
                break
        if owner is None:
            missing += 1
            continue
        matched += 1
        ps, pe = segs[owner]
        onset_errs.append(ps - rs)
        inflations.append((pe - ps) / max(1.0, re - rs))
    owners = [0] * len(segs)
    for rs, re in ref_intervals:
        mid = (rs + re) / 2
        for i, (ps, pe) in enumerate(segs):
            if ps <= mid < pe:
                owners[i] += 1
    merged = sum(max(0, c - 1) for c in owners)
    spurious = sum(1 for c in owners if c == 0)
    return {
        'merged_utterances': merged,
        'merge_rate': round(merged / max(1, len(ref_intervals)), 3),
        'missing': missing,
        'spurious_cues': spurious,
        'onset_err_median_ms': round(float(np.median(onset_errs)), 0) if onset_errs else None,
        'onset_err_abs_p90_ms': round(float(np.percentile(np.abs(onset_errs), 90)), 0) if onset_errs else None,
        'duration_inflation_median': round(float(np.median(inflations)), 2) if inflations else None,
    }


def eval_one(name, x, sr, ref_intervals, detectors):
    total_ms = len(x) / sr * 1000
    ref = vadlib.mask_from_segments(ref_intervals, HOP, total_ms)
    rows = []
    for label, run in detectors:
        t0 = time.time()
        r = run(x, sr)
        pred = majority(r.speech.astype(np.float32), r.hop_ms, total_ms)
        m = vadlib.frame_metrics(ref, pred)
        segs = vadlib.segments_from_mask(pred, HOP, min_speech_ms=250, min_silence_ms=500)
        segs = split_long_cues(segs, x, sr)
        q = segment_quality(ref_intervals, segs)
        rows.append({
            'detector': label, 'recall': round(m['recall'], 3), 'precision': round(m['precision'], 3),
            'f1': round(m['f1'], 3), 'false_alarm': round(m['false_alarm'], 3),
            'segments': len(segs), 'speech_s': round(sum(e - s for s, e in segs) / 1000, 1),
            'median_cue_s': round(float(np.median([(e - s) / 1000 for s, e in segs])), 2) if segs else 0,
            'runtime_s': round(time.time() - t0, 2), **q,
        })
        print(f"  {label:11s} R={m['recall']:.3f} P={m['precision']:.3f} F1={m['f1']:.3f} "
              f"segs={len(segs):3d} speech={rows[-1]['speech_s']:5.1f}s merge={q['merge_rate']:.2f} "
              f"miss={q['missing']} spurious={q['spurious_cues']} onset={q['onset_err_median_ms']}ms "
              f"p90={q['onset_err_abs_p90_ms']}ms infl={q['duration_inflation_median']}x t={rows[-1]['runtime_s']}s")
    return {'clip': name, 'reference_intervals': ref_intervals, 'results': rows}

def main():
    sr, ja = vadlib.load_wav(os.path.join(SAMPLES, 'ja60.wav'))
    sr, game = vadlib.load_wav(os.path.join(SAMPLES, 'game.wav'))
    total_ja = len(ja) / sr * 1000
    total_game = len(game) / sr * 1000
    ja_ref = whisper_mask('ja60', total_ja)
    game_ref = [(7750, 10150), (29050, 30450)]
    print('ja60 reference utterances:', len(ja_ref), 'speech', round(sum(e-s for s,e in ja_ref),1), 's')
    print('game reference: manual, 2 utterances', round(sum(e-s for s,e in game_ref)/1000,1), 's')

    def dets():
        return [
            ('energy', lambda x, sr: vadlib.run_energy(x, sr)),
            ('webrtc-m2', lambda x, sr: vadlib.run_webrtc(x, sr, 2)),
            ('webrtc-m3', lambda x, sr: vadlib.run_webrtc(x, sr, 3)),
            ('silero', lambda x, sr: vadlib.run_silero(x, sr, MODEL)),
            ('spectral', lambda x, sr: vadlib.run_spectral(x, sr)),
            ('hybrid', lambda x, sr: vadlib.run_hybrid(x, sr, MODEL)),
        ]

    report = {'clips': [], 'mixtures': []}
    for name, x, ref in [('ja60-clean', ja, ja_ref), ('game-real', game, game_ref)]:
        print('=' * 90); print(name)
        report['clips'].append(eval_one(name, x, sr, ref, dets()))

    _, bed = music_bed()
    for snr in (0, -5, -10):
        name = f'ja60+bgm{snr:+d}dB'
        x = mix(ja, bed, snr)
        print('=' * 90); print(name, 'mix rms', round(float(np.sqrt(np.mean(x**2))), 4))
        report['mixtures'].append(eval_one(name, x, sr, ja_ref, dets()))
        vadlib.write_wav(os.path.join(OUT, f'mix_bgm{snr}.wav'), sr, x)

    with open(os.path.join(OUT, 'bench_results.json'), 'w', encoding='utf-8') as f:
        json.dump(report, f, ensure_ascii=False, indent=1)
    print('wrote', os.path.join(OUT, 'bench_results.json'))

if __name__ == '__main__':
    main()