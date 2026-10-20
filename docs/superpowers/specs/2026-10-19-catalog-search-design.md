# Catalog Search And Access

Date: 2026-10-19
Status: Approved scope: product audit workstream 1, requested for implementation in this chat.

## Goal

Find a cached title without knowing the provider category, using the Fire TV remote.

## Approaches Considered

1. Search across the current section, with an explicit full-catalog destination and optional menu filters. Reuses the existing Live, Movies and Series screens and fixes the observed false absence of a title. Selected approach.
2. A unified search screen mixing channels, movies and series. Requires new routing and mixed result rendering; defer until the individual catalog journeys are validated.
3. Keep category-scoped search and explain its scope. Improves wording but still requires knowing a title's category.

## Behavior

- Live, Movies and Series start on their entire cached catalog, even without favorites or provider categories.
- The first menu entry is respectively `Toutes les chaînes`, `Tous les films` or `Toutes les séries`.
- Entering or changing a non-empty search selects the full catalog for the current section. Searching from favorites, resume or a provider category therefore finds items elsewhere in that section.
- After entering a query, choosing a menu entry explicitly narrows those results. Its name and the result count remain visible above the grid. Editing the query starts a full-catalog search again.
- Clearing search restores the unsearched contents of the current menu destination. A remote-accessible clear control returns focus to the search field.
- Search and suggestions share matching rules: case, diacritics and punctuation are ignored; every query word must occur, in any order. Preserve provider order; do not add approximate typo matching.
- Switching sections preserves each section's current menu and query for the current app session. Returning to a section no longer forces favorites.
- Editing search closes any open series details so matching results become visible.

## Implementation Boundaries

- A shared pure `CatalogSearchQuery` handles matching. Construct it once per state computation and run catalog filtering on the injected ViewModel dispatcher.
- `SearchableCatalog` prepares normalized titles once per cached-catalog update and reuses them across queries. This is an in-memory prepared catalog, not a persisted full-text index. The editable field keeps a synchronous local draft while result state is computed asynchronously.
- Reuse existing stores and cached metadata. No network request per keystroke, database migration, dependency change or credential access.
- Keep the current TV layout, D-pad focus treatment, favorites, resume, playback and cache error behavior.
- Series detail redesign, watched history, episode chaining, EPG, persistent navigation across process death and the webOS app remain separate workstreams.

## Verification

- Unit tests cover accented and punctuated titles, word order, full-catalog defaults, cross-category searches from category/favorites/resume, explicit filtering after a query, removed categories, suggestions and clearing.
- Run targeted ViewModel/matcher tests, then `./scripts/check.sh` and `./gradlew :app:assembleDebug`.
- Install the debug APK over the current Fire Stick app with `adb install -r`; preserve application data. If update signing is incompatible, stop deployment and retain the built APK.
- On the Fire Stick, use D-pad navigation to find the previously located series from another category, verify the visible scope, clear the query, check explicit filters and switch sections. Do not start media playback as part of catalog validation.
