# SF-405 FFmpeg 兜底：评估与决定

日期：2026-11-30
状态：**评估完成，暂缓引入 FFmpeg；先做可行动的错误提示**（◐）。

---

## 1. 需求

`AudioExtractor` 走 `MediaExtractor + MediaCodec`：只要系统提供音轨解码器就能提音轨。
现实里冷门容器/编码（AC-3、DTS、部分 AVI/RMVB、个别 MKV 音轨）在国产 ROM 上没有解码器，当前表现为 `createDecoderByType` 抛错，用户只看到一句笼统失败。

## 2. 候选方案

| 方案 | 体积 | 风险 |
|---|---:|---|
| ffmpeg-kit（官方已停止维护） | +30–80 MB/ABI | 依赖停更、16 KB 对齐与 targetSdk 37 兼容性未知 |
| 自编译最小 FFmpeg（仅 ac3/dts/aac + 解复用） | +8–20 MB | 需自己维护 NDK 构建、许可证清单 |
| 按需下载 so | 0（首装） | 下载/校验/存放/ABI 匹配复杂度，且首次仍不可用 |
| 引导用户转码 | 0 | 体验差，但零包体与合规成本 |

## 3. 决定

**本轮不引入 FFmpeg。** 理由：

1. Phase 4 的 12 人日里，SF-405 的收益只覆盖「冷门格式」，而核心外语视频 99% 是 MP4/WebM + AAC/Opus；
2. ffmpeg-kit 已停维护，直接引入会把 16 KB 对齐、targetSdk 37、许可证三件事一起压到 Phase 5；
3. 按需下载 native 库会把「首次可用」变成「先下载才能用」，和 SF-401/403 的体验冲突。

## 4. 本轮已做（可验证）

- 新增 `UnsupportedAudioFormatException`：`MediaCodec.createDecoderByType` / `configure` 失败时明确区分「没有解码器」与「没有音轨」；
- `UserError` 映射为：「这个视频的音轨用了手机不支持的编码（常见于 AC-3 / DTS 的 MKV）。可以先换成 H.264 + AAC 的 MP4，或等 FFmpeg 兜底」；
- 单测 `unsupportedAudioCodecHasActionableMessage`。

## 5. 何时重新评估

- 收到至少 3 个真实「无法生成」的冷门格式样本；
- Phase 5 真机矩阵确认目标 ROM 缺哪些 codec；
- 或者 Phase 5 之后有明确的「内置播放器 + 内置字幕」需求，FFmpeg 还能顺带补播放兼容性。

## 6. 若要做，验收口径

1. 包体增量 ≤ 20 MB（release arm64）；
2. 16 KB 页对齐、lint 无 error；
3. AC-3/DTS 样本能提音轨并出字幕；
4. 不引入对现有 MP4 路径的回归（132+ 测试全绿）。
