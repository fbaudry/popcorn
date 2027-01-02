(function (root) {
  function text(value) {
    if (value === undefined || value === null) return "";
    return String(value).trim();
  }

  function normalizeLiveCategories(input) {
    return (Array.isArray(input) ? input : []).map(function (dto) {
      return {
        id: text(dto && (dto.category_id !== undefined ? dto.category_id : dto.id)),
        name: text(dto && (dto.category_name !== undefined ? dto.category_name : dto.name))
      };
    }).filter(function (category) {
      return category.id && category.name;
    });
  }

  function normalizeLiveChannels(input) {
    return (Array.isArray(input) ? input : []).map(function (dto) {
      var streamId = Number(dto && (dto.stream_id !== undefined ? dto.stream_id : dto.streamId));
      var icon = text(dto && (dto.stream_icon !== undefined ? dto.stream_icon : dto.streamIcon));
      var channel = {
        streamId: streamId,
        name: text(dto && dto.name),
        categoryId: text(dto && (dto.category_id !== undefined ? dto.category_id : dto.categoryId)),
        streamIcon: icon || null
      };
      if (dto && dto.stream_type) channel.streamType = text(dto.stream_type);
      return channel;
    }).filter(function (channel) {
      return isFinite(channel.streamId) && channel.streamId > 0 && channel.name;
    });
  }

  function imageUrl(value) {
    var url = text(Array.isArray(value) ? value[0] : value);
    return /^https?:\/\/[^/\s@]+(?:\/|$)/i.test(url) ? url : "";
  }

  function normalizeMedia(dto, kind) {
    var id = Number(dto && (kind === "movies" ? dto.stream_id : dto.series_id));
    var name = text(dto && (dto.name || dto.title));
    if (!(id > 0 && isFinite(id)) || !name) return null;
    return {
      id: id,
      name: name,
      year: text(dto.year || dto.releaseDate || dto.release_date).slice(0, 4),
      categoryId: text(dto.category_id),
      cover: imageUrl(dto.cover || dto.stream_icon),
      extension: text(dto.container_extension)
    };
  }

  function numberOr(value, fallback) {
    return /^\d+$/.test(text(value)) ? Number(value) : fallback;
  }

  function normalizeEpisodes(groups) {
    var episodes = [];
    if (!groups || typeof groups !== "object") return episodes;
    Object.keys(groups).forEach(function (key) {
      var items = groups[key];
      if (!Array.isArray(items)) return;
      items.forEach(function (row, index) {
        if (!row || !(Number(row.id) > 0 && isFinite(row.id))) return;
        episodes.push({
          id: Number(row.id),
          season: numberOr(row.season, numberOr(key, 1)),
          number: numberOr(row.episode_num, index + 1),
          title: text(row.title),
          extension: text(row.container_extension),
          image: imageUrl(row.info && row.info.movie_image)
        });
      });
    });
    return episodes.sort(function (a, b) {
      // Keep specials available without starting a new series on season zero.
      if (!a.season && b.season) return 1;
      if (!b.season && a.season) return -1;
      return a.season - b.season || a.number - b.number;
    });
  }

  function normalizeInfo(response) {
    var info = response && response.info || {};
    return {
      plot: text(info.plot || info.description),
      genre: text(info.genre),
      duration: text(info.duration),
      backdrop: imageUrl(info.backdrop_path),
      cover: imageUrl(info.movie_image || info.cover),
      extension: text(response && response.movie_data && response.movie_data.container_extension),
      episodes: normalizeEpisodes(response && response.episodes)
    };
  }

  function normalizeProgrammes(response, decode) {
    var rows = response && response.epg_listings;
    if (!rows || typeof rows !== "object") return [];
    if (!Array.isArray(rows)) {
      rows = rows.title ? [rows] : Object.keys(rows).map(function (id) { return rows[id]; });
    }
    function timestamp(value) {
      var n = Number(value);
      if (!(n > 0 && isFinite(n))) return 0;
      return n < 100000000000 ? n * 1000 : n;
    }
    return rows.map(function (row) {
      var title = text(row && row.title);
      if (title.length >= 4 && title.length % 4 !== 1 && /^[a-zA-Z0-9+/_-]+={0,2}$/.test(title)) {
        var decoded = decode(title.replace(/-/g, "+").replace(/_/g, "/"));
        if (decoded && !/[\x00-\x1f\ufffd]/.test(decoded)) title = decoded;
      }
      return {
        title: title,
        start: timestamp(row && (row.start_timestamp || row.start)),
        end: timestamp(row && (row.stop_timestamp || row.end_timestamp || row.end))
      };
    }).filter(function (row) {
      return row.title && (!row.end || row.end > row.start);
    }).sort(function (a, b) { return (a.start || Infinity) - (b.start || Infinity); });
  }

  var api = {
    imageUrl: imageUrl,
    normalizeMedia: normalizeMedia,
    normalizeInfo: normalizeInfo,
    normalizeProgrammes: normalizeProgrammes,
    normalizeLiveCategories: normalizeLiveCategories,
    normalizeLiveChannels: normalizeLiveChannels
  };
  root.PopcornXtreamNormalizer = api;
  if (typeof module !== "undefined") module.exports = api;
})(
  typeof window !== "undefined" ? window :
  typeof globalThis !== "undefined" ? globalThis :
  typeof global !== "undefined" ? global :
  this
);
