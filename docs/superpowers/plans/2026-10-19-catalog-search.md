# Catalog Search And Access Implementation Plan

> Execution: implement inline in this chat, in the current checkout, as requested by the user. Preserve pre-existing AppContainer, AppContainerTest and architecture documentation edits.

**Goal:** Find cached titles across a section without knowing their provider category.

**Architecture:** Add a pure search query matcher shared by media and live ViewModels. Expose a full-catalog menu destination, explicit scope/count labels and a D-pad clear control through the existing screens. Keep Room and Xtream contracts unchanged.

**Tech Stack:** Kotlin, Compose, StateFlow, existing fake repositories and coroutine test dispatchers.

## Task 1: Search Contract And Regression Coverage

- [x] Add `app/src/test/java/com/popcorn/live/catalog/CatalogSearchQueryTest.kt` covering `Été: demain!` matched by `DEMAIN ete`, blank queries and missing terms.
- [x] Extend `ui/media/MediaViewModelTest.kt` with two categories and synthetic series. Assert full-catalog startup, searching from a wrong category/favorites/resume, explicit category filtering after search, global scope when the query changes, and clearing.
- [x] Update `ui/live/LiveViewModelTest.kt` startup expectations and cover searching from the wrong category with no favorites.
- [x] Run `./gradlew :app:testDebugUnitTest --tests '*CatalogSearchQueryTest' --tests '*MediaViewModelTest' --tests '*LiveViewModelTest'` and confirm the new assertions expose the old behavior.

## Task 2: Local Search And Full-Catalog Access

- [x] Create `catalog/CatalogSearchQuery.kt`: normalize with `Normalizer.Form.NFD`, strip combining marks, lowercase with `Locale.ROOT`, replace non-letter/non-number runs with spaces, and require every normalized query token to occur in a normalized title.
- [x] Add `CatalogMenuIds.ALL` and `CatalogMenuItemType.All` in `ui/navigation/CatalogMenuItem.kt`.
- [x] Default `MediaUiState`, `LiveUiState` and their ViewModels to `ALL`; prepend the appropriate full-catalog menu entry and use it as fallback for a removed category.
- [x] Set `ALL` for non-blank search updates, close media details and use the shared matcher for results and suggestions. Apply `flowOn(dispatcher)` before `stateIn` for filtering work.
- [x] Remove forced favorites resets from `MainActivity` section selection while keeping playback closure.
- [x] Repeat the targeted command and resolve failures.

## Task 3: Visible Scope And Remote Search Controls

- [x] Pass the selected menu label and visible result count to the live/media headers; render them next to the search results in French with clear singular/plural wording.
- [x] Add a focus-visible `Effacer la recherche` control to `CatalogSearchField.kt`, available with both edited and collapsed search. Clearing closes the keyboard and returns focus to the collapsed search field.
- [x] Make empty search results distinguishable from empty favorites or an empty unsearched catalog.

## Task 4: Documentation, Checks And Device

- [x] Document full-catalog defaults, search matching/scope, session navigation and the Fire Stick acceptance path in `docs/architecture.md` and `docs/development.md`.
- [x] Run `./scripts/check.sh`, then `./gradlew :app:assembleDebug`; inspect the final diff and `git status --short`.
- [x] Update the connected Fire Stick with `adb install -r app/build/outputs/apk/debug/app-debug.apk`, launch Popcorn and verify catalog behavior with the D-pad.
- [x] Report actual checks and any unavailable device validation; leave the new build ready for the user's catalog tests.


## Completion Record

- Added `catalog/SearchableCatalog.kt` and its unit tests after device validation showed repeated Unicode analysis was too costly across a large catalog. Titles are normalized once per catalog emission and reused by successive searches.
- Kept the editable query in synchronous local Compose state after fast device input exposed dropped characters when it depended on asynchronous result state.
- `POPCORN_FULL_CHECK=1 ./scripts/check.sh` passed on the final source: 58 unit tests, zero failures/errors/skips, Android lint and debug APK assembly.
- Installed the final APK on the connected Fire Stick with `adb install -r`, preserving runtime configuration and user data.
- Device checks passed: full live/movie/series catalogs, searching from another provider category, full query input, suggestion selection, explicit favorites filtering and empty-state guidance, returning to all results, clearing with restored search focus, and preserving the query when switching Movies/Series. Media playback was not started.
- No Room schema or persistence contract changed. Existing AppContainer and AppContainerTest edits were preserved.
