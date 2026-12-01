# Phase 5 交接（2026-11-30）

> 新对话做 Phase 5 先读这份，再读 08 / 11 / 14 / 22。Phase 4 已按 4/5 收口。

## 1. 当前状态

- 版本：`0.4.0-dev`（versionCode 6），debug 标准包装在 PKC110；
- 最新提交：SF-501 本机基线（2026-11-30，测试 + 证据 + 文档）；更早为 `264a891`（播放失败提示与数字标题修复）；
- JVM 测试：**144 个全绿**；lint 无 error；`tools/verify.ps1` 一条命令可复跑；
- Phase 1/2/3 完成；**Phase 4 4/5 收口**；**Phase 5 进行中**：SF-505 门禁、SF-501 基线、**SF-502d 翻译并发**、**SF-502b FFmpeg 提取**（30 分钟 51.1 s）；轨道 B 未开始，已决定做全量（Phase 5 之后）。

## 2. Phase 4 交付与遗留

已完成：

- **SF-403 悬浮字幕**：`SYSTEM_ALERT_WINDOW` + `specialUse` 前台服务；拖动/点按暂停/通知栏；位置按屏幕比例持久化；
- **SF-401 系统音频**：MediaProjection + AudioPlaybackCapture；真机录哔哩哔哩 39 s → 10 条；结果存为 capture 项目，可在悬浮字幕里选；
- **SF-404 同步**：±0.1/0.5 s 偏移、时间轴 ±1 分/±10 秒；实时模式无需对时；
- **SF-402 流式**：中文 25 MB；日/英 340 MB 多语模型**按需下载**（不内置、不随安装下载）；录制时跨 App 实时字幕；真机日语 13.96 s→1.28 s；
- **SF-405（已接入）**：社区维护版 `ffmpeg-kit-min 8.1.7`（`third_party/`）2026-12-01 作为音频提取主路径接入，FFmpeg 优先、MediaCodec 兜底；release 约 +15 MB；
- **附加**：模型管理页（查看/下载/删除，4 个模型总占用 654 MB）、`tools/verify.ps1` + GitHub Actions 工作流。

已知限制：

- 实时字幕只支持中/日/英；「自动」不支持实时；流式文本无标点/ITN；
- 录制字幕时间轴从录制起点算，需手动对齐（已有时间轴按钮）；
- 外部 App 的 VIEW 打开若发送方不带读授权，会提示重新选择（正常文件管理器会带）；
- 项目仍只按 URI 匹配，指纹/播放列表在轨道 B。

## 3. 环境与设备（重要）

- 源码：`D:\字幕生成`；Android 工程：`D:\字幕生成\android`；构建走 `C:\subflow` junction；
- 设备：PKC110，序列号 `<device-serial>`；adb：`C:\Users\<user>\AppData\Local\Android\Sdk\platform-tools\adb.exe`；
- 权限现状：悬浮窗 allow、RECORD_AUDIO granted；`READ_MEDIA_VIDEO/AUDIO` **未授权**（应用走选择器，按需申请）；
- 已装模型：Paraformer 78 MB、SenseVoice 228 MB、中文流式 25 MB、多语流式 340 MB（总计约 654 MB）；
- **adb shell 不能 `pm grant` / `appops set`**（uid 2000 无权限），要授权只能走 UI；
- **不要跑 `connectedDebugAndroidTest`**：会卸载应用、清空私有数据（2026-11-30 事故）；用 `assembleDebugAndroidTest` + `adb install` + `am instrument`；
- 录屏授权流程：开始录制 →「下一步」→ 系统「选择要分享的应用」→ 选目标 App → 立即开始（按次有效）；
- 自动旋转：哔哩哔哩启动会把系统 `accelerometer_rotation` 置 1；SubFlow 不改系统设置，播放器跟随系统锁；
- 模型下载源：hf-mirror 优先、huggingface 兜底；任何 Key 不进代码/文档。

## 3.5 项目所有者决定（2026-11-30）

- **轨道 B 做全量**，不裁剪：B04 后台播放、B08 PiP、B51 底部导航、B52 设置分层、B13/B16 首页与视觉、B48–B50/B30 媒体库核心、B31–B47 播放器基线；
- 仍然排在 **Phase 5 之后**；按批次推进，首批建议 B04 + B08（各约 1 人日，验收 10 分钟）；
- 轨道 B 全量文档估算 26–33 人日；项目所有者只需做视觉方向拍板、每批 20–30 分钟试用与发布决策。
- **2026-12-01 项目所有者再次提醒**：界面布局与 App 层次（B51/B52/B13/B16/B31–B47）不要忘；仍排在 Phase 5 之后。

## 4. Phase 5 下一步（建议顺序）

1. ~~**SF-501 本机基线**~~ ✅ 2026-11-30（只有 PKC110）：
   - 30 分钟 1080p 视频：**209.2 s**（音轨 **150.9 s** + ASR **56.8 s**），351 条 cue，PSS 峰值 **512 MB**，CPU 最高 **73.8 °C**，SKIN 39.4 °C，热状态 1；USB 供电下净耗 14 mAh；
   - 实时字幕 10 分钟：**0 丢块**；多语 340 MB 模型 CPU 60.7% / PSS 667→632 MB / 最高 64.3 °C；中文 25 MB 模型 CPU 27.2% / PSS 308 MB；浮层 janky <1%；
   - 证据：`docs/evidence/sf501/SF-501-本机基线-2026-11-30.md`；多机型矩阵等有设备再做；
   - **最大热点是音轨提取（72%），不是 ASR**；
2. **SF-502 性能/发热**：FFmpeg 接入，30 分钟 **51.1 s**、真实 content:// 23:28 **3.4 min**；取消闪退已修；剩 cue diff/低端 PSS；见 `34-SF502性能与发热计划.md`；
3. **SF-503 可访问性**：首轮完成（首页 1.3×、触控、对比度）；待全页面/TalkBack，见 `35-SF503可访问性清单.md`；
4. **SF-504 隐私/许可**：应用内“关于与许可”完成（隐私说明、第三方清单、LGPL 全文）；根目录 `PRIVACY.md`；
3. **SF-503 可访问性**：字号缩放、对比度、触控 ≥48dp；
4. **SF-504 隐私/许可**：LGPL/第三方清单、隐私说明；
5. **SF-506 发布**：标准包 + 离线包；推送 GitHub 需项目所有者确认；
6. SF-502c：真实 content:// 复测、cue 逐条 diff、低端机 PSS；轨道 B B38 方向锁仍属轨道 B。

## 5. 命令

```powershell
powershell -File D:\字幕生成\tools\verify.ps1
cd C:\subflow; .\gradlew.bat :app:assembleDebug
# APK: C:\subflow\app\build\outputs\apk\debug\app-debug.apk
# dist: D:\字幕生成\dist\当前版本\SubFlow-0.4.0-dev-latest.apk
# SF-501 本机基线（不跑 connected 测试）：
powershell -File D:\字幕生成\tools\sf501-baseline.ps1
python D:\字幕生成\tools\sf501-chart.py
```

## 6. 约束

- 不写“准确率达标”；in-domain 仍无日文参考；
- 任何 Key 不进代码/APK/文档；
- 真机测试不得修改用户持久化数据（尤其不要 connected 测试）；
- 推送前需项目所有者确认；
- 每轮更新 11/14/22/04/08。

## 7. 新对话第一条消息（直接复制）

```text
读 D:\字幕生成\docs\33-Phase5交接.md、08-新对话交接.md、22-进度看板.md、11-路线图.md、14-当前状态.md。
Phase 4 已 4/5 收口，Phase 5 的 SF-501 本机基线已完成（见 docs/evidence/sf501）；
下一步 SF-502：先查音轨提取（占 30 分钟任务 72%），再做性能/发热；
SF-405 已接入（音频提取主路径）；轨道 B 仍排在 Phase 5 之后。
```
