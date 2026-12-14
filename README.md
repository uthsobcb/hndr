![HNDR logo](docs/logo.svg)

# HNDR

**Discover what matters. Skip what doesn't.**

Hacker News, one card at a time. HNDR is a native Android reader that turns your feed into a
deck of stories. Swipe right to save something interesting, left to skip, or up (or tap) to
explore a story and its discussion. Build a reading list that feels like yours.

No account, no app backend, no analytics. Your library and preferences stay on your device.

<p align="center">
  <img src="docs/screenshots/swipe.gif" width="260" alt="Swiping a story left to skip, right to save, and up to open it">
</p>

| Discover | Story | Library | Settings |
|---|---|---|---|
| ![Discover deck](docs/screenshots/discover.png) | ![Story and discussion](docs/screenshots/story.png) | ![Library](docs/screenshots/library.png) | ![Settings](docs/screenshots/settings.png) |

## Install

HNDR runs on Android 8.0 (API 26) or newer.

1. On your phone, open the [latest release](https://github.com/uthsobcb/hndr/releases/latest) and download `hndr-<version>.apk`.
2. Open the downloaded file. If Android asks, allow your browser or file manager to install unknown apps.
3. Tap **Install**, then open HNDR.

To update, install the newer APK over the old one; your library is kept.

Or with a computer: `adb install hndr-<version>.apk`.

## Behind the name

**HN** comes from **Hacker News**. **DR** is borrowed from **TL;DR** ("too long; didn't read").
Put them together and you get **HNDR**: a small nod to finding what deserves your attention
in a busy feed.

## Make Hacker News your own

- **Swipe through the feeds.** Browse Top, Latest, Best, Ask, Show and Jobs as a deck of cards.
- **Set your daily pace.** Choose 15, 30 or 50 stories a day, or keep the deck unlimited.
- **Save now, come back later.** Search your library, organise stories into collections and
  keep track of what you've read. Saved story details and previews work offline; full articles
  still need a connection.
- **Go beyond the headline.** Explore threaded comments or open articles in a text-focused
  reader with light, dark and sepia themes.
- **Keep it personal.** Adjust the appearance and swipe feel, and export or import your library.

## Built using AI

HNDR was built using AI. It's a personal project exploring a simpler, more deliberate way
to browse Hacker News—and what can be made with AI as part of the development process.

## Build

Requirements: JDK 17, Android SDK with platform 35 (`ANDROID_HOME` or `local.properties` → `sdk.dir`).

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit, Room, migration and Compose UI tests (Robolectric, no device needed)
./gradlew lintDebug
./gradlew assembleRelease        # R8-minified, app/build/outputs/apk/release/app-release.apk
```

Install on a device: `adb install app/build/outputs/apk/debug/app-debug.apk`.

Release builds are signed with the key named in a gitignored `keystore.properties` at the repo root
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Without that file they fall back to the debug key.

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

## License

[MIT](LICENSE)

HNDR is an independent client and is not affiliated with Hacker News or Y Combinator.
Content comes from the [official Hacker News API](https://github.com/HackerNews/API).
