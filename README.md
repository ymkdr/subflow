# SubFlow

给没有中文字幕的外语视频生成中文字幕：语音识别在本机完成，翻译默认也在本机，成品是一份可以编辑、导出的 SRT。

Android 应用，APK 约 79 MB，需要 Android 8.0 及以上。

## 界面

| 设置 | 翻译 | 字幕与悬浮窗 |
|---|---|---|
| ![设置](screenshots/settings.png) | ![翻译](screenshots/translate.png) | ![字幕](screenshots/subtitle.png) |

## 能做什么

- 导入本地视频或音频，识别日语、英语、中文语音，生成带时间轴的字幕；
- 翻译成中文：默认用本机 OPUS-MT 模型离线翻译（模型从 hf-mirror 下载），也可以改用你自己的大模型 API Key；
- 内置播放器：字幕浮层、拖动校正、按句跳转、倍速、后台播放、画中画；
- 字幕项目按文件内容识别：视频改名或移动位置后，再打开仍能找到原来的字幕；
- 导出 SRT，或分享给其他应用；
- 媒体库：历史、收藏、播放列表；备份是一个 ZIP（含字幕项目），可导出和恢复；
- 设置里可以查看并清理临时缓存，不会动字幕项目、模型和壁纸。

## 环境要求

| 项目 | 要求 |
|---|---|
| 系统 | Android 8.0（API 26）及以上 |
| 架构 | arm64-v8a |
| 存储 | 首次使用需下载语音识别模型（中文约 78 MB，多语言约 228 MB），离线翻译另需 110–215 MB |
| 网络 | 下载模型时需要；之后识别与播放可离线 |
| 翻译 | 离线翻译首次需下载模型（日→中约 215 MB，英→中约 110 MB）；用大模型时需要你自己填 API Key |

## 安装

1. 到 [Releases](https://github.com/ymkdr/subflow/releases) 下载 `SubFlow-0.5.2.apk`；
2. 在手机上打开安装包，按系统提示允许「安装未知来源应用」；
3. 首次打开时授予「照片和视频」「音乐和音频」只读权限，否则列不出本机文件。

## 首次使用

1. 首页点「生成中文字幕」，选一个视频；
2. 选择识别语言（或自动），等待识别与翻译完成；
3. 完成后进入播放器，可逐句校正、调整时间、导出 SRT；
4. 想用大模型翻译：设置 → 翻译 → 引擎选「大模型」，填入 API Key（默认只在内存中，不写入磁盘）。

## 更新

应用启动时读取 `version.json`（GitHub Pages，国内可访问），有新版本会提示下载。也可以在 Releases 页面手动下载覆盖安装。

## 隐私

- 视频、音频、语音识别全部在本机完成，不上传；
- 翻译只发送字幕文本：离线翻译不联网（语言包下载除外），大模型翻译会把文本发给你配置的服务；
- 没有账号、广告、统计 SDK，没有崩溃上报；
- 细节见 [PRIVACY.md](PRIVACY.md)。

## 已知限制

- 离线翻译质量低于大模型，长句偶尔读起来生硬；
- 强背景音模式（实验）在密集播报时会漏句，建议对话为主的视频关闭；
- 外挂字幕需要先在设置里授权一个文件夹，未授权的目录读不到同名 .srt/.ass/.vtt；
- 文件浏览器为只读；移动、重命名、删除在「文件夹管理」里操作；
- 目前只在 OPPO PKC110（Android 17）上做过完整测试，其他机型未逐一验证；
- 界面只有中文。

## 从源码构建

需要 JDK 17、Android SDK（compileSdk 37）。FFmpeg 依赖以 AAR 形式放在 `third_party/`。

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

发布包需要自备签名：在仓库外放置 `keys/keystore.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`），`assembleRelease` 会自动读取；没有该文件时产出未签名包。

## 许可

- 本项目代码以 Apache-2.0 发布，见 [LICENSE](LICENSE)；
- 第三方组件与许可见 [NOTICE](NOTICE)；FFmpeg 采用 LGPL，完整文本随 APK 提供，源码获取方式见应用内「关于与许可」。

## 链接

- 更新日志：[CHANGELOG.md](CHANGELOG.md)
- 隐私说明：[PRIVACY.md](PRIVACY.md)
- 问题反馈：仓库 Issues
