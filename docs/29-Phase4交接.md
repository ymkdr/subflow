# Phase 4 交接（2026-11-30）

> 新对话先读这份，再读 11/14/22。Phase 3 已关闭，下一步 Phase 4。

## 1. 当前状态

- 版本：`0.4.0-dev`（versionCode 6），debug 标准包已装到 PKC110；
- 最新代码：SF-403 提交（系统悬浮字幕）；
- JVM 测试：144 个全绿；lint 无 error；仪器测试 StreamingSmokeTest / MultilingualStreamingSmokeTest 通过；
- 质量门禁：`tools/verify.ps1`（SF-505），不跑 connected 测试；
- Phase 1/2/3 已完成；**Phase 4 ✅ 4/5 收口（SF-403/401/404/402；SF-405 转后续）**；Phase 5 已启动（SF-505 门禁）；轨道 B 未开始。

## 2. Phase 3 交付与已知限制

已完成：

- SF-301 英文标点/断句；
- SF-302 编辑器：播放器/结果页改时间、文字、合并、按播放头拆分；字幕项目按 URI 持久化，首页「最近字幕」跨重启打开；
- SF-303 内置自动术语：自动候选 + 一次模型调用提取译名 + 注入翻译；可开关；
- SF-304 翻译：邻句上下文、口语化、称呼一致、长度约束；
- SF-305 黄金语料：`tools/golden/run_jsut10.py`，10 条 JSUT，CER 3.1%；
- SF-306 导出：原文/译文/双语；
- SF-308 强背景音提示。

已知限制（不阻塞 Phase 4）：

- SF-303 ASR 侧专名替换未做；自动术语只影响译文；
- SF-307 密集游戏播报 Silero 会漏句；强背景音只适合稀疏人声；
- SF-304 没有真实 Key 的主观 A/B；
- 项目只按 URI 匹配，移动/隐私相册/压缩包后的指纹重连在轨道 B B48；
- **没有后台播放/锁屏控制**，只有前台播放；Track B B04 已登记，建议优先；
- 已有 B 站式自动收起控制层（点屏幕显示，3.5 s 收起为底边细进度条）；屏幕方向尊重系统自动旋转锁；
- 控制层没有“上一集/下一集”，只有 ±10 秒；真上下集要等 B19/B47；
- 退桌面后音频会继续，但**不是真正的后台播放**（无前台服务/MediaSession/锁屏控制）；B04 负责；
- PiP 小窗未做（B08），系统悬浮字幕未做（Phase 4 SF-403）；两者权限不同，见 30。

## 3. Phase 4 任务

路线图：SF-401–405。顺序：

1. **SF-403 悬浮窗 + 权限** ✅（2026-11-30）：可拖动字幕浮层，`SYSTEM_ALERT_WINDOW` + `specialUse` 前台服务，点字幕暂停/继续，通知栏暂停/关闭；位置按屏幕比例持久化；
   - 新增：`service/OverlaySubtitleService.kt`、`ui/OverlayScreen.kt`、`data/OverlayClock.kt`、`data/OverlayConfig.kt`、`data/OverlayHub.kt`；
   - 真机：桌面/哔哩哔哩上层显示、拖动、暂停/恢复、停止均验证；
   - 不做：PiP（B08）、外部播放器进度读取（不可行）；

2. **SF-401 系统音频/屏幕捕获** ✅（2026-11-30）：`SystemAudioService`（FGS `mediaProjection`，先 startForeground 再 getMediaProjection，注册 Callback，Android 14+ token 单次）+ `SystemAudioRecorder`（AudioPlaybackCapture → 48k 立体声 → 16k 单声道 WAV，5 s 回填头）+ `CaptureScreen`；
   - `GenerationService` 新增 `wavPath`，跳过抽轨直接识别；
   - 真机：哔哩哔哩 39.3 s → 8 段 / 10 条中文，翻译 0 失败；
   - 已知：录完再识别，时间轴从录制起点算；受保护/通话/禁采 App 静音；每次录制都要重新授权；
   - 录制结果自动存为 `capture` 项目，可在 SF-403 悬浮字幕里选中后配合重播使用（首页不列这类项目）；
3. **SF-404 延迟/同步** ✅：悬浮字幕页「4 · 字幕同步」+ 通知栏「字幕早/晚 0.5s」，实时生效并写入 `OverlayConfig.delayMs`；
4. **SF-402 流式 ASR**（✅ 中/日/英：引擎 + 录制页预览 + 跨 App 实时浮层）：25 MB streaming-zipformer；`StreamingSessionCore` + `SherpaStreamingRecognizer` + `LiveCaptionEngine`；真机 5.6 s → 161 ms、首字 21 ms；`modelType` 必须 `zipformer`、`OnlineRecognizer` 的 AssetManager 必须 null；跨 App 浮层实时显示已完成；中文用 25 MB 模型，日/英用 340 MB 多语模型，均按需下载、不内置、不在安装时下载（`LiveModelSelection`，见 `31`）；
5. **SF-405 FFmpeg 兜底**（◐ 评估后暂缓；**2026-12-01 已在 Phase 5 接入音频提取主路径**）：已加「手机不支持该音轨编码」的可行动提示 + 单测；FFmpeg 引入条件见 `32-SF405-FFmpeg评估与决定.md`。

每项都要：build + test + lint + 真机 demo + 文档。

## 4. 关键代码位置

- `android/app/src/main/java/com/subflow/app/service/GenerationService.kt`：前台服务/通知/阶段；
- `service/OverlaySubtitleService.kt`：SF-403 系统悬浮窗（独立 FGS + WindowManager）；
- `ui/OverlayScreen.kt`：悬浮字幕设置页（权限/项目/样式/位置）；
- `data/OverlayClock.kt`：浮层计时 + 延迟查表（SF-404 扩展点）；
- `data/OverlayConfig.kt`：悬浮窗设置持久化；
- `service/SystemAudioService.kt`：SF-401 系统音频采集（FGS mediaProjection）；
- `data/SystemAudioRecorder.kt`：AudioPlaybackCapture → 16 kHz WAV；
- `ui/CaptureScreen.kt`：录制页（授权/时长/电平/停止）；
- `data/CaptureHub.kt`：录制状态；
- `data/AudioExtractor.kt`：音轨抽取、30 s 看门狗；
- `data/GenerationHub.kt` / `GenerationStore.kt`：状态/断点；
- `ui/PlayerScreen.kt`：Media3 播放/字幕浮层/编辑/导出；
- `ui/GenerateScreen.kt`：生成进度/取消/已保存项目选择；
- `data/TranslationClient.kt`：翻译/术语/上下文；
- `data/SubtitleProjectStore.kt`：字幕项目持久化（URI 级）；
- `tools/golden/run_jsut10.py`：黄金语料回归。

## 5. 构建/设备

```powershell
cd C:\subflow
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
# APK: C:\subflow\app\build\outputs\apk\debug\app-debug.apk
# dist: D:\字幕生成\dist\当前版本\SubFlow-0.4.0-dev-latest.apk
# adb: C:\Users\<user>\AppData\Local\Android\Sdk\platform-tools\adb.exe
```

- `C:\subflow` 是指向 `D:\字幕生成\android` 的 junction，不要往 C: 写数据；
- 设备 PKC110，序列号 `<device-serial>`；
- 模型：`D:\字幕生成\.tmp-models\sensevoice`；Silero：`.tmp-spike\silero_vad.onnx`；
- Python：`C:\Users\<user>\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\python\python.exe`。

## 6. 约束

- 不写“准确率达标”；in-domain 仍无日文参考；
- 任何 Key 不进代码/APK/文档；
- 推送需项目所有者确认；
- 每轮更新 11/14/22/04/08；
- dist 每次出包更新当前版本，旧包归档。

## 6.5 2026-11-30 追加要求

- **声明**：当前播放器/控制层/设置页是原型，轨道 B 可以大幅重写，不承诺兼容旧 UI；
- **B04 后台播放**：MediaSessionService + 通知/锁屏控制 + 音频焦点 + 后台播放按钮；
- **B08 PiP**：播放页小窗按钮；PiP 不需要 SYSTEM_ALERT_WINDOW；
- **SF-403 悬浮字幕**：才需要系统悬浮窗权限；
- **B51 底部导航**：首页/最近/媒体库/设置；
- **B52 设置分层**：API 配置进“翻译服务”二级页，不放在设置第一层。
- 详见 30-播放器与信息架构改版.md。

## 7. 轨道 B 优先项（Phase 5 之后）

1. **B04 后台播放 + 通知/锁屏控制**（用户 2026-11-30 明确提到）；
2. B48–B50/B30 媒体库核心：指纹、项目列表、收藏、多播放列表、历史；
3. B31–B47 播放器 UI/视觉。

## 8. 需要项目所有者手动

- 用真实 Key 翻一条 1–3 分钟视频，确认语气/称呼；
- 试三种导出模式；
- 杀 App 后从「最近字幕」打开，确认字幕/编辑还在；
- 后台播放目前没有，不要按“锁屏继续播放”验收。