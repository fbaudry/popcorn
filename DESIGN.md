# Popcorn TV interface

Popcorn gives programme art, channel logos and useful actions the widest area of
the screen. The catalog uses a top bar for Live, Films, Séries and settings.
A narrow rail shows category and library icons. When it receives focus, it
widens and moves the header and grid to the right. The grid keeps its columns
and tile sizes, with the far edge clipped while the rail is open. The rail
shares the catalog background. Emojis help distinguish sections and categories
and are decorative for screen readers.

## Color and type

- Compose screens use an app-specific layout scale of 85% with the system
  text size preference. Adaptive grids use the extra room for more items.
- The Noir fumée / Argent palette uses obsidian (`#0D0E11`) for the background,
  `#15181D` for panels, `#1C2025` for tiles, `#272D34` for raised surfaces
  and `#333A42` for dividers. Text uses `#F3F4F2` and `#AEB8C2`.
- Silver (`#D3DCE4`) marks focus, progress and primary actions. A primary
  action uses dark text. Red (`#DC5364`) identifies live programmes.
- Geist is bundled in four static weights for compatibility with older Fire TV
  devices. The app includes the [SIL Open Font License](app/src/main/res/raw/geist_ofl.txt).
  Catalog headings are 30 sp, the main detail title is 38 sp and body text is
  generally 15 sp. One or two lines are enough for titles in a catalog tile.
- Use 17 sp for the top tabs, 16 sp for sidebar labels, 15 sp for sidebar
  headings and 14 sp for category qualifiers.

## Motion

- The TV mosaic, its shelves, the guide and the film and series screens
  use a 1280 × 720 reference canvas. Scale it by window width and preserve
  the user’s font scaling. Focused tiles stay inside the gutter, with
  square corners and a fine luminous border. Entry and exit use 385 and
  308 ms respectively. The home-to-shelf transition is reversible over
  555 ms. See [home motion](docs/home-motion.md) for Fire TV fallbacks.

- On legacy screens, Doux is the default. Focus appears immediately. A tile can animate a halo
  or scale its artwork to 1.02 in 120 ms. The focused panel uses a 115 ms
  fade. The player control background and programme information transition
  in 155 ms.
- Use `PopcornMotion` for the shared easing and timings. Decor can move inside
  a fixed target. Controls stay available throughout transitions. Honour the
  system animation duration scale.

## Catalogs and playback

- Live tiles frame each channel logo on charcoal with a solid title band.
  A focused Live tile has a silver outline and a soft halo. Its corner
  actions sit outside the logo area, and a butter-yellow star identifies a
  favorite even when focus moves away.
- Keep the active scope visible while browsing. The search icon opens a panel
  with a D-pad keyboard and suggestions beside it.
- When a channel preview starts, the player grows from the focused tile into
  a 16:9 panel above the right side of the catalog. Pressing OK smoothly expands
  the video to fullscreen as the catalog fades out. Playback controls appear
  when the video reaches fullscreen. The search control reappears as focus
  leaves the tile during browsing.
- Films and Séries show the resume row when it has content. A fixed panel next
  to the poster grid crossfades to the focused title and its synopsis. The
  panel stays outside remote navigation so OK opens the focused title’s details.
- Details use a softly graded backdrop when the provider supplies art. The
  scrim keeps metadata and playback actions readable. Settings and player
  controls use the same palette and focus states.

## Remote interaction

- Use a silver outline for focus on media artwork and controls. Keep buttons
  compact around their labels. Selection in the sidebar and top tabs uses a
  dark, raised surface.
- Keep the order of actions predictable with Up, Down, Left, Right and OK.
  Left from a grid returns to the active filter. The Live catalog focuses the
  first playable channel on entry. In fullscreen Live, OK reveals hidden
  controls. Back returns to the channel tile or sports poster that opened
  playback, even after zapping. Films and Séries restore the item that opened
  a details view or player.
- Fit important controls and text within the TV safe area. Use gradients and
  stable layouts that also render on older Fire TV hardware.
