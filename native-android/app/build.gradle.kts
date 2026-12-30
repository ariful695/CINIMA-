plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ariful.euthopiar"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ariful.euthopiar"
        minSdk = 26
        targetSdk = 35
        val ciVersionCode = (project.findProperty("avoVersionCode") as String?)?.toIntOrNull()
        val ciVersionName = (project.findProperty("avoVersionName") as String?)?.trim()?.takeIf { it.isNotEmpty() }
        val ciUpdateUrl = ((project.findProperty("avoUpdateUrl") as String?)?.trim().orEmpty()).replace("\"", "\\\"")
        val ciUpdateReleaseUrl = ((project.findProperty("avoUpdateReleaseUrl") as String?)?.trim().orEmpty()).replace("\"", "\\\"")

        versionCode = ciVersionCode ?: 3
        versionName = ciVersionName ?: "1.2.0"
        buildConfigField("String", "API_BASE_URL", "\"\"")
        buildConfigField("String", "TMDB_API_KEY", "\"7ba2b8ccdcabf66f03d2c5ed45d4e2e6\"")
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$ciUpdateUrl\"")
        buildConfigField("String", "UPDATE_RELEASE_URL", "\"$ciUpdateReleaseUrl\"")
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        create("release") {
            val keystorePath = (project.findProperty("androidKeystorePath") as String?)
                ?: System.getenv("ANDROID_KEYSTORE_PATH")
            val keystorePass = (project.findProperty("androidKeystorePassword") as String?)
                ?: System.getenv("ANDROID_KEYSTORE_PASSWORD")
            val keyAliasVal = (project.findProperty("androidKeyAlias") as String?)
                ?: System.getenv("ANDROID_KEY_ALIAS")
            val keyPassVal = (project.findProperty("androidKeyPassword") as String?)
                ?: System.getenv("ANDROID_KEY_PASSWORD")

            if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
                storeFile = file(keystorePath)
                storePassword = keystorePass
                keyAlias = keyAliasVal
                keyPassword = keyPassVal
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val releaseConfig = signingConfigs.getByName("release")
            if (releaseConfig.storeFile != null) {
                signingConfig = releaseConfig
            }
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            pickFirsts += listOf(
                "**/libjlibtorrent*.so",
                "**/libtorrent4j*.so",
                "**/libquickjs*.so",
                "**/libffmpeg*.so",
                "**/libavcodec*.so",
                "**/libavformat*.so",
                "**/libavutil*.so",
                "**/libswresample*.so",
                "**/libswscale*.so",
                "**/libdav1d*.so",
                "**/libmedia3ext*.so",
                "**/libconscrypt_jni*.so"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("com.google.android.material:material:1.12.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-brotli:4.12.0")
    implementation("org.conscrypt:conscrypt-android:2.5.2")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")

    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.8.0")
    implementation("androidx.media3:media3-exoplayer-dash:1.8.0")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.8.0")
    implementation("androidx.media3:media3-datasource-okhttp:1.8.0")
    implementation("androidx.media3:media3-database:1.8.0")
    implementation("androidx.media3:media3-ui:1.8.0")
    implementation("androidx.media3:media3-common:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")

    // Bundled native FFmpeg audio/video + libdav1d AV1 software decoders (hardware first, seamless FFmpeg fallback)
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.8.0-0.9.0")

    // Inbuilt on-device JavaScript scraper engine (replaces Node.js backend /api/nuvio/streams)
    implementation("io.github.dokar3:quickjs-kt-android:1.0.0-alpha13")
    implementation("org.jsoup:jsoup:1.18.3")

    // Inbuilt on-device BitTorrent P2P streaming engine (replaces backend /api/torrent/*)
    implementation("org.libtorrent4j:libtorrent4j:2.1.0-38")
    implementation("org.libtorrent4j:libtorrent4j-android-arm64:2.1.0-38")
    implementation("org.libtorrent4j:libtorrent4j-android-arm:2.1.0-38")
    implementation("org.libtorrent4j:libtorrent4j-android-x86_64:2.1.0-38")

    testImplementation("junit:junit:4.13.2")
}
