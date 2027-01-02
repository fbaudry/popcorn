import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
require("../js/xtream/urlFactory.js");
require("../js/state.js");
const configScreen = require("../js/screens/configScreen.js");
const liveScreen = require("../js/screens/liveScreen.js");
const playerScreen = require("../js/screens/playerScreen.js");
const appModule = require("../js/app.js");

function createFakeDocument() {
  class FakeElement {
    constructor(tag) {
      this.tagName = String(tag).toUpperCase();
      this.children = [];
      this.attributes = {};
      this.style = {};
      this.listeners = {};
      this.className = "";
      this.id = "";
      this.textContent = "";
      this.disabled = false;
      this.parentNode = null;
      this.parentElement = null;
      this.loadCalls = 0;
      this.pauseCalls = 0;
      this.classList = {
        add: (name) => {
          const names = this.className ? this.className.split(/\s+/) : [];
          if (!names.includes(name)) names.push(name);
          this.className = names.join(" ");
        },
        remove: (name) => {
          this.className = this.className
            .split(/\s+/)
            .filter((candidate) => candidate && candidate !== name)
            .join(" ");
        }
      };
    }

    get firstChild() {
      return this.children[0] || null;
    }

    set innerHTML(value) {
      if (value === "") this.children = [];
    }

    appendChild(child) {
      child.parentNode = this;
      child.parentElement = this;
      this.children.push(child);
      return child;
    }

    removeChild(child) {
      const index = this.children.indexOf(child);
      if (index !== -1) this.children.splice(index, 1);
      child.parentNode = null;
      child.parentElement = null;
      return child;
    }

    setAttribute(name, value) {
      this.attributes[name] = String(value);
    }

    removeAttribute(name) {
      delete this.attributes[name];
      if (name === "src") this.src = "";
    }

    addEventListener(name, listener) {
      this.listeners[name] = listener;
    }

    removeEventListener(name, listener) {
      if (this.listeners[name] === listener) delete this.listeners[name];
    }

    load() {
      this.loadCalls += 1;
    }

    pause() {
      this.pauseCalls += 1;
    }

    play() {
      return Promise.resolve();
    }
  }

  return {
    createElement(tag) {
      return new FakeElement(tag);
    }
  };
}

function findByClass(node, className) {
  if (String(node.className || "").split(/\s+/).includes(className)) return node;
  for (const child of node.children || []) {
    const match = findByClass(child, className);
    if (match) return match;
  }
  return null;
}

function findAllByAttribute(node, name, value, matches = []) {
  if (node.attributes && node.attributes[name] === value) matches.push(node);
  for (const child of node.children || []) {
    findAllByAttribute(child, name, value, matches);
  }
  return matches;
}

function nextTimer() {
  return new Promise((resolve) => setTimeout(resolve, 0));
}

function createTimerHarness() {
  let now = 0;
  let nextId = 1;
  let timers = [];

  return {
    setTimeoutFn(callback, delay) {
      const timer = {
        id: nextId,
        dueAt: now + delay,
        callback
      };
      nextId += 1;
      timers.push(timer);
      return timer.id;
    },
    clearTimeoutFn(id) {
      timers = timers.filter((timer) => timer.id !== id);
    },
    advanceBy(delay) {
      const target = now + delay;
      let next;

      while (true) {
        timers.sort((left, right) => left.dueAt - right.dueAt);
        next = timers[0];
        if (!next || next.dueAt > target) break;
        timers.shift();
        now = next.dueAt;
        next.callback();
      }

      now = target;
    },
    pendingCount() {
      return timers.length;
    }
  };
}

function zoneNode(zone, top = 0, left = 0) {
  return {
    zone,
    getAttribute(name) {
      return name === "data-focus-zone" ? zone : null;
    },
    getBoundingClientRect() {
      return {
        top,
        left,
        width: 100,
        height: 60
      };
    }
  };
}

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

test("boots to config without credentials and home with credentials", async () => {
  const routes = [];
  const appWithoutConfig = appModule.createApp({
    storage: { loadConfig: async () => null },
    showConfig: () => routes.push("config"),
    showHome: () => routes.push("home")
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
    showHome: () => routes.push("home")
  });
  await appWithConfig.start();

  assert.deepEqual(routes, ["config", "home"]);
});

test("active screen handles a boundary key before generic navigation", () => {
  const calls = [];
  const handled = appModule.handleDirectionalKey({
    key: "LEFT",
    targetTagName: "INPUT",
    activeScreen: {
      handleKey(key) {
        calls.push("screen:" + key);
        return true;
      }
    },
    focusManager: {
      handleKey() {
        calls.push("generic");
        return true;
      }
    }
  });

  assert.equal(handled, true);
  assert.deepEqual(calls, ["screen:LEFT"]);
});

test("unhandled keys preserve input editing and generic spatial fallback", () => {
  const calls = [];
  const activeScreen = { handleKey: () => false };
  const focusManager = {
    handleKey(key) {
      calls.push(key);
      return true;
    }
  };

  assert.equal(appModule.handleDirectionalKey({
    key: "RIGHT",
    targetTagName: "INPUT",
    activeScreen,
    focusManager
  }), false);
  assert.deepEqual(calls, []);

  assert.equal(appModule.handleDirectionalKey({
    key: "DOWN",
    targetTagName: "BUTTON",
    activeScreen,
    focusManager
  }), true);
  assert.deepEqual(calls, ["DOWN"]);
});

test("builds readable channel initials", () => {
  assert.equal(liveScreen.initialsFor("France 2"), "F2");
  assert.equal(liveScreen.initialsFor("TF1"), "TF");
  assert.equal(liveScreen.initialsFor(""), "TV");
});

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

test("category Right enters the first visible channel", () => {
  const category = zoneNode("categories");
  const firstChannel = zoneNode("channels", 200);
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => category,
    channelElements: () => [firstChannel],
    selectedCategoryElement: () => category,
    firstCategoryElement: () => category,
    focus: (element) => {
      if (!element) return false;
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("RIGHT"), true);
  assert.deepEqual(focused, [firstChannel]);
});

test("category Right is consumed and stays put when the channel grid is empty", () => {
  const category = zoneNode("categories");
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => category,
    channelElements: () => [],
    selectedCategoryElement: () => category,
    firstCategoryElement: () => category,
    focus: () => {
      throw new Error("focus must not be called");
    }
  });

  assert.equal(handleKey("RIGHT"), true);
});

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

test("channel Up is consumed when its zone has no transition target", () => {
  const lowerChannel = zoneNode("channels", 420, 240);
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => lowerChannel,
    channelElements: () => [lowerChannel],
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: () => {
      throw new Error("focus must not be called");
    }
  });

  assert.equal(handleKey("UP"), true);
});

test("channel Up treats two-pixel vertical differences as one logical row", () => {
  const current = zoneNode("channels", 420, 0);
  const verticallyCloser = zoneNode("channels", 310.5, 240);
  const horizontallyAligned = zoneNode("channels", 308.5, 0);

  for (const candidates of [
    [current, verticallyCloser, horizontallyAligned],
    [current, horizontallyAligned, verticallyCloser]
  ]) {
    const focused = [];
    const handleKey = liveScreen.createZoneKeyHandler({
      currentElement: () => current,
      channelElements: () => candidates,
      selectedCategoryElement: () => null,
      firstCategoryElement: () => null,
      focus: (element) => {
        focused.push(element);
        return true;
      }
    });

    assert.equal(handleKey("UP"), true);
    assert.deepEqual(focused, [horizontallyAligned]);
  }
});

test("first-row channel Down reaches the same column on the next grid row", () => {
  const channels = [
    zoneNode("channels", 200, 0),
    zoneNode("channels", 200, 264),
    zoneNode("channels", 200, 528),
    zoneNode("channels", 200, 792),
    zoneNode("channels", 200, 1056),
    zoneNode("channels", 382, 0),
    zoneNode("channels", 382, 264)
  ];
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => channels[0],
    channelElements: () => channels,
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("DOWN"), true);
  assert.deepEqual(focused, [channels[5]]);
});

test("channel Down treats two-pixel vertical differences as one logical row", () => {
  const current = zoneNode("channels", 200, 0);
  const verticallyCloser = zoneNode("channels", 309.5, 240);
  const horizontallyAligned = zoneNode("channels", 311.5, 0);

  for (const candidates of [
    [current, verticallyCloser, horizontallyAligned],
    [current, horizontallyAligned, verticallyCloser]
  ]) {
    const focused = [];
    const handleKey = liveScreen.createZoneKeyHandler({
      currentElement: () => current,
      channelElements: () => candidates,
      selectedCategoryElement: () => null,
      firstCategoryElement: () => null,
      focus: (element) => {
        focused.push(element);
        return true;
      }
    });

    assert.equal(handleKey("DOWN"), true);
    assert.deepEqual(focused, [horizontallyAligned]);
  }
});

test("channel Down prioritizes the next row before horizontal alignment", () => {
  const current = zoneNode("channels", 200, 480);
  const incompleteNextRow = zoneNode("channels", 310, 0);
  const alignedLaterRow = zoneNode("channels", 420, 480);
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => current,
    channelElements: () => [current, incompleteNextRow, alignedLaterRow],
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("DOWN"), true);
  assert.deepEqual(focused, [incompleteNextRow]);
});

test("last-row channel Down reaches the load-more control below", () => {
  const upperChannel = zoneNode("channels", 200, 0);
  const lastChannel = zoneNode("channels", 382, 0);
  const loadMore = zoneNode("channels", 564, 0);
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => lastChannel,
    channelElements: () => [upperChannel, lastChannel],
    loadMoreElement: () => loadMore,
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("DOWN"), true);
  assert.deepEqual(focused, [loadMore]);
});

test("load-more Up returns to the nearest channel above", () => {
  const lastLeft = zoneNode("channels", 382, 0);
  const lastRight = zoneNode("channels", 382, 264);
  const loadMore = zoneNode("channels", 564, 264);
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => loadMore,
    channelElements: () => [lastLeft, lastRight],
    loadMoreElement: () => loadMore,
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("UP"), true);
  assert.deepEqual(focused, [lastRight]);
});

test("channel Down is consumed without moving focus on the last row", () => {
  const upperChannel = zoneNode("channels", 200, 0);
  const lastChannel = zoneNode("channels", 310, 0);
  const lastPeer = zoneNode("channels", 310, 240);
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => lastChannel,
    channelElements: () => [upperChannel, lastChannel, lastPeer],
    loadMoreElement: () => null,
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: () => {
      throw new Error("focus must not be called");
    }
  });

  assert.equal(handleKey("DOWN"), true);
});

test("first-row detection tolerates webOS pixel rounding", () => {
  const first = zoneNode("channels", 200);
  const roundedPeer = zoneNode("channels", 201.5);

  assert.equal(
    liveScreen.isFirstChannelRow(roundedPeer, [first, roundedPeer]),
    true
  );
});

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

test("pagination control stays in the channel focus zone", async () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  const container = document.createElement("div");
  const channels = Array.from({ length: 121 }, (_, index) => ({
    streamId: index + 1,
    name: `Chaîne ${index + 1}`,
    categoryId: null
  }));

  try {
    const screen = liveScreen.mount(container, {
      storage: {},
      client: {},
      initialCatalog: { categories: [], channels },
      focusManager: { restore() {} },
      onCatalogChanged() {},
      onOpenChannel() {}
    });

    await nextTimer();

    const loadMore = findByClass(container, "load-more-button");
    assert.ok(loadMore);
    assert.equal(loadMore.attributes["data-focus-zone"], "channels");
    screen.destroy();
  } finally {
    globalThis.document = previousDocument;
  }
});

test("empty category keeps focus on the selected category", async () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  const container = document.createElement("div");
  const restored = [];

  try {
    const screen = liveScreen.mount(container, {
      storage: {},
      client: {},
      initialCatalog: {
        categories: [{ id: "1", name: "Vide" }],
        channels: [{ streamId: 2, name: "France 2", categoryId: "2" }]
      },
      focusManager: { restore: (id) => restored.push(id) },
      onCatalogChanged() {},
      onOpenChannel() {}
    });

    await nextTimer();
    const emptyCategory = findAllByAttribute(
      container,
      "data-focus-zone",
      "categories"
    ).find((node) => node.id === "category-1");
    emptyCategory.listeners.click();
    await nextTimer();

    assert.equal(restored.at(-1), "category-1");
    assert.equal(findAllByAttribute(container, "data-focus-zone", "channels").length, 0);
    screen.destroy();
  } finally {
    globalThis.document = previousDocument;
  }
});

test("failed catalog boot keeps Toutes rendered, focused, and reports the error", async () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();

  try {
    for (const loadCatalog of [
      async () => null,
      async () => {
        throw new Error("Cache indisponible");
      }
    ]) {
      const container = document.createElement("div");
      const restored = [];
      const screen = liveScreen.mount(container, {
        storage: { loadCatalog },
        client: {
          liveCatalog: async () => {
            throw new Error("Réseau indisponible");
          }
        },
        focusManager: { restore: (id) => restored.push(id) },
        onCatalogChanged() {},
        onOpenChannel() {}
      });

      assert.ok(
        findAllByAttribute(container, "data-focus-zone", "categories")
          .some((node) => node.id === "category-all")
      );

      await nextTimer();
      await nextTimer();

      assert.equal(restored.at(-1), "category-all");
      assert.equal(
        findByClass(container, "catalog-status").textContent,
        "Impossible de charger les chaînes."
      );
      screen.destroy();
    }
  } finally {
    globalThis.document = previousDocument;
  }
});

test("keeps a freshly fetched catalog visible when the local cache quota is exceeded", async () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  const container = document.createElement("div");
  const changed = [];

  try {
    const screen = liveScreen.mount(container, {
      storage: {
        loadCatalog: async () => ({ categories: [], channels: [] }),
        saveCatalog: async () => {
          throw new Error("QuotaExceededError");
        }
      },
      client: {
        liveCatalog: async () => ({
          categories: [{ id: "1", name: "France" }],
          channels: [{ streamId: 2, name: "France 2", categoryId: "1" }]
        })
      },
      onCatalogChanged: (catalog) => changed.push(catalog),
      onOpenChannel() {}
    });

    await nextTimer();

    assert.equal(changed.at(-1).channels[0].name, "France 2");
    assert.equal(findByClass(container, "channel-title").textContent, "France 2");
    assert.equal(
      findByClass(container, "catalog-notice").textContent,
      "Catalogue actualisé, mais le cache local est indisponible."
    );
    screen.destroy();
  } finally {
    globalThis.document = previousDocument;
  }
});

test("restores the previously opened channel focus when returning to the catalog", async () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  const container = document.createElement("div");
  const restored = [];

  try {
    const screen = liveScreen.mount(container, {
      storage: {},
      client: {},
      initialCatalog: {
        categories: [],
        channels: [
          { streamId: 8, name: "Arte", categoryId: null },
          { streamId: 7, name: "TF1", categoryId: null }
        ]
      },
      focusManager: {
        restore: (id) => restored.push(id)
      },
      restoreFocusId: "channel-7",
      onCatalogChanged() {},
      onOpenChannel() {}
    });

    await nextTimer();

    assert.deepEqual(restored, ["channel-7"]);
    screen.destroy();
  } finally {
    globalThis.document = previousDocument;
  }
});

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

test("player overlay waits for playback and hides exactly after three seconds", () => {
  const timer = createTimerHarness();
  const visibility = [];
  const controller = playerScreen.createOverlayController({
    setTimeoutFn: timer.setTimeoutFn,
    clearTimeoutFn: timer.clearTimeoutFn,
    onVisibilityChange: (visible) => visibility.push(visible)
  });

  timer.advanceBy(3000);
  assert.equal(controller.isVisible(), true);
  assert.equal(timer.pendingCount(), 0);

  controller.playing();
  assert.equal(timer.pendingCount(), 1);
  timer.advanceBy(2999);
  assert.equal(controller.isVisible(), true);
  assert.deepEqual(visibility, []);

  timer.advanceBy(1);
  assert.equal(controller.isVisible(), false);
  assert.deepEqual(visibility, [false]);
});

test("player overlay activity resets the delay and reports only a hidden wake-up", () => {
  const timer = createTimerHarness();
  const controller = playerScreen.createOverlayController({
    setTimeoutFn: timer.setTimeoutFn,
    clearTimeoutFn: timer.clearTimeoutFn
  });

  controller.playing();
  timer.advanceBy(2000);
  assert.equal(controller.activity(), false);
  assert.equal(timer.pendingCount(), 1);

  timer.advanceBy(2999);
  assert.equal(controller.isVisible(), true);
  timer.advanceBy(1);
  assert.equal(controller.isVisible(), false);

  assert.equal(controller.activity(), true);
  assert.equal(controller.isVisible(), true);
  assert.equal(timer.pendingCount(), 1);
});

test("player overlay error remains visible and disables future hiding", () => {
  const timer = createTimerHarness();
  const visibility = [];
  const controller = playerScreen.createOverlayController({
    setTimeoutFn: timer.setTimeoutFn,
    clearTimeoutFn: timer.clearTimeoutFn,
    onVisibilityChange: (visible) => visibility.push(visible)
  });

  controller.playing();
  timer.advanceBy(3000);
  assert.equal(controller.isVisible(), false);

  controller.error();
  assert.equal(controller.isVisible(), true);
  assert.equal(timer.pendingCount(), 0);
  assert.deepEqual(visibility, [false, true]);

  assert.equal(controller.activity(), false);
  timer.advanceBy(6000);
  assert.equal(controller.isVisible(), true);
  assert.equal(timer.pendingCount(), 0);
});

test("destroying the player overlay controller cancels its timer", () => {
  const timer = createTimerHarness();
  const visibility = [];
  const controller = playerScreen.createOverlayController({
    setTimeoutFn: timer.setTimeoutFn,
    clearTimeoutFn: timer.clearTimeoutFn,
    onVisibilityChange: (visible) => visibility.push(visible)
  });

  controller.playing();
  assert.equal(timer.pendingCount(), 1);
  controller.destroy();
  assert.equal(timer.pendingCount(), 0);

  timer.advanceBy(6000);
  assert.equal(controller.isVisible(), true);
  assert.deepEqual(visibility, []);
  assert.equal(controller.activity(), false);
});

test("player overlay hides accessibly and the first remote key only wakes it", () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  const container = document.createElement("div");
  const timer = createTimerHarness();
  const restored = [];

  try {
    const mounted = playerScreen.mount(container, {
      channel: { streamId: 7, name: "TF1" },
      urlFactory: {
        hlsPlaybackUrl: () => "https://x.test/live/user/secret/7.m3u8"
      },
      focusManager: {
        restore: (id) => restored.push(id)
      },
      setTimeoutFn: timer.setTimeoutFn,
      clearTimeoutFn: timer.clearTimeoutFn,
      onBack() {}
    });
    const video = findByClass(container, "video-player");
    const overlay = findByClass(container, "player-overlay");
    const back = findByClass(container, "player-back");

    assert.equal(back.attributes["aria-hidden"], "false");
    video.listeners.playing();
    timer.advanceBy(3000);

    assert.equal(overlay.className.split(/\s+/).includes("is-hidden"), true);
    assert.equal(back.attributes["aria-hidden"], "true");
    assert.equal(mounted.handleKey("OK"), true);
    assert.equal(overlay.className.split(/\s+/).includes("is-hidden"), false);
    assert.equal(back.attributes["aria-hidden"], "false");
    assert.equal(restored.at(-1), "player-back");

    assert.equal(mounted.handleKey("DOWN"), false);
    assert.equal(mounted.handleKey("BACK"), false);
    mounted.destroy();
  } finally {
    globalThis.document = previousDocument;
  }
});

test("Magic Remote activity wakes the Player overlay and resets its delay", () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  const container = document.createElement("div");
  const timer = createTimerHarness();

  try {
    const mounted = playerScreen.mount(container, {
      channel: { streamId: 7, name: "TF1" },
      urlFactory: {
        hlsPlaybackUrl: () => "https://x.test/live/user/secret/7.m3u8"
      },
      setTimeoutFn: timer.setTimeoutFn,
      clearTimeoutFn: timer.clearTimeoutFn,
      onBack() {}
    });
    const player = findByClass(container, "player-screen");
    const video = findByClass(container, "video-player");
    const overlay = findByClass(container, "player-overlay");

    video.listeners.playing();
    for (const eventName of ["mousemove", "mouseover", "click"]) {
      timer.advanceBy(3000);
      assert.equal(overlay.className.split(/\s+/).includes("is-hidden"), true);
      player.listeners[eventName]();
      assert.equal(overlay.className.split(/\s+/).includes("is-hidden"), false);
      assert.equal(timer.pendingCount(), 1);
    }

    mounted.destroy();
  } finally {
    globalThis.document = previousDocument;
  }
});

test("player error stays visible and cleanup removes timers, listeners, and playback source", () => {
  const previousDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  const container = document.createElement("div");
  const timer = createTimerHarness();

  try {
    const mounted = playerScreen.mount(container, {
      channel: { streamId: 7, name: "TF1" },
      urlFactory: {
        hlsPlaybackUrl: () => "https://x.test/live/user/secret/7.m3u8"
      },
      setTimeoutFn: timer.setTimeoutFn,
      clearTimeoutFn: timer.clearTimeoutFn,
      onBack() {}
    });
    const player = findByClass(container, "player-screen");
    const video = findByClass(container, "video-player");
    const overlay = findByClass(container, "player-overlay");
    const back = findByClass(container, "player-back");
    const error = findByClass(container, "player-error");

    assert.equal(video.loadCalls, 1);
    assert.equal(Object.keys(video.listeners).length, 3);
    assert.deepEqual(
      Object.keys(player.listeners).sort(),
      ["click", "mousemove", "mouseover"]
    );

    video.listeners.playing();
    timer.advanceBy(3000);
    assert.equal(overlay.className.split(/\s+/).includes("is-hidden"), true);

    video.listeners.error();
    assert.equal(overlay.className.split(/\s+/).includes("is-hidden"), false);
    assert.equal(back.attributes["aria-hidden"], "false");
    assert.equal(error.textContent, "Cette chaîne ne peut pas être lue sur cette TV.");
    assert.equal(timer.pendingCount(), 0);
    timer.advanceBy(6000);
    assert.equal(overlay.className.split(/\s+/).includes("is-hidden"), false);

    mounted.destroy();

    assert.equal(timer.pendingCount(), 0);
    assert.equal(video.src, "");
    assert.equal(video.pauseCalls, 1);
    assert.equal(video.loadCalls, 2);
    assert.deepEqual(video.listeners, {});
    assert.deepEqual(player.listeners, {});
  } finally {
    globalThis.document = previousDocument;
  }
});

test("restores the expanded channel and category when leaving the player", async () => {
  const previous = globalThis.document;
  globalThis.document = createFakeDocument();
  try {
    const state = globalThis.PopcornState.createLiveState();
    const catalog = {
      categories: [{ id: "7", name: "Cinéma" }, { id: "8", name: "Sport" }],
      channels: Array.from({ length: 130 }, (_, i) => ({
        streamId: i + 1, categoryId: i < 5 ? "8" : "7", name: "TV " + (i + 1)
      }))
    };
    const container = document.createElement("div");
    const restored = [];
    let selected;
    const deps = {
      state, initialCatalog: catalog,
      focusManager: { restore: id => restored.push(id) },
      onOpenChannel: channel => { selected = channel.streamId; }
    };
    const list = liveScreen.mount(container, deps);
    findAllByAttribute(container, "data-focus-zone", "categories").find(node => node.id === "category-7").listeners.click();
    findByClass(container, "load-more-button").listeners.click();
    await nextTimer();
    assert.equal(restored.at(-1), "channel-126");
    findAllByAttribute(container, "data-focus-zone", "channels").find(node => node.id === "channel-128").listeners.click();
    list.destroy();
    const back = liveScreen.mount(container, { ...deps, restoreFocusId: "channel-" + selected });
    await nextTimer();
    assert.equal(restored.at(-1), "channel-128");
    assert.equal(state.snapshot().selectedCategoryId, "7");
    assert.equal(findAllByAttribute(container, "data-focus-zone", "channels").length, 125);
    back.destroy();
  } finally { globalThis.document = previous; }
});

test("paused media keeps controls visible, saves the position and retains Back on failure", () => {
  const previous = globalThis.document;
  const events = new EventTarget();
  globalThis.document = createFakeDocument();
  globalThis.addEventListener = document.addEventListener = events.addEventListener.bind(events);
  globalThis.removeEventListener = document.removeEventListener = events.removeEventListener.bind(events);
  try {
    const timer = createTimerHarness();
    const container = document.createElement("div");
    const saved = [];
    const restored = [];
    const controller = playerScreen.mount(container, {
      media: { kind: "series", id: 123, name: "Épisode 1", start: 90, extension: "mp4" },
      urlFactory: { mediaPlaybackUrl: (kind, id, ext) => kind + "/" + id + "." + ext },
      focusManager: { restore: id => restored.push(id) },
      onProgress: (...args) => saved.push(args),
      onBack() {},
      setTimeoutFn: timer.setTimeoutFn, clearTimeoutFn: timer.clearTimeoutFn
    });
    const video = findByClass(container, "video-player");
    assert.equal(video.src, "series/123.mp4");
    video.duration = 150;
    video.listeners.loadedmetadata();
    assert.equal(video.currentTime, 90);
    video.listeners.playing();
    assert.equal(controller.handleKey("FORWARD"), true);
    video.listeners.pause();
    timer.advanceBy(4000);
    assert.equal(timer.pendingCount(), 0);
    assert.deepEqual(saved.at(-1), [100, 150, false]);
    video.listeners.error();
    assert.equal(restored.at(-1), "player-back");
    assert.match(findByClass(container, "player-error").textContent, /autre version/);
    controller.destroy();
    const count = saved.length;
    events.dispatchEvent(new Event("pagehide"));
    assert.equal(saved.length, count);
  } finally {
    globalThis.document = previous;
    delete globalThis.addEventListener;
    delete globalThis.removeEventListener;
  }
});

test("Back closes the station source selector without leaving the player", () => {
  const oldDocument = globalThis.document;
  globalThis.document = createFakeDocument();
  try {
    const container = document.createElement("div");
    const sources = [{ streamId: 11, label: "HD" }, { streamId: 12, label: "Full HD" }];
    let focused, selected;
    const player = playerScreen.mount(container, {
      channel: { name: "TV", streamId: 11, sources },
      focusManager: { focus(node) { focused = node.id; }, restore(id) { focused = id; } },
      selectSource(source) { selected = source; },
      onBack() { throw new Error("Must stay in the player"); },
      urlFactory: { hlsPlaybackUrl: id => "https://example.test/" + id }
    });
    const button = findByClass(container, "player-action");
    button.listeners.click();
    assert.equal(focused, "source-0");
    assert.equal(player.handleKey("BACK"), true);
    assert.equal(focused, "player-sources");
    assert.equal(findByClass(container, "player-sources"), null);
    button.listeners.click();
    findByClass(container, "player-sources").children[1].listeners.click();
    assert.deepEqual(selected, { streamId: 12, label: "Full HD" });
    player.destroy();
  } finally { globalThis.document = oldDocument; }
});

test("Back during Xtream validation cannot replace the active account after a late reply", async () => {
  const previous = globalThis.document;
  globalThis.document = createFakeDocument();
  try {
    let finish;
    let attempts = 0;
    let writes = 0;
    const container = document.createElement("div");
    const screen = configScreen.mount(container, {
      initialConfig: { baseUrl: "https://example.test", username: "demo", password: "fake" },
      storage: { saveConfig() { writes++; return Promise.resolve(); } },
      createClient: () => ({ liveCatalog(verifyAccount) {
        assert.equal(verifyAccount, true);
        attempts++;
        return new Promise(resolve => { finish = resolve; });
      } }),
      onConnected() { writes++; }
    });
    const submit = findByClass(container, "primary-button");
    submit.listeners.click();
    submit.listeners.click();
    assert.equal(attempts, 1);
    screen.destroy();
    finish({ categories: [], channels: [{ streamId: 1, name: "TV" }] });
    await new Promise(resolve => setImmediate(resolve));
    assert.equal(writes, 0);
  } finally { globalThis.document = previous; }
});
