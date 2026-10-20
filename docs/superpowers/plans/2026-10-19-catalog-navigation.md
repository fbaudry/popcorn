# Catalog navigation implementation

1. Extract shared sidebar/header chrome. Keep library filters fixed, categories
   scrollable and the header quiet when the cached catalog is ready. Provide a
   header action slot for Live TV integration.
2. Add conservative display labels and pure tests for recognized/unknown language
   prefixes, category qualifiers, preserved quality labels and valid metadata.
3. Apply the chrome to movie/series catalogs. Add progress and useful metadata
   to poster cards and recovery actions to loading/empty/error states.
4. Hoist grid/sidebar states above details. Save return targets, restore focus
   on grid entry, and reset scroll only when query/filter changes. The host
   preserves section state while playback is open.
5. Run label tests and integrated unit/lint/APK checks, then verify D-pad and
   return behavior on Fire TV without resetting installed application data.

Implementation runs in the current checkout under the user's explicit product
authorization. No separate approvals, commits, installations or device power
actions are performed by this subtask.
