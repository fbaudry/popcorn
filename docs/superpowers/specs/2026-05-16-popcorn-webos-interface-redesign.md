# Popcorn webOS Interface Redesign

## Context

Popcorn now has a first webOS port that can be installed on the LG UK6300PLB running webOS TV 4.4.0. The app works as a lightweight webOS web app, but its current interface looks and behaves like an early web prototype rather than a coherent TV application. The Android TV / Fire TV version already has a stronger TV-first structure: a persistent sidebar, section switching, category filtering, poster/channel grids, strong cyan focus treatment, and full-screen playback.

This redesign brings the webOS app closer to the Fire TV product identity while respecting LG-specific interaction rules: Magic Remote pointer, wheel scrolling, four-direction navigation, visible focus, and predictable Back behavior.

## References Used

- LG webOS TV System UI Visibility: `https://webostv.developer.lge.com/develop/guides/system-ui-visibility`
- LG RemoteControl sample: `https://github.com/webOS-TV-app-samples/RemoteControl`
- LG Smart TV and Media Product UI Guideline: `https://webostv.developer.lge.com/assets/netcast/LG_Smart_TV_and_Media_Product_UI_Guideline_v4_18.pdf`
- Enact Spotlight navigation model: `https://enactjs.com/docs/developer-guide/spotlight/`
- Existing Fire TV UI source: `app/src/main/java/com/popcorn/live/ui`
- Current webOS UI source: `webos/js/screens` and `webos/css/app.css`

## Goals

1. Make the webOS app feel like the same Popcorn product as the Fire TV app.
2. Preserve webOS compatibility for the target TV: LG UK6300PLB, webOS TV 4.4.0, software 05.50.70.
3. Support both Magic Remote pointer interaction and classic D-pad navigation.
4. Make the focused element unmistakable at all times.
5. Reduce unnecessary navigation depth by opening directly into the TV catalog after configuration.
6. Keep the interface performant on older LG hardware by avoiding heavy effects and large frameworks.

## Non-Goals

- Do not rewrite the webOS app in Enact or React for this redesign.
- Do not change Xtream account semantics, credentials storage, or provider behavior.
- Do not add bundled channels, sample content, or provider-specific assumptions.
- Do not change the Android TV / Fire TV application.
- Do not add a marketing-style landing page.
- Do not add catalog search in this redesign; the first pass focuses on shell structure, focus behavior, content cards, and player controls.

## Product Structure

After valid configuration, the webOS app opens directly on the live TV catalog. The separate home tile screen is removed from the primary path.

The app uses one persistent shell for catalog screens:

- Left rail: product identity, primary sections, and contextual category list.
- Main pane: header, status, and content grid/list.
- Player: full-screen video with temporary controls overlay.

Primary sections:

- `TV`
- `Films`
- `Series`
- `Favoris`
- `Reprendre`
- `Reglages`

The labels remain French in the UI, matching the existing application language. ASCII names in source files remain acceptable.

## Visual Direction

The redesign keeps the Fire TV visual identity: dark cinematic surface, cyan Popcorn accent, strong content cards, and clear focus states. The webOS implementation should simplify some effects for performance:

- Use a dark layered background with subtle blue depth.
- Use cyan for active section, focused element, progress, and primary actions.
- Use cards with stable dimensions and restrained radius, around 8-12px on web.
- Avoid nested cards and decorative blobs.
- Avoid heavy backdrop filters on catalog grids.
- Use larger text and stronger contrast than the current webOS prototype.
- Keep all important content inside the TV safe area.

Focus treatment:

- Focused cards and buttons receive a cyan border, visible glow, and slight scale.
- The focused element must not cause layout shifts.
- Selected state and focused state must be visually different.
- Pointer hover and D-pad focus must converge on the same visual state.

## Navigation Model

The current webOS focus manager is too linear. It should be replaced or upgraded to spatial navigation:

- Arrow keys move to the nearest focusable element in the requested direction.
- OK activates the focused element.
- Pointer hover focuses the hovered element.
- Pointer click activates the same action as OK.
- Wheel scroll moves the active scroll container vertically.
- Back returns through app history, closes detail views, or exits from the root page according to webOS expectations.

Each major area acts as a navigation group:

- Primary rail
- Category rail
- Main grid/list
- Player controls
- Configuration form

When a screen renders, focus should land on the most useful element:

- Configuration: first empty field.
- TV/Films/Series: first content item if available, otherwise refresh or first category.
- Details: first episode or back button.
- Player overlay: play/pause or back, depending on state.
- Settings: first actionable setting.

## Screens

### Configuration

The configuration screen stays simple but should feel TV-native:

- Centered panel with Popcorn identity.
- Three large inputs: server URL, user, password.
- Primary save button.
- Clear error text.
- LG virtual keyboard compatible inputs.
- Keyboard visibility handling should avoid obscuring the active input where possible.

### Catalog Shell

The catalog shell replaces the current home-grid flow.

Left rail:

- Popcorn logo/title at top.
- Primary section buttons.
- Contextual categories below the section list.
- Selected primary section and selected category are persistent visual states.

Main pane:

- Header with section title and refresh action.
- Loading, empty, and error states appear in place without a black screen.
- Content grid remains stable as items load.

### TV

The TV screen uses channel cards:

- Logo or fallback initials centered in the top area.
- Channel name in a dark lower band.
- Favorite action in the top corner.
- Grid optimized for 1280x720 and 1920x1080, with stable card dimensions.

### Films and Series

Films and series use poster cards:

- 2:3 poster ratio.
- Title in lower band.
- Favorite action in the top corner.
- Progress indicator when content has been started.

Series details:

- Left panel with poster, title, metadata, and plot if available.
- Right panel with seasons and episodes.
- Episodes are large list rows with progress state when available.

### Favoris

Favorites are not a separate visual universe. They reuse the same card components and display grouped content:

- Live channels
- Movies
- Series

If a group is empty, it is omitted. If all are empty, show a concise empty state.

### Reprendre

Resume focuses on unfinished content:

- Most recent item first.
- Poster/logo, title, content kind, and progress bar.
- OK resumes playback.

### Settings

Settings should remain utilitarian:

- Change account / clear local data.
- Display current configured server without exposing the password.
- Provide an explicit Back action for pointer users.

## Player

The player remains full-screen and unframed.

Behavior:

- OK shows the control overlay.
- Overlay hides after about 5 seconds without input.
- Back hides the overlay if visible; otherwise exits playback.
- Live content supports previous/next channel when available.
- Playback controls use familiar icons or concise labels.
- No control text should overlap video or each other.

Controls:

- Back
- Play/Pause
- Previous/Next for live TV
- Favorite where relevant
- Current title
- Progress for VOD/series where available

## Compatibility Notes

The target TV is webOS TV 4.4.0. The redesign should avoid relying on modern browser features that are risky on older WebKit builds unless they already work in the installed app.

Implementation should favor:

- Plain JavaScript modules already used by the webOS app.
- CSS Grid/Flexbox with conservative syntax.
- CSS transforms for focus scale.
- DOM event handling for pointer and key events.

Implementation should avoid:

- Large UI frameworks for this iteration.
- Complex animations.
- Required backdrop blur.
- CSS features that are not necessary for the layout.

## Error And Loading States

The LG guideline warns against leaving the screen black. Every async state must have a visible UI:

- Initial load: section shell with loading text in the content area.
- Network failure with no cache: explicit error and retry action.
- Network failure with cache: keep cached content visible and show a small refresh error.
- Empty category: clear empty message.
- Service unavailable: explain that the app service is unavailable and suggest restart.

## Testing And Validation

Manual validation on the LG TV is required for this redesign.

Local checks:

- `cd webos && npm test`
- `cd webos && npm run check`
- `cd webos && npm run package`

TV checks:

- Install the IPK on `lg-tv`.
- Launch the app.
- Verify D-pad navigation across rail, categories, grid, and settings.
- Verify Magic Remote pointer hover/click.
- Verify wheel scrolling in category and content lists.
- Verify Back behavior from catalog, details, settings, and player.
- Verify focus is always visible after screen changes.
- Verify catalog screens never show a blank black screen while loading.

## Acceptance Criteria

- The webOS app no longer starts from a generic tile home screen after configuration.
- TV, Films, Series, Favoris, Reprendre, and Reglages share one coherent shell.
- The visual language clearly matches the Fire TV Popcorn identity.
- Every actionable element is usable with D-pad and Magic Remote pointer.
- The focused element is always visually obvious.
- The app remains usable on the LG UK6300PLB without noticeable layout lag.
- The player overlay follows LG-style expectations for OK, timeout, and Back.
- Existing webOS unit checks pass.
