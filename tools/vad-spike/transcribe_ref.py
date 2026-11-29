import sys, os, json, time, wave
import numpy as np
from faster_whisper import WhisperModel

SAMPLES = r'D:\字幕生成\.tmp-videos'
OUT = r'D:\字幕生成\.tmp-spike'
model = WhisperModel(r'D:\字幕生成\.tmp-spike\whisper-small', device='cpu', compute_type='int8')

def load(path):
    with wave.open(path,'rb') as w:
        sr=w.getframerate(); raw=w.readframes(w.getnframes())
    x=np.frombuffer(raw,dtype=np.int16).astype(np.float32)/32768.0
    return sr,x

for name, lang in [('ja60','ja'), ('game',None), ('clip3','ja')]:
    sr,x=load(os.path.join(SAMPLES, name+'.wav'))
    t=time.time()
    segments, info = model.transcribe(x, language=lang, beam_size=5, vad_filter=False, word_timestamps=True)
    rows=[]
    for s in segments:
        rows.append({'start': round(s.start,3), 'end': round(s.end,3), 'text': s.text, 'words': [{'start':round(w.start,3),'end':round(w.end,3),'word':w.word,'prob':round(w.probability,3)} for w in (s.words or [])]})
    with open(os.path.join(OUT, f'ref_{name}.json'),'w',encoding='utf-8') as f:
        json.dump({'language': info.language, 'probability': info.language_probability, 'segments': rows}, f, ensure_ascii=False, indent=1)
    print(name, 'lang', info.language, round(info.language_probability,3), 'segments', len(rows), 'took', round(time.time()-t,1))
    for r in rows[:8]: print(' ', r['start'], r['end'], r['text'])