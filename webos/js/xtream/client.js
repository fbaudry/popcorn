(function (root) {
  var SERVICE_URI = "luna://com.popcorn.live.webos.xtream/";
  var SAFE_FAILURE = {
    code: "XTREAM_REQUEST_FAILED",
    message: "Impossible de charger les chaînes."
  };

  function palmRequest(payload, method) {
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
        bridge.call(SERVICE_URI + method, JSON.stringify(payload));
      } catch (error) {
        settle(reject, SAFE_FAILURE);
      }
    });
  }

  function createXtreamClient(configProvider, request) {
    var send = request || palmRequest;

    function call(method, payload) {
      return Promise.resolve().then(function () {
        payload.config = configProvider();
        return send(payload, method);
      }).then(function (response) {
        if (!response || response.ok !== true) {
          return Promise.reject(response && response.error || SAFE_FAILURE);
        }
        return response.data;
      }, function () { return Promise.reject(SAFE_FAILURE); });
    }

    return {
      readCatalog: function (kind) {
        return call("catalogCache", { operation: "read", kind: kind });
      },
      writeCatalog: function (kind, record) {
        return call("catalogCache", { operation: "write", kind: kind, record: record });
      },
      liveCatalog: function (verifyAccount) {
        return call("liveCatalog", { verifyAccount: !!verifyAccount, compact: true }).then(function (data) {
          if (!data.block) return data;
          return { categories: data.categories, channels: root.PopcornStorage.decodeBlock(data.block), blocks: [data.block] };
        });
      },
      mediaCatalog: function (kind) {
        var catalog = { categories: [], items: [], blocks: [] };
        function appendPage(offset) {
          return call("mediaCatalog", { kind: kind, offset: offset, compact: true }).then(function (data) {
            if (!offset) catalog.categories = data.categories;
            var items = data.block ? root.PopcornStorage.decodeBlock(data.block) : data.items;
            if (data.block) catalog.blocks.push(data.block);
            items.forEach(function (item) { catalog.items.push(item); });
            if (!data.next) return catalog;
            if (data.next <= offset) throw SAFE_FAILURE;
            return appendPage(data.next);
          });
        }
        return appendPage(0);
      },
      mediaInfo: function (kind, id) { return call("mediaInfo", { kind: kind, id: id }); },
      programmes: function (id) { return call("programmes", { id: id }); }
    };
  }

  var api = { createXtreamClient: createXtreamClient };
  root.PopcornXtreamClient = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
