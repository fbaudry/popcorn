# Popcorn TV interface

## Which screen are you changing?

Use the catalog conventions below for the layout with top tabs and a side
rail. For the three-column home, its shelves, **Tout voir**, the programme
guide and their search and playback flows, use the [TV mosaic](#tv-mosaic)
section. A visual change must preserve the initial focus, remote shortcuts,
focus order and return destination of the screen being edited.

## Catalog with a side rail

Popcorn gives programme art, channel logos and useful actions the widest area of
the screen. The catalog uses a top bar for Live, Films, Séries and settings.
A narrow rail shows category and library icons. When it receives focus, it
widens and moves the header and grid to the right. The grid keeps its columns
and tile sizes, with the far edge clipped while the rail is open. The rail
shares the catalog background. Emojis help distinguish sections and categories
and are decorative for screen readers.

### Color and type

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

### Motion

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

### Catalogs and playback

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

### Remote interaction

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

## TV mosaic

The [mosaic implementation][mosaic] shares the Popcorn logo and Geist
typeface with the catalog. Keep the three-column layout, warm accents and
focus behavior below. See the [home motion guide][motion] for the Fire TV
fallbacks and test cases.

### Home

Keep the existing sign-in, loading animation and handoff to home. In the
header, leave the original Popcorn logo on the left and search, the clock,
settings and the available profile control on the right. The first focus
lands on the large live tile. Avoid a separate hero above the three columns.

| À découvrir | Guide TV | Ciné & séries |
| --- | --- | --- |
| One to four discovery posters, or the optional mystery ticket above **Mon envie** and **Autre idée** | A live preview, programme information and up to four distinct channel shortcuts | One to four posters with shared outer edges |
| ↓ Discovery shelves | ↓ Programme guide | ↓ Film and series shelves |

At the bottom of a column, ↓ opens the section shown above. OK on the
heading opens the same section. ↑ from a heading reaches search. Preview
the active section below the tiles so the viewer can see where ↓ leads.
Keep the footer hints visible and update them when the Back action changes.

- **À découvrir** defaults to posters from its own shelves for a new profile.
  Share the Cinema grid and zoom. OK opens details and holding OK opens feedback.
  Keep **Séance mystère** for profiles saved before this choice existed. The
  viewer can switch either way in **Mon univers → Ton accueil**.
- **Séance mystère** hides the title and artwork until the first OK. The next
  OK opens the title’s details or resumes an existing viewing. **Mon envie**
  opens the mood picker. **Autre idée** rotates through suggestions. If no title
  qualifies, give access to the catalog and explain missing runtime data
  when the viewer chose **30 min max**. Align the pair of buttons with
  both outer edges of the ticket above them.
- **À deux** starts with **Choisir ensemble** in a discovery shelf. Each
  person chooses a mood. Back during the second choice edits the first.
  Prefer titles matching both moods, then either, then the available pool.
  Focus the first suggestion. Hide this flow in **30 min max** mode.
- **Guide TV** gives the first pin priority just after onboarding. It then
  uses the last station, pins and stations from the chosen country, followed
  by recent stations and available catalog entries. With previews enabled,
  the central video is muted. Moving between logos updates the programme
  line. OK plays the selected channel. Keep the title legible before the
  first frame. Leave the channel accessible without a schedule or logo.
- **Ciné & séries** can vary its selection when home is revisited. Use one
  full tile, two stacked tiles, a wide tile over two equal tiles, or a 2 × 2
  grid. Align the outside edges in every arrangement. Preserve
  profile-specific favorites and resume progress. Keep access to both
  catalogs even when suggestions run out. Show up to three source categories
  after resume. Keep the source order within each row. At the first card,
  ← opens a left panel with Films and Séries tabs, a vertical list and the
  original label. Back restores the launching card. In the catalog grid,
  keep the Categories control alongside the existing filters.

### Geometry, type and focus

Use the 1280 × 720 reference canvas for the mosaic. Scale positions by
window width divided by 1280. Preserve the existing text scaling of each
screen. The 85% catalog density is already handled by the shared theme.
Do not apply another scale to the mosaic.

| Element | Reference units at 1280 × 720 |
| --- | --- |
| Home left and right insets | 55.68 each |
| Columns | Relative weights 30 / 35.6 / 30 with 25.71 between columns |
| Shelf card | 263.04 × 136.96 with 17.28 between cards |
| Collection tile at rest | 280.32 × 126.976 on a 296.704 × 143.36 pitch |

Use the same edges for the header, tiles and shelf labels. Round at the
final screen coordinates to avoid accumulating a pixel across a row.
Home uses a deep blue-black backdrop (`#10131E`), charcoal tiles (`#202633`),
near-white text (`#F8F8FA`) and secondary text (`#C7CAD2`). Use honey
(`#FFDF9F`) for progress and emphasis, pale gold for the ticket and
**Tout voir**, and a light outline (`#F0F5FF`) with a warm halo for focus.
Keep dark text on light actions. Preserve square tile corners.

Use Geist at 30 sp for section headings and 32 sp for the central programme
title. Reserve up to two lines for that title. Keep labels readable on
bright artwork with a gradient. Give icon actions a spoken name and
exclude decorative glyphs from the spoken label. Missing artwork uses the tile surface.
Omit unknown durations and finish times. Retain the focus outline without
motion and distinguish selection from focus.

### Film and series artwork

Keep the outer geometry, zoom, square corners and remote targets. Fit portrait
covers on the left of horizontal tiles, with the title and one caption on the
right. At the reference collection size a 2:3 poster occupies about 85 × 127.
Stack the poster above centered copy on single-poster home layouts.
For landscapes with text, fill the card with a directional shade behind the copy.
The mystery reveal, channel logos and playback backdrops have separate rules.

On three- and four-poster home layouts, fit each small cover in its entire
cell. Use a 1.047× focus zoom anchored to the outside edge of its row.
Keep the wide first card in a three-poster deck. While any poster in the
deck has focus, show its title, type and available genre and year on the
preview line. Reserve the down cue before truncating long titles. Fade and
lift the new label over 215 ms unless motion is disabled. Preserve the
accessible name on each individual button.

### Shelves and collections

- Show up to two shelf rows with four complete cards per window. Preview
  up to eight titles per shelf. **Choisir ensemble** is a separate action.
  Keep each shelf’s selection and scroll offset. ↑ from the first shelf or
  Back returns to the mosaic.
- **Tout voir** opens the full selection in its original order, including
  both media types for mixed shelves. Its four miniatures preview positions
  1, 2, 5 and 6 when available. Full film and series catalogs use paging.
  Avoid fetching the entire library or title details on home focus.
- Keep the four-column, three-row grid and horizontal toolbar. ↑ from the
  first row or ← from the first column reaches the toolbar. ↑ from the
  collection toolbar returns to the shelf. ↓ goes to the grid.
- In an open filter, ←/→ previews the choices, OK applies and stays in the
  toolbar, ↓ applies and enters the grid, and ↑ or Back cancels. Restore
  the previous position on cancellation. Keep applicable options such as
  **Format**, **Temps dispo**, **Non vus** and **Aller à** for A–Z sorting.
  Returning from a collection restores its **Tout voir** tile.

### Search, details and playback

| Context | Remote behavior |
| --- | --- |
| Browsing | The magnifier or a long ↑ opens search. A short ↑ still moves focus. Home searches **Partout**. A shelf searches its full **Rubrique**. The guide starts in the active category. |
| Search | Keep the query when switching scope. Show **Filtrés** when applicable. Put the six-column keyboard beside up to five results. Offer retry if one catalog fails and keep other results available. |
| Film or series result | OK opens details. Back restores the query and selected result. Selecting a current broadcast starts live playback. A future result leaves search and opens the guide at the programme. |
| Details | Keep actions readable over the backdrop. ↓ reaches related films when available, or seasons and episodes for a series. Back from a related film restores the previous title and tile. |
| Guide | Place horizontal categories above four channel rows. ← reaches the star, OK toggles it. Holding OK on a row also toggles the favorite. → reaches future programmes. |
| Home and player | Back from the mosaic opens the first live channel when one is available. Show the directional hint for up to three seconds, dismissing it when controls open. With controls hidden, ←/→ opens them. Back closes the active panel first. |
| Live | With controls hidden, ↑/↓ changes channels when possible and OK reveals controls. From the controls, ↓ reaches favorites. Keep search on the player’s own control. |
| Film or episode | OK toggles playback when controls are hidden. Keep the 10-second jumps distinct from position adjustment in 30-second steps. OK confirms the position and Back cancels. |

### Motion and verification

| Interaction | Timing at normal system speed |
| --- | --- |
| Tile focus in / out | 385 / 308 ms. Zoom varies by tile, including 1.061× on a shelf and 1.051× in the collection grid. |
| Mosaic ↔ shelves | 555 ms for a full trip. Reverse from the current position. Move the preview, rows and labels on a shared clock. |
| Shelf scroll / guide category centering | 290 / 320 ms |
| Mystery ticket | Reveal the artwork over 570 ms. Keep both actions aligned below the ticket. |
| **Tout voir** open / close | 613 / 467 ms. Expand from the measured tile and fold back to it. Reveal the leading four images before the other cells and captions. |

Respect the system animation duration setting. On Android 10 and earlier,
keep the lighter home halo and fewer compositing layers. Do not block a
second remote input while an animation finishes.

Check all four poster layouts, long labels, enlarged text, missing artwork
and reduced motion. Reverse direction mid-transition. Open **Tout voir**,
cancel a sort, return to its tile, hold ↑, open a result and come back twice.
Check the selected card at every step. Test with synthetic data on an emulator
and verify motion on Fire TV. Record the build, display, sample size, median,
95th percentile and late frames for scrolling, first open and return separately.
Animation durations describe the intended effect. They do not measure frame
delivery on the device.

[mosaic]: https://github.com/fbaudry/popcorn/compare/c04d43f4830e5e2ce336d96ed14c35752f5a96b1...9180bb46d4c4d23489225b39299d9ca70a474a31
[motion]: https://github.com/fbaudry/popcorn/blob/9180bb46d4c4d23489225b39299d9ca70a474a31/docs/home-motion.md

## Première séance

Use a 1280 × 720 reference canvas, about 60 units of horizontal inset and the existing brand and Geist typography. Keep the primary action on the right, the back action on the left and the current step visible above the cards. A thin light outline marks focus independently of the selected state. D-pad navigation uses the controls’ layout bounds so zoom cannot change the next target.

Keep the outgoing page for 270 ms. Stagger incoming cards by at most 305 ms in total. Reverse the direction on Back. The final ticket unfolds before the eight-second credits. With motion disabled, show a static 1.8-second credit. Allow skipping and fade into the real mosaic. See [Première séance](docs/premiere-seance.md) for the controls and persistence rules.

After setup, focus the live tile. Reuse the six sport illustrations within the session. On API 29 and earlier, let the subtle background particles settle after 1.6 seconds on the choice grids. The welcome screen and ticket retain continuous motion when system animation is enabled.
