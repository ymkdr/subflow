# VAD spike (SF-307)

Offline comparison used to choose the strong-background VAD. The app does not
run this code; it is the evidence behind `docs/25-VAD选型spike.md`.

## What it compares

- `energy` — the shipped adaptive energy VAD, ported 1:1 from Kotlin;
- `webrtc-m2` / `webrtc-m3` — py-webrtcvad, 30 ms frames;
- `silero` — Silero VAD v5 ONNX, 512-sample windows + 64-sample context;
- `spectral` — hand-built flux / flatness / voice-band / harmonicity score;
- `hybrid` — energy gate AND Silero (rejected, kept for the record).

## Data

- `D:\字幕生成\.tmp-videos\ja60.wav` — 60 s Japanese drama (not committed);
- `D:\字幕生成\.tmp-videos\game.wav` — 31 s game recording (the APK test asset is
  `android/app/src/androidTest/assets/game_bgm.wav`);
- `results/ref_ja60.json` — faster-whisper small word timestamps used as reference;
- `results/bench_results.json` — all metrics;
- `results/asr_game.json`, `results/asr_ja60.json` — SenseVoice outputs per cue.

## Run

```bash
pip install numpy onnxruntime webrtcvad-wheels faster-whisper sherpa-onnx
python tools/vad-spike/transcribe_ref.py   # writes ref_*.json
python tools/vad-spike/bench.py            # writes bench_results.json
python tools/vad-spike/asr_per_vad.py      # writes asr_*.json
```

Paths are absolute for this machine. Silero's ONNX file is fetched from
https://github.com/snakers4/silero-vad (MIT) into `.tmp-spike/silero_vad.onnx`.
