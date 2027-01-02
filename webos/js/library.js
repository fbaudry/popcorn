(function (root) {
  function fold(value) {
    value = String(value || "").toLowerCase();
    if (value.normalize) value = value.normalize("NFD").replace(/[\u0300-\u036f]/g, "");
    return value.replace(/œ/g, "oe").replace(/[’‘‒–—]/g, " ").replace(/[^a-z0-9\u0080-\uffff]+/g, " ").trim();
  }

  function searchCatalog(lists, query, limit) {
    var terms = fold(query).split(" ");
    var items = [];
    var total = 0;
    ["movies", "series", "tv"].forEach(function (kind) {
      if (!lists[kind]) return;
      var rows = lists[kind].items;
      for (var i = 0; i < rows.length; i++) {
        var row = rows[i];
        var term = 0;
        while (term < terms.length && row.search.indexOf(terms[term]) !== -1) term++;
        if (term !== terms.length) continue;
        if (total < limit) items.push(row);
        total++;
      }
    });
    return { items: items, total: total };
  }

  function edition(item) {
    var name = item.name;
    var title = name.replace(/^\s*(?:fr|vf|vff|vostfr|multi|en)\s*(?:\||:|-)\s*/i, "")
      .replace(/(?:^|\s)[\[(](?:fr|vf|vff|vostfr|multi|en|hd|fhd|uhd|4k|1080p|2160p)[\])]/ig, " ")
      .replace(/(?:[\s|.-]+(?:vf|vff|vostfr|multi|hd|fhd|uhd|4k|1080p|2160p))+$/i, "")
      .replace(/\s+/g, " ").trim();
    var year = title.match(/\(((?:19|20)\d\d)\)$/);
    return {
      title: title.replace(/\s*\((?:19|20)\d\d\)$/, "").trim() || name,
      year: year ? year[1] : item.year
    };
  }

  // Keep the edition key stable for saved progress. Only the displayed title
  // loses technical markers such as "|FR| … 2004 FHD MULTI (H.265)".
  function displayTitle(label) {
    var title = label.title.replace(/^\|\s*(?:FR|FRA|FRENCH|VF|VFF|VFQ|VOSTFR|MULTI|EN)\s*\|\s*/i, "")
      .replace(/\s+\((?:H\.?26[45]|HEVC)\)$/i, "")
      .replace(/(?:\s+(?:VF|VFF|VFQ|VOSTFR|MULTI|HD|FHD|UHD|4K|1080P|2160P|HEVC))+$/, "");
    if (label.year && title.slice(-5) === " " + label.year && /[a-z]/i.test(title)) title = title.slice(0, -5);
    return title || label.title;
  }

  // As on Android, keep foreign namesakes, time-shifted feeds and replays
  // separate. Only group the quality variants of a French station.
  function organizeLive(data) {
    var french = Object.create(null);
    var stations = Object.create(null);
    var groups = [];
    var others = [];
    var national = ["tf1", "france 2", "france 3", "france 4", "france 5", "m6", "arte"];
    data.categories.forEach(function (category) {
      var title = fold(category.name);
      if (/^(fr|france)( |$)/.test(title)) french[category.id] = true;
    });
    data.channels.forEach(function (channel) {
      if (!french[channel.categoryId]) { others.push(channel); return; }
      var name = channel.name.replace(/^(?:\|\s*(?:fr|fra|french|vf)\s*\||\[(?:fr|vf)\]|fr\s*[|:/-]+)\s*/i, "");
      var quality = name.match(/\s+((?:(?:full[\s-]*hd|ultra[\s-]*hd|fhd|uhd|4k|2160p|1080p|720p|hd|sd|hdr|hevc|h\.?26[45]|bkp|backup)\s*)+)$/i);
      if (quality) name = name.slice(0, quality.index);
      name = name.replace(/\s+/g, " ").trim() || channel.name;
      var key = fold(name.replace(/\+/g, " plus "));
      var rank = national.indexOf(key);
      var type = channel.streamType || "live";
      // A mixed bouquet is not a quality label. Keep unlabelled events distinct.
      var suffix = quality ? fold(quality[1]) : "";
      var id = type + "|" + key;
      if (!key || (!suffix && rank < 0) || /\b(?:live only|match seulement|uniquement live)\b/.test(key)) id += "|" + channel.streamId;
      if (!stations[id]) {
        stations[id] = {
          name: name, categories: [], variants: [], order: groups.length,
          rank: rank < 0 || type !== "live" ? national.length : rank
        };
        groups.push(stations[id]);
      }
      var group = stations[id];
      var fullHD = /\b(fhd|full hd|1080p)\b/.test(suffix);
      var uhd = /\b(4k|uhd|ultra hd|2160p)\b/.test(suffix);
      var hd = /\b(hd|720p)\b/.test(suffix);
      var label = fullHD ? "Full HD" : uhd ? "4K" : hd ? "HD" : suffix.toUpperCase() || "Flux";
      if (label !== "HDR" && /\bhdr\b/.test(suffix)) label += " HDR";
      var priority = fullHD ? 1 : uhd ? 2 : hd ? 0 : suffix === "sd" ? 3 : 4;
      if (/\b(bkp|backup)\b/.test(suffix)) { label += " · Secours"; priority += 10; }
      if (group.categories.indexOf(channel.categoryId) === -1) group.categories.push(channel.categoryId);
      group.variants.push({ streamId: channel.streamId, label: label, priority: priority, order: group.variants.length });
      if (!group.icon && channel.streamIcon) group.icon = channel.streamIcon;
    });
    groups.sort(function (a, b) { return a.rank - b.rank || a.order - b.order; });
    var channels = groups.map(function (group) {
      var variants = group.variants;
      variants.sort(function (a, b) { return a.priority - b.priority || a.order - b.order; });
      var seen = Object.create(null);
      variants.forEach(function (variant) {
        var quality = variant.label;
        seen[quality] = (seen[quality] || 0) + 1;
        if (seen[quality] > 1) variant.label += " · Flux " + seen[quality];
      });
      return {
        streamId: variants[0].streamId, name: group.name, streamIcon: group.icon,
        categoryId: group.categories[0], categoryIds: group.categories, sources: variants
      };
    });
    return { categories: data.categories, channels: channels.concat(others), updatedAtMillis: data.updatedAtMillis };
  }

  // Build the search index off the navigation path, yielding between batches on older TVs.
  function indexCatalog(kind, data) {
    var rows = kind === "tv" ? data.channels : data.items;
    var titles = Object.create(null);
    var byKey = Object.create(null);
    var items = [];
    var i = 0;
    function append(row) {
      var live = kind === "tv";
      var key = kind + "-" + (live ? row.streamId : row.id);
      var label = live ? { title: row.name, year: "" } : edition(row);
      var group = live ? key : label.title.toLowerCase() + "|" + label.year;
      var item = titles[group];
      if (!item) {
        var name = live ? label.title : displayTitle(label);
        item = {
          kind: kind, key: key, name: name, year: label.year,
          cover: row.cover || row.streamIcon || "", search: fold(name),
          categories: [], versions: []
        };
        titles[group] = item;
        items.push(item);
      }
      if (item.categories.indexOf(row.categoryId) === -1) item.categories.push(row.categoryId);
      if (!byKey[key]) item.versions.push(row);
      byKey[key] = item;
      if (live && row.sources) row.sources.forEach(function (source) { byKey["tv-" + source.streamId] = item; });
    }
    return new Promise(function (resolve, reject) {
      function batch() {
        try {
          var end = Math.min(i + 500, rows.length);
          while (i < end) append(rows[i++]);
          if (i < rows.length) root.setTimeout(batch, 0);
          else resolve({ items: items, byKey: byKey, categories: data.categories, updated: data.updatedAtMillis });
        } catch (error) { reject(error); }
      }
      batch();
    });
  }

  function profile(name) {
    return { name: name, favorites: {}, history: [], progress: {}, resume: true };
  }

  function createLibrary(saved) {
    var data = saved && saved.version === 1 && Array.isArray(saved.profiles) && saved.profiles.length
      ? saved : { version: 1, active: 0, profiles: [profile("Maison")] };
    function current() { return data.profiles[data.active] || data.profiles[0]; }
    function favoriteChannel(channel) {
      var favorites = current().favorites;
      return !!favorites["tv-" + channel.streamId] || !!channel.sources && channel.sources.some(function (source) {
        return !!favorites["tv-" + source.streamId];
      });
    }
    function record(key, mediaId, position, duration, ended, version) {
      var user = current();
      var history = user.history.filter(function (entry) { return entry.key !== key; });
      history.unshift({ key: key, id: mediaId, version: version });
      user.history = history.slice(0, 50);
      if (key.indexOf("tv-") !== 0) {
        var complete = ended || (duration > 0 && position >= duration - Math.min(30, duration * 0.03));
        user.progress[key + "/" + mediaId] = { time: complete ? 0 : Math.floor(position), done: !!complete };
      }
    }
    return {
      data: data,
      current: current,
      favoriteChannel: favoriteChannel,
      toggleChannel: function (channel) {
        var favorites = current().favorites;
        if (favoriteChannel(channel)) {
          delete favorites["tv-" + channel.streamId];
          if (channel.sources) channel.sources.forEach(function (source) { delete favorites["tv-" + source.streamId]; });
        } else favorites["tv-" + channel.streamId] = true;
      },
      add: function (name) {
        data.profiles.push(profile(name));
        data.active = data.profiles.length - 1;
      },
      toggleFavorite: function (key) {
        var favorites = current().favorites;
        if (favorites[key]) delete favorites[key];
        else favorites[key] = true;
      },
      record: record,
      progress: function (key, id) {
        return current().progress[key + "/" + id] || { time: 0, done: false };
      },
      latest: function (key) {
        return current().history.filter(function (row) { return row.key === key; })[0];
      }
    };
  }

  function clock(seconds) {
    var minutes = Math.floor(seconds / 60);
    return Math.floor(minutes / 60) + ":" + ("0" + minutes % 60).slice(-2) +
      ":" + ("0" + Math.floor(seconds % 60)).slice(-2);
  }

  function createCatalogs(storage, cache, client, onChange) {
    var names = ["tv", "movies", "series"];
    // Same freshness windows as LiveCatalogRepository and MediaCatalogRepository.
    var maxAgeHours = { tv: 1, movies: 12, series: 6 };
    var lists = {};
    var notices = {};
    var live;
    var running;
    var stopped = false;

    function apply(name, data) {
      if (!data || !Array.isArray(data.categories) ||
          !Array.isArray(name === "tv" ? data.channels : data.items)) {
        return Promise.reject(new Error("Missing catalog"));
      }
      var catalog = name === "tv" ? organizeLive(data) : data;
      return indexCatalog(name, catalog).then(function (index) {
        if (stopped) return;
        if (!index.items.length) throw new Error("Empty catalog");
        if (name === "tv") live = catalog;
        lists[name] = index;
        notices[name] = "";
        onChange(name);
      });
    }

    function store(name, data) {
      return apply(name, data).then(function () {
        if (stopped) return;
        return cache.save(name, data).catch(function () {
          if (stopped) return;
          notices[name] = "Cache local indisponible.";
          onChange(name);
        });
      });
    }

    function refresh(name) {
      return (name === "tv" ? client.liveCatalog() : client.mediaCatalog(name)).then(function (data) {
        if (stopped) return;
        data.updatedAtMillis = Date.now();
        return store(name, data);
      }).catch(function () {
        if (stopped) return;
        notices[name] = lists[name] ? "Hors ligne · Dernier catalogue disponible" : "Catalogue indisponible. Réessayez dans les réglages.";
        onChange(name);
      });
    }

    function load(initial, force) {
      if (running) return running;
      var ready = force ? Promise.resolve() : Promise.all(names.map(function (name) {
        if (name === "tv" && initial) return store(name, initial);
        return cache.load(name).then(function (data) {
          return apply(name, data);
        }).catch(function () {
          // The original live catalog remains readable even at the localStorage quota.
          if (name !== "tv" || stopped) return;
          return storage.loadCatalog().then(function (data) { return apply(name, data); }).catch(function () {});
        });
      }));
      // Avoid loading two large provider responses into the TV service at once.
      names.forEach(function (name) {
        ready = ready.then(function () {
          if (stopped) return;
          var age = lists[name] && Date.now() - lists[name].updated;
          if (force || !(age >= 0 && age <= maxAgeHours[name] * 3600000)) {
            return refresh(name);
          }
        });
      });
      running = ready.then(function () { running = null; });
      return running;
    }

    return {
      load: load, lists: lists, notices: notices,
      stop: function () { stopped = true; },
      live: function () { return live; },
      find: function (key) {
        var list = lists[key.split("-")[0]];
        return list && list.byKey[key];
      }
    };
  }

  var api = { createCatalogs: createCatalogs, fold: fold, searchCatalog: searchCatalog, indexCatalog: indexCatalog, createLibrary: createLibrary, clock: clock };
  root.PopcornLibrary = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
