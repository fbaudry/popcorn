(function (root) {
  function normalizeConfig(value) {
    return {
      baseUrl: String(value && value.baseUrl || "").trim().replace(/\/+$/, ""),
      username: String(value && value.username || "").trim(),
      password: String(value && value.password || "")
    };
  }

  function createXtreamUrlFactory(value) {
    var normalized = normalizeConfig(value);
    var query = "username=" + encodeURIComponent(normalized.username) +
      "&password=" + encodeURIComponent(normalized.password);

    return {
      config: function () { return normalizeConfig(normalized); },
      liveCategoriesUrl: function () {
        return normalized.baseUrl + "/player_api.php?" + query + "&action=get_live_categories";
      },
      liveStreamsUrl: function () {
        return normalized.baseUrl + "/player_api.php?" + query + "&action=get_live_streams";
      },
      hlsPlaybackUrl: function (streamId) {
        return normalized.baseUrl + "/live/" +
          encodeURIComponent(normalized.username) + "/" +
          encodeURIComponent(normalized.password) + "/" +
          encodeURIComponent(String(streamId)) + ".m3u8";
      }
    };
  }

  var api = {
    normalizeConfig: normalizeConfig,
    createXtreamUrlFactory: createXtreamUrlFactory
  };
  root.PopcornXtreamUrlFactory = api;
  if (typeof module !== "undefined") module.exports = api;
})(
  typeof window !== "undefined" ? window :
  typeof globalThis !== "undefined" ? globalThis :
  typeof global !== "undefined" ? global :
  this
);
