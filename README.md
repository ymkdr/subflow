# SubFlow：离线字幕 + 中文悬浮翻译（Android）

**当前版本：0.4.0-dev（2026-12-01，轨道 B 进行中）**

> 最新状态与待办以 `docs/14-当前状态.md`、`docs/41-轨道B交接-第二轮.md` 为准；本文件其余部分是功能说明与历史用法。

给“无字幕的外语视频”在手机上离线生成字幕，并翻译成中文，播放时以可调透明度的浮层显示。

| 能力 | 状态 |
|---|---|
| 日语 / 英语 / 中文识别（SenseVoice，本地） | ✅ 真机可用 |
| 识别后自动翻译（OpenAI 兼容，默认 deepseek-flash） | ✅ |
| 字幕浮层（透明度/字号/位置/偏移/双语） | ✅ |
| 模型下载（国内镜像、断点续传、大小校验） | ✅ |
| 离线版 APK（内置中文模型） | ✅ |
| 后台生成（前台服务 + 通知） | ✅ |
| 断点续传 / 30 分钟长视频 / 强 BGM 场景 | 🚧 开发中（Phase 2/3） |
| 播放器完善与视觉设计（倍速、列表、界面） | 📋 排在最后（附录 A） |

**快速开始**：

```bash
cd C:\subflow                     # 指向 D:\字幕生成\android 的英文路径联接
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

产物：`dist/subflow-0.3.0-20261128-debug.apk`（标准版）、`dist/subflow-0.3.0-20261128-offline-debug.apk`（离线版）。

**文档入口**：[更新日志](CHANGELOG.md) · [进度看板](docs/22-进度看板.md) · [路线图](docs/11-路线图.md) · [当前状态](docs/14-当前状态.md) · [新对话交接](docs/08-新对话交接.md) · [全部文档](docs/00-文档索引.md)

---

> 以下是 2026-11-27 的方案调研记录，保留作为历史；**实现状态以上表为准**。

---

## 0. 先说结论

1. **没有完全对口的现成开源安卓项目。** 桌面端有成熟流水线（VideoLingo、pyVideoTrans），安卓端有两块很接近的积木：一块擅长“文件转字幕”，一块擅长“全局悬浮字幕”，但没有人把“离线文件级 ASR → 高质量 LLM 翻译 → 精确时间轴 → 可调透明度浮层”完整串起来。
2. **最接近的现成组合：**
   - **auto-subtitle-generator**：安卓端离线 whisper.cpp/Vosk 生成字幕、ML Kit 翻译、导出 SRT/VTT、预览播放。缺口：没有跨应用悬浮窗、翻译质量一般、**仓库没有 LICENSE（默认保留所有权利，代码不能直接复用）**。
   - **EyeOpener**：安卓端全局悬浮字幕，支持系统内录（Android 10+）、41 种语言、本地/云端/LLM 翻译、透明度/字号/颜色可调，**Apache-2.0**。缺口：实时流式识别，不做文件级批处理，时间轴精度和可编辑性弱。
   - **屏译（overlay-translator）**：视频实时双语字幕 + 悬浮窗，本地 SenseVoice/Zipformer/Whisper，**Apache-2.0**。缺口：偏实时/OCR，不是“文件预处理 + 校对 + 播放”。
3. **推荐路线：新做一个 Android App，先做“内置播放器 + 离线预处理 + 播放器内浮层”，再做“全局实时外挂”。** 这是体验、工期、合规三方面最稳的组合。
4. **如果只是想最快验证需求：** 先装 **EyeOpener** 看实时悬浮字幕能否接受；再用 **auto-subtitle-generator** 看端侧识别速度。两者都不满足，再自研。
5. **工期预估：** 1 人全职约 3–4 个月出可用 MVP；2 人约 6–8 周。最小可用版本可以只做“文件生成字幕 + 内置播放器浮层”，不碰系统内录。

> 一句话：**不要从“全局悬浮窗”开始，从“文件 → 字幕 → 自己的播放器”开始。** 同步最准、权限最少、也最容易验证翻译质量。

---

## 1. 需求拆解

### 1.1 必须有的能力

| 能力 | 验收标准 |
|---|---|
| 读取本地视频 | 支持 SAF 选择文件；常见容器 MP4/MKV/WebM/TS；能识别音轨 |
| 提取语音 | 16 kHz 单声道；长视频可分段；有 VAD 跳过静音 |
| 生成时间轴 | 词级时间戳；每条字幕有开始/结束；误差目标 ±200 ms |
| 翻译中文 | 上下文连贯、术语一致；单条不超阅读速度；可人工改 |
| 浮层显示 | 字号、颜色、背景透明度、位置可调；可拖动/锁定/穿透 |
| 导出 | SRT（必备）、VTT、ASS；可选双语 |
| 离线可用 | ASR 与播放不依赖网络；翻译可切换本地模型 |
| 可恢复 | 长视频处理中断后能从阶段继续，不从头再来 |

### 1.2 可以后做

- 全局悬浮在任意播放器之上（实时）
- 说话人分离、双语对照、卡拉 OK 逐词高亮
- 配音/TTS、口型同步
- 硬字幕烧录、视频转码
- 批量文件夹监控、自动下载（涉及内容版权，默认不做）

### 1.3 明确不做

- 破解 DRM、抓取流媒体、内置影视资源
- 内置盗版字幕库
- 云端保存用户视频/音频（除非用户显式开启）

### 1.4 关键指标

| 指标 | 目标 |
|---|---|
| 字幕同步 | 95% 条目误差 < 200 ms |
| 中文阅读速度 | 不超过 9–12 字/秒；单行 ≤ 18 字，最多 2 行 |
| 端侧识别速度 | 中端机 small 模型 ≥ 0.5× 实时；快速模式 ≥ 2× 实时 |
| 首次可用 | 导入 10 分钟视频，30 分钟内出中文字幕 |
| 包体 | 基础 APK ≤ 60 MB；模型按需下载 |
| 隐私 | 默认不上传音频；云端翻译需显式开关 |

---

## 2. 现成方案调研

### 2.1 桌面端：证明流水线可行，但不能直接搬到手机

| 项目 | Star | 许可证 | 能做什么 | 为什么不能直接用 |
|---|---:|---|---|---|
| **VideoLingo** | 19.4k | Apache-2.0 | YouTube/本地视频 → 词级 ASR → AI 断句 → 翻译 → 配音 → 字幕；有术语库、反思翻译、HTTP API | Python/Streamlit 桌面端；模型和依赖重；没有安卓播放器/悬浮窗 |
| **pyVideoTrans** | 19.8k | **GPL-3.0** | 识别、翻译、配音、字幕合成、批量、GUI/CLI，接口非常多 | 桌面端；GPL 传染，不能把代码复制进 Apache/MIT 安卓项目 |
| **Subtitle Edit** | 较大 | **GPL-3.0** | 字幕编辑 + Whisper 识别 + 翻译辅助 | Windows 桌面；GPL；不适合手机 |
| **Buzz** | 较大 | MIT | Whisper GUI、导出字幕 | 只做识别，不做翻译/悬浮；桌面 |

**可借鉴的思想：** VideoLingo 的“按语义断句 + 术语库 + 批量翻译 + 校验”是正确方向；pyVideoTrans 的“分阶段可暂停、可校对”也值得学。但代码层面要注意许可证。

### 2.2 安卓端：接近，但都缺一块

| 项目 | Star | 许可证 | 已有能力 | 关键缺口 |
|---|---:|---|---|---|
| **auto-subtitle-generator** | 101 | **无 LICENSE** | 安卓本地 whisper.cpp/Vosk；词级时间戳；ML Kit 离线翻译；SRT/VTT；预览；后台队列；FFmpegKit | 没有全局悬浮窗；翻译质量弱；无 LLM/术语库；**无授权，不能复用代码** |
| **EyeOpener** | 67 | **Apache-2.0** | 全局悬浮字幕；系统内录 Android 10+；41 语言；sherpa-onnx/Vosk；本地/云端/LLM 翻译；透明度/字号/颜色可调；中英混说 | 实时流式，非文件批处理；不做词级时间轴/长视频优化；无 SRT 导出（路线图有） |
| **屏译 overlay-translator** | 1.4k | **Apache-2.0** | 屏幕 OCR + 视频语音实时翻译；本地 SenseVoice/Zipformer/Whisper；双语悬浮字幕；术语库；本地 LLM | 工程重心在 OCR/实时；不是“导入文件→生成→校对→播放”的离线管线 |
| **Mimi** | 982 | **MIT** | 系统音频/麦克风 → 实时翻译字幕；悬浮窗；Rust 核心；Android 10+ | 识别/翻译主要走云服务；不做文件级字幕生成 |
| **LiveCaptionN / Live Transcribe** | 较小 | MIT/其他 | Vosk 实时识别 + LibreTranslate；悬浮/大字幕 | 实时、低精度；无文件流水线 |

> Star 数为 2026-11-27 附近数据。许可证以仓库 LICENSE 为准；使用前请再次核对。

### 2.3 结论

- **单靠一个项目无法满足全部需求。**
- **最稳的自研边界：**
  - 复用/参考 **EyeOpener** 的悬浮窗与系统内录思路（Apache-2.0，注意保留 NOTICE）。
  - 参考 **auto-subtitle-generator** 的端侧 whisper.cpp 集成思路，但**不要复制代码**（无 LICENSE）。
  - 参考 **VideoLingo** 的断句/翻译/术语库设计（Apache-2.0）。
  - 避开 **pyVideoTrans / Subtitle Edit** 的 GPL 代码。
- **差异化价值：** 文件级高精度时间轴 + 可编辑 + 本地优先 + 翻译质量 + 真正的“播放器内/全局”两种浮层。

---

## 3. 产品形态：先做哪一种？

### 3.1 四种形态

| 形态 | 做法 | 同步精度 | 权限/限制 | 工期 | 建议 |
|---|---|---|---|---|---|
| **A. 内置播放器** | 导入文件 → 生成字幕 → App 内播放，字幕是播放器上的浮层 | 最高，直接拿播放位置 | 只需读文件；无需录屏/录音 | 中 | **MVP 首选** |
| **B. 后台批量预处理** | 监控文件夹/分享入口 → 生成 .zh.srt 放在视频旁边 | 不涉及播放 | SAF 目录授权；后台任务 | 低 | **最先做** |
| **C. 全局实时悬浮** | MediaProjection 捕获系统播放音频 → 流式 ASR → 翻译 → 悬浮窗 | 低，1–3 秒延迟 | 录屏+录音授权；部分 App 禁止采集；DRM 无声 | 高 | 二期 |
| **D. 跟随第三方播放器** | 预生成字幕，用 MediaSession 读播放位置，浮层跟随 | 中，取决于播放器 | 通知使用权；播放器要暴露 MediaSession | 中高 | 实验性 |

### 3.2 为什么推荐 A + B

1. **时间轴是“文件级”的，不是“猜”的。** 播放器知道自己播到第几毫秒，字幕可以精确到帧。
2. **不需要系统内录。** 避开 Android 10+ 的采集限制、DRM 静音、厂商后台限制。
3. **可以在播放前校对。** 长视频识别/翻译难免有错，先编辑再观看，体验远好于实时字幕。
4. **离线完整。** ASR 本地、翻译可本地，飞行模式也能用。
5. **B 形态几乎零 UI。** 先让用户把视频丢进来，生成 SRT，用现有播放器加载，验证翻译质量。

### 3.3 全局悬浮什么时候做

当你确认以下场景是刚需时再做：

- 用户看的是在线流媒体/直播，拿不到文件；
- 用户坚持用自己常用的播放器；
- 能接受 1–3 秒延迟和偶发识别错误。

否则，**A 的体验会全面优于 C**。

---



## 4. 推荐架构

### 4.1 总览

~~~text
[Compose UI]
  ├─ [Media3 播放器] ←──────── [字幕存储] ───────→ [字幕浮层]
  └─ [媒体库 / Room] → [处理管线 WorkManager / 前台服务]
                          ↓
   [音频抽取 Media3/FFmpeg] → [Silero VAD] → [ASR 引擎]
                                                ↓
                                    [断句与时间轴] → [翻译引擎]
                                                ↓
                                    [校验/人工校对] → [字幕存储]

   ASR：whisper.cpp / sherpa-onnx
   翻译：DeepSeek API / Qwen3 GGUF / ML Kit
~~~

核心原则：**预处理与播放解耦**。一次生成，播放器、全局浮层、导出、二次编辑都消费同一份带时间轴的字幕数据。

### 4.2 模块划分

| 模块 | 职责 | 关键接口 |
|---|---|---|
| **media** | 选文件、探测容器/音轨、封面、时长 | MediaProbe |
| **pipeline** | 阶段状态机、断点续跑、进度通知 | PipelineRunner |
| **asr** | 音频 → 词级/句级时间戳 | AsrEngine.transcribe() |
| **subtitle** | 断句、时间轴、SRT/ASS/VTT 读写、校验 | CueBuilder, SubtitleCodec |
| **translate** | 批量翻译、术语、缓存、校验 | Translator.translate() |
| **player** | 播放、字幕渲染、同步偏移、画中画 | PlayerController |
| **overlay** | 系统悬浮窗、拖动、透明度、穿透 | OverlayController |
| **library** | 项目、字幕、术语、设置 | Room + DataStore |

### 4.3 处理状态机

~~~text
IMPORTED → AUDIO_READY → TRANSCRIBED → TRANSLATED → REVIEWED → READY
                ↑              ↑             ↑
                └──── 可重跑单阶段，后续阶段标记为过期 ────┘
~~~

每个阶段把产物写到项目目录，并记录输入哈希（文件大小 + 修改时间 + 模型 + 参数）。改了模型或术语表，只让受影响的下游失效，不重跑全部。

### 4.4 数据模型（建议）

~~~text
Project(id, mediaUri, title, durationMs, audioTrack, createdAt, state)
Cue(id, projectId, startMs, endMs, sourceText, targetText, speaker, locked, style)
Glossary(id, projectId, source, target, note)
TranslationCache(key, sourceText, targetLang, model, promptVersion, result)
PipelineRun(id, projectId, stage, progress, error, updatedAt)
~~~

字幕的 **id 要稳定**（不要用列表下标），否则翻译缓存和人工修改会在重跑后错位。可以用“开始时间 + 结束时间 + 原文哈希”生成稳定 key。

---

## 5. 技术选型与许可证

### 5.1 推荐组合

| 层 | 选择 | 许可证 | 理由 |
|---|---|---|---|
| 语言/UI | Kotlin + Jetpack Compose + Material 3 | Apache-2.0 | 现代、开发快、易做浮层动画 |
| 播放 | **AndroidX Media3 / ExoPlayer** | Apache-2.0 | 硬件解码、字幕 API、PiP、MediaSession 完整 |
| 稀有格式兜底 | **ffmpeg-kit-maintained**（LGPL 构建） | LGPL-3.0 | 原 ffmpeg-kit 2025-04 归档；社区 fork 继续维护，支持 16 KB page |
| 端侧 ASR（当前） | **sherpa-onnx + Paraformer 中文 int8** | Apache-2.0 | 已接入；78 MB，速度快，中文效果好 |
| 端侧 ASR（多语/高精度） | **whisper.cpp** / SenseVoice | MIT / Apache-2.0 | 词级时间戳/多语言；下一步做模型切换 |
| VAD | **能量 VAD（默认）+ Silero VAD（强背景音模式）** | MIT | 默认保持对话素材行为；Silero 抗 BGM，见 docs/25-VAD选型spike.md |
| 翻译（云） | **DeepSeek deepseek-flash** | 商业 API 条款 | 便宜、JSON 输出、中文好；按量付费 |
| 翻译（本地） | **Qwen3-0.6B/1.7B GGUF** + llama.cpp | Apache-2.0 / MIT | 可完全离线；质量与速度取平衡 |
| 翻译（应急） | ML Kit 端侧翻译 | 闭源免费 | 语言包小、离线快；质量一般，作为 fallback |
| 数据 | Room + DataStore + WorkManager + Hilt | Apache-2.0 | 常规组合 |
| 网络 | OkHttp | Apache-2.0 | 稳定、拦截器方便 |

### 5.2 播放器的两条路

| 方案 | 优点 | 缺点 |
|---|---|---|
| **Media3** | 轻、现代、硬件解码、字幕/MediaSession/PiP 完整、Apache | 冷门容器/编码依赖系统，RMVB/WMV 等可能播不了 |
| **libVLC** | 几乎全格式、字幕支持好、LGPL | 包体大、API 老、UI 集成和自定义浮层更麻烦 |

**建议：** MVP 用 Media3；用 FFmpeg 只做**音频抽取**兜底。若用户强烈要求“什么都能播”，再评估 libVLC 或“先转码再播”。不要为了 5% 的冷门格式把首版做重。

### 5.3 原生构建注意

- **ABI：** 主推 arm64-v8a；armeabi-v7a 可选，会把 APK 放大。
- **16 KB page size：** 面向 Android 15+ 的原生库必须支持 16 KB 页；whisper.cpp、sherpa-onnx、FFmpeg 都要用带该支持的版本/编译参数，否则 Play 上架和部分新机启动会出问题。
- **NDK/CMake：** 固定版本，CI 可复现；把编译参数写进仓库。
- **模型不打包进 APK：** 首次使用时下载，校验 SHA-256；支持断点续传和 Wi-Fi only。
- **前台服务：** 长任务用 foreground service + 通知；Android 14+ 要声明具体类型，Android 15+ 对启动时机有更多限制。

---

## 6. 核心流水线

### 6.1 音频抽取

目标格式：**16 kHz、单声道、PCM 16-bit WAV**。

~~~bash
ffmpeg -y -i input.mkv -vn -map 0:a:0? -ac 1 -ar 16000 -c:a pcm_s16le audio.wav
~~~

要点：

- 多音轨时让用户选，默认第一条；记录音轨索引。
- 视频很长时不要一次性读进内存；流式解码，按 30 秒切块。
- 抽取前做响度检查； clipping 时做轻度限幅，不要过度降噪（会伤 ASR）。
- 音乐/背景声很重时，可选“人声分离”（Demucs）作为离线增强，但手机端太重，建议 PC 端可选。

### 6.2 ASR 的三种模式

| 模式 | 引擎/模型 | 时间戳 | 速度 | 适用 |
|---|---|---|---|---|
| **快速/当前** | sherpa-onnx + Paraformer 中文 int8 | VAD 句级；长句按标点/字数切 | 很快，适合长视频 | 已实现；中文优先 |
| **标准** | whisper.cpp small（q5/q8） | 词级 | 中等 | 大多数视频，默认 |
| **高精度** | whisper.cpp medium / large-v3-turbo（q5） | 词级 | 慢，发热高 | 短片段、口音重、翻译质量优先 |

经验建议：

- 中日韩内容，**small 是质量下限**；base 会明显漏字/错字。
- 英文内容 base 可用；多语种/口音重直接 small 起步。
- 长视频默认“快速”出草稿，用户可对重点片段切“高精度”重跑。
- 端侧速度受 SoC、内存、散热影响极大，必须用 3 台真机（低/中/高）实测，不要只看跑分。

**词级时间戳**是字幕质量的关键。whisper.cpp 要开启 token timestamps；当前 Paraformer 是句级时间戳，靠 VAD 分段 + 标点/字数比例分配，精度会差一些，适合快速模式。多语言/高精度下一步切 Whisper 或 SenseVoice。

### 6.3 断句与时间轴

字幕不是“把整段文字按固定长度切开”，而是要同时满足：**语义完整、阅读速度、屏幕空间、不重叠**。

#### 约束建议

| 语言 | 单行宽度 | 最多行数 | 阅读速度 | 最短时长 | 最长时长 |
|---|---|---:|---|---:|---:|
| 中文 | 16–18 字 | 2 | 9–12 字/秒 | 0.8–1.0 s | 6–7 s |
| 英文 | 38–42 字符 | 2 | 15–20 字符/秒 | 0.8–1.0 s | 6–7 s |
| 日文 | 14–16 字 | 2 | 7–10 字/秒 | 0.8–1.0 s | 6–7 s |

#### 算法步骤

1. 先把词级 token 按“句末标点 + 长停顿（>0.6–0.8 s）”聚成句子。
2. 句子超过最大行宽或最大时长时，在词边界切；优先切在逗号/停顿处，其次尽量左右均衡。
3. 每条字幕加前后留白：开始前 80 ms、结束后 120 ms。
4. 结束时间不能超过下一条开始前 60 ms；不够就压缩留白，绝不重叠。
5. 时长不足最小时长时，向后占用静音；仍不够就保持短条，不要硬拉到重叠。
6. 单条文字超宽时，先按标点换行；仍超宽再拆成两条，按字符数比例分配时长。
7. 所有时间戳取整到毫秒，导出前再做一次全量重叠检查。

伪代码：

~~~python
def build_cues(words, max_width=36, max_dur=7.0, min_dur=0.9):
    for sentence in split_by_punctuation_and_pause(words):
        for chunk in split_to_fit(sentence, max_width, max_dur):
            cue = Cue(
                start=chunk[0].start - 0.08,
                end=chunk[-1].end + 0.12,
                text=join(chunk),
            )
            yield cue
    clamp_overlaps(cues)       # 后一条开始 - 60ms
    ensure_min_duration(cues)  # 但不越过下一条
~~~

**为什么不用固定字数切？** 因为语速变化很大。同样 18 个字，新闻口播 2 秒，慢对话可能要 5 秒；必须用时间戳约束，而不是纯字符数。

### 6.4 翻译：质量的关键不在“翻”，在“上下文和断句”

推荐按 **15–25 条一批** 发送，带前后各 2 条上下文、术语表、风格要求，要求模型返回严格 JSON。

请求示意：

~~~http
POST https://api.deepseek.com/chat/completions
Authorization: Bearer <key>
Content-Type: application/json

{
  "model": "deepseek-flash",
  "messages": [
    {"role": "system", "content": "你是影视字幕译者，只输出 JSON。"},
    {"role": "user", "content": "……逐条翻译，id 必须对应……"}
  ],
  "response_format": {"type": "json_object"},
  "temperature": 0.25,
  "max_tokens": 4096
}
~~~

提示词要点：

- 明确“**逐条对应，不得合并/拆分/增删 id**”。
- 给出目标语言、术语表、上文/下文（只作参考，不翻译）。
- 给出每条的最大字数建议（由时长 × 目标 CPS 计算）。
- 要求“口语化、短句、保留人名数字”，不要解释。
- 失败重试时把校验错误反馈给模型，而不是原样重发。

返回格式：

~~~json
{
  "translations": [
    {"id": 12, "zh": "我们得在天亮前离开这里。"},
    {"id": 13, "zh": "你确定这条路安全吗？"}
  ]
}
~~~

#### 校验清单

- id 是否一一对应、有无缺失/重复。
- 译文是否为空、是否仍是原文、是否混入解释性文字。
- 长度比是否异常（例如 > 3 倍或 < 0.2 倍）。
- 是否包含未翻译的整句英文（专有名词除外）。
- 是否出现 Markdown 代码围栏、前后缀说明。
- 术语是否按表翻译。

任何一项失败：先重试该批；仍失败则逐条重试；最后才降级为原文并标记“待校对”。

#### 成本

按 DeepSeek 2026-11 官网价，**deepseek-flash** 输入约 1–2 元/百万 tokens、输出约 4–8 元/百万 tokens（缓存命中更便宜）。一小时视频通常几万 tokens，翻译成本大致**几分钱到几毛钱**。真正贵的是 ASR 的算力/时间，不是翻译。

#### 本地翻译

- **Qwen3-1.7B-Instruct GGUF Q4**：约 1.1 GB，质量可用，速度取决于手机；适合隐私模式/短视频。
- **Qwen3-0.6B**：约 400 MB，更快，但长句和术语一致性弱。
- **ML Kit**：语言包约几十 MB，离线快，但偏“词对词”，不适合影视对白；作为无网络兜底。
- **Opus-MT**：轻量、快，但更直译；需要单独评估中文自然度。

建议做成 **Translator 接口**，让用户选“云端高质量 / 本地隐私 / 极速应急”，而不是写死一家。

### 6.5 翻译后的二次排版

中文通常比英文短，但有时也会变长（尤其是解释性对白）。翻译后必须再跑一次“排版器”：

~~~text
capacity = duration_seconds × target_cps
if len(target) > capacity:
    在标点处拆成 2 条
    按字符数比例分配原时长
    每条不小于 0.8 s
elif len(target) < capacity × 0.4 and 与下条间隔 < 0.2 s:
    尝试与同句下条合并
~~~

原则：

- **时间轴的锚点是原语音**，不要因为译文短就把字幕整体前移。
- 拆条后仍然不能重叠；拆出来的第一条从原开始时间起，第二条不能晚于下一条开始。
- 如果怎么排都超速，让模型“再压缩一次”，而不是硬塞三行。
- 双语模式（原文 + 译文）要把原文和译文分别按各自行宽换行，再堆叠；总高度不超过屏幕下部 25%。

### 6.6 人工校对

至少提供：

- 列表 + 当前播放位置高亮；
- 点某条 → 跳到对应时间；
- 改完自动保存；
- 合并/拆分/删除/平移；
- 锁定（重跑翻译不覆盖）；
- 一键“全局偏移 ±”校准；
- 导出前校验：重叠、超宽、超速、空译文。

没有编辑器的字幕工具，最终一定会被用户骂“翻译错了没法改”。

---



## 7. Android 实现要点

### 7.1 内置播放器 + 播放器内浮层

用 Media3 的 **PlayerView** 或 **Compose** 的 **AndroidView** 包一个 **SurfaceView/TextureView**。字幕不要依赖播放器自带渲染，自己读 cue 列表绘制，才能完全控制透明度、描边、位置和动画。

~~~kotlin
// 80 ms 刷新一次；比每一帧都更新省电，肉眼看不出差别。
lifecycleScope.launch {
    while (isActive) {
        val pos = player.currentPosition
        val cue = cues.firstOrNull { pos in it.startMs..it.endMs }
        subtitleOverlay.show(cue?.targetText.orEmpty())
        delay(80)
    }
}
~~~

渲染建议：

- **文字透明度**与**背景透明度**分开：文字 0–100%，背景 0–100%。很多“透明度”需求其实是要背景更淡、文字仍然清晰。
- 文字加 1–2 px 描边/阴影，保证亮背景可读。
- 位置：底部（默认，留出控制条）、顶部、自定义拖动；记住每个视频的设置。
- 字号：sp，跟随系统字体缩放，但设上限，避免挡住画面。
- 同步偏移：全局 ±10 s，步进 50 ms；每个视频单独记忆。
- 双语：原文小一号、译文大一号；或只显示译文。
- 触摸穿透：观看时点击穿透到播放器；进入“编辑浮层”模式才可拖动/缩放。
- 画中画：PiP 里自定义 View 可能不显示字幕；需要测试，必要时用系统 CaptioningManager 或 PiP 参数里的字幕支持。

**ASS 支持：** Media3 对 SSA/ASS 只支持基础样式，复杂特效（定位、卡拉 OK、遮罩）不要指望。若需要高级 ASS，用 libass 或只导出 SRT 给外部播放器。SubFlow 自己的浮层用 JSON cue + 自定义样式，不依赖 ASS 渲染器。

### 7.2 系统悬浮窗（给任意 App 用）

权限：**SYSTEM_ALERT_WINDOW**（设置页引导授权）。Android 8+ 用 **TYPE_APPLICATION_OVERLAY**。

~~~kotlin
class SubtitleOverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var view: TextView

    override fun onCreate() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        view = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 20f
            setShadowLayer(4f, 0f, 2f, Color.BLACK)
            setBackgroundColor(Color.argb(90, 0, 0, 0))
            setPadding(32, 16, 32, 16)
            alpha = 0.9f // 整体透明度
        }
        val lp = WindowManager.LayoutParams(
            MATCH_PARENT, WRAP_CONTENT,
            TYPE_APPLICATION_OVERLAY,
            FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCH_MODAL or FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            y = 180
        }
        wm.addView(view, lp)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
~~~

交互设计：

- 默认 **FLAG_NOT_TOUCHABLE**，完全穿透，不挡播放器手势。
- 通知栏/悬浮球进入“调整模式”，去掉该 flag，可拖动、双指缩放、调透明度。
- 调整完 3 秒自动锁定，恢复穿透。
- 记住位置/大小/透明度；横竖屏切换重新计算。
- Android 12+ 有 **maximumObscuringOpacityForTouch** 限制：悬浮窗遮挡过强时，系统可能把触摸判给悬浮窗。字幕条应尽量窄、靠边，避免整屏覆盖。

### 7.3 系统音频捕获（实时外挂的核心）

Android 10（API 29）起可用 **AudioPlaybackCapture**，捕获其他 App 播放的媒体音频。它**不是**录屏画面，只拿音频。

~~~kotlin
val config = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
    .addMatchingUsage(AudioAttributes.USAGE_GAME)
    .build()

val record = AudioRecord.Builder()
    .setAudioFormat(
        AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(16000)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()
    )
    .setBufferSizeInBytes(bufferSize)
    .setAudioPlaybackCaptureConfig(config)
    .build()
~~~

必须知道的限制：

- 需要 **MediaProjection** 用户授权 + **RECORD_AUDIO**；每次开始采集都要重新弹系统确认（Android 14/15 更严格）。
- 目标 App 可以声明 **allowAudioPlaybackCapture=false** 禁止被采集；DRM 音频、通话、部分语音 App 一定拿不到。
- 采集到的是“正在播放的混音”，**不知道播放进度**。所以实时字幕只能“跟着声音走”，无法做到文件级精确同步。
- 延迟预算：采集 20–50 ms + VAD 30 ms + ASR 300–800 ms + 翻译 300–1500 ms + 渲染，端到端通常 **1–3 秒**。
- 前台服务：Android 14+ 声明 **mediaProjection** 类型和 **FOREGROUND_SERVICE_MEDIA_PROJECTION** 权限；Android 15+ 不允许从后台随意启动，必须由用户可见操作触发。
- 省电：持续采集 + 推理很耗电；提供“仅字幕时采集”“暂停/继续”“定时停止”。

### 7.4 跟随第三方播放器（可选实验）

如果只是想“让已有播放器也能用预生成字幕”，可以尝试：

1. 预生成字幕，按文件名/时长匹配项目。
2. 用 **NotificationListenerService** 获取通知使用权。
3. 用 **MediaSessionManager.getActiveSessions()** 拿 **MediaController**。
4. 读 **PlaybackState** 的位置、速度、播放状态；读 **Metadata** 的标题/时长做匹配。
5. 浮层按估算位置显示 cue；用户可手动校准偏移。

限制：不是所有播放器都暴露 MediaSession/位置；广告、倍速、seek、切集都会让估算漂移；通知使用权是敏感权限。**只作为高级功能，不要作为主路径。**

### 7.5 后台批量预处理

这是“外挂后台程序”里最实用的形态：

- 用户选一个文件夹（SAF 树授权），App 扫描新增视频。
- WorkManager 排队；长任务转前台服务，通知进度。
- 生成 **同名 .zh.srt**，放在 App 专属目录，或经用户授权写回原目录。
- 完成后通知“字幕已生成，点击播放/分享”。
- 约束：仅 Wi-Fi、仅充电、电量阈值可配；失败重试；断点续跑。
- Android 11+ 不能随意写其他 App 的目录；必须走 SAF 或 MediaStore。不要用“/sdcard 全盘扫描”这种过时方案。

### 7.6 权限清单

| 权限 | 用途 | 备注 |
|---|---|---|
| READ_MEDIA_VIDEO / READ_EXTERNAL_STORAGE | 读视频 | Android 13+ 用前者；尽量用 SAF 避免宽权限 |
| POST_NOTIFICATIONS | 进度/完成通知 | Android 13+ 运行时权限 |
| FOREGROUND_SERVICE | 长任务 | 必须声明具体类型 |
| FOREGROUND_SERVICE_MEDIA_PLAYBACK | 后台播放 | 可选 |
| FOREGROUND_SERVICE_MEDIA_PROJECTION | 系统音频采集 | 实时模式 |
| FOREGROUND_SERVICE_SPECIAL_USE | 字幕浮层/长任务 | 需在 Play 说明用途 |
| SYSTEM_ALERT_WINDOW | 全局悬浮窗 | 设置页特殊授权 |
| RECORD_AUDIO | 音频采集 | 实时模式 |
| INTERNET | 模型下载/云翻译 | 离线版可去掉 |

---

## 8. 本地化、模型与 DeepSeek

### 8.1 ASR 模型选择

| 模型 | 体积（约） | 语言 | 时间戳 | 建议 |
|---|---:|---|---|---|
| **Paraformer zh small int8** | 78 MB | 中文 | 句级 | **当前已接**，手机端快，中文效果不错 |
| whisper tiny | 75 MB | 多语 | 词级 | 只适合试玩，正式字幕质量不够 |
| whisper base | 142 MB | 多语 | 词级 | 英文/安静环境可用 |
| whisper small q5 | 180–250 MB | 多语 | 词级 | **默认推荐**，中日韩质量下限 |
| whisper medium q5 | 500–600 MB | 多语 | 词级 | 高质量，慢，发热 |
| whisper large-v3-turbo q5 | 600–800 MB | 多语 | 词级 | 旗舰机可试；内存要求高 |
| SenseVoiceSmall | 200–300 MB | 中英日韩粤 | 句级 | 快速模式，长视频友好 |

> 体积因量化方式和打包格式不同而变化，以实际下载包为准。

### 8.2 翻译方案对比

| 方案 | 网络 | 质量 | 速度 | 成本 | 适合 |
|---|---|---|---|---|---|
| DeepSeek deepseek-flash | 需要 | 高 | 快 | 极低按量 | 默认 |
| Qwen3-1.7B GGUF | 不需要 | 中高 | 中慢 | 免费 | 隐私/离线 |
| Qwen3-0.6B GGUF | 不需要 | 中 | 快 | 免费 | 低配/短句 |
| ML Kit | 不需要 | 中低 | 很快 | 免费 | 应急/无网 |
| Opus-MT | 不需要 | 中低 | 快 | 免费 | 轻量兜底 |

**默认策略：** 有网且用户允许 → DeepSeek；否则 → 本地 Qwen/ML Kit；始终允许用户强制“只用本地”。

### 8.3 DeepSeek 接入细节

- Base URL：**https://api.deepseek.com**
- 模型名：**deepseek-flash**（旧名 deepseek-v4-flash 仍可调用，但会转到新模型计费）
- 接口：OpenAI 兼容 **/chat/completions**
- JSON 模式：请求里带 **response_format: {"type":"json_object"}**，并且提示词里要出现 “json” 字样。
- 上下文很长（1M），但**不要一次发整部视频**：分批 + 上下文窗口更稳、更便宜、失败重试成本更低。
- API Key 存 Android Keystore/EncryptedSharedPreferences，不要写进代码/仓库。
- 隐私：默认只上传“文本”，不上传音频；首次开启云翻译时明确告知。

### 8.4 模型下载与管理

当前 P2 实现：

- 内置一个 Paraformer 中文模型（78 MB），从 GitHub Release 下载，失败时走 ghproxy 回退。
- 下载后用 commons-compress 解压 bz2/tar，只取 model.int8.onnx 与 tokens.txt。
- 模型放在应用内部 files/models/paraformer/，不打包进 APK。
- 目前没有断点续传/SHA-256 校验；弱网失败需要重试。

后续：

- 加 ModelScope/国内镜像、SHA-256、断点续传、Wi-Fi only、剩余空间检查。
- 模型清单化：Paraformer / SenseVoice / Whisper 可选，显示体积和许可证。
- 不要把模型塞进 APK：包体、更新、许可证都会变麻烦。

### 8.5 完全离线能做到什么

- 播放：是。
- ASR：是（当前 sherpa-onnx + Paraformer；whisper.cpp/SenseVoice 作为可选）。
- 翻译：是（Qwen3/ML Kit/Opus-MT），但质量/速度下降。
- 模型下载：需要一次网络。
- 结论：**“几乎本地化”是可行的**；云翻译只是质量增强，不是必需。

---

## 9. 路线图

| 阶段 | 时间 | 交付 | 验收 |
|---|---:|---|---|
| **P0 技术验证** | 1–2 周 | PC 命令行原型：视频 → faster-whisper → 断句 → DeepSeek → SRT | 10 个不同语种/口音视频，人工评估断句/翻译；确定模型和提示词 |
| **P1 播放器 MVP** | 2–3 周 | Android：导入、Media3 播放、加载 SRT、浮层透明度/字号/位置、偏移 | 字幕与画面同步；浮层可调；旋转/后台/PiP 不出错 |
| **P2 端侧 ASR** | 3–4 周 | sherpa-onnx AAR + Paraformer、MediaCodec 音频抽取、VAD、模型下载、生成页 | 中文视频可本地出字幕；模型下载/识别可用；长视频待前台服务 |
| **P3 翻译与校对** | 2–3 周 | DeepSeek 批量/JSON/术语/缓存；字幕编辑器；本地 Qwen 可选 | 翻译可读；错误可改；术语一致；离线可用 |
| **P4 全局悬浮/实时** | 3–4 周 | MediaProjection 采集、流式 ASR、悬浮窗、延迟优化 | 主流视频 App 可用；延迟 < 3 s；明确提示不可采集场景 |
| **P5 发布** | 1–2 周 | 测试、CI、隐私政策、F-Droid/Play 材料、文档 | 可复现构建；许可证齐全；崩溃率达标 |

**最小可用版本（建议对外第一个版本）：P0 + P1 + P2 + P3 的简化版。**  
P4 是另一个产品难度级别，不要和 MVP 绑在一起。

> 当前进度（2026-11-27）：P0 原型完成；P1 完成；P2 完成基础版（sherpa-onnx + Paraformer + 音频抽取 + 模型下载 + SRT 导出 + 13 个测试，见 android/）；前台服务、完整标点恢复、多语言、P3 编辑器、P4 全局悬浮未开始。

### 9.1 团队分工（如果 2 人）

- A：Android/播放器/浮层/UI/权限。
- B：Native/ASR/管线/翻译/质量评估。
- 共同：测试机、字幕规范、提示词迭代。

### 9.2 每周节奏

- 第 1 周：P0 跑通，确定 3 个基准视频。
- 第 2 周：P1 播放器壳 + SRT 浮层。
- 第 3–4 周：端侧 ASR + 模型下载。
- 第 5–6 周：翻译/编辑/导出。
- 第 7–8 周：真机优化、崩溃、发布。

---



## 10. 仓库结构（建议）

~~~text
subflow/
├── android/                 # P1 + P2 基础版（Kotlin + Compose + Media3）
│   ├── app/src/main/java/com/subflow/app/
│   │   ├── data/            # SRT、音频抽取、WAV、ASR、模型下载、DeepSeek
│   │   └── ui/              # 首页、生成、播放、浮层、设置、结果、翻译
│   ├── app/src/test/        # 13 个 JVM 测试
│   └── docs/screenshots/    # 模拟器截图
├── prototype/               # P0 原型（Python：ASR→断句→翻译→SRT）
│   ├── subflow.py
│   ├── test_subflow.py
│   └── requirements.txt
├── docs/                    # 后续：架构、许可证、隐私、测试
└── README.md                # 本方案
~~~

---

## 11. 合规、许可证与“无版权风险”

“无版权风险”要拆成四件事，不能混为一谈：

### 11.1 代码许可证

建议项目本身用 **Apache-2.0**：

- 允许商用、修改、分发；
- 需要保留版权声明、NOTICE、许可证文本；
- 不提供专利报复以外的担保；
- 与 MIT/BSD/Apache 兼容；与 GPL 不兼容（不能把 GPL 代码直接并进来）。

**必须避免：**

- 从 **pyVideoTrans（GPL-3.0）**、**Subtitle Edit（GPL-3.0）**、**mpv（GPL）** 复制代码到 Apache 项目。
- 使用带 **x264/x265** 的 GPL 版 FFmpeg（除非整个项目转 GPL）。
- 把“参考了思路”写成“复制了代码”；接口和算法思想通常不受版权保护，但具体实现受。

**可以用：**

- VideoLingo（Apache-2.0）的算法/提示词思路；复制代码时保留 NOTICE。
- EyeOpener（Apache-2.0）的悬浮窗实现；保留版权与 NOTICE。
- 屏译（Apache-2.0）的采集/浮层思路。

### 11.2 依赖许可证清单

| 依赖 | 许可证 | 义务/注意 |
|---|---|---|
| Media3 / ExoPlayer | Apache-2.0 | 保留 NOTICE |
| whisper.cpp | MIT | 保留版权声明 |
| Whisper 模型权重 | MIT | 保留声明；模型卡另有说明的从其说明 |
| sherpa-onnx | Apache-2.0 | 保留 NOTICE |
| SenseVoiceSmall | Apache-2.0（以模型卡为准） | 发布前再次核对 |
| Silero VAD | MIT | 保留声明 |
| Qwen3 模型 | Apache-2.0 | 保留声明；注意模型卡使用条款 |
| llama.cpp | MIT | 保留声明 |
| FFmpeg / ffmpeg-kit-min 8.1.7（dev.ffmpegkit-maintained） | LGPL-3.0 / FFmpeg LGPL-2.1+ | **已接入 AudioExtractor**（2026-12-01）：动态加载、可替换、提供源码/获取方式、保留 NOTICE；**不要启用 GPL 组件** |
| libVLC（若使用） | LGPL-2.1 | 动态链接、声明、可替换 |
| ML Kit | 闭源免费 | 不是开源；F-Droid 构建需移除；遵守 Google 条款 |
| DeepSeek API | 商业服务条款 | 不构成代码许可证；注意数据/内容政策 |

**LGPL 的实操建议：**

- 用独立 .so/AAR 动态加载，不与 LGPL 代码静态链接成不可替换的整体。
- 在“关于/开源许可”里列出组件、版本、源码地址。
- 提供重新链接/替换库的说明；保留所有版权声明。
- 最稳妥：只把 FFmpeg 用于**音频抽取**的 LGPL 构建；视频播放交给系统 MediaCodec。

### 11.3 内容版权

- 隐私政策见根目录 `PRIVACY.md`，App 内「设置 → 关于与许可」也有同一份说明。
- 只处理用户自己拥有/有权使用的视频。
- 不内置影视资源、不提供下载/解析/去 DRM 功能。
- 不内置盗版字幕库；术语库由用户自己维护。
- 如果做“分享字幕”，只分享用户自己生成的字幕文本，并提示不得用于侵权传播。
- 应用商店/开源页面写清楚“用户对输入内容负责”。

### 11.4 专利与平台风险

- AAC、HEVC/H.265、AV1 等编解码可能涉及专利池；**版权许可不等于专利许可**。使用系统 MediaCodec 通常由设备厂商承担相应许可；自行打包 FFmpeg 编码器时风险更高。
- 商用发布前，建议做一次专利/许可证尽调；这不是法律意见。
- Google Play 对悬浮窗、前台服务、媒体投影、通知使用权有专门政策；上架前逐条核对。
- F-Droid 要求完全 FOSS：ML Kit、部分云服务 SDK 不能进主构建，可做 **libre flavor**（仅本地模型）。

### 11.5 一个现实的目标

不要承诺“零风险”，而是承诺：

- **许可证清晰、可复现构建、NOTICE 完整；**
- **不碰 DRM、不内置侵权内容；**
- **云端功能显式开关、隐私政策透明；**
- **用户内容责任明确。**

这已经是开源项目里很高的合规标准了。

---

## 12. 风险与对策

| 风险 | 影响 | 对策 |
|---|---|---|
| ASR 在音乐/噪声/口音下错误多 | 字幕不可用 | VAD、可选人声分离、提供高精度模式、编辑器兜底 |
| 长视频发热/耗电/耗时 | 用户放弃 | 分段、快速模式、充电/Wi-Fi 约束、后台通知、断点续跑 |
| 冷门格式播不了 | “各种格式”不成立 | Media3 + FFmpeg 音频兜底；明确支持列表；必要时 libVLC/转码 |
| 系统音频采集被禁 | 实时模式失效 | 明确提示；以文件模式为主；不承诺所有 App |
| 翻译变长导致超速 | 阅读困难 | 二次排版、CPS 约束、LLM 压缩重试、人工编辑 |
| 模型下载失败/空间不足 | 首次体验差 | 断点续传、镜像、校验、空间预检、错误提示 |
| GPL 污染 | 无法闭源/上架 | CI 做许可证扫描；代码评审；依赖白名单 |
| 悬浮窗遮挡/误触 | 体验差/系统限制 | 窄条、靠边、穿透模式、maximumObscuringOpacity 适配 |
| 范围膨胀 | 延期 | 严格按 P0–P3；实时外挂单独里程碑 |
| 应用商店审核 | 下架 | 隐私政策、权限说明、前台服务声明、悬浮窗用途说明 |

---

## 13. 快速开始（P0 原型）

仓库里的 **prototype/subflow.py** 是“先验证效果”的命令行版本：

- 输入：任意视频/音频；
- 音频：ffmpeg 抽 16 kHz 单声道；
- ASR：faster-whisper 词级时间戳；
- 断句：纯 Python，可单测；
- 翻译：DeepSeek JSON 批量；
- 输出：源字幕、中文字幕、双语字幕、JSON、可选 ASS。

### 13.1 环境

- Python **3.10–3.12**（3.14 可能没有 ctranslate2 轮子）。
- 系统安装 **ffmpeg** 并加入 PATH。
- 可选：NVIDIA GPU（faster-whisper 会快很多）。

~~~bash
cd prototype
py -3.11 -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
~~~

### 13.2 先跑不依赖模型的演示

~~~bash
python subflow.py demo --outdir demo_out
~~~

会生成 **demo.source.srt**、**demo.zh.srt**、**demo.bilingual.srt**、**demo.zh.ass** 和 **demo.json**，用来检查断句/换行/时间轴。

### 13.3 跑真实视频

~~~bash
set DEEPSEEK_API_KEY=sk-xxxx
python subflow.py run "D:\videos\movie.mkv" --outdir out --model small --translate
~~~

或者：

~~~bash
python subflow.py run movie.mkv --outdir out --model small --translate --api-key sk-xxxx
~~~

常用参数：

- **--model**：tiny/base/small/medium/large-v3。
- **--language**：en/ja/ko…；不填自动检测。
- **--max-width**：每行显示列宽，36 ≈ 18 个汉字。
- **--max-dur / --min-dur**：单条最长/最短秒数。
- **--glossary 人名=译名**：可重复。
- **--ass**：额外输出 ASS。
- **--opacity**：ASS 背景透明度 0–1。

### 13.4 测试

~~~bash
python -m unittest -v test_subflow.py
~~~

当前 7 个用例覆盖：基本断句、长句拆分、不重叠、换行、SRT 时间格式、时间戳进位、文本清理。

### 13.5 原型的边界

- 用的是桌面 **faster-whisper**，不是安卓 whisper.cpp；速度/内存不能直接代表手机。
- 没有 GUI、没有断点续跑、没有说话人分离。
- 翻译只做一遍，没有反思/二次润色；生产版建议加“校验 + 重试 + 术语库”。
- ASS 只做基础样式；复杂特效需要 libass。
- 这是“验证算法和提示词”的工具，不是最终 App。

### 13.6 Android 已实现：P1 + P2 基础版

工程在 **android/**，已经能完成一条完整链路：

~~~text
选择视频 → MediaCodec 提取音轨（16 kHz 单声道）
        → 能量 VAD + 相邻片段合并
        → sherpa-onnx + Paraformer 本地识别
        → 断句/时间轴 → 播放器浮层
        → 可选 DeepSeek 翻译
~~~

已实现：

- SAF 选择本地视频，Media3/ExoPlayer 播放；支持文件管理器 ACTION_VIEW。
- **手机端离线 ASR**：sherpa-onnx AAR + Paraformer 中文模型，完全本地，不上传音频。
- 音频抽取：MediaExtractor + MediaCodec → 16 kHz 单声道 WAV；自带线性重采样。
- 简单能量 VAD + 相邻片段合并；断句优先保持两行内。
- 字幕浮层：文字透明度、背景透明度、字号、顶部/底部、±10 秒偏移、原文/译文/双语。
- 生成结果可导出 SRT（系统文件选择器，无需存储权限）。
- ASR 结果自动补句末标点，避免整段无标点。
- 模型管理：应用内下载约 78 MB 模型（GitHub / ghproxy 回退），解压后离线使用。
- DeepSeek 批量翻译：每批 15 条，JSON 严格对应 id，保留原时间轴；Key 只在内存中使用。
- 13 个 JVM 单元测试全部通过。
- APK 约 67 MB（arm64-v8a + x86_64；模型不打包）。

构建（JDK 17+，Android SDK 37）：

~~~bash
cd C:\subflow
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
~~~

产物：**android/app/build/outputs/apk/debug/app-debug.apk**。

> Windows 中文路径下，AGP 9.5 的单元测试 worker 会出现 ClassNotFoundException。当前用 ASCII junction **C:\subflow → D:\字幕生成\android** 构建；源码仍在工作区。换机器构建时，把工程放到纯英文路径即可，或自行创建 junction。

当前限制（下一步）：

- 当前只接了中文 Paraformer；英文/日文/韩文可加 SenseVoice 或 Whisper 模型选择。
- ASR 输出没有标点，可读但不够像影视字幕；需要标点恢复/二次润色。
- VAD 是简单能量阈值；音乐、噪声、远场需要更好的 VAD。
- 生成任务还在页面内，长视频需要前台服务 + 断点续跑。
- 还没有系统级悬浮窗和字幕编辑器。

截图与更详细的工程说明见 **android/使用说明.md**。

---

## 14. 参考资料

**现成项目**

- VideoLingo：https://github.com/Huanshere/VideoLingo
- pyVideoTrans：https://github.com/jianchang512/pyvideotrans
- auto-subtitle-generator：https://github.com/Serkali-sudo/auto-subtitle-generator
- EyeOpener：https://github.com/zt-Fang/EyeOpener-Translator
- 屏译 overlay-translator：https://github.com/ciddwd/overlay-translator
- Mimi：https://github.com/yuxino/Mimi

**引擎/库**

- whisper.cpp：https://github.com/ggerganov/whisper.cpp
- sherpa-onnx：https://github.com/k2-fsa/sherpa-onnx
- Silero VAD：https://github.com/snakers4/silero-vad
- Media3：https://developer.android.com/media/media3
- ffmpeg-kit-maintained：https://github.com/ffmpegkit-maintained/ffmpeg
- llama.cpp：https://github.com/ggerganov/llama.cpp
- Qwen3：https://github.com/QwenLM/Qwen3
- ML Kit 翻译：https://developers.google.com/ml-kit/language/translation

**平台文档**

- AudioPlaybackCapture：https://developer.android.com/media/platform/av-capture
- 前台服务类型：https://developer.android.com/develop/background-work/services/fgs/service-types
- 16 KB page size：https://android-developers.googleblog.com/2025/07/transition-to-16-kb-page-sizes-android-apps-games-android-studio.html
- DeepSeek 模型与价格：https://api-docs.deepseek.com/zh-cn/quick_start/pricing/
- DeepSeek JSON 输出：https://api-docs.deepseek.com/zh-cn/guides/json_mode

---

## 15. 建议的下一步

1. **今天就能做：** 用 **prototype/subflow.py** 跑 3 个不同类型的视频（英剧、日漫、访谈），看断句和翻译是否达标；同时装 EyeOpener 体验实时延迟。
2. **本周做决策：** 主形态选 **A（内置播放器）** 还是 **C（全局外挂）**。除非明确要做在线视频，否则选 A。
3. **下一周开工：** 建 Android 工程，先只做 P1：Media3 播放 + 读取 SRT + 可调透明度浮层。不要一上来接 ASR。
4. **P2 已接 sherpa-onnx + Paraformer**；下一步加 SenseVoice/Whisper 做多语言与高精度，并做标点恢复。
5. **发布前：** 做许可证扫描、NOTICE、隐私政策、真机测试矩阵。

> 如果只记一句话：**先把“字幕文件”做对，再把“浮层”做美；实时外挂是第二个产品，不是第一版功能。**
