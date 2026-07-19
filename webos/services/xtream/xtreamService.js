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
  return {
    liveCatalog: function (config) {
      return Promise.resolve().then(function () {
        var factory = urlFactory.createXtreamUrlFactory(config || {});
        var normalized = factory.config();
        if (!normalized.baseUrl || !normalized.username || !normalized.password) {
          throw new Error("Invalid config");
        }
        return Promise.all([
          loadJson(factory.liveCategoriesUrl()),
          loadJson(factory.liveStreamsUrl())
        ]);
      }).then(function (responses) {
        return {
          ok: true,
          data: {
            categories: normalizer.normalizeLiveCategories(responses[0]),
            channels: normalizer.normalizeLiveChannels(responses[1])
          }
        };
      }).catch(function () {
        return SAFE_ERROR;
      });
    }
  };
}

function payloadOf(message) {
  if (!message) return {};
  return typeof message.payload === "function" ? message.payload() || {} : message.payload || {};
}

function register(Service) {
  var service = new Service(SERVICE_NAME);
  var api = createServiceApi();
  service.register("liveCatalog", function (message) {
    var payload = payloadOf(message);
    api.liveCatalog(payload.config).then(function (response) {
      message.respond(response);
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
