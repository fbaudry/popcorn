# Popcorn Architecture

This document describes the current codebase. The older files under `docs/superpowers` are useful history, but this file and the code are the current reference for agents.

## Runtime Flow

`PopcornApplication` owns one `AppContainer`. `MainActivity` creates ViewModels from that container and renders either the runtime Xtream configuration screen or the main TV experience.

On first launch, `ConfigScreen` collects the Xtream base URL, username, and password. `ConfigViewModel` saves a normalized `XtreamConnectionConfig` through `AppContainer.saveXtreamConnectionConfig`. The container then creates Xtream services for catalog refresh and playback URL construction.

Once configured, `PopcornAppContent` switches between three sections:

- Live TV: `LiveViewModel` plus `LiveScreen`.
- Movies: `MoviesViewModel` plus `MediaScreen`.
- Series: `SeriesViewModel` plus `MediaScreen` with details and episodes.

`PlaybackViewModel` owns the selected playback item. When it has a value, `MainActivity` renders `PlayerScreen` full-screen instead of a catalog screen.

## Package Map

- `com.popcorn.live`: app entry points.
- `config`: runtime Xtream configuration and SharedPreferences persistence.
- `di`: manual dependency graph and service construction.
- `xtream`: Xtream API DTOs, URL factory, OkHttp client, and normalizers.
- `catalog`: domain models plus live/media repository orchestration.
- `cache`: Room entities, DAOs, database classes, and repository stores.
- `user`: favorites, playback progress, and last-playback domain logic.
- `ui.config`: first-launch Xtream credential screen.
- `ui.live`: live TV state, ViewModel, and screen.
- `ui.media`: movie/series state, ViewModel, and shared catalog screen.
- `ui.player`: Media3 playback screen and playback selection logic.
- `ui.navigation`: app section and catalog menu models.
- `ui.components`: reusable UI components.
- `ui.theme`: Neon Velocity color and typography tokens.

## Data Flow

Catalog refresh follows this path:

```text
ViewModel.refresh()
  -> LiveCatalogRepository or MediaCatalogRepository
  -> XtreamApi
  -> XtreamNormalizer
  -> Room-backed store
  -> StateFlow-backed UI state
```

Catalog screens read cached Room data first and keep showing it if refresh fails. Refresh errors are blocking only when the relevant cache is empty.

Playback follows this path:

```text
Catalog item selection
  -> PlaybackViewModel
  -> PlaybackUrlFactory
  -> XtreamUrlFactory
  -> PlayerScreen
```

Movies and series episodes record playback progress through `UserLibraryRepository`. Live TV records the last played channel.

## Persistence

The app intentionally uses separate Room databases:

- `popcorn.db`: live catalog.
- `popcorn-media.db`: movie and series catalog.
- `popcorn-user.db`: user library state.

Schemas are exported in `app/schemas`. Keep these files in sync with entity changes. Add migrations when a schema changes after data may already exist on a device.

Runtime Xtream credentials are stored in `SharedPreferences` named `popcorn_xtream_config`. They are not part of Room and are not build-time values.

## UI And TV Constraints

Popcorn is built for TV distance and D-pad input. Catalog screens use a sidebar, section selector, search, refresh action, and grid content. The focus state is part of the visual design, not an accessibility afterthought.

When changing UI:

- Preserve clear focused, selected, empty, loading, and error states.
- Keep text readable at TV distance.
- Avoid touch-only interactions.
- Check behavior with remote-style navigation, not only mouse clicks.
- Follow `DESIGN.md` for the dark Neon Velocity visual language.

## Security And Content Boundaries

The repository must not contain media providers, playlists, real credentials, channels, movies, series, or media content. Xtream credentials and generated playback URLs are sensitive because URLs include credentials.

Do not log, snapshot, or hard-code full credential-bearing URLs. Unit tests may use fake domains and fake credentials only.

## webOS Port

The LG webOS port lives in `webos/` and is separate from the Android app. Version `0.2.0` is intentionally limited to live TV: first-launch Xtream configuration, a two-zone categories-and-channels catalog, automatic refresh with a cached catalog fallback, and native fullscreen HLS playback. It supports D-pad, OK, Back, and Magic Remote pointer input. Changing the account requires an app reset.

It is a packaged webOS web app with an ES5-compatible vanilla JavaScript UI, a native `<video>` player, `localStorage` persistence with an in-memory fallback, and a packaged JavaScript service for Xtream network requests.

Runtime flow:

```text
webOS UI
  -> Popcorn Xtream JS service
  -> Xtream provider

webOS UI
  -> local storage
  -> Xtream config and last live catalog

webOS UI
  -> native video element
  -> credential-bearing HLS playback URL
```

Package map:

- `webos/appinfo.json`: webOS application metadata.
- `webos/index.html`: webOS app entrypoint and script load order.
- `webos/js/state.js`: pure live-category filtering and progressive card limits.
- `webos/js/storage.js`: configuration and live-catalog persistence.
- `webos/js/focus.js`: D-pad, OK, Back, and pointer focus behavior.
- `webos/js/xtream`: browser-side live Xtream client, URL factory, and DTO normalizers.
- `webos/js/screens`: configuration, live catalog, and fullscreen player screens.
- `webos/js/app.js`: boot, routing, remote events, and dependency construction.
- `webos/services/xtream`: packaged webOS JavaScript service for network calls.
- `webos/scripts`: project check, package, and LG installation helpers.

The webOS service and UI must not log Xtream credentials or full playback URLs. The service keeps its own local copies of Xtream helper modules so it remains self-contained when packaged with `ares-package . ./services/xtream`.

The live catalog renders provider channels progressively and exposes an `Afficher plus` control instead of inserting thousands of cards into the older webOS browser DOM at once. Remote channel logos are displayed when available; a failed or missing logo falls back to channel initials. Catalog data remains usable from the last local cache when refresh fails, and cache write failures must not block the current screen.

The UK6300/webOS 4.x browser is treated as the compatibility floor for layout. Catalog screens use explicit Flexbox sizing instead of CSS Grid, because unsupported grid layout causes cards to become full-width blocks on older webOS engines. Every interactive control remains reachable by D-pad, while pointer hover transfers focus for the Magic Remote.

The packaged Xtream service registers its Luna handlers when the module loads and declares app-callable commands in `services.json`. Keep the browser and service copies of Xtream URL/normalizer helpers in sync because `webos/scripts/check.mjs` enforces that contract.

The fullscreen webOS Player owns a DOM-independent overlay controller with
injectable timer functions. The overlay remains visible during loading and
errors, hides 3,000 ms after playback starts, and wakes on D-pad, OK, or Magic
Remote activity. A hidden overlay removes its Return button from focus with
`aria-hidden`; the first wake-up key is consumed, while the application router
keeps priority over Back so it always exits playback immediately.
