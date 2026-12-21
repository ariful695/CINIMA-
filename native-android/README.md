# Native AVOPLAY Android

Native Kotlin + Jetpack Compose application (`com.ariful.euthopiar`), independent of the Capacitor/WebView app. API base is configured as `https://cinima-latest.onrender.com`.

## Run
Open this directory in Android Studio, use JDK 17 and Android SDK 35, sync Gradle, then run `app` on a device/emulator.

## Integrated screens
- Home loads trending titles, popular TV and top-rated movies from TMDB endpoints through the deployed server's `/api/tmdb/*` proxy.
- Movies and TV load live TMDB Discover results.
- Search calls TMDB multi-search through the server proxy.
- Details fetches full TMDB metadata; **Find streams** calls `/api/nuvio/streams` and displays sources returned by the backend.
- Player uses Android Media3/ExoPlayer for the selected source.

The Render free instance may take a short time to wake on the first request. Stream sources are subject to availability, backend health, and provider rights; no source is guaranteed. This project remains an early native port, not yet a complete replacement for every website feature.
