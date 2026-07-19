# Popcorn webOS Live TV Reset Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the existing multi-section LG webOS product with a clean, remote-first Popcorn app that stores one Xtream configuration, lists live categories and channels, and plays a selected HLS stream fullscreen.

**Architecture:** Keep the Android app untouched and rebuild only `webos/` as an ES5-compatible web app. The UI talks to one packaged JavaScript service through `PalmServiceBridge`; that service performs Xtream requests and returns normalized live catalog data. Configuration and the last live catalog use `localStorage` with an in-memory fallback, while playback uses the native `<video>` element.

**Tech Stack:** LG webOS 4.x web app, plain JavaScript IIFEs with CommonJS exports for Node tests, CSS Flexbox, native `<video>`, packaged `webos-service`, Node `node:test`, LG `ares-*` CLI.

---

## File Structure

Preserve:

- `app/`: Android TV / Fire TV product.
- `webos/appinfo.json`: keep the app id, title, permissions, icons, and 1920×1080 resolution; bump the version to `0.2.0`.
- `webos/assets/icon.png`
- `webos/assets/largeicon.png`
- `webos/assets/popcorn-icon.svg`
- `webos/assets/popcorn-logo.svg`
- `webos/scripts/package.sh`

Delete obsolete webOS product files:

- `webos/js/constants.js`
- `webos/js/eventBus.js`
- `webos/js/focusManager.js`
- `webos/js/remoteKeys.js`
- `webos/js/router.js`
- `webos/js/sanitize.js`
- `webos/js/library/library.js`
- `webos/js/player/player.js`
- `webos/js/player/playerOverlay.js`
- `webos/js/storage/schema.js`
- `webos/js/storage/storage.js`
- `webos/js/ui/cards.js`
- `webos/js/ui/catalogShell.js`
- `webos/js/ui/channelLogos.js`
- `webos/js/screens/continueScreen.js`
- `webos/js/screens/favoritesScreen.js`
- `webos/js/screens/homeScreen.js`
- `webos/js/screens/moviesScreen.js`
- `webos/js/screens/seriesScreen.js`
- `webos/js/screens/settingsScreen.js`
- every old file under `webos/tests/`
- `webos/scripts/build-channel-logos.mjs`

Create or replace:

- `webos/package.json`: live-TV-only metadata and test/check/package/install scripts.
- `webos/index.html`: minimal script order and boot screen.
- `webos/css/app.css`: TV-safe configuration, catalog, cards, focus, and player layout.
- `webos/js/state.js`: pure catalog filtering and visible-limit state.
- `webos/js/storage.js`: configuration/catalog persistence with memory fallback.
- `webos/js/focus.js`: key normalization, spatial D-pad focus, pointer focus, and scroll.
- `webos/js/xtream/urlFactory.js`: Xtream API and HLS URL construction.
- `webos/js/xtream/normalizer.js`: live category/channel normalization.
- `webos/js/xtream/client.js`: credential-safe `PalmServiceBridge` wrapper.
- `webos/js/screens/configScreen.js`: first-launch form and connection flow.
- `webos/js/screens/liveScreen.js`: categories, search, refresh, progressive channel cards, and cached fallback.
- `webos/js/screens/playerScreen.js`: native fullscreen HLS playback and cleanup.
- `webos/js/app.js`: boot, route transitions, remote events, and dependency construction.
- `webos/services/xtream/lib/urlFactory.js`: exact packaged copy of the UI URL helper.
- `webos/services/xtream/lib/normalizer.js`: exact packaged copy of the UI normalizer.
- `webos/services/xtream/xtreamService.js`: one public `liveCatalog` handler.
- `webos/services/xtream/services.json`: one public `liveCatalog` command.
- `webos/scripts/check.mjs`: exact project contract and syntax checks.
- `webos/scripts/install-lg-tv.sh`: optional explicit uninstall-before-install reset.
- `webos/tests/projectShape.test.mjs`
- `webos/tests/catalogDomain.test.mjs`
- `webos/tests/storage.test.mjs`
- `webos/tests/serviceContract.test.mjs`
- `webos/tests/focus.test.mjs`
- `webos/tests/screensAndApp.test.mjs`

Update after implementation:

- `README.md`
- `docs/architecture.md`
- `docs/development.md`
- `docs/deployment/lg-webos.md`

The current worktree already contains uncommitted webOS files and related documentation. Stage only the files named by each task; never stage unrelated Android changes.

---

### Task 1: Reset The webOS Product Shape

**Files:**

- Delete: the obsolete files listed in “File Structure”
- Modify: `webos/appinfo.json`
- Modify: `webos/package.json`
- Replace: `webos/index.html`
- Replace: `webos/services/xtream/package.json`
- Replace: `webos/services/xtream/services.json`
- Test: `webos/tests/projectShape.test.mjs`

- [ ] **Step 1: Write the failing project-shape test**

Create `webos/tests/projectShape.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const expectedScripts = [
  "js/state.js",
  "js/storage.js",
  "js/focus.js",
  "js/xtream/urlFactory.js",
  "js/xtream/normalizer.js",
  "js/xtream/client.js",
  "js/screens/configScreen.js",
  "js/screens/liveScreen.js",
  "js/screens/playerScreen.js",
  "js/app.js"
];

test("loads only the reset live-TV modules in dependency order", async () => {
  const html = await readFile(new URL("../index.html", import.meta.url), "utf8");
  const scripts = Array.from(html.matchAll(/src=["']([^"']+\.js)["']/g), (match) => match[1]);

  assert.deepEqual(scripts, expectedScripts);
  assert.doesNotMatch(html, /movies|series|favorites|continueScreen|homeScreen|settings/i);
});

test("keeps the Popcorn package identity and exposes only liveCatalog", async () => {
  const appInfo = JSON.parse(await readFile(new URL("../appinfo.json", import.meta.url), "utf8"));
  const serviceInfo = JSON.parse(
    await readFile(new URL("../services/xtream/services.json", import.meta.url), "utf8")
  );
  const commands = serviceInfo.services.flatMap((service) => service.commands || []);

  assert.equal(appInfo.id, "com.popcorn.live.webos");
  assert.equal(appInfo.version, "0.2.0");
  assert.equal(appInfo.resolution, "1920x1080");
  assert.deepEqual(commands.map((command) => [command.name, command.public]), [
    ["liveCatalog", true]
  ]);
});
```

- [ ] **Step 2: Run the test to verify the old app fails the new contract**

Run:

```bash
cd webos && npm test -- tests/projectShape.test.mjs
```

Expected: FAIL because `index.html` still loads the multi-section product, the version is `0.1.0`, and the service declares movie and series commands.

- [ ] **Step 3: Remove the obsolete files and recreate the minimal entrypoint**

Delete every obsolete file listed in “File Structure” using `apply_patch`. Do not delete `webos/assets/generated/`; it is ignored private local data and the reset app simply stops referencing it.

Set `webos/appinfo.json` to:

```json
{
  "id": "com.popcorn.live.webos",
  "version": "0.2.0",
  "vendor": "Popcorn",
  "type": "web",
  "main": "index.html",
  "title": "Popcorn",
  "icon": "assets/icon.png",
  "largeIcon": "assets/largeicon.png",
  "resolution": "1920x1080",
  "requiredPermissions": [
    "internet",
    "luna-service2"
  ]
}
```

Set `webos/package.json` to:

```json
{
  "name": "popcorn-webos",
  "version": "0.2.0",
  "private": true,
  "description": "Popcorn Live TV for LG webOS",
  "scripts": {
    "test": "node --test",
    "check": "node scripts/check.mjs",
    "package": "./scripts/package.sh",
    "install:lg": "./scripts/install-lg-tv.sh"
  }
}
```

Set `webos/index.html` to:

```html
<!doctype html>
<html lang="fr">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=1920, initial-scale=1">
    <title>Popcorn</title>
    <link rel="stylesheet" href="css/app.css">
  </head>
  <body>
    <div id="app" class="app-shell" aria-live="polite">
      <main class="boot-screen">
        <img src="assets/popcorn-logo.svg" alt="Popcorn">
        <p>Chargement…</p>
      </main>
    </div>
    <script src="js/state.js"></script>
    <script src="js/storage.js"></script>
    <script src="js/focus.js"></script>
    <script src="js/xtream/urlFactory.js"></script>
    <script src="js/xtream/normalizer.js"></script>
    <script src="js/xtream/client.js"></script>
    <script src="js/screens/configScreen.js"></script>
    <script src="js/screens/liveScreen.js"></script>
    <script src="js/screens/playerScreen.js"></script>
    <script src="js/app.js"></script>
  </body>
</html>
```

Set `webos/services/xtream/package.json` to:

```json
{
  "name": "com.popcorn.live.webos.xtream",
  "version": "0.2.0",
  "main": "xtreamService.js"
}
```

Set `webos/services/xtream/services.json` to:

```json
{
  "id": "com.popcorn.live.webos.xtream",
  "description": "Popcorn live Xtream service",
  "services": [
    {
      "name": "com.popcorn.live.webos.xtream",
      "description": "Popcorn live Xtream service",
      "commands": [
        {
          "name": "liveCatalog",
          "description": "Load normalized live categories and channels",
          "public": true
        }
      ]
    }
  ]
}
```

- [ ] **Step 4: Run the project-shape test**

Run:

```bash
cd webos && npm test -- tests/projectShape.test.mjs
```

Expected: PASS.

- [ ] **Step 5: Commit the product reset**

```bash
git add -u -- webos
git add webos/appinfo.json webos/package.json webos/index.html webos/services/xtream/package.json webos/services/xtream/services.json webos/tests/projectShape.test.mjs
git commit -m "refactor(webos): reset app to live tv scope"
```

---

### Task 2: Build The Live Catalog Domain

**Files:**

- Create: `webos/js/state.js`
- Create: `webos/js/xtream/urlFactory.js`
- Create: `webos/js/xtream/normalizer.js`
- Create: `webos/services/xtream/lib/urlFactory.js`
- Create: `webos/services/xtream/lib/normalizer.js`
- Test: `webos/tests/catalogDomain.test.mjs`

- [ ] **Step 1: Write failing URL, normalization, and filtering tests**

Create `webos/tests/catalogDomain.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const urls = require("../js/xtream/urlFactory.js");
const normalizer = require("../js/xtream/normalizer.js");
const state = require("../js/state.js");

test("normalizes config and encodes every credential-bearing URL segment", () => {
  const factory = urls.createXtreamUrlFactory({
    baseUrl: " https://iptv.example:8080/// ",
    username: "user name",
    password: "p@ss/word"
  });

  assert.deepEqual(factory.config(), {
    baseUrl: "https://iptv.example:8080",
    username: "user name",
    password: "p@ss/word"
  });
  assert.equal(
    factory.liveCategoriesUrl(),
    "https://iptv.example:8080/player_api.php?username=user%20name&password=p%40ss%2Fword&action=get_live_categories"
  );
  assert.equal(
    factory.liveStreamsUrl(),
    "https://iptv.example:8080/player_api.php?username=user%20name&password=p%40ss%2Fword&action=get_live_streams"
  );
  assert.equal(
    factory.hlsPlaybackUrl(42),
    "https://iptv.example:8080/live/user%20name/p%40ss%2Fword/42.m3u8"
  );
});

test("normalizes provider categories and live channels", () => {
  assert.deepEqual(normalizer.normalizeLiveCategories([
    { category_id: 7, category_name: " France " },
    { category_id: "", category_name: "Invalid" }
  ]), [{ id: "7", name: "France" }]);

  assert.deepEqual(normalizer.normalizeLiveChannels([
    { stream_id: "12", name: " TF1 ", category_id: 7, stream_icon: " https://logo.test/tf1.png " },
    { stream_id: null, name: "Invalid" }
  ]), [{
    streamId: 12,
    name: "TF1",
    categoryId: "7",
    streamIcon: "https://logo.test/tf1.png"
  }]);
});

test("filters by category and case-insensitive search before applying the visible limit", () => {
  const store = state.createLiveState();
  store.setCatalog({
    categories: [{ id: "7", name: "France" }],
    channels: [
      { streamId: 1, name: "TF1", categoryId: "7" },
      { streamId: 2, name: "France 2", categoryId: "7" },
      { streamId: 3, name: "BBC", categoryId: "8" }
    ]
  });
  store.selectCategory("7");
  store.setSearch("france");

  assert.deepEqual(store.visibleChannels().map((channel) => channel.streamId), [2]);
  assert.equal(store.snapshot().totalFiltered, 1);
});
```

- [ ] **Step 2: Run the tests to verify the modules are missing**

Run:

```bash
cd webos && npm test -- tests/catalogDomain.test.mjs
```

Expected: FAIL with missing-module errors.

- [ ] **Step 3: Implement the URL factory**

Create `webos/js/xtream/urlFactory.js`:

```js
(function (root) {
  function normalizeConfig(value) {
    return {
      baseUrl: String(value && value.baseUrl || "").trim().replace(/\/+$/, ""),
      username: String(value && value.username || "").trim(),
      password: String(value && value.password || "")
    };
  }

  function createXtreamUrlFactory(value) {
    var normalized = normalizeConfig(value);
    var query = "username=" + encodeURIComponent(normalized.username) +
      "&password=" + encodeURIComponent(normalized.password);

    return {
      config: function () { return normalizeConfig(normalized); },
      liveCategoriesUrl: function () {
        return normalized.baseUrl + "/player_api.php?" + query + "&action=get_live_categories";
      },
      liveStreamsUrl: function () {
        return normalized.baseUrl + "/player_api.php?" + query + "&action=get_live_streams";
      },
      hlsPlaybackUrl: function (streamId) {
        return normalized.baseUrl + "/live/" +
          encodeURIComponent(normalized.username) + "/" +
          encodeURIComponent(normalized.password) + "/" +
          encodeURIComponent(String(streamId)) + ".m3u8";
      }
    };
  }

  var api = {
    normalizeConfig: normalizeConfig,
    createXtreamUrlFactory: createXtreamUrlFactory
  };
  root.PopcornXtreamUrlFactory = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Implement the live normalizer**

Create `webos/js/xtream/normalizer.js`:

```js
(function (root) {
  function text(value) {
    if (value === undefined || value === null) return "";
    return String(value).trim();
  }

  function normalizeLiveCategories(input) {
    return (Array.isArray(input) ? input : []).map(function (dto) {
      return {
        id: text(dto && (dto.category_id !== undefined ? dto.category_id : dto.id)),
        name: text(dto && (dto.category_name !== undefined ? dto.category_name : dto.name))
      };
    }).filter(function (category) {
      return category.id && category.name;
    });
  }

  function normalizeLiveChannels(input) {
    return (Array.isArray(input) ? input : []).map(function (dto) {
      var streamId = Number(dto && (dto.stream_id !== undefined ? dto.stream_id : dto.streamId));
      var icon = text(dto && (dto.stream_icon !== undefined ? dto.stream_icon : dto.streamIcon));
      return {
        streamId: streamId,
        name: text(dto && dto.name),
        categoryId: text(dto && (dto.category_id !== undefined ? dto.category_id : dto.categoryId)),
        streamIcon: icon || null
      };
    }).filter(function (channel) {
      return isFinite(channel.streamId) && channel.streamId > 0 && channel.name;
    });
  }

  var api = {
    normalizeLiveCategories: normalizeLiveCategories,
    normalizeLiveChannels: normalizeLiveChannels
  };
  root.PopcornXtreamNormalizer = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 5: Implement the live state**

Create `webos/js/state.js`:

```js
(function (root) {
  var PAGE_SIZE = 120;

  function createLiveState() {
    var value = {
      categories: [],
      channels: [],
      selectedCategoryId: "",
      search: "",
      visibleLimit: PAGE_SIZE,
      loading: false,
      error: "",
      notice: ""
    };

    function filteredChannels() {
      var query = value.search.toLocaleLowerCase();
      return value.channels.filter(function (channel) {
        var categoryMatches = !value.selectedCategoryId ||
          String(channel.categoryId) === value.selectedCategoryId;
        var searchMatches = !query ||
          String(channel.name || "").toLocaleLowerCase().indexOf(query) !== -1;
        return categoryMatches && searchMatches;
      });
    }

    return {
      setCatalog: function (catalog) {
        value.categories = (catalog && catalog.categories || []).slice();
        value.channels = (catalog && catalog.channels || []).slice();
        value.visibleLimit = PAGE_SIZE;
      },
      selectCategory: function (id) {
        value.selectedCategoryId = id ? String(id) : "";
        value.visibleLimit = PAGE_SIZE;
      },
      setSearch: function (query) {
        value.search = String(query || "");
        value.visibleLimit = PAGE_SIZE;
      },
      showMore: function () {
        value.visibleLimit += PAGE_SIZE;
      },
      setLoading: function (loading) { value.loading = !!loading; },
      setError: function (message) { value.error = String(message || ""); },
      setNotice: function (message) { value.notice = String(message || ""); },
      visibleChannels: function () {
        return filteredChannels().slice(0, value.visibleLimit);
      },
      snapshot: function () {
        var filtered = filteredChannels();
        return {
          categories: value.categories.slice(),
          channels: value.channels.slice(),
          selectedCategoryId: value.selectedCategoryId,
          search: value.search,
          visibleLimit: value.visibleLimit,
          totalFiltered: filtered.length,
          hasMore: filtered.length > value.visibleLimit,
          loading: value.loading,
          error: value.error,
          notice: value.notice
        };
      }
    };
  }

  var api = { PAGE_SIZE: PAGE_SIZE, createLiveState: createLiveState };
  root.PopcornState = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

Copy `webos/js/xtream/urlFactory.js` byte-for-byte to `webos/services/xtream/lib/urlFactory.js`, and do the same for `normalizer.js`.

- [ ] **Step 6: Run the domain tests**

Run:

```bash
cd webos && npm test -- tests/catalogDomain.test.mjs
```

Expected: PASS.

- [ ] **Step 7: Commit the live domain**

```bash
git add webos/js/state.js webos/js/xtream/urlFactory.js webos/js/xtream/normalizer.js webos/services/xtream/lib webos/tests/catalogDomain.test.mjs
git commit -m "feat(webos): add live catalog domain"
```

---

### Task 3: Add Minimal Persistent Storage

**Files:**

- Create: `webos/js/storage.js`
- Test: `webos/tests/storage.test.mjs`

- [ ] **Step 1: Write failing persistence and fallback tests**

Create `webos/tests/storage.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const storageModule = require("../js/storage.js");

function fakeLocalStorage() {
  const data = new Map();
  return {
    getItem(key) { return data.has(key) ? data.get(key) : null; },
    setItem(key, value) { data.set(key, String(value)); },
    removeItem(key) { data.delete(key); }
  };
}

test("persists only config and live catalog", async () => {
  const storage = storageModule.createLocalStorageAdapter(fakeLocalStorage());
  const config = { baseUrl: "https://x.test", username: "u", password: "p" };
  const catalog = {
    categories: [{ id: "1", name: "France" }],
    channels: [{ streamId: 7, name: "TF1", categoryId: "1", streamIcon: null }],
    updatedAtMillis: 10
  };

  await storage.saveConfig(config);
  await storage.saveCatalog(catalog);

  assert.deepEqual(await storage.loadConfig(), config);
  assert.deepEqual(await storage.loadCatalog(), catalog);
});

test("returns safe defaults for invalid JSON", async () => {
  const local = fakeLocalStorage();
  local.setItem("popcorn.webos.live.config", "{bad");
  local.setItem("popcorn.webos.live.catalog", "{bad");
  const storage = storageModule.createLocalStorageAdapter(local);

  assert.equal(await storage.loadConfig(), null);
  assert.deepEqual(await storage.loadCatalog(), {
    categories: [],
    channels: [],
    updatedAtMillis: 0
  });
});

test("uses memory storage when the localStorage probe throws", async () => {
  const storage = storageModule.createStorage({
    setItem() { throw new Error("disabled"); },
    getItem() { throw new Error("disabled"); },
    removeItem() { throw new Error("disabled"); }
  });
  await storage.saveConfig({ baseUrl: "https://memory.test", username: "u", password: "p" });
  assert.equal((await storage.loadConfig()).baseUrl, "https://memory.test");
});

test("surfaces a later quota failure as a rejected cache write", async () => {
  const local = fakeLocalStorage();
  const storage = storageModule.createLocalStorageAdapter(local);
  local.setItem = () => {
    throw new Error("quota");
  };

  await assert.rejects(
    storage.saveCatalog({ categories: [], channels: [], updatedAtMillis: 1 }),
    /quota/
  );
});
```

- [ ] **Step 2: Run the tests to verify storage is missing**

Run:

```bash
cd webos && npm test -- tests/storage.test.mjs
```

Expected: FAIL with a missing-module error.

- [ ] **Step 3: Implement storage**

Create `webos/js/storage.js`:

```js
(function (root) {
  var CONFIG_KEY = "popcorn.webos.live.config";
  var CATALOG_KEY = "popcorn.webos.live.catalog";
  var EMPTY_CATALOG = { categories: [], channels: [], updatedAtMillis: 0 };

  function clone(value) {
    return value === undefined ? undefined : JSON.parse(JSON.stringify(value));
  }

  function parse(value, fallback) {
    if (!value) return clone(fallback);
    try {
      return JSON.parse(value);
    } catch (error) {
      return clone(fallback);
    }
  }

  function createMemoryStorage() {
    var config = null;
    var catalog = clone(EMPTY_CATALOG);
    return {
      loadConfig: function () { return Promise.resolve(clone(config)); },
      saveConfig: function (value) {
        config = clone(value);
        return Promise.resolve();
      },
      clearConfig: function () {
        config = null;
        return Promise.resolve();
      },
      loadCatalog: function () { return Promise.resolve(clone(catalog)); },
      saveCatalog: function (value) {
        catalog = clone(value || EMPTY_CATALOG);
        return Promise.resolve();
      },
      clearAll: function () {
        config = null;
        catalog = clone(EMPTY_CATALOG);
        return Promise.resolve();
      }
    };
  }

  function createLocalStorageAdapter(local) {
    return {
      loadConfig: function () {
        return Promise.resolve().then(function () {
          return parse(local.getItem(CONFIG_KEY), null);
        });
      },
      saveConfig: function (value) {
        return Promise.resolve().then(function () {
          local.setItem(CONFIG_KEY, JSON.stringify(value));
        });
      },
      clearConfig: function () {
        return Promise.resolve().then(function () {
          local.removeItem(CONFIG_KEY);
        });
      },
      loadCatalog: function () {
        return Promise.resolve().then(function () {
          return parse(local.getItem(CATALOG_KEY), EMPTY_CATALOG);
        });
      },
      saveCatalog: function (value) {
        return Promise.resolve().then(function () {
          local.setItem(CATALOG_KEY, JSON.stringify(value || EMPTY_CATALOG));
        });
      },
      clearAll: function () {
        return Promise.resolve().then(function () {
          local.removeItem(CONFIG_KEY);
          local.removeItem(CATALOG_KEY);
        });
      }
    };
  }

  function canUse(local) {
    try {
      local.setItem("popcorn.webos.live.probe", "1");
      local.removeItem("popcorn.webos.live.probe");
      return true;
    } catch (error) {
      return false;
    }
  }

  function createStorage(candidate) {
    var local = candidate;
    if (local === undefined) {
      try { local = root.localStorage; } catch (error) { local = null; }
    }
    return local && canUse(local)
      ? createLocalStorageAdapter(local)
      : createMemoryStorage();
  }

  var api = {
    createStorage: createStorage,
    createMemoryStorage: createMemoryStorage,
    createLocalStorageAdapter: createLocalStorageAdapter
  };
  root.PopcornStorage = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Run the storage tests**

Run:

```bash
cd webos && npm test -- tests/storage.test.mjs
```

Expected: PASS.

- [ ] **Step 5: Commit storage**

```bash
git add webos/js/storage.js webos/tests/storage.test.mjs
git commit -m "feat(webos): persist live configuration and catalog"
```

---

### Task 4: Reduce The Xtream Service To Live Catalog Only

**Files:**

- Create: `webos/js/xtream/client.js`
- Replace: `webos/services/xtream/xtreamService.js`
- Test: `webos/tests/serviceContract.test.mjs`

- [ ] **Step 1: Write failing service and credential-safety tests**

Create `webos/tests/serviceContract.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const service = require("../services/xtream/xtreamService.js");
const client = require("../js/xtream/client.js");

test("returns one normalized live catalog", async () => {
  const api = service.createServiceApi({
    requestJson: async (url) => url.includes("get_live_categories")
      ? [{ category_id: "1", category_name: " France " }]
      : [{ stream_id: 7, name: " TF1 ", category_id: "1" }]
  });

  const result = await api.liveCatalog({
    baseUrl: "https://x.test",
    username: "u",
    password: "p"
  });

  assert.deepEqual(result, {
    ok: true,
    data: {
      categories: [{ id: "1", name: "France" }],
      channels: [{ streamId: 7, name: "TF1", categoryId: "1", streamIcon: null }]
    }
  });
});

test("service errors never expose credentials or provider URLs", async () => {
  const api = service.createServiceApi({
    requestJson: async () => {
      throw new Error("https://x.test/player_api.php?username=user&password=secret");
    }
  });

  const result = await api.liveCatalog({
    baseUrl: "https://x.test",
    username: "user",
    password: "secret"
  });
  const serialized = JSON.stringify(result);

  assert.equal(result.ok, false);
  assert.doesNotMatch(serialized, /secret|username|player_api|https:\/\/x\.test/i);
});

test("client unwraps successful service responses and normalizes failures", async () => {
  const config = { baseUrl: "https://x.test", username: "u", password: "p" };
  const successful = client.createXtreamClient(
    () => config,
    async () => ({ ok: true, data: { categories: [], channels: [] } })
  );
  assert.deepEqual(await successful.liveCatalog(), { categories: [], channels: [] });

  const failing = client.createXtreamClient(
    () => config,
    async () => ({ ok: false, error: { code: "FAILED", message: "safe" } })
  );
  await assert.rejects(failing.liveCatalog(), { code: "FAILED", message: "safe" });
});
```

- [ ] **Step 2: Run the service tests to verify the old multi-command service fails**

Run:

```bash
cd webos && npm test -- tests/serviceContract.test.mjs
```

Expected: FAIL because the reset client is missing and the old service still owns movie and series behavior.

- [ ] **Step 3: Implement the browser-side service client**

Create `webos/js/xtream/client.js`:

```js
(function (root) {
  var SERVICE_URI = "luna://com.popcorn.live.webos.xtream/liveCatalog";
  var SAFE_FAILURE = {
    code: "XTREAM_REQUEST_FAILED",
    message: "Impossible de charger les chaînes."
  };

  function palmRequest(payload) {
    return new Promise(function (resolve, reject) {
      var bridge;
      var finished = false;
      var timeout;

      function settle(callback, value) {
        if (finished) return;
        finished = true;
        if (timeout) root.clearTimeout(timeout);
        callback(value);
      }

      if (typeof root.PalmServiceBridge !== "function") {
        reject({
          code: "SERVICE_UNAVAILABLE",
          message: "Le service Popcorn est indisponible."
        });
        return;
      }

      try {
        bridge = new root.PalmServiceBridge();
        bridge.onservicecallback = function (message) {
          try {
            settle(resolve, JSON.parse(message));
          } catch (error) {
            settle(reject, SAFE_FAILURE);
          }
        };
        timeout = root.setTimeout(function () {
          settle(reject, {
            code: "SERVICE_TIMEOUT",
            message: "Le service Popcorn ne répond pas."
          });
        }, 20000);
        bridge.call(SERVICE_URI, JSON.stringify(payload));
      } catch (error) {
        settle(reject, SAFE_FAILURE);
      }
    });
  }

  function createXtreamClient(configProvider, request) {
    var send = request || palmRequest;
    return {
      liveCatalog: function () {
        var config;
        try {
          config = configProvider();
        } catch (error) {
          return Promise.reject(SAFE_FAILURE);
        }
        return Promise.resolve(send({ config: config })).then(function (response) {
          if (!response || response.ok !== true) {
            return Promise.reject(response && response.error || SAFE_FAILURE);
          }
          return response.data;
        }, function () {
          return Promise.reject(SAFE_FAILURE);
        });
      }
    };
  }

  var api = { createXtreamClient: createXtreamClient };
  root.PopcornXtreamClient = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Implement the packaged service**

Replace `webos/services/xtream/xtreamService.js` with:

```js
var urlFactory = require("./lib/urlFactory.js");
var normalizer = require("./lib/normalizer.js");

var SERVICE_NAME = "com.popcorn.live.webos.xtream";
var TIMEOUT_MILLIS = 15000;
var SAFE_ERROR = {
  ok: false,
  error: {
    code: "XTREAM_REQUEST_FAILED",
    message: "Impossible de charger les chaînes."
  }
};

function requestJson(url) {
  var transport = String(url).indexOf("https://") === 0 ? require("https") : require("http");
  return new Promise(function (resolve, reject) {
    var request = transport.get(url, function (response) {
      var body = "";
      response.setEncoding("utf8");
      response.on("data", function (chunk) { body += chunk; });
      response.on("end", function () {
        if (response.statusCode < 200 || response.statusCode >= 300) {
          reject(new Error("HTTP failure"));
          return;
        }
        try { resolve(JSON.parse(body)); } catch (error) { reject(error); }
      });
    });
    request.setTimeout(TIMEOUT_MILLIS, function () {
      request.destroy(new Error("Timeout"));
    });
    request.on("error", reject);
  });
}

function createServiceApi(dependencies) {
  var loadJson = dependencies && dependencies.requestJson || requestJson;
  return {
    liveCatalog: function (config) {
      return Promise.resolve().then(function () {
        var factory = urlFactory.createXtreamUrlFactory(config || {});
        var normalized = factory.config();
        if (!normalized.baseUrl || !normalized.username || !normalized.password) {
          throw new Error("Invalid config");
        }
        return Promise.all([
          loadJson(factory.liveCategoriesUrl()),
          loadJson(factory.liveStreamsUrl())
        ]);
      }).then(function (responses) {
        return {
          ok: true,
          data: {
            categories: normalizer.normalizeLiveCategories(responses[0]),
            channels: normalizer.normalizeLiveChannels(responses[1])
          }
        };
      }).catch(function () {
        return SAFE_ERROR;
      });
    }
  };
}

function payloadOf(message) {
  if (!message) return {};
  return typeof message.payload === "function" ? message.payload() || {} : message.payload || {};
}

function register(Service) {
  var service = new Service(SERVICE_NAME);
  var api = createServiceApi();
  service.register("liveCatalog", function (message) {
    var payload = payloadOf(message);
    api.liveCatalog(payload.config).then(function (response) {
      message.respond(response);
    });
  });
  return service;
}

function tryRegister() {
  try {
    return register(require("webos-service"));
  } catch (error) {
    return null;
  }
}

module.exports = {
  createServiceApi: createServiceApi,
  register: register
};

tryRegister();
```

- [ ] **Step 5: Run the service contract tests**

Run:

```bash
cd webos && npm test -- tests/serviceContract.test.mjs
```

Expected: PASS.

- [ ] **Step 6: Commit the live-only service**

```bash
git add webos/js/xtream/client.js webos/services/xtream/xtreamService.js webos/tests/serviceContract.test.mjs
git commit -m "feat(webos): add credential-safe live Xtream service"
```

---

### Task 5: Add LG Remote And Pointer Focus

**Files:**

- Create: `webos/js/focus.js`
- Test: `webos/tests/focus.test.mjs`

- [ ] **Step 1: Write failing key and spatial-focus tests**

Create `webos/tests/focus.test.mjs` with fake nodes that expose `getBoundingClientRect`, `focus`, `click`, `classList`, and `getAttribute`. Assert:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const focus = require("../js/focus.js");

function node(id, left, top) {
  const classes = new Set();
  return {
    id,
    disabled: false,
    offsetWidth: 100,
    offsetHeight: 60,
    clicks: 0,
    focuses: 0,
    classList: {
      add(value) { classes.add(value); },
      remove(value) { classes.delete(value); },
      contains(value) { return classes.has(value); }
    },
    getAttribute(name) {
      if (name === "aria-hidden") return "false";
      if (name === "data-focusable") return "true";
      return null;
    },
    getBoundingClientRect() {
      return { left, top, right: left + 100, bottom: top + 60, width: 100, height: 60 };
    },
    getClientRects() { return [this.getBoundingClientRect()]; },
    focus() { this.focuses += 1; },
    click() { this.clicks += 1; },
    scrollIntoView() {}
  };
}

test("normalizes LG remote keys", () => {
  assert.equal(focus.normalizeKey({ keyCode: 37 }), "LEFT");
  assert.equal(focus.normalizeKey({ keyCode: 13 }), "OK");
  assert.equal(focus.normalizeKey({ keyCode: 461 }), "BACK");
});

test("moves spatially and activates the focused card", () => {
  const left = node("left", 0, 0);
  const right = node("right", 200, 0);
  const down = node("down", 0, 200);
  const manager = focus.createFocusManager({
    querySelectorAll() { return [left, right, down]; }
  });

  manager.focus(left);
  assert.equal(manager.handleKey("RIGHT"), true);
  assert.equal(right.focuses, 1);
  assert.equal(manager.handleKey("OK"), true);
  assert.equal(right.clicks, 1);
});

test("pointer hover and explicit restoration converge on the same focus state", () => {
  const first = node("first", 0, 0);
  const manager = focus.createFocusManager({
    querySelectorAll() { return [first]; }
  });

  assert.equal(manager.handlePointerOver({ target: first }), true);
  assert.equal(manager.currentId(), "first");
  manager.restore("first");
  assert.equal(first.focuses, 2);
});
```

- [ ] **Step 2: Run the focus tests**

Run:

```bash
cd webos && npm test -- tests/focus.test.mjs
```

Expected: FAIL because `focus.js` does not exist.

- [ ] **Step 3: Implement focus management**

Create `webos/js/focus.js`:

```js
(function (root) {
  function normalizeKey(event) {
    var code = event && (event.keyCode || event.which);
    return {
      13: "OK",
      37: "LEFT",
      38: "UP",
      39: "RIGHT",
      40: "DOWN",
      461: "BACK"
    }[code] || null;
  }

  function createFocusManager(container) {
    var current = null;

    function visibleItems() {
      return Array.prototype.slice.call(
        container.querySelectorAll("[data-focusable='true']")
      ).filter(function (item) {
        return !item.disabled &&
          item.getAttribute("aria-hidden") !== "true" &&
          (item.offsetWidth > 0 || item.offsetHeight > 0 ||
            item.getClientRects && item.getClientRects().length);
      });
    }

    function focus(item) {
      if (!item) return false;
      if (current && current.classList) current.classList.remove("is-focused");
      current = item;
      if (current.classList) current.classList.add("is-focused");
      if (current.focus) current.focus();
      if (current.scrollIntoView) {
        try { current.scrollIntoView({ block: "nearest", inline: "nearest" }); }
        catch (error) { current.scrollIntoView(false); }
      }
      return true;
    }

    function center(rect) {
      return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
    }

    function score(from, to, direction) {
      var a = center(from);
      var b = center(to);
      var primary;
      var secondary;
      if (direction === "RIGHT" && b.x <= a.x) return null;
      if (direction === "LEFT" && b.x >= a.x) return null;
      if (direction === "DOWN" && b.y <= a.y) return null;
      if (direction === "UP" && b.y >= a.y) return null;
      primary = direction === "LEFT" || direction === "RIGHT"
        ? Math.abs(b.x - a.x) : Math.abs(b.y - a.y);
      secondary = direction === "LEFT" || direction === "RIGHT"
        ? Math.abs(b.y - a.y) : Math.abs(b.x - a.x);
      return primary * 1000 + secondary;
    }

    function move(direction) {
      var items = visibleItems();
      var best = null;
      var bestScore = Infinity;
      if (!items.length) return false;
      if (!current || items.indexOf(current) === -1) return focus(items[0]);
      items.forEach(function (candidate) {
        var candidateScore;
        if (candidate === current) return;
        candidateScore = score(
          current.getBoundingClientRect(),
          candidate.getBoundingClientRect(),
          direction
        );
        if (candidateScore !== null && candidateScore < bestScore) {
          best = candidate;
          bestScore = candidateScore;
        }
      });
      return best ? focus(best) : false;
    }

    return {
      focus: focus,
      focusFirst: function () { return focus(visibleItems()[0]); },
      restore: function (id) {
        var match = visibleItems().filter(function (item) { return item.id === id; })[0];
        return focus(match || visibleItems()[0]);
      },
      currentId: function () { return current && current.id || ""; },
      handleKey: function (key) {
        if (key === "OK" && current) {
          current.click();
          return true;
        }
        if (/^(LEFT|RIGHT|UP|DOWN)$/.test(key || "")) return move(key);
        return false;
      },
      handlePointerOver: function (event) {
        var target = event && event.target;
        while (target && target !== container) {
          if (target.getAttribute && target.getAttribute("data-focusable") === "true") {
            return focus(target);
          }
          target = target.parentElement;
        }
        return false;
      }
    };
  }

  var api = { normalizeKey: normalizeKey, createFocusManager: createFocusManager };
  root.PopcornFocus = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Run the focus tests**

Run:

```bash
cd webos && npm test -- tests/focus.test.mjs
```

Expected: PASS.

- [ ] **Step 5: Commit focus support**

```bash
git add webos/js/focus.js webos/tests/focus.test.mjs
git commit -m "feat(webos): add LG remote focus navigation"
```

---

### Task 6: Build Configuration And App Routing

**Files:**

- Create: `webos/js/screens/configScreen.js`
- Create: `webos/js/app.js`
- Test: `webos/tests/screensAndApp.test.mjs`

- [ ] **Step 1: Write failing configuration and boot-routing tests**

Create `webos/tests/screensAndApp.test.mjs`:

```js
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
require("../js/xtream/urlFactory.js");
const configScreen = require("../js/screens/configScreen.js");
const appModule = require("../js/app.js");

test("validates and normalizes configuration without exposing the password", () => {
  assert.deepEqual(configScreen.validateConfig({
    baseUrl: " https://x.test/// ",
    username: " user ",
    password: " secret "
  }), {
    ok: true,
    config: {
      baseUrl: "https://x.test",
      username: "user",
      password: " secret "
    }
  });
  assert.deepEqual(configScreen.validateConfig({
    baseUrl: "",
    username: "",
    password: ""
  }), {
    ok: false,
    message: "Tous les champs sont obligatoires."
  });
});

test("boots to config without credentials and live with credentials", async () => {
  const routes = [];
  const appWithoutConfig = appModule.createApp({
    storage: { loadConfig: async () => null },
    showConfig: () => routes.push("config"),
    showLive: () => routes.push("live")
  });
  await appWithoutConfig.start();

  const appWithConfig = appModule.createApp({
    storage: {
      loadConfig: async () => ({
        baseUrl: "https://x.test",
        username: "u",
        password: "p"
      })
    },
    showConfig: () => routes.push("config"),
    showLive: () => routes.push("live")
  });
  await appWithConfig.start();

  assert.deepEqual(routes, ["config", "live"]);
});
```

- [ ] **Step 2: Run the tests to verify the screens are missing**

Run:

```bash
cd webos && npm test -- tests/screensAndApp.test.mjs
```

Expected: FAIL with missing-module errors.

- [ ] **Step 3: Implement the configuration screen**

Create `webos/js/screens/configScreen.js`:

```js
(function (root) {
  function validateConfig(value) {
    var config = root.PopcornXtreamUrlFactory.normalizeConfig(value || {});
    if (!config.baseUrl || !config.username || !config.password) {
      return { ok: false, message: "Tous les champs sont obligatoires." };
    }
    if (!/^https?:\/\//i.test(config.baseUrl)) {
      return { ok: false, message: "L’adresse doit commencer par http:// ou https://." };
    }
    return { ok: true, config: config };
  }

  function element(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function field(labelText, type, value, id) {
    var wrapper = element("label", "config-field");
    var label = element("span", "config-label", labelText);
    var input = element("input", "config-input");
    input.type = type;
    input.id = id;
    input.value = value || "";
    input.setAttribute("data-focusable", "true");
    wrapper.appendChild(label);
    wrapper.appendChild(input);
    return { wrapper: wrapper, input: input };
  }

  function mount(container, dependencies) {
    var destroyed = false;
    var initial = dependencies.initialConfig || {};
    var screen = element("main", "config-screen screen");
    var panel = element("section", "config-panel");
    var logo = element("img", "config-logo");
    var heading = element("h1", "", "Connexion IPTV");
    var description = element(
      "p",
      "config-description",
      "Saisissez les informations de votre abonnement Xtream."
    );
    var server = field("Adresse du serveur", "url", initial.baseUrl, "config-server");
    var username = field("Utilisateur", "text", initial.username, "config-username");
    var password = field("Mot de passe", "password", initial.password, "config-password");
    var error = element("p", "config-error", "");
    var submit = element("button", "primary-button", "Se connecter");

    logo.src = "assets/popcorn-logo.svg";
    logo.alt = "Popcorn";
    error.setAttribute("role", "alert");
    submit.type = "button";
    submit.id = "config-submit";
    submit.setAttribute("data-focusable", "true");

    panel.appendChild(logo);
    panel.appendChild(heading);
    panel.appendChild(description);
    panel.appendChild(server.wrapper);
    panel.appendChild(username.wrapper);
    panel.appendChild(password.wrapper);
    panel.appendChild(error);
    panel.appendChild(submit);
    screen.appendChild(panel);
    container.innerHTML = "";
    container.appendChild(screen);

    function setBusy(busy) {
      submit.disabled = busy;
      submit.textContent = busy ? "Connexion…" : "Se connecter";
    }

    function showError(message) {
      error.textContent = message || "";
    }

    function finishFailure() {
      if (destroyed) return;
      showError("Connexion impossible. Vérifiez vos informations.");
      setBusy(false);
    }

    submit.addEventListener("click", function () {
      var result = validateConfig({
        baseUrl: server.input.value,
        username: username.input.value,
        password: password.input.value
      });
      var client;

      if (!result.ok) {
        showError(result.message);
        return;
      }

      showError("");
      setBusy(true);
      client = dependencies.createClient(function () { return result.config; });
      client.liveCatalog().then(function (catalog) {
        var cached = {
          categories: catalog.categories || [],
          channels: catalog.channels || [],
          updatedAtMillis: Date.now()
        };
        return dependencies.storage.saveConfig(result.config).then(function () {
          return dependencies.storage.saveCatalog(cached).catch(function () {});
        }).then(function () {
          if (destroyed) return;
          setBusy(false);
          dependencies.onConnected(result.config, cached);
        });
      }).catch(finishFailure);
    });

    if (dependencies.focusManager) {
      dependencies.focusManager.restore(
        !initial.baseUrl ? server.input.id :
          !initial.username ? username.input.id :
            !initial.password ? password.input.id : submit.id
      );
    }

    return {
      destroy: function () {
        destroyed = true;
      }
    };
  }

  var api = { validateConfig: validateConfig, mount: mount };
  root.PopcornConfigScreen = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Implement boot routing and event wiring**

Create `webos/js/app.js`:

```js
(function (root) {
  function hasConfig(config) {
    return !!(config && config.baseUrl && config.username && config.password);
  }

  function createApp(dependencies) {
    return {
      start: function () {
        return dependencies.storage.loadConfig().then(function (config) {
          if (hasConfig(config)) {
            dependencies.showLive(config);
          } else {
            dependencies.showConfig();
          }
        }).catch(function () {
          dependencies.showConfig();
        });
      }
    };
  }

  function bootstrap() {
    var container;
    var storage;
    var focusManager;
    var activeScreen = null;
    var runtime = {
      route: "boot",
      currentConfig: null,
      currentCatalog: null,
      currentChannel: null,
      restoreFocusId: ""
    };

    if (!root.document || !root.PopcornStorage || !root.PopcornFocus) return null;
    container = root.document.getElementById("app");
    if (!container) return null;
    storage = root.PopcornStorage.createStorage();
    focusManager = root.PopcornFocus.createFocusManager(container);

    function destroyActive() {
      if (activeScreen && activeScreen.destroy) activeScreen.destroy();
      activeScreen = null;
    }

    function createClient(configProvider) {
      return root.PopcornXtreamClient.createXtreamClient(configProvider);
    }

    function showConfig() {
      destroyActive();
      runtime.route = "config";
      activeScreen = root.PopcornConfigScreen.mount(container, {
        storage: storage,
        initialConfig: runtime.currentConfig,
        createClient: createClient,
        focusManager: focusManager,
        onConnected: function (config, catalog) {
          runtime.currentConfig = config;
          runtime.currentCatalog = catalog;
          showLive(config, catalog);
        }
      });
    }

    function showLive(config, catalog) {
      destroyActive();
      runtime.route = "live";
      runtime.currentConfig = config || runtime.currentConfig;
      runtime.currentCatalog = catalog || runtime.currentCatalog;
      activeScreen = root.PopcornLiveScreen.mount(container, {
        storage: storage,
        client: createClient(function () { return runtime.currentConfig; }),
        initialCatalog: runtime.currentCatalog,
        focusManager: focusManager,
        restoreFocusId: runtime.restoreFocusId,
        onCatalogChanged: function (value) {
          runtime.currentCatalog = value;
        },
        onEditConfig: showConfig,
        onOpenChannel: function (channel) {
          runtime.restoreFocusId = "channel-" + channel.streamId;
          showPlayer(channel);
        }
      });
    }

    function showPlayer(channel) {
      destroyActive();
      runtime.route = "player";
      runtime.currentChannel = channel;
      activeScreen = root.PopcornPlayerScreen.mount(container, {
        channel: channel,
        urlFactory: root.PopcornXtreamUrlFactory.createXtreamUrlFactory(runtime.currentConfig),
        focusManager: focusManager,
        onBack: function () {
          showLive(runtime.currentConfig, runtime.currentCatalog);
        }
      });
    }

    function onKeyDown(event) {
      var key = root.PopcornFocus.normalizeKey(event);
      var handled = false;
      var tagName = event.target && event.target.tagName;
      if (!key) return;
      if (key === "BACK" && runtime.route === "player") {
        showLive(runtime.currentConfig, runtime.currentCatalog);
        handled = true;
      } else if (
        tagName === "INPUT" &&
        (key === "LEFT" || key === "RIGHT")
      ) {
        handled = false;
      } else if (key !== "BACK") {
        handled = focusManager.handleKey(key);
      }
      if (handled && event.preventDefault) event.preventDefault();
    }

    root.document.addEventListener("keydown", onKeyDown);
    root.document.addEventListener("mouseover", function (event) {
      focusManager.handlePointerOver(event);
    });

    runtime.app = createApp({
      storage: storage,
      showConfig: showConfig,
      showLive: function (config) {
        runtime.currentConfig = config;
        showLive(config, null);
      }
    });
    runtime.app.start();
    return runtime;
  }

  var api = { createApp: createApp, bootstrap: bootstrap };
  root.PopcornApp = api;
  if (typeof module !== "undefined") module.exports = api;

  if (typeof window !== "undefined") {
    if (document.readyState === "loading") {
      window.addEventListener("DOMContentLoaded", bootstrap);
    } else {
      bootstrap();
    }
  }
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 5: Run the routing tests**

Run:

```bash
cd webos && npm test -- tests/screensAndApp.test.mjs
```

Expected: PASS.

- [ ] **Step 6: Commit configuration and routing**

```bash
git add webos/js/screens/configScreen.js webos/js/app.js webos/tests/screensAndApp.test.mjs
git commit -m "feat(webos): add first-launch configuration flow"
```

---

### Task 7: Build The Remote-Friendly Live Catalog

**Files:**

- Create: `webos/js/screens/liveScreen.js`
- Modify: `webos/tests/screensAndApp.test.mjs`

- [ ] **Step 1: Add failing pure-helper tests**

Append:

```js
const liveScreen = require("../js/screens/liveScreen.js");

test("builds readable channel initials", () => {
  assert.equal(liveScreen.initialsFor("France 2"), "F2");
  assert.equal(liveScreen.initialsFor("TF1"), "TF");
  assert.equal(liveScreen.initialsFor(""), "TV");
});

test("catalog status distinguishes loading, error, empty, and results", () => {
  assert.equal(liveScreen.statusFor({ loading: true, totalFiltered: 0 }), "Chargement des chaînes…");
  assert.equal(liveScreen.statusFor({ error: "Erreur", totalFiltered: 0 }), "Erreur");
  assert.equal(liveScreen.statusFor({ search: "bbc", totalFiltered: 0 }), "Aucune chaîne trouvée.");
  assert.equal(liveScreen.statusFor({ totalFiltered: 12 }), "12 chaînes");
});
```

- [ ] **Step 2: Run the helper tests**

Run:

```bash
cd webos && npm test -- tests/screensAndApp.test.mjs
```

Expected: FAIL because `liveScreen.js` is missing.

- [ ] **Step 3: Implement the live screen**

Create `webos/js/screens/liveScreen.js`:

```js
(function (root) {
  function element(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function clear(node) {
    while (node.firstChild) node.removeChild(node.firstChild);
  }

  function initialsFor(name) {
    var words = String(name || "").trim().split(/\s+/).filter(Boolean);
    if (!words.length) return "TV";
    if (words.length === 1) return words[0].slice(0, 2).toUpperCase();
    return (words[0].charAt(0) + words[1].charAt(0)).toUpperCase();
  }

  function statusFor(state) {
    var channelCount = (state.channels || []).length;
    if (state.loading && !channelCount) return "Chargement des chaînes…";
    if (state.error && !channelCount) return state.error;
    if (state.totalFiltered === 0 && state.search) return "Aucune chaîne trouvée.";
    if (state.totalFiltered === 0) return "Aucune chaîne dans cette catégorie.";
    return state.totalFiltered + (state.totalFiltered > 1 ? " chaînes" : " chaîne");
  }

  function mount(container, dependencies) {
    var destroyed = false;
    var state = root.PopcornState.createLiveState();
    var screen = element("main", "catalog-screen screen");
    var rail = element("aside", "catalog-rail");
    var logo = element("img", "catalog-logo");
    var categories = element("nav", "category-list");
    var main = element("section", "catalog-main");
    var header = element("header", "catalog-header");
    var heading = element("h1", "", "Chaînes TV");
    var controls = element("div", "catalog-controls");
    var search = element("input", "search-input");
    var refresh = element("button", "secondary-button", "Actualiser");
    var edit = element("button", "secondary-button", "Modifier le compte");
    var status = element("p", "catalog-status", "");
    var notice = element("p", "catalog-notice", "");
    var grid = element("div", "channel-grid");

    logo.src = "assets/popcorn-logo.svg";
    logo.alt = "Popcorn";
    search.type = "search";
    search.id = "catalog-search";
    search.placeholder = "Rechercher une chaîne";
    search.setAttribute("data-focusable", "true");
    refresh.type = "button";
    refresh.id = "catalog-refresh";
    refresh.setAttribute("data-focusable", "true");
    edit.type = "button";
    edit.id = "catalog-edit-config";
    edit.setAttribute("data-focusable", "true");
    grid.setAttribute("data-scroll-container", "true");

    rail.appendChild(logo);
    rail.appendChild(categories);
    controls.appendChild(search);
    controls.appendChild(refresh);
    controls.appendChild(edit);
    header.appendChild(heading);
    header.appendChild(controls);
    main.appendChild(header);
    main.appendChild(status);
    main.appendChild(notice);
    main.appendChild(grid);
    screen.appendChild(rail);
    screen.appendChild(main);
    container.innerHTML = "";
    container.appendChild(screen);

    function focusLater(preferredId) {
      root.setTimeout(function () {
        if (destroyed || !dependencies.focusManager) return;
        dependencies.focusManager.restore(
          preferredId ||
          dependencies.restoreFocusId ||
          (state.visibleChannels()[0] && "channel-" + state.visibleChannels()[0].streamId) ||
          search.id ||
          refresh.id
        );
      }, 0);
    }

    function renderStatus() {
      var snapshot = state.snapshot();
      status.textContent = statusFor(snapshot);
      status.className = snapshot.error && !snapshot.channels.length
        ? "catalog-status is-error" : "catalog-status";
      notice.textContent = snapshot.notice || (
        snapshot.error && snapshot.channels.length ? snapshot.error : ""
      );
    }

    function categoryButton(id, name) {
      var snapshot = state.snapshot();
      var button = element("button", "category-button", name);
      button.type = "button";
      button.id = id ? "category-" + id : "category-all";
      button.setAttribute("data-focusable", "true");
      if (snapshot.selectedCategoryId === id) button.classList.add("is-selected");
      button.addEventListener("click", function () {
        state.selectCategory(id);
        renderCategories();
        renderStatus();
        renderGrid();
        focusLater(state.visibleChannels()[0] && "channel-" + state.visibleChannels()[0].streamId);
      });
      return button;
    }

    function renderCategories() {
      var snapshot = state.snapshot();
      clear(categories);
      categories.appendChild(categoryButton("", "Toutes"));
      snapshot.categories.forEach(function (category) {
        categories.appendChild(categoryButton(String(category.id), category.name));
      });
    }

    function channelCard(channel) {
      var button = element("button", "channel-card");
      var artwork = element("span", "channel-artwork");
      var fallback = element("span", "channel-initials", initialsFor(channel.name));
      var title = element("span", "channel-title", channel.name);
      button.type = "button";
      button.id = "channel-" + channel.streamId;
      button.setAttribute("data-focusable", "true");
      artwork.appendChild(fallback);
      if (channel.streamIcon) {
        var image = element("img", "channel-logo");
        image.alt = "";
        image.src = channel.streamIcon;
        image.addEventListener("error", function () {
          if (image.parentNode) image.parentNode.removeChild(image);
        });
        artwork.appendChild(image);
      }
      button.appendChild(artwork);
      button.appendChild(title);
      button.addEventListener("click", function () {
        dependencies.onOpenChannel(channel);
      });
      return button;
    }

    function renderGrid() {
      var snapshot = state.snapshot();
      clear(grid);
      state.visibleChannels().forEach(function (channel) {
        grid.appendChild(channelCard(channel));
      });
      if (snapshot.hasMore) {
        var loadMore = element("button", "load-more-button", "Afficher plus");
        loadMore.type = "button";
        loadMore.id = "catalog-load-more";
        loadMore.setAttribute("data-focusable", "true");
        loadMore.addEventListener("click", function () {
          var previousCount = state.visibleChannels().length;
          state.showMore();
          renderGrid();
          var next = state.visibleChannels()[previousCount];
          focusLater(next && "channel-" + next.streamId);
        });
        grid.appendChild(loadMore);
      }
    }

    function applyCatalog(catalog) {
      state.setCatalog(catalog || { categories: [], channels: [] });
      state.setError("");
      dependencies.onCatalogChanged({
        categories: state.snapshot().categories,
        channels: state.snapshot().channels,
        updatedAtMillis: catalog && catalog.updatedAtMillis || Date.now()
      });
      renderCategories();
      renderStatus();
      renderGrid();
    }

    function refreshCatalog() {
      var snapshot = state.snapshot();
      state.setLoading(true);
      state.setError("");
      state.setNotice("");
      refresh.disabled = true;
      renderStatus();
      return dependencies.client.liveCatalog().then(function (catalog) {
        var cached;
        if (destroyed) return;
        cached = {
          categories: catalog.categories || [],
          channels: catalog.channels || [],
          updatedAtMillis: Date.now()
        };
        applyCatalog(cached);
        return dependencies.storage.saveCatalog(cached).catch(function () {
          if (destroyed) return;
          state.setNotice("Catalogue actualisé, mais le cache local est indisponible.");
          renderStatus();
        });
      }).catch(function () {
        if (destroyed) return;
        state.setError(snapshot.channels.length
          ? "Actualisation impossible."
          : "Impossible de charger les chaînes.");
        renderStatus();
      }).then(function () {
        if (destroyed) return;
        state.setLoading(false);
        refresh.disabled = false;
        renderStatus();
        focusLater();
      });
    }

    search.addEventListener("input", function () {
      state.setSearch(search.value);
      renderStatus();
      renderGrid();
    });
    refresh.addEventListener("click", refreshCatalog);
    edit.addEventListener("click", dependencies.onEditConfig);

    if (dependencies.initialCatalog) {
      applyCatalog(dependencies.initialCatalog);
      focusLater();
    } else {
      dependencies.storage.loadCatalog().then(function (cached) {
        if (destroyed) return;
        if (cached && cached.channels && cached.channels.length) applyCatalog(cached);
        return refreshCatalog();
      }).catch(function () {
        if (!destroyed) refreshCatalog();
      });
    }

    return {
      destroy: function () {
        destroyed = true;
      }
    };
  }

  var api = {
    initialsFor: initialsFor,
    statusFor: statusFor,
    mount: mount
  };
  root.PopcornLiveScreen = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Run all screen tests**

Run:

```bash
cd webos && npm test -- tests/screensAndApp.test.mjs
```

Expected: PASS.

- [ ] **Step 5: Commit the catalog**

```bash
git add webos/js/screens/liveScreen.js webos/tests/screensAndApp.test.mjs
git commit -m "feat(webos): add live channel catalog"
```

---

### Task 8: Add Fullscreen HLS Playback

**Files:**

- Create: `webos/js/screens/playerScreen.js`
- Modify: `webos/tests/screensAndApp.test.mjs`

- [ ] **Step 1: Add failing player-model tests**

Append:

```js
const playerScreen = require("../js/screens/playerScreen.js");

test("player model exposes only safe user-facing state", () => {
  assert.deepEqual(playerScreen.playerModel({ streamId: 7, name: "TF1" }), {
    title: "TF1",
    loading: true,
    error: ""
  });
  assert.deepEqual(playerScreen.playerModel(null), {
    title: "Lecture",
    loading: true,
    error: ""
  });
});
```

- [ ] **Step 2: Run the test to verify the player module is missing**

Run:

```bash
cd webos && npm test -- tests/screensAndApp.test.mjs
```

Expected: FAIL with a missing-module error.

- [ ] **Step 3: Implement native HLS playback**

Create `webos/js/screens/playerScreen.js`:

```js
(function (root) {
  function element(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function playerModel(channel) {
    return {
      title: channel && channel.name || "Lecture",
      loading: true,
      error: ""
    };
  }

  function mount(container, dependencies) {
    var channel = dependencies.channel;
    var model = playerModel(channel);
    var screen = element("main", "player-screen screen");
    var video = element("video", "video-player");
    var overlay = element("div", "player-overlay");
    var title = element("h1", "player-title", model.title);
    var status = element("p", "player-status", "Chargement…");
    var error = element("p", "player-error", "");
    var back = element("button", "player-back", "Retour");
    var source = dependencies.urlFactory.hlsPlaybackUrl(channel.streamId);
    var destroyed = false;

    video.autoplay = true;
    video.controls = false;
    video.setAttribute("playsinline", "true");
    error.setAttribute("role", "alert");
    back.type = "button";
    back.id = "player-back";
    back.setAttribute("data-focusable", "true");
    back.addEventListener("click", dependencies.onBack);

    overlay.appendChild(title);
    overlay.appendChild(status);
    overlay.appendChild(error);
    overlay.appendChild(back);
    screen.appendChild(video);
    screen.appendChild(overlay);
    container.innerHTML = "";
    container.appendChild(screen);

    function onCanPlay() {
      var promise;
      if (destroyed) return;
      promise = video.play();
      if (promise && promise.catch) promise.catch(function () {});
    }

    function onPlaying() {
      if (destroyed) return;
      status.textContent = "";
      overlay.classList.add("is-playing");
    }

    function onError() {
      if (destroyed) return;
      status.textContent = "";
      error.textContent = "Cette chaîne ne peut pas être lue sur cette TV.";
      overlay.classList.remove("is-playing");
      if (dependencies.focusManager) dependencies.focusManager.restore(back.id);
    }

    video.addEventListener("canplay", onCanPlay);
    video.addEventListener("playing", onPlaying);
    video.addEventListener("error", onError);
    video.src = source;
    video.load();
    if (dependencies.focusManager) dependencies.focusManager.restore(back.id);

    return {
      destroy: function () {
        destroyed = true;
        video.removeEventListener("canplay", onCanPlay);
        video.removeEventListener("playing", onPlaying);
        video.removeEventListener("error", onError);
        video.pause();
        video.removeAttribute("src");
        video.load();
      }
    };
  }

  var api = { playerModel: playerModel, mount: mount };
  root.PopcornPlayerScreen = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Run screen and app tests**

Run:

```bash
cd webos && npm test -- tests/screensAndApp.test.mjs
```

Expected: PASS.

- [ ] **Step 5: Commit playback**

```bash
git add webos/js/screens/playerScreen.js webos/tests/screensAndApp.test.mjs
git commit -m "feat(webos): add fullscreen HLS playback"
```

---

### Task 9: Finish TV Styling And Project Checks

**Files:**

- Create: `webos/css/app.css`
- Replace: `webos/scripts/check.mjs`
- Modify: `webos/scripts/install-lg-tv.sh`
- Test: all `webos/tests/*.test.mjs`

- [ ] **Step 1: Implement the conservative webOS 4.x visual system**

Create `webos/css/app.css`:

```css
:root {
  --background: #070a10;
  --surface: #101722;
  --surface-high: #172232;
  --text: #f5f7fa;
  --muted: #a8b3c2;
  --accent: #21d4fd;
  --danger: #ff6b81;
}

* {
  box-sizing: border-box;
}

html,
body {
  width: 100%;
  height: 100%;
  margin: 0;
  overflow: hidden;
}

body {
  background: var(--background);
  color: var(--text);
  font: 22px Arial, Helvetica, sans-serif;
}

button,
input {
  font: inherit;
}

button {
  border: 0;
  color: var(--text);
  cursor: pointer;
}

.app-shell,
.screen {
  width: 100vw;
  height: 100vh;
  overflow: hidden;
}

.boot-screen {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--muted);
  font-size: 28px;
}

.boot-screen img {
  width: 320px;
}

.boot-screen p {
  margin: 28px 0 0;
}

.config-screen {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 48px;
  background: radial-gradient(circle at top, #122033 0, var(--background) 58%);
}

.config-panel {
  width: 760px;
  padding: 52px 64px;
  border-radius: 18px;
  background: var(--surface);
}

.config-logo {
  display: block;
  width: 270px;
  margin: 0 auto 24px;
}

.config-panel h1 {
  margin: 0 0 12px;
  font-size: 46px;
  text-align: center;
}

.config-description {
  margin: 0 0 32px;
  color: var(--muted);
  text-align: center;
}

.config-field {
  display: block;
  margin-top: 22px;
}

.config-label {
  display: block;
  margin-bottom: 10px;
  color: var(--muted);
}

.config-input,
.search-input {
  min-height: 68px;
  border: 0;
  border-radius: 12px;
  background: var(--surface-high);
  color: var(--text);
  padding: 0 22px;
}

.config-input {
  width: 100%;
}

.config-error,
.player-error {
  min-height: 30px;
  color: var(--danger);
}

.primary-button,
.secondary-button,
.category-button,
.load-more-button,
.player-back {
  min-height: 64px;
  border-radius: 12px;
  padding: 0 24px;
  background: var(--surface-high);
}

.primary-button {
  width: 100%;
  margin-top: 8px;
  background: var(--accent);
  color: #041018;
  font-weight: 700;
}

.catalog-screen {
  display: flex;
  padding: 48px;
}

.catalog-rail {
  flex: 0 0 330px;
  display: flex;
  flex-direction: column;
  min-width: 0;
  margin-right: 36px;
  overflow: hidden;
}

.catalog-logo {
  width: 250px;
  margin: 0 auto 34px;
}

.category-list {
  display: flex;
  flex-direction: column;
  overflow-y: auto;
  padding: 6px;
}

.category-button {
  flex: 0 0 auto;
  width: 100%;
  margin-bottom: 12px;
  text-align: left;
}

.catalog-main {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.catalog-header {
  flex: 0 0 auto;
}

.catalog-header h1 {
  margin: 0 0 24px;
  font-size: 52px;
}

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

.catalog-status {
  margin: 22px 0 6px;
  color: var(--muted);
}

.catalog-status.is-error,
.catalog-notice {
  color: var(--danger);
}

.catalog-notice {
  min-height: 28px;
  margin: 0 0 12px;
}

.channel-grid {
  display: flex;
  flex-wrap: wrap;
  align-content: flex-start;
  overflow-y: auto;
  padding: 8px 8px 70px;
}

.channel-card {
  position: relative;
  width: 250px;
  height: 158px;
  flex: 0 0 250px;
  margin: 12px;
  overflow: hidden;
  border-radius: 14px;
  padding: 0;
  background: var(--surface);
}

.channel-artwork {
  position: absolute;
  top: 0;
  right: 0;
  bottom: 44px;
  left: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.channel-initials {
  color: var(--accent);
  font-size: 42px;
  font-weight: 800;
}

.channel-logo {
  position: absolute;
  top: 12px;
  right: 12px;
  bottom: 12px;
  left: 12px;
  width: calc(100% - 24px);
  height: calc(100% - 24px);
  object-fit: contain;
}

.channel-title {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 44px;
  overflow: hidden;
  padding: 10px 14px;
  background: var(--surface-high);
  font-size: 19px;
  text-align: left;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.load-more-button {
  width: 250px;
  flex: 0 0 250px;
  margin: 12px;
}

.player-screen {
  position: relative;
  background: #000;
}

.video-player {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.player-overlay {
  position: absolute;
  top: 0;
  right: 0;
  bottom: 0;
  left: 0;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  padding: 64px;
  background: linear-gradient(transparent 50%, rgba(0, 0, 0, 0.88));
}

.player-overlay.is-playing .player-status {
  display: none;
}

.player-title {
  margin: 0 0 8px;
  font-size: 44px;
}

.player-status,
.player-error {
  margin: 0 0 20px;
}

.player-back {
  width: 180px;
}

[data-focusable="true"]:focus, .is-focused {
  outline: 4px solid var(--accent);
  outline-offset: 4px;
  box-shadow: 0 0 26px rgba(33, 212, 253, 0.45);
}
.category-button.is-selected {
  color: var(--accent);
  background: rgba(33, 212, 253, 0.16);
}

button:disabled {
  opacity: 0.5;
}
```

- [ ] **Step 2: Replace the project checker**

Replace `webos/scripts/check.mjs` with:

```js
import fs from "node:fs";
import path from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const scripts = [
  "js/state.js",
  "js/storage.js",
  "js/focus.js",
  "js/xtream/urlFactory.js",
  "js/xtream/normalizer.js",
  "js/xtream/client.js",
  "js/screens/configScreen.js",
  "js/screens/liveScreen.js",
  "js/screens/playerScreen.js",
  "js/app.js"
];
const required = [
  "appinfo.json",
  "package.json",
  "index.html",
  "css/app.css",
  "assets/icon.png",
  "assets/largeicon.png",
  "assets/popcorn-icon.svg",
  "assets/popcorn-logo.svg",
  "services/xtream/package.json",
  "services/xtream/services.json",
  "services/xtream/xtreamService.js",
  "services/xtream/lib/urlFactory.js",
  "services/xtream/lib/normalizer.js",
  "scripts/package.sh",
  "scripts/install-lg-tv.sh"
].concat(scripts);

function absolute(file) {
  return path.join(root, file);
}

function json(file) {
  return JSON.parse(fs.readFileSync(absolute(file), "utf8"));
}

function walk(directory) {
  return fs.readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const target = path.join(directory, entry.name);
    return entry.isDirectory() ? walk(target) : [target];
  });
}

for (const file of required) {
  if (!fs.existsSync(absolute(file))) throw new Error(`Missing webOS file: ${file}`);
}

const appInfo = json("appinfo.json");
const packageInfo = json("package.json");
const servicePackage = json("services/xtream/package.json");
const serviceInfo = json("services/xtream/services.json");

if (appInfo.id !== "com.popcorn.live.webos" || appInfo.version !== "0.2.0") {
  throw new Error("Unexpected webOS app identity or version");
}
if (packageInfo.version !== "0.2.0" || servicePackage.version !== "0.2.0") {
  throw new Error("webOS package versions must match appinfo.json");
}
if (appInfo.resolution !== "1920x1080") throw new Error("Resolution must be 1920x1080");
if (appInfo.icon !== "assets/icon.png" || appInfo.largeIcon !== "assets/largeicon.png") {
  throw new Error("appinfo.json must reference packaged PNG icons");
}
for (const permission of ["internet", "luna-service2"]) {
  if (!appInfo.requiredPermissions.includes(permission)) {
    throw new Error(`Missing webOS permission: ${permission}`);
  }
}

const html = fs.readFileSync(absolute("index.html"), "utf8");
const htmlScripts = Array.from(html.matchAll(/src=["']([^"']+\.js)["']/g), (match) => match[1]);
if (JSON.stringify(htmlScripts) !== JSON.stringify(scripts)) {
  throw new Error("index.html script order does not match the reset contract");
}

const commands = serviceInfo.services.flatMap((service) => service.commands || []);
if (
  commands.length !== 1 ||
  commands[0].name !== "liveCatalog" ||
  commands[0].public !== true
) {
  throw new Error("Xtream service must expose only public liveCatalog");
}

for (const name of ["urlFactory.js", "normalizer.js"]) {
  const ui = fs.readFileSync(absolute(`js/xtream/${name}`), "utf8");
  const service = fs.readFileSync(absolute(`services/xtream/lib/${name}`), "utf8");
  if (ui !== service) throw new Error(`${name} service copy is out of sync`);
}

const javascript = [
  ...walk(absolute("js")),
  ...walk(absolute("services"))
].filter((file) => file.endsWith(".js"));
for (const file of javascript) {
  const result = spawnSync(process.execPath, ["--check", file], { encoding: "utf8" });
  if (result.status !== 0) throw new Error(result.stderr || `Syntax failure: ${file}`);
}

if (process.platform !== "win32") {
  for (const file of ["scripts/package.sh", "scripts/install-lg-tv.sh"]) {
    if ((fs.statSync(absolute(file)).mode & 0o111) === 0) {
      throw new Error(`Script is not executable: ${file}`);
    }
  }
}

console.log("webOS live TV project check passed");
```

- [ ] **Step 3: Add explicit reset support to the LG install script**

Keep normal installs data-preserving. Before `ares-install`, add:

```bash
if [[ "${POPCORN_RESET_APP:-0}" == "1" ]]; then
  if ares-install --device "$DEVICE" --list | grep -q "$APP_ID"; then
    ares-install --device "$DEVICE" --remove "$APP_ID"
  fi
fi
```

Do not enable reset by default; only the first clean deployment uses `POPCORN_RESET_APP=1`.

- [ ] **Step 4: Run the complete local webOS validation**

Run:

```bash
cd webos
npm test
npm run check
npm run package
```

Expected:

- all Node tests PASS;
- `webOS live TV project check passed`;
- `ares-package` creates `com.popcorn.live.webos_0.2.0_all.ipk`.

- [ ] **Step 5: Commit styling and tooling**

```bash
git add webos/css/app.css webos/scripts/check.mjs webos/scripts/install-lg-tv.sh
git commit -m "feat(webos): finish TV styling and validation"
```

---

### Task 10: Align Documentation And Validate The Physical LG TV

**Files:**

- Modify: `README.md`
- Modify: `docs/architecture.md`
- Modify: `docs/development.md`
- Modify: `docs/deployment/lg-webos.md`

- [ ] **Step 1: Remove obsolete webOS feature claims**

Update all four documents so the webOS surface is described only as:

- first-launch Xtream configuration;
- live categories;
- local channel search;
- manual refresh and cached catalog fallback;
- native fullscreen HLS playback;
- D-pad, OK, Back, and Magic Remote pointer support.

Remove webOS references to movies, series, favorites, resume/progress, previous/next channel, `.ts` retry, local generated provider logos, `npm run logos:build`, IndexedDB, and multi-section navigation. Do not alter Android/Fire TV feature claims.

- [ ] **Step 2: Document the exact clean-install commands**

The LG deployment guide must include:

```bash
cd webos
npm test
npm run check
npm run package
POPCORN_RESET_APP=1 LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Explain that `POPCORN_RESET_APP=1` uninstalls `com.popcorn.live.webos` before installation and therefore clears old webOS local data. Subsequent development installs should omit it.

- [ ] **Step 3: Run repository validation before touching the TV**

Run:

```bash
git status --short
cd webos && npm test && npm run check && npm run package
cd .. && ./scripts/check.sh
```

Expected:

- webOS tests/check/package PASS;
- Android unit tests and lint PASS;
- status contains only the intended webOS reset and documentation changes.

- [ ] **Step 4: Reconnect the LG TV**

The saved target is `lg-tv`, previously at `192.168.86.31:9922`. Ensure the TV is on, Developer Mode is active, and Key Server is enabled. Then run:

```bash
ares-setup-device --list
ares-device -i --device lg-tv
```

Expected: device information returns successfully. If the IP changed, update the existing `lg-tv` target with `ares-setup-device` and repeat the read-only device check.

- [ ] **Step 5: Perform the one-time destructive reset and install**

Run:

```bash
cd webos
POPCORN_RESET_APP=1 LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Expected:

- any installed `com.popcorn.live.webos` package is removed;
- version `0.2.0` is installed;
- Popcorn launches on the configuration screen with no old credentials or catalog.

- [ ] **Step 6: Complete the physical-TV acceptance pass**

Using only the LG remote and Magic Remote pointer, verify:

1. Configuration fields and LG virtual keyboard remain usable.
2. Invalid values produce a French error without secrets.
3. Valid credentials open the live catalog.
4. Categories, search, refresh, and cards are reachable by D-pad.
5. Focus remains visible and does not shift surrounding cards.
6. Logo failures display initials.
7. Large catalogs expose `Afficher plus` and remain responsive.
8. OK opens a channel fullscreen.
9. Back stops playback and restores focus to the same channel.
10. A playback failure shows a safe message and a working Retour action.
11. Relaunching the app restores config and cached catalog.
12. No movie, series, favorite, resume, or settings surface remains.

- [ ] **Step 7: Commit documentation**

```bash
git add README.md docs/architecture.md docs/development.md docs/deployment/lg-webos.md
git commit -m "docs: document webos live tv reset"
```

- [ ] **Step 8: Record final evidence**

Run:

```bash
git status --short
git log -10 --oneline
```

The handoff must report:

- Node test result;
- `npm run check` result;
- IPK path;
- Android `./scripts/check.sh` result;
- LG device connection result;
- install/reset result;
- each physical-TV acceptance item that passed or could not be run.
