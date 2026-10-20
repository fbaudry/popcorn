# Catalog navigation and presentation

The user delegated product decisions for the remaining TV roadmap. This slice
improves movie/series browsing and provides shared catalog chrome for Live TV.

The selected approach keeps the familiar sidebar and poster grid, with a compact
header and fixed All/Favorites/Resume entries above independently scrolling
categories. A reduced icon rail would hide useful category names; horizontal
editorial shelves would require recommendation data the application does not
currently have. The existing catalog model and provider order remain suitable.

`CatalogSidebar` and `CatalogHeader` own shared visual navigation. Category titles
remove only recognized language prefixes; their language remains visible as a
short qualifier so equivalent categories can be distinguished. Unknown prefixes,
quality variants, identifiers and raw searchable titles remain intact. Movie and
series cards show readable titles, useful year/rating metadata, resume state and
progress. Zero or malformed ratings are omitted.

Grid and sidebar scroll states live above the series-details branch. The host
keeps section state with `SaveableStateHolder` while fullscreen playback removes
the catalog from composition. Selecting a card records a return target; the grid
restores it when re-entered. It waits for the saved layout and scrolls only if
the target is no longer visible. A different query/filter resets the results to
the top. Search does not request initial focus when a card is being restored.

Every action remains reachable by D-pad and uses an explicit focused treatment.
Loading, empty and failed states have concise French copy and useful recovery
actions. This slice does not change repositories, persistence or series playback.

Verification combines pure label tests with the existing unit/lint/build checks,
then Fire TV navigation through a scrolled grid, series details, playback,
favorites, search and section switching. Test installation and device control
belong to the coordinating agent.
