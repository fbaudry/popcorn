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
      paused: function () {
        playing = false;
        cancelHide();
        setVisible(true);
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
    var media = dependencies.media;
    var channel = media || dependencies.channel;
    var model = playerModel(channel);
    var screen = element("main", "player-screen screen");
    var video = element("video", "video-player");
    var overlay = element("div", "player-overlay");
    var title = element("h1", "player-title", model.title);
    var status = element("p", "player-status", "Chargement…");
    var error = element("p", "player-error", "");
    var back = element("button", "player-back", "Retour");
    var variants = !media && channel.sources;
    var selected = dependencies.source || variants && variants[0] || channel;
    var sourceMenu;
    var sourceButton;
    var source = media
      ? dependencies.urlFactory.mediaPlaybackUrl(media.kind, media.id, media.extension)
      : dependencies.urlFactory.hlsPlaybackUrl(selected.streamId);
    var buttons = element("div", "player-buttons");
    var controls = [back];
    var primary = back;
    var played = false;
    var failed = false;
    var started = false;
    var ended = false;
    var lastSaved = 0;
    var progress = element("p", "player-time", "");
    var bar = element("progress", "player-progress");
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
      } else {
        overlay.classList.add("is-hidden");
      }
      controls.forEach(function (control) {
        control.setAttribute("aria-hidden", visible ? "false" : "true");
      });
    }

    function registerActivity() {
      if (sourceMenu) return false;
      var wokeOverlay = overlayController.activity();
      if (wokeOverlay && dependencies.focusManager) {
        dependencies.focusManager.restore(primary.id);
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
    function control(label, id, action) {
      var button = element("button", "player-action", label);
      button.id = id;
      button.type = "button";
      button.setAttribute("data-focusable", "true");
      button.addEventListener("click", action);
      controls.push(button);
      buttons.appendChild(button);
      return button;
    }

    function play() {
      var result = video.play();
      if (result && result.catch) result.catch(function (reason) {
        if (destroyed || (reason && reason.name === "AbortError")) return;
        if (media && reason && reason.name === "NotAllowedError") {
          status.textContent = "Appuyez sur Lecture pour démarrer.";
          primary.textContent = "Lecture";
        } else onError();
      });
    }

    function seek(delta) {
      if (!isFinite(video.duration) || video.duration <= 0 || failed) return;
      try { video.currentTime = Math.min(video.duration - 0.1, Math.max(0, video.currentTime + delta)); }
      catch (exception) { status.textContent = "Déplacement indisponible sur cette vidéo."; }
    }

    function save() {
      if (!played || !dependencies.onProgress || failed) return;
      lastSaved = Date.now();
      dependencies.onProgress(video.currentTime || 0, video.duration || 0, ended);
    }

    function update() {
      var position = video.currentTime || 0;
      var duration = video.duration;
      var clock = root.PopcornLibrary.clock;
      progress.textContent = clock(position) + (isFinite(duration) ? "  /  " + clock(duration) : "");
      if (isFinite(duration) && duration > 0) {
        bar.max = duration;
        bar.value = position;
      }
      if (Date.now() - lastSaved >= 10000) save();
    }

    function onPause() {
      if (destroyed || failed) return;
      primary.textContent = "Lecture";
      overlayController.paused();
      save();
    }

    function resume() {
      if (media.start > 0 && (!isFinite(video.duration) || media.start < video.duration)) {
        try { video.currentTime = media.start; }
        catch (exception) { status.textContent = "Reprise indisponible sur cette vidéo."; }
      }
    }

    function onEnded() {
      ended = true;
      onPause();
      primary.textContent = "Revoir";
    }

    function onHide() {
      if (document.hidden) save();
    }

    if (media) {
      overlay.appendChild(bar);
      overlay.appendChild(progress);
      control("− 10 s", "player-rewind", function () { seek(-10); });
      primary = control("Pause", "player-toggle", function () {
        if (video.paused) play();
        else video.pause();
      });
      control("+ 10 s", "player-forward", function () { seek(10); });
      video.addEventListener("loadedmetadata", resume);
      video.addEventListener("pause", onPause);
      video.addEventListener("timeupdate", update);
      video.addEventListener("seeked", save);
      video.addEventListener("ended", onEnded);
      root.addEventListener("pagehide", save);
      document.addEventListener("visibilitychange", onHide);
    }
    if (dependencies.toggleFavorite) {
      var favorite = control(dependencies.favoriteLabel(), "player-favorite", function () {
        dependencies.toggleFavorite();
        favorite.textContent = dependencies.favoriteLabel();
      });
    }
    if (variants && variants.length > 1) {
      sourceButton = control("Sources · " + selected.label, "player-sources", openSources);
    }

    function closeSources() {
      overlay.removeChild(sourceMenu);
      sourceMenu = null;
      buttons.style.display = "";
      dependencies.focusManager.focus(sourceButton);
      if (!failed && !video.paused) overlayController.playing();
    }

    function openSources() {
      if (sourceMenu) return;
      overlayController.paused();
      buttons.style.display = "none";
      sourceMenu = element("div", "player-sources");
      sourceMenu.setAttribute("data-scroll-container", "true");
      var current;
      variants.forEach(function (variant, i) {
        var active = variant === selected;
        var option = element("button", "player-action", (active ? "✓   " : "") + variant.label);
        option.id = "source-" + i;
        option.type = "button";
        option.setAttribute("data-focusable", "true");
        option.addEventListener("click", function () {
          if (active) closeSources();
          else dependencies.selectSource(variant);
        });
        if (active) current = option;
        sourceMenu.appendChild(option);
      });
      overlay.appendChild(sourceMenu);
      dependencies.focusManager.focus(current);
    }

    buttons.appendChild(back);
    overlay.appendChild(buttons);
    screen.appendChild(video);
    screen.appendChild(overlay);
    container.innerHTML = "";
    container.appendChild(screen);

    function onCanPlay() {
      if (destroyed || started || failed) return;
      started = true;
      play();
    }

    function onPlaying() {
      if (destroyed || failed) return;
      status.textContent = "";
      ended = false;
      if (media) primary.textContent = "Pause";
      if (!played) {
        played = true;
        save();
      }
      overlay.classList.add("is-playing");
      if (!sourceMenu) overlayController.playing();
    }

    function onError() {
      if (destroyed || failed) return;
      status.textContent = "";
      save();
      failed = true;
      error.textContent = media ? "Lecture impossible sur cette TV. Revenez à la fiche pour essayer une autre version."
        : "Cette chaîne ne peut pas être lue sur cette TV.";
      if (media) {
        controls.forEach(function (button) { button.disabled = button !== back; });
        primary = back;
      }
      overlay.classList.remove("is-playing");
      overlayController.error();
      if (!sourceMenu && dependencies.focusManager) dependencies.focusManager.restore(primary.id);
    }

    video.addEventListener("canplay", onCanPlay);
    video.addEventListener("playing", onPlaying);
    video.addEventListener("error", onError);
    screen.addEventListener("mousemove", onPointerActivity);
    screen.addEventListener("mouseover", onPointerActivity);
    screen.addEventListener("click", onPointerActivity);
    video.src = source;
    video.load();
    if (dependencies.focusManager) dependencies.focusManager.restore(primary.id);

    return {
      handleKey: function (key) {
        if (key === "BACK" && sourceMenu) { closeSources(); return true; }
        if (key === "STOP") { dependencies.onBack(); return true; }
        if (media && !failed && /^(PLAY|PAUSE|FORWARD|REWIND)$/.test(key)) {
          registerActivity();
          if (key === "PLAY") play();
          if (key === "PAUSE") video.pause();
          if (key === "FORWARD") seek(10);
          if (key === "REWIND") seek(-10);
          return true;
        }
        if (!/^(LEFT|RIGHT|UP|DOWN|OK)$/.test(key || "")) return false;
        return registerActivity();
      },
      destroy: function () {
        destroyed = true;
        if (media) {
          save();
          root.removeEventListener("pagehide", save);
          document.removeEventListener("visibilitychange", onHide);
          video.removeEventListener("loadedmetadata", resume);
          video.removeEventListener("pause", onPause);
          video.removeEventListener("timeupdate", update);
          video.removeEventListener("seeked", save);
          video.removeEventListener("ended", onEnded);
        }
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
