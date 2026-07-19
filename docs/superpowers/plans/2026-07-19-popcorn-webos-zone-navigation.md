# Popcorn webOS Zone Navigation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make D-pad transitions between categories, search, and the channel grid deterministic, including an Up movement that remains inside the channel zone below the first row.

**Architecture:** Keep the shared focus manager generic and expose its current element through a read-only accessor. The Live screen owns a small zone-aware key handler and returns it to the application router; the router gives that screen handler first refusal before falling back to the existing spatial algorithm. Channel Up is always consumed by the Live screen: the first row enters search, while lower rows choose a target only among channel cards by vertical distance and then horizontal distance.

**Tech Stack:** Plain ES5-compatible JavaScript for LG webOS, Node.js built-in test runner, LG webOS TV CLI, existing Popcorn focus and screen modules.

---

## File map

- Modify `webos/js/focus.js`: expose the element currently owned by the focus manager.
- Modify `webos/js/screens/liveScreen.js`: mark focus zones, resolve the three boundary transitions, and expose `handleKey`.
- Modify `webos/js/app.js`: let the active screen handle a directional key before the generic focus manager.
- Modify `webos/tests/focus.test.mjs`: verify the new read-only current-element accessor.
- Modify `webos/tests/screensAndApp.test.mjs`: cover every approved zone boundary and router precedence.

No CSS, persistence, Xtream service, or player change is required.

### Task 1: Expose the current focused element

**Files:**
- Modify: `webos/js/focus.js:83-102`
- Test: `webos/tests/focus.test.mjs:66-72`

- [ ] **Step 1: Extend the existing focus-state test**

Add assertions to the test named
`pointer hover and explicit restoration converge on the same focus state`:

```js
assert.equal(manager.handlePointerOver({ target: first }), true);
assert.equal(manager.currentId(), "first");
assert.equal(manager.currentElement(), first);
manager.restore("first");
assert.equal(first.focuses, 2);
assert.equal(manager.currentElement(), first);
```

- [ ] **Step 2: Run the focused test and verify it fails**

Run:

```bash
cd webos
node --test --test-name-pattern="pointer hover" tests/focus.test.mjs
```

Expected: FAIL because `manager.currentElement` is not defined.

- [ ] **Step 3: Add the read-only accessor**

In the object returned by `createFocusManager`, immediately after
`currentId`, add:

```js
currentElement: function () { return current; },
```

The relevant part of the returned API becomes:

```js
restore: function (id) {
  var match = visibleItems().filter(function (item) { return item.id === id; })[0];
  return focus(match || visibleItems()[0]);
},
currentId: function () { return current && current.id || ""; },
currentElement: function () { return current; },
handleKey: function (key) {
```

- [ ] **Step 4: Run the focused test and verify it passes**

Run:

```bash
cd webos
node --test --test-name-pattern="pointer hover" tests/focus.test.mjs
```

Expected: PASS with no failed tests.

- [ ] **Step 5: Commit**

```bash
git add webos/js/focus.js webos/tests/focus.test.mjs
git commit -m "feat(webos): expose current focus element"
```

### Task 2: Implement Live-screen boundary navigation

**Files:**
- Modify: `webos/js/screens/liveScreen.js:20-28`
- Modify: `webos/js/screens/liveScreen.js:47-59`
- Modify: `webos/js/screens/liveScreen.js:100-150`
- Modify: `webos/js/screens/liveScreen.js:244-255`
- Test: `webos/tests/screensAndApp.test.mjs`

- [ ] **Step 1: Add a minimal zone-node test helper**

Add this helper below `nextTimer` in
`webos/tests/screensAndApp.test.mjs`:

```js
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
```

- [ ] **Step 2: Write the failing category-boundary tests**

Add:

```js
test("category Right enters the first visible channel", () => {
  const category = zoneNode("categories");
  const firstChannel = zoneNode("channels", 200);
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => category,
    channelElements: () => [firstChannel],
    searchElement: () => null,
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
    searchElement: () => null,
    selectedCategoryElement: () => category,
    firstCategoryElement: () => category,
    focus: () => {
      throw new Error("focus must not be called");
    }
  });

  assert.equal(handleKey("RIGHT"), true);
});
```

- [ ] **Step 3: Write the failing channel-boundary tests**

Add:

```js
test("channel Up reaches search only from the first logical row", () => {
  const search = zoneNode("search");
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
    searchElement: () => search,
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("UP"), true);
  assert.deepEqual(focused, [search]);

  current = lowerChannel;
  assert.equal(handleKey("UP"), true);
  assert.deepEqual(focused, [search, middlePeer]);
});

test("channel Up is consumed when its zone has no transition target", () => {
  const channel = zoneNode("channels", 420, 240);
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => channel,
    channelElements: () => [channel],
    searchElement: () => null,
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: () => {
      throw new Error("focus must not be called");
    }
  });

  assert.equal(handleKey("UP"), true);
});

test("first-row detection tolerates webOS pixel rounding", () => {
  const search = zoneNode("search");
  const first = zoneNode("channels", 200);
  const roundedPeer = zoneNode("channels", 201.5);
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => roundedPeer,
    channelElements: () => [first, roundedPeer],
    searchElement: () => search,
    selectedCategoryElement: () => null,
    firstCategoryElement: () => null,
    focus: (element) => {
      focused.push(element);
      return true;
    }
  });

  assert.equal(handleKey("UP"), true);
  assert.deepEqual(focused, [search]);
});
```

- [ ] **Step 4: Write the failing search-boundary tests**

Add:

```js
test("search Left reaches the selected category with Toutes as fallback", () => {
  const search = zoneNode("search");
  const selected = zoneNode("categories");
  const all = zoneNode("categories");
  let selectedValue = selected;
  const focused = [];
  const handleKey = liveScreen.createZoneKeyHandler({
    currentElement: () => search,
    channelElements: () => [],
    searchElement: () => search,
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
```

- [ ] **Step 5: Run the Live-screen tests and verify they fail**

Run:

```bash
cd webos
node --test --test-name-pattern="category Right|channel Up|first-row|search Left" tests/screensAndApp.test.mjs
```

Expected: FAIL because `liveScreen.createZoneKeyHandler` is not defined.

- [ ] **Step 6: Implement the isolated zone handler**

Add these functions after `statusFor` in `webos/js/screens/liveScreen.js`:

```js
function zoneOf(element) {
  return element && element.getAttribute
    ? element.getAttribute("data-focus-zone") || ""
    : "";
}

function isFirstChannelRow(current, channels) {
  var currentTop;
  var minimumTop = Infinity;
  if (!current || !channels || !channels.length) return false;
  currentTop = current.getBoundingClientRect().top;
  channels.forEach(function (channel) {
    minimumTop = Math.min(minimumTop, channel.getBoundingClientRect().top);
  });
  return Math.abs(currentTop - minimumTop) <= 2;
}

function channelAbove(current, channels) {
  var currentRect;
  var currentCenter;
  var best = null;
  var bestVertical = Infinity;
  var bestHorizontal = Infinity;
  if (!current || !channels || !channels.length) return null;
  currentRect = current.getBoundingClientRect();
  currentCenter = currentRect.left + (currentRect.width || 0) / 2;
  channels.forEach(function (channel) {
    var candidateRect;
    var candidateCenter;
    var vertical;
    var horizontal;
    if (channel === current) return;
    candidateRect = channel.getBoundingClientRect();
    vertical = currentRect.top - candidateRect.top;
    if (vertical <= 2) return;
    candidateCenter = candidateRect.left + (candidateRect.width || 0) / 2;
    horizontal = Math.abs(currentCenter - candidateCenter);
    if (
      vertical < bestVertical ||
      (vertical === bestVertical && horizontal < bestHorizontal)
    ) {
      best = channel;
      bestVertical = vertical;
      bestHorizontal = horizontal;
    }
  });
  return best;
}

function createZoneKeyHandler(options) {
  return function (key) {
    var current = options.currentElement();
    var zone = zoneOf(current);
    var channels;
    var target;

    if (zone === "categories" && key === "RIGHT") {
      channels = options.channelElements();
      return channels.length ? options.focus(channels[0]) : true;
    }

    if (zone === "channels" && key === "UP") {
      channels = options.channelElements();
      target = isFirstChannelRow(current, channels)
        ? options.searchElement()
        : channelAbove(current, channels);
      return target ? options.focus(target) : true;
    }

    if (zone === "search" && key === "LEFT") {
      target = options.selectedCategoryElement() || options.firstCategoryElement();
      return target ? options.focus(target) : false;
    }

    return false;
  };
}
```

- [ ] **Step 7: Mark each catalog focus zone**

Add the search zone next to its existing focusable attribute:

```js
search.setAttribute("data-focusable", "true");
search.setAttribute("data-focus-zone", "search");
```

Add the category zone in `categoryButton`:

```js
button.setAttribute("data-focusable", "true");
button.setAttribute("data-focus-zone", "categories");
```

Add the channel zone in `channelCard`:

```js
button.setAttribute("data-focusable", "true");
button.setAttribute("data-focus-zone", "channels");
```

Do not give `refresh`, `edit`, or `loadMore` one of these three zones.

- [ ] **Step 8: Wire the handler into the mounted Live screen**

After `focusLater`, create the mounted handler:

```js
var handleZoneKey = createZoneKeyHandler({
  currentElement: function () {
    return dependencies.focusManager
      ? dependencies.focusManager.currentElement()
      : null;
  },
  channelElements: function () {
    return Array.prototype.slice.call(
      screen.querySelectorAll("[data-focus-zone='channels']")
    );
  },
  searchElement: function () {
    return search;
  },
  selectedCategoryElement: function () {
    return screen.querySelector(".category-button.is-selected");
  },
  firstCategoryElement: function () {
    return screen.querySelector("[data-focus-zone='categories']");
  },
  focus: function (target) {
    return dependencies.focusManager
      ? dependencies.focusManager.focus(target)
      : false;
  }
});
```

Return `handleKey` with `destroy`:

```js
return {
  handleKey: handleZoneKey,
  destroy: function () {
    destroyed = true;
  }
};
```

Export the helper for unit testing:

```js
var api = {
  initialsFor: initialsFor,
  statusFor: statusFor,
  createZoneKeyHandler: createZoneKeyHandler,
  mount: mount
};
```

- [ ] **Step 9: Run the targeted tests and verify they pass**

Run:

```bash
cd webos
node --test --test-name-pattern="category Right|channel Up|first-row|search Left" tests/screensAndApp.test.mjs
```

Expected: all selected tests PASS.

- [ ] **Step 10: Commit**

```bash
git add webos/js/screens/liveScreen.js webos/tests/screensAndApp.test.mjs
git commit -m "feat(webos): add zone-aware catalog navigation"
```

### Task 3: Give the active screen precedence in the key router

**Files:**
- Modify: `webos/js/app.js:102-119`
- Modify: `webos/js/app.js:138`
- Test: `webos/tests/screensAndApp.test.mjs`

- [ ] **Step 1: Write failing router-precedence tests**

Add:

```js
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
```

- [ ] **Step 2: Run the router tests and verify they fail**

Run:

```bash
cd webos
node --test --test-name-pattern="active screen|unhandled keys" tests/screensAndApp.test.mjs
```

Expected: FAIL because `appModule.handleDirectionalKey` is not defined.

- [ ] **Step 3: Implement the routing helper**

Add after `createApp` in `webos/js/app.js`:

```js
function handleDirectionalKey(options) {
  if (
    options.activeScreen &&
    options.activeScreen.handleKey &&
    options.activeScreen.handleKey(options.key)
  ) {
    return true;
  }

  if (
    options.targetTagName === "INPUT" &&
    (options.key === "LEFT" || options.key === "RIGHT")
  ) {
    return false;
  }

  if (options.key === "BACK") return false;
  return options.focusManager.handleKey(options.key);
}
```

Replace the input and generic directional branches inside `onKeyDown` with:

```js
} else {
  handled = handleDirectionalKey({
    key: key,
    targetTagName: tagName,
    activeScreen: activeScreen,
    focusManager: focusManager
  });
}
```

Export the helper:

```js
var api = {
  createApp: createApp,
  handleDirectionalKey: handleDirectionalKey,
  bootstrap: bootstrap
};
```

- [ ] **Step 4: Run the router tests and verify they pass**

Run:

```bash
cd webos
node --test --test-name-pattern="active screen|unhandled keys" tests/screensAndApp.test.mjs
```

Expected: both selected tests PASS.

- [ ] **Step 5: Run the complete webOS suite**

Run:

```bash
cd webos
npm test
```

Expected: all tests PASS with zero failures.

- [ ] **Step 6: Commit**

```bash
git add webos/js/app.js webos/tests/screensAndApp.test.mjs
git commit -m "feat(webos): route D-pad boundaries through active screen"
```

### Task 4: Validate, package, install, and test on LG TV

**Files:**
- Verify only; no source file is expected to change.

- [ ] **Step 1: Run the webOS structural check**

Run:

```bash
cd webos
npm run check
```

Expected: `webOS live TV project check passed`.

- [ ] **Step 2: Build the private-data-safe IPK**

Run:

```bash
cd webos
npm run package
```

Expected: `Create com.popcorn.live.webos_0.2.0_all.ipk` followed by `Success`.

- [ ] **Step 3: Inspect the package contents**

Run:

```bash
cd webos
ar p com.popcorn.live.webos_0.2.0_all.ipk data.tar.gz | tar -tzf -
```

Expected: application JavaScript, CSS, public assets, and the Xtream service are
present. `.env`, `.xtream.local.json`, `tests`, `scripts`, and
`assets/generated` are absent.

- [ ] **Step 4: Install without resetting local credentials**

Run:

```bash
cd webos
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Expected: installation succeeds and `com.popcorn.live.webos` launches. Do not
set `POPCORN_RESET_APP=1`, because that would erase the configuration already
stored on the TV.

- [ ] **Step 5: Verify the three transitions on the LG remote**

On the real catalog:

1. Focus a category and press Right. Expected: the first displayed channel is
   focused.
2. Move to a channel below the first row and press Up. Expected: focus moves to
   the channel above.
3. Move to a first-row channel and press Up. Expected: search is focused.
4. From search, press Left. Expected: the selected category is focused.
5. Enter a search with no results, focus a category, and press Right. Expected:
   focus stays on the category.
6. Clear the search and open a channel. Press Back. Expected: the same channel is
   focused again.

- [ ] **Step 6: Run the repository-wide required checks**

Run:

```bash
./scripts/check.sh
```

Expected: Gradle finishes with `BUILD SUCCESSFUL`.

- [ ] **Step 7: Confirm the worktree is clean**

Run:

```bash
git status --short
```

Expected: no output. If validation required a source correction, commit that
correction with its matching test first, rerun Steps 1–6, then check again.
