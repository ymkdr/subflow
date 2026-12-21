import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

// Release signing lives outside the repo: keys/keystore.properties is never
// committed, and without it the release build is simply unsigned.
val keystorePropsFile = rootProject.projectDir.toPath().toRealPath()
    .parent.resolve("keys/keystore.properties").toFile()
val keystoreProps = Properties().apply {
    // The keystore path contains CJK characters; Properties.load(InputStream)
    // would decode it as ISO-8859-1 and break the path.
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().reader(Charsets.UTF_8).use { load(it) }
    }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.subflow.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.subflow.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 14
        versionName = "0.5.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            // Release ships arm64 only (that is every real phone). The emulator
            // needs x86_64, so the debug build keeps both; the 8.6.10 native
            // libs are large enough that carrying x86_64 in release costs ~37 MB.
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        if (keystorePropsFile.isFile) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            ndk {
                abiFilters.clear()
                abiFilters += listOf("arm64-v8a", "x86_64")
            }
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.all {
            // Lets the tokenizer test run against a real tokenizer.json:
            //   gradlew testDebugUnitTest -Dopus.tokenizer=C:\path\tokenizer.json
            it.systemProperty("opus.tokenizer", System.getProperty("opus.tokenizer") ?: "")
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// ffmpeg-kit-min is archived under <repo>/third_party. Resolve through the
// canonical path so the C:\subflow junction build finds the same file.
// toRealPath() resolves the C:\subflow junction; canonicalFile does not.
val realRepoRoot = rootProject.projectDir.toPath().toRealPath().toFile().parentFile
val ffmpegAar = realRepoRoot.resolve("third_party/ffmpeg-kit-min-8.1.7.aar")
check(ffmpegAar.isFile) { "FFmpeg AAR missing: " + ffmpegAar }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")

    // Prebuilt sherpa-onnx runtime (Apache-2.0) with arm64-v8a / x86_64 libs.
    // 8.6.10: native libs are 16 KB page aligned (required since Android 15).
    // sherpa-onnx pulls a private ONNX Runtime build that hides the C API symbols
    // the Java binding needs, so the app ships onnxruntime-android instead and
    // lets sherpa's JNI link against that copy.
    implementation("com.bihe0832.android:lib-sherpa-onnx:8.6.10") {
        exclude(group = "com.bihe0832.android", module = "lib-onnx")
    }

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // B56: on-device translation (ML Kit). Models (~30-60 MB per language)
    // download on demand; nothing is sent to a server when this engine is on.
    // Must match the ONNX Runtime that sherpa-onnx was built against: its JNI
    // imports OrtGetApiBase@VERS_1.24.3, and a mismatch fails at load time.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.24.3")

    // SF-B58: custom backdrop (static images + animated GIF/WebP), Coil 2.
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-gif:2.6.0")
    implementation("io.coil-kt:coil-video:2.6.0")

    // SF-502b: FFmpeg for audio extraction (AAC ~310x realtime, AC-3 kept).
    // LGPL v3; see NOTICE. The AAR needs smart-exception explicitly because
    // its POM omits the dependency (third_party/README.md).
    implementation(files(ffmpegAar))
    implementation("com.arthenica:smart-exception-java:0.2.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

// ---------------------------------------------------------------------------
// Offline build (SF-112)
//
//   .\gradlew.bat -PsubflowOfflineModel=D:\path\with\model.int8.onnx+tokens.txt \
//       -PsubflowOfflineModelId=paraformer :app:assembleDebug
//
// The model is copied into assets/bundled-model/<id>/ and installed by the app
// on first run, so users on restricted networks never have to download it.
// ---------------------------------------------------------------------------
val offlineModelSource = providers.gradleProperty("subflowOfflineModel").orNull
if (offlineModelSource != null) {
    val offlineModelId = providers.gradleProperty("subflowOfflineModelId").orNull ?: "paraformer"
    // AGP rejects Provider-typed asset dirs, so resolve to a plain File first.
    val generatedAssets = layout.buildDirectory.dir("generated/bundledModel").get().asFile
    val copyBundledModel = tasks.register<Copy>("copyBundledModel") {
        from(offlineModelSource) {
            include("model.int8.onnx", "tokens.txt")
        }
        into(File(generatedAssets, "bundled-model/" + offlineModelId))
    }
    android.sourceSets.getByName("main").assets.srcDir(generatedAssets)
    tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }
        .configureEach { dependsOn(copyBundledModel) }
}
