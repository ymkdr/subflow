# 安装包目录

最后更新：2026-11-29

> **只装「当前版本」里的，历史版本仅用于回退。**

## 当前版本（开发快照）

当前是 **0.4.0-dev**，Phase 3 还没收尾，属于开发包，不是正式发布版。

| 文件 | 大小 | 用途 |
|---|---|---|
| **SubFlow-0.4.0-dev-latest.apk** | 91.0 MB | **测试首选**。首次使用需下载模型（中文 78 MB / 多语言 228 MB） |
| SubFlow-0.4.0-dev-offline-latest.apk | 330.9 MB | **离线版，内置多语言模型**（中/日/英/韩/粤），装上即用 |
| （暂无） | — | 发布用未签名包，Phase 3 收尾后再出 |

## 怎么选

- 能正常上网 → 用 `SubFlow-0.4.0-dev-latest.apk`；
- 手机下载模型很慢/没网 → 用 `SubFlow-0.4.0-dev-offline-latest.apk`；
- 看日剧/英语又不想下载 → 必须用离线版；
- 只存中文 → 标准版下 78 MB 中文模型即可。

## 这一版有什么（相对 0.3.1）

- SF-307 强背景音模式（Silero VAD，默认仍能量 VAD）；
- SF-301 英文句号/问号/感叹号断句，cue 上限放宽到 10 秒；
- SF-302 字幕编辑器：播放器/音频结果页调时间、改原文/译文、合并、按播放头拆分；
- SF-303 内置自动术语（可在翻译设置里关闭）；
- 跨视频字幕沿用修复、生成页返回不弹回、首页后台生成卡片、取消按钮；
- 音轨解码看门狗，避免无限卡住；
- 阶段耗时日志 `stage=audio/asr/translate`。

## 历史版本（只用于回退）

| 文件 | 说明 |
|---|---|
| SubFlow-0.3.1-latest-before-phase3.apk | Phase 2 收尾版标准包（SF-307 之前） |
| SubFlow-0.3.1-offline-latest-before-phase3.apk | Phase 2 收尾版离线包 |
| subflow-0.2.1-debug.apk | Phase 0 基线，仅中文 ASR |
| subflow-0.3.0-debug.apk | 0.3.0 最早构建 |
| subflow-0.3.0-20261128-debug.apk / -offline-debug.apk | 当日中间构建 |
| subflow-0.3.0-pickerfix-debug.apk | 仅把系统选择器换成 GET_CONTENT（华为仍崩） |
| subflow-0.3.0-builtinpicker-debug.apk | 内置选择器首个构建 |
| SubFlow-0.3.0-offline-chinese-only.apk | 旧离线版：只内置中文模型 |
| SubFlow-0.3.0-latest-before-sensevoice-offline.apk | 加多语言离线包之前的标准版 |
| subflow-0.3-offline-debug.apk | 旧离线包 |

## 发布约定（2026-11-28 定）

- **每个版本固定两个安装包**：标准版（联网下载模型）+ 离线版（内置模型）；
- 两个包**功能完全一致**，唯一差别是模型是否自带；
- 文件选择统一走**内置选择器**，系统选择器只作兜底；
- 标准版命名 `SubFlow-<版本>-latest.apk`，离线版 `SubFlow-<版本>-offline-latest.apk`。

## 命名约定

```text
dist/
  当前版本/   SubFlow-<版本>-latest.apk             标准版（永远只放最新一个）
              SubFlow-<版本>-offline-latest.apk     离线版
              SubFlow-<版本>-release-unsigned.apk   发布用
  历史版本/   按 版本-日期-类型 命名，只增不改
```

新包产出时：先更新「当前版本」，把旧的移到「历史版本」，不要同时留两个 latest。

0.4.0-dev 是开发快照；Phase 3 收尾并做真机冒烟后，再升正式版本号、出未签名发布包。
