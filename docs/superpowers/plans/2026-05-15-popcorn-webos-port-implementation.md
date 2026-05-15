# Popcorn webOS Port Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a complete LG webOS IPK port of Popcorn for the LG UK6300PLB so the app runs directly on the TV without a Firestick.

**Architecture:** Add a separate `webos/` app beside the existing Android `app/` module. The webOS UI is a conservative HTML/CSS/JavaScript TV app, backed by a packaged webOS JavaScript service for Xtream requests and local browser storage for config, catalogs, favorites, progress, and last playback.

**Tech Stack:** LG webOS packaged web app, vanilla JavaScript, CSS, native `<video>`, webOS Luna service bridge, Node.js built-in test runner, `ares-*` CLI for packaging/install.

---

## File Structure

Create the webOS project under `webos/` and leave Android code under `app/` untouched.

- Create: `webos/appinfo.json` — webOS application metadata and launch configuration.
- Create: `webos/index.html` — TV app entry point.
- Create: `webos/package.json` — local Node scripts for tests/checks.
- Create: `webos/assets/popcorn-icon.svg` — app icon source/fallback artwork.
- Create: `webos/assets/popcorn-logo.svg` — in-app logo source.
- Create: `webos/css/app.css` — webOS 4-compatible TV styles.
- Create: `webos/js/app.js` — application bootstrap.
- Create: `webos/js/constants.js` — app IDs, storage keys, default labels.
- Create: `webos/js/eventBus.js` — tiny publish/subscribe helper.
- Create: `webos/js/router.js` — screen routing and back stack.
- Create: `webos/js/focusManager.js` — D-pad focus zones.
- Create: `webos/js/remoteKeys.js` — LG remote key normalization.
- Create: `webos/js/sanitize.js` — safe text rendering helpers.
- Create: `webos/js/xtream/urlFactory.js` — Xtream URL construction.
- Create: `webos/js/xtream/normalizer.js` — Xtream DTO normalization.
- Create: `webos/js/xtream/client.js` — UI-side service client.
- Create: `webos/js/storage/storage.js` — localStorage/IndexedDB/in-memory abstraction.
- Create: `webos/js/storage/schema.js` — stored object shapes and migration version.
- Create: `webos/js/library/library.js` — favorites, progress, last playback operations.
- Create: `webos/js/player/player.js` — native video player orchestration.
- Create: `webos/js/screens/configScreen.js` — Xtream setup screen.
- Create: `webos/js/screens/homeScreen.js` — home dashboard.
- Create: `webos/js/screens/liveScreen.js` — live TV categories/channels.
- Create: `webos/js/screens/moviesScreen.js` — VOD categories/items/details.
- Create: `webos/js/screens/seriesScreen.js` — series categories/items/seasons/episodes.
- Create: `webos/js/screens/favoritesScreen.js` — combined favorites.
- Create: `webos/js/screens/continueScreen.js` — continue watching.
- Create: `webos/js/screens/settingsScreen.js` — local settings and clear data.
- Create: `webos/js/screens/playerScreen.js` — full-screen player view.
- Create: `webos/services/xtream/package.json` — packaged JS service metadata.
- Create: `webos/services/xtream/services.json` — webOS service declaration.
- Create: `webos/services/xtream/xtreamService.js` — service entry point.
- Create: `webos/tests/urlFactory.test.mjs` — URL construction tests.
- Create: `webos/tests/normalizer.test.mjs` — normalization tests.
- Create: `webos/tests/storage.test.mjs` — storage/library tests.
- Create: `webos/tests/serviceContract.test.mjs` — service response shape tests.
- Create: `webos/scripts/check.mjs` — validates required files and JSON.
- Create: `webos/scripts/package.sh` — wraps `ares-package`.
- Create: `webos/scripts/install-lg-tv.sh` — wraps `ares-install`/`ares-launch`.
- Modify: `README.md` — add webOS build/install entry point.
- Modify: `docs/development.md` — add webOS validation commands.
- Modify: `docs/architecture.md` — add webOS package map and runtime flow.
- Modify: `docs/deployment/lg-webos.md` — replace planning-only wording with real commands.

## Task 1: webOS Project Shell

**Files:**
- Create: `webos/appinfo.json`
- Create: `webos/index.html`
- Create: `webos/package.json`
- Create: `webos/assets/popcorn-icon.svg`
- Create: `webos/assets/popcorn-logo.svg`
- Create: `webos/css/app.css`
- Create: `webos/js/constants.js`
- Create: `webos/js/app.js`

- [ ] **Step 1: Create `webos/package.json`**

```json
{
  "name": "popcorn-webos",
  "version": "0.1.0",
  "private": true,
  "description": "LG webOS port of Popcorn",
  "scripts": {
    "test": "node --test tests/*.test.mjs",
    "check": "node scripts/check.mjs",
    "package": "./scripts/package.sh",
    "install:lg": "./scripts/install-lg-tv.sh"
  }
}
```

- [ ] **Step 2: Create `webos/appinfo.json`**

Use a conservative metadata file. Keep the ID stable because install/launch commands depend on it.

```json
{
  "id": "com.popcorn.live.webos",
  "version": "0.1.0",
  "vendor": "Popcorn",
  "type": "web",
  "main": "index.html",
  "title": "Popcorn",
  "icon": "assets/popcorn-icon.svg",
  "largeIcon": "assets/popcorn-icon.svg",
  "splashBackground": "#070A10",
  "requiredPermissions": [
    "luna-service2"
  ]
}
```

- [ ] **Step 3: Create the HTML shell**

Add script tags in dependency order. Avoid JavaScript modules for webOS 4 compatibility.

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
      <div class="boot-screen">
        <img class="boot-logo" src="assets/popcorn-logo.svg" alt="Popcorn">
        <p>Chargement...</p>
      </div>
    </div>

    <script src="js/constants.js"></script>
    <script src="js/eventBus.js"></script>
    <script src="js/sanitize.js"></script>
    <script src="js/remoteKeys.js"></script>
    <script src="js/focusManager.js"></script>
    <script src="js/router.js"></script>
    <script src="js/xtream/urlFactory.js"></script>
    <script src="js/xtream/normalizer.js"></script>
    <script src="js/xtream/client.js"></script>
    <script src="js/storage/schema.js"></script>
    <script src="js/storage/storage.js"></script>
    <script src="js/library/library.js"></script>
    <script src="js/player/player.js"></script>
    <script src="js/screens/configScreen.js"></script>
    <script src="js/screens/homeScreen.js"></script>
    <script src="js/screens/liveScreen.js"></script>
    <script src="js/screens/moviesScreen.js"></script>
    <script src="js/screens/seriesScreen.js"></script>
    <script src="js/screens/favoritesScreen.js"></script>
    <script src="js/screens/continueScreen.js"></script>
    <script src="js/screens/settingsScreen.js"></script>
    <script src="js/screens/playerScreen.js"></script>
    <script src="js/app.js"></script>
  </body>
</html>
```

- [ ] **Step 4: Add first-pass TV CSS**

Define base styles only. Later screen tasks can extend this file.

```css
:root {
  --bg: #070A10;
  --panel: #101722;
  --panel-strong: #172232;
  --text: #F5F7FA;
  --muted: #9EABBA;
  --accent: #21D4FD;
  --danger: #FF5C7A;
  --radius: 8px;
  --focus-ring: 0 0 0 4px rgba(33, 212, 253, 0.8);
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
  background: var(--bg);
  color: var(--text);
  font-family: Arial, Helvetica, sans-serif;
}

button,
input {
  font: inherit;
}

.app-shell {
  width: 100vw;
  height: 100vh;
  background: radial-gradient(circle at top left, rgba(33, 212, 253, 0.12), transparent 32%), var(--bg);
}

.boot-screen {
  display: flex;
  width: 100%;
  height: 100%;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 24px;
  color: var(--muted);
  font-size: 28px;
}

.boot-logo {
  width: 280px;
  height: auto;
}

.focusable:focus,
.is-focused {
  outline: none;
  box-shadow: var(--focus-ring);
}
```

- [ ] **Step 5: Add `webos/js/constants.js`**

Use a browser global and CommonJS export for tests.

```javascript
(function (root) {
  var constants = {
    APP_ID: "com.popcorn.live.webos",
    XTREAM_SERVICE: "luna://com.popcorn.live.webos.xtream",
    STORAGE_VERSION: 1,
    STORAGE_KEYS: {
      CONFIG: "popcorn.webos.config",
      USER_LIBRARY: "popcorn.webos.userLibrary",
      CATALOG_CACHE: "popcorn.webos.catalogCache"
    },
    SECTIONS: {
      LIVE: "live",
      MOVIES: "movies",
      SERIES: "series",
      FAVORITES: "favorites",
      CONTINUE: "continue",
      SETTINGS: "settings"
    }
  };

  root.PopcornConstants = constants;
  if (typeof module !== "undefined") {
    module.exports = constants;
  }
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 6: Add `webos/js/app.js` bootstrap**

```javascript
(function (root) {
  function createApp(dependencies) {
    var storage = dependencies.storage;
    var router = dependencies.router;

    function start() {
      return storage.loadConfig().then(function (config) {
        if (!config || !config.baseUrl || !config.username || !config.password) {
          router.replace("config");
          return;
        }
        router.replace("home");
      });
    }

    return { start: start };
  }

  root.PopcornApp = { createApp: createApp };

  if (typeof window !== "undefined") {
    window.addEventListener("load", function () {
      var app = createApp({
        storage: window.PopcornStorage.createStorage(),
        router: window.PopcornRouter.createRouter(document.getElementById("app"))
      });
      app.start();
    });
  }
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 7: Run shell check after Task 13 provides scripts**

Run:

```bash
cd webos
npm run check
```

Expected:

```text
webOS project check passed
```

## Task 2: Xtream URL Factory And Normalizer

**Files:**
- Create: `webos/js/xtream/urlFactory.js`
- Create: `webos/js/xtream/normalizer.js`
- Create: `webos/tests/urlFactory.test.mjs`
- Create: `webos/tests/normalizer.test.mjs`

- [ ] **Step 1: Add failing URL factory tests**

```javascript
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const urlFactory = require("../js/xtream/urlFactory.js");

test("builds Xtream API URLs with trimmed base URL and encoded credentials", () => {
  const factory = urlFactory.createXtreamUrlFactory({
    baseUrl: "https://example.com:8080/",
    username: "user name",
    password: "p@ss"
  });

  assert.equal(
    factory.liveStreamsUrl("12 3"),
    "https://example.com:8080/player_api.php?username=user%20name&password=p%40ss&action=get_live_streams&category_id=12%203"
  );
});

test("builds playback URLs without logging secrets", () => {
  const factory = urlFactory.createXtreamUrlFactory({
    baseUrl: "https://iptv.example",
    username: "u",
    password: "p"
  });

  assert.equal(factory.hlsPlaybackUrl(42), "https://iptv.example/live/u/p/42.m3u8");
  assert.equal(factory.liveTsPlaybackUrl(42), "https://iptv.example/live/u/p/42.ts");
  assert.equal(factory.moviePlaybackUrl(8, ".mkv"), "https://iptv.example/movie/u/p/8.mkv");
  assert.equal(factory.seriesPlaybackUrl("ep 9", "mp4"), "https://iptv.example/series/u/p/ep%209.mp4");
});
```

- [ ] **Step 2: Run tests and verify failure**

Run:

```bash
cd webos
npm test -- tests/urlFactory.test.mjs
```

Expected:

```text
Cannot find module '../js/xtream/urlFactory.js'
```

- [ ] **Step 3: Implement `urlFactory.js`**

```javascript
(function (root) {
  var DEFAULT_MEDIA_EXTENSION = "mp4";

  function encode(value) {
    return encodeURIComponent(String(value == null ? "" : value));
  }

  function cleanExtension(extension) {
    var value = String(extension || "").trim().replace(/^\.+/, "");
    return encode(value || DEFAULT_MEDIA_EXTENSION);
  }

  function createXtreamUrlFactory(config) {
    var cleanBaseUrl = String(config.baseUrl || "").trim().replace(/\/+$/, "");
    var username = encode(config.username);
    var password = encode(config.password);

    function accountInfoUrl() {
      return cleanBaseUrl + "/player_api.php?username=" + username + "&password=" + password;
    }

    function actionUrl(action, categoryId) {
      var url = accountInfoUrl() + "&action=" + encode(action);
      if (categoryId !== undefined && categoryId !== null && String(categoryId).trim() !== "") {
        url += "&category_id=" + encode(categoryId);
      }
      return url;
    }

    return {
      accountInfoUrl: accountInfoUrl,
      liveCategoriesUrl: function () { return accountInfoUrl() + "&action=get_live_categories"; },
      liveStreamsUrl: function (categoryId) { return actionUrl("get_live_streams", categoryId); },
      vodCategoriesUrl: function () { return accountInfoUrl() + "&action=get_vod_categories"; },
      vodStreamsUrl: function (categoryId) { return actionUrl("get_vod_streams", categoryId); },
      vodInfoUrl: function (vodId) { return accountInfoUrl() + "&action=get_vod_info&vod_id=" + encode(vodId); },
      seriesCategoriesUrl: function () { return accountInfoUrl() + "&action=get_series_categories"; },
      seriesUrl: function (categoryId) { return actionUrl("get_series", categoryId); },
      seriesInfoUrl: function (seriesId) { return accountInfoUrl() + "&action=get_series_info&series_id=" + encode(seriesId); },
      hlsPlaybackUrl: function (streamId) { return cleanBaseUrl + "/live/" + username + "/" + password + "/" + encode(streamId) + ".m3u8"; },
      liveTsPlaybackUrl: function (streamId) { return cleanBaseUrl + "/live/" + username + "/" + password + "/" + encode(streamId) + ".ts"; },
      moviePlaybackUrl: function (streamId, extension) { return cleanBaseUrl + "/movie/" + username + "/" + password + "/" + encode(streamId) + "." + cleanExtension(extension); },
      seriesPlaybackUrl: function (episodeId, extension) { return cleanBaseUrl + "/series/" + username + "/" + password + "/" + encode(episodeId) + "." + cleanExtension(extension); }
    };
  }

  var api = { createXtreamUrlFactory: createXtreamUrlFactory };
  root.PopcornXtreamUrlFactory = api;
  if (typeof module !== "undefined") {
    module.exports = api;
  }
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Add normalizer tests**

```javascript
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const normalizer = require("../js/xtream/normalizer.js");

test("normalizes live channels and removes language/quality noise", () => {
  const result = normalizer.normalizeLiveChannels(
    [{ stream_id: 7, name: "FR | TF1 HD", category_id: "1", stream_icon: " https://logo.test/tf1.png " }],
    [{ category_id: "1", category_name: "France HD" }]
  );

  assert.deepEqual(result[0], {
    streamId: 7,
    name: "TF1",
    categoryId: "1",
    streamIcon: "https://logo.test/tf1.png",
    streamType: "live",
    added: null,
    sortOrder: 0
  });
});

test("normalizes series episodes from Xtream season map", () => {
  const details = normalizer.normalizeSeriesDetails({
    info: { name: "Serie", cover: "cover.jpg" },
    episodes: {
      "2": [{ id: "ep-2", episode_num: "3", title: "Episode 3", container_extension: "mkv" }]
    }
  }, { id: 99, name: "Fallback" });

  assert.equal(details.seriesId, 99);
  assert.equal(details.episodes[0].season, 2);
  assert.equal(details.episodes[0].episodeNumber, 3);
  assert.equal(details.episodes[0].containerExtension, "mkv");
});
```

- [ ] **Step 5: Implement `normalizer.js`**

Port the Kotlin rules from `XtreamNormalizer.kt` into JavaScript.

```javascript
(function (root) {
  var DEFAULT_MEDIA_EXTENSION = "mp4";
  var qualityToken = /(?:^|[^A-Z0-9])(?:SD|HD|FHD|FULL\s*HD|UHD|4K|HDR|HEVC|H\.?265|H\.?264|2160P|1080P|720P|50FPS|60FPS)(?:$|[^A-Z0-9])/i;
  var leadingLanguageTags = /^(?:(?:\|\s*(?:FR|FRA|FRENCH|VF|VOSTFR)\s*\|)|(?:[\[\(\{]\s*(?:FR|FRA|FRENCH|VF|VOSTFR)\s*[\]\)\}])|(?:(?:FR|FRA|FRENCH|VF|VOSTFR)\s*[\|\-:/]+))\s*/i;
  var trailingQualityTags = /(?:\s*[\|\-_/]*\s*(?:SD|HD|FHD|FULL\s*HD|UHD|4K|HDR|HEVC|H\.?265|H\.?264|2160P|1080P|720P|50FPS|60FPS))+$/i;
  var trailingTechnicalParentheses = /\s*\([^)]*(?:SD|HD|FHD|FULL\s*HD|UHD|4K|HDR|RESOLUTION|RÉSOLUTION|DOLBY|HEVC|H\.?265|H\.?264|2160P|1080P|720P|50FPS|60FPS)[^)]*\)\s*$/i;

  function asString(value) {
    if (value === undefined || value === null) return "";
    return String(value).trim().replace(/^"|"$/g, "");
  }

  function asInt(value, fallback) {
    var parsed = parseInt(asString(value), 10);
    return Number.isFinite(parsed) ? parsed : fallback;
  }

  function cleanExtension(value) {
    return asString(value).replace(/^\.+/, "") || DEFAULT_MEDIA_EXTENSION;
  }

  function cleanChannelName(rawName, removeVideoQuality) {
    var original = asString(rawName);
    var cleaned = original.replace(leadingLanguageTags, "").replace(trailingTechnicalParentheses, "");
    if (removeVideoQuality) {
      cleaned = cleaned.replace(trailingQualityTags, "");
    }
    cleaned = cleaned.replace(/\s{2,}/g, " ").trim().replace(/^[|\-:/\s]+|[|\-:/\s]+$/g, "");
    return cleaned || original;
  }

  function normalizeLiveCategories(input) {
    return (input || []).map(function (dto, index) {
      return {
        id: asString(dto.category_id),
        name: asString(dto.category_name),
        sortOrder: index
      };
    });
  }

  function normalizeLiveChannels(input, categories) {
    var qualityCategoryIds = {};
    (categories || []).forEach(function (category) {
      if (qualityToken.test(asString(category.category_name))) {
        qualityCategoryIds[asString(category.category_id)] = true;
      }
    });

    return (input || []).map(function (dto, index) {
      var categoryId = asString(dto.category_id);
      var icon = asString(dto.stream_icon);
      return {
        streamId: asInt(dto.stream_id, 0),
        name: cleanChannelName(dto.name, !!qualityCategoryIds[categoryId]),
        categoryId: categoryId,
        streamIcon: icon || null,
        streamType: asString(dto.stream_type) || "live",
        added: asString(dto.added) || null,
        sortOrder: index
      };
    });
  }

  function normalizeMediaCategories(input, kind) {
    return (input || []).map(function (dto, index) {
      return { id: asString(dto.category_id), name: asString(dto.category_name), kind: kind, sortOrder: index };
    });
  }

  function normalizeMovies(input) {
    return (input || []).map(function (dto, index) {
      return {
        id: asInt(dto.stream_id, 0),
        kind: "movies",
        name: cleanChannelName(dto.name, false),
        categoryId: asString(dto.category_id),
        posterUrl: asString(dto.stream_icon) || null,
        plot: null,
        genre: null,
        rating: asString(dto.rating) || null,
        releaseDate: null,
        containerExtension: cleanExtension(dto.container_extension),
        sortOrder: index
      };
    });
  }

  function normalizeSeries(input) {
    return (input || []).map(function (dto, index) {
      return {
        id: asInt(dto.series_id, 0),
        kind: "series",
        name: cleanChannelName(dto.name, false),
        categoryId: asString(dto.category_id),
        posterUrl: asString(dto.cover) || null,
        plot: asString(dto.plot) || null,
        genre: asString(dto.genre) || null,
        rating: asString(dto.rating) || null,
        releaseDate: asString(dto.releaseDate || dto.release_date) || null,
        containerExtension: null,
        sortOrder: index
      };
    });
  }

  function normalizeSeriesDetails(response, fallback) {
    var info = response && response.info ? response.info : {};
    var episodesBySeason = response && response.episodes ? response.episodes : {};
    var episodes = [];
    Object.keys(episodesBySeason).forEach(function (seasonKey) {
      (episodesBySeason[seasonKey] || []).forEach(function (dto, index) {
        var id = asString(dto.id);
        if (!id) return;
        var season = asInt(dto.season, asInt(seasonKey, 0));
        var episodeNumber = asInt(dto.episode_num, index + 1);
        episodes.push({
          id: id,
          title: asString(dto.title) || "Episode " + episodeNumber,
          season: season,
          episodeNumber: episodeNumber,
          containerExtension: cleanExtension(dto.container_extension)
        });
      });
    });
    episodes.sort(function (left, right) {
      return left.season - right.season || left.episodeNumber - right.episodeNumber;
    });
    return {
      seriesId: fallback && fallback.id ? fallback.id : 0,
      name: cleanChannelName(info.name || (fallback && fallback.name) || "Série", false),
      coverUrl: asString(info.cover) || (fallback && fallback.posterUrl) || null,
      plot: asString(info.plot) || (fallback && fallback.plot) || null,
      genre: asString(info.genre) || (fallback && fallback.genre) || null,
      rating: asString(info.rating) || (fallback && fallback.rating) || null,
      releaseDate: asString(info.releaseDate || info.release_date) || (fallback && fallback.releaseDate) || null,
      episodes: episodes
    };
  }

  var api = {
    cleanChannelName: cleanChannelName,
    normalizeLiveCategories: normalizeLiveCategories,
    normalizeLiveChannels: normalizeLiveChannels,
    normalizeMediaCategories: normalizeMediaCategories,
    normalizeMovies: normalizeMovies,
    normalizeSeries: normalizeSeries,
    normalizeSeriesDetails: normalizeSeriesDetails
  };
  root.PopcornXtreamNormalizer = api;
  if (typeof module !== "undefined") {
    module.exports = api;
  }
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 6: Run Xtream tests**

Run:

```bash
cd webos
npm test -- tests/urlFactory.test.mjs tests/normalizer.test.mjs
```

Expected:

```text
pass
```

## Task 3: Packaged Xtream JavaScript Service

**Files:**
- Create: `webos/services/xtream/package.json`
- Create: `webos/services/xtream/services.json`
- Create: `webos/services/xtream/xtreamService.js`
- Create: `webos/js/xtream/client.js`
- Create: `webos/tests/serviceContract.test.mjs`

- [ ] **Step 1: Add service metadata**

Create `webos/services/xtream/package.json`:

```json
{
  "name": "com.popcorn.live.webos.xtream",
  "version": "0.1.0",
  "main": "xtreamService.js"
}
```

Create `webos/services/xtream/services.json`:

```json
[
  {
    "name": "com.popcorn.live.webos.xtream",
    "description": "Popcorn Xtream network service"
  }
]
```

- [ ] **Step 2: Add failing service contract tests**

```javascript
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const service = require("../services/xtream/xtreamService.js");

test("redacts credentials from service errors", async () => {
  const api = service.createServiceApi({
    requestJson: async () => {
      throw new Error("failed https://example.com/player_api.php?username=user&password=secret");
    }
  });

  const response = await api.account({ baseUrl: "https://example.com", username: "user", password: "secret" });

  assert.equal(response.ok, false);
  assert.match(response.error.message, /requete Xtream/i);
  assert.doesNotMatch(JSON.stringify(response), /secret/);
});

test("returns normalized live payload", async () => {
  const api = service.createServiceApi({
    requestJson: async (url) => {
      if (url.includes("get_live_categories")) return [{ category_id: "1", category_name: "France HD" }];
      if (url.includes("get_live_streams")) return [{ stream_id: 7, name: "FR | TF1 HD", category_id: "1" }];
      return { user_info: { auth: 1 } };
    }
  });

  const response = await api.liveCatalog({ baseUrl: "https://example.com", username: "u", password: "p" });

  assert.equal(response.ok, true);
  assert.equal(response.data.channels[0].name, "TF1");
});
```

- [ ] **Step 3: Implement service API with Node-compatible exports**

The webOS runtime uses service callbacks. Tests use `createServiceApi()`.

```javascript
var urlFactory = require("../../js/xtream/urlFactory.js");
var normalizer = require("../../js/xtream/normalizer.js");

function safeError(message) {
  return { ok: false, error: { code: "XTREAM_REQUEST_FAILED", message: message || "La requete Xtream a echoue." } };
}

function createServiceApi(deps) {
  var requestJson = deps.requestJson;

  function withFactory(config) {
    return urlFactory.createXtreamUrlFactory(config || {});
  }

  function wrap(operation) {
    return operation().then(function (data) {
      return { ok: true, data: data };
    }).catch(function () {
      return safeError("La requete Xtream a echoue.");
    });
  }

  return {
    account: function (config) {
      return wrap(function () {
        return requestJson(withFactory(config).accountInfoUrl());
      });
    },
    liveCatalog: function (config) {
      return wrap(function () {
        var factory = withFactory(config);
        return Promise.all([
          requestJson(factory.liveCategoriesUrl()),
          requestJson(factory.liveStreamsUrl())
        ]).then(function (values) {
          return {
            categories: normalizer.normalizeLiveCategories(values[0]),
            channels: normalizer.normalizeLiveChannels(values[1], values[0])
          };
        });
      });
    },
    movieCatalog: function (config, categoryId) {
      return wrap(function () {
        var factory = withFactory(config);
        return Promise.all([
          requestJson(factory.vodCategoriesUrl()),
          requestJson(factory.vodStreamsUrl(categoryId))
        ]).then(function (values) {
          return {
            categories: normalizer.normalizeMediaCategories(values[0], "movies"),
            items: normalizer.normalizeMovies(values[1])
          };
        });
      });
    },
    seriesCatalog: function (config, categoryId) {
      return wrap(function () {
        var factory = withFactory(config);
        return Promise.all([
          requestJson(factory.seriesCategoriesUrl()),
          requestJson(factory.seriesUrl(categoryId))
        ]).then(function (values) {
          return {
            categories: normalizer.normalizeMediaCategories(values[0], "series"),
            items: normalizer.normalizeSeries(values[1])
          };
        });
      });
    },
    seriesInfo: function (config, seriesItem) {
      return wrap(function () {
        var factory = withFactory(config);
        return requestJson(factory.seriesInfoUrl(seriesItem.id)).then(function (response) {
          return normalizer.normalizeSeriesDetails(response, seriesItem);
        });
      });
    }
  };
}

function nodeRequestJson(url) {
  var http = url.indexOf("https://") === 0 ? require("https") : require("http");
  return new Promise(function (resolve, reject) {
    http.get(url, function (response) {
      var body = "";
      response.setEncoding("utf8");
      response.on("data", function (chunk) { body += chunk; });
      response.on("end", function () {
        if (response.statusCode < 200 || response.statusCode >= 300) {
          reject(new Error("HTTP " + response.statusCode));
          return;
        }
        try {
          resolve(JSON.parse(body));
        } catch (error) {
          reject(error);
        }
      });
    }).on("error", reject);
  });
}

module.exports = {
  createServiceApi: createServiceApi,
  nodeRequestJson: nodeRequestJson
};
```

- [ ] **Step 4: Add webOS service bridge code**

Append webOS registration guarded by runtime checks so Node tests still work.

```javascript
if (typeof require !== "undefined" && typeof PalmServiceBridge !== "undefined") {
  var service = new PalmServiceBridge();
  var api = createServiceApi({ requestJson: nodeRequestJson });
  service.register("com.popcorn.live.webos.xtream", {
    account: function (message) {
      api.account(message.payload.config).then(function (result) { message.respond(result); });
    },
    liveCatalog: function (message) {
      api.liveCatalog(message.payload.config).then(function (result) { message.respond(result); });
    },
    movieCatalog: function (message) {
      api.movieCatalog(message.payload.config, message.payload.categoryId).then(function (result) { message.respond(result); });
    },
    seriesCatalog: function (message) {
      api.seriesCatalog(message.payload.config, message.payload.categoryId).then(function (result) { message.respond(result); });
    },
    seriesInfo: function (message) {
      api.seriesInfo(message.payload.config, message.payload.seriesItem).then(function (result) { message.respond(result); });
    }
  });
}
```

Keep `createServiceApi()` as the tested contract. Any SDK-specific webOS registration change belongs only inside the guarded runtime block above.

- [ ] **Step 5: Implement UI-side `client.js`**

```javascript
(function (root) {
  function createXtreamClient(configProvider) {
    function call(method, payload) {
      var config = configProvider();
      var body = Object.assign({}, payload || {}, { config: config });

      if (root.webOS && root.webOS.service && root.PopcornConstants) {
        return new Promise(function (resolve, reject) {
          root.webOS.service.request(root.PopcornConstants.XTREAM_SERVICE + "/" + method, {
            parameters: body,
            onSuccess: function (response) {
              if (response && response.ok === false) reject(response.error);
              else resolve(response.data || response);
            },
            onFailure: function () {
              reject({ code: "SERVICE_UNAVAILABLE", message: "Le service Popcorn est indisponible." });
            }
          });
        });
      }

      return Promise.reject({ code: "SERVICE_UNAVAILABLE", message: "Le service Popcorn est indisponible." });
    }

    return {
      account: function () { return call("account"); },
      liveCatalog: function () { return call("liveCatalog"); },
      movieCatalog: function (categoryId) { return call("movieCatalog", { categoryId: categoryId }); },
      seriesCatalog: function (categoryId) { return call("seriesCatalog", { categoryId: categoryId }); },
      seriesInfo: function (seriesItem) { return call("seriesInfo", { seriesItem: seriesItem }); }
    };
  }

  root.PopcornXtreamClient = { createXtreamClient: createXtreamClient };
  if (typeof module !== "undefined") {
    module.exports = { createXtreamClient: createXtreamClient };
  }
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 6: Run service tests**

Run:

```bash
cd webos
npm test -- tests/serviceContract.test.mjs
```

Expected:

```text
pass
```

## Task 4: Storage And User Library

**Files:**
- Create: `webos/js/storage/schema.js`
- Create: `webos/js/storage/storage.js`
- Create: `webos/js/library/library.js`
- Create: `webos/tests/storage.test.mjs`

- [ ] **Step 1: Add storage/library tests**

```javascript
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const storageModule = require("../js/storage/storage.js");
const libraryModule = require("../js/library/library.js");

test("saves and loads config without changing values", async () => {
  const storage = storageModule.createMemoryStorage();
  await storage.saveConfig({ baseUrl: "https://x.test/", username: "u", password: "p" });

  assert.deepEqual(await storage.loadConfig(), { baseUrl: "https://x.test/", username: "u", password: "p" });
});

test("toggles favorites and stores playback progress", async () => {
  const storage = storageModule.createMemoryStorage();
  const library = libraryModule.createLibrary(storage, () => 1000);

  await library.toggleFavorite({ kind: "live", itemId: "7", title: "TF1", imageUrl: null });
  await library.saveProgress({ kind: "movies", itemId: "8", parentId: null, title: "Film", imageUrl: null, containerExtension: "mp4", positionMillis: 5000, durationMillis: 10000 });

  const state = await storage.loadUserLibrary();
  assert.equal(state.favorites.length, 1);
  assert.equal(state.progress[0].positionMillis, 5000);
  assert.equal(state.progress[0].updatedAtMillis, 1000);
});
```

- [ ] **Step 2: Implement schema defaults**

```javascript
(function (root) {
  function defaultUserLibrary() {
    return {
      version: 1,
      favorites: [],
      progress: [],
      lastPlayback: null
    };
  }

  function defaultCatalogCache() {
    return {
      version: 1,
      live: { categories: [], channels: [], updatedAtMillis: 0 },
      movies: { categories: [], items: [], updatedAtMillis: 0 },
      series: { categories: [], items: [], detailsById: {}, updatedAtMillis: 0 }
    };
  }

  var api = { defaultUserLibrary: defaultUserLibrary, defaultCatalogCache: defaultCatalogCache };
  root.PopcornStorageSchema = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 3: Implement memory and browser storage**

```javascript
(function (root) {
  var schema = root.PopcornStorageSchema || (typeof require !== "undefined" ? require("./schema.js") : null);
  var constants = root.PopcornConstants || (typeof require !== "undefined" ? require("../constants.js") : null);

  function parseJson(value, fallback) {
    if (!value) return fallback;
    try { return JSON.parse(value); } catch (error) { return fallback; }
  }

  function createMemoryStorage() {
    var config = null;
    var userLibrary = schema.defaultUserLibrary();
    var catalogCache = schema.defaultCatalogCache();
    return {
      loadConfig: function () { return Promise.resolve(config); },
      saveConfig: function (value) { config = Object.assign({}, value); return Promise.resolve(); },
      clearConfig: function () { config = null; return Promise.resolve(); },
      loadUserLibrary: function () { return Promise.resolve(JSON.parse(JSON.stringify(userLibrary))); },
      saveUserLibrary: function (value) { userLibrary = JSON.parse(JSON.stringify(value)); return Promise.resolve(); },
      loadCatalogCache: function () { return Promise.resolve(JSON.parse(JSON.stringify(catalogCache))); },
      saveCatalogCache: function (value) { catalogCache = JSON.parse(JSON.stringify(value)); return Promise.resolve(); },
      clearAll: function () { config = null; userLibrary = schema.defaultUserLibrary(); catalogCache = schema.defaultCatalogCache(); return Promise.resolve(); }
    };
  }

  function createLocalStorageAdapter(localStorage) {
    return {
      loadConfig: function () { return Promise.resolve(parseJson(localStorage.getItem(constants.STORAGE_KEYS.CONFIG), null)); },
      saveConfig: function (value) { localStorage.setItem(constants.STORAGE_KEYS.CONFIG, JSON.stringify(value)); return Promise.resolve(); },
      clearConfig: function () { localStorage.removeItem(constants.STORAGE_KEYS.CONFIG); return Promise.resolve(); },
      loadUserLibrary: function () { return Promise.resolve(parseJson(localStorage.getItem(constants.STORAGE_KEYS.USER_LIBRARY), schema.defaultUserLibrary())); },
      saveUserLibrary: function (value) { localStorage.setItem(constants.STORAGE_KEYS.USER_LIBRARY, JSON.stringify(value)); return Promise.resolve(); },
      loadCatalogCache: function () { return Promise.resolve(parseJson(localStorage.getItem(constants.STORAGE_KEYS.CATALOG_CACHE), schema.defaultCatalogCache())); },
      saveCatalogCache: function (value) { localStorage.setItem(constants.STORAGE_KEYS.CATALOG_CACHE, JSON.stringify(value)); return Promise.resolve(); },
      clearAll: function () {
        localStorage.removeItem(constants.STORAGE_KEYS.CONFIG);
        localStorage.removeItem(constants.STORAGE_KEYS.USER_LIBRARY);
        localStorage.removeItem(constants.STORAGE_KEYS.CATALOG_CACHE);
        return Promise.resolve();
      }
    };
  }

  function createStorage() {
    try {
      if (root.localStorage) return createLocalStorageAdapter(root.localStorage);
    } catch (error) {}
    return createMemoryStorage();
  }

  var api = { createStorage: createStorage, createMemoryStorage: createMemoryStorage };
  root.PopcornStorage = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Implement library operations**

```javascript
(function (root) {
  function sameFavorite(left, right) {
    return left.kind === right.kind && left.itemId === right.itemId;
  }

  function createLibrary(storage, now) {
    function currentTime() {
      return now ? now() : Date.now();
    }

    return {
      toggleFavorite: function (favorite) {
        return storage.loadUserLibrary().then(function (state) {
          var exists = state.favorites.some(function (item) { return sameFavorite(item, favorite); });
          state.favorites = exists
            ? state.favorites.filter(function (item) { return !sameFavorite(item, favorite); })
            : state.favorites.concat([Object.assign({}, favorite, { updatedAtMillis: currentTime() })]);
          return storage.saveUserLibrary(state).then(function () { return !exists; });
        });
      },
      saveProgress: function (progress) {
        return storage.loadUserLibrary().then(function (state) {
          var next = Object.assign({}, progress, { updatedAtMillis: currentTime() });
          state.progress = state.progress.filter(function (item) {
            return !(item.kind === next.kind && item.itemId === next.itemId && item.parentId === next.parentId);
          });
          state.progress.unshift(next);
          state.progress = state.progress.slice(0, 100);
          return storage.saveUserLibrary(state);
        });
      },
      saveLastPlayback: function (item) {
        return storage.loadUserLibrary().then(function (state) {
          state.lastPlayback = Object.assign({}, item, { updatedAtMillis: currentTime() });
          return storage.saveUserLibrary(state);
        });
      }
    };
  }

  var api = { createLibrary: createLibrary };
  root.PopcornLibrary = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 5: Run storage tests**

Run:

```bash
cd webos
npm test -- tests/storage.test.mjs
```

Expected:

```text
pass
```

## Task 5: Router, Remote Keys, And Focus Manager

**Files:**
- Create: `webos/js/eventBus.js`
- Create: `webos/js/router.js`
- Create: `webos/js/remoteKeys.js`
- Create: `webos/js/focusManager.js`
- Create: `webos/js/sanitize.js`
- Modify: `webos/css/app.css`

- [ ] **Step 1: Implement safe text rendering**

```javascript
(function (root) {
  function escapeHtml(value) {
    return String(value == null ? "" : value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#039;");
  }

  var api = { escapeHtml: escapeHtml };
  root.PopcornSanitize = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 2: Implement event bus**

```javascript
(function (root) {
  function createEventBus() {
    var listeners = {};
    return {
      on: function (eventName, listener) {
        listeners[eventName] = listeners[eventName] || [];
        listeners[eventName].push(listener);
        return function () {
          listeners[eventName] = (listeners[eventName] || []).filter(function (item) { return item !== listener; });
        };
      },
      emit: function (eventName, payload) {
        (listeners[eventName] || []).slice().forEach(function (listener) { listener(payload); });
      }
    };
  }
  root.PopcornEventBus = { createEventBus: createEventBus };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 3: Implement remote key normalization**

```javascript
(function (root) {
  var KEY_MAP = {
    13: "OK",
    37: "LEFT",
    38: "UP",
    39: "RIGHT",
    40: "DOWN",
    461: "BACK",
    27: "BACK",
    415: "PLAY",
    19: "PAUSE",
    413: "STOP"
  };

  function normalizeKey(event) {
    return KEY_MAP[event.keyCode] || event.key || null;
  }

  root.PopcornRemoteKeys = { normalizeKey: normalizeKey };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 4: Implement focus manager**

```javascript
(function (root) {
  function createFocusManager(container) {
    var current = null;

    function items() {
      return Array.prototype.slice.call(container.querySelectorAll("[data-focusable='true']"))
        .filter(function (node) { return node.offsetParent !== null; });
    }

    function focus(node) {
      if (!node) return;
      if (current) current.classList.remove("is-focused");
      current = node;
      current.classList.add("is-focused");
      if (current.focus) current.focus();
      if (current.scrollIntoView) current.scrollIntoView({ block: "nearest", inline: "nearest" });
    }

    function focusFirst() {
      focus(items()[0]);
    }

    function move(delta) {
      var list = items();
      if (!list.length) return;
      var index = Math.max(0, list.indexOf(current));
      focus(list[(index + delta + list.length) % list.length]);
    }

    function handleKey(key) {
      if (key === "RIGHT" || key === "DOWN") move(1);
      if (key === "LEFT" || key === "UP") move(-1);
      if (key === "OK" && current) current.click();
    }

    return { focus: focus, focusFirst: focusFirst, handleKey: handleKey };
  }

  root.PopcornFocusManager = { createFocusManager: createFocusManager };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 5: Implement router**

```javascript
(function (root) {
  function createRouter(container) {
    var screens = {};
    var stack = [];
    var activeScreen = null;

    function register(name, screen) {
      screens[name] = screen;
    }

    function render(name, params, replace) {
      var screen = screens[name];
      if (!screen) {
        container.innerHTML = "<div class='screen error-screen'><h1>Erreur</h1><p>Ecran introuvable.</p></div>";
        return;
      }
      if (activeScreen && activeScreen.destroy) activeScreen.destroy();
      if (!replace && stack.length) stack.push({ name: name, params: params || {} });
      if (replace) stack = [{ name: name, params: params || {} }];
      activeScreen = screen.mount(container, params || {});
    }

    return {
      register: register,
      push: function (name, params) { render(name, params, false); },
      replace: function (name, params) { render(name, params, true); },
      back: function () {
        if (stack.length > 1) {
          stack.pop();
          var previous = stack[stack.length - 1];
          render(previous.name, previous.params, true);
        }
      }
    };
  }

  root.PopcornRouter = { createRouter: createRouter };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 6: Wire document keydown in `app.js`**

Update the bootstrap so all screens receive remote navigation.

```javascript
document.addEventListener("keydown", function (event) {
  var key = window.PopcornRemoteKeys.normalizeKey(event);
  if (key && window.PopcornRuntime && window.PopcornRuntime.focusManager) {
    window.PopcornRuntime.focusManager.handleKey(key);
  }
});
```

- [ ] **Step 7: Run local check**

Run:

```bash
cd webos
npm run check
```

Expected:

```text
webOS project check passed
```

## Task 6: Configuration Screen

**Files:**
- Create: `webos/js/screens/configScreen.js`
- Modify: `webos/js/app.js`
- Modify: `webos/css/app.css`

- [ ] **Step 1: Implement configuration screen**

```javascript
(function (root) {
  function mount(container, deps) {
    var storage = deps.storage;
    var clientFactory = deps.clientFactory;
    container.innerHTML = [
      "<main class='config-screen screen'>",
      "  <section class='config-panel'>",
      "    <img class='screen-logo' src='assets/popcorn-logo.svg' alt='Popcorn'>",
      "    <h1>Connexion Xtream</h1>",
      "    <label>URL du serveur<input data-field='baseUrl' data-focusable='true' class='text-input' type='text' placeholder='https://example.com:8080'></label>",
      "    <label>Utilisateur<input data-field='username' data-focusable='true' class='text-input' type='text'></label>",
      "    <label>Mot de passe<input data-field='password' data-focusable='true' class='text-input' type='password'></label>",
      "    <p class='form-error' data-role='error'></p>",
      "    <button data-action='save' data-focusable='true' class='primary-button'>Enregistrer</button>",
      "  </section>",
      "</main>"
    ].join("");

    var errorNode = container.querySelector("[data-role='error']");
    var saveButton = container.querySelector("[data-action='save']");

    saveButton.addEventListener("click", function () {
      var config = {
        baseUrl: container.querySelector("[data-field='baseUrl']").value.trim(),
        username: container.querySelector("[data-field='username']").value.trim(),
        password: container.querySelector("[data-field='password']").value
      };
      if (!config.baseUrl || !config.username || !config.password) {
        errorNode.textContent = "Tous les champs sont obligatoires.";
        return;
      }
      var client = clientFactory(function () { return config; });
      client.account().then(function () {
        return storage.saveConfig(config);
      }).then(function () {
        root.PopcornRuntime.router.replace("home");
      }).catch(function () {
        errorNode.textContent = "Connexion impossible. Verifie les informations.";
      });
    });

    root.PopcornRuntime.focusManager.focusFirst();
    return { destroy: function () {} };
  }

  root.PopcornConfigScreen = { mount: mount };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 2: Register screen in `app.js`**

After creating router/storage/client dependencies:

```javascript
router.register("config", {
  mount: function (container) {
    return window.PopcornConfigScreen.mount(container, {
      storage: storage,
      clientFactory: window.PopcornXtreamClient.createXtreamClient
    });
  }
});
```

- [ ] **Step 3: Add CSS for forms**

```css
.config-screen {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
}

.config-panel {
  width: 720px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.screen-logo {
  width: 220px;
  height: auto;
}

.text-input {
  width: 100%;
  margin-top: 8px;
  padding: 18px 20px;
  border: 2px solid #25354A;
  border-radius: var(--radius);
  color: var(--text);
  background: #0E1520;
}

.primary-button {
  padding: 18px 24px;
  border: 0;
  border-radius: var(--radius);
  color: #041018;
  background: var(--accent);
}

.form-error {
  min-height: 32px;
  color: var(--danger);
}
```

- [ ] **Step 4: Manually validate in browser**

Run:

```bash
open webos/index.html
```

Expected: configuration screen appears and all fields can receive focus.

## Task 7: Home Shell And Navigation

**Files:**
- Create: `webos/js/screens/homeScreen.js`
- Modify: `webos/js/app.js`
- Modify: `webos/css/app.css`

- [ ] **Step 1: Implement home screen**

```javascript
(function (root) {
  var sections = [
    { id: "live", label: "TV" },
    { id: "movies", label: "Films" },
    { id: "series", label: "Séries" },
    { id: "favorites", label: "Favoris" },
    { id: "continue", label: "Reprendre" },
    { id: "settings", label: "Réglages" }
  ];

  function mount(container) {
    container.innerHTML = [
      "<main class='home-screen screen'>",
      "  <header class='top-bar'><img src='assets/popcorn-logo.svg' alt='Popcorn'><span>Popcorn</span></header>",
      "  <section class='home-grid'>",
      sections.map(function (section) {
        return "<button class='home-tile' data-section='" + section.id + "' data-focusable='true'>" + section.label + "</button>";
      }).join(""),
      "  </section>",
      "</main>"
    ].join("");

    Array.prototype.forEach.call(container.querySelectorAll("[data-section]"), function (button) {
      button.addEventListener("click", function () {
        root.PopcornRuntime.router.push(button.getAttribute("data-section"));
      });
    });

    root.PopcornRuntime.focusManager.focusFirst();
    return { destroy: function () {} };
  }

  root.PopcornHomeScreen = { mount: mount };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 2: Register the home screen**

```javascript
router.register("home", { mount: window.PopcornHomeScreen.mount });
```

- [ ] **Step 3: Add home styles**

```css
.home-screen {
  padding: 64px 80px;
}

.top-bar {
  display: flex;
  align-items: center;
  gap: 18px;
  font-size: 34px;
  font-weight: 700;
}

.top-bar img {
  width: 72px;
  height: 72px;
}

.home-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 24px;
  margin-top: 72px;
}

.home-tile {
  height: 180px;
  border: 1px solid #223145;
  border-radius: var(--radius);
  color: var(--text);
  background: var(--panel);
  font-size: 34px;
  text-align: left;
  padding: 32px;
}
```

- [ ] **Step 4: Validate D-pad-style movement**

Open `webos/index.html`, save a fake config through DevTools localStorage, reload, and verify Home opens.

Expected: focus moves across all six tiles and OK opens a section.

## Task 8: Live TV Screen

**Files:**
- Create: `webos/js/screens/liveScreen.js`
- Modify: `webos/js/app.js`
- Modify: `webos/css/app.css`

- [ ] **Step 1: Implement live screen with cache-first loading**

```javascript
(function (root) {
  var esc = function (value) { return root.PopcornSanitize.escapeHtml(value); };

  function mount(container, deps) {
    var storage = deps.storage;
    var client = deps.client;
    var state = { categories: [], channels: [], selectedCategoryId: null, error: null };

    function visibleChannels() {
      return state.channels.filter(function (channel) {
        return !state.selectedCategoryId || channel.categoryId === state.selectedCategoryId;
      });
    }

    function render() {
      container.innerHTML = [
        "<main class='catalog-screen screen'>",
        "  <aside class='category-rail'>",
        "    <button data-back='true' data-focusable='true' class='nav-button'>Accueil</button>",
        state.categories.map(function (category) {
          return "<button data-category='" + esc(category.id) + "' data-focusable='true' class='category-button'>" + esc(category.name) + "</button>";
        }).join(""),
        "  </aside>",
        "  <section class='catalog-content'>",
        "    <header class='catalog-header'><h1>TV</h1><button data-refresh='true' data-focusable='true'>Actualiser</button></header>",
        state.error ? "<p class='inline-error'>" + esc(state.error) + "</p>" : "",
        "    <div class='item-grid'>",
        visibleChannels().map(function (channel) {
          return "<button class='content-card' data-channel='" + channel.streamId + "' data-focusable='true'><span>" + esc(channel.name) + "</span></button>";
        }).join(""),
        "    </div>",
        "  </section>",
        "</main>"
      ].join("");

      Array.prototype.forEach.call(container.querySelectorAll("[data-category]"), function (button) {
        button.addEventListener("click", function () {
          state.selectedCategoryId = button.getAttribute("data-category");
          render();
        });
      });
      Array.prototype.forEach.call(container.querySelectorAll("[data-channel]"), function (button) {
        button.addEventListener("click", function () {
          var id = parseInt(button.getAttribute("data-channel"), 10);
          var channel = state.channels.filter(function (item) { return item.streamId === id; })[0];
          root.PopcornRuntime.router.push("player", { kind: "live", item: channel });
        });
      });
      container.querySelector("[data-back='true']").addEventListener("click", function () { root.PopcornRuntime.router.replace("home"); });
      container.querySelector("[data-refresh='true']").addEventListener("click", refresh);
      root.PopcornRuntime.focusManager.focusFirst();
    }

    function applyCatalog(catalog) {
      state.categories = catalog.categories || [];
      state.channels = catalog.channels || [];
      state.selectedCategoryId = state.categories[0] && state.categories[0].id;
      render();
    }

    function refresh() {
      return client.liveCatalog().then(function (catalog) {
        return storage.loadCatalogCache().then(function (cache) {
          cache.live = { categories: catalog.categories, channels: catalog.channels, updatedAtMillis: Date.now() };
          return storage.saveCatalogCache(cache).then(function () { applyCatalog(catalog); });
        });
      }).catch(function () {
        state.error = "Actualisation impossible. Le cache reste affiché.";
        render();
      });
    }

    storage.loadCatalogCache().then(function (cache) {
      applyCatalog(cache.live || { categories: [], channels: [] });
      refresh();
    });

    render();
    return { destroy: function () {} };
  }

  root.PopcornLiveScreen = { mount: mount };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 2: Register live screen**

```javascript
router.register("live", {
  mount: function (container) {
    return window.PopcornLiveScreen.mount(container, {
      storage: storage,
      client: xtreamClient
    });
  }
});
```

- [ ] **Step 3: Add catalog styles**

```css
.catalog-screen {
  display: grid;
  grid-template-columns: 360px 1fr;
  height: 100%;
}

.category-rail {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 48px 24px;
  background: rgba(10, 16, 26, 0.94);
  overflow: hidden;
}

.category-button,
.nav-button {
  min-height: 58px;
  border: 0;
  border-radius: var(--radius);
  color: var(--text);
  background: transparent;
  text-align: left;
  padding: 0 18px;
}

.catalog-content {
  padding: 48px;
  overflow: hidden;
}

.catalog-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.item-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 18px;
  margin-top: 24px;
}

.content-card {
  min-height: 128px;
  border: 1px solid #223145;
  border-radius: var(--radius);
  color: var(--text);
  background: var(--panel);
  text-align: left;
  padding: 18px;
}
```

- [ ] **Step 4: Manual live validation**

On TV after install:

```text
Open Popcorn -> TV -> wait for categories -> select a channel -> player opens
```

Expected: the channel item reaches the player screen with `kind: "live"`.

## Task 9: Movies Screen

**Files:**
- Create: `webos/js/screens/moviesScreen.js`
- Modify: `webos/js/app.js`
- Modify: `webos/css/app.css`

- [ ] **Step 1: Implement movies list and detail**

Create `webos/js/screens/moviesScreen.js` with this screen implementation.

```javascript
(function (root) {
  function mount(container, deps) {
    var storage = deps.storage;
    var client = deps.client;
    var state = { categories: [], items: [], selectedCategoryId: null, selectedItem: null, error: null };

    function render() {
      var esc = root.PopcornSanitize.escapeHtml;
      var items = state.items.filter(function (item) { return !state.selectedCategoryId || item.categoryId === state.selectedCategoryId; });
      container.innerHTML = [
        "<main class='catalog-screen screen'>",
        "  <aside class='category-rail'><button data-back='true' data-focusable='true' class='nav-button'>Accueil</button>",
        state.categories.map(function (category) { return "<button data-category='" + esc(category.id) + "' data-focusable='true' class='category-button'>" + esc(category.name) + "</button>"; }).join(""),
        "  </aside>",
        "  <section class='catalog-content'><header class='catalog-header'><h1>Films</h1><button data-refresh='true' data-focusable='true'>Actualiser</button></header>",
        state.error ? "<p class='inline-error'>" + esc(state.error) + "</p>" : "",
        "  <div class='item-grid'>",
        items.map(function (item) { return "<button class='content-card poster-card' data-movie='" + item.id + "' data-focusable='true'><span>" + esc(item.name) + "</span></button>"; }).join(""),
        "  </div></section>",
        "</main>"
      ].join("");

      Array.prototype.forEach.call(container.querySelectorAll("[data-category]"), function (button) {
        button.addEventListener("click", function () { state.selectedCategoryId = button.getAttribute("data-category"); loadCategory(); });
      });
      Array.prototype.forEach.call(container.querySelectorAll("[data-movie]"), function (button) {
        button.addEventListener("click", function () {
          var id = parseInt(button.getAttribute("data-movie"), 10);
          var item = state.items.filter(function (candidate) { return candidate.id === id; })[0];
          root.PopcornRuntime.router.push("player", { kind: "movies", item: item });
        });
      });
      container.querySelector("[data-back='true']").addEventListener("click", function () { root.PopcornRuntime.router.replace("home"); });
      container.querySelector("[data-refresh='true']").addEventListener("click", loadCategory);
      root.PopcornRuntime.focusManager.focusFirst();
    }

    function applyCatalog(catalog) {
      state.categories = catalog.categories || state.categories;
      state.items = catalog.items || [];
      state.selectedCategoryId = state.selectedCategoryId || (state.categories[0] && state.categories[0].id);
      render();
    }

    function loadCategory() {
      return client.movieCatalog(state.selectedCategoryId).then(function (catalog) {
        return storage.loadCatalogCache().then(function (cache) {
          cache.movies = { categories: catalog.categories, items: catalog.items, updatedAtMillis: Date.now() };
          return storage.saveCatalogCache(cache).then(function () { applyCatalog(catalog); });
        });
      }).catch(function () {
        state.error = "Chargement des films impossible.";
        render();
      });
    }

    storage.loadCatalogCache().then(function (cache) {
      applyCatalog(cache.movies || { categories: [], items: [] });
      loadCategory();
    });
    render();
    return { destroy: function () {} };
  }
  root.PopcornMoviesScreen = { mount: mount };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 2: Register movies screen**

```javascript
router.register("movies", {
  mount: function (container) {
    return window.PopcornMoviesScreen.mount(container, {
      storage: storage,
      client: xtreamClient
    });
  }
});
```

- [ ] **Step 3: Manual validation**

Expected: `Films` loads categories, selecting a film opens player with `kind: "movies"` and a `containerExtension`.

## Task 10: Series Screen

**Files:**
- Create: `webos/js/screens/seriesScreen.js`
- Modify: `webos/js/app.js`
- Modify: `webos/css/app.css`

- [ ] **Step 1: Implement series categories, details, and episode selection**

Create `webos/js/screens/seriesScreen.js` with this screen implementation.

```javascript
(function (root) {
  var esc = function (value) { return root.PopcornSanitize.escapeHtml(value); };

  function groupEpisodes(details) {
    var bySeason = {};
    (details.episodes || []).forEach(function (episode) {
      bySeason[episode.season] = bySeason[episode.season] || [];
      bySeason[episode.season].push(episode);
    });
    return bySeason;
  }

  function renderEpisodes(details) {
    var bySeason = groupEpisodes(details);
    return Object.keys(bySeason).map(function (season) {
      return [
        "<section class='season-block'>",
        "<h2>Saison " + esc(season) + "</h2>",
        bySeason[season].map(function (episode) {
          return "<button class='episode-row' data-episode='" + esc(episode.id) + "' data-focusable='true'>Episode " + episode.episodeNumber + " - " + esc(episode.title) + "</button>";
        }).join(""),
        "</section>"
      ].join("");
    }).join("");
  }

  function mount(container, deps) {
    var storage = deps.storage;
    var client = deps.client;
    var state = { categories: [], items: [], details: null, selectedCategoryId: null, selectedSeries: null, error: null };

    function visibleItems() {
      return state.items.filter(function (item) {
        return !state.selectedCategoryId || item.categoryId === state.selectedCategoryId;
      });
    }

    function renderList() {
      container.innerHTML = [
        "<main class='catalog-screen screen'>",
        "  <aside class='category-rail'><button data-back='true' data-focusable='true' class='nav-button'>Accueil</button>",
        state.categories.map(function (category) {
          return "<button data-category='" + esc(category.id) + "' data-focusable='true' class='category-button'>" + esc(category.name) + "</button>";
        }).join(""),
        "  </aside>",
        "  <section class='catalog-content'><header class='catalog-header'><h1>Séries</h1><button data-refresh='true' data-focusable='true'>Actualiser</button></header>",
        state.error ? "<p class='inline-error'>" + esc(state.error) + "</p>" : "",
        "  <div class='item-grid'>",
        visibleItems().map(function (item) {
          return "<button class='content-card poster-card' data-series='" + item.id + "' data-focusable='true'><span>" + esc(item.name) + "</span></button>";
        }).join(""),
        "  </div></section>",
        "</main>"
      ].join("");

      Array.prototype.forEach.call(container.querySelectorAll("[data-category]"), function (button) {
        button.addEventListener("click", function () {
          state.selectedCategoryId = button.getAttribute("data-category");
          loadCategory();
        });
      });
      Array.prototype.forEach.call(container.querySelectorAll("[data-series]"), function (button) {
        button.addEventListener("click", function () {
          var id = parseInt(button.getAttribute("data-series"), 10);
          var item = state.items.filter(function (candidate) { return candidate.id === id; })[0];
          loadDetails(item);
        });
      });
      container.querySelector("[data-back='true']").addEventListener("click", function () { root.PopcornRuntime.router.replace("home"); });
      container.querySelector("[data-refresh='true']").addEventListener("click", loadCategory);
      root.PopcornRuntime.focusManager.focusFirst();
    }

    function renderDetails() {
      var details = state.details;
      container.innerHTML = [
        "<main class='details-screen screen'>",
        "  <header class='catalog-header'><button data-list='true' data-focusable='true'>Séries</button><h1>" + esc(details.name) + "</h1></header>",
        details.plot ? "<p class='details-plot'>" + esc(details.plot) + "</p>" : "",
        "  <section class='episode-list'>",
        renderEpisodes(details),
        "  </section>",
        "</main>"
      ].join("");
      container.querySelector("[data-list='true']").addEventListener("click", renderList);
      Array.prototype.forEach.call(container.querySelectorAll("[data-episode]"), function (button) {
        button.addEventListener("click", function () {
          var episodeId = button.getAttribute("data-episode");
          var episode = details.episodes.filter(function (candidate) { return candidate.id === episodeId; })[0];
          root.PopcornRuntime.router.push("player", { kind: "series", parent: details, item: episode });
        });
      });
      root.PopcornRuntime.focusManager.focusFirst();
    }

    function applyCatalog(catalog) {
      state.categories = catalog.categories || state.categories;
      state.items = catalog.items || [];
      state.selectedCategoryId = state.selectedCategoryId || (state.categories[0] && state.categories[0].id);
      renderList();
    }

    function loadCategory() {
      return client.seriesCatalog(state.selectedCategoryId).then(function (catalog) {
        return storage.loadCatalogCache().then(function (cache) {
          cache.series = cache.series || { categories: [], items: [], detailsById: {}, updatedAtMillis: 0 };
          cache.series.categories = catalog.categories;
          cache.series.items = catalog.items;
          cache.series.updatedAtMillis = Date.now();
          return storage.saveCatalogCache(cache).then(function () { applyCatalog(catalog); });
        });
      }).catch(function () {
        state.error = "Chargement des séries impossible.";
        renderList();
      });
    }

    function loadDetails(item) {
      state.selectedSeries = item;
      return client.seriesInfo(item).then(function (details) {
        state.details = details;
        return storage.loadCatalogCache().then(function (cache) {
          cache.series = cache.series || { categories: [], items: [], detailsById: {}, updatedAtMillis: 0 };
          cache.series.detailsById = cache.series.detailsById || {};
          cache.series.detailsById[String(item.id)] = details;
          return storage.saveCatalogCache(cache).then(renderDetails);
        });
      }).catch(function () {
        state.error = "Chargement des épisodes impossible.";
        renderList();
      });
    }

    storage.loadCatalogCache().then(function (cache) {
      applyCatalog(cache.series || { categories: [], items: [], detailsById: {} });
      loadCategory();
    });
    renderList();
    return { destroy: function () {} };
  }

  root.PopcornSeriesScreen = { mount: mount };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 2: Register series screen**

```javascript
router.register("series", {
  mount: function (container) {
    return window.PopcornSeriesScreen.mount(container, {
      storage: storage,
      client: xtreamClient
    });
  }
});
```

- [ ] **Step 3: Add episode list styles**

```css
.details-screen {
  height: 100%;
  padding: 48px;
  overflow: hidden;
}

.details-plot {
  max-width: 1100px;
  color: var(--muted);
  font-size: 24px;
  line-height: 1.35;
}

.episode-list {
  margin-top: 28px;
  height: calc(100vh - 220px);
  overflow: hidden;
}

.season-block {
  margin-bottom: 28px;
}

.episode-row {
  display: block;
  width: 100%;
  min-height: 64px;
  margin-bottom: 10px;
  border: 1px solid #223145;
  border-radius: var(--radius);
  color: var(--text);
  background: var(--panel);
  text-align: left;
  padding: 0 20px;
}
```

- [ ] **Step 4: Manual validation**

Expected: `Séries` loads series, selecting one shows seasons, selecting an episode opens player with `kind: "series"`.

## Task 11: Favorites, Continue Watching, And Settings

**Files:**
- Create: `webos/js/screens/favoritesScreen.js`
- Create: `webos/js/screens/continueScreen.js`
- Create: `webos/js/screens/settingsScreen.js`
- Modify: `webos/js/screens/liveScreen.js`
- Modify: `webos/js/screens/moviesScreen.js`
- Modify: `webos/js/screens/seriesScreen.js`
- Modify: `webos/js/app.js`
- Modify: `webos/css/app.css`

- [ ] **Step 1: Add favorite actions to content cards**

Add a second button/action in live, movies, and series detail cards:

```html
<button class="favorite-button" data-favorite="true" data-focusable="true">Favori</button>
```

Click handler:

```javascript
library.toggleFavorite({
  kind: kind,
  itemId: String(item.id || item.streamId),
  title: item.name || item.title,
  imageUrl: item.posterUrl || item.streamIcon || item.coverUrl || null,
  payload: item
});
```

- [ ] **Step 2: Implement favorites screen**

```javascript
(function (root) {
  function mount(container, deps) {
    deps.storage.loadUserLibrary().then(function (state) {
      var esc = root.PopcornSanitize.escapeHtml;
      container.innerHTML = [
        "<main class='list-screen screen'><header><button data-back='true' data-focusable='true'>Accueil</button><h1>Favoris</h1></header>",
        "<section class='vertical-list'>",
        state.favorites.map(function (item) {
          return "<button class='list-row' data-index='" + item.itemId + "' data-focusable='true'>" + esc(item.title) + "</button>";
        }).join("") || "<p>Aucun favori.</p>",
        "</section></main>"
      ].join("");
      container.querySelector("[data-back='true']").addEventListener("click", function () { root.PopcornRuntime.router.replace("home"); });
      root.PopcornRuntime.focusManager.focusFirst();
    });
    return { destroy: function () {} };
  }
  root.PopcornFavoritesScreen = { mount: mount };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 3: Implement continue screen**

Render `state.lastPlayback` first, then `state.progress`.

```javascript
var rows = [];
if (state.lastPlayback) rows.push(state.lastPlayback);
rows = rows.concat(state.progress || []);
```

Each row opens the player using the stored `payload` when present. If payload is missing, show `Ce contenu doit etre recharge depuis son catalogue.`

- [ ] **Step 4: Implement settings screen**

Settings must include clear local data.

```javascript
clearButton.addEventListener("click", function () {
  deps.storage.clearAll().then(function () {
    root.PopcornRuntime.router.replace("config");
  });
});
```

- [ ] **Step 5: Register screens**

```javascript
router.register("favorites", { mount: function (container) { return window.PopcornFavoritesScreen.mount(container, { storage: storage }); } });
router.register("continue", { mount: function (container) { return window.PopcornContinueScreen.mount(container, { storage: storage }); } });
router.register("settings", { mount: function (container) { return window.PopcornSettingsScreen.mount(container, { storage: storage }); } });
```

- [ ] **Step 6: Manual validation**

Expected: favorite an item, restart the app, open `Favoris`, and see the saved item.

## Task 12: Native webOS Video Player

**Files:**
- Create: `webos/js/player/player.js`
- Create: `webos/js/screens/playerScreen.js`
- Modify: `webos/js/app.js`
- Modify: `webos/css/app.css`

- [ ] **Step 1: Implement playback URL selection**

```javascript
(function (root) {
  function createPlayer(configProvider, library) {
    function urlsFor(selection) {
      var factory = root.PopcornXtreamUrlFactory.createXtreamUrlFactory(configProvider());
      if (selection.kind === "live") {
        return [factory.hlsPlaybackUrl(selection.item.streamId), factory.liveTsPlaybackUrl(selection.item.streamId)];
      }
      if (selection.kind === "movies") {
        return [factory.moviePlaybackUrl(selection.item.id, selection.item.containerExtension || "mp4")];
      }
      if (selection.kind === "series") {
        return [factory.seriesPlaybackUrl(selection.item.id, selection.item.containerExtension || "mp4")];
      }
      return [];
    }
    return { urlsFor: urlsFor, library: library };
  }
  root.PopcornPlayer = { createPlayer: createPlayer };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 2: Implement player screen**

```javascript
(function (root) {
  function mount(container, deps, selection) {
    var urls = deps.player.urlsFor(selection);
    var index = 0;
    container.innerHTML = [
      "<main class='player-screen screen'>",
      "  <video class='video-player' autoplay controls></video>",
      "  <div class='player-overlay'><h1 data-title='true'></h1><p data-error='true'></p><button data-back='true' data-focusable='true'>Retour</button></div>",
      "</main>"
    ].join("");

    var video = container.querySelector("video");
    var title = container.querySelector("[data-title='true']");
    var error = container.querySelector("[data-error='true']");
    title.textContent = selection.item.name || selection.item.title || "Lecture";

    function playCurrent() {
      if (!urls[index]) {
        error.textContent = "Lecture impossible sur cette TV.";
        return;
      }
      video.src = urls[index];
      video.play();
    }

    video.addEventListener("error", function () {
      if (selection.kind === "live" && index + 1 < urls.length) {
        index += 1;
        playCurrent();
      } else {
        error.textContent = "Ce flux n'est pas compatible ou indisponible.";
      }
    });

    video.addEventListener("timeupdate", function () {
      if (selection.kind === "movies" || selection.kind === "series") {
        deps.library.saveProgress({
          kind: selection.kind,
          itemId: String(selection.item.id),
          parentId: selection.parent ? String(selection.parent.seriesId) : null,
          title: selection.item.name || selection.item.title,
          imageUrl: selection.item.posterUrl || selection.parent && selection.parent.coverUrl || null,
          containerExtension: selection.item.containerExtension || "mp4",
          positionMillis: Math.floor(video.currentTime * 1000),
          durationMillis: Math.floor((video.duration || 0) * 1000)
        });
      }
    });

    container.querySelector("[data-back='true']").addEventListener("click", function () {
      video.pause();
      root.PopcornRuntime.router.back();
    });

    deps.library.saveLastPlayback({ kind: selection.kind, title: title.textContent, payload: selection });
    playCurrent();
    root.PopcornRuntime.focusManager.focusFirst();
    return { destroy: function () { video.pause(); video.removeAttribute("src"); } };
  }
  root.PopcornPlayerScreen = { mount: mount };
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 3: Register player screen**

```javascript
var player = window.PopcornPlayer.createPlayer(function () { return currentConfig; }, library);
router.register("player", {
  mount: function (container, selection) {
    return window.PopcornPlayerScreen.mount(container, { player: player, library: library }, selection);
  }
});
```

- [ ] **Step 4: Add player CSS**

```css
.player-screen {
  position: relative;
  width: 100%;
  height: 100%;
  background: #000;
}

.video-player {
  width: 100%;
  height: 100%;
  background: #000;
}

.player-overlay {
  position: absolute;
  left: 40px;
  right: 40px;
  bottom: 40px;
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 20px;
  background: rgba(0, 0, 0, 0.55);
}
```

- [ ] **Step 5: TV validation**

Expected on LG TV:

```text
Live channel starts with .m3u8, retries .ts on source error, and returns to catalog with Back.
Movie/episode stores progress after playback time advances.
```

## Task 13: Checks, Packaging Scripts, And Install Scripts

**Files:**
- Create: `webos/scripts/check.mjs`
- Create: `webos/scripts/package.sh`
- Create: `webos/scripts/install-lg-tv.sh`

- [ ] **Step 1: Implement `check.mjs`**

```javascript
import fs from "node:fs";
import path from "node:path";

const root = path.resolve(import.meta.dirname, "..");
const required = [
  "appinfo.json",
  "index.html",
  "css/app.css",
  "js/app.js",
  "services/xtream/package.json",
  "services/xtream/services.json",
  "services/xtream/xtreamService.js"
];

for (const file of required) {
  const absolute = path.join(root, file);
  if (!fs.existsSync(absolute)) {
    throw new Error(`Missing required webOS file: ${file}`);
  }
}

JSON.parse(fs.readFileSync(path.join(root, "appinfo.json"), "utf8"));
JSON.parse(fs.readFileSync(path.join(root, "services/xtream/package.json"), "utf8"));
JSON.parse(fs.readFileSync(path.join(root, "services/xtream/services.json"), "utf8"));

console.log("webOS project check passed");
```

- [ ] **Step 2: Implement `package.sh`**

```bash
#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

if ! command -v ares-package >/dev/null 2>&1; then
  echo "ares-package is not installed. Install LG webOS TV CLI or webOS Studio first." >&2
  exit 1
fi

npm run check
ares-package .
```

- [ ] **Step 3: Implement `install-lg-tv.sh`**

```bash
#!/usr/bin/env bash
set -euo pipefail

DEVICE="${LG_WEBOS_DEVICE:-lg-tv}"
APP_ID="com.popcorn.live.webos"

cd "$(dirname "$0")/.."

if ! command -v ares-install >/dev/null 2>&1; then
  echo "ares-install is not installed. Install LG webOS TV CLI or webOS Studio first." >&2
  exit 1
fi

IPK="$(ls -t ./*.ipk 2>/dev/null | head -n 1 || true)"
if [[ -z "$IPK" ]]; then
  echo "No IPK found in webos/. Run npm run package first." >&2
  exit 1
fi

ares-install --device "$DEVICE" "$IPK"
ares-launch --device "$DEVICE" "$APP_ID"
```

- [ ] **Step 4: Mark scripts executable**

Run:

```bash
chmod +x webos/scripts/package.sh webos/scripts/install-lg-tv.sh
```

- [ ] **Step 5: Validate local checks**

Run:

```bash
cd webos
npm test
npm run check
```

Expected:

```text
pass
webOS project check passed
```

## Task 14: Documentation Updates

**Files:**
- Modify: `README.md`
- Modify: `docs/development.md`
- Modify: `docs/architecture.md`
- Modify: `docs/deployment/lg-webos.md`

- [ ] **Step 1: Update README webOS section**

Add:

```markdown
## Install On LG webOS TV

The Android APK cannot be installed directly on LG webOS. Popcorn also includes a separate webOS project under `webos/` that can be packaged as an IPK after installing LG webOS TV CLI or webOS Studio.

```bash
cd webos
npm test
npm run check
npm run package
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

The first launch asks for Xtream connection values on the TV.
```

- [ ] **Step 2: Update development guide**

Add webOS commands:

```markdown
## webOS Validation

```bash
cd webos
npm test
npm run check
```

Packaging requires LG webOS TV CLI:

```bash
cd webos
npm run package
```
```

- [ ] **Step 3: Update architecture**

Add:

```markdown
## webOS Port

The webOS port lives in `webos/` and is separate from the Android app. It uses a packaged web app for UI and a packaged JavaScript service for Xtream network requests. The app stores runtime Xtream configuration and user library data locally on the TV.

Runtime flow:

```text
webOS UI -> Popcorn Xtream JS service -> Xtream provider
webOS UI -> local storage -> catalogs/favorites/progress
webOS UI -> native video element -> playback URL
```
```

- [ ] **Step 4: Update LG deployment guide**

Replace planning language with actual commands:

```markdown
cd webos
npm test
npm run check
npm run package
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Also document:

```bash
ares-setup-device --add lg-tv
ares-novacom --device lg-tv --getkey
ares-device-info --device lg-tv
```

- [ ] **Step 5: Run docs diff check**

Run:

```bash
git diff --check README.md docs/development.md docs/architecture.md docs/deployment/lg-webos.md
```

Expected: no output.

## Task 15: End-To-End Local Validation

**Files:**
- All files under `webos/`
- Documentation files modified in Task 14

- [ ] **Step 1: Run webOS tests**

```bash
cd webos
npm test
```

Expected:

```text
pass
```

- [ ] **Step 2: Run webOS static check**

```bash
cd webos
npm run check
```

Expected:

```text
webOS project check passed
```

- [ ] **Step 3: Try packaging when CLI is available**

```bash
cd webos
npm run package
```

Expected when `ares-package` is installed:

```text
Success
```

Expected when `ares-package` is not installed:

```text
ares-package is not installed. Install LG webOS TV CLI or webOS Studio first.
```

- [ ] **Step 4: Run Android checks only if Android files changed**

If implementation changed only `webos/` and docs, do not run Gradle. If Android files changed unexpectedly, run:

```bash
./scripts/check.sh
```

Expected:

```text
BUILD SUCCESSFUL
```

- [ ] **Step 5: Final git review**

```bash
git status --short
git diff --check
```

Expected: only intended files changed and no whitespace errors.

## Task 16: Physical LG TV Installation And Acceptance Test

**Files:**
- No code changes unless TV validation exposes a bug.

- [ ] **Step 1: Install LG webOS tooling on the Mac**

Use LG webOS TV CLI or webOS Studio. Verify:

```bash
ares-package --version
ares-install --version
ares-launch --version
```

Expected: each command prints a version.

- [ ] **Step 2: Enable Developer Mode on the TV**

On the LG UK6300PLB:

```text
LG Content Store -> Developer Mode -> sign in -> Dev Mode Status ON -> Key Server ON
```

Expected: the TV shows an IP address and a key/passphrase.

- [ ] **Step 3: Register the TV**

```bash
ares-setup-device --add lg-tv
ares-novacom --device lg-tv --getkey
ares-device-info --device lg-tv
```

Expected: `ares-device-info` returns device information.

- [ ] **Step 4: Package and install**

```bash
cd webos
npm run package
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Expected: Popcorn launches on the TV.

- [ ] **Step 5: Acceptance test on TV**

Run these manual checks:

```text
1. Enter Xtream URL, username, password.
2. Open TV, load categories, play one live channel, return.
3. Open Films, load one category, play one film, wait 30 seconds, return.
4. Open Séries, load one category, open a series, play one episode, return.
5. Add one live channel, one film, and one series to Favoris.
6. Open Reprendre and confirm the film/episode progress appears.
7. Close and relaunch Popcorn.
8. Confirm config, favorites, progress, and last playback are still present.
```

Expected: all checks pass. If playback fails for specific streams, capture whether `.m3u8`, `.ts`, movie, or episode playback failed and the user-facing French error shown on the TV.
