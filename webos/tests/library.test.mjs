import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const service = require("../services/xtream/xtreamService.js");
const client = require("../js/xtream/client.js");
const { createXtreamUrlFactory } = require("../js/xtream/urlFactory.js");
const normalizer = require("../js/xtream/normalizer.js");
const { createLibrary, createCatalogs, indexCatalog, fold } = require("../js/library.js");
const { createMemoryStorage } = require("../js/storage.js");

const account = { baseUrl: "https://catalog.test/", username: "test name", password: "a/b?" };

test("loads a paged movie catalog once and keeps the versions in their original categories", async () => {
  const categories = [{ category_id: 2, category_name: "Classiques" }, { category_id: 3, category_name: "VO" }];
  const titles = [
    { name: "L’Échappée (2026) [VF]", stream_id: 1, category_id: 2, container_extension: "mp4" },
    { name: "L’Échappée (2026) [VOSTFR]", stream_id: 2, category_id: 3, container_extension: "mkv" },
    { name: "L’Échappée (1962)", stream_id: 3, category_id: 2 }
  ];
  const calls = [];
  const api = service.createServiceApi({ requestJson: async (url) => {
    const action = new URL(url).searchParams.get("action");
    calls.push(action);
    if (action === "get_vod_categories") return categories;
    return titles.concat(Array.from({ length: 400 }, (_, i) => ({ name: "Film " + i, stream_id: 4 + i })));
  } });
  const pages = [];
  const ui = client.createXtreamClient(() => account, async (payload, method) => {
    assert.equal(method, "mediaCatalog");
    pages.push(payload.offset);
    const result = await api[method](payload.config, payload);
    assert.doesNotMatch(JSON.stringify(result), /catalog\.test|password|username/);
    if (!payload.offset) {
      const stolen = await api.mediaCatalog({ ...account, username: "other" }, { kind: "movies", offset: result.data.next });
      assert.equal(stolen.ok, false);
    }
    return result;
  });
  const catalog = await ui.mediaCatalog("movies");
  const index = await indexCatalog("movies", catalog);
  assert.deepEqual(calls, ["get_vod_categories", "get_vod_streams"]);
  assert.deepEqual(pages, [0, 400]);
  assert.deepEqual(index.categories, [{ id: "2", name: "Classiques" }, { id: "3", name: "VO" }]);
  assert.equal(index.items.length, 402);
  assert.equal(index.byKey["movies-1"], index.byKey["movies-2"]);
  assert.deepEqual(index.items[0].categories, ["2", "3"]);
  assert.deepEqual(index.items[0].versions.map(v => [v.id, v.extension]), [[1, "mp4"], [2, "mkv"]]);
  assert.equal(index.items[0].search, fold("l echappee"));
  assert.equal(index.items[1].year, "1962");
});

test("reads both series shapes, respects explicit seasons, keeps specials after regular episodes", async () => {
  const a = { id: "1", title: "Pilote", episode_num: 1, container_extension: "mkv" };
  const b = { id: "2", title: "Le départ", episode_num: 1, season: "1", info: { movie_image: "https://img.test/1" } };
  const c = { id: 3, title: "La suite", episode_num: "2" };
  for (const episodes of [[[a, b], [c, null]], { "0": [a, b], "1": [c] }]) {
    const api = service.createServiceApi({ requestJson: async (url) => {
      assert.equal(new URL(url).searchParams.get("action"), "get_series_info");
      assert.equal(new URL(url).searchParams.get("series_id"), "77");
      return { info: { plot: "Résumé", backdrop_path: ["https://img.test/wide"] }, episodes };
    } });
    const result = await api.mediaInfo(account, { kind: "series", id: 77 });
    assert.deepEqual(result.data.episodes, [
      { id: 2, season: 1, number: 1, title: "Le départ", extension: "", image: "https://img.test/1" },
      { id: 3, season: 1, number: 2, title: "La suite", extension: "", image: "" },
      { id: 1, season: 0, number: 1, title: "Pilote", extension: "mkv", image: "" }
    ]);
    assert.equal(result.data.backdrop, "https://img.test/wide");
  }
  assert.deepEqual(normalizer.normalizeInfo({ episodes: [[{ id: 8, season: 3 }]] }).episodes.map(e => e.season), [3]);
});

test("encodes paths, rejects injected extensions, ignores direct sources and unsafe images", () => {
  const factory = createXtreamUrlFactory(account);
  assert.equal(factory.mediaPlaybackUrl("movies", 12, "mkv"), "https://catalog.test/movie/test%20name/a%2Fb%3F/12.mkv");
  assert.equal(factory.mediaPlaybackUrl("series", 7, "mp4?key=x"), "https://catalog.test/series/test%20name/a%2Fb%3F/7.mp4");
  assert.deepEqual(normalizer.normalizeMedia({
    series_id: "14", name: "Forêt", cover: "file:///tmp/no", direct_source: "private"
  }, "series"), { id: 14, name: "Forêt", year: "", categoryId: "", cover: "", extension: "" });
});

test("normalizes the guide in plain text or base64 and never passes through provider errors", async () => {
  const api = service.createServiceApi({ requestJson: async (url) => {
    const params = new URL(url).searchParams;
    if (params.get("action") !== "get_short_epg" || params.get("stream_id") !== "42") throw new Error(url);
    return { epg_listings: [
      { title: Buffer.from("Édition du soir").toString("base64"), start_timestamp: "56", stop_timestamp: 120 },
      { title: "Au fil de l’eau" }
    ] };
  } });
  assert.deepEqual(await api.programmes(account, { id: 42 }), { ok: true, data: [
    { title: "Édition du soir", start: 56000, end: 120000 },
    { title: "Au fil de l’eau", start: 0, end: 0 }
  ] });
  for (const request of [api.programmes(account, { id: 99 }), api.mediaInfo(account, { kind: "unknown", id: 1 }),
    api.mediaCatalog(account, { kind: "series" })]) {
    const error = await request;
    assert.equal(error.ok, false);
    assert.doesNotMatch(JSON.stringify(error), /catalog\.test|test%20name|a%2Fb|username|password/);
  }
});

test("keeps history, favorites, preferences and episode progress separate after reloading local profiles", () => {
  const library = createLibrary(null);
  const storage = createMemoryStorage();
  library.toggleFavorite("movies-1");
  library.record("series-1", 10, 211.75, 1200, false, 4);
  library.record("series-1", 11, 1200, 1200, true, 4);
  library.record("tv-1", 1, 0, 0);
  library.add("Lina");
  assert.deepEqual(library.current().history, []);
  assert.deepEqual(library.current().favorites, {});
  assert.deepEqual(library.progress("series-1", 10), { time: 0, done: false });
  library.record("series-1", 10, 32, 1200, false, 4);
  library.current().resume = false;
  storage.saveProfiles(library.data);
  const restored = createLibrary(storage.loadProfiles());
  assert.equal(restored.current().name, "Lina");
  assert.equal(restored.progress("series-1", 10).time, 32);
  assert.equal(restored.current().resume, false);
  restored.data.active = 0;
  assert.equal(restored.current().resume, true);
  assert.deepEqual(restored.current().favorites, { "movies-1": true });
  assert.deepEqual(restored.current().history.map(row => row.key), ["tv-1", "series-1"]);
  assert.deepEqual(restored.latest("series-1"), { key: "series-1", id: 11, version: 4 });
  assert.deepEqual(restored.progress("series-1", 10), { time: 211, done: false });
  assert.deepEqual(restored.progress("series-1", 11), { time: 0, done: true });
});

test("boots from existing catalogs offline and coalesces refreshes without overwriting usable data", async () => {
  const storage = createMemoryStorage();
  const live = { categories: [], channels: [{ streamId: 1, name: "Direct" }], updatedAtMillis: 123 };
  await storage.saveCatalog(live);
  const requests = [];
  const writes = [];
  const catalogs = createCatalogs(storage, {
    load: async kind => ({ categories: [], items: [{ id: 1, name: kind }], updatedAtMillis: 123 }),
    save: async kind => writes.push(kind)
  }, {
    liveCatalog: async () => { requests.push("tv"); throw new Error("offline"); },
    mediaCatalog: async kind => {
      requests.push(kind);
      if (kind === "movies") throw new Error("offline");
      return { categories: [], items: [] };
    }
  }, () => {});
  await Promise.all([catalogs.load(), catalogs.load(null, true)]);
  assert.deepEqual(requests, ["tv", "movies", "series"]);
  assert.deepEqual(writes, []);
  assert.deepEqual(catalogs.live(), live);
  assert.equal(catalogs.find("tv-1").name, "Direct");
  assert.equal(catalogs.find("movies-1").name, "movies");
  assert.equal(catalogs.find("series-1").name, "series");
  assert.equal(catalogs.lists.series.updated, 123);
  assert.match(catalogs.notices.movies, /Dernier catalogue/);
});

test("the LG service can read a Base64 guide on webOS 4 without Buffer.from", async () => {
  const { readFile } = await import("node:fs/promises");
  const { runInNewContext } = await import("node:vm");
  const source = await readFile(new URL("../services/xtream/xtreamService.js", import.meta.url), "utf8");
  const packaged = { exports: {} };
  function LegacyBuffer(value, encoding) { return Buffer.from(value, encoding); }
  runInNewContext(source, {
    module: packaged, Buffer: LegacyBuffer,
    require: name => {
      if (name === "./lib/urlFactory.js") return { createXtreamUrlFactory };
      if (name === "./lib/normalizer.js") return normalizer;
      throw new Error("No webOS bus in test");
    }
  });
  const api = packaged.exports.createServiceApi({ requestJson: async () => ({
    epg_listings: [{ title: Buffer.from("Début du journal").toString("base64"), start_timestamp: 20, stop_timestamp: 42 }]
  }) });
  const result = await api.programmes(account, { id: 1 });
  assert.equal(result.ok, true);
  assert.deepEqual(result.data, [{ title: "Début du journal", start: 20000, end: 42000 }]);
});

test("the guide reads keyed schedules, millisecond timestamps and out of order listings", () => {
  const later = { title: "À suivre", start_timestamp: "1740001200000", end_timestamp: "1740001600000" };
  const earlier = { title: "Météo", start_timestamp: "1740000000", stop_timestamp: "1740001200" };
  const decode = value => Buffer.from(value, "base64").toString("utf8");
  assert.deepEqual(normalizer.normalizeProgrammes({ epg_listings: { a: later, b: earlier } }, decode), [
    { title: "Météo", start: 1740000000000, end: 1740001200000 },
    { title: "À suivre", start: 1740001200000, end: 1740001600000 }
  ]);
});

test("search matches separated terms in either order and keeps the total past the visible page", async () => {
  const { searchCatalog } = require("../js/library.js");
  const lists = {
    movies: await indexCatalog("movies", { categories: [], items: [
      { id: 1, name: "Le petit cinéma de quartier" }, { id: 2, name: "La maison du cinéma" }
    ] }),
    series: await indexCatalog("series", { categories: [], items: [{ id: 9, name: "Quartier – Cinéma" }] })
  };
  const result = searchCatalog(lists, "QUARTIER cinema", 1);
  assert.equal(result.total, 2);
  assert.deepEqual(result.items.map(item => item.key), ["movies-1"]);
  assert.deepEqual(searchCatalog(lists, "cinéma quartier", 48).items.map(item => item.key), ["movies-1", "series-9"]);
  assert.deepEqual(searchCatalog(lists, "cinéma introuvable", 48), { items: [], total: 0 });
});

test("FR groups preserve all qualities, category membership and legacy favorite keys without merging namesakes", async () => {
  const { createLiveState } = require("../js/state.js");
  const live = {
    categories: [
      { id: "be", name: "BE| TV" }, { id: "hd", name: "FR| FRANCE FHD HD" },
      { id: "sd", name: "FR| FRANCE SD" }
    ],
    channels: [
      { streamId: 1, name: "BE| TF1 HD", categoryId: "be" },
      { streamId: 2, name: "|FR| FRANCE 2 FHD", categoryId: "hd" },
      { streamId: 3, name: "|FR| TF1 FHD", categoryId: "hd", streamIcon: "https://logo.test/tf1.png" },
      { streamId: 4, name: "|FR| TF1 HD", categoryId: "hd" },
      { streamId: 5, name: "|FR| TF1 SD", categoryId: "sd" },
      { streamId: 6, name: "|FR| TF1+1 HD", categoryId: "hd" },
      { streamId: 7, name: "|FR| TF1 HD", categoryId: "hd", streamType: "created_live" }
    ], updatedAtMillis: Date.now()
  };
  const storage = createMemoryStorage();
  const catalogs = createCatalogs(storage, {
    load: async () => null, save: async () => {}
  }, { mediaCatalog: async () => ({ categories: [], items: [] }) }, () => {});
  await catalogs.load(live);
  const channels = catalogs.live().channels;
  assert.deepEqual(channels.map(row => row.streamId), [4, 2, 6, 7, 1]);
  assert.equal(channels[0].name, "TF1");
  assert.equal(channels[0].streamIcon, "https://logo.test/tf1.png");
  assert.deepEqual(channels[0].sources.map(s => [s.streamId, s.label]), [[4, "HD"], [3, "Full HD"], [5, "SD"]]);
  assert.equal(catalogs.find("tv-5"), catalogs.find("tv-4"));
  assert.equal(catalogs.find("tv-3").name, "TF1");
  const state = createLiveState();
  state.setCatalog(catalogs.live());
  state.selectCategory("sd");
  assert.deepEqual(state.visibleChannels().map(c => c.streamId), [4]);
  assert.equal(live.channels.length, 7);
  assert.equal(live.channels[3].name, "|FR| TF1 HD");
});

test("a complete LG cache refreshes only stale sections with the Android age limits", async () => {
  const storage = createMemoryStorage();
  const now = Date.now();
  const cached = {
    tv: { categories: [], channels: [{ streamId: 1, name: "TV" }], updatedAtMillis: now - 30 * 60000 },
    movies: { categories: [], items: [{ id: 1, name: "Film" }], updatedAtMillis: now - 8 * 3600000 },
    series: { categories: [], items: [{ id: 1, name: "Série" }], updatedAtMillis: now - 8 * 3600000 }
  };
  const requests = [];
  const writes = [];
  const catalogs = createCatalogs(storage, {
    load: async kind => cached[kind], save: async (kind, data) => writes.push([kind, data.items[0].name])
  }, {
    liveCatalog: async () => { requests.push("tv"); return cached.tv; },
    mediaCatalog: async kind => {
      requests.push(kind);
      return { categories: [], items: [{ id: 2, name: "Nouveau" }] };
    }
  }, () => {});
  await catalogs.load();
  assert.deepEqual(requests, ["series"]);
  assert.deepEqual(writes, [["series", "Nouveau"]]);
  assert.equal(catalogs.find("movies-1").name, "Film");
  assert.equal(catalogs.find("series-2").name, "Nouveau");
});

test("switching accounts stops a pending import and empty sections remain retryable", async () => {
  const storage = createMemoryStorage();
  const live = { categories: [], channels: [{ streamId: 1, name: "TV" }], updatedAtMillis: Date.now() };
  let respond;
  const requests = [];
  const writes = [];
  const cache = { load: async () => null, save: async kind => writes.push(kind) };
  const client = { mediaCatalog: kind => {
    requests.push(kind);
    return new Promise(resolve => { respond = resolve; });
  } };
  const catalogs = createCatalogs(storage, cache, client, () => {});
  const pending = catalogs.load(live);
  await new Promise(resolve => setImmediate(resolve));
  catalogs.stop();
  respond({ items: [{ id: 2, name: "Avant" }], categories: [] });
  await pending;
  assert.deepEqual(requests, ["movies"]);
  assert.deepEqual(writes, ["tv"]);
  const next = createCatalogs(storage, cache, {
    mediaCatalog: async () => ({ categories: [{ id: "1", name: "Catégorie" }], items: [] })
  }, () => {});
  await next.load(live);
  assert.equal(next.lists.movies, undefined);
  assert.match(next.notices.movies, /indisponible/);
  assert.match(next.notices.series, /indisponible/);
  assert.deepEqual(writes, ["tv", "tv"]);
});

test("an existing favorite follows the station when the preferred stream changes", () => {
  const library = createLibrary(null);
  library.toggleFavorite("tv-27");
  const station = { streamId: 14, sources: [{ streamId: 14 }, { streamId: 27 }] };
  assert.equal(library.favoriteChannel(station), true);
  library.toggleChannel(station);
  assert.deepEqual(library.current().favorites, {});
  library.toggleChannel(station);
  assert.deepEqual(library.current().favorites, { "tv-14": true });
});

test("the TV title omits provider markers and a redundant year, while preserving distinct shows", async () => {
  const index = await indexCatalog("series", { categories: [], items: [
    { id: 1, name: "|FR| Le voyage 2004 FHD MULTI (H.265)", year: "2004" },
    { id: 2, name: "|FR| Le voyage (1978)", year: "1978" },
    { id: 3, name: "|FR| Mission 2049", year: "2017" },
    { id: 4, name: "1984", year: "1984" }
  ] });
  assert.deepEqual(index.items.map(item => [item.key, item.name, item.year]), [
    ["series-1", "Le voyage", "2004"], ["series-2", "Le voyage", "1978"],
    ["series-3", "Mission 2049", "2017"], ["series-4", "1984", "1984"]
  ]);
  assert.equal(index.byKey["series-1"].versions[0].name, "|FR| Le voyage 2004 FHD MULTI (H.265)");
});
