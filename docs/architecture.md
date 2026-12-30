# Popcorn Architecture

This document describes the current codebase. The older files under `docs/superpowers` are useful history, but this file and the code are the current reference for agents.

## Runtime Flow

`PopcornApplication` owns one `AppContainer`. `MainActivity` creates ViewModels from that container and renders either the runtime Xtream configuration screen or the main TV experience.

On first launch and when editing **Connexion Xtream** in **Paramètres**, `ConfigScreen` collects the Xtream base URL, username, and password. `AppContainer.saveXtreamConnectionConfig` checks the normalized credentials with the Xtream account endpoint before saving them and publishing the new catalog and playback services. Cancellation before saving stops the verification request. Once the save begins, the configuration and new services are published together. Failed checks leave the active connection and its data available.

Room files for the catalogs and library are scoped by server URL and username. Changing only the password keeps the same local data. For an existing installation, its original account keeps the existing Room files. Other accounts use files suffixed with a hash of the server URL and username.

For a configured account, `ProfileHost` opens the last selected profile or asks
who is watching. An installation with existing history first offers to assign it.
`CatalogSessionViewModel` owns a ViewModel store per active account and library
owner. Switching drains accepted player writes before creating a new session.
Account services and catalog caches are shared by the two profiles. Each session
has its own library repository, filters, search drafts and navigation state.

After profile selection, the splash covers the catalog while Live reads Room and
checks for a refresh. Once Live has a displayable result, including an empty
catalog or a refresh error, the splash fades to [Première séance](premiere-seance.md)
for an unconfigured profile, or to **Accueil**. Film and series sync and artwork
loading can continue in the background. Each catalog session owns a
`PremiereSession`. An unfinished draft stays in memory. Confirmed preferences
are stored as JSON in `ProfilePreferences`, keyed by account and library owner.
New drafts select discovery posters. A saved preference without `mysteryEnabled`
keeps the mystery ticket. The opaque overlay suppresses drawing of the mosaic
until its closing fade, while retaining layout and navigation state.

`PopcornAppContent` switches between four sections:

- [Accueil](home-mosaic.md) uses `HomeScreen` to combine bounded media previews,
  the profile’s library, recently watched stations and the current programme.
- [Direct](live-navigation.md) uses `LiveViewModel`, `LiveScreen` and `LiveGuideScreen`.
  Back from the guide follows its entry point, either Accueil or the channel grid.
- Movies: `MoviesViewModel`, `MovieDetailsViewModel`, and `MediaScreen`.
- Series: `SeriesViewModel` plus `MediaScreen` with details and episodes.

`PlaybackViewModel` owns the selected playback item. When it has a value, `MainActivity` renders `PlayerScreen` full-screen instead of a catalog screen.

The full-screen player and live preview share `playbackRenderers`. Media3 tries
the platform audio renderer first, then its FFmpeg audio extension. Media3 maps
MPEG audio layers I, II and III to the FFmpeg decoder named `mp3`. This is the
only decoder enabled in the native build. No FFmpeg video renderer is packaged.

The Home route also hosts the full-screen shelves. The actual preview bounds
control playback. `rememberHomePreviewFrame` holds an already playing surface
for up to 900 ms during the slide. It exposes only changes to effective bounds
so a disappearing window does not invalidate the entire catalog. Returning
from a collection to hidden rows cannot start a decoder.

After startup, the idle dashboard prepares each side preview and its first
two rows in stages. Only the active row can take focus. Mounted posters are
limited to the visible window and its neighbors. Search action updates invalidate
only readers of `LocalCatalogSearch`. Programme updates reach the TV column
and its preview through a deferred lookup. The guide keeps a snapshot while
hidden and reads the latest programmes on entry. See [Home motion](home-motion.md).

[Catalog categories](home-mosaic.md#rubriques-du-catalogue) use a directory
scoped to the current account and a separate selection for the active viewer.
The directory retains the raw source name, format and opaque ID. Room emits
index revisions. Background work reads small title samples and prepares up to
four previews, including one alternate. Focus never invokes that reader.
A category shelf carries an empty collection and a typed menu ID so the gallery
and scoped search both use the complete category.

[Discovery](home-mosaic.md#titres-de-découverte) and casting use bounded position
windows and language/category index seeks. They read at most 288 lightweight
movie rows and 208 series rows, then up to 80 cards per format, without plots.
A revision check discards stale results. Ranking uses the profile language and
keeps unknown editions eligible. The paged catalog and search retain their order.

The ranked cards and the [À deux](home-mosaic.md#à-deux) mood index are
published together from a background dispatcher. Each distinct genre or fallback
category is classified once per sample. Category keys include the format. Choosing
a pair filters this in-memory order without new database or network requests.
Only joint matches earn a badge. Otherwise, separate matches alternate.

The collection expands from its measured source in 613 ms and folds back in
467 ms. The grid masks the flash wherever the background is already opaque.
The first 40 titles can be read from a bounded alphabetical index range while
the complete filters are computed. See [TV profiling](tv-profile.md).

Movie and series catalogs open on demand when entering a section or searching
across sections. The Home mosaic reads small projections directly from Room.
`rememberSaveableStateHolder` retains the catalog and side-menu state while
details or playback replace it. Films and Séries restore their return target.
Live focuses the first playable channel on entry. When opening fullscreen
playback, it keeps the originating channel tile or sports poster in the
saveable catalog state, independently of the current stream. Back restores
that target, scrolling it into view if needed. If a sports poster is gone,
Live tries its channel in the current grid before falling back to the first
playable channel. Back leaves fullscreen Live and OK reveals hidden controls.

Pendant que Live est affiché, Popcorn récupère les rencontres de Liverpool,
Nantes, PSG, Barça, Arsenal et Manchester City dans leurs calendriers officiels,
celles du Real Madrid dans le calendrier de LaLiga, et les séances de F1 dans
Jolpica-F1. En Ligue des champions, le flux UEFA prend la priorité sur les
calendriers des clubs. L’UEFA doit fournir deux équipes et un coup d’envoi
confirmés. Les créneaux de phases finales sans affiche sont écartés.

La rangée Sport à la une commence vingt minutes avant un événement. Elle
utilise les annonces de diffusion officielles quand elles sont disponibles,
notamment le programme CANAL+ pour la Ligue des champions, et interroge
TheSportsDB pour compléter le visuel et la chaîne. Les écussons officiels
peuvent servir de visuel de repli. Le bouton de lecture ouvre uniquement une
chaîne retrouvée dans le catalogue du compte.

## Package Map

- `com.popcorn.live`: app entry points.
- `config`: runtime Xtream configuration and SharedPreferences persistence.
- `di`: manual dependency graph and service construction.
- `xtream`: Xtream API DTOs, URL factory, OkHttp client, and normalizers.
- `catalog`: domain models plus live/media repository orchestration.
- `cache`: Room entities, DAOs, database classes, and repository stores.
- `user`: favorites, playback progress, and last-playback domain logic.
- `ui.config`: first-launch Xtream credential screen.
- `ui.home`: personalized entry and shortcuts.
- `ui.live`: live TV state, ViewModel, channels, programmes and guide.
- `ui.media`: movie/series state, ViewModel, and shared catalog screen.
- `ui.player`: Media3 playback screen and playback selection logic.
- `ui.onboarding` handles profile setup, local ranking and feedback.
- `ui.profile`: profile selection, switching and history attribution.
- `ui.navigation`: app section and catalog menu models.
- `ui.components`: reusable UI components.
- `ui.theme`: Popcorn TV color and typography tokens.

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

Catalog screens read cached Room data first and keep showing it if refresh fails.
An interrupted VOD item read preserves the last readable catalogue or the
initial movie preview. With no readable items the screen offers a retry.
A completed refresh lets the failed reader reopen Room.
Films and Séries use indexed windows of up to three pages of 40 cards. Each
cursor follows its category and the last item ID across a refresh. Explicit
search, language selection and filters can read the complete lightweight
title projection, including titles outside the visible window. The projection
excludes posters and synopsis. Films checks freshness on entry and refreshes in the background
if there is no successful sync or the last one is more than 12 hours old.
Automatic refreshes reuse Live data for one hour and Séries data for six hours.
Manual refresh bypasses these intervals. Once Live is ready, Popcorn also
refreshes stale VOD catalogs without opening their screens.

[MediaTile](../app/src/main/java/com/popcorn/live/ui/media/MediaTile.kt) uses
one Coil request sized from the outer card constraints. FIT bounds the decode
and the painter supplies the aspect ratio. A provisional 2:3 slot holds the
caption in place while a poster loads. The inner artwork never changes the
request size. Cards with text use Inside for portraits and Crop under a fixed
scrim for panoramas. Small home covers use Fit for either orientation. The
preview line reads the current focus target and the same poster lists as the
grid, so moving focus needs no artwork or metadata request. The buttons retain
their accessible titles. Four reusable gradients are selected by title
without bitmap readback. The parent owns focus, zoom, clicks and progress.
See [artwork framing](home-mosaic.md#cadrage-des-affiches).

`HomeRankingHistory` holds the existing list of up to twelve consulted IDs
for one home visit per profile. Closing the shelves refreshes that list.
Changing session, visit or learning mode creates a new snapshot. Media
and category ranking share it. `PremiereSession` persists visits as before.

The initial Live tiles, recent playback and the first VOD posters are preloaded
into the same Coil disk cache used by the screens. The warmup then fetches catalog
artwork one request at a time, with up to 144 VOD posters per catalog during backfill,
and stops when the cache reaches three quarters of its limit,
leaving room for artwork loaded while browsing. It respects the provider's HTTP
cache headers and pauses when playback starts or the app leaves the foreground.

Playback follows this path:

```text
Catalog item selection
  -> PlaybackViewModel
  -> PlaybackUrlFactory
  -> XtreamUrlFactory
  -> PlayerScreen
```

Movies and series episodes record playback progress through the session's
`UserLibraryRepository`. Live TV records the last played channel on the first
rendered fullscreen frame, including a preview promoted with a rendered frame.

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
Up/Down zap when those controls are hidden. OK reveals the controls and focuses
the playback action. One Back restores the launch target, including when a panel
is open or a stream has failed.
The channel queue is captured when entering live playback so updates to the
last-played favorite cannot reorder it mid-zap. Live commands hide after five
seconds of playing. Loading and failure overlays provide safe French messages,
retry, and return. A D-pad track panel exposes supported live audio/subtitle tracks and a subtitle-off
choice; VOD retains native track settings with the subtitle button enabled. These
choices apply to the current playback session. Moving the Activity to the background pauses playback and
saves progress; the episode countdown is suspended outside STARTED lifecycle.

`LiveProgrammeRepository` loads only consulted stream IDs. It tries the full
Xtream schedule, consults short EPG if the current listing is missing and
keeps at most 64 channels in session memory.
Successful responses expire after five minutes; errors retry after one minute.
Requests for one channel are coalesced and network concurrency is limited to
three. No Room schema or stored catalog changes are required for programme data.
Unix timestamps take precedence. Local date strings require the provider's
declared server timezone; ambiguous unavailable timing is omitted rather than
shown as a false current programme. Programme text is normalized from provider
Base64/HTML data. The live player shows programme information when EPG is
available, independently of playback.

The fullscreen Live player scans lightweight title batches in Room for the
current EPG programme. It looks up movies first and reads series only when no
movie matches. It loads the winning card by ID and repeats the lookup when the
catalog refreshes. Accueil and episode resumes query the relevant IDs directly.
Matching ignores accents, punctuation and provider version labels.
A release year in parentheses filters out candidates with a different known
year. The first matching film in catalog order is suggested. A series is
suggested when it is the sole match and no film matches. The lookup uses the
local catalog. A matching programme shows a floating suggestion above the fullscreen
video, separate from the programme banner. Its **Voir la fiche** button takes
focus for up to five seconds and opens the film or series details. The film
page can show the programme description while richer catalog data loads.
Back returns to the original channel without showing the same suggestion again.

## Persistence

The app intentionally uses separate Room databases:

- `popcorn.db`: live catalog.
- `popcorn-media.db`: movie and series catalog, version 6.
- `popcorn-user.db`: user library state, version 4.

`PopcornMediaDatabase.MIGRATION_5_6` builds `series_index` offline from existing
series in catalog order. It indexes the item ID and the pair of category ID
and position. Catalog replacement populates this index in the same transaction
as series and metadata. The previous database version remains unsupported for
downgrade. Keep the migration and schema when reverting the UI.

`PopcornMediaDatabase.MIGRATION_4_5` and `PopcornUserDatabase.MIGRATION_3_4`
record changes to the DAO contracts for genre projections and watched series
per profile. Both migrations leave tables, indexes and rows unchanged.

`PopcornUserDatabase.MIGRATION_1_2` adds `watched_episodes` without modifying
favorites, playback progress, or last playback. Explicitly marking an episode
watched removes its resume entry in the same Room transaction. Marking it unwatched
removes only the watched marker. Replaying can create progress while retaining the
watched marker. Completion is recorded at playback end, or when progress reaches
both 90 percent and the last minute of a known duration. Durations under a minute
still require 90 percent. Resume requires at least 30 seconds; unknown duration
remains resumable. Watched history predating this migration cannot be reconstructed
because version 1 deleted completed progress.

`PopcornUserDatabase.MIGRATION_2_3` adds `profileId` to the keys of all four
library tables. Migration keeps existing rows under `legacy`. The selector can
assign all rows to one profile or preview a split between Chloé and Florian.
The split checks the account's cached Direct catalog by exact stream ID.
Dedicated sports channels go to Florian. Films, series, episodes marked as
watched and all other channels go to Chloé. The preview reports channels
missing from the catalog, which are kept under Chloé. If Direct data is needed
and the cache is empty, the app loads the catalog before it can offer a split.

The app stops and drains the legacy session, confirms the preview is current
and moves rows in a single transaction. A target with existing data blocks
the assignment. Deferring keeps the `legacy` library usable. Profile selection
is stored per Xtream account in `popcorn_profiles`.

Schemas are exported in `app/schemas`. Keep these files in sync with entity changes. Add migrations when a schema changes after data may already exist on a device.

Runtime Xtream credentials are stored in `SharedPreferences` named `popcorn_xtream_config`. They are not part of Room and are not build-time values.

## UI And TV Constraints

Popcorn is built for TV distance and D-pad input. Catalog screens share a top bar for section selection and settings. The sidebar contains filters, while the main area shows search and catalog content. The focus state is part of the visual design, not an accessibility afterthought.

On Android, the live catalog opens on Favorites when it has a visible favorite,
then falls back to France when present or to Toutes les chaînes. France, Sport,
Événements sportifs and Cinéma are generated from the cached provider catalog.
The grouped channels retain their first provider position, with HD as the
default when offered. Numbered event streams are sorted within their series.
The quality picker on a tile retains access to every stream in the group.
Remaining provider categories stay in provider order and the platform categories
appear after them. Toutes les chaînes displays the complete catalog in provider
order with separate streams. No stored channel IDs or catalog data are rewritten.

The top bar offers section navigation, search, settings and the profile drawer.
Settings opens account editing and the device-wide live preview mode.
After navigation input, a directly focused Live tile can start one preview player
after three seconds. The first video frame animates from that tile to a 16:9
overlay in the upper-right of the catalog. The grid keeps its layout and focus.
The grid preview plays with sound by default. Accueil uses the same preview
component in the central tile with muted sound, unless previews are disabled.
An already prepared muted preview can survive up to two seconds inside a
collection so that releasing the decoder does not interrupt the transition.
Opening search or settings, losing the foreground or starting another stream
ends this grace period. Selecting the previewed channel promotes the player.
Settings can mute the preview or disable it. OK on a channel whose preview has
started animates the bounds of the same video surface. The surface stays
attached to the prepared Media3 player with its existing stream and buffer.
The catalog fades during this transition. OK can reveal the playback controls
while the preview grows. A muted preview enables sound on entry to fullscreen
playback. Moving focus, leaving Live, or pausing during browsing releases the
preview. Fullscreen uses the normal pause and retry controls.

[Home](home-motion.md) reads bounded previews. [Collections](catalogue-filters.md)
use the paged catalog for full sections and an ordered snapshot for curated
shelves. The latter uses both the media kind and ID, even in a mixed search.
`CatalogViewModels` owns one `TvNavigation` per profile. Its bounded search
history retains the query, focus, filter and originating detail across Activity
recreation. Changing profiles discards that session. No catalog goes into a
saved-state Bundle. `CatalogPages` shares a transition clock with grid cells
and keeps the source shelf for the reverse transition.

The home guide and the mosaic share one reversible `HomeTravel` clock
during the section change. `CatalogPages` retains the departing page for
the slide. During startup the hidden Live page prepares the guide without
requesting programme data or taking focus. It retains the last active Live
surface on exit, avoiding a grid rebuild after each trip to the guide.
`LiveScreen` keeps the grid’s own guide local. A short Up from
the mosaic guide filters returns home. A long Up searches the category.

The magnifying glass and a long Up press open [contextual search](catalogue-filters.md).
The mosaic starts in **Partout**. A shelf searches its full section or library
list, including both movies and series for mixed shelves. The guide starts in
the current TV category. Each screen handles the shortcut once so a short Up
still moves focus. During playback Up remains a playback command. The live
player’s own search button parks playback and closing search restores it,
unless a new channel was selected.

`CatalogSearchHost` preserves the query while changing scope. A current channel result
starts live playback. A future programme opens the [TV guide](live-navigation.md). A movie or series result opens its details. Back
restores the search result and then the original screen. Mixed results are
ranked by match position and deduplicated by content type and ID.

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
The fullscreen search input keeps its editing draft in Compose so rapid
keystrokes can update independently of asynchronous result publication.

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

Film and series details use Xtream as their metadata and artwork source.

When changing UI:

- Preserve clear focused, selected, empty, loading, and error states.
- Keep text readable at TV distance.
- Avoid touch-only interactions.
- Check behavior with remote-style navigation, not only mouse clicks.
- Follow `DESIGN.md` for the Popcorn TV visual language.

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
