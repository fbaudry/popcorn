# Popcorn

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/popcorn_tv_banner.png" alt="Popcorn Android TV banner" width="640">
</p>

<p align="center">
  <strong>A polished Android TV and Fire TV client for Xtream-compatible live TV, movies, and series.</strong>
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.3-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
  <img alt="Android TV" src="https://img.shields.io/badge/Android%20TV-Fire%20TV-3DDC84?style=for-the-badge&logo=android&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-TV-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white">
  <img alt="AI built" src="https://img.shields.io/badge/AI%20built-100%25-111827?style=for-the-badge">
</p>

Popcorn is a lean TV-first streaming app built for the couch: fast catalog browsing, remote-friendly controls, rich channel artwork, and direct playback through Android's Media3 stack.

It is designed for personal Xtream-compatible subscriptions. The repository does not include providers, playlists, credentials, channels, movies, series, or any media content.

## Built With AI

This project is also an experiment in AI-native software development. The application was written entirely through AI assistance and prompts, without manually typing a single line of application code.

## AI Agent Onboarding

Start with [AGENTS.md](AGENTS.md) before making changes. It points to the current architecture, development workflow, validation commands, and project-specific rules for agentic work.

Useful companion docs:

- [docs/architecture.md](docs/architecture.md)
- [docs/development.md](docs/development.md)
- [DESIGN.md](DESIGN.md)

## Highlights

- Live TV browsing with categories, search, and favorites.
- Animated live previews and remote channel zapping with now/next information in fullscreen playback.
- Movie and series details with resume, watched episodes, and next-episode playback.
- Local catalog search with accent handling and a bounded typo fallback.
- Catalog scroll and focus restoration when returning from details or playback.
- Fire TV friendly launcher assets, banner, and leanback support.
- Local Room cache for catalogs, favorites, playback progress, and user library state.
- Media3/ExoPlayer playback with HLS support.
- A dark, artwork-led TV interface built with Jetpack Compose.

## Brand Assets

Popcorn ships with refreshed launcher and TV artwork for Android TV and Fire TV:

- In-app wordmark: `app/src/main/res/drawable-nodpi/popcorn_brand.png`
- Android TV banner: `app/src/main/res/drawable-nodpi/tv_banner.png`
- TV launcher tile: `app/src/main/res/drawable-nodpi/popcorn_launcher_tile.png`
- High-resolution banner copies: `app/src/main/res/mipmap-*/popcorn_tv_banner.png`
- Launcher icon: `app/src/main/res/mipmap-*/ic_launcher.png`
- Round launcher icon: `app/src/main/res/mipmap-*/ic_launcher_round.png`
- Source foreground artwork: `app/src/main/res/drawable/popcorn_logo_foreground.png`

## Tech Stack

- Kotlin
- Android TV / Fire TV
- Jetpack Compose and Material 3
- AndroidX TV Material
- Media3 ExoPlayer
- Room
- OkHttp
- Kotlin coroutines and serialization
- Gradle Kotlin DSL

## Requirements

- JDK 17
- Android SDK and Platform Tools
- An Android TV or Fire TV device with ADB debugging enabled
- Your own Xtream-compatible account

## Configuration

Build and install the APK, then enter your Xtream base URL, username, and password on the first launch screen. Popcorn checks the account with the server before saving it. To edit it later, open **Paramètres** in the top bar and select **Connexion Xtream**.

`.env.example` remains as local documentation for the expected values:

```env
XTREAM_BASE_URL=https://example.com:8080
XTREAM_USERNAME=username
XTREAM_PASSWORD=password
```

`.env` and `.env.*` files are intentionally ignored by Git. They are optional and are not read by the Android build.

## Build

```bash
./gradlew :app:assembleDebug
```

The APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Install On Fire TV

Connect to your Fire TV or Firestick over ADB:

```bash
export FIRESTICK_IP=192.168.1.50
adb connect "$FIRESTICK_IP:5555"
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The `-r` flag updates the app while preserving the local Room cache.

More detailed setup notes are available in [docs/deployment/firestick.md](docs/deployment/firestick.md).

## Install On LG webOS TV

LG TVs running webOS cannot install the Android APK directly. Popcorn includes a separate webOS project under `webos/` that packages as an IPK after installing LG webOS TV CLI or webOS Studio:

```bash
cd webos
npm test
npm run check
npm run package
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

The webOS port is intentionally live-TV-only. Its first launch asks for Xtream connection values on the TV, then provides a two-zone catalog with live categories, channel cards, an automatically refreshed cached catalog, and native fullscreen HLS playback. It supports D-pad, OK, Back, and Magic Remote pointer input. To change the account, reset the app and enter the new connection values.

Detailed clean-install and reset instructions are available in [docs/deployment/lg-webos.md](docs/deployment/lg-webos.md).

## Test

```bash
./gradlew :app:testDebugUnitTest
```

For the default agent/CI validation pass:

```bash
./scripts/check.sh
```

## Project Status

Popcorn is a personal Android TV project focused on a smooth Fire TV experience. The current version is functional for live TV, movie catalogs, series catalogs, favorites, and playback progress.

## License

No license has been selected yet.
