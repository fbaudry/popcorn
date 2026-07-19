# Popcorn webOS Two-Zone Catalog Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove search and header actions from the webOS Live catalog so its
interactive surface has two zones—a category list and a channel grid that may
also contain `Afficher plus`—with deterministic D-pad boundaries between them.

**Architecture:** Remove search from the pure Live state first, then change the Live screen’s zone handler from three zones to two. Finally remove the obsolete DOM, callbacks, CSS, and documentation while preserving automatic catalog refresh, playback, caching, and first-launch configuration.

**Tech Stack:** Plain ES5-compatible JavaScript for LG webOS, Node.js built-in test runner, CSS, LG webOS TV CLI, existing Popcorn state/screen/focus modules.

---

## File map

- Modify `webos/js/state.js`: filter channels only by selected category.
- Modify `webos/js/screens/liveScreen.js`: render a category zone and a channel
  grid without interactive header controls, and own the Left/Right/Up
  boundaries.
- Modify `webos/js/app.js`: stop passing the removed account-edit callback.
- Modify `webos/css/app.css`: remove catalog-only search and secondary-control styles.
- Modify `webos/tests/catalogDomain.test.mjs`: prove search is absent from the Live state.
- Modify `webos/tests/screensAndApp.test.mjs`: prove the two-zone DOM and D-pad rules.
- Modify `README.md`, `docs/development.md`, `docs/architecture.md`, and
  `docs/deployment/lg-webos.md`: describe the actual webOS scope and physical-TV
  acceptance checks.

No Xtream client, service, storage, configuration-screen, player, package identity,
or Android source change is required.

### Task 1: Remove search from the Live state

**Files:**
- Modify: `webos/js/state.js:4-65`
- Test: `webos/tests/catalogDomain.test.mjs:82-97`

- [ ] **Step 1: Replace the search-domain test with a failing category-only test**

Replace the test named
`filters by category and case-insensitive search before applying the visible limit`
with:

```js
test("filters live channels only by category before applying the visible limit", () => {
  const store = state.createLiveState();
  const unrelatedChannels = Array.from(
    { length: state.PAGE_SIZE + 1 },
    (_, index) => ({
      streamId: index + 1,
      name: `Other ${index + 1}`,
      categoryId: "8"
    })
  );
  store.setCatalog({
    categories: [{ id: "7", name: "France" }],
    channels: unrelatedChannels.concat([
      { streamId: 1001, name: "TF1", categoryId: "7" },
      { streamId: 1002, name: "France 2", categoryId: "7" }
    ])
  });
  store.selectCategory("7");

  assert.deepEqual(
    store.visibleChannels().map((channel) => channel.streamId),
    [1001, 1002]
  );
  assert.equal(store.snapshot().totalFiltered, 2);
  assert.equal(typeof store.setSearch, "undefined");
  assert.equal("search" in store.snapshot(), false);
});
```

- [ ] **Step 2: Run the focused test and verify it fails**

Run:

```bash
cd webos
node --test --test-name-pattern="filters live channels only" tests/catalogDomain.test.mjs
```

Expected: FAIL because `setSearch` still exists and `snapshot()` still exposes
`search`.

- [ ] **Step 3: Remove search from the state implementation**

Change the private state to:

```js
var value = {
  categories: [],
  channels: [],
  selectedCategoryId: "",
  visibleLimit: PAGE_SIZE,
  loading: false,
  error: "",
  notice: ""
};
```

Replace `filteredChannels` with:

```js
function filteredChannels() {
  return value.channels.filter(function (channel) {
    return !value.selectedCategoryId ||
      String(channel.categoryId) === value.selectedCategoryId;
  });
}
```

Delete the complete `setSearch` method and remove this property from
`snapshot()`:

```js
search: value.search,
```

- [ ] **Step 4: Run the focused test and complete domain suite**

Run:

```bash
cd webos
node --test --test-name-pattern="filters live channels only" tests/catalogDomain.test.mjs
node --test tests/catalogDomain.test.mjs
```

Expected: the focused test and all catalog-domain tests PASS.

- [ ] **Step 5: Commit**

```bash
git add webos/js/state.js webos/tests/catalogDomain.test.mjs
git commit -m "refactor(webos): remove live channel search state"
```

### Task 2: Convert zone navigation from three zones to two

**Files:**
- Modify: `webos/js/screens/liveScreen.js:20-105`
- Test: `webos/tests/screensAndApp.test.mjs:237-377`

- [ ] **Step 1: Simplify the status test**

Replace the current status assertions with:

```js
test("catalog status distinguishes loading, error, empty category, and results", () => {
  assert.equal(
    liveScreen.statusFor({ loading: true, totalFiltered: 0 }),
    "Chargement des chaînes…"
  );
  assert.equal(
    liveScreen.statusFor({ error: "Erreur", totalFiltered: 0 }),
    "Erreur"
  );
  assert.equal(
    liveScreen.statusFor({ totalFiltered: 0 }),
    "Aucune chaîne dans cette catégorie."
  );
  assert.equal(liveScreen.statusFor({ totalFiltered: 12 }), "12 chaînes");
});
```

- [ ] **Step 2: Update category-boundary test options**

In both Category + Right tests, remove:

```js
searchElement: () => null,
```

Keep the expected behavior unchanged: first channel receives focus when present,
and an empty grid consumes Right without calling `focus`.

- [ ] **Step 3: Replace the search/up tests with failing first-row behavior**

Replace `channel Up reaches search only from the first logical row` with:

```js
test("channel Up stays in the grid and is consumed on the first row", () => {
  const topChannel = zoneNode("channels", 200, 0);
  const upperPeer = zoneNode("channels", 200, 240);
  const middleChannel = zoneNode("channels", 310, 0);
  const middlePeer = zoneNode("channels", 310, 240);
  const lowerChannel = zoneNode("channels", 420, 240);
  let current = topChannel;
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => current,
    channelElements: () => [
      topChannel,
      upperPeer,
      middleChannel,
      middlePeer,
      lowerChannel
    ],
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("UP"), true);
  assert.deepEqual(focused, []);

  current = lowerChannel;
  assert.equal(handleKey("UP"), true);
  assert.deepEqual(focused, [middlePeer]);
});
```

In `channel Up is consumed when its zone has no transition target`, remove the
obsolete `searchElement` option.

- [ ] **Step 4: Make the first-row helper directly testable**

Replace the old keyboard-target rounding test with:

```js
test("first-row detection tolerates webOS pixel rounding", () => {
  const first = zoneNode("channels", 200);
  const roundedPeer = zoneNode("channels", 201.5);

  assert.equal(
    liveScreen.isFirstChannelRow(roundedPeer, [first, roundedPeer]),
    true
  );
});
```

This assertion stays discriminating after removal of the search target.

- [ ] **Step 5: Replace Search + Left with failing Channel + Left tests**

Delete `search Left reaches the selected category with Toutes as fallback` and
add:

```js
test("first-column channel Left reaches the selected category with fallback", () => {
  const selected = zoneNode("categories");
  const all = zoneNode("categories");
  const firstColumn = zoneNode("channels", 200, 0);
  const secondColumn = zoneNode("channels", 200, 240);
  let selectedValue = selected;
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => firstColumn,
    channelElements: () => [firstColumn, secondColumn],
    selectedCategoryElement: () => selectedValue,
    firstCategoryElement: () => all,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("LEFT"), true);
  assert.equal(focused.at(-1), selected);

  selectedValue = null;
  assert.equal(handleKey("LEFT"), true);
  assert.equal(focused.at(-1), all);
});

test("other-column channel Left stays on the same grid row", () => {
  const firstColumn = zoneNode("channels", 200, 0);
  const secondColumn = zoneNode("channels", 200, 240);
  const previousRow = zoneNode("channels", 90, 240);
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => secondColumn,
    channelElements: () => [firstColumn, secondColumn, previousRow],
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("LEFT"), true);
  assert.deepEqual(focused, [firstColumn]);
});
```

- [ ] **Step 6: Run the targeted tests and verify they fail**

Run:

```bash
cd webos
node --test --test-name-pattern="catalog status|channel Up stays|first-row detection|channel Left" tests/screensAndApp.test.mjs
```

Expected: FAIL because the handler still references the search zone and does not
implement Channel + Left.

- [ ] **Step 7: Remove search from status and export first-row detection**

Change `statusFor` to:

```js
function statusFor(state) {
  var channelCount = (state.channels || []).length;
  if (state.loading && !channelCount) return "Chargement des chaînes…";
  if (state.error && !channelCount) return state.error;
  if (state.totalFiltered === 0) return "Aucune chaîne dans cette catégorie.";
  return state.totalFiltered + (state.totalFiltered > 1 ? " chaînes" : " chaîne");
}
```

Add `isFirstChannelRow` to the exported API:

```js
var api = {
  initialsFor: initialsFor,
  statusFor: statusFor,
  isFirstChannelRow: isFirstChannelRow,
  createZoneKeyHandler: createZoneKeyHandler,
  mount: mount
};
```

- [ ] **Step 8: Add horizontal grid helpers**

Add after `isFirstChannelRow`:

```js
function isFirstChannelColumn(current, channels) {
  var currentLeft;
  var minimumLeft = Infinity;
  if (!current || !channels || !channels.length) return false;
  currentLeft = current.getBoundingClientRect().left;
  channels.forEach(function (channel) {
    minimumLeft = Math.min(minimumLeft, channel.getBoundingClientRect().left);
  });
  return Math.abs(currentLeft - minimumLeft) <= 2;
}

function channelLeft(current, channels) {
  var currentRect;
  var best = null;
  var bestDistance = Infinity;
  if (!current || !channels || !channels.length) return null;
  currentRect = current.getBoundingClientRect();
  channels.forEach(function (channel) {
    var candidateRect;
    var distance;
    if (channel === current) return;
    candidateRect = channel.getBoundingClientRect();
    if (Math.abs(candidateRect.top - currentRect.top) > 2) return;
    distance = currentRect.left - candidateRect.left;
    if (distance > 2 && distance < bestDistance) {
      best = channel;
      bestDistance = distance;
    }
  });
  return best;
}
```

- [ ] **Step 9: Replace the zone-handler branches**

Keep Category + Right, then use:

```js
if (zone === "channels" && key === "UP") {
  channels = options.channelElements();
  if (isFirstChannelRow(current, channels)) return true;
  target = channelAbove(current, channels);
  return target ? options.focus(target) : true;
}

if (zone === "channels" && key === "LEFT") {
  channels = options.channelElements();
  if (isFirstChannelColumn(current, channels)) {
    target = options.selectedCategoryElement() || options.firstCategoryElement();
  } else {
    target = channelLeft(current, channels);
  }
  return target ? options.focus(target) : true;
}
```

Delete the complete `zone === "search"` branch. The handler must no longer call
or require `options.searchElement`.

- [ ] **Step 10: Keep Channel + Down inside the grid**

Add a `channelBelow` helper symmetric to `channelAbove`. Both helpers must
inspect channel cards only and ignore candidates whose top is not at least two
pixels away in the requested direction. First find the smallest vertical
distance, treat all distances within 2 px of it as the same logical row, then
pick the smallest horizontal-center distance. Use a two-pass selection so the
result does not depend on candidate DOM order.

Handle `zone === "channels" && key === "DOWN"` before the generic focus engine:
focus the selected channel below. If there is no channel below, focus
`loadMoreElement()` when it exists below the current card; otherwise consume
Down without moving.

Keep `.load-more-button` in the `channels` focus zone, but make
`channelElements()` select `.channel-card` only. This keeps Category + Right
targeting the first actual channel. From « Afficher plus », Up reuses
`channelAbove` to return to the nearest card.

Add discriminating tests for same-column descent, an incomplete next row,
±2 px row tolerance in both directions and both candidate orders, last-row Down
to « Afficher plus », « Afficher plus » + Up, and last-row Down without
pagination consumed without calling `focus`.

- [ ] **Step 11: Run targeted and complete screen tests**

Run:

```bash
cd webos
node --test --test-name-pattern="catalog status|category Right|channel Up|channel Down|first-row detection|channel Left" tests/screensAndApp.test.mjs
node --test tests/screensAndApp.test.mjs
```

Expected: all selected tests and the complete screen/app test file PASS.

- [ ] **Step 12: Commit**

```bash
git add webos/js/screens/liveScreen.js webos/tests/screensAndApp.test.mjs
git commit -m "feat(webos): navigate two-zone live catalog"
```

### Task 3: Remove catalog header controls and obsolete callbacks

**Files:**
- Modify: `webos/js/screens/liveScreen.js:107-194`
- Modify: `webos/js/screens/liveScreen.js:295-350`
- Modify: `webos/js/app.js:88-101`
- Modify: `webos/css/app.css:109`
- Modify: `webos/css/app.css:129-132`
- Modify: `webos/css/app.css:187-208`
- Test: `webos/tests/screensAndApp.test.mjs`

- [ ] **Step 1: Add a recursive class-collection helper for DOM assertions**

Below `findByClass`, add:

```js
function findAllByAttribute(node, name, value, matches = []) {
  if (node.attributes && node.attributes[name] === value) matches.push(node);
  for (const child of node.children || []) {
    findAllByAttribute(child, name, value, matches);
  }
  return matches;
}
```

- [ ] **Step 2: Add a failing two-zone DOM test**

Add:

```js
test("live catalog renders only category and channel focus zones", async () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  const container = document.createElement("div");

  try {
    const screen = liveScreen.mount(container, {
      storage: {},
      client: {},
      initialCatalog: {
        categories: [{ id: "1", name: "France" }],
        channels: [{ streamId: 2, name: "France 2", categoryId: "1" }]
      },
      focusManager: { restore() {} },
      onCatalogChanged() {},
      onOpenChannel() {}
    });

    await nextTimer();

    assert.equal(findByClass(container, "search-input"), null);
    assert.equal(findByClass(container, "catalog-controls"), null);
    assert.equal(findByClass(container, "secondary-button"), null);
    assert.deepEqual(
      findAllByAttribute(container, "data-focus-zone", "search"),
      []
    );
    assert.ok(findAllByAttribute(container, "data-focus-zone", "categories").length);
    assert.ok(findAllByAttribute(container, "data-focus-zone", "channels").length);
    screen.destroy();
  } finally {
    globalThis.document = previousDocument;
  }
});
```

- [ ] **Step 3: Run the DOM test and verify it fails**

Run:

```bash
cd webos
node --test --test-name-pattern="renders only category and channel" tests/screensAndApp.test.mjs
```

Expected: FAIL because the search input and control container still render.

- [ ] **Step 4: Remove the three controls from Live-screen construction**

Delete the `controls`, `search`, `refresh`, and `edit` element declarations.
Delete all assignments, IDs, focus attributes, and event listeners associated
with those elements.

Build the header with only:

```js
header.appendChild(heading);
main.appendChild(header);
main.appendChild(status);
main.appendChild(notice);
main.appendChild(grid);
```

In `focusLater`, use only:

```js
dependencies.focusManager.restore(
  preferredId ||
  dependencies.restoreFocusId ||
  (state.visibleChannels()[0] && "channel-" + state.visibleChannels()[0].streamId) ||
  (state.snapshot().selectedCategoryId
    ? "category-" + state.snapshot().selectedCategoryId
    : "category-all")
);
```

Remove `searchElement` from the `createZoneKeyHandler` options.

When a category is activated, keep the selected category focused if it has no
channel. Replace the final call in its click listener with:

```js
focusLater(
  state.visibleChannels()[0]
    ? "channel-" + state.visibleChannels()[0].streamId
    : button.id
);
```

- [ ] **Step 5: Preserve automatic refresh without the button**

In `refreshCatalog`, delete:

```js
refresh.disabled = true;
```

and:

```js
refresh.disabled = false;
```

Keep `refreshCatalog` private and keep the existing boot flow:

```js
dependencies.storage.loadCatalog().then(function (cached) {
  if (destroyed) return;
  if (cached && cached.channels && cached.channels.length) applyCatalog(cached);
  return refreshCatalog();
}).catch(function () {
  if (!destroyed) refreshCatalog();
});
```

- [ ] **Step 6: Remove the account-edit callback from app wiring**

In `webos/js/app.js`, remove:

```js
onEditConfig: showConfig,
```

Do not remove `showConfig`; it remains the first-launch and invalid-config route.

- [ ] **Step 7: Remove obsolete CSS selectors**

Remove `.search-input` from the shared form-control/focus selectors near
`webos/css/app.css:109`.

Remove `.secondary-button` from the shared button block near line 129.

Delete these complete catalog-only rules:

```css
.catalog-controls {
  display: flex;
}

.search-input {
  flex: 1 1 auto;
  min-width: 280px;
}

.secondary-button {
  flex: 0 0 auto;
  margin-left: 18px;
}
```

- [ ] **Step 8: Remove obsolete test dependencies**

Delete `onEditConfig() {}` from every `liveScreen.mount` test dependency object.
Delete any remaining `searchElement` option from zone-handler tests.

- [ ] **Step 9: Run the focused test and complete webOS suite**

Run:

```bash
cd webos
node --test --test-name-pattern="renders only category and channel" tests/screensAndApp.test.mjs
npm test
npm run check
```

Expected: the focused test passes, all webOS tests pass with zero failures, and
the structural checker prints `webOS live TV project check passed`.

- [ ] **Step 10: Commit**

```bash
git add webos/js/screens/liveScreen.js webos/js/app.js webos/css/app.css webos/tests/screensAndApp.test.mjs
git commit -m "refactor(webos): remove live catalog header controls"
```

### Task 4: Update webOS documentation

Before documentation handoff, preserve these review-hardening guarantees:

- Replacing a catalog clears `selectedCategoryId` when that category no longer
  exists, so `Toutes` becomes selected and all replacement channels remain
  visible.
- Live-screen mount renders the empty category/status/grid state and schedules
  focus restoration to `category-all` before waiting for cache or network IO.
  If both sources fail, `Toutes` remains focusable and the loading failure is
  shown.
- `webos/tests/catalogDomain.test.mjs` covers a selected category disappearing
  from a replacement catalog.
- `webos/tests/screensAndApp.test.mjs` covers both an empty cache and a rejected
  cache followed by a rejected catalog request.

**Files:**
- Modify: `README.md:127`
- Modify: `docs/development.md:99`
- Modify: `docs/architecture.md:95`
- Modify: `docs/architecture.md:119`
- Modify: `docs/deployment/lg-webos.md:6-16`
- Modify: `docs/deployment/lg-webos.md:117-147`

- [ ] **Step 1: Replace the webOS feature summary in README**

Use:

```md
The webOS port is intentionally live-TV-only. Its first launch asks for Xtream connection values on the TV, then provides a two-zone catalog with live categories, channel cards, an automatically refreshed cached catalog, and native fullscreen HLS playback. It supports D-pad, OK, Back, and Magic Remote pointer input. To change the account, reset the app and enter the new connection values.
```

- [ ] **Step 2: Replace the development guide scope sentence**

Use:

```md
The LG webOS port lives under `webos/` and is validated independently from the Android APK. Its scope is live TV only: first-launch Xtream configuration, a two-zone categories-and-channels catalog, automatic refresh with a cached catalog fallback, and native fullscreen HLS playback. Its controls support D-pad, OK, Back, and the Magic Remote pointer. Changing the account requires an app reset.
```

- [ ] **Step 3: Update the architecture scope and package map**

Replace the webOS scope paragraph with:

```md
The LG webOS port lives in `webos/` and is separate from the Android app. Version `0.2.0` is intentionally limited to live TV: first-launch Xtream configuration, a two-zone categories-and-channels catalog, automatic refresh with a cached catalog fallback, and native fullscreen HLS playback. It supports D-pad, OK, Back, and Magic Remote pointer input. Changing the account requires an app reset.
```

Replace the `webos/js/state.js` package-map entry with:

```md
- `webos/js/state.js`: pure live-category filtering and progressive card limits.
```

- [ ] **Step 4: Update the LG deployment guide and physical-TV checklist**

Replace the webOS feature list with:

```md
La version webOS `0.2.0` est volontairement limitée à la TV en direct :

- configuration Xtream au premier lancement ;
- catalogue à deux zones avec catégories à gauche et cartes des chaînes dans la
  zone principale ;
- actualisation automatique avec repli sur le dernier catalogue en cache ;
- lecture HLS native en plein écran ;
- navigation par flèches, OK, Retour et pointeur Magic Remote.

Le catalogue présente deux zones interactives : la liste des catégories et la
grille. La grille contient les cartes des chaînes et peut aussi contenir
`Afficher plus`. Aucun contrôle d'en-tête de recherche, d'actualisation ou de
modification du compte n'est présent. Pour changer de compte, réinitialise
l'application puis saisis les nouvelles valeurs de connexion.
```

Update the manual TV checklist so it explicitly verifies:

1. the two interactive zones are the category list and the grid; the grid may
   contain channel cards and `Afficher plus`, with no search, refresh, or
   account-edit header control;
2. Category + Right reaches the first channel;
3. empty Category + Right stays on that category; if the provider exposes no
   empty category, mark the physical check as not applicable and verify the
   automated test named
   `category Right is consumed and stays put when the channel grid is empty`;
4. first-column Channel + Left reaches the selected category;
5. another-column Channel + Left stays on the same row and reaches the neighbor;
6. first-row Channel + Up keeps the current focus;
7. a lower-row Channel + Up reaches the preceding row;
8. OK opens playback and Back returns focus to the same channel;
9. relaunch uses the cached catalog and starts an automatic refresh;
10. changing the account requires an explicitly requested destructive app
    reset.

- [ ] **Step 5: Verify removed webOS capabilities are absent from current docs**

Run:

```bash
rg -n "local channel search|manual refresh|recherche locale|actualisation manuelle|catégories, la recherche, l'actualisation" \
  README.md docs/development.md docs/architecture.md docs/deployment/lg-webos.md
```

Expected: any remaining match describes the Android app generally, not the
webOS port. The webOS-specific paragraphs must have no match.

- [ ] **Step 6: Commit**

```bash
git add README.md docs/development.md docs/architecture.md docs/deployment/lg-webos.md
git commit -m "docs(webos): document two-zone live catalog"
```

### Task 5: Validate, package, install, and test on LG TV

**Files:**
- Verify only; no source file is expected to change.

- [ ] **Step 1: Run all required local checks**

Run:

```bash
cd webos
npm test
npm run check
npm run package
cd ..
./scripts/check.sh
```

Expected: every webOS test passes, the webOS project check passes, packaging
creates `webos/com.popcorn.live.webos_0.2.0_all.ipk`, and Gradle finishes with
`BUILD SUCCESSFUL`.

- [ ] **Step 2: Inspect the private-data-safe package**

Run:

```bash
cd webos
ar p com.popcorn.live.webos_0.2.0_all.ipk data.tar.gz | tar -tzf -
```

Expected: application JavaScript, CSS, four public assets, and the Xtream
service are present. `.env`, `.xtream.local.json`, `tests`, `scripts`, and
`assets/generated` are absent.

- [ ] **Step 3: Install without resetting local credentials**

Run:

```bash
cd webos
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Expected: installation succeeds and `com.popcorn.live.webos` launches. Do not
set `POPCORN_RESET_APP=1`.

- [ ] **Step 4: Validate the two-zone DOM on the TV**

Using `ares-inspect` and the DevTools Runtime on the real app, verify only safe
structural facts:

```js
JSON.stringify({
  searchCount: document.querySelectorAll(".search-input").length,
  controlsCount: document.querySelectorAll(".catalog-controls").length,
  secondaryCount: document.querySelectorAll(".secondary-button").length,
  categoryZoneCount: document.querySelectorAll("[data-focus-zone='categories']").length,
  channelZoneCount: document.querySelectorAll("[data-focus-zone='channels']").length,
  searchZoneCount: document.querySelectorAll("[data-focus-zone='search']").length
})
```

Expected: search/controls/secondary/search-zone counts are `0`; category and
channel zone counts are greater than `0`.

- [ ] **Step 5: Validate D-pad boundaries on the real catalog**

Using one keydown/keyup pair per action:

1. Category + Right → first channel.
2. First-column channel + Left → selected category.
3. Second-column channel + Left → first-column channel on the same row.
4. First-row channel + Up → same channel.
5. Second-row channel + Up → channel above.
6. First-row channel + Down → nearest channel on the second row, without
   entering the category list.
7. With pagination visible, last-row channel + Down → « Afficher plus », then
   Up → nearest channel above.
8. Without pagination, last-row channel + Down → same channel.
9. Cards whose row tops differ by no more than 2 px still select the closest
   horizontal card for Up and Down.
10. Empty category + Right → same category.
11. Open a channel and press Back → previously opened channel.

If the provider exposes no empty category, mark item 10 as not applicable on the
physical TV and use the automated test
`category Right is consumed and stays put when the channel grid is empty` as
coverage for that boundary.

Do not print channel names, stream IDs, credentials, or playback URLs. Report
only zone names, safe card indexes, and PASS/FAIL.

- [ ] **Step 6: Restore a safe final TV state**

Leave the app on the normal catalog with category « Toutes » selected, no
inspector process running, and the stored Xtream configuration intact.

- [ ] **Step 7: Confirm the repository is clean**

Run:

```bash
git status --short
```

Expected: no output.
