# third_party: FFmpegKit 归档（SF-405）

这个目录只存放**在需要时才接入**的第三方二进制，不参与当前 APK 构建。

## ffmpeg-kit-min-8.1.7.aar

- 坐标：`dev.ffmpegkit-maintained:ffmpeg-kit-min:8.1.7`（原 `com.arthenica:ffmpeg-kit` 已归档、Maven 制品下架）
- 文件：`third_party/ffmpeg-kit-min-8.1.7.aar`，16,151,151 B
- SHA-256：`591ddcf3698028e838b854dc775e60aedaf43fffd59689cb59b8af632aba3d76`
- 许可证：LGPL v3.0（AAR 内 `res/raw/license.txt`）
- ABI：arm64-v8a、x86_64；minSdk 24；无 Android 组件（不注入 Activity/Service）
- 16 KB 对齐：已用 ELF program header 检查，所有 `.so` 的 `PT_LOAD p_align = 0x4000`
- 必需但 POM 漏声明的依赖：`com.arthenica:smart-exception-java:0.2.1`（缺它会 `NoClassDefFoundError: com.arthenica.smartexception.java.Exceptions`）

## 2026-11-30 可行性验证（PKC110）

- 临时把 AAR 加进 app 构建，设备上执行：
  `-y -i sample.ac3 -vn -ac 1 -ar 16000 -f s16le out.pcm`
- 结果：AC-3 3.2 MB → 4.2 MB PCM，解码速度约 319× 实时，返回码 0；
- 说明 `min` 变体已包含 FFmpeg 原生 AC-3/DTS 解码与解复用，不需要 `full`；
- 体积：debug APK 87.6 MB → 125.1 MB（含 arm64+x86_64）；release 仅 arm64，预计 **+15 MB 左右**（原生库未压缩存放）。

## 未来接入步骤（SF-405）

1. `implementation(files("third_party/ffmpeg-kit-min-8.1.7.aar"))` + `implementation("com.arthenica:smart-exception-java:0.2.1")`；
2. `AudioExtractor` 先走 MediaExtractor/MediaCodec，失败（`UnsupportedAudioFormatException`）再走 FFmpeg：
   `FFmpegKit.execute("-i <uri/file> -vn -ac 1 -ar 16000 -f s16le <wav>")`；
3. 接入进度/取消/30 s 看门狗（FFmpegKit 支持 cancel）；
4. 用 AC-3 / DTS / AVI 样本回归，并保留现有“手机不支持该音轨”提示作为兜底；
5. 许可证：随 APK 附 LGPL 文本与源码获取方式（AAR 内已带）。
