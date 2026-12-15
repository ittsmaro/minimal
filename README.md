# Minimal

A small Android browser. Kotlin and Jetpack Compose, one WebView per tab, and almost no chrome:
a single pill at the bottom that grows into the address bar.

- **Package** `maro.minimal`
- **Min SDK** 26 (Android 8) · **Target SDK** 34
- **Downloads** [latest APK](https://github.com/ittsmaro/minimal/releases/latest)

## What is in it

- Browsing with real per-tab history. Back walks the page stack and only leaves the app from the first page.
- The pill: one surface, one spring, geometry and fill interpolated together.
- Tabs: create, switch, close, and a grid of cards that settle in sequence.
- Ad blocking from [hBlock](https://hblock.molinero.dev)'s domains-only list, shipped gzipped and held
  in memory as 64-bit hashes, blocked in `shouldInterceptRequest`.
- A new tab page: clock, one field, the sites you actually open.
- True black dark mode; Arabic and English from resources, following the system language.

## Build

```bash
./gradlew :app:assembleRelease
```

The release build is signed with the debug keystore so it installs without a private key. Replace
`signingConfig` in `app/build.gradle.kts` with a real keystore before publishing anything you care about.

## Screenshots

The chrome is rendered on the JVM with Paparazzi, so every version can be checked without a device:

```bash
./gradlew :app:recordPaparazziRelease
```

Snapshots land in `app/src/test/snapshots/images`.

## Third-party

- [IBM Plex Sans Arabic](https://github.com/IBM/plex), SIL Open Font License 1.1.
- [hBlock](https://hblock.molinero.dev), MIT.
