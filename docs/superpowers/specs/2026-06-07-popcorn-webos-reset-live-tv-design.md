# Popcorn webOS Live TV Reset Design

Date: 2026-06-07
Status: Approved approach, written for user review before implementation planning

## Context

Popcorn currently contains two application surfaces:

- the Android TV / Fire TV app under `app/`;
- a separate LG webOS app under `webos/`.

The Android app must remain unchanged. The existing webOS app should be removed and rebuilt from scratch as a smaller Popcorn-themed LG TV application focused only on live channels and playback.

The user has approved approach 1: reset the `webos/` application, keep only the useful packaging and install shape, and rebuild a lightweight vanilla JavaScript webOS app with a small packaged Xtream service.

## Goals

1. Replace the current `webos/` app with a new minimal LG webOS app.
2. Keep the Android app and Android documentation untouched except for future webOS-specific documentation cleanup if needed.
3. Provide first-launch Xtream configuration on the TV.
4. Show a Popcorn-themed live channel catalog using the approved grid layout.
5. Let the user open a channel with OK/click and watch it in fullscreen playback.
6. Preserve LG remote usability: D-pad, OK, Back, and pointer click.
7. Keep the code small enough to reason about and maintain.

## Non-Goals

- Do not modify the Android app under `app/`.
- Do not add movies, series, favorites, continue watching, or playback progress.
- Do not preserve the current webOS screen structure, library screens, or player overlay implementation.
- Do not bundle providers, playlists, sample channels, real credentials, or media content.
- Do not publish to the LG Content Store.
- Do not add a framework such as React, Vue, Enact, or Compose for Web.
- Do not add account sync or any remote backend other than the user's Xtream-compatible provider.
- Do not transcode streams or solve provider-side codec incompatibilities.

## Target Platform

Primary target remains LG webOS TV, including older webOS 4.x devices such as the previously used UK6300 class TV.

The implementation should favor conservative browser features:

- plain JavaScript loaded by `index.html`;
- CSS Flexbox for the shell and grid layout;
- native `<video>` for playback;
- local browser storage for configuration and cache;
- packaged webOS JavaScript service for Xtream network calls.

Modern browser APIs can be used only when they are safe on the target or have a fallback.

## Reset Policy

The implementation should delete the current webOS product code and rebuild the app around the new scope.

Remove or replace:

- existing multi-section screens for home, movies, series, favorites, continue watching, and settings;
- old catalog/library abstractions that exist only to support removed features;
- old webOS tests that assert removed behavior;
- old CSS and JavaScript that make the app harder to understand than a clean rebuild.

Keep or recreate in simpler form:

- `webos/appinfo.json` metadata, app id, icons, and package identity;
- `webos/package.json` scripts for test, check, package, and install;
- `webos/scripts/package.sh` and `webos/scripts/install-lg-tv.sh`, adjusted only as needed for the new layout;
- a packaged Xtream service for reliable provider requests on webOS;
- small shared helpers only when they directly support configuration, channel catalog, focus, or playback.

## Product Structure

After launch, the app has only three major states:

```text
No config
  -> Configuration screen

Configured
  -> Live channel catalog
  -> Fullscreen player when a channel is opened
```

There is no landing page and no marketing screen. The configured app opens directly on the live channel catalog.

## Configuration

When no valid Xtream configuration exists, show a TV-friendly configuration screen with:

- Popcorn identity;
- server URL;
- username;
- password;
- save button;
- visible validation and save errors.

Configuration values are stored locally on the TV. They are not read from `.env`, not committed, and not logged.

The save flow should:

1. trim and normalize the base URL by removing trailing slashes;
2. require a non-empty base URL, username, and password;
3. store the configuration locally;
4. load the live catalog;
5. switch to the channel grid when the catalog can be requested.

If the catalog request fails, keep the user on a recoverable state with an error message and the ability to edit credentials.

## Live Catalog

The catalog screen uses the approved option B: a Popcorn TV grid.

Layout:

- left rail with Popcorn branding and live categories;
- main pane with title, refresh action, search field, status text, and channel grid;
- channel cards with logo or fallback initials;
- stable focus styling for every interactive element.

Catalog features:

- fetch live categories;
- fetch live streams;
- select category from the rail;
- show all channels when no category is selected or when "Toutes" is selected;
- local search by channel name;
- manual refresh;
- loading, empty, and error states.

The first focused item after a successful load should be the first visible channel. If no channel is visible, focus should move to search, refresh, or the first category depending on what is available.

## Playback

Opening a channel starts fullscreen playback with native `<video>`.

Required behavior:

- OK/click on a channel opens the player;
- the player fills the screen and is not displayed inside a card;
- Back exits playback and returns to the catalog;
- playback errors show a concise overlay message without exposing credentials;
- channel title is available in the overlay or initial loading state;
- previous/next channel controls are out of scope for the first reset.

Playback URL construction should support live HLS first:

```text
{baseUrl}/live/{username}/{password}/{streamId}.m3u8
```

A `.ts` fallback is not part of the first reset. It can be added later as an isolated retry path if LG validation shows the HLS URL is not enough for the user's provider:

```text
{baseUrl}/live/{username}/{password}/{streamId}.ts
```

Full credential-bearing playback URLs must never be logged or shown in UI errors.

## Architecture

Use a small vanilla webOS architecture:

```text
index.html
  -> app bootstrap
  -> router/state
  -> config screen
  -> live catalog screen
  -> player screen

UI
  -> storage
  -> Xtream client/service bridge
  -> packaged Xtream service
  -> Xtream provider
```

Planned modules:

- `js/app.js`: bootstraps storage, service bridge, global key handling, and initial route.
- `js/state.js`: small in-memory app state for config, categories, channels, selected category, search, and player.
- `js/storage.js`: local configuration and live catalog cache.
- `js/xtream/client.js`: UI-side bridge for service calls.
- `js/xtream/urlFactory.js`: credential-safe URL construction helper.
- `js/xtream/normalizer.js`: live category and channel normalization.
- `js/focus.js`: remote and pointer focus handling.
- `js/screens/configScreen.js`: configuration render and actions.
- `js/screens/liveScreen.js`: rail, search, refresh, grid render, and channel selection.
- `js/screens/playerScreen.js`: fullscreen video lifecycle.
- `services/xtream/xtreamService.js`: packaged service handlers for live catalog requests.

The implementation should use these names unless an existing packaging constraint requires a small adjustment. The responsibilities should stay similarly narrow.

## Xtream Service

The packaged webOS service should expose only the commands needed by the reset:

- validate or request live catalog using stored or passed config;
- fetch live categories;
- fetch live streams.

The service should normalize provider responses before returning them to the UI:

- category id as string;
- category name as string;
- stream id as number;
- channel name as string;
- category id as string or null;
- logo URL as string or null.

The service must not log:

- username;
- password;
- full request URLs;
- full playback URLs.

Errors returned to the UI should be short and user-facing, with lower-level detail kept credential-safe.

## Storage

Use a minimal storage layer:

- configuration in `localStorage`;
- live catalog cache in `localStorage`;
- in-memory fallback when storage fails.

Because this reset only supports live channels, no IndexedDB layer is required in the first implementation unless localStorage proves too small for realistic provider catalogs.

Stored records:

- `config`: normalized base URL, username, password;
- `liveCatalog`: categories, channels, timestamp.

The app should continue to show a freshly fetched catalog even if cache persistence fails.

## Focus And Remote Navigation

The app must remain usable without mouse or touch.

Required key behavior:

- arrows move focus between rail, search, refresh, and channel cards;
- OK/Enter activates the focused element;
- Back exits the player or returns from transient UI states;
- pointer hover can update focus;
- pointer click performs the same action as OK.

Focus rules:

- focused item has a clear cyan treatment;
- focus must not resize layout enough to shift neighboring cards;
- selected category and focused category must be visually distinct;
- rendered lists should restore focus to the closest available item after filtering or refresh.

## Visual Direction

Use the existing Popcorn identity, but simplify the visual system for performance:

- dark cinematic background;
- cyan accent for active/focused state and primary actions;
- Popcorn branding in the left rail;
- card radius around 10-14px;
- strong readable typography for TV distance;
- no decorative marketing hero;
- no nested cards;
- no heavy blur effects required for catalog grids.

All visible in-app copy should stay in French unless it is technical metadata.

## Error Handling

The app should provide clear states for:

- missing configuration;
- invalid configuration fields;
- catalog request failure;
- empty catalog;
- no search result;
- playback load failure;
- storage write failure.

Catalog errors should not black-screen the app. If cached channels exist, show cached data with a refresh error notice. If no channels exist, show an error state with actions to retry and edit configuration.

Playback errors should return the user to a controllable state and allow them to go back to the catalog.

## Testing And Validation

Replace the old webOS tests with tests for the new scope:

- URL construction for live playback and Xtream API requests;
- normalization of live categories and channels;
- storage save/load and storage failure fallback;
- focus movement across categories, search, refresh, and grid cards;
- routing between configuration, catalog, and player;
- credential-safe error handling.

Validation commands should remain under `webos/`:

```bash
npm test
npm run check
npm run package
```

Manual validation on the LG TV should cover:

- first launch configuration;
- category navigation with remote;
- search with remote input;
- opening a channel;
- Back from player to catalog;
- refresh after app restart.

## Documentation Updates

After implementation, update webOS-specific documentation to match the reset:

- remove claims that the webOS app supports movies, series, favorites, progress, or continue watching;
- document first-launch Xtream configuration;
- document packaging and LG install commands;
- keep Android documentation intact unless it references obsolete webOS scope.

## Planning Defaults

The first implementation should use these defaults:

- HLS live playback only, with no `.ts` fallback in the first pass.
- The module names listed in the architecture section.
- `localStorage` catalog cache with in-memory fallback, not IndexedDB.
- No previous/next channel controls in the first reset.
