package com.subflow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * SF-504: privacy statement + third-party licenses, visible inside the app.
 * The full LGPL text ships in assets/licenses so the APK is self-contained.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        }.getOrDefault("")
    }
    val licenseText = remember {
        runCatching {
            context.assets.open("licenses/ffmpeg-kit-lgpl-3.0.txt")
                .bufferedReader().use { it.readText() }
        }.getOrDefault("许可文本缺失")
    }
    val sourceText = remember {
        runCatching {
            context.assets.open("licenses/ffmpeg-kit-source.txt")
                .bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }
    var showLicense by remember { mutableStateOf(false) }
    var showSource by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("关于与许可") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Text("SubFlow", style = MaterialTheme.typography.titleLarge)
            Text(
                "版本 " + version.ifBlank { "0.4.0-dev" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))

            // B-release: one place to copy when reporting a problem; no crash SDK.
            Section("诊断信息") {
                val device = remember {
                    android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL +
                        " · Android " + android.os.Build.VERSION.RELEASE +
                        " (API " + android.os.Build.VERSION.SDK_INT + ")"
                }
                val versionCode = remember {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).let {
                            @Suppress("DEPRECATION")
                            it.versionCode.toString()
                        }
                    }.getOrDefault("?")
                }
                val freeSpace = remember {
                    val stat = android.os.StatFs(context.filesDir.absolutePath)
                    (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L * 1024L)
                }
                Bullet("设备：" + device)
                Bullet("版本：" + version.ifBlank { "?" } + " (" + versionCode + ")")
                Bullet("可用存储：" + freeSpace + " GB")
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        val text = "SubFlow " + version + " (" + versionCode + ")\n" + device
                        val clipboard = context.getSystemService(
                            android.content.ClipboardManager::class.java,
                        )
                        clipboard?.setPrimaryClip(
                            android.content.ClipData.newPlainText("SubFlow 诊断", text),
                        )
                        android.widget.Toast
                            .makeText(context, "诊断信息已复制", android.widget.Toast.LENGTH_SHORT)
                            .show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("复制诊断信息") }
            }

            Spacer(Modifier.height(16.dp))

            Section("项目主页") {
                Text(
                    "源码、更新日志与问题反馈都在 GitHub。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/ymkdr/subflow"),
                                ),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("github.com/ymkdr/subflow") }
            }

            Spacer(Modifier.height(16.dp))

            Section("隐私说明") {
                Bullet("视频、音频和识别全部在本机完成，不上传服务器。")
                Bullet("翻译默认在本机离线完成，文本不出设备（语言包由 ML Kit 从 Google 下载，只含语言与版本）。切到大模型时，只把字幕文本发给你在设置里填写的服务（例如 DeepSeek）；视频、音频不会上传。")
                Bullet("下载模型时会访问 hf-mirror 或 huggingface，只请求模型文件，不包含你的视频内容。")
                Bullet("API Key 默认只在内存里；勾选“把 Key 保存在本机”后才写入本机存储（明文），可随时清空。")
                Bullet("没有账号、广告、统计 SDK、崩溃上报；不上传使用记录。出问题请到「关于与诊断」复制诊断信息发给开发者。")
                Bullet("权限用途：通知（进度）、悬浮窗（悬浮字幕）、录音（系统音频捕获）、前台服务（后台生成）、媒体读取（只读你选择的文件）。")
            }

            Section("第三方组件") {
                LicenseRow("FFmpegKit / FFmpeg", "LGPL-3.0 / LGPL-2.1+")
                LicenseRow("sherpa-onnx", "Apache-2.0")
                LicenseRow("Silero VAD", "MIT")
                LicenseRow("Media3 / ExoPlayer", "Apache-2.0")
                LicenseRow("AndroidX / Jetpack Compose", "Apache-2.0")
                LicenseRow("ONNX Runtime", "MIT")
                Spacer(Modifier.height(10.dp))
                Text(
                    "SubFlow 自身以 Apache-2.0 发布；完整第三方声明见仓库 NOTICE 与 README 第 11 节。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = { showLicense = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("查看 LGPL v3 全文") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showSource = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("FFmpeg 源码获取方式") }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showLicense) {
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text("LGPL v3.0") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(licenseText, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showLicense = false }) { Text("关闭") } },
        )
    }
    if (showSource) {
        AlertDialog(
            onDismissRequest = { showSource = false },
            title = { Text("FFmpeg 源码") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(sourceText, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showSource = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) { content() }
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun Bullet(text: String) {
    Row {
        Text("• ", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8AB4FF))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LicenseRow(name: String, license: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(license, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
