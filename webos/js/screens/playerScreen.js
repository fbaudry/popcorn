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
