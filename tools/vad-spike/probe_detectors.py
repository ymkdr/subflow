import sys, os, time, json
import numpy as np
sys.path.insert(0, os.path.dirname(__file__))
import vadlib

SAMPLES = r'D:\字幕生成\.tmp-videos'
MODEL = r'D:\字幕生成\.tmp-spike\silero_vad.onnx'

def stats(name, r, dur_ms):
    segs = vadlib.segments_from_mask(vadlib.resample_to(r.speech.astype(np.float32), r.hop_ms, 10, dur_ms), 10)
    lens = [(e-s)/1000 for s,e in segs]
    cov = sum(lens)/ (dur_ms/1000) * 100
    med = float(np.median(lens)) if lens else 0
    p90 = float(np.percentile(lens,90)) if lens else 0
    long = [l for l in lens if l > 8]
    print(f'{name:8s} {r.name:10s} frames={len(r.speech):5d} above={100*r.speech.mean():5.1f}% segs={len(segs):4d} cover={cov:5.1f}% med={med:5.2f}s p90={p90:5.2f}s >8s={len(long)} max={max(lens) if lens else 0:5.2f}s')

for name in ['ja60','game','clip2','clip3']:
    sr, x = vadlib.load_wav(os.path.join(SAMPLES, name + '.wav'))
    dur_ms = len(x)/sr*1000
    print('='*100); print(name, round(dur_ms/1000,1), 's')
    t=time.time(); e=vadlib.run_energy(x,sr); print('energy took',round(time.time()-t,2)); stats('',e,dur_ms)
    for mode in (2,3):
        t=time.time(); w=vadlib.run_webrtc(x,sr,mode); stats('',w,dur_ms)
    t=time.time(); s=vadlib.run_silero(x,sr,MODEL); print('silero took',round(time.time()-t,2)); stats('',s,dur_ms)
    t=time.time(); sp=vadlib.run_spectral(x,sr); print('spectral took',round(time.time()-t,2)); stats('',sp,dur_ms)