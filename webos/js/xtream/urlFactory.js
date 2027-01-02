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
      accountUrl: function () {
        return normalized.baseUrl + "/player_api.php?" + query;
      },
      liveCategoriesUrl: function () {
        return normalized.baseUrl + "/player_api.php?" + query + "&action=get_live_categories";
      },
      liveStreamsUrl: function () {
        return normalized.baseUrl + "/player_api.php?" + query + "&action=get_live_streams";
      },
      mediaCategoriesUrl: function (kind) {
        return normalized.baseUrl + "/player_api.php?" + query +
          "&action=" + (kind === "movies" ? "get_vod_categories" : "get_series_categories");
      },
      mediaListUrl: function (kind) {
        return normalized.baseUrl + "/player_api.php?" + query +
          "&action=" + (kind === "movies" ? "get_vod_streams" : "get_series");
      },
      mediaInfoUrl: function (kind, id) {
        return normalized.baseUrl + "/player_api.php?" + query +
          (kind === "movies" ? "&action=get_vod_info&vod_id=" : "&action=get_series_info&series_id=") +
          encodeURIComponent(id);
      },
      programmesUrl: function (id) {
        return normalized.baseUrl + "/player_api.php?" + query +
          "&action=get_short_epg&stream_id=" + encodeURIComponent(id) + "&limit=12";
      },
      mediaPlaybackUrl: function (kind, id, extension) {
        var suffix = /^[a-z0-9]{2,5}$/i.test(extension || "") ? extension : "mp4";
        return normalized.baseUrl + (kind === "movies" ? "/movie/" : "/series/") +
          encodeURIComponent(normalized.username) + "/" +
          encodeURIComponent(normalized.password) + "/" +
          encodeURIComponent(String(id)) + "." + suffix;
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
