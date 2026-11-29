# 安装包目录

最后更新：2026-11-28

> **只装「当前版本」里的，历史版本仅用于回退。**

## 当前版本（推荐）

| 文件 | 大小 | 用途 |
|---|---|---|
| **SubFlow-0.3.1-latest.apk** | 84.6 MB | **首选**。首次使用需下载模型（中文 78 MB / 多语言 228 MB）；已含内置文件选择器 |
| SubFlow-0.3.1-offline-latest.apk | 313.5 MB | **离线版，内置多语言模型**（中/日/英/韩/粤），装上即用，不下载任何模型 |
| （暂无） | 43.4 MB | 发布用，**未签名，不能直接安装**（需要签名后才能分发） |

## 怎么选

- 能正常上网 → 用 `SubFlow-0.3.1-latest.apk`；
- 手机下载模型很慢/没网 → 用 `SubFlow-0.3.1-offline-latest.apk`；
- 看日剧/英语又不想下载 → **必须用离线版**；标准版仍要下 228 MB 多语言模型；
- 只存中文 → 标准版下 78 MB 中文模型即可，包体更小。

## 这一版有什么

- 日/英/中识别（SenseVoice）、自动翻译（DeepSeek 等）、字幕浮层；
- 后台生成（锁屏/切后台继续）+ **断点续传**（被杀后继续）；
- 取消/重试、可读的错误提示；
- **内置文件选择器**：不依赖系统「文件」应用（解决华为 HarmonyOS 崩溃）；
- 下载国内镜像、断点续传、大小校验。

## 历史版本（只用于回退）

| 文件 | 说明 |
|---|---|
| subflow-0.2.1-debug.apk | Phase 0 基线，仅中文 ASR |
| subflow-0.3.0-debug.apk | 0.3.0 最早构建 |
| subflow-0.3.0-20261128-debug.apk / -offline-debug.apk | 当日中间构建 |
| subflow-0.3.0-pickerfix-debug.apk | 仅把系统选择器换成 GET_CONTENT（华为仍崩） |
| subflow-0.3.0-builtinpicker-debug.apk | 内置选择器首个构建（旧 latest） |
| SubFlow-0.3.0-offline-chinese-only.apk | 旧离线版：只内置中文模型（155.7 MB） |
| SubFlow-0.3.0-latest-before-sensevoice-offline.apk | 加多语言离线包之前的标准版 |
| subflow-0.3-offline-debug.apk | 旧离线包（189.5 MB） |

## 发布约定（2026-11-28 定）",
"",
"- **每个版本固定两个安装包**：标准版（联网下载模型）+ 离线版（内置模型）；",
"- 两个包**功能完全一致**，唯一差别是模型是否自带；",
"- 文件选择统一走**内置选择器**，系统选择器只作兜底；",
"- 标准版命名 `SubFlow-<版本>-latest.apk`，离线版 `SubFlow-<版本>-offline-latest.apk`。",
"",
"## 命名约定（以后照这个来）

```text
dist/
  当前版本/   SubFlow-<版本>-latest.apk             标准版（永远只放最新一个）
              SubFlow-<版本>-offline-latest.apk     离线版
              SubFlow-<版本>-release-unsigned.apk   发布用
  历史版本/   按 版本-日期-类型 命名，只增不改
```

新包产出时：先更新「当前版本」，把旧的移到「历史版本」，不要同时留两个 latest。