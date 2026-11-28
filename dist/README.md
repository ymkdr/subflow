# 安装包目录

最后更新：2026-11-28

> **只装「当前版本」里的，历史版本仅用于回退。**

## 当前版本（推荐）

| 文件 | 大小 | 用途 |
|---|---|---|
| **SubFlow-0.3.0-latest.apk** | 84.7 MB | **首选**。首次使用需下载模型（中文 78 MB / 多语言 228 MB）；已含内置文件选择器 |
| SubFlow-0.3.0-offline-latest.apk | 155.7 MB | 离线版，内置**中文**模型，不需要下载；日剧/英语仍需另下多语言模型 |
| SubFlow-0.3.0-release-unsigned.apk | 43.4 MB | 发布用，**未签名，不能直接安装**（需要签名后才能分发） |

## 怎么选

- 能正常上网 → 用 `SubFlow-0.3.0-latest.apk`；
- 手机下载模型很慢/没网 → 用 `SubFlow-0.3.0-offline-latest.apk`；
- 只想看中文视频 → 离线版够用；
- 要看日剧/英语 → 两个版本都需要再下载多语言模型（228 MB）。

## 这一版有什么

- 日/英/中识别（SenseVoice）、自动翻译（DeepSeek 等）、字幕浮层；
- 后台生成（锁屏/切后台继续）；
- **内置文件选择器**：不依赖系统「文件」应用（解决华为 HarmonyOS 崩溃）；
- 下载国内镜像、断点续传、大小校验。

## 历史版本（只用于回退）

| 文件 | 说明 |
|---|---|
| subflow-0.2.1-debug.apk | Phase 0 基线，仅中文 ASR |
| subflow-0.3.0-debug.apk | 0.3.0 最早构建 |
| subflow-0.3.0-20261128-debug.apk / -offline-debug.apk | 当日中间构建 |
| subflow-0.3.0-pickerfix-debug.apk | 仅把系统选择器换成 GET_CONTENT（华为仍崩） |
| subflow-0.3.0-builtinpicker-debug.apk | 内置选择器首个构建（与 latest 内容相同） |
| subflow-0.3-offline-debug.apk | 旧离线包（189.5 MB） |

## 命名约定（以后照这个来）

```text
dist/
  当前版本/   SubFlow-<版本>-latest.apk             标准版（永远只放最新一个）
              SubFlow-<版本>-offline-latest.apk     离线版
              SubFlow-<版本>-release-unsigned.apk   发布用
  历史版本/   按 版本-日期-类型 命名，只增不改
```

新包产出时：先更新「当前版本」，把旧的移到「历史版本」，不要同时留两个 latest。