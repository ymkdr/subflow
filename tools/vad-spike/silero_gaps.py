import sys, os, json, numpy as np
sys.path.insert(0, r'D:\字幕生成\tools\vad-spike')
import vadlib
SAMPLES=r'D:\字幕生成\.tmp-videos'; OUT=r'D:\字幕生成\.tmp-spike'; MODEL=os.path.join(OUT,'silero_vad.onnx')
sr,ja=vadlib.load_wav(os.path.join(SAMPLES,'ja60.wav')); total=len(ja)/sr*1000
r=vadlib.run_silero(ja,sr,MODEL)
m=vadlib.resample_to(r.speech.astype(np.float32), r.hop_ms, 10, total)
print('reference utterances (whisper, s):')
d=json.load(open(os.path.join(OUT,'ref_ja60.json'),encoding='utf-8'))
words=[(w['start'],w['end']) for s in d['segments'] for w in s['words'] if w.get('prob',1)>=0.2]
words.sort(); merged=[]
for s,e in words:
    if merged and s-merged[-1][1]<=0.4: merged[-1]=(merged[-1][0],max(merged[-1][1],e))
    else: merged.append((s,e))
print(' | '.join(f'{s:.2f}-{e:.2f}' for s,e in merged))
for gap in (300,400,500,600):
    segs=vadlib.segments_from_mask(m,10,min_speech_ms=250,min_silence_ms=gap)
    segs=[(s/1000,e/1000) for s,e in segs]
    print(f'-- min_silence {gap}: {len(segs)} segs')
    print('   '+' | '.join(f'{s:.2f}-{e:.2f}' for s,e in segs))