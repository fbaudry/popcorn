import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";
import vm from "node:vm";

const require = createRequire(import.meta.url);
const urls = require("../js/xtream/urlFactory.js");
const normalizer = require("../js/xtream/normalizer.js");
const state = require("../js/state.js");

test("exports Xtream helpers in a legacy CommonJS runtime without globalThis", () => {
  [
    {
      path: "../js/xtream/urlFactory.js",
      namespace: "PopcornXtreamUrlFactory",
      exportName: "createXtreamUrlFactory"
    },
    {
      path: "../js/xtream/normalizer.js",
      namespace: "PopcornXtreamNormalizer",
      exportName: "normalizeLiveChannels"
    }
  ].forEach((helper) => {
    const source = readFileSync(new URL(helper.path, import.meta.url), "utf8");
    const sandbox = {
      global: {},
      globalThis: undefined,
      module: { exports: {} }
    };

    vm.runInNewContext(source, sandbox, { filename: helper.path });

    assert.equal(typeof sandbox.module.exports[helper.exportName], "function");
    assert.equal(sandbox.global[helper.namespace], sandbox.module.exports);
  });
});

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

test("resets a selected category that disappears from a replacement catalog", () => {
  const store = state.createLiveState();
  store.setCatalog({
    categories: [{ id: "7", name: "France" }],
    channels: [{ streamId: 1, name: "TF1", categoryId: "7" }]
  });
  store.selectCategory("7");

  store.setCatalog({
    categories: [{ id: "8", name: "Europe" }],
    channels: [
      { streamId: 2, name: "Arte", categoryId: "8" },
      { streamId: 3, name: "Euronews", categoryId: "8" }
    ]
  });

  assert.equal(store.snapshot().selectedCategoryId, "");
  assert.equal(store.snapshot().totalFiltered, 2);
  assert.deepEqual(
    store.visibleChannels().map((channel) => channel.streamId),
    [2, 3]
  );
});
