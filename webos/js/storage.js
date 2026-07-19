(function (root) {
  var CONFIG_KEY = "popcorn.webos.live.config";
  var CATALOG_KEY = "popcorn.webos.live.catalog";
  var EMPTY_CATALOG = { categories: [], channels: [], updatedAtMillis: 0 };

  function clone(value) {
    return value === undefined ? undefined : JSON.parse(JSON.stringify(value));
  }

  function parse(value, fallback) {
    if (!value) return clone(fallback);
    try {
      return JSON.parse(value);
    } catch (error) {
      return clone(fallback);
    }
  }

  function createMemoryStorage() {
    var config = null;
    var catalog = clone(EMPTY_CATALOG);
    return {
      loadConfig: function () { return Promise.resolve(clone(config)); },
      saveConfig: function (value) {
        config = clone(value);
        return Promise.resolve();
      },
      clearConfig: function () {
        config = null;
        return Promise.resolve();
      },
      loadCatalog: function () { return Promise.resolve(clone(catalog)); },
      saveCatalog: function (value) {
        catalog = clone(value || EMPTY_CATALOG);
        return Promise.resolve();
      },
      clearAll: function () {
        config = null;
        catalog = clone(EMPTY_CATALOG);
        return Promise.resolve();
      }
    };
  }

  function createLocalStorageAdapter(local) {
    return {
      loadConfig: function () {
        return Promise.resolve().then(function () {
          return parse(local.getItem(CONFIG_KEY), null);
        });
      },
      saveConfig: function (value) {
        return Promise.resolve().then(function () {
          local.setItem(CONFIG_KEY, JSON.stringify(value));
        });
      },
      clearConfig: function () {
        return Promise.resolve().then(function () {
          local.removeItem(CONFIG_KEY);
        });
      },
      loadCatalog: function () {
        return Promise.resolve().then(function () {
          return parse(local.getItem(CATALOG_KEY), EMPTY_CATALOG);
        });
      },
      saveCatalog: function (value) {
        return Promise.resolve().then(function () {
          local.setItem(CATALOG_KEY, JSON.stringify(value || EMPTY_CATALOG));
        });
      },
      clearAll: function () {
        return Promise.resolve().then(function () {
          local.removeItem(CONFIG_KEY);
          local.removeItem(CATALOG_KEY);
        });
      }
    };
  }

  function canUse(local) {
    try {
      local.setItem("popcorn.webos.live.probe", "1");
      local.removeItem("popcorn.webos.live.probe");
      return true;
    } catch (error) {
      return false;
    }
  }

  function createStorage(candidate) {
    var local = candidate;
    if (local === undefined) {
      try { local = root.localStorage; } catch (error) { local = null; }
    }
    return local && canUse(local)
      ? createLocalStorageAdapter(local)
      : createMemoryStorage();
  }

  var api = {
    createStorage: createStorage,
    createMemoryStorage: createMemoryStorage,
    createLocalStorageAdapter: createLocalStorageAdapter
  };
  root.PopcornStorage = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
