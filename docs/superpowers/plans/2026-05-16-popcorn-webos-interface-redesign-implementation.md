# Popcorn webOS Interface Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rebuild the webOS app interface so it matches the Fire TV Popcorn product identity while supporting LG webOS 4.4 D-pad, Magic Remote pointer, wheel scrolling, and player overlay behavior.

**Architecture:** Keep the existing plain JavaScript webOS app and introduce small shared UI helpers for shell/card rendering. Replace the current linear focus manager with spatial navigation, then refactor each screen to use the shared shell and card components without changing Xtream networking or persistence semantics.

**Tech Stack:** webOS web app, plain JavaScript IIFEs with CommonJS exports for tests, CSS Grid/Flexbox, Node `node:test`, LG `ares-*` CLI.

---

## File Structure

- Modify `webos/js/focusManager.js`: spatial D-pad focus, pointer hover focus, wheel scrolling support.
- Modify `webos/js/app.js`: start configured users on `live`, wire pointer and wheel events, preserve configuration flow.
- Create `webos/js/ui/catalogShell.js`: shared catalog shell, primary rail, category rail, status rendering.
- Create `webos/js/ui/cards.js`: shared channel, poster, favorite, resume, and progress card renderers.
- Create `webos/js/player/playerOverlay.js`: pure helpers for player overlay controls and timeout state.
- Modify `webos/index.html`: load new shared UI helper scripts before screen scripts.
- Modify `webos/scripts/check.mjs`: require new scripts in deterministic order.
- Modify `webos/css/app.css`: redesign shell, cards, focus states, configuration, settings, and player overlay.
- Modify `webos/js/library/library.js`: expose a read-only library state helper for screen render state.
- Modify `webos/js/screens/configScreen.js`: keep simple account entry but apply TV-native layout and focus target.
- Modify `webos/js/screens/liveScreen.js`: use shared shell and channel cards.
- Modify `webos/js/screens/moviesScreen.js`: use shared shell and poster cards.
- Modify `webos/js/screens/seriesScreen.js`: use shared shell, poster cards, and redesigned details view.
- Modify `webos/js/screens/favoritesScreen.js`: grouped favorites view using shared cards.
- Modify `webos/js/screens/continueScreen.js`: resume-focused view with progress cards.
- Modify `webos/js/screens/settingsScreen.js`: webOS shell settings page and account actions.
- Modify `webos/js/screens/playerScreen.js`: LG-style full-screen overlay with OK/back/timeout behavior.
- Create `webos/tests/focusAndRouting.test.mjs`: focus manager and configured-start routing tests.
- Create `webos/tests/catalogUi.test.mjs`: shared shell and card rendering tests.
- Create `webos/tests/catalogScreens.test.mjs`: TV, movies, and series render helper tests.
- Create `webos/tests/libraryScreens.test.mjs`: favorites, resume, settings, and config render helper tests.
- Create `webos/tests/playerOverlay.test.mjs`: player overlay helper tests.
- Modify docs only if implementation changes user-visible controls or validation commands: `docs/deployment/lg-webos.md`, `docs/architecture.md`, `docs/development.md`.

Implementation starts from a dirty worktree where the webOS port files may already be uncommitted. Stage only the files listed in each task when committing.

---

### Task 1: Spatial Focus And Configured Start Route

**Files:**
- Modify: `webos/js/focusManager.js`
- Modify: `webos/js/app.js`
- Test: `webos/tests/focusAndRouting.test.mjs`

- [ ] **Step 1: Write the failing tests**

Create `webos/tests/focusAndRouting.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);

function resetGlobals() {
  delete globalThis.PopcornFocusManager;
  delete globalThis.PopcornApp;
  delete globalThis.PopcornRouter;
}

function fakeClassList() {
  const values = new Set();
  return {
    add(value) { values.add(value); },
    remove(value) { values.delete(value); },
    contains(value) { return values.has(value); }
  };
}

function fakeNode(id, rect) {
  return {
    id,
    disabled: false,
    offsetWidth: rect.width,
    offsetHeight: rect.height,
    classList: fakeClassList(),
    focusCalls: 0,
    clickCalls: 0,
    scrollTop: 0,
    parentElement: null,
    getAttribute(name) {
      if (name === "aria-hidden") return "false";
      if (name === "data-scroll-container") return null;
      return null;
    },
    getClientRects() { return [rect]; },
    getBoundingClientRect() { return rect; },
    focus() { this.focusCalls += 1; },
    click() { this.clickCalls += 1; },
    scrollIntoView() {}
  };
}

test("configured webOS users start directly on live TV", async () => {
  resetGlobals();
  require("../js/app.js");

  const calls = [];
  const app = globalThis.PopcornApp.createApp({
    storage: {
      loadConfig: async () => ({
        baseUrl: "https://example.test",
        username: "user",
        password: "pass"
      })
    },
    router: {
      replace(name) { calls.push(name); }
    },
    runtime: {}
  });

  await app.start();

  assert.deepEqual(calls, ["live"]);
});

test("spatial focus moves to the nearest element in the requested direction", () => {
  resetGlobals();
  const focusModule = require("../js/focusManager.js");
  const left = fakeNode("left", { left: 10, top: 100, right: 110, bottom: 160, width: 100, height: 60 });
  const down = fakeNode("down", { left: 10, top: 230, right: 110, bottom: 290, width: 100, height: 60 });
  const right = fakeNode("right", { left: 210, top: 100, right: 310, bottom: 160, width: 100, height: 60 });
  const container = {
    querySelectorAll() {
      return [left, down, right];
    }
  };
  const manager = focusModule.createFocusManager(container);

  manager.focus(left);
  manager.handleKey("RIGHT");

  assert.equal(right.focusCalls, 1);
  assert.equal(down.focusCalls, 0);
});

test("pointer hover focuses elements and wheel scrolls the nearest scroll container", () => {
  resetGlobals();
  const focusModule = require("../js/focusManager.js");
  const scrollParent = {
    scrollTop: 0,
    parentElement: null,
    getAttribute(name) {
      return name === "data-scroll-container" ? "true" : null;
    }
  };
  const item = fakeNode("item", { left: 10, top: 10, right: 90, bottom: 90, width: 80, height: 80 });
  item.parentElement = scrollParent;
  const container = {
    querySelectorAll() {
      return [item];
    }
  };
  const manager = focusModule.createFocusManager(container);

  assert.equal(manager.handlePointerOver({ target: item }), true);
  assert.equal(item.focusCalls, 1);

  assert.equal(manager.handleWheel({ target: item, deltaY: 120 }), true);
  assert.equal(scrollParent.scrollTop, 120);
});
```

- [ ] **Step 2: Run the tests to verify they fail**

Run:

```bash
cd webos && npm test -- tests/focusAndRouting.test.mjs
```

Expected: FAIL. The current app starts on `home`, focus movement is linear, and `handlePointerOver` / `handleWheel` are missing.

- [ ] **Step 3: Implement spatial focus and pointer/wheel handlers**

Update `webos/js/focusManager.js` so the returned manager includes this behavior:

```js
function center(rect) {
  return {
    x: rect.left + rect.width / 2,
    y: rect.top + rect.height / 2
  };
}

function directionScore(fromRect, toRect, direction) {
  var from = center(fromRect);
  var to = center(toRect);
  var primary;
  var secondary;

  if (direction === "RIGHT" && to.x <= from.x) return null;
  if (direction === "LEFT" && to.x >= from.x) return null;
  if (direction === "DOWN" && to.y <= from.y) return null;
  if (direction === "UP" && to.y >= from.y) return null;

  primary = direction === "LEFT" || direction === "RIGHT"
    ? Math.abs(to.x - from.x)
    : Math.abs(to.y - from.y);
  secondary = direction === "LEFT" || direction === "RIGHT"
    ? Math.abs(to.y - from.y)
    : Math.abs(to.x - from.x);

  return primary * 1000 + secondary;
}

function nearestInDirection(list, current, direction) {
  var currentRect = current && current.getBoundingClientRect ? current.getBoundingClientRect() : null;
  var best = null;
  var bestScore = Infinity;
  var index;
  var score;

  if (!currentRect) return list[0];

  for (index = 0; index < list.length; index += 1) {
    if (list[index] === current) continue;
    score = directionScore(currentRect, list[index].getBoundingClientRect(), direction);
    if (score !== null && score < bestScore) {
      best = list[index];
      bestScore = score;
    }
  }

  return best;
}

function scrollParentFor(node) {
  var currentNode = node;
  while (currentNode) {
    if (currentNode.getAttribute && currentNode.getAttribute("data-scroll-container") === "true") {
      return currentNode;
    }
    currentNode = currentNode.parentElement;
  }
  return null;
}
```

Update `handleKey`, `handlePointerOver`, and `handleWheel`:

```js
function move(direction) {
  var list = items();
  var target;
  if (!list.length) return false;
  if (!current) {
    focus(list[0]);
    return true;
  }
  target = nearestInDirection(list, current, direction);
  if (!target) return false;
  focus(target);
  return true;
}

function handleKey(key) {
  if (key === "RIGHT" || key === "DOWN" || key === "LEFT" || key === "UP") {
    return move(key);
  }
  if (key === "OK" && current) {
    current.click();
    return true;
  }
  return false;
}

function handlePointerOver(event) {
  var target = event && event.target;
  while (target && target !== container) {
    if (target.getAttribute && target.getAttribute("data-focusable") === "true" && isVisible(target)) {
      focus(target);
      return true;
    }
    target = target.parentElement;
  }
  return false;
}

function handleWheel(event) {
  var target = event && event.target;
  var scrollParent = scrollParentFor(target);
  if (!scrollParent) return false;
  scrollParent.scrollTop += event.deltaY || 0;
  return true;
}
```

Update `webos/js/app.js`:

```js
router.replace(hasCompleteConfig(config) ? "live" : "config");
```

Extend `wireRemoteKeys(runtime)`:

```js
root.document.addEventListener("mouseover", function (event) {
  if (runtime.focusManager && runtime.focusManager.handlePointerOver) {
    runtime.focusManager.handlePointerOver(event);
  }
});

root.document.addEventListener("wheel", function (event) {
  if (runtime.focusManager && runtime.focusManager.handleWheel && runtime.focusManager.handleWheel(event)) {
    if (event.preventDefault) event.preventDefault();
  }
}, { passive: false });
```

- [ ] **Step 4: Run the focused tests**

Run:

```bash
cd webos && npm test -- tests/focusAndRouting.test.mjs
```

Expected: PASS.

- [ ] **Step 5: Run the full webOS tests**

Run:

```bash
cd webos && npm test
```

Expected: all tests pass.

- [ ] **Step 6: Commit Task 1**

```bash
git add webos/js/focusManager.js webos/js/app.js webos/tests/focusAndRouting.test.mjs
git commit -m "feat(webos): add spatial focus navigation"
```

---

### Task 2: Shared Shell, Card Renderers, And CSS Foundation

**Files:**
- Create: `webos/js/ui/catalogShell.js`
- Create: `webos/js/ui/cards.js`
- Modify: `webos/index.html`
- Modify: `webos/scripts/check.mjs`
- Modify: `webos/css/app.css`
- Test: `webos/tests/catalogUi.test.mjs`

- [ ] **Step 1: Write shared UI renderer tests**

Create `webos/tests/catalogUi.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const shell = require("../js/ui/catalogShell.js");
const cards = require("../js/ui/cards.js");

test("catalog shell renders primary rail, categories, and content area", () => {
  const html = shell.renderCatalogShell({
    activeSection: "live",
    title: "TV",
    categories: [{ id: "fr", name: "France" }],
    selectedCategoryId: "fr",
    contentHtml: "<p>Loaded</p>",
    statusHtml: "<p class='inline-error'>Erreur</p>"
  });

  assert.match(html, /class='app-layout screen'/);
  assert.match(html, /data-section='live'/);
  assert.match(html, /is-active/);
  assert.match(html, /data-category='fr'/);
  assert.match(html, /data-scroll-container='true'/);
  assert.match(html, />Loaded</);
});

test("channel cards render logo, title, and favorite state", () => {
  const html = cards.renderChannelCard({
    channel: { streamId: 7, name: "TF1", streamIcon: "https://img.test/tf1.png" },
    isFavorite: true
  });

  assert.match(html, /class='pop-card channel-card'/);
  assert.match(html, /data-channel='7'/);
  assert.match(html, /src='https:\/\/img.test\/tf1.png'/);
  assert.match(html, /aria-pressed='true'/);
});

test("poster and resume cards render stable progress markup", () => {
  const poster = cards.renderPosterCard({
    item: { id: 42, name: "Film", posterUrl: "https://img.test/film.jpg" },
    actionAttribute: "data-movie",
    isFavorite: false,
    progressPercent: 35
  });
  const resume = cards.renderResumeCard({
    row: {
      title: "Episode",
      kind: "series",
      positionMillis: 1500,
      durationMillis: 3000,
      imageUrl: null
    },
    index: 0
  });

  assert.match(poster, /poster-card/);
  assert.match(poster, /width:35%/);
  assert.match(resume, /data-index='0'/);
  assert.match(resume, /50%/);
});
```

- [ ] **Step 2: Run tests to verify missing modules fail**

Run:

```bash
cd webos && npm test -- tests/catalogUi.test.mjs
```

Expected: FAIL with module not found for `../js/ui/catalogShell.js`.

- [ ] **Step 3: Create `catalogShell.js`**

Create `webos/js/ui/catalogShell.js` with these exports:

```js
(function (root) {
  var sections = [
    { id: "live", label: "TV" },
    { id: "movies", label: "Films" },
    { id: "series", label: "Series" },
    { id: "favorites", label: "Favoris" },
    { id: "continue", label: "Reprendre" },
    { id: "settings", label: "Reglages" }
  ];

  function escapeHtml(value) {
    if (root.PopcornSanitize && root.PopcornSanitize.escapeHtml) {
      return root.PopcornSanitize.escapeHtml(value);
    }
    return String(value == null ? "" : value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#039;");
  }

  function renderPrimaryRail(activeSection) {
    return sections.map(function (section) {
      var active = section.id === activeSection ? " is-active" : "";
      return "<button type='button' class='rail-section" + active + "' data-section='" +
        escapeHtml(section.id) + "' data-focusable='true'>" + escapeHtml(section.label) + "</button>";
    }).join("");
  }

  function renderCategories(categories, selectedCategoryId) {
    categories = categories || [];
    if (!categories.length) {
      return "<p class='rail-empty'>Aucune categorie</p>";
    }
    return categories.map(function (category) {
      var selected = String(category.id) === String(selectedCategoryId) ? " is-selected" : "";
      return "<button type='button' class='category-pill" + selected + "' data-category='" +
        escapeHtml(category.id) + "' data-focusable='true'>" + escapeHtml(category.name || "Sans nom") + "</button>";
    }).join("");
  }

  function renderCatalogShell(options) {
    options = options || {};
    return [
      "<main class='app-layout screen'>",
      "  <aside class='app-rail'>",
      "    <div class='brand-lockup'><img src='assets/popcorn-logo.svg' alt='Popcorn'><strong>Popcorn</strong></div>",
      "    <nav class='section-list'>", renderPrimaryRail(options.activeSection), "</nav>",
      "    <div class='rail-label'>Categories</div>",
      "    <nav class='category-list' data-scroll-container='true'>", renderCategories(options.categories, options.selectedCategoryId), "</nav>",
      "  </aside>",
      "  <section class='content-pane'>",
      "    <header class='content-header'><h1>", escapeHtml(options.title || ""), "</h1><button type='button' class='refresh-button' data-refresh='true' data-focusable='true'>Actualiser</button></header>",
      options.statusHtml || "",
      "    <div class='content-grid' data-scroll-container='true'>", options.contentHtml || "", "</div>",
      "  </section>",
      "</main>"
    ].join("");
  }

  function renderListShell(activeSection, title, bodyHtml, error) {
    return renderCatalogShell({
      activeSection: activeSection,
      title: title,
      categories: [],
      selectedCategoryId: null,
      statusHtml: error ? "<p class='inline-error'>" + escapeHtml(error) + "</p>" : "",
      contentHtml: "<div class='vertical-list-shell'>" + (bodyHtml || "") + "</div>"
    });
  }

  var api = {
    renderCatalogShell: renderCatalogShell,
    renderPrimaryRail: renderPrimaryRail,
    renderCategories: renderCategories,
    renderListShell: renderListShell
  };

  root.PopcornCatalogShell = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Create `cards.js`**

Create `webos/js/ui/cards.js`:

```js
(function (root) {
  function escapeHtml(value) {
    if (root.PopcornSanitize && root.PopcornSanitize.escapeHtml) {
      return root.PopcornSanitize.escapeHtml(value);
    }
    return String(value == null ? "" : value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#039;");
  }

  function attr(value) {
    return escapeHtml(value).replace(/&#039;/g, "&apos;");
  }

  function titleOf(item) {
    return item && (item.name || item.title) ? item.name || item.title : "Sans titre";
  }

  function initials(value) {
    return String(value || "?").trim().split(/\s+/).slice(0, 2).map(function (part) {
      return part.charAt(0).toUpperCase();
    }).join("") || "?";
  }

  function imageOrFallback(url, title) {
    if (url) {
      return "<img class='card-image' src='" + attr(url) + "' alt=''>";
    }
    return "<div class='card-fallback'>" + escapeHtml(initials(title)) + "</div>";
  }

  function progressPercent(row) {
    if (!row || !row.durationMillis || !row.positionMillis) return 0;
    return Math.max(0, Math.min(99, Math.floor(row.positionMillis * 100 / row.durationMillis)));
  }

  function renderProgress(percent) {
    percent = Math.max(0, Math.min(100, percent || 0));
    if (!percent) return "";
    return "<div class='progress-track'><span style='width:" + percent + "%'></span></div>";
  }

  function renderFavoriteButton(id, isFavorite) {
    return "<button type='button' class='favorite-button" + (isFavorite ? " is-selected" : "") +
      "' data-favorite='" + attr(id) + "' aria-pressed='" + (isFavorite ? "true" : "false") +
      "' data-focusable='true'>★</button>";
  }

  function renderChannelCard(options) {
    var channel = options.channel || {};
    var id = channel.streamId;
    var title = titleOf(channel);
    return [
      "<article class='pop-card channel-card'>",
      "  <button type='button' class='card-main' data-channel='", attr(id), "' data-focusable='true'>",
      imageOrFallback(channel.streamIcon, title),
      "    <span class='card-title'>", escapeHtml(title), "</span>",
      "  </button>",
      renderFavoriteButton(id, !!options.isFavorite),
      "</article>"
    ].join("");
  }

  function renderPosterCard(options) {
    var item = options.item || {};
    var id = item.id || item.streamId || item.seriesId;
    var title = titleOf(item);
    return [
      "<article class='pop-card poster-card'>",
      "  <button type='button' class='card-main' ", options.actionAttribute, "='", attr(id), "' data-focusable='true'>",
      imageOrFallback(item.posterUrl || item.coverUrl || item.streamIcon, title),
      renderProgress(options.progressPercent || 0),
      "    <span class='card-title'>", escapeHtml(title), "</span>",
      "  </button>",
      renderFavoriteButton(id, !!options.isFavorite),
      "</article>"
    ].join("");
  }

  function renderResumeCard(options) {
    var row = options.row || {};
    var percent = progressPercent(row);
    return [
      "<button type='button' class='resume-row' data-index='", attr(options.index), "' data-focusable='true'>",
      imageOrFallback(row.imageUrl, titleOf(row)),
      "  <span class='resume-copy'><strong>", escapeHtml(titleOf(row)), "</strong><small>", escapeHtml(row.kind || ""), " · ", percent, "%</small></span>",
      renderProgress(percent),
      "</button>"
    ].join("");
  }

  var api = {
    renderChannelCard: renderChannelCard,
    renderPosterCard: renderPosterCard,
    renderResumeCard: renderResumeCard,
    progressPercent: progressPercent,
    renderProgress: renderProgress
  };

  root.PopcornCards = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 5: Register helper scripts**

Add script tags to `webos/index.html` after `js/library/library.js` and before `js/player/player.js`:

```html
    <script src="js/ui/catalogShell.js"></script>
    <script src="js/ui/cards.js"></script>
```

Update `expectedScripts` in `webos/scripts/check.mjs` in the same order:

```js
  "js/library/library.js",
  "js/ui/catalogShell.js",
  "js/ui/cards.js",
  "js/player/player.js",
```

- [ ] **Step 6: Add the CSS foundation**

Replace the catalog/home/list/card portions of `webos/css/app.css` with this foundation while preserving existing config and player selectors that still apply:

```css
:root {
  --bg: #070A10;
  --surface: #0C111A;
  --surface-low: #101722;
  --surface-high: #172232;
  --surface-top: #203247;
  --text: #F5F7FA;
  --muted: #A8B3C2;
  --accent: #21D4FD;
  --danger: #FF5C7A;
  --radius: 10px;
  --safe-x: 34px;
  --safe-y: 26px;
  --focus-ring: 0 0 0 3px rgba(33, 212, 253, 0.95), 0 0 28px rgba(33, 212, 253, 0.38);
}

.app-layout {
  display: grid;
  grid-template-columns: 292px minmax(0, 1fr);
  gap: 22px;
  padding: var(--safe-y) var(--safe-x);
  background: linear-gradient(135deg, #070A10 0%, #101827 52%, #070A10 100%);
}

.app-rail {
  min-width: 0;
  height: calc(100vh - var(--safe-y) * 2);
  padding: 18px;
  border-radius: 14px;
  background: rgba(12, 17, 26, 0.94);
  overflow: hidden;
}

.brand-lockup {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 58px;
  color: var(--accent);
  font-size: 26px;
  font-weight: 800;
}

.brand-lockup img {
  width: 52px;
  height: 52px;
}

.section-list,
.category-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.category-list {
  max-height: calc(100vh - 326px);
  overflow-y: auto;
  padding: 4px;
}

.rail-section,
.category-pill,
.refresh-button,
.card-main,
.favorite-button,
.resume-row,
.player-action {
  outline: none;
}

.rail-section,
.category-pill {
  min-height: 46px;
  width: 100%;
  border: 1px solid rgba(168, 179, 194, 0.16);
  border-radius: var(--radius);
  color: var(--muted);
  background: rgba(23, 34, 50, 0.72);
  text-align: left;
  padding: 0 14px;
}

.rail-section.is-active,
.category-pill.is-selected {
  color: #041018;
  background: var(--accent);
  font-weight: 800;
}

.content-pane {
  min-width: 0;
  height: calc(100vh - var(--safe-y) * 2);
  overflow: hidden;
}

.content-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 62px;
}

.content-header h1 {
  margin: 0;
  color: var(--text);
  font-size: 42px;
  line-height: 1.05;
}

.content-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(168px, 1fr));
  gap: 14px;
  height: calc(100vh - 118px);
  overflow-y: auto;
  padding: 6px 8px 28px;
}

.pop-card {
  position: relative;
  min-width: 0;
  border-radius: var(--radius);
  background: linear-gradient(160deg, var(--surface-high), #111C2A);
}

.channel-card {
  height: 134px;
}

.poster-card {
  min-height: 278px;
}

.card-main {
  width: 100%;
  height: 100%;
  border: 1px solid rgba(168, 179, 194, 0.18);
  border-radius: var(--radius);
  color: var(--text);
  background: transparent;
  overflow: hidden;
  text-align: left;
  padding: 0;
}

.card-image,
.card-fallback {
  display: flex;
  width: 100%;
  height: calc(100% - 42px);
  align-items: center;
  justify-content: center;
  object-fit: cover;
  color: var(--accent);
  background: #0A1018;
  font-size: 38px;
  font-weight: 900;
}

.card-title {
  display: flex;
  height: 42px;
  align-items: center;
  padding: 0 10px;
  color: var(--text);
  background: rgba(0, 0, 0, 0.38);
  font-size: 18px;
  font-weight: 700;
  overflow: hidden;
}

.favorite-button {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 36px;
  height: 36px;
  border: 1px solid rgba(33, 212, 253, 0.46);
  border-radius: 10px;
  color: var(--accent);
  background: rgba(0, 0, 0, 0.58);
  font-size: 20px;
}

.progress-track {
  position: absolute;
  left: 10px;
  right: 10px;
  bottom: 48px;
  height: 4px;
  background: rgba(255, 255, 255, 0.2);
}

.progress-track span {
  display: block;
  height: 100%;
  background: var(--accent);
}

[data-focusable='true']:focus,
.is-focused {
  box-shadow: var(--focus-ring);
  transform: scale(1.035);
  border-color: var(--accent);
  z-index: 2;
}
```

- [ ] **Step 7: Run UI tests and project check**

Run:

```bash
cd webos && npm test -- tests/catalogUi.test.mjs
cd webos && npm run check
```

Expected: both commands pass.

- [ ] **Step 8: Commit Task 2**

```bash
git add webos/js/ui/catalogShell.js webos/js/ui/cards.js webos/index.html webos/scripts/check.mjs webos/css/app.css webos/tests/catalogUi.test.mjs
git commit -m "feat(webos): add shared TV shell renderers"
```

---

### Task 3: TV, Movies, And Series Catalog Screens

**Files:**
- Modify: `webos/js/screens/liveScreen.js`
- Modify: `webos/js/screens/moviesScreen.js`
- Modify: `webos/js/screens/seriesScreen.js`
- Test: `webos/tests/catalogScreens.test.mjs`

- [ ] **Step 1: Write catalog screen render tests**

Create `webos/tests/catalogScreens.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
require("../js/sanitize.js");
require("../js/ui/catalogShell.js");
require("../js/ui/cards.js");
const live = require("../js/screens/liveScreen.js");
const movies = require("../js/screens/moviesScreen.js");
const series = require("../js/screens/seriesScreen.js");

test("live screen renderer uses shell and channel cards", () => {
  const html = live.renderLiveView({
    categories: [{ id: "fr", name: "France" }],
    channels: [{ streamId: 1, name: "TF1", categoryId: "fr", streamIcon: null }],
    selectedCategoryId: "fr",
    favoriteIds: new Set([1]),
    loading: false,
    error: null
  });

  assert.match(html, /app-layout/);
  assert.match(html, /data-section='live'/);
  assert.match(html, /channel-card/);
  assert.match(html, /TF1/);
  assert.doesNotMatch(html, /Accueil/);
});

test("movies screen renderer uses poster cards", () => {
  const html = movies.renderMoviesView({
    categories: [{ id: "vod", name: "Films" }],
    items: [{ id: 10, name: "Movie", categoryId: "vod", posterUrl: null }],
    selectedCategoryId: "vod",
    favoriteIds: new Set(),
    progressByItemId: { "10": { positionMillis: 1000, durationMillis: 4000 } },
    loading: false,
    error: null
  });

  assert.match(html, /data-section='movies'/);
  assert.match(html, /poster-card/);
  assert.match(html, /width:25%/);
});

test("series details renderer provides poster panel and episode rows", () => {
  const html = series.renderSeriesDetailsView({
    series: { id: 5, name: "Show", posterUrl: null },
    details: {
      name: "Show",
      plot: "Plot",
      episodes: [{ id: "ep-1", season: 1, episodeNumber: 1, name: "Pilot" }]
    },
    error: null
  });

  assert.match(html, /details-layout/);
  assert.match(html, /Pilot/);
  assert.match(html, /data-episode='ep-1'/);
});
```

- [ ] **Step 2: Run tests to verify render exports are missing**

Run:

```bash
cd webos && npm test -- tests/catalogScreens.test.mjs
```

Expected: FAIL because the screen modules do not export `renderLiveView`, `renderMoviesView`, or `renderSeriesDetailsView`.

- [ ] **Step 3: Refactor live rendering to shared shell**

In `webos/js/screens/liveScreen.js`, add `safeRequire`, `renderLiveView`, and export it:

```js
function safeRequire(path) {
  try {
    return typeof require !== "undefined" ? require(path) : null;
  } catch (error) {
    return null;
  }
}
```

```js
function renderLiveView(state) {
  var cards = root.PopcornCards || safeRequire("../ui/cards.js");
  var shell = root.PopcornCatalogShell || safeRequire("../ui/catalogShell.js");
  var channels = visibleChannelsFromState(state);
  var contentHtml = channels.length
    ? channels.map(function (channel) {
      return cards.renderChannelCard({
        channel: channel,
        isFavorite: state.favoriteIds && state.favoriteIds.has(Number(channel.streamId))
      });
    }).join("")
    : "<p class='empty-state'>" + (state.loading ? "Chargement des chaines..." : "Aucune chaine dans cette categorie.") + "</p>";

  return shell.renderCatalogShell({
    activeSection: "live",
    title: "TV",
    categories: state.categories || [],
    selectedCategoryId: state.selectedCategoryId,
    statusHtml: state.error ? "<p class='inline-error'>" + escapeHtml(state.error) + "</p>" : "",
    contentHtml: contentHtml
  });
}
```

Add the helper used by the renderer:

```js
function visibleChannelsFromState(state) {
  var channels = state.channels || [];
  return channels.filter(function (channel) {
    return !state.selectedCategoryId || String(channel.categoryId) === String(state.selectedCategoryId);
  });
}
```

Update `render()` to call `renderLiveView(state)`, then bind:

```js
bindShellNavigation(container);
bindCategoryButtons(container);
bindChannelButtons(container);
bindFavoriteButtons(container);
bindRefresh(container, refresh);
focusPreferred("[data-channel], [data-refresh]");
```

Export:

```js
var api = { mount: mount, renderLiveView: renderLiveView };
root.PopcornLiveScreen = api;
if (typeof module !== "undefined") module.exports = api;
```

- [ ] **Step 4: Refactor movies rendering to shared shell**

In `webos/js/screens/moviesScreen.js`, add `safeRequire`, `visibleItemsFromState`, and `renderMoviesView`:

```js
function safeRequire(path) {
  try {
    return typeof require !== "undefined" ? require(path) : null;
  } catch (error) {
    return null;
  }
}

function visibleItemsFromState(state) {
  var items = state.items || [];
  return items.filter(function (item) {
    return !state.selectedCategoryId || String(item.categoryId) === String(state.selectedCategoryId);
  });
}
```

```js
function renderMoviesView(state) {
  var cards = root.PopcornCards || safeRequire("../ui/cards.js");
  var shell = root.PopcornCatalogShell || safeRequire("../ui/catalogShell.js");
  var items = visibleItemsFromState(state);
  var contentHtml = items.length
    ? items.map(function (item) {
      var progress = state.progressByItemId && state.progressByItemId[String(item.id)];
      return cards.renderPosterCard({
        item: item,
        actionAttribute: "data-movie",
        isFavorite: state.favoriteIds && state.favoriteIds.has(String(item.id)),
        progressPercent: cards.progressPercent(progress)
      });
    }).join("")
    : "<p class='empty-state'>" + (state.loading ? "Chargement des films..." : "Aucun film dans cette categorie.") + "</p>";

  return shell.renderCatalogShell({
    activeSection: "movies",
    title: "Films",
    categories: state.categories || [],
    selectedCategoryId: state.selectedCategoryId,
    statusHtml: state.error ? "<p class='inline-error'>" + escapeHtml(state.error) + "</p>" : "",
    contentHtml: contentHtml
  });
}
```

Load library progress in `mount()` before rendering:

```js
var favoriteIds = new Set();
var progressByItemId = {};

function refreshLibraryState() {
  if (!library || !library.state) return Promise.resolve();
  return library.state().then(function (state) {
    favoriteIds = new Set((state.favorites || []).filter(function (row) {
      return row.kind === "movies";
    }).map(function (row) {
      return String(row.itemId);
    }));
    progressByItemId = {};
    (state.progress || []).forEach(function (row) {
      if (row.kind === "movies") progressByItemId[String(row.itemId)] = row;
    });
  });
}
```

If `library.state()` does not exist, add it in `webos/js/library/library.js`:

```js
state: function () {
  return loadState();
},
```

- [ ] **Step 5: Refactor series list and details rendering**

In `webos/js/screens/seriesScreen.js`, add `safeRequire`, `visibleItemsFromState`, and the list/details renderers:

```js
function safeRequire(path) {
  try {
    return typeof require !== "undefined" ? require(path) : null;
  } catch (error) {
    return null;
  }
}

function visibleItemsFromState(state) {
  var items = state.items || [];
  return items.filter(function (item) {
    return !state.selectedCategoryId || String(item.categoryId) === String(state.selectedCategoryId);
  });
}
```

```js
function renderSeriesListView(state) {
  var cards = root.PopcornCards || safeRequire("../ui/cards.js");
  var shell = root.PopcornCatalogShell || safeRequire("../ui/catalogShell.js");
  var items = visibleItemsFromState(state);
  var contentHtml = items.length
    ? items.map(function (item) {
      return cards.renderPosterCard({
        item: item,
        actionAttribute: "data-series",
        isFavorite: false,
        progressPercent: 0
      });
    }).join("")
    : "<p class='empty-state'>" + (state.loading ? "Chargement des series..." : "Aucune serie dans cette categorie.") + "</p>";

  return shell.renderCatalogShell({
    activeSection: "series",
    title: "Series",
    categories: state.categories || [],
    selectedCategoryId: state.selectedCategoryId,
    statusHtml: state.error ? "<p class='inline-error'>" + escapeHtml(state.error) + "</p>" : "",
    contentHtml: contentHtml
  });
}

function renderSeriesDetailsView(state) {
  var details = state.details || {};
  return [
    "<main class='details-layout screen'>",
    "  <aside class='details-poster'>",
    "    <button type='button' class='back-button' data-list='true' data-focusable='true'>Series</button>",
    "    <h1>", escapeHtml(details.name || state.series && state.series.name || "Serie"), "</h1>",
    details.plot ? "<p>" + escapeHtml(details.plot) + "</p>" : "",
    "  </aside>",
    "  <section class='episode-pane' data-scroll-container='true'>",
    renderEpisodes(details),
    "  </section>",
    "</main>"
  ].join("");
}
```

Export:

```js
var api = {
  mount: mount,
  renderSeriesListView: renderSeriesListView,
  renderSeriesDetailsView: renderSeriesDetailsView
};
root.PopcornSeriesScreen = api;
if (typeof module !== "undefined") module.exports = api;
```

- [ ] **Step 6: Bind primary rail navigation in all three catalog screens**

Use the same binding function in each screen file:

```js
function bindShellNavigation(container) {
  Array.prototype.forEach.call(container.querySelectorAll("[data-section]"), function (button) {
    button.addEventListener("click", function () {
      var router = runtime().router;
      var section = button.getAttribute("data-section");
      if (router && router.replace) router.replace(section);
    });
  });
}
```

For category buttons, refresh/load the selected category without navigating away:

```js
function bindCategoryButtons(container) {
  Array.prototype.forEach.call(container.querySelectorAll("[data-category]"), function (button) {
    button.addEventListener("click", function () {
      state.selectedCategoryId = button.getAttribute("data-category");
      loadCategory ? loadCategory() : refresh();
    });
  });
}
```

- [ ] **Step 7: Run catalog tests**

Run:

```bash
cd webos && npm test -- tests/catalogScreens.test.mjs
cd webos && npm test
```

Expected: all tests pass.

- [ ] **Step 8: Commit Task 3**

```bash
git add webos/js/screens/liveScreen.js webos/js/screens/moviesScreen.js webos/js/screens/seriesScreen.js webos/js/library/library.js webos/tests/catalogScreens.test.mjs
git commit -m "feat(webos): redesign catalog screens"
```

---

### Task 4: Configuration, Favorites, Resume, And Settings Screens

**Files:**
- Modify: `webos/js/screens/configScreen.js`
- Modify: `webos/js/screens/favoritesScreen.js`
- Modify: `webos/js/screens/continueScreen.js`
- Modify: `webos/js/screens/settingsScreen.js`
- Test: `webos/tests/libraryScreens.test.mjs`

- [ ] **Step 1: Write render helper tests**

Create `webos/tests/libraryScreens.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
require("../js/sanitize.js");
require("../js/ui/catalogShell.js");
require("../js/ui/cards.js");
const config = require("../js/screens/configScreen.js");
const favorites = require("../js/screens/favoritesScreen.js");
const resume = require("../js/screens/continueScreen.js");
const settings = require("../js/screens/settingsScreen.js");

test("config renderer exposes TV-sized Xtream form", () => {
  const html = config.renderConfigView({
    config: { baseUrl: "https://server.test", username: "user", password: "" },
    error: "Erreur"
  });

  assert.match(html, /config-screen/);
  assert.match(html, /Connexion Xtream/);
  assert.match(html, /data-field='baseUrl'/);
  assert.match(html, /Erreur/);
});

test("favorites renderer groups live, movies, and series", () => {
  const html = favorites.renderFavoritesView({
    rows: [
      { kind: "live", itemId: "1", title: "TF1", imageUrl: null },
      { kind: "movies", itemId: "2", title: "Film", imageUrl: null },
      { kind: "series", itemId: "3", title: "Serie", imageUrl: null }
    ],
    error: null
  });

  assert.match(html, /Favoris/);
  assert.match(html, /Chaines/);
  assert.match(html, /Films/);
  assert.match(html, /Series/);
});

test("resume renderer displays newest rows with progress", () => {
  const html = resume.renderContinueView({
    rows: [{ kind: "movies", itemId: "2", title: "Film", positionMillis: 500, durationMillis: 1000 }],
    error: null
  });

  assert.match(html, /Reprendre/);
  assert.match(html, /50%/);
});

test("settings renderer shows server without password", () => {
  const html = settings.renderSettingsView({
    config: { baseUrl: "https://server.test", username: "user", password: "secret" },
    error: null
  });

  assert.match(html, /https:\/\/server.test/);
  assert.match(html, /Changer de compte/);
  assert.doesNotMatch(html, /secret/);
});
```

- [ ] **Step 2: Run tests to verify render exports are missing**

Run:

```bash
cd webos && npm test -- tests/libraryScreens.test.mjs
```

Expected: FAIL because these screen modules do not export render helpers.

- [ ] **Step 3: Add config render helper and route to live on save**

In `webos/js/screens/configScreen.js`, add:

```js
function renderConfigView(viewState) {
  var config = normalizeConfig(viewState && viewState.config || {});
  return [
    "<main class='config-screen screen'>",
    "  <section class='config-panel'>",
    "    <img class='screen-logo' src='assets/popcorn-logo.svg' alt='Popcorn'>",
    "    <h1>Connexion Xtream</h1>",
    "    <label>URL du serveur<input data-field='baseUrl' data-focusable='true' class='text-input' type='text' value='", escapeHtml(config.baseUrl), "'></label>",
    "    <label>Utilisateur<input data-field='username' data-focusable='true' class='text-input' type='text' value='", escapeHtml(config.username), "'></label>",
    "    <label>Mot de passe<input data-field='password' data-focusable='true' class='text-input' type='password' value='", escapeHtml(config.password), "'></label>",
    "    <p class='form-error' data-role='error'>", escapeHtml(viewState && viewState.error || ""), "</p>",
    "    <button type='button' data-action='save' data-focusable='true' class='primary-button'>Enregistrer</button>",
    "  </section>",
    "</main>"
  ].join("");
}
```

After successful save, route to `live`:

```js
if (rt.router && rt.router.replace) rt.router.replace("live");
```

Export:

```js
root.PopcornConfigScreen = { mount: mount, renderConfigView: renderConfigView };
if (typeof module !== "undefined") module.exports = root.PopcornConfigScreen;
```

- [ ] **Step 4: Add grouped favorites renderer**

In `webos/js/screens/favoritesScreen.js`, add `safeRequire`, then add the grouped renderer:

```js
function safeRequire(path) {
  try {
    return typeof require !== "undefined" ? require(path) : null;
  } catch (error) {
    return null;
  }
}

function renderListShell(activeSection, title, body, error) {
  var shell = root.PopcornCatalogShell || safeRequire("../ui/catalogShell.js");
  return shell.renderListShell(activeSection, title, body, error);
}

function groupRows(rows) {
  return {
    live: rows.filter(function (row) { return row.kind === "live"; }),
    movies: rows.filter(function (row) { return row.kind === "movies"; }),
    series: rows.filter(function (row) { return row.kind === "series"; })
  };
}

function renderFavoriteGroup(title, rows, startIndex) {
  if (!rows.length) return "";
  return [
    "<section class='library-group'>",
    "  <h2>", escapeHtml(title), "</h2>",
    rows.map(function (row, offset) {
      return "<button type='button' class='resume-row' data-index='" + (startIndex + offset) + "' data-focusable='true'><span class='resume-copy'><strong>" + escapeHtml(rowTitle(row)) + "</strong></span></button>";
    }).join(""),
    "</section>"
  ].join("");
}

function renderFavoritesView(viewState) {
  var grouped = groupRows(viewState.rows || []);
  var body = [
    renderFavoriteGroup("Chaines", grouped.live, 0),
    renderFavoriteGroup("Films", grouped.movies, grouped.live.length),
    renderFavoriteGroup("Series", grouped.series, grouped.live.length + grouped.movies.length)
  ].join("");
  if (!body) body = "<p class='empty-state'>Aucun favori.</p>";
  return renderListShell("favorites", "Favoris", body, viewState.error);
}
```

Use `renderFavoritesView({ rows: rows, error: error })` inside `render()`.

- [ ] **Step 5: Add resume renderer**

In `webos/js/screens/continueScreen.js`, add `safeRequire`, then add the resume renderer:

```js
function safeRequire(path) {
  try {
    return typeof require !== "undefined" ? require(path) : null;
  } catch (error) {
    return null;
  }
}

function renderListShell(activeSection, title, body, error) {
  var shell = root.PopcornCatalogShell || safeRequire("../ui/catalogShell.js");
  return shell.renderListShell(activeSection, title, body, error);
}

function renderContinueView(viewState) {
  var cards = root.PopcornCards || safeRequire("../ui/cards.js");
  var body = (viewState.rows || []).length
    ? viewState.rows.map(function (row, index) {
      return cards.renderResumeCard({ row: row, index: index });
    }).join("")
    : "<p class='empty-state'>Aucun contenu a reprendre.</p>";
  return renderListShell("continue", "Reprendre", body, viewState.error);
}
```

Ensure duplicate last-playback and progress rows do not render twice:

```js
function uniqueRows(input) {
  var seen = {};
  return input.filter(function (row) {
    var key = row.kind + ":" + row.itemId;
    if (seen[key]) return false;
    seen[key] = true;
    return true;
  });
}
```

- [ ] **Step 6: Add settings renderer**

In `webos/js/screens/settingsScreen.js`, add `safeRequire`, then add the settings renderer:

```js
function safeRequire(path) {
  try {
    return typeof require !== "undefined" ? require(path) : null;
  } catch (error) {
    return null;
  }
}

function renderListShell(activeSection, title, body, error) {
  var shell = root.PopcornCatalogShell || safeRequire("../ui/catalogShell.js");
  return shell.renderListShell(activeSection, title, body, error);
}

function renderSettingsView(viewState) {
  var config = viewState.config || {};
  return renderListShell("settings", "Reglages", [
    "<section class='settings-list'>",
    "  <p class='settings-server'>Serveur: ", escapeHtml(config.baseUrl || "Non configure"), "</p>",
    "  <button type='button' class='list-row' data-change-account='true' data-focusable='true'>Changer de compte</button>",
    "  <button type='button' class='list-row danger-button' data-clear='true' data-focusable='true'>Effacer les donnees locales</button>",
    "</section>"
  ].join(""), viewState.error);
}
```

Load config before rendering:

```js
storage.loadConfig().then(function (config) {
  currentConfig = config || null;
  render();
});
```

Changing account clears config and routes to `config`:

```js
storage.clearConfig().then(function () {
  if (router && router.replace) router.replace("config");
});
```

- [ ] **Step 7: Run tests**

Run:

```bash
cd webos && npm test -- tests/libraryScreens.test.mjs
cd webos && npm test
```

Expected: all tests pass.

- [ ] **Step 8: Commit Task 4**

```bash
git add webos/js/screens/configScreen.js webos/js/screens/favoritesScreen.js webos/js/screens/continueScreen.js webos/js/screens/settingsScreen.js webos/tests/libraryScreens.test.mjs
git commit -m "feat(webos): redesign library and settings screens"
```

---

### Task 5: LG-Style Player Overlay

**Files:**
- Create: `webos/js/player/playerOverlay.js`
- Modify: `webos/js/screens/playerScreen.js`
- Modify: `webos/index.html`
- Modify: `webos/scripts/check.mjs`
- Modify: `webos/css/app.css`
- Test: `webos/tests/playerOverlay.test.mjs`

- [ ] **Step 1: Write player overlay tests**

Create `webos/tests/playerOverlay.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const overlay = require("../js/player/playerOverlay.js");

test("live overlay includes channel switching controls", () => {
  const controls = overlay.controlsForSelection({ kind: "live" }, { canSwitchLive: true });
  assert.deepEqual(controls.map((control) => control.id), ["back", "previous", "playPause", "next", "favorite"]);
});

test("movie overlay includes progress but no live switching", () => {
  const controls = overlay.controlsForSelection({ kind: "movies" }, { canSwitchLive: true });
  assert.deepEqual(controls.map((control) => control.id), ["back", "playPause", "favorite"]);
});

test("back handling hides visible overlay before exiting playback", () => {
  assert.deepEqual(overlay.nextBackAction({ overlayVisible: true }), { hideOverlay: true, exitPlayback: false });
  assert.deepEqual(overlay.nextBackAction({ overlayVisible: false }), { hideOverlay: false, exitPlayback: true });
});
```

- [ ] **Step 2: Run tests to verify missing module fails**

Run:

```bash
cd webos && npm test -- tests/playerOverlay.test.mjs
```

Expected: FAIL with module not found for `../js/player/playerOverlay.js`.

- [ ] **Step 3: Create player overlay helper**

Create `webos/js/player/playerOverlay.js`:

```js
(function (root) {
  function controlsForSelection(selection, options) {
    var controls = [{ id: "back", label: "Retour" }];
    if (selection && selection.kind === "live" && options && options.canSwitchLive) {
      controls.push({ id: "previous", label: "Precedent" });
    }
    controls.push({ id: "playPause", label: "Lecture" });
    if (selection && selection.kind === "live" && options && options.canSwitchLive) {
      controls.push({ id: "next", label: "Suivant" });
    }
    controls.push({ id: "favorite", label: "Favori" });
    return controls;
  }

  function nextBackAction(state) {
    return state && state.overlayVisible
      ? { hideOverlay: true, exitPlayback: false }
      : { hideOverlay: false, exitPlayback: true };
  }

  var api = {
    controlsForSelection: controlsForSelection,
    nextBackAction: nextBackAction
  };

  root.PopcornPlayerOverlay = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Register player overlay script**

Add to `webos/index.html` immediately before `js/player/player.js`:

```html
    <script src="js/player/playerOverlay.js"></script>
```

Update `webos/scripts/check.mjs`:

```js
  "js/ui/cards.js",
  "js/player/playerOverlay.js",
  "js/player/player.js",
```

- [ ] **Step 5: Update `playerScreen.js` overlay DOM and behavior**

Replace the always-visible overlay setup with this state:

```js
var overlayVisible = true;
var overlayTimer = null;

function setOverlayVisible(visible) {
  overlayVisible = !!visible;
  overlay.className = overlayVisible ? "player-overlay is-visible" : "player-overlay";
  if (overlayVisible) scheduleOverlayHide();
}

function scheduleOverlayHide() {
  clearTimeout(overlayTimer);
  overlayTimer = setTimeout(function () {
    setOverlayVisible(false);
  }, 5000);
}

function showOverlay() {
  setOverlayVisible(true);
}
```

Handle OK and Back:

```js
function handleKeyDown(event) {
  var normalized = root.PopcornRemoteKeys && root.PopcornRemoteKeys.normalizeKey
    ? root.PopcornRemoteKeys.normalizeKey(event)
    : null;
  var action;

  if (normalized === "OK") {
    showOverlay();
    if (event.preventDefault) event.preventDefault();
    return;
  }

  if (normalized === "BACK") {
    action = root.PopcornPlayerOverlay.nextBackAction({ overlayVisible: overlayVisible });
    if (action.hideOverlay) setOverlayVisible(false);
    if (action.exitPlayback) goBack();
    if (event.preventDefault) event.preventDefault();
  }
}
```

Build controls from helper:

```js
root.PopcornPlayerOverlay.controlsForSelection(selection, {
  canSwitchLive: selection && selection.kind === "live" && urls.length > 1
}).forEach(function (control) {
  var button = createButton(control.label, "player-action");
  button.setAttribute("data-player-action", control.id);
  controls.appendChild(button);
});
```

Attach actions:

```js
function handlePlayerAction(id) {
  if (id === "back") goBack();
  if (id === "playPause") {
    if (video.paused && video.play) video.play();
    else if (video.pause) video.pause();
  }
  if (id === "previous" && currentIndex > 0) {
    currentIndex -= 1;
    playCurrent();
  }
  if (id === "next" && currentIndex < urls.length - 1) {
    currentIndex += 1;
    playCurrent();
  }
}
```

Destroy cleanup:

```js
clearTimeout(overlayTimer);
```

- [ ] **Step 6: Add player overlay CSS**

Add to `webos/css/app.css`:

```css
.player-overlay {
  position: absolute;
  left: 36px;
  right: 36px;
  bottom: 34px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 16px;
  align-items: center;
  padding: 16px;
  border-radius: 12px;
  background: rgba(0, 0, 0, 0.74);
  opacity: 0;
  transform: translateY(16px);
  transition: opacity 160ms ease, transform 160ms ease;
  pointer-events: none;
}

.player-overlay.is-visible {
  opacity: 1;
  transform: translateY(0);
  pointer-events: auto;
}

.player-controls {
  display: flex;
  gap: 10px;
  align-items: center;
}

.player-title {
  min-width: 0;
  margin: 0;
  color: var(--text);
  font-size: 24px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
```

- [ ] **Step 7: Run player and full webOS checks**

Run:

```bash
cd webos && npm test -- tests/playerOverlay.test.mjs
cd webos && npm test
cd webos && npm run check
```

Expected: all commands pass.

- [ ] **Step 8: Commit Task 5**

```bash
git add webos/js/player/playerOverlay.js webos/js/screens/playerScreen.js webos/index.html webos/scripts/check.mjs webos/css/app.css webos/tests/playerOverlay.test.mjs
git commit -m "feat(webos): add LG-style player overlay"
```

---

### Task 6: Packaging, Installation, TV Validation, And Docs

**Files:**
- Modify if behavior changed: `docs/deployment/lg-webos.md`
- Modify if architecture notes changed: `docs/architecture.md`
- Modify if validation commands changed: `docs/development.md`
- Modify if user-facing webOS install notes changed: `README.md`

- [ ] **Step 1: Run local validation**

Run:

```bash
cd webos && npm test
cd webos && npm run check
cd webos && npm run package
```

Expected:

- `npm test` passes all webOS tests.
- `npm run check` prints `webOS project check passed`.
- `npm run package` creates `webos/com.popcorn.live.webos_0.1.0_all.ipk`.

- [ ] **Step 2: Install and launch on the LG TV**

Run:

```bash
ares-install --device lg-tv webos/com.popcorn.live.webos_0.1.0_all.ipk
ares-launch --device lg-tv com.popcorn.live.webos
```

Expected:

- Install command prints `Success`.
- Launch command prints `Launched application com.popcorn.live.webos`.

- [ ] **Step 3: Validate D-pad navigation on TV**

Use the LG remote and verify:

```text
1. App opens directly on TV after credentials are saved.
2. Left/right moves between rail and content grid.
3. Up/down moves through categories and grid rows.
4. OK opens a channel, movie, series, or episode.
5. Back returns from player/details to the previous screen.
6. Focus remains visible after every screen transition.
```

Expected: each item passes without a blank black screen.

- [ ] **Step 4: Validate Magic Remote pointer and wheel**

Use the Magic Remote and verify:

```text
1. Hovering a section, category, card, or action shows the same focus style as D-pad navigation.
2. Clicking focused and hovered elements triggers the same action as OK.
3. Wheel scrolls category and content lists vertically.
4. Pointer focus and D-pad focus recover after switching input modes.
```

Expected: each item passes on the LG UK6300PLB.

- [ ] **Step 5: Validate player overlay**

Open one playable live channel or VOD item and verify:

```text
1. Video is full-screen and unframed.
2. OK shows the overlay.
3. Overlay hides after about 5 seconds without input.
4. Back hides the overlay when visible.
5. Back exits playback when overlay is hidden.
6. Controls do not overlap title or video status text.
```

Expected: each item passes.

- [ ] **Step 6: Update docs if the implementation changed usage**

If the user-facing webOS behavior changed from the existing docs, update the relevant sections with this content:

```md
After configuration, the webOS app opens directly on the TV catalog. Use the left rail to switch between TV, Films, Series, Favoris, Reprendre, and Reglages. The LG Magic Remote pointer and the D-pad are both supported; OK opens the focused item and Back returns to the previous screen. During playback, OK shows the control overlay and Back hides it before exiting playback.
```

Run:

```bash
git diff -- README.md docs/deployment/lg-webos.md docs/architecture.md docs/development.md
```

Expected: docs mention the new webOS shell and player controls only if needed.

- [ ] **Step 7: Commit final validation/docs changes**

If docs changed:

```bash
git add README.md docs/deployment/lg-webos.md docs/architecture.md docs/development.md
git commit -m "docs: update webos interface guidance"
```

If docs did not change, make no commit in this step.

- [ ] **Step 8: Final status**

Run:

```bash
git status --short
```

Expected: only unrelated pre-existing files remain changed. Report any remaining dirty files and all validation results.

---

## Self-Review Notes

- Spec coverage: Task 1 covers configured start route, spatial D-pad, pointer, wheel, and Back routing foundation. Task 2 covers visual shell, focus CSS, safe-area layout, and shared cards. Task 3 covers TV, Films, Series, and series details. Task 4 covers configuration, favorites, resume, and settings. Task 5 covers the LG-style player overlay. Task 6 covers local checks, TV installation, Magic Remote validation, and docs.
- Scope: The plan stays inside the webOS app and docs. It does not change Android/Fire TV, Xtream account semantics, providers, or credentials behavior.
- Test strategy: Each implementation task starts with focused Node tests and ends with full webOS tests or checks. TV-specific pointer and playback behavior is validated manually on the target LG TV because it depends on webOS runtime APIs.
