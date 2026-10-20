# Popcorn Architecture

This document describes the current codebase. The older files under `docs/superpowers` are useful history, but this file and the code are the current reference for agents.

## Runtime Flow

`PopcornApplication` owns one `AppContainer`. `MainActivity` creates ViewModels from that container and renders either the runtime Xtream configuration screen or the main TV experience.

On first launch, `ConfigScreen` collects the Xtream base URL, username, and password. `ConfigViewModel` saves a normalized `XtreamConnectionConfig` through `AppContainer.saveXtreamConnectionConfig`. The container then creates Xtream services for catalog refresh and playback URL construction.

Once configured, `PopcornAppContent` switches between three sections:

- Live TV: `LiveViewModel` plus `LiveScreen`.
- Movies: `MoviesViewModel`, `MovieDetailsViewModel`, and `MediaScreen`.
- Series: `SeriesViewModel` plus `MediaScreen` with details and episodes.

`PlaybackViewModel` owns the selected playback item. When it has a value, `MainActivity` renders `PlayerScreen` full-screen instead of a catalog screen.

Movie and series ViewModels are created on first entering their section. This avoids
loading and preparing all three large catalogs during the initial live-TV screen.
`rememberSaveableStateHolder` retains each catalog's grid/side-menu position and
return target while fullscreen details or playback replace it.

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

The catalog OkHttp client connects directly with `Proxy.NO_PROXY`. This keeps
catalog requests independent from stale device-wide or developer proxy settings.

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

Series playback receives an ordered `SeriesPlaybackQueue` from the details screen.
The player offers the next episode, including across seasons, and shows a ten-second
countdown on completion. Returning to the series cancels the countdown. The final
episode offers a return without looping. Native video controls and native focus are disabled while
the series end screen is displayed so they cannot overlap or steal focus.
The end card groups its drawing in one offscreen layer above the video.
Films retain native replay controls at completion. Each playback has a unique session key;
progress callbacks capture their original `SelectedPlayback`, including disposal
after Back or after switching episodes. ViewModel writes are serialized so the
completion marker follows the final progress write.

The live player uses Compose controls with current/next programme information.
Up/Down zap when those controls are hidden; OK reveals them without also pausing.
The channel queue is captured when entering live playback so updates to the
last-played favorite cannot reorder it mid-zap. Live commands hide after five
seconds of playing. Loading and failure overlays provide safe French messages,
retry, and return. A D-pad track panel exposes supported live audio/subtitle tracks and a subtitle-off
choice; VOD retains native track settings with the subtitle button enabled. These
choices apply to the current playback session. Moving the Activity to the background pauses playback and
saves progress; the episode countdown is suspended outside STARTED lifecycle.

`LiveProgrammeRepository` loads only consulted stream IDs. It tries the full
Xtream schedule, then short EPG, and keeps at most 64 channels in session memory.
Successful responses expire after five minutes; errors retry after one minute.
Requests for one channel are coalesced and network concurrency is limited to
three. No Room schema or stored catalog changes are required for programme data.
Unix timestamps take precedence. Local date strings require the provider's
declared server timezone; ambiguous unavailable timing is omitted rather than
shown as a false current programme. Programme text is normalized from provider
Base64/HTML data. The guide and preview remain usable without EPG, and playback
does not depend on it.

## Persistence

The app intentionally uses separate Room databases:

- `popcorn.db`: live catalog.
- `popcorn-media.db`: movie and series catalog.
- `popcorn-user.db`: user library state, version 2.

`PopcornUserDatabase.MIGRATION_1_2` adds `watched_episodes` without modifying
favorites, playback progress, or last playback. Explicitly marking an episode
watched removes its resume entry in the same Room transaction. Marking it unwatched
removes only the watched marker. Replaying can create progress while retaining the
watched marker. Completion is recorded at playback end, or when progress reaches
both 90 percent and the last minute of a known duration. Durations under a minute
still require 90 percent. Resume requires at least 30 seconds; unknown duration
remains resumable. Watched history predating this migration cannot be reconstructed
because version 1 deleted completed progress.

Schemas are exported in `app/schemas`. Keep these files in sync with entity changes. Add migrations when a schema changes after data may already exist on a device.

Runtime Xtream credentials are stored in `SharedPreferences` named `popcorn_xtream_config`. They are not part of Room and are not build-time values.

## UI And TV Constraints

Popcorn is built for TV distance and D-pad input. Catalog screens use a sidebar, section selector, search, refresh action, and grid content. The focus state is part of the visual design, not an accessibility afterthought.

Each Android section starts on its full cached catalog: `Toutes les chaînes`,
`Tous les films`, or `Toutes les séries`. Favorites, resume, and provider
categories are optional menu filters. A non-empty search edit resets the filter
to the full catalog of the current section; selecting a menu entry afterwards
explicitly narrows the existing query. The search field displays the current
scope and result count and offers a D-pad-accessible clear action. Clearing
keeps the current menu filter and returns focus to the search field. Result
updates do not automatically move focus into the media grid. Opening a section
places focus on its search field.

`CatalogSearchQuery` applies the same local matching to items and suggestions:
case, accents, punctuation, and query word order are ignored, and every query
word must occur in the title. ViewModel state computation runs on the injected
dispatcher. Search uses cached items without issuing network requests per edit.
`SearchableCatalog` prepares normalized titles once per catalog emission, so
successive queries reuse them instead of repeating Unicode analysis per title.
Exact results retain catalog order. Only when no exact result exists, one typo
may be corrected on one alphabetic word of at least five characters; short and
numeric terms stay strict. This fallback uses a lazily prepared word/posting index,
bounded to 2,048 candidate words per corrected term. The UI labels approximate
results. Index construction and filtering run on the ViewModel dispatcher.
The search input keeps its editing draft in synchronous Compose state so rapid
keystrokes do not depend on asynchronous filtering/state publication. Leaving the
search focus group commits the query and closes editing suggestions without
stealing focus from the next catalog action.

Switching sections preserves each ViewModel's menu selection and query for the
current app session. It does not reset the selection to favorites. This state
is not persisted across process death.

`SeriesDetailsScreen` occupies the full screen and retains the catalog context on
Back. `SeriesViewingState` derives the most recent valid resume, first unwatched
episode, season list, and watched counts. The initial season follows that action;
a user-selected season stays stable as watched state changes. Episode titles drop
recognizable language, repeated series, and episode-code prefixes. The details
request is cancellable and guarded by a request id. Retry and empty states are
explicit. The series Resume menu groups active progress by series and opens its
details with the resume action ready; an item absent from the current catalog
retains direct playback as a fallback.

`MovieDetailsViewModel` enriches the selected cached movie with `vodInfo` on
demand. Requests are cancellable and guarded against stale completion. Playback
stays available before or after a failed details request. The full-screen movie
page offers resume, play from the beginning, favorites, and a scrollable synopsis;
the enriched container extension is used when starting the film.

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
