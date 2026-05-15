# Popcorn webOS Port Design

Date: 2026-05-15
Status: Approved for user review before implementation planning

## Goal

Build a complete LG webOS port of Popcorn for the user's LG webOS TV UK6300PLB, firmware `05.50.70`. The port must install as a native webOS IPK, run without a Firestick, and reproduce the existing Android TV / Fire TV application scope: Xtream configuration, live TV, movies, series, favorites, playback progress, last playback, remote-first navigation, and fullscreen playback.

## Target Device

Primary target:

- LG webOS TV UK6300PLB.
- Firmware reported by the user: `05.50.70`.
- Compatibility target: webOS 4.x / 2018-era webOS browser runtime.

The implementation must be conservative: no dependency on modern browser APIs unless they are guarded by capability checks or have a fallback. The first validation device is the physical UK6300PLB, not only a desktop browser or emulator.

## Non-Goals

- Installing or converting the Android APK on webOS.
- Publishing to the LG Content Store.
- Supporting Samsung Tizen, Android TV, Fire TV, or Apple TV in the webOS codebase.
- Bundling providers, playlists, credentials, sample channels, or media content.
- Transcoding unsupported streams.
- Rooting the TV, installing Homebrew, or relying on unofficial webOS modifications.
- DRM playback beyond what the native webOS video element supports.
- Multi-profile account management.

## Platform And Project Layout

Add a separate webOS project under:

```text
webos/
```

The Android app remains unchanged under `app/`. The webOS port is a separate application because LG webOS cannot execute the Android APK, Kotlin, Jetpack Compose, Media3, Room, or Android SharedPreferences.

The webOS project contains:

- `appinfo.json` for webOS app metadata.
- `index.html` as the app entrypoint.
- CSS and JavaScript files for the TV UI.
- local assets for icon, splash, logo, and fallback artwork.
- a JavaScript service packaged with the app for Xtream network requests.
- packaging scripts and documentation for creating and installing the IPK.

Proposed app ID:

```text
com.popcorn.live.webos
```

Proposed service ID:

```text
com.popcorn.live.webos.xtream
```

The service name intentionally begins with the app ID to match webOS packaging rules for JS services.

## Architecture

Use a packaged webOS web app plus a packaged JavaScript service:

```text
webOS app UI <-> webOS Luna service bridge <-> Popcorn Xtream JS service <-> Xtream server
```

Responsibilities:

- UI layer: screens, focus management, navigation, rendering, local user actions, and video playback.
- Xtream service: HTTP/HTTPS requests to Xtream, URL construction, response normalization, and credential-safe error responses.
- Storage layer: local configuration, user library state, cached catalog data, and playback progress.
- Playback layer: construction of live/VOD/series playback URLs, fullscreen video state, progress tracking, and user-facing errors.

This architecture avoids relying only on browser `fetch()` from the UI. webOS follows CORS rules for web requests, and many Xtream providers do not provide browser-friendly CORS headers. The JS service reduces that risk by moving provider requests behind a local webOS service boundary.

## Feature Scope

### Configuration

The first screen appears when no Xtream configuration exists. It includes:

- Xtream base URL.
- username.
- password.
- save/test action.
- clear local data action from settings after configuration exists.

Credentials are entered at runtime and stored locally on the TV. They are never committed, bundled, or written to documentation as real values.

### Home

The home screen provides remote-friendly entry points for:

- TV.
- Films.
- Series.
- Favoris.
- Reprendre.
- Reglages.

The UI copy stays in French to match the current app.

### Live TV

Live TV includes:

- live category list.
- channel list by category.
- channel logos when provided.
- local search.
- favorite add/remove.
- direct playback.
- clear loading, empty, and error states.

### Movies

Movies include:

- VOD category list.
- movie grid/list.
- detail view with title, poster, metadata when provided, and play action.
- favorite add/remove.
- progress tracking.
- resume action when progress exists.

### Series

Series include:

- series category list.
- series grid/list.
- series detail view.
- season list.
- episode list.
- favorite add/remove.
- episode progress tracking.
- resume action for the latest unfinished episode.

### Favorites

Favorites aggregate:

- live channels.
- movies.
- series.

Each favorite stores enough information to render immediately and re-open the correct content after app restart.

### Continue Watching

Continue watching includes:

- latest movie progress entries.
- latest episode progress entries.
- last launched live channel as a quick resume target.

Live channels do not store timeline progress. VOD and episodes store playback position and duration when available.

## Xtream API Coverage

The webOS service supports the same Xtream-compatible concepts as the Android app:

- account/server info.
- live categories.
- live streams.
- VOD categories.
- VOD streams.
- VOD info.
- series categories.
- series streams.
- series info including seasons and episodes.

Playback URL construction:

- live preferred HLS:
  `{baseUrl}/live/{username}/{password}/{streamId}.m3u8`
- live fallback transport stream:
  `{baseUrl}/live/{username}/{password}/{streamId}.ts`
- movie playback:
  `{baseUrl}/movie/{username}/{password}/{streamId}.{extension}`
- series episode playback:
  `{baseUrl}/series/{username}/{password}/{episodeId}.{extension}`

The service trims trailing slashes from `baseUrl`, URL-encodes query values, and never logs credentials or full playback URLs.

## Storage

Use a small storage abstraction so the app can adapt to the UK6300PLB runtime:

- `localStorage` for compact configuration bootstrap and user settings.
- `IndexedDB` for larger catalog caches and user library state when available.
- in-memory fallback for catalog data if IndexedDB is unavailable, with a visible warning that cache persistence is limited.

Stored data groups:

- `config`: base URL, username, password.
- `liveCatalog`: live categories and streams.
- `mediaCatalog`: VOD and series categories, items, and details cache.
- `favorites`: favorite live channels, movies, and series.
- `progress`: movie and episode playback progress.
- `lastPlayback`: last live channel, movie, or episode opened.

No local data is synchronized to an external service.

## Navigation And Focus

The UI must work with the LG remote:

- D-pad up/down/left/right.
- OK/Enter selection.
- Back returns to the previous screen or exits the player.
- focus is visible on every interactive element.
- no pointer, mouse, touch, or keyboard is required for normal use.

Focus is managed by a small app-level focus controller instead of relying on browser defaults. Each screen defines stable focus zones, such as navigation rail, category list, content list, action bar, and player controls.

## Visual Design

The webOS app should feel like Popcorn, not a generic web page:

- dark TV-first background.
- high contrast text readable from a sofa distance.
- restrained neon/cyan accent treatment for focus and primary actions.
- compact cards and rows suitable for scanning.
- no marketing landing page.
- no nested card layouts.
- no instructional in-app text explaining basic controls.

The visual implementation must prioritize webOS 4.x reliability over decorative effects. Heavy blur, complex shadows, and expensive animations should be avoided if they hurt performance on the TV.

## Playback

Playback uses the native webOS `<video>` element in fullscreen-style app layout.

Required player behavior:

- open live, movie, and episode URLs.
- show loading state.
- show content title.
- show play/pause state when available.
- save VOD and episode progress periodically.
- save progress on pause, back, and ended events.
- return to the previous content screen with Back.
- expose a retry action when playback fails.
- show a clear unsupported-stream error when the TV cannot play a source.

Live TV fallback:

1. Try the `.m3u8` live URL.
2. If source loading fails, retry once with `.ts`.
3. If both fail, show a French playback error and return action.

Movie and episode playback depends on the extension returned by Xtream metadata when available. If no extension is known, use a conservative fallback and show a clear error if webOS rejects it.

## Error Handling

Required error cases:

- Missing configuration: show configuration screen.
- Invalid credentials: blocking account error with edit action.
- Network failure with cache: keep cached data visible and show a non-blocking error.
- Network failure without cache: show retry state.
- Empty category: show empty state.
- CORS/browser request failure: route through the JS service path; if service also fails, show provider/network error.
- JS service unavailable: show setup/build error indicating the IPK or service packaging is invalid.
- Unsupported stream: show playback error and keep navigation recoverable.
- Storage unavailable/quota exceeded: keep app usable in memory and warn that persistence is limited.

All technical errors shown to the user must be short and in French. Logs must not contain credentials, full playback URLs, or secrets.

## Testing And Validation

Local validation:

- static check of `webos/` project files.
- JavaScript unit tests for Xtream URL construction and response normalization.
- JavaScript unit tests for storage serialization and progress updates.
- package build check that produces an IPK when `ares-package` is installed.
- documentation check for LG Developer Mode and install commands.

TV validation on the UK6300PLB:

1. Enable LG Developer Mode.
2. Register the TV with webOS CLI.
3. Install the generated IPK.
4. Launch Popcorn from the TV.
5. Save Xtream configuration.
6. Load live categories.
7. Play one live channel.
8. Return from the player.
9. Load VOD categories.
10. Play one movie and verify progress.
11. Load series categories.
12. Play one episode and verify progress.
13. Add and remove favorites.
14. Restart the app and verify persisted config, favorites, progress, and last playback.

The physical TV test is required before considering the port usable because webOS media support depends on the real device and firmware.

## Tooling And Installation

The user's Mac currently has `node` and `npm`, but the `ares-*` webOS CLI commands were not found during design exploration. Implementation must include setup documentation and package scripts, but actual TV installation requires installing LG webOS TV CLI or webOS Studio first.

Expected commands after tooling is installed:

```bash
ares-setup-device --add lg-tv
ares-device-info --device lg-tv
ares-package ./webos
ares-install --device lg-tv <generated-ipk>
ares-launch --device lg-tv com.popcorn.live.webos
```

The implementation must not assume the TV is always connected during local tests.

## Documentation Updates

Update or add docs for:

- webOS project structure.
- local webOS build commands.
- LG Developer Mode setup.
- TV registration with `ares-setup-device`.
- IPK packaging.
- IPK installation.
- troubleshooting CORS, service packaging, and playback errors.

The existing Firestick documentation remains valid and separate.

## Risks

### CORS

Xtream providers may not send browser-compatible CORS headers. The packaged JS service is included to reduce this risk. If a provider still blocks or behaves unexpectedly, the TV validation step must capture the exact failure.

### Video Compatibility

Some streams that work on Android ExoPlayer may fail on LG webOS. The app cannot transcode; it can only try supported direct playback URLs and show recoverable errors.

### Older Browser Runtime

The UK6300PLB runtime may lack newer JavaScript/CSS APIs. The implementation must use conservative JavaScript, avoid framework-heavy builds unless transpiled appropriately, and test on the real TV.

### Storage Limits

Large Xtream catalogs can exceed simple storage quotas. IndexedDB is preferred for catalog caches, with in-memory fallback if persistence fails.

## References

- LG webOS Developer Mode: https://webostv.developer.lge.com/develop/getting-started/developer-mode-app
- LG webOS app types: https://webostv.developer.lge.com/develop/getting-started/web-app-types
- LG webOS JavaScript service usage: https://webostv.developer.lge.com/develop/guides/js-service-usage
- LG webOS CORS FAQ: https://webostv.developer.lge.com/faq/2022-07-28-how-to-solve-the-problem-cors
- LG webOS CLI guide: https://webostv.developer.lge.com/develop/tools/webos-tv-cli-dev-guide
