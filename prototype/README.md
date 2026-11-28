# P0 原型

这是方案文档第 13 节的配套代码：视频 → 16 kHz 音频 → faster-whisper 词级时间戳 → 断句 → DeepSeek 翻译 → SRT/ASS。

## 运行

~~~bash
py -3.11 -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
# 另需安装 ffmpeg 并加入 PATH

python subflow.py demo --outdir demo_out
set DEEPSEEK_API_KEY=sk-xxxx
python subflow.py run "D:\videos\movie.mkv" --outdir out --model small --translate
~~~

## 测试

~~~bash
python -m unittest -v test_subflow.py
~~~

## 说明

- 这是桌面验证脚本，不是 Android 端实现；手机端请用 whisper.cpp / sherpa-onnx。
- 主要目的是验证断句、时间轴和翻译提示词，方便在投入安卓开发前评估效果。
- 生产版还需要：GUI、断点续跑、术语库、翻译校验、字幕编辑器、模型下载。
