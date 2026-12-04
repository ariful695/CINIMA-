# EUTHOPIAR native Android

This is the beginning of a **native Kotlin + Jetpack Compose** Android app, separate from the existing Capacitor wrapper. It uses package ID `com.ariful.euthopiar`, app name `EUTHOPIAR`, a dark cinematic design based on the website, and Media3/ExoPlayer for playback.

## Open and run

Open this `native-android/` directory in Android Studio, allow Gradle sync, then run the `app` configuration on an Android device or emulator. Requirements: Android Studio with JDK 17 and Android SDK 35.

The API base URL is configured in `app/build.gradle.kts` as `https://cinima-1.onrender.com`.

## Current milestone

The project includes native Home, Search, Movies, TV, Details, and Media3 Player screens. The titles currently shown are **preview fixtures**, not live catalog results. The website's Express backend has not yet been mapped to native catalog/detail/stream endpoints, so those screens need an API integration pass before this is a feature-complete replacement. The player accepts an authorized HTTP(S) media URL directly for now.

This app does not load the website in a WebView. Existing `android/`, React, and backend files are unchanged.
