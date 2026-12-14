![HNDR logo](docs/logo.svg)

# HNDR

**Discover what matters. Skip what doesn't.**

Hacker News, one card at a time. HNDR is a native Android reader that turns your feed into a
deck of stories. Swipe right to save something interesting, left to skip, or up (or tap) to
explore a story and its discussion. Build a reading list that feels like yours.

No account, no app backend, no analytics. Your library and preferences stay on your device.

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

HNDR is an independent client and is not affiliated with Hacker News or Y Combinator.
Content comes from the [official Hacker News API](https://github.com/HackerNews/API).
