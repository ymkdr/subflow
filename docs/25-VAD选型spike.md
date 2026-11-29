# SF-307 VAD 选型 spike

日期：2026-11-29
状态：选型完成；默认能量 VAD 未改，新增「强背景音模式」（Silero VAD）。

> 一句话：**强背景音模式选 Silero VAD v5**。它把游戏录屏里“被当成一整段人声”的音乐切开，字幕起点误差从 -5.5 s 降到 +0.4 s；WebRTC 和纯频谱判别都分不出音乐与人声。默认仍用能量 VAD，日剧链路不变。

---

## 1. 问题与验收口径

能量 VAD 只看音量，强 BGM / 游戏音效会让它把整段音乐当人声：

- 实测游戏录屏 31.3 s：能量 VAD 判为 28.6 s 人声，切成 5 条 cue；
- 真实人声只有约 3.5 s，字幕因此提前 5～9 秒出现，并且一条挂十几秒。

验收不是“帧级准确率”，而是**字幕时间轴是否可用**：

1. 人声段覆盖率：真人声有没有被切进去；
2. 误切率：音乐有没有被当成人声；
3. 字幕相对语音的偏移：cue 起点误差、单条 cue 的时长膨胀（duration inflation）；
4. 同一段素材里，多条对白有没有被并进同一条 cue（merge rate）。

## 2. 素材与参考

| 素材 | 时长 | 用途 |
|---|---:|---|
| `game.wav`（游戏录屏，持续 BGM + 两句语音播报） | 31.3 s | 目标场景；人工标注两句人声 7.75–10.15 s、29.05–30.45 s，并用 SenseVoice/Whisper 交叉确认 |
| `ja60.wav`（日剧对白，含轻 BGM） | 60.0 s | 不能退化的场景；参考为 faster-whisper small 的词级时间戳，合并成 16 句（48.9 s 人声） |
| `ja60 + 游戏 BGM` | 60.0 s | 受控对照：0 / -5 / -10 dB SNR，参考仍用日剧干净人声 |

参考不是人工逐帧标注，存在误差；因此**结论看趋势与量级，不把小数点当绝对值**。脚本与原始结果：

- `tools/vad-spike/vadlib.py`：能量 / WebRTC / Silero / 频谱四种实现；
- `tools/vad-spike/bench.py`：指标、混音、10 s cue 上限；
- `tools/vad-spike/results/bench_results.json`、`asr_game.json`、`asr_ja60.json`。

## 3. 结果

### 3.1 游戏录屏（真实素材，最关键）

| 检测器 | 判为人声 | cue 数 | 起点误差（中位） | 时长膨胀 | 帧级 F1 |
|---|---:|---:|---:|---:|---:|
| 能量 VAD（现状） | 28.6 s | 5 | **-5.5 s** | **4.64×** | 0.228 |
| WebRTC VAD mode 3 | 27.2 s | 5 | -5.2 s | 4.46× | 0.236 |
| 频谱判别 | 27.3 s | 5 | -5.2 s | 4.43× | 0.225 |
| **Silero VAD v5** | **3.5 s** | **2** | **+0.4 s** | **0.89×** | **0.800** |

帧级人声召回：Silero 75%（差异主要来自句首弱起音和参考 padding），其余三种 80–90%——但它们的“覆盖”把音乐也算成人声，没有意义。

### 3.2 日剧干净素材（不能退化）

| 检测器 | 判为人声 | cue 数 | 起点误差 | 时长膨胀 | 帧级 F1 |
|---|---:|---:|---:|---:|---:|
| 能量 VAD | 49.9 s | 15 | -0.12 s | **1.09×** | 0.861 |
| WebRTC mode 3 | 54.3 s | 12 | -0.40 s | 1.64× | 0.866 |
| 频谱判别 | 51.4 s | 15 | -0.14 s | 1.05× | 0.816 |
| Silero VAD v5 | 51.1 s | 13 | -0.10 s | 1.83× | **0.869** |

Silero 的帧级指标略高，但 cue 更少、更长（1.83× 膨胀）：在干净日剧上，它会把短停顿并起来。**所以不能直接替换默认能量 VAD**，只能作为强背景音的显式开关。

### 3.3 受控混音（日剧 + 游戏 BGM）

| SNR | 检测器 | 判为人声 | cue 数 | 起点误差 | 时长膨胀 | merge rate |
|---|---|---:|---:|---:|---:|---:|
| 0 dB | 能量 | 58.4 s | 7 | -3.24 s | 2.85× | 0.50 |
| 0 dB | Silero | 44.2 s | 12 | **-0.13 s** | **1.48×** | 0.25 |
| -5 dB | 能量 | 60.0 s | 8 | -3.23 s | 2.69× | 0.56 |
| -5 dB | Silero | 37.4 s | 14 | **+0.02 s** | **2.18×** | 0.19 |
| -10 dB | 能量 | 60.0 s | 8 | -3.23 s | 2.87× | 0.56 |
| -10 dB | Silero | 13.9 s | 9 | -0.04 s | 1.02× | 0（但漏 15/16 句） |

- 1.48× / 2.18× 仍大于 1，原因是混音里 BGM 太响，Silero 会在句尾把音乐当尾部语音；但比能量 VAD 的 2.7–2.9× 好一个档位。
- **-10 dB 是当前方案的边界**：音乐功率是人声 10 倍时，Silero 只保住高置信度片段，漏掉大部分对白。不要把它宣传成“任何 BGM 都能处理”。

### 3.4 端到端 ASR 证据（游戏录屏）

用同一段 `game.wav`、同一 SenseVoice 模型：

| 模式 | 生成的 cue |
|---|---|
| 能量 VAD | `0.10–12.75 我方水晶正在被攻击。` / `12.75–18.80 !` / `20.20–30.10 , enemy Quadra kill.` |
| 强背景音（Silero） | `8.318–10.586 我方水晶正在被攻击。` / `29.214–30.298 RodraQ.`（第二句识别本身不准，但时间对） |

第一句真实人声约 8.3–10.5 s：能量 VAD 让字幕从 0.1 s 就出现，早了 8 秒；强背景音模式从 8.318 s 出现，误差在一帧以内。

## 4. 选型结论

| 候选 | 结论 | 理由 |
|---|---|---|
| **Silero VAD v5** | **选中（强背景音模式）** | 游戏素材把 28.6 s 误判压到 3.5 s；cue 时长膨胀 0.89×；日剧可回退默认模式 |
| WebRTC VAD | 淘汰 | mode 2 把 94.5% 帧判成语音；mode 3 在游戏上仍 27.2 s，几乎和能量 VAD 一样 |
| 频谱判别（自研） | 淘汰 | 游戏上 27.3 s，和能量 VAD 同水平；要真正分开音乐/人声需要模型或大量调参，收益不如直接上 Silero |
| 能量 + Silero 混合 | 淘汰 | 日剧上接近 Silero，游戏上略差（漏 0.3 s），没有额外收益 |

**默认行为不变**：`VadMode.ENERGY`；用户在首页打开「强背景音模式（实验）」才使用 Silero。

## 5. 落地方式

### 5.1 接口

- `SpeechSegmenter` 接口：`detect(WavReader)` + `mergeGapMs` + `release()`；
- `EnergySpeechSegmenter`：直接调用原有 `VadSegmenter.detect`，行为零变化；
- `SileroSpeechSegmenter`：调用 sherpa 原生 `Vad`，输出 `SpeechChunk`；强背景音模式的 `mergeGapMs = 350 ms`（默认 700 ms），防止合并器又把两个人粘回去。

### 5.2 为什么没有引入第二个 ONNX Runtime

交接文档里最大的风险是“Silero 需要 ORT，和 sherpa 的 `libonnxruntime.so` 冲突”。实测：

- `lib-sherpa-onnx:8.6.10` 的 `libsherpa-onnx-jni.so` **已经导出全部 VAD JNI 符号**（`Java_com_k2fsa_sherpa_onnx_Vad_*`、`SileroVadModelConfig`、`TenVadModelConfig`）；
- 只是 AAR 的 `classes.jar` 没带对应的 Kotlin 声明；
- 因此在本项目里补 VAD 及其配置 / `SpeechSegment` 的同包 Kotlin 声明即可，**不新增原生库、不新增依赖**，APK 只多 2.2 MB 模型。

注意：该 AAR 的 `SpeechSegment` 构造签名是 `(int start, float[] samples)`，不是上游 master 的 `(long, float[])`；已按实际 JNI 调整，并由真机测试锁定。

### 5.3 设置与断点

- 首页新增「强背景音模式（实验）」开关，写入 `subflow_recognition` 的 `vad_mode`；
- 断点记录新增 `vadMode`：切换模式后不会拿旧模式的分段结果续跑；
- Silero 初始化失败（资产缺失、JNI 问题）自动回退能量 VAD，并在 logcat 记录，不阻塞生成。

### 5.4 模型与许可

- 模型：Silero VAD v5 `silero_vad.onnx`（2,204,103 字节），随 APK 打包；
- 许可：MIT（Silero Team），已在 `NOTICE` 补充；
- 运行成本：PC 31.3 s 音频 0.11 s；真机 31.3 s 音频 **129 ms**（约 243× 实时）。

## 6. 验证

| 项 | 结果 |
|---|---|
| JVM 单测 | 94 个全绿（新增 mapper / 断点模式测试） |
| 真机 VAD 测试 | `SileroVadTest` 4 项通过：能量 28.7 s / Silero 2 段 3.5 s / 129 ms |
| 真机端到端 | 强背景音模式生成 2 条 cue：8.318–10.586、29.214–30.298；总耗时 1.76 s（含 SenseVoice） |
| 日剧回归 | 默认模式：60 s → 12 段、1.73 s，文本可读；分段数与改动前一致量级 |
| 界面 | 首页开关已真机截图：`docs/evidence/sf307-strong-bgm.png` |

## 7. 已知限制 / 下一步

- -10 dB 以下、纯音乐/歌曲、多人同时说话仍会漏或并；不要宣传为“全能”；
- 强背景音模式在干净日剧上比默认模式更“粘”（1.83× 膨胀），所以默认不开启；
- 第二句游戏播报 “enemy Quadra kill” 被 SenseVoice 识别成 “RodraQ.”，是 ASR 模型问题，不是 VAD；留给后续模型对比；
- SF-308「内容适用性提示」：可在检测到人声占比过低/过高时提示用户切换模式，尚未实现；
- 下一步按 Phase 3 队列做 SF-301 标点恢复。

## 8. 复现

素材不随仓库提交；把 `game.wav`、`ja60.wav` 放到 `.tmp-videos/` 后：

```bash
pip install numpy onnxruntime webrtcvad-wheels faster-whisper sherpa-onnx
python tools/vad-spike/bench.py
```

脚本里的绝对路径按本机目录写死，换机器需要改 `SAMPLES` / `OUT` / 模型路径。
