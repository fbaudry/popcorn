# Development Guide

## Requirements

- JDK 17.
- Android SDK with platform tools.
- Node.js for the webOS port tests and scripts.
- Network access for first Gradle dependency resolution.
- Android TV, Fire TV, emulator, or connected device for manual validation.

The Gradle wrapper is pinned in `gradle/wrapper/gradle-wrapper.properties`. Use `./gradlew` instead of a system Gradle install.

## Setup

From the repository root:

```bash
./gradlew --version
./gradlew :app:testDebugUnitTest
```

No `.env` file is required for builds. Xtream connection values are entered on first app launch.

## Daily Validation

Run the agent-friendly check script:

```bash
./scripts/check.sh
```

On macOS, the script auto-detects the default SDK path at `~/Library/Android/sdk` when `ANDROID_HOME` is not already set.

It runs:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
```

For a full local APK build:

```bash
POPCORN_FULL_CHECK=1 ./scripts/check.sh
```

That adds:

```bash
./gradlew :app:assembleDebug
```

## Targeted Commands

Unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

Lint:

```bash
./gradlew :app:lintDebug
```

Debug APK:

```bash
./gradlew :app:assembleDebug
```

Instrumented tests:

```bash
./gradlew :app:connectedDebugAndroidTest
```

Instrumented tests require a connected Android device or emulator.

## Fire TV Install

Build the APK:

```bash
./gradlew :app:assembleDebug
```

Install with the helper:

```bash
export FIRESTICK_IP=192.168.1.50
./scripts/install-firestick.sh
```

Replace `192.168.1.50` with the Fire TV device IP. More details are in `docs/deployment/firestick.md`.

## Android Catalog Search Acceptance

After `./scripts/check.sh` and `./gradlew :app:assembleDebug`, update the Fire TV
with `adb install -r app/build/outputs/apk/debug/app-debug.apk` to keep local
configuration and cached catalogs.

Using only D-pad, OK, and Back:

1. Open each section and confirm its full-catalog entry shows cached items even
   when no favorites exist.
2. Choose a category, then search for a known title from another category.
   Confirm the scope changes to the full section and the title is found.
3. Choose a category or favorites after entering a query. Confirm the scope
   label and count reflect that explicit filter. Edit the query and confirm it
   searches the whole section again.
4. Check a query with different case, accents, punctuation, or word order; both
   suggestions and results must use the same matching rules.
5. Use `Effacer la recherche`. Confirm the query clears, the keyboard closes,
   focus returns to search, and results restore the current menu selection.
6. Switch to another section and back. Confirm the original selection and query
   remain. Opening and returning from a series must still work without losing
   the query.

These checks do not require starting playback or changing Xtream credentials.

## Series Viewing Validation

1. Open a series from filtered search results. Confirm the full-screen details,
   useful metadata (no zero rating), synopsis, and readable episode titles.
2. Move between season buttons and episodes using only D-pad. Open the full
   synopsis, scroll it, and return. Back must preserve the catalog query/filter.
3. Mark an episode watched, leave and reopen the series, then restart the app.
   The marker must persist. Mark it unwatched to restore the original state.
4. Start an episode, watch or seek beyond 30 seconds, then return. Verify the
   resume action, episode progress, and selected season. Multiple active episodes
   in one series produce one Resume card for the most recent episode.
5. Use Next while playing. Confirm the next episode opens, including across
   seasons, and the previous episode retains its own progress.
6. Finish an episode. Confirm it becomes watched and the next starts after ten
   seconds. Return to the series during the countdown to cancel. The last episode
   must offer Return without looping.
7. Interrupt loading by returning to search; retry a failed details request.
   An abandoned request must not reopen or overwrite another series.

Room migration tests use separate databases and require exported schemas in the
Android test assets. To run on an already configured Fire Stick while preserving
the installed app, build the app and tests, install both with `adb install -r`,
and invoke the runner directly (replace the device serial):

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s FIRESTICK_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s FIRESTICK_SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s FIRESTICK_SERIAL shell am instrument -w -e class com.popcorn.live.cache.RoomMigrationBaselineTest,com.popcorn.live.cache.UserLibraryDaoTest com.popcorn.live.test/androidx.test.runner.AndroidJUnitRunner
```

The production user database migrates from version 1 to 2 on opening. No app-data
reset is required. Completed episodes from before version 2 have no retained
history and therefore cannot automatically appear as watched.

## Android Navigation And Live Guide Acceptance

After installing with `adb install -r`, check the following with D-pad, OK, Back,
and the remote's media keys:

1. Switch between Live, Films, and Séries. Each section keeps its filter, query,
   sidebar position, and grid position. Open a card after scrolling and return;
   the original card should receive focus without reopening the keyboard.
2. Search a known title with one typo in a word of at least five letters. When
   no exact result exists, the count should say `résultats proches`. Existing
   exact results should retain their order and short/numeric terms stay strict.
3. Open a movie. Check its useful metadata, synopsis, full synopsis, favorite,
   resume, and play-from-beginning actions. Details failure must not prevent
   playback. Returning from playback should retain the movie page.
4. In Live, search or filter a known channel and open Guide TV. Browse channels,
   read now/next and the schedule, scroll programme descriptions, and return.
   A channel without EPG must still offer Regarder. Removing the selected favorite
   should select another remaining channel without losing navigation.
5. Start live playback. After the controls hide, use Up/Down to zap; OK should
   reveal controls while playback continues. Check at least three favorites in
   succession to ensure the last-played update does not reorder the zap queue.
6. Press Home and return. Playback should be paused with a Reprendre action.
   An episode-end countdown must not start the next episode behind Home.

Guide data depends on provider coverage. Test both an available schedule and
an unavailable one; neither case should block the catalog or player.

The Android product update was checked on 19 October 2026 with
`POPCORN_FULL_CHECK=1 ./scripts/check.sh`: 128 unit tests passed, lint passed,
and the debug APK assembled. The targeted Room migration and user-library runner
above passed all 6 tests on a Fire TV running API 25, with application data
preserved by replacement installs.

Device acceptance covered typo fallback, movie details and actual resume,
play-from-beginning, series seasons and watched-state controls, catalog return
focus after playback and scrolling, now/next and the guide, programme rollover
during playback, live audio/subtitle selection, Home/return pause, and
three-channel favorite zapping including a held
D-pad key. Temporary favorites and playback markers created for these checks
were removed. Provider metadata and stream availability remain external inputs;
an unavailable movie variant showed the recoverable French error state.
The final APK also stayed in live playback for about 45 minutes without an
observed process restart or error screen. Sampled frames continued to change,
and the programme banner advanced to the next scheduled programme.

## webOS Validation

The LG webOS port lives under `webos/` and is validated independently from the Android APK. Its scope is live TV only: first-launch Xtream configuration, a two-zone categories-and-channels catalog, automatic refresh with a cached catalog fallback, and native fullscreen HLS playback. Its controls support D-pad, OK, Back, and the Magic Remote pointer. Changing the account requires an app reset.

```bash
cd webos
npm test
npm run check
```

Packaging requires LG webOS TV CLI or webOS Studio:

```bash
cd webos
npm run package
```

Installation on a developer-mode LG TV uses the configured webOS device name:

```bash
cd webos
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Use the destructive reset flag only for an explicitly requested clean install:

```bash
cd webos
POPCORN_RESET_APP=1 LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

That flag removes `com.popcorn.live.webos` and its local Xtream configuration/catalog before installing the newest IPK. Omit it for subsequent development installs. See `docs/deployment/lg-webos.md` for device setup and the physical-TV acceptance checklist.

## Dependency Changes

Add or update dependency versions in `gradle/libs.versions.toml`. Prefer existing AndroidX, Kotlin, Room, Media3, OkHttp, and coroutine patterns before introducing new libraries.

After dependency changes, run:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
```

## Database Changes

Room schemas are exported to `app/schemas`. When changing entities or DAO behavior:

1. Bump the matching database version.
2. Add an explicit migration when existing user data must be preserved.
3. Regenerate exported schemas through a Gradle build/test.
4. Add or update an instrumented test under `app/src/androidTest/java/com/popcorn/live/cache`.

## Documentation Drift

Update this file and `docs/architecture.md` when setup, commands, persistence, runtime configuration, or package ownership changes.
