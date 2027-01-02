var urlFactory = require("./lib/urlFactory.js");
var normalizer = require("./lib/normalizer.js");

var SERVICE_NAME = "com.popcorn.live.webos.xtream";
var TIMEOUT_MILLIS = 15000;
var SAFE_ERROR = {
  ok: false,
  error: {
    code: "XTREAM_REQUEST_FAILED",
    message: "Impossible de charger les chaînes."
  }
};

function requestJson(url) {
  var transport = String(url).indexOf("https://") === 0 ? require("https") : require("http");
  return new Promise(function (resolve, reject) {
    var request = transport.get(url, function (response) {
      var body = "";
      response.setEncoding("utf8");
      response.on("data", function (chunk) { body += chunk; });
      response.on("end", function () {
        if (response.statusCode < 200 || response.statusCode >= 300) {
          reject(new Error("HTTP failure"));
          return;
        }
        try { resolve(JSON.parse(body)); } catch (error) { reject(error); }
      });
    });
    request.setTimeout(TIMEOUT_MILLIS, function () {
      request.destroy(new Error("Timeout"));
    });
    request.on("error", reject);
  });
}

function createServiceApi(dependencies) {
  var loadJson = dependencies && dependencies.requestJson || requestJson;
  // Bound each Luna response. One import per section, released after the last page.
  var pending = {};
  var pageSize = 400;

  function run(config, operation) {
    return Promise.resolve().then(function () {
      var factory = urlFactory.createXtreamUrlFactory(config);
      var c = factory.config();
      if (!/^https?:\/\/[^/\s@?#]+(\/[^?#]*)?$/i.test(c.baseUrl) || !c.username || !c.password) {
        throw new Error("Invalid account");
      }
      return operation(factory);
    }).then(function (value) {
      return { ok: true, data: value };
    }).catch(function () { return SAFE_ERROR; });
  }

  function requireKind(kind) {
    if (kind !== "movies" && kind !== "series") throw new Error("Invalid section");
  }

  function requireId(id) {
    if (!/^[1-9]\d*$/.test(String(id))) throw new Error("Invalid id");
  }

  // Compress in the local service so catalog writes don't monopolize the TV UI.
  function encodePage(result, field, compact) {
    if (!compact) return result;
    return new Promise(function (resolve, reject) {
      require("zlib").gzip(JSON.stringify(result[field]), { level: 1 }, function (error, bytes) {
        if (error) return reject(error);
        result.block = bytes.toString("base64");
        delete result[field];
        resolve(result);
      });
    });
  }

  function page(kind, account, offset, compact) {
    var entry = pending[kind];
    if (!entry || entry.account !== account || entry.next !== offset) throw new Error("Expired");
    var end = Math.min(offset + pageSize, entry.rows.length);
    var items = [];
    for (var i = offset; i < end; i++) {
      var item = normalizer.normalizeMedia(entry.rows[i], kind);
      if (item) items.push(item);
      entry.rows[i] = null;
    }
    entry.next = end < entry.rows.length ? end : 0;
    if (!entry.next) {
      clearTimeout(entry.timer);
      delete pending[kind];
    }
    return encodePage({ categories: offset ? [] : entry.categories, items: items, next: entry.next }, "items", compact);
  }

  return {
    catalogCache: function (config, payload) {
      return run(config, function (factory) {
        return require("./lib/catalogCache.js")(factory.config(), payload, dependencies && dependencies.cacheDirectory);
      });
    },
    liveCatalog: function (config, payload) {
      return run(config, function (factory) {
        var verify = payload && payload.verifyAccount === true;
        var ready = verify ? loadJson(factory.accountUrl()).then(function (result) {
          var user = result && result.user_info;
          if (!user || (user.auth !== 1 && user.auth !== "1")) throw new Error("Invalid account");
          var status = String(user.status || "").trim().toLowerCase();
          if (status && status !== "active") throw new Error("Inactive account");
        }) : Promise.resolve();
        return ready.then(function () {
          return Promise.all([
            loadJson(factory.liveCategoriesUrl()),
            loadJson(factory.liveStreamsUrl())
          ]);
        }).then(function (responses) {
          if (!Array.isArray(responses[0]) || !Array.isArray(responses[1])) throw new Error("Invalid list");
          var channels = normalizer.normalizeLiveChannels(responses[1]);
          if (!channels.length) throw new Error("Empty catalog");
          return encodePage({
            categories: normalizer.normalizeLiveCategories(responses[0]),
            channels: channels
          }, "channels", payload && payload.compact);
        });
      });
    },
    mediaCatalog: function (config, payload) {
      return run(config, function (factory) {
        var kind = payload.kind;
        var account = JSON.stringify(factory.config());
        requireKind(kind);
        if (payload.offset) return page(kind, account, payload.offset, payload.compact);
        return Promise.all([
          loadJson(factory.mediaCategoriesUrl(kind)),
          loadJson(factory.mediaListUrl(kind))
        ]).then(function (responses) {
          if (!Array.isArray(responses[0]) || !Array.isArray(responses[1])) throw new Error("Invalid list");
          if (pending[kind]) clearTimeout(pending[kind].timer);
          pending[kind] = {
            account: account, next: 0, rows: responses[1],
            categories: normalizer.normalizeLiveCategories(responses[0]),
            timer: setTimeout(function () { delete pending[kind]; }, 60000)
          };
          return page(kind, account, 0, payload.compact);
        });
      });
    },
    mediaInfo: function (config, payload) {
      return run(config, function (factory) {
        requireKind(payload.kind);
        requireId(payload.id);
        return loadJson(factory.mediaInfoUrl(payload.kind, payload.id)).then(normalizer.normalizeInfo);
      });
    },
    programmes: function (config, payload) {
      return run(config, function (factory) {
        requireId(payload.id);
        return loadJson(factory.programmesUrl(payload.id)).then(function (response) {
          return normalizer.normalizeProgrammes(response, function (title) {
            // The Node 0.12 service on webOS 4 predates Buffer.from.
            var bytes = Buffer.from ? Buffer.from(title, "base64") : new Buffer(String(title), "base64");
            return bytes.toString("utf8");
          });
        });
      });
    }
  };
}

function payloadOf(message) {
  if (!message) return {};
  return typeof message.payload === "function" ? message.payload() || {} : message.payload || {};
}

function register(Service, cacheDirectory) {
  var service = new Service(SERVICE_NAME);
  var api = createServiceApi({ cacheDirectory: cacheDirectory });
  ["liveCatalog", "mediaCatalog", "mediaInfo", "programmes", "catalogCache"].forEach(function (name) {
    service.register(name, function (message) {
      // Only our app may read or replace the private catalog, regardless of the supplied account.
      if (name === "catalogCache" && !/^com\.popcorn\.live\.webos(?: [0-9]+)?$/.test(message.sender || "")) {
        message.respond({ ok: false, error: { code: "CACHE_CALLER" } });
        return;
      }
      var payload = payloadOf(message);
      api[name](payload.config, payload).then(function (response) {
        message.respond(response);
      });
    });
  });
  return service;
}

function tryRegister() {
  try {
    return register(require("webos-service"));
  } catch (error) {
    return null;
  }
}

module.exports = {
  createServiceApi: createServiceApi,
  register: register
};

tryRegister();
