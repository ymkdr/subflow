import sys, os, numpy as np
sys.path.insert(0, r'D:\字幕生成\tools\vad-spike')
import vadlib
SAMPLES=r'D:\字幕生成\.tmp-videos'; MODEL=r'D:\字幕生成\.tmp-spike\silero_vad.onnx'
for name in ['game','ja60']:
    sr,x=vadlib.load_wav(os.path.join(SAMPLES,name+'.wav')); dur=len(x)/sr*1000
    print('===',name)
    for r in [vadlib.run_energy(x,sr), vadlib.run_silero(x,sr,MODEL)]:
        m=vadlib.resample_to(r.speech.astype(np.float32), r.hop_ms, 10, dur)
        segs=vadlib.segments_from_mask(m,10)
        print(r.name, 'raw-above', round(100*r.speech.mean(),1),'%')
        print('  ', ' | '.join(f'{s/1000:.2f}-{e/1000:.2f}' for s,e in segs))
    s=vadlib.run_silero(x,sr,MODEL)
    # probability trace, 1s buckets
    p=s.probs; buckets=[round(float(p[i:i+31].max()),2) for i in range(0,len(p),31)]
    print('  silero max/sec:', ' '.join(f'{b:.2f}' for b in buckets))