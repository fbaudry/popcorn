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
      } else {
        handled = handleDirectionalKey({
          key: key,
          targetTagName: tagName,
          activeScreen: activeScreen,
          focusManager: focusManager
        });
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

  var api = {
    createApp: createApp,
    handleDirectionalKey: handleDirectionalKey,
    bootstrap: bootstrap
  };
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
