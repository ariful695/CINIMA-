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
        buildConfigField("String", "API_BASE_URL", "\"https://cinima-latest.onrender.com\"")
        buildConfigField("String", "TMDB_API_KEY", "\"7ba2b8ccdcabf66f03d2c5ed45d4e2e6\"")
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$ciUpdateUrl\"")
        buildConfigField("String", "UPDATE_RELEASE_URL", "\"$ciUpdateReleaseUrl\"")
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
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.5.1")
    implementation("androidx.media3:media3-database:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
}
