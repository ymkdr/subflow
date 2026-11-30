#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""SF-305 golden regression: 10 JSUT utterances with known transcripts."""

import argparse, io, json, os, sys, unicodedata
from pathlib import Path

import av
import numpy as np
import pyarrow.parquet as pq
import sherpa_onnx


def decode(raw: bytes) -> np.ndarray:
    container = av.open(io.BytesIO(raw))
    stream = container.streams.audio[0]
    resampler = av.AudioResampler(format='s16', layout='mono', rate=16000)
    chunks = []
    for frame in container.decode(stream):
        for out in resampler.resample(frame):
            chunks.append(out.to_ndarray().reshape(-1).astype(np.int16))
    return np.concatenate(chunks) if chunks else np.zeros(0, dtype=np.int16)


def normalize(text: str) -> str:
    text = unicodedata.normalize('NFKC', text)
    return ''.join(c for c in text if not c.isspace() and not unicodedata.category(c).startswith('P'))


def distance(a: str, b: str) -> int:
    if len(a) < len(b):
        a, b = b, a
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i] + [0] * len(b)
        for j, cb in enumerate(b, 1):
            cur[j] = min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb))
        prev = cur
    return prev[-1]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--parquet', default=r'D:\字幕生成\.tmp-eval\jsut-00000.parquet')
    parser.add_argument('--json', default=str(Path(__file__).with_name('jsut10.json')))
    parser.add_argument('--model', default=r'D:\字幕生成\.tmp-models\sensevoice')
    parser.add_argument('--max-cer', type=float, default=0.15)
    args = parser.parse_args()

    spec = json.loads(Path(args.json).read_text(encoding='utf-8'))
    wanted = {item['path']: item['text'] for item in spec['items']}
    table = pq.read_table(args.parquet)
    audio = {}
    for row in table.to_pylist():
        path = row['audio']['path']
        if path in wanted and path not in audio:
            audio[path] = decode(row['audio']['bytes'])
        if len(audio) == len(wanted):
            break
    missing = sorted(set(wanted) - set(audio))
    if missing:
        print('missing audio:', ', '.join(missing))
        return 2

    recognizer = sherpa_onnx.OfflineRecognizer.from_sense_voice(
        model=os.path.join(args.model, 'model.int8.onnx'),
        tokens=os.path.join(args.model, 'tokens.txt'),
        num_threads=2, use_itn=True, language='ja',
    )
    total_dist = total_len = 0
    for path in wanted:
        stream = recognizer.create_stream()
        stream.accept_waveform(16000, audio[path])
        recognizer.decode_stream(stream)
        ref = normalize(wanted[path])
        hyp = normalize(stream.result.text)
        dist = distance(ref, hyp)
        total_dist += dist
        total_len += len(ref)
        print(f'{path}  CER={dist / max(1, len(ref)):.3f}  ref={ref}  hyp={hyp}')
    cer = total_dist / max(1, total_len)
    print(f'OVERALL CER={cer:.3f} ({total_dist}/{total_len}) threshold={args.max_cer:.3f}')
    return 0 if cer <= args.max_cer else 1


if __name__ == '__main__':
    sys.exit(main())