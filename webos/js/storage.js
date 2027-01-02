(function (root) {
  var CONFIG_KEY = "popcorn.webos.live.config";
  var ACCOUNTS_KEY = "popcorn.webos.accounts";
  var CATALOG_KEY = "popcorn.webos.live.catalog";
  var PROFILE_KEY = "popcorn.webos.profiles";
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
    var data = Object.create(null);
    return createLocalStorageAdapter({
      getItem: function (key) { return data[key]; },
      setItem: function (key, value) { data[key] = value; },
      removeItem: function (key) { delete data[key]; }
    });
  }

  function identity(config) {
    if (!config || typeof config.baseUrl !== "string" || typeof config.username !== "string") return "";
    return JSON.stringify([config.baseUrl.trim().replace(/\/+$/, ""), config.username.trim()]);
  }

  function createLocalStorageAdapter(local) {
    // Slot zero owns the unsuffixed keys from earlier releases. Bind the slot
    // once so a late response can never write to the next account.
    var active = identity(parse(local.getItem(CONFIG_KEY), null));
    var owners = parse(local.getItem(ACCOUNTS_KEY), []);
    if (!Array.isArray(owners)) owners = [];
    if (active && owners.indexOf(active) === -1) owners.push(active);
    var slot = active ? owners.indexOf(active) : 0;
    var suffix = slot ? "." + slot : "";
    var profileKey = PROFILE_KEY + suffix;
    var catalogKey = CATALOG_KEY + suffix;
    return {
      suffix: suffix,
      loadProfiles: function () { return parse(local.getItem(profileKey), null); },
      saveProfiles: function (value) {
        var stored = parse(local.getItem(profileKey), null);
        if (stored && stored.version !== 1) throw new Error("Unknown profile version");
        local.setItem(profileKey, JSON.stringify(value));
      },
      loadConfig: function () {
        return Promise.resolve().then(function () {
          return parse(local.getItem(CONFIG_KEY), null);
        });
      },
      saveConfig: function (value) {
        return Promise.resolve().then(function () {
          var key = identity(value);
          if (owners.indexOf(key) === -1) {
            var next = owners.concat(key);
            local.setItem(ACCOUNTS_KEY, JSON.stringify(next));
            owners = next;
          }
          local.setItem(CONFIG_KEY, JSON.stringify(value));
          return createLocalStorageAdapter(local);
        });
      },
      clearConfig: function () {
        return Promise.resolve().then(function () {
          local.removeItem(CONFIG_KEY);
        });
      },
      loadCatalog: function () {
        return Promise.resolve().then(function () {
          return parse(local.getItem(catalogKey), EMPTY_CATALOG);
        });
      },
      saveCatalog: function (value) {
        return Promise.resolve().then(function () {
          var previous = parse(local.getItem(catalogKey), null);
          if (previous && previous.version !== undefined) throw new Error("Unknown catalog version");
          local.setItem(catalogKey, JSON.stringify(value || EMPTY_CATALOG));
        });
      },
      clearAll: function () {
        return Promise.resolve().then(function () {
          local.removeItem(CONFIG_KEY);
          local.removeItem(catalogKey);
          local.removeItem(profileKey);
        });
      }
    };
  }

  function canUse(local) {
    try {
      local.getItem(CONFIG_KEY);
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

  var codec = root.fflate || (typeof module !== "undefined" && require("./vendor/fflate.js"));

  function decodeBlock(block) {
    var binary = root.atob(block);
    var bytes = new Uint8Array(binary.length);
    for (var i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
    var rows = JSON.parse(codec.strFromU8(codec.gunzipSync(bytes)));
    if (!Array.isArray(rows)) throw new Error("Invalid catalog block");
    return rows;
  }

  function decodeCatalog(kind, record) {
    if (!record || record.version === undefined) return Promise.resolve(record);
    if (record.version !== 1 || !Array.isArray(record.blocks)) return Promise.reject(new Error("Unknown catalog format"));
    var catalog = { categories: record.categories, updatedAtMillis: record.updatedAtMillis };
    var rows = [];
    catalog[kind === "tv" ? "channels" : "items"] = rows;
    return new Promise(function (resolve, reject) {
      var page = 0;
      function batch() {
        try {
          var end = Math.min(page + 4, record.blocks.length);
          while (page < end) {
            decodeBlock(record.blocks[page++]).forEach(function (row) { rows.push(row); });
          }
          if (page < record.blocks.length) root.setTimeout(batch, 0);
          else if (rows.length !== record.count) reject(new Error("Incomplete catalog"));
          else resolve(catalog);
        } catch (error) { reject(error); }
      }
      batch();
    });
  }

  // On webOS 4 the browser quota can be exhausted even when the TV still has
  // room for the service's private files. Keep existing browser records readable.
  function createMediaCache(indexedDB, suffix, client) {
    suffix = suffix || "";
    var connection;
    function open() {
      if (!connection) connection = new Promise(function (resolve, reject) {
        var request = indexedDB.open("popcorn.webos.media", 1);
        request.onupgradeneeded = function () { request.result.createObjectStore("catalogs"); };
        request.onerror = request.onblocked = function () { reject(new Error("Cache unavailable")); };
        request.onsuccess = function () { resolve(request.result); };
      });
      return connection;
    }
    function browserRecord(kind) {
      return open().then(function (db) {
        return new Promise(function (resolve, reject) {
          var request = db.transaction("catalogs").objectStore("catalogs").get(kind + suffix);
          request.onsuccess = function () { resolve(request.result); };
          request.onerror = function () { reject(new Error("Cache unavailable")); };
        });
      });
    }
    return {
      load: function (kind) {
        if (!client) return browserRecord(kind).then(function (data) { return decodeCatalog(kind, data); });
        return Promise.all([
          client.readCatalog(kind).catch(function () { return null; }),
          browserRecord(kind).catch(function () { return null; })
        ]).then(function (records) {
          if (records[1] && (!records[0] || records[1].updatedAtMillis > records[0].updatedAtMillis)) records.reverse();
          return decodeCatalog(kind, records[0]).catch(function () { return decodeCatalog(kind, records[1]); });
        });
      },
      save: function (kind, catalog) {
        var rows = kind === "tv" ? catalog.channels : catalog.items;
        if (!rows.length || !catalog.blocks || !catalog.blocks.length) return Promise.reject(new Error("Incomplete catalog"));
        var record = {
          version: 1, categories: catalog.categories, updatedAtMillis: catalog.updatedAtMillis,
          count: rows.length, blocks: catalog.blocks
        };
        function saveInBrowser() {
          return open().then(function (db) {
            return new Promise(function (resolve, reject) {
              var tx = db.transaction("catalogs", "readwrite");
              tx.oncomplete = function () { resolve(); };
              tx.onabort = function () { reject(tx.error || new Error("Cache write failed")); };
              var store = tx.objectStore("catalogs");
              var previous = store.get(kind + suffix);
              previous.onsuccess = function () {
                var old = previous.result;
                if (old && old.version !== undefined && old.version !== 1) return tx.abort();
                store.put(record, kind + suffix);
              };
            });
          });
        }
        if (!client) return saveInBrowser();
        return client.writeCatalog(kind, record).catch(saveInBrowser);
      }
    };
  }

  var api = {
    decodeBlock: decodeBlock,
    decodeCatalog: decodeCatalog,
    createMediaCache: createMediaCache,
    createStorage: createStorage,
    createMemoryStorage: createMemoryStorage,
    createLocalStorageAdapter: createLocalStorageAdapter
  };
  root.PopcornStorage = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
