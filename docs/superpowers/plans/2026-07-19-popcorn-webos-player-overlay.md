# Popcorn webOS Automatic Player Overlay Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Masquer automatiquement le nom de la chaîne et le bouton « Retour » trois secondes après le début de la lecture, puis les réveiller à la première activité de la télécommande ou du Magic Remote.

**Architecture:** Ajouter dans `playerScreen.js` un contrôleur d’overlay pur, sans dépendance au DOM, qui possède le timer et les états lecture/erreur/visibilité. L’écran Player traduit ensuite les changements de visibilité en classe CSS et en `aria-hidden`, expose `handleKey` au routeur existant et raccorde l’activité pointeur. Le routeur applicatif reste inchangé : sa priorité actuelle sur la touche Retour garantit une sortie immédiate du lecteur, overlay visible ou caché.

**Tech Stack:** JavaScript ES5 compatible webOS 4.x, DOM natif, `<video>`, CSS Flexbox/transitions, Node.js `node:test`, LG webOS TV CLI.

---

## File Map

- Modify: `webos/js/screens/playerScreen.js`
  - Définit le contrôleur d’inactivité testable.
  - Raccorde le cycle vidéo, les touches, le Magic Remote et le nettoyage.
  - Continue de retirer immédiatement l’URL de lecture contenant les identifiants.
- Modify: `webos/css/app.css`
  - Ajoute le fondu et l’état `.player-overlay.is-hidden` sans changer la géométrie vidéo.
- Modify: `webos/tests/screensAndApp.test.mjs`
  - Ajoute une horloge factice déterministe.
  - Vérifie le délai exact, les remises à zéro, l’erreur, le réveil, l’accessibilité et le nettoyage.
- Modify: `docs/architecture.md`
  - Documente le contrôleur local du Player et le contrat d’entrée.
- Modify: `docs/deployment/lg-webos.md`
  - Étend la recette physique LG au masquage/réveil de l’overlay.
- Do not modify: `webos/js/app.js`
  - `onKeyDown` traite déjà `BACK` sur la route `player` avant `activeScreen.handleKey`.

### Task 1: Build the deterministic overlay controller

**Files:**
- Modify: `webos/tests/screensAndApp.test.mjs:120`
- Modify: `webos/tests/screensAndApp.test.mjs:777`
- Modify: `webos/js/screens/playerScreen.js:9`

- [ ] **Step 1: Add a deterministic timer harness to the screen test file**

Insert this helper immediately after `nextTimer()` in `webos/tests/screensAndApp.test.mjs`:

```js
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
```

- [ ] **Step 2: Write failing controller lifecycle tests**

Insert these tests immediately after `player model exposes only safe user-facing state`:

```js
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
```

- [ ] **Step 3: Run the focused test file and verify the new tests fail**

Run:

```bash
cd webos
node --test tests/screensAndApp.test.mjs
```

Expected: FAIL on the four new tests with `playerScreen.createOverlayController is not a function`; all pre-existing tests remain green.

- [ ] **Step 4: Add the pure overlay controller**

Insert this code between `element` and `playerModel` in `webos/js/screens/playerScreen.js`:

```js
  var OVERLAY_HIDE_DELAY_MS = 3000;

  function createOverlayController(options) {
    var config = options || {};
    var setTimeoutFn = config.setTimeoutFn || function (callback, delay) {
      return root.setTimeout(callback, delay);
    };
    var clearTimeoutFn = config.clearTimeoutFn || function (timerId) {
      root.clearTimeout(timerId);
    };
    var onVisibilityChange = config.onVisibilityChange || function () {};
    var playing = false;
    var failed = false;
    var visible = true;
    var destroyed = false;
    var timerId = null;

    function cancelHide() {
      if (timerId === null) return;
      clearTimeoutFn(timerId);
      timerId = null;
    }

    function setVisible(nextVisible) {
      if (visible === nextVisible) return;
      visible = nextVisible;
      onVisibilityChange(visible);
    }

    function scheduleHide() {
      cancelHide();
      if (destroyed || failed || !playing) return;
      timerId = setTimeoutFn(function () {
        timerId = null;
        if (destroyed || failed) return;
        setVisible(false);
      }, OVERLAY_HIDE_DELAY_MS);
    }

    return {
      playing: function () {
        if (destroyed || failed) return;
        playing = true;
        scheduleHide();
      },
      activity: function () {
        var wasHidden;
        if (destroyed) return false;
        wasHidden = !visible;
        setVisible(true);
        if (!failed) scheduleHide();
        return wasHidden;
      },
      error: function () {
        if (destroyed) return;
        failed = true;
        cancelHide();
        setVisible(true);
      },
      isVisible: function () {
        return visible;
      },
      destroy: function () {
        destroyed = true;
        cancelHide();
      }
    };
  }
```

Replace the API declaration at the bottom of the file with:

```js
  var api = {
    playerModel: playerModel,
    createOverlayController: createOverlayController,
    mount: mount
  };
```

- [ ] **Step 5: Run the focused test file and verify the controller tests pass**

Run:

```bash
cd webos
node --test tests/screensAndApp.test.mjs
```

Expected: PASS with zero failures. The new tests prove no timer during loading, a 3,000 ms deadline, activity reset, error lock and timer cancellation.

- [ ] **Step 6: Commit the controller and its tests**

```bash
git add webos/js/screens/playerScreen.js webos/tests/screensAndApp.test.mjs
git commit -m "feat(webos): add player overlay timer controller"
```

### Task 2: Integrate the overlay with video, remote input and Magic Remote

**Files:**
- Modify: `webos/tests/screensAndApp.test.mjs:790`
- Modify: `webos/js/screens/playerScreen.js:17`
- Modify: `webos/css/app.css:289`

- [ ] **Step 1: Write failing Player DOM and input integration tests**

Insert these two tests before the existing Player cleanup test:

```js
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
```

- [ ] **Step 2: Expand the existing cleanup test to cover error priority, timer and pointer cleanup**

Replace `player cleanup stops playback and removes the credential-bearing source` with:

```js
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
```

- [ ] **Step 3: Run the focused test file and verify integration is still absent**

Run:

```bash
cd webos
node --test tests/screensAndApp.test.mjs
```

Expected: FAIL because `mount()` does not yet expose `handleKey`, does not toggle `is-hidden`/`aria-hidden`, and does not register the three pointer listeners. The Task 1 controller tests stay green.

- [ ] **Step 4: Replace Player mount integration with the complete overlay behavior**

Replace `webos/js/screens/playerScreen.js` with:

```js
(function (root) {
  function element(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  var OVERLAY_HIDE_DELAY_MS = 3000;

  function createOverlayController(options) {
    var config = options || {};
    var setTimeoutFn = config.setTimeoutFn || function (callback, delay) {
      return root.setTimeout(callback, delay);
    };
    var clearTimeoutFn = config.clearTimeoutFn || function (timerId) {
      root.clearTimeout(timerId);
    };
    var onVisibilityChange = config.onVisibilityChange || function () {};
    var playing = false;
    var failed = false;
    var visible = true;
    var destroyed = false;
    var timerId = null;

    function cancelHide() {
      if (timerId === null) return;
      clearTimeoutFn(timerId);
      timerId = null;
    }

    function setVisible(nextVisible) {
      if (visible === nextVisible) return;
      visible = nextVisible;
      onVisibilityChange(visible);
    }

    function scheduleHide() {
      cancelHide();
      if (destroyed || failed || !playing) return;
      timerId = setTimeoutFn(function () {
        timerId = null;
        if (destroyed || failed) return;
        setVisible(false);
      }, OVERLAY_HIDE_DELAY_MS);
    }

    return {
      playing: function () {
        if (destroyed || failed) return;
        playing = true;
        scheduleHide();
      },
      activity: function () {
        var wasHidden;
        if (destroyed) return false;
        wasHidden = !visible;
        setVisible(true);
        if (!failed) scheduleHide();
        return wasHidden;
      },
      error: function () {
        if (destroyed) return;
        failed = true;
        cancelHide();
        setVisible(true);
      },
      isVisible: function () {
        return visible;
      },
      destroy: function () {
        destroyed = true;
        cancelHide();
      }
    };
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
    var overlayController = createOverlayController({
      setTimeoutFn: dependencies.setTimeoutFn,
      clearTimeoutFn: dependencies.clearTimeoutFn,
      onVisibilityChange: applyOverlayVisibility
    });

    function applyOverlayVisibility(visible) {
      if (destroyed) return;
      if (visible) {
        overlay.classList.remove("is-hidden");
        back.setAttribute("aria-hidden", "false");
      } else {
        overlay.classList.add("is-hidden");
        back.setAttribute("aria-hidden", "true");
      }
    }

    function registerActivity() {
      var wokeOverlay = overlayController.activity();
      if (wokeOverlay && dependencies.focusManager) {
        dependencies.focusManager.restore(back.id);
      }
      return wokeOverlay;
    }

    function onPointerActivity() {
      registerActivity();
    }

    video.autoplay = true;
    video.controls = false;
    video.setAttribute("playsinline", "true");
    error.setAttribute("role", "alert");
    back.type = "button";
    back.id = "player-back";
    back.setAttribute("data-focusable", "true");
    back.setAttribute("aria-hidden", "false");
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
      overlayController.playing();
    }

    function onError() {
      if (destroyed) return;
      status.textContent = "";
      error.textContent = "Cette chaîne ne peut pas être lue sur cette TV.";
      overlay.classList.remove("is-playing");
      overlayController.error();
      if (dependencies.focusManager) dependencies.focusManager.restore(back.id);
    }

    video.addEventListener("canplay", onCanPlay);
    video.addEventListener("playing", onPlaying);
    video.addEventListener("error", onError);
    screen.addEventListener("mousemove", onPointerActivity);
    screen.addEventListener("mouseover", onPointerActivity);
    screen.addEventListener("click", onPointerActivity);
    video.src = source;
    video.load();
    if (dependencies.focusManager) dependencies.focusManager.restore(back.id);

    return {
      handleKey: function (key) {
        if (!/^(LEFT|RIGHT|UP|DOWN|OK)$/.test(key || "")) return false;
        return registerActivity();
      },
      destroy: function () {
        destroyed = true;
        overlayController.destroy();
        video.removeEventListener("canplay", onCanPlay);
        video.removeEventListener("playing", onPlaying);
        video.removeEventListener("error", onError);
        screen.removeEventListener("mousemove", onPointerActivity);
        screen.removeEventListener("mouseover", onPointerActivity);
        screen.removeEventListener("click", onPointerActivity);
        video.pause();
        video.removeAttribute("src");
        video.load();
      }
    };
  }

  var api = {
    playerModel: playerModel,
    createOverlayController: createOverlayController,
    mount: mount
  };
  root.PopcornPlayerScreen = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
```

- [ ] **Step 5: Add the opacity transition without changing Player layout**

Replace the current `.player-overlay` block in `webos/css/app.css` and add the hidden state immediately after it:

```css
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
  opacity: 1;
  background: linear-gradient(transparent 50%, rgba(0, 0, 0, 0.88));
  transition: opacity 180ms ease;
}

.player-overlay.is-hidden {
  opacity: 0;
  pointer-events: none;
}
```

Keep the existing `.player-overlay.is-playing .player-status` rule directly below these blocks.

- [ ] **Step 6: Run focused tests and project checks**

Run:

```bash
cd webos
node --test tests/screensAndApp.test.mjs
npm run check
```

Expected:

- the screen test file passes with zero failures;
- `npm run check` prints `webOS project checks passed`;
- no ES5 syntax or project-shape regression is reported for production JavaScript.

- [ ] **Step 7: Commit the integrated Player behavior**

```bash
git add webos/js/screens/playerScreen.js webos/css/app.css webos/tests/screensAndApp.test.mjs
git commit -m "feat(webos): auto-hide player overlay"
```

### Task 3: Document the runtime contract and LG acceptance checks

**Files:**
- Modify: `docs/architecture.md:128`
- Modify: `docs/deployment/lg-webos.md:157`

- [ ] **Step 1: Document the Player overlay architecture**

Insert this paragraph immediately after the existing webOS paragraph that ends
with ``webos/scripts/check.mjs` enforces that contract.`` in
`docs/architecture.md`:

```markdown
The fullscreen webOS Player owns a DOM-independent overlay controller with
injectable timer functions. The overlay remains visible during loading and
errors, hides 3,000 ms after playback starts, and wakes on D-pad, OK, or Magic
Remote activity. A hidden overlay removes its Return button from focus with
`aria-hidden`; the first wake-up key is consumed, while the application router
keeps priority over Back so it always exits playback immediately.
```

- [ ] **Step 2: Extend the physical-TV acceptance checklist**

Replace items 19 through 23 in `docs/deployment/lg-webos.md` with:

```markdown
19. OK ouvre une chaîne en plein écran ; le nom de la chaîne, l’état et le
    bouton Retour restent visibles pendant le chargement.
20. Trois secondes après le début réel de la lecture, l’overlay disparaît avec
    un fondu court sans interrompre la vidéo.
21. Overlay caché, la première flèche ou pression sur OK affiche l’overlay et
    replace le focus sur Retour sans fermer le lecteur.
22. Overlay visible, les flèches et OK conservent leur comportement et
    redémarrent le délai de trois secondes.
23. Un mouvement, survol ou clic du Magic Remote affiche l’overlay et redémarre
    le délai.
24. La touche Retour ferme immédiatement le lecteur, overlay visible ou caché,
    puis replace le focus sur la même chaîne.
25. Un échec de lecture annule le masquage, affiche un message sûr et laisse
    l’action Retour fonctionnelle.
26. Une relance conserve la configuration, affiche le catalogue en cache et
    déclenche automatiquement son actualisation.
27. Pour changer de compte, un reset affiche de nouveau la configuration ; ce
    test destructif ne doit être exécuté que lorsqu’une réinitialisation est
    explicitement voulue.
28. Aucun écran Films, Séries, Favoris, Reprendre ou Réglages n’est présent.
```

- [ ] **Step 3: Review the rendered Markdown diff**

Run:

```bash
git diff --check
git diff -- docs/architecture.md docs/deployment/lg-webos.md
```

Expected: `git diff --check` exits with no output. The diff mentions the 3,000 ms controller contract once in architecture and adds the loading, fade, D-pad/OK, Magic Remote, Back and error checks to the LG guide.

- [ ] **Step 4: Commit the documentation**

```bash
git add docs/architecture.md docs/deployment/lg-webos.md
git commit -m "docs(webos): document player overlay behavior"
```

### Task 4: Run complete validation, package and verify on the LG TV

**Files:**
- Verify: `webos/`
- Verify: Android/shared repository checks
- Artifact: `webos/com.popcorn.live.webos_0.2.0_all.ipk` (ignored by Git)

- [ ] **Step 1: Run the complete webOS test suite**

Run:

```bash
cd webos
npm test
```

Expected: every Node test passes with `fail 0`, including controller timing, Player DOM/input integration, navigation, storage and Xtream service contracts.

- [ ] **Step 2: Run the webOS structural and compatibility checks**

Run:

```bash
cd webos
npm run check
```

Expected: `webOS project checks passed`.

- [ ] **Step 3: Run the repository-required checks**

Run from the repository root:

```bash
./scripts/check.sh
```

Expected: Gradle completes `:app:testDebugUnitTest` and `:app:lintDebug` successfully. This confirms that the separate webOS work did not disturb the Android application.

- [ ] **Step 4: Build the installable IPK**

Run:

```bash
cd webos
npm run package
```

Expected: the command reruns webOS checks and creates `webos/com.popcorn.live.webos_0.2.0_all.ipk` without packaging tests, scripts or generated channel logos.

- [ ] **Step 5: Confirm the TV target before changing it**

Run:

```bash
ares-device -i --device lg-tv
```

Expected: the configured LG TV responds in Developer Mode. If it does not respond, stop before installation and report the connection state; do not reset the app.

- [ ] **Step 6: Install without resetting Xtream data and launch**

Run:

```bash
cd webos
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Expected: version `0.2.0` installs and launches on `lg-tv` while preserving the current local configuration and cached catalog. Do not set `POPCORN_RESET_APP=1`.

- [ ] **Step 7: Perform the focused physical-TV acceptance**

On the LG TV:

1. Open a known playable channel.
2. Confirm that the channel name, loading state and Return button stay visible until `playing`.
3. Confirm that the overlay fades after about three seconds and playback continues.
4. With the overlay hidden, press a direction once and confirm that it only wakes the overlay.
5. Let it hide again, press OK once and confirm that the Player stays open with Return focused.
6. With the overlay visible, press OK on Return and confirm that the catalog opens.
7. Reopen the channel, let the overlay hide, and confirm that the hardware Back key exits immediately.
8. Reopen the channel and confirm that Magic Remote movement, hover and click wake/reset the overlay.
9. If a playback error can be produced without changing credentials or provider data, confirm that its message and Return remain visible for more than three seconds.
10. Return to the catalog and confirm that focus is restored to the opened channel.

Expected: all applicable checks pass. Record the playback-error check as not applicable when it cannot be triggered safely.

- [ ] **Step 8: Check final repository state**

Run:

```bash
git status --short
git log -4 --oneline
```

Expected: no tracked source or documentation changes remain uncommitted. The ignored IPK may remain locally, and the log contains the controller, Player integration and documentation commits.
