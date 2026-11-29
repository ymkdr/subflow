import sys, os, json, time
import numpy as np
sys.path.insert(0, r'D:\字幕生成\tools\vad-spike')
import vadlib
import sherpa_onnx

SAMPLES=r'D:\字幕生成\.tmp-videos'; MODEL=r'D:\字幕生成\.tmp-spike\silero_vad.onnx'
OUT=r'D:\字幕生成\.tmp-spike'; base=r'D:\字幕生成\.tmp-models\sensevoice'
rec=sherpa_onnx.OfflineRecognizer.from_sense_voice(model=base+r'\model.int8.onnx', tokens=base+r'\tokens.txt', num_threads=2, use_itn=True, language='auto', debug=False)

def split_long(segs, x, sr, max_ms=10000):
    out=[]
    for s,e in segs:
        while e-s>max_ms:
            a=int((s+1000)*sr/1000); b=int((e-1000)*sr/1000)
            if b<=a: out.append((s,e)); break
            # quietest 100ms frame in the allowed middle
            step=sr//10; best=None; bestv=1e9
            for p in range(a, b-step, step):
                v=float(np.sqrt(np.mean(x[p:p+step]**2)))
                if v<bestv: bestv=v; best=p+step//2
            cut=best*1000/sr
            out.append((s,cut)); s=cut
        else:
            out.append((s,e))
    return out

def asr(x, sr, s, e):
    a=max(0,int(s*sr/1000)); b=min(len(x),int(e*sr/1000))
    st=rec.create_stream(); st.accept_waveform(sr, x[a:b]); rec.decode_stream(st)
    return st.result.text.strip()

for name, lang in [('game','auto'),('ja60','ja')]:
    sr,x=vadlib.load_wav(os.path.join(SAMPLES,name+'.wav')); dur=len(x)/sr*1000
    dets=[vadlib.run_energy(x,sr), vadlib.run_silero(x,sr,MODEL)]
    allout={}
    for r in dets:
        m=vadlib.resample_to(r.speech.astype(np.float32), r.hop_ms, 10, dur)
        segs=vadlib.segments_from_mask(m,10,min_speech_ms=250,min_silence_ms=500)
        segs=split_long(segs,x,sr)
        rows=[]; t=time.time()
        for s,e in segs:
            rows.append({'start':round(s/1000,2),'end':round(e/1000,2),'text':asr(x,sr,s,e)})
        allout[r.name]={'segments':rows,'count':len(rows),'speech_s':round(sum(e-s for s,e in segs)/1000,1),'asr_s':round(time.time()-t,2)}
        print(name, r.name, 'segs',len(rows),'speech',allout[r.name]['speech_s'],'asr_s',allout[r.name]['asr_s'])
    with open(os.path.join(OUT,f'asr_{name}.json'),'w',encoding='utf-8') as f:
        json.dump(allout,f,ensure_ascii=False,indent=1)
    print('wrote', os.path.join(OUT,f'asr_{name}.json'))