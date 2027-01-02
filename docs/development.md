# Development Guide

## Requirements

- JDK 17.
- Android SDK with platform tools.
- macOS or Linux with Bash, Git, curl, tar with xz support, shasum and Make for the Media3 audio extension.
- Node.js for the webOS port tests and scripts.
- Network access for first Gradle dependency resolution.
- Android TV, Fire TV, emulator, or connected device for manual validation.

The Gradle wrapper is pinned in `gradle/wrapper/gradle-wrapper.properties`. Use `./gradlew` instead of a system Gradle install.

## Media3 audio extension

Install the native tools once in the Android SDK used by Gradle.

```bash
sdkmanager 'ndk;28.2.13676358' 'cmake;3.22.1'
./gradlew :app:buildFfmpeg
```

Android builds run this task automatically. The first build and builds after
cleaning the outputs need network access. The task fetches the official
[Media3 FFmpeg module](https://github.com/androidx/media/tree/1.10.0/libraries/decoder_ffmpeg)
and [FFmpeg 6.1.4](https://ffmpeg.org/releases/ffmpeg-6.1.4.tar.xz). It checks
the Git commit and archive SHA-256 before building. Update the version catalog
and pins in `scripts/build-ffmpeg.sh` together when upgrading either dependency.
Keep the CI SDK packages aligned with the catalog.

Generated Java, native libraries and license texts live under
`app/build/generated/ffmpeg`. The JNI library targets API 23 on armeabi-v7a,
arm64-v8a, x86 and x86_64. Run `PlayerAudioRendererTest` on a test device to
verify native priority and MP2 support. For a listening check use a stereo MP2
sample, switch tracks during playback, seek, resume and compare with native AAC.

## Setup

From the repository root:

```bash
./gradlew --version
./gradlew :app:testDebugUnitTest
```

No `.env` file is required for builds. Xtream connection values are entered on first app launch.

To verify Android account editing with a remote, open **Paramètres** in the top bar, then **Connexion Xtream**. Submit an incorrect password and check that the form stays open with an error. Cancel with Back or **Annuler**, then verify the previous account can still play a channel. Submit valid replacement credentials and check that the catalog and player use the new connection. Changing only the password retains favorites and progress.

## Sport à la une

Les calendriers des équipes suivies et de l’UEFA fonctionnent sans clé. Le flux
optionnel API-Football peut compléter leurs statuts et requiert
la variable d’environnement `POPCORN_API_FOOTBALL_KEY` au moment du build. Cette
clé est intégrée à l’APK local et ne doit pas être incluse dans un APK partagé.
Jolpica-F1 fonctionne sans clé. La clé publique de test TheSportsDB a une limite
d’un résultat par requête TV. Une clé avec une couverture supérieure peut être
fournie via `POPCORN_SPORTS_LISTINGS_KEY`.

Le build debug accepte `POPCORN_SPORTS_PREVIEW_AT` au format UTC pour tester le
rendu avec le vrai calendrier. Pour afficher les essais libres du GP de Las
Vegas dans la fenêtre de test, compiler avec
`POPCORN_SPORTS_PREVIEW_AT=2026-11-20T00:15:00Z ./gradlew :app:assembleDebug`.
Recompiler sans la variable après l’essai pour retrouver l’horloge de l’appareil.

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
The `com.popcorn.live.cache.MediaBrowseDaoTest` suite verifies the compact
VOD catalogue with oversized legacy fields and replacements during a read.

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

The APK uses a square launcher icon with the Fire TV app library's gray background
(`#5A5A5A`). The gray extends across the tile when Fire TV centers the square icon.
The widescreen TV banner is declared separately. Check Popcorn in the Fire TV app
library after changing the launcher artwork.

## Release from main

For each new release of `fbaudry/popcorn`, push the reviewed source and version
change to `main` **before** tagging or publishing. A local build or an open PR
does not meet this requirement. Start from the latest public `main` in a clean,
isolated checkout. For Android, increase `versionCode` and set `versionName`
in `app/build.gradle.kts` before committing. Review the entire outgoing history
and diff. Keep unrelated work, private configuration, credentials, signing
keys and binaries out of Git.
Check the fetch and push URLs of `origin` before pushing. Never force-push.

After the targeted checks pass, push the reviewed commit directly. If using a
PR, wait for the merge and check out the resulting commit on `main` instead.

```bash
git push --no-follow-tags origin HEAD:refs/heads/main
```

Pin the full commit ID before building. Keep it with the artifact and its
SHA-256 outside the checkout. The guard reads GitHub directly and fails on
local changes, a different commit, or an unreachable remote.

```bash
RELEASE_SHA=$(git rev-parse --verify HEAD)
./scripts/check-release-source.sh "$RELEASE_SHA" &&
  POPCORN_FULL_CHECK=1 ./scripts/check.sh
```

The build command above is for Android. Use the platform's own build for
webOS. Run the migration checks on the exact signed artifact. Only reuse a
build with documented provenance for this commit and a matching digest.
If `main` advances, stop and repeat from the new commit. Keep the original
`RELEASE_SHA` throughout a release attempt.

## Independent releases

Keep Android TV and Fire TV on the same APK and version. LG webOS has its
own IPK and version. When shipping both, prepare both source trees on the
same reviewed commit. Create one tag per platform and publish them separately.
For an independent release, leave the other platform's version unchanged.

## Stable Android updates

Keep the existing signing key and run the migration checks on the exact
signed `com.popcorn.live` APK. Attach it once as `Popcorn.apk` to each stable
GitHub release, with short TV-friendly release notes. Use the release tag
for the version. Only `v0.1.2-20261227` keeps a dated copy for existing links.
Verify that the [permanent download](https://github.com/fbaudry/popcorn/releases/latest/download/Popcorn.apk)
returns the same bytes without authentication.
The first update from code 3 requires a manual install preserving app data.
Subsequent installations require confirmation on the TV.

Prepare the manifest before publishing. Select the previous stable Android tag matching `vX.Y.Z` and containing `Popcorn.apk` and `update.json`. Use its `Popcorn.apk`
and keep both APKs outside the checkout. Set `TAG` to the new version tag,
`DIST` to the candidate directory, `PREVIOUS` to the previous APK and `NOTES`
to the release notes file.

```bash
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
python3 scripts/prepare-update.py "$DIST/Popcorn.apk" --previous "$PREVIOUS" --tag "$TAG" --notes "$NOTES"
```

Once all checks pass, confirm the APK digest still matches the tested build.
Push only the tag for the pinned commit. Check the public tag and `main`
together immediately before creating the release. Never move an existing tag.

```bash
./scripts/check-release-source.sh "$RELEASE_SHA" &&
  git push --no-follow-tags origin "$RELEASE_SHA:refs/tags/$TAG" &&
  ./scripts/check-release-source.sh "$RELEASE_SHA" "$TAG" &&
  gh release create "$TAG" "$DIST/Popcorn.apk" "$DIST/update.json" \
    --repo fbaudry/popcorn --verify-tag --latest --notes-file "$NOTES"
```

The optional Android stable update workflow runs after publication and skips
an existing manifest. Record the commit permalink, tag and APK SHA-256. Verify
`https://github.com/fbaudry/popcorn/releases/latest/download/update.json`
and the linked APK after publication. In **Paramètres → Mise à jour**, force
a second check, including after **Plus tard**. Check the retained profile,
favorites, playback progress and settings after reopening the app.

## Stable LG webOS releases

Use the version from `webos/appinfo.json` for both package manifests, the
project check, the version assertion and the LG download links. Before
publishing, record the latest Android tag and the SHA-256 of its APK and
manifest. Build from the verified commit of main in a clean checkout.

```bash
set -eu
VERSION=$(node -p "require('./webos/appinfo.json').version")
TAG="webos-v$VERSION"
./scripts/check-release-source.sh "$RELEASE_SHA"
(cd webos && npm test && npm run check && npm run package)
cp "webos/com.popcorn.live.webos_${VERSION}_all.ipk" "$DIST/Popcorn.ipk"
shasum -a 256 "$DIST/Popcorn.ipk"
```

Test the packaged app with the [LG checklist](deployment/lg-webos.md).
Check an in-place upgrade with seeded profiles, favorites, playback progress
and a saved catalog. On the first public release, use earlier local IPKs as
migration fixtures. Record the source SHA and IPK digest in the release notes.
After acceptance, publish with the following commands.

```bash
./scripts/check-release-source.sh "$RELEASE_SHA" &&
  git push --no-follow-tags origin "$RELEASE_SHA:refs/tags/$TAG" &&
  ./scripts/check-release-source.sh "$RELEASE_SHA" "$TAG" &&
  gh release create "$TAG" "$DIST/Popcorn.ipk" --repo fbaudry/popcorn \
    --verify-tag --latest=false --notes-file "$NOTES"
```

Verify the digest at `releases/download/webos-vX.Y.Z/Popcorn.ipk` and the tag
commit. Check that the latest release still resolves to Android and that both
`releases/latest/download/Popcorn.apk` and `releases/latest/download/update.json`
still match the recorded Android hashes.

## Android Catalog Search Acceptance

After `./scripts/check.sh` and `./gradlew :app:assembleDebug`, update the Fire TV
with `adb install -r app/build/outputs/apk/debug/app-debug.apk` to keep local
configuration and cached catalogs.

Using only D-pad, OK, and Back:

1. Open each section and confirm its full-catalog entry shows cached items even
   when no favorites exist. In Live, check that France is available when the
   bouquet provides it, that its quality button lists the alternate streams,
   and that Toutes les chaînes retains the original provider order.
2. Choose a category, then search for a known title from another category.
   Confirm the filter is retained and use **Chercher partout** to find the
   title while preserving the query.
3. Choose a category or favorites after entering a query. Confirm the scope
   label and count reflect that explicit filter. Edit the query and confirm
   the filter remains selected. In Films and Séries, also check the language
   picker when the provider exposes language labels.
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
adb -s FIRESTICK_SERIAL shell am instrument -w -e class com.popcorn.live.cache.RoomMigrationBaselineTest,com.popcorn.live.cache.UserLibraryDaoTest,com.popcorn.live.cache.LegacyHistorySplitDaoTest com.popcorn.live.test/androidx.test.runner.AndroidJUnitRunner
```

The production user database migrates from version 1 or 2 to version 3 on
opening. Keep app data when installing the candidate. The existing library
stays available under the legacy owner until assignment to Chloé or Florian.
Completed episodes from before version 2 have no retained watched history.

## Profile Update Acceptance

1. On a fresh install, configure Xtream and select Chloé. Relaunch and verify
   Accueil opens for Chloé. Repeat using Florian through the top-bar profile button.
2. With existing v1 or v2 data, postpone the assignment and verify the legacy
   favorites, resumes and last channel remain available. Restart, confirm one
   assignment and verify the recipient gets the complete library once.
3. Use the same channel, movie and episode on both profiles. Toggle favorites,
   save different positions and mark the episode watched in only one profile.
   Switch back and verify the library reflects the selected profile.
4. Open an unavailable live stream and return. Verify that Accueil still shows
   the last channel that rendered. Repeat by promoting a playing preview.
5. On isolated legacy fixtures, choose **Répartir l’historique**. Cancel one
   preview and check the same library is still present. Confirm on another
   fixture with a sports favorite, a general channel, a film sharing the
   sports channel ID, a series resume and a watched episode. The sports channel
   goes to Florian and the remaining entries go to Chloé with their original
   positions and dates. Repeat with the last channel in each category, a
   missing channel and an existing named library. Check both profiles after
   reopening the app.

## Android Navigation And Live Preview Acceptance

After installing with `adb install -r`, check the following with D-pad, OK, Back,
and the remote's media keys:

1. Switch between Accueil, Direct, Films, and Séries. Each catalog keeps its filter, query,
   sidebar position, and grid position. Open a card after scrolling and return;
   the original card should receive focus without reopening the keyboard.
2. From each catalog, open the magnifying glass and search a known title with
   the on-screen keys. Expand a restricted search and verify the entered text
   survives. Select a result below the fold. Back should restore it, then the
   magnifying glass with the original catalog filters. With one typo in a word
   of at least five letters and no exact match, look for `résultats proches`.
3. Open a movie. Check its useful metadata, synopsis, full synopsis, favorite,
   resume, and play-from-beginning actions. Details failure must not prevent
   playback. Returning from playback should retain the movie page.
4. In Live, search or filter a known channel. Hold focus on its tile until the
   video animates into the upper-right player. Press OK and verify that the
   video grows into fullscreen and the stream continues. Press OK again while
   it grows to reveal the commands without pausing. Press Back to restore the tile's
   focus. Move focus up to the search icon and verify the preview closes.
5. Start live playback from a scrolled channel tile. When the controls hide,
   press OK once and check that they appear while playback continues. Press
   Back once and check that the launch tile has focus. Repeat with the
   controls hidden, after Up/Down zapping, from a grouped channel's quality
   picker, and from a sports poster. Check at least three favorites in
   succession to ensure the last-played update does not reorder the zap queue.
6. Press Home and return. Playback should be paused with a Reprendre action.
   An episode-end countdown must not start the next episode behind Home.
7. In Guide TV, move vertically between rows at the same time. Open a current
   programme, go back and verify the cell and hour are restored. A future
   programme shows its details. A channel with missing EPG remains playable.
8. Recheck focus and playback commands with VoiceView and with the system
   animation scale disabled. Measure startup, channel start and zapping at
   least once cold and once warm on the target Fire Stick.

Check the resume shelf with and without history.
From the first column of each catalog grid, D-pad Left should expand the rail
and focus the active sidebar entry, including a scrolled category. Check that
the header and tiles move to the right together with the same columns and tile
sizes. Moving focus back to the grid should collapse the rail and reveal the
right edge again.
In **Paramètres**, verify all three preview modes and return to the previously
selected setting after testing. Moving focus stops preview audio. A muted
preview should become audible as it enters fullscreen.

Programme information in fullscreen playback depends on provider coverage.
Check playback with and without available programme data.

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

Validate `webos/` independently from the Android APK. The LG app uses Xtream, local profiles, the live guide, movie and series catalogs, search and native fullscreen playback. Exercise the D-pad and Magic Remote paths on the intended TV using the [webOS checklist](deployment/lg-webos.md).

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

Confirm the LG target with `ares-device --system-info --device lg-tv` and check that the newest local IPK is the tested one. Install in place on that developer-mode TV.

```bash
cd webos
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Use the destructive reset flag only for an explicitly requested clean install:

```bash
cd webos
POPCORN_RESET_APP=1 LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

That flag removes `com.popcorn.live.webos` and its local account, catalogs, profiles, favorites and playback history before installing the newest IPK. Omit it for subsequent development installs. See `docs/deployment/lg-webos.md` for device setup and the physical-TV acceptance checklist.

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
