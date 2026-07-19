(function (root) {
  var SERVICE_URI = "luna://com.popcorn.live.webos.xtream/liveCatalog";
  var SAFE_FAILURE = {
    code: "XTREAM_REQUEST_FAILED",
    message: "Impossible de charger les chaînes."
  };

  function palmRequest(payload) {
    return new Promise(function (resolve, reject) {
      var bridge;
      var finished = false;
      var timeout;

      function settle(callback, value) {
        if (finished) return;
        finished = true;
        if (timeout) root.clearTimeout(timeout);
        callback(value);
      }

      if (typeof root.PalmServiceBridge !== "function") {
        reject({
          code: "SERVICE_UNAVAILABLE",
          message: "Le service Popcorn est indisponible."
        });
        return;
      }

      try {
        bridge = new root.PalmServiceBridge();
        bridge.onservicecallback = function (message) {
          try {
            settle(resolve, JSON.parse(message));
          } catch (error) {
            settle(reject, SAFE_FAILURE);
          }
        };
        timeout = root.setTimeout(function () {
          settle(reject, {
            code: "SERVICE_TIMEOUT",
            message: "Le service Popcorn ne répond pas."
          });
        }, 20000);
        bridge.call(SERVICE_URI, JSON.stringify(payload));
      } catch (error) {
        settle(reject, SAFE_FAILURE);
      }
    });
  }

  function createXtreamClient(configProvider, request) {
    var send = request || palmRequest;
    return {
      liveCatalog: function () {
        var config;
        try {
          config = configProvider();
        } catch (error) {
          return Promise.reject(SAFE_FAILURE);
        }
        return Promise.resolve(send({ config: config })).then(function (response) {
          if (!response || response.ok !== true) {
            return Promise.reject(response && response.error || SAFE_FAILURE);
          }
          return response.data;
        }, function () {
          return Promise.reject(SAFE_FAILURE);
        });
      }
    };
  }

  var api = { createXtreamClient: createXtreamClient };
  root.PopcornXtreamClient = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
