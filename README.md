# HackerDeck

**Discover what matters. Skip what doesn't.**

HackerDeck is a swipe-first Hacker News reader for Android. Stories arrive as a deck of cards:
swipe right to save, left to skip, up (or tap) to open the story and its discussion. Saved stories
live in a local library you can search, organise into collections and read offline.

No account, no backend, no analytics. Everything personal stays on the device.

## Build

Requirements: JDK 17, Android SDK with platform 35 (`ANDROID_HOME` or `local.properties` → `sdk.dir`).

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit, Room, migration and Compose UI tests (Robolectric, no device needed)
./gradlew lintDebug
./gradlew assembleRelease        # R8-minified; signed with the debug key — replace before publishing
```

Install on a device: `adb install app/build/outputs/apk/debug/app-debug.apk`.

To show a source link in Settings › About, set `REPO_URL` in `app/build.gradle.kts`.

## Toolchain

| | Version |
|---|---|
| Gradle / AGP | 8.9 / 8.7.3 |
| Kotlin / KSP | 2.0.21 / 2.0.21-1.0.28 |
| Compose BOM | 2024.12.01 (Material 3 1.3) |
| Room / Hilt / Navigation | 2.6.1 / 2.52 / 2.8.5 (type-safe routes) |
| Retrofit / OkHttp / Coil / jsoup | 2.11 / 4.12 / 2.7 / 1.18 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 |

These are a mutually compatible stable set rather than the newest releases (AGP 9.x changes the
Kotlin plugin model). Upgrading is a version-catalog change plus fixing whatever breaks; lint lists
the available updates.

## Documentation

- [Architecture](docs/ARCHITECTURE.md): layers, data flow, database schema, swipe system
- [Privacy](docs/PRIVACY.md): what is stored and what goes over the network
- [Features](docs/FEATURES.md): implemented and deferred features, known limitations

HackerDeck is an independent client and is not affiliated with Hacker News or Y Combinator.
Content comes from the [official Hacker News API](https://github.com/HackerNews/API).
