(function (root) {
  function hasConfig(config) {
    return !!(config && config.baseUrl && config.username && config.password);
  }

  function createApp(dependencies) {
    return {
      start: function () {
        return dependencies.storage.loadConfig().then(function (config) {
          if (hasConfig(config)) {
            return dependencies.showHome(config);
          } else {
            dependencies.showConfig();
          }
        }, function () {
          dependencies.showConfig();
        });
      }
    };
  }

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

  function bootstrap() {
    if (!root.document || !root.PopcornStorage || !root.PopcornFocus) return null;
    var container = root.document.getElementById("app");
    if (!container) return null;
    var storage = root.PopcornStorage.createStorage();
    var focusManager = root.PopcornFocus.createFocusManager(container);
    var activeScreen;
    var routes = [];
    var runtime = { route: "boot" };
    var client;
    var catalogs;
    var library;
    var notice;
    var noticeTimer;
    var infoCache = [];

    function fit() {
      var scale = Math.min(root.innerWidth / 1920, root.innerHeight / 1080);
      container.style.transform = "scale(" + scale + ")";
    }

    function destroyActive() {
      if (activeScreen && activeScreen.destroy) activeScreen.destroy();
      activeScreen = null;
      container.innerHTML = "";
    }

    function notify(message) {
      if (!notice) {
        notice = document.createElement("aside");
        notice.className = "toast";
        notice.setAttribute("role", "status");
      }
      container.appendChild(notice);
      notice.textContent = message;
      root.clearTimeout(noticeTimer);
      noticeTimer = root.setTimeout(function () {
        if (notice.parentNode) notice.parentNode.removeChild(notice);
      }, 4500);
    }

    function saveProfiles() {
      try { storage.saveProfiles(library.data); }
      catch (error) { notify("Enregistrement indisponible. Changements conservés pour cette session."); }
    }

    function info(kind, id) {
      var key = kind + "-" + id;
      var cached = infoCache.filter(function (entry) { return entry.key === key; })[0];
      if (cached) return cached.request;
      var request = client.mediaInfo(kind, id).then(function (data) {
        if (kind === "series" && !data.episodes.length) throw new Error("No episodes");
        return data;
      }).catch(function (error) {
        infoCache = infoCache.filter(function (entry) { return entry.request !== request; });
        throw error;
      });
      infoCache.unshift({ key: key, request: request });
      if (infoCache.length > 12) infoCache.pop();
      return request;
    }

    function showConfig() {
      destroyActive();
      runtime.route = "config";
      activeScreen = root.PopcornConfigScreen.mount(container, {
        storage: storage,
        createClient: root.PopcornXtreamClient.createXtreamClient,
        focusManager: focusManager,
        onConnected: showHome
      });
    }

    function showHome(config, initial, account) {
      var saved;
      if (catalogs) catalogs.stop();
      if (account) storage = account;
      infoCache = [];
      runtime.currentConfig = config;
      try { saved = storage.loadProfiles(); } catch (error) { saved = null; }
      library = root.PopcornLibrary.createLibrary(saved);
      client = root.PopcornXtreamClient.createXtreamClient(function () { return config; });
      var database;
      try { database = root.indexedDB; } catch (error) { database = null; }
      destroyActive();
      routes = [];
      runtime.route = "boot";
      var loading = document.createElement("main");
      loading.className = "boot-screen";
      loading.innerHTML = '<img src="assets/popcorn_brand.png" alt="Popcorn"><p role="status">Préparation du catalogue…</p>';
      container.appendChild(loading);
      catalogs = root.PopcornLibrary.createCatalogs(
        storage, root.PopcornStorage.createMediaCache(database, storage.suffix, client), client,
        function (kind) {
          if (runtime.route !== "boot") {
            if (activeScreen && activeScreen.changed) activeScreen.changed(kind);
            return;
          }
          var lists = catalogs.lists;
          if (lists.tv && lists.movies && lists.series) open("home");
          else loading.lastChild.textContent = !lists.tv ? "Préparation de la TV…" :
            !lists.movies ? "Préparation des films…" : "Préparation des séries…";
        }
      );
      var current = catalogs;
      catalogs.load(initial).then(function () {
        if (current !== catalogs || runtime.route !== "boot") return;
        // Leave the cached sections and the account settings reachable offline.
        open("home");
        notify("Catalogue incomplet. Réessayez depuis les paramètres.");
      });
    }

    function open(name, options) {
      var previous = routes[routes.length - 1];
      var page = options || {};
      page.name = name;
      if (previous) previous.focus = focusManager.currentId();
      if (name === "home") routes = [];
      else if (/^(tv|movies|series)$/.test(name)) routes = routes.slice(0, 1);
      routes.push(page);
      render();
    }

    function back() {
      if (routes.length <= 1) return false;
      routes.pop();
      render();
      return true;
    }

    function render() {
      var page = routes[routes.length - 1];
      if (page.name === "config") return showConfig();
      destroyActive();
      runtime.route = page.name;
      if (page.name === "player") {
        var media = page.media;
        var channel = page.channel;
        var key = channel ? "tv-" + channel.streamId : media.key;
        activeScreen = root.PopcornPlayerScreen.mount(container, {
          channel: channel,
          source: page.source,
          selectSource: function (source) {
            page.source = source;
            render();
          },
          media: media,
          urlFactory: root.PopcornXtreamUrlFactory.createXtreamUrlFactory(runtime.currentConfig),
          focusManager: focusManager,
          onBack: back,
          onProgress: function (seconds, duration, ended) {
            library.record(key, channel ? channel.streamId : media.id, seconds, duration, ended, media && media.version);
            saveProfiles();
          },
          favoriteLabel: function () {
            return library.favoriteChannel(channel) ? "Retirer des favoris" : "Ajouter aux favoris";
          },
          toggleFavorite: channel && function () {
            library.toggleChannel(channel);
            saveProfiles();
          }
        });
      } else {
        activeScreen = root.PopcornLibraryScreen.mount(container, {
          page: page, open: open, back: back, focus: focusManager, catalogs: catalogs,
          library: library, save: saveProfiles, client: client, info: info, notify: notify
        });
      }
    }

    root.document.addEventListener("keydown", function (event) {
      var key = root.PopcornFocus.normalizeKey(event);
      if (!key) return;
      if (runtime.route === "boot" && key !== "BACK") return;
      var handled = handleDirectionalKey({
        key: key,
        targetTagName: event.target && event.target.tagName,
        activeScreen: activeScreen,
        focusManager: focusManager
      });
      if (!handled && key === "BACK") handled = back();
      if (!handled && event.keyCode === 461 && root.PalmServiceBridge) {
        if (root.webOS && root.webOS.platformBack) root.webOS.platformBack();
        else root.close();
        handled = true;
      }
      if (handled || /^(LEFT|RIGHT|UP|DOWN)$/.test(key) && event.target.tagName !== "INPUT") {
        event.preventDefault();
      }
    });
    // A stationary Magic Remote can fire mouseover on every screen change.
    // Only an actual movement or a press should take focus from the D-pad.
    var lastX;
    var lastY;
    root.document.addEventListener("mousemove", function (event) {
      if (event.clientX === lastX && event.clientY === lastY) return;
      lastX = event.clientX;
      lastY = event.clientY;
      focusManager.handlePointerOver(event);
    });
    root.document.addEventListener("mousedown", function (event) { focusManager.handlePointerOver(event); });
    root.document.addEventListener("focusin", function (event) {
      if (event.target.getAttribute("data-focusable") === "true") focusManager.focus(event.target);
    });
    fit();
    root.addEventListener("resize", fit);
    runtime.app = createApp({ storage: storage, showConfig: showConfig, showHome: showHome });
    runtime.app.start();
    return runtime;
  }

  var api = { createApp: createApp, handleDirectionalKey: handleDirectionalKey, bootstrap: bootstrap };
  root.PopcornApp = api;
  if (typeof module !== "undefined") module.exports = api;

  if (typeof window !== "undefined") {
    if (document.readyState === "loading") window.addEventListener("DOMContentLoaded", bootstrap);
    else bootstrap();
  }
})(typeof window !== "undefined" ? window : globalThis);
