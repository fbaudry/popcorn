(function (root) {
  function element(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function clear(node) {
    while (node.firstChild) node.removeChild(node.firstChild);
  }

  function initialsFor(name) {
    var words = String(name || "").trim().split(/\s+/).filter(Boolean);
    if (!words.length) return "TV";
    if (words.length === 1) return words[0].slice(0, 2).toUpperCase();
    return (words[0].charAt(0) + words[1].charAt(0)).toUpperCase();
  }

  function statusFor(state) {
    var channelCount = (state.channels || []).length;
    if (state.loading && !channelCount) return "Chargement des chaînes…";
    if (state.error && !channelCount) return state.error;
    if (state.totalFiltered === 0) return "Aucune chaîne dans cette catégorie.";
    return state.totalFiltered + (state.totalFiltered > 1 ? " chaînes" : " chaîne");
  }

  function zoneOf(element) {
    return element && element.getAttribute
      ? element.getAttribute("data-focus-zone") || ""
      : "";
  }

  function isFirstChannelRow(current, channels) {
    var currentTop;
    var minimumTop = Infinity;
    if (!current || !channels || !channels.length) return false;
    currentTop = current.getBoundingClientRect().top;
    channels.forEach(function (channel) {
      minimumTop = Math.min(minimumTop, channel.getBoundingClientRect().top);
    });
    return Math.abs(currentTop - minimumTop) <= 2;
  }

  function isFirstChannelColumn(current, channels) {
    var currentLeft;
    var minimumLeft = Infinity;
    if (!current || !channels || !channels.length) return false;
    currentLeft = current.getBoundingClientRect().left;
    channels.forEach(function (channel) {
      minimumLeft = Math.min(minimumLeft, channel.getBoundingClientRect().left);
    });
    return Math.abs(currentLeft - minimumLeft) <= 2;
  }

  function channelLeft(current, channels) {
    var currentRect;
    var best = null;
    var bestDistance = Infinity;
    if (!current || !channels || !channels.length) return null;
    currentRect = current.getBoundingClientRect();
    channels.forEach(function (channel) {
      var candidateRect;
      var distance;
      if (channel === current) return;
      candidateRect = channel.getBoundingClientRect();
      if (Math.abs(candidateRect.top - currentRect.top) > 2) return;
      distance = currentRect.left - candidateRect.left;
      if (distance > 2 && distance < bestDistance) {
        best = channel;
        bestDistance = distance;
      }
    });
    return best;
  }

  function channelAbove(current, channels) {
    var currentRect;
    var currentCenter;
    var best = null;
    var bestVertical = Infinity;
    var bestHorizontal = Infinity;
    var selectedVertical = Infinity;
    if (!current || !channels || !channels.length) return null;
    currentRect = current.getBoundingClientRect();
    currentCenter = currentRect.left + (currentRect.width || 0) / 2;
    channels.forEach(function (channel) {
      var candidateRect;
      var vertical;
      if (channel === current) return;
      candidateRect = channel.getBoundingClientRect();
      vertical = currentRect.top - candidateRect.top;
      if (vertical <= 2) return;
      bestVertical = Math.min(bestVertical, vertical);
    });
    if (bestVertical === Infinity) return null;
    channels.forEach(function (channel) {
      var candidateRect;
      var candidateCenter;
      var vertical;
      var horizontal;
      if (channel === current) return;
      candidateRect = channel.getBoundingClientRect();
      vertical = currentRect.top - candidateRect.top;
      if (vertical <= 2 || vertical > bestVertical + 2) return;
      candidateCenter = candidateRect.left + (candidateRect.width || 0) / 2;
      horizontal = Math.abs(currentCenter - candidateCenter);
      if (
        horizontal < bestHorizontal ||
        (horizontal === bestHorizontal && vertical < selectedVertical)
      ) {
        best = channel;
        bestHorizontal = horizontal;
        selectedVertical = vertical;
      }
    });
    return best;
  }

  function channelBelow(current, channels) {
    var currentRect;
    var currentCenter;
    var best = null;
    var bestVertical = Infinity;
    var bestHorizontal = Infinity;
    var selectedVertical = Infinity;
    if (!current || !channels || !channels.length) return null;
    currentRect = current.getBoundingClientRect();
    currentCenter = currentRect.left + (currentRect.width || 0) / 2;
    channels.forEach(function (channel) {
      var candidateRect;
      var vertical;
      if (channel === current) return;
      candidateRect = channel.getBoundingClientRect();
      vertical = candidateRect.top - currentRect.top;
      if (vertical <= 2) return;
      bestVertical = Math.min(bestVertical, vertical);
    });
    if (bestVertical === Infinity) return null;
    channels.forEach(function (channel) {
      var candidateRect;
      var candidateCenter;
      var vertical;
      var horizontal;
      if (channel === current) return;
      candidateRect = channel.getBoundingClientRect();
      vertical = candidateRect.top - currentRect.top;
      if (vertical <= 2 || vertical > bestVertical + 2) return;
      candidateCenter = candidateRect.left + (candidateRect.width || 0) / 2;
      horizontal = Math.abs(currentCenter - candidateCenter);
      if (
        horizontal < bestHorizontal ||
        (horizontal === bestHorizontal && vertical < selectedVertical)
      ) {
        best = channel;
        bestHorizontal = horizontal;
        selectedVertical = vertical;
      }
    });
    return best;
  }

  function createZoneKeyHandler(options) {
    return function (key) {
      var current = options.currentElement();
      var zone = zoneOf(current);
      var channels;
      var loadMore;
      var target;

      if (zone === "categories" && key === "RIGHT") {
        channels = options.channelElements();
        return channels.length ? options.focus(channels[0]) : true;
      }

      if (zone === "channels" && key === "UP") {
        channels = options.channelElements();
        if (isFirstChannelRow(current, channels)) return options.onUp ? options.onUp() : true;
        target = channelAbove(current, channels);
        return target ? options.focus(target) : true;
      }

      if (zone === "channels" && key === "DOWN") {
        channels = options.channelElements();
        target = channelBelow(current, channels);
        if (!target && options.loadMoreElement) {
          loadMore = options.loadMoreElement();
          if (
            loadMore &&
            loadMore !== current &&
            loadMore.getBoundingClientRect().top -
              current.getBoundingClientRect().top > 2
          ) {
            target = loadMore;
          }
        }
        return target ? options.focus(target) : true;
      }

      if (zone === "channels" && key === "LEFT") {
        channels = options.channelElements();
        if (isFirstChannelColumn(current, channels)) {
          target = options.selectedCategoryElement() || options.firstCategoryElement();
        } else {
          target = channelLeft(current, channels);
        }
        return target ? options.focus(target) : true;
      }

      return false;
    };
  }

  function mount(container, dependencies) {
    var destroyed = false;
    var state = dependencies.state || root.PopcornState.createLiveState();
    var timer;
    var selectedChannel;
    var programme = element("p", "guide", "");
    var following = element("p", "following", "");
    var screen = element("main", "catalog-screen screen");
    var rail = element("aside", "catalog-rail");

    var categories = element("nav", "category-list");
    var main = element("section", "catalog-main");
    var header = element("header", "catalog-header");
    var heading = element("h1", "", "Chaînes TV");
    var status = element("p", "catalog-status", "");
    var notice = element("p", "catalog-notice", "");
    var grid = element("div", "channel-grid");

    categories.setAttribute("data-scroll-container", "true");
    grid.setAttribute("data-scroll-container", "true");

    rail.appendChild(element("h2", "rail-heading", "Catégories"));
    rail.appendChild(categories);
    header.appendChild(heading);
    header.appendChild(programme);
    header.appendChild(following);
    main.appendChild(header);
    main.appendChild(status);
    main.appendChild(notice);
    main.appendChild(grid);
    screen.appendChild(rail);
    screen.appendChild(main);
    container.innerHTML = "";
    container.appendChild(screen);

    function focusLater(preferredId) {
      root.setTimeout(function () {
        if (destroyed || !dependencies.focusManager) return;
        var requested = preferredId || dependencies.restoreFocusId;
        var first = state.visibleChannels()[0];
        if (requested && document.getElementById && !document.getElementById(requested)) requested = null;
        dependencies.focusManager.restore(
          requested ||
          (first && "channel-" + first.streamId) ||
          (state.snapshot().selectedCategoryId
            ? "category-" + state.snapshot().selectedCategoryId
            : "category-all")
        );
      }, 0);
    }

    function guide(channel) {
      if (selectedChannel === channel.streamId) return;
      selectedChannel = channel.streamId;
      heading.textContent = channel.name;
      programme.textContent = "En direct";
      following.textContent = "";
      if (!dependencies.client || !dependencies.client.programmes) return;
      root.clearTimeout(timer);
      timer = root.setTimeout(function () {
        dependencies.client.programmes(channel.streamId).then(function (rows) {
          if (destroyed || selectedChannel !== channel.streamId) return;
          var now = Date.now();
          var remaining = rows.filter(function (entry) { return !entry.end || entry.end > now; });
          var current = remaining[0];
          if (!current) return;
          if (!current.start || current.start <= now) {
            programme.textContent = "En direct  ·  " + current.title;
            remaining.shift();
          }
          if (remaining.length) following.textContent = "À suivre  ·  " + remaining[0].title;
        }).catch(function () {});
      }, 300);
    }

    var handleZoneKey = createZoneKeyHandler({
      onUp: dependencies.onUp,
      currentElement: function () {
        return dependencies.focusManager
          ? dependencies.focusManager.currentElement()
          : null;
      },
      channelElements: function () {
        return Array.prototype.slice.call(
          screen.querySelectorAll(".channel-card")
        );
      },
      loadMoreElement: function () {
        return screen.querySelector(".load-more-button");
      },
      selectedCategoryElement: function () {
        return screen.querySelector(".category-button.is-selected");
      },
      firstCategoryElement: function () {
        return screen.querySelector("[data-focus-zone='categories']");
      },
      focus: function (target) {
        return dependencies.focusManager
          ? dependencies.focusManager.focus(target)
          : false;
      }
    });

    function renderStatus() {
      var snapshot = state.snapshot();
      status.textContent = statusFor(snapshot);
      status.className = snapshot.error && !snapshot.channels.length
        ? "catalog-status is-error" : "catalog-status";
      notice.textContent = snapshot.notice || (
        snapshot.error && snapshot.channels.length ? snapshot.error : ""
      );
    }

    function categoryButton(id, name) {
      var button = element("button", "category-button", name);
      button.type = "button";
      button.id = id ? "category-" + id : "category-all";
      button.setAttribute("data-focusable", "true");
      button.setAttribute("data-focus-zone", "categories");
      if (state.selectedCategory() === id) button.classList.add("is-selected");
      button.addEventListener("click", function () {
        state.selectCategory(id);
        selectedChannel = null;
        heading.textContent = name;
        programme.textContent = "";
        following.textContent = "";
        renderCategories();
        renderStatus();
        renderGrid();
        focusLater(
          state.visibleChannels()[0]
            ? "channel-" + state.visibleChannels()[0].streamId
            : button.id
        );
      });
      return button;
    }

    function renderCategories() {
      var snapshot = state.snapshot();
      clear(categories);
      categories.appendChild(categoryButton("", "Toutes les chaînes"));
      if (dependencies.isFavorite) categories.appendChild(categoryButton("@favorites", "Favoris"));
      snapshot.categories.forEach(function (category) {
        categories.appendChild(categoryButton(String(category.id), category.name));
      });
    }

    function channelCard(channel) {
      var button = element("button", "channel-card");
      var artwork = element("span", "channel-artwork");
      var fallback = element("span", "channel-initials", initialsFor(channel.name));
      var title = element("span", "channel-title", channel.name);
      button.type = "button";
      button.id = "channel-" + channel.streamId;
      button.setAttribute("data-focusable", "true");
      button.setAttribute("data-focus-zone", "channels");
      fallback.setAttribute("aria-hidden", "true");
      artwork.appendChild(fallback);
      if (/^https?:\/\//i.test(channel.streamIcon || "")) {
        var image = element("img", "channel-logo");
        image.alt = "";
        image.addEventListener("load", function () { fallback.classList.add("replaced"); });
        image.addEventListener("error", function () {
          if (image.parentNode) image.parentNode.removeChild(image);
        });
        artwork.appendChild(image);
        if (dependencies.images) {
          image.pendingUrl = channel.streamIcon;
          dependencies.images.observe(image);
        } else image.src = channel.streamIcon;
      }
      if (dependencies.isFavorite && dependencies.isFavorite(channel)) title.textContent = "★  " + channel.name;
      button.addEventListener("focus", function () { guide(channel); });
      button.appendChild(artwork);
      button.appendChild(title);
      button.addEventListener("click", function () {
        dependencies.onOpenChannel(channel);
      });
      return button;
    }

    function renderGrid() {
      var snapshot = state.snapshot();
      if (dependencies.images) dependencies.images.disconnect();
      clear(grid);
      state.visibleChannels().forEach(function (channel) {
        grid.appendChild(channelCard(channel));
      });
      if (snapshot.hasMore) {
        var loadMore = element("button", "load-more-button", "Afficher plus");
        loadMore.type = "button";
        loadMore.id = "catalog-load-more";
        loadMore.setAttribute("data-focusable", "true");
        loadMore.setAttribute("data-focus-zone", "channels");
        loadMore.addEventListener("click", function () {
          var previousCount = state.visibleChannels().length;
          state.showMore();
          renderGrid();
          var next = state.visibleChannels()[previousCount];
          focusLater(next && "channel-" + next.streamId);
        });
        grid.appendChild(loadMore);
      }
    }

    function applyCatalog(catalog) {
      state.setCatalog(catalog || { categories: [], channels: [] }, !!dependencies.state);
      state.setError("");
      if (dependencies.onCatalogChanged) dependencies.onCatalogChanged({
        categories: state.snapshot().categories,
        channels: state.snapshot().channels,
        updatedAtMillis: catalog && catalog.updatedAtMillis || Date.now()
      });
      renderCategories();
      renderStatus();
      renderGrid();
    }

    function refreshCatalog() {
      var snapshot = state.snapshot();
      state.setLoading(true);
      state.setError("");
      state.setNotice("");
      renderStatus();
      return dependencies.client.liveCatalog().then(function (catalog) {
        var cached;
        if (destroyed) return;
        cached = {
          categories: catalog.categories || [],
          channels: catalog.channels || [],
          updatedAtMillis: Date.now()
        };
        applyCatalog(cached);
        return dependencies.storage.saveCatalog(cached).catch(function () {
          if (destroyed) return;
          state.setNotice("Catalogue actualisé, mais le cache local est indisponible.");
          renderStatus();
        });
      }).catch(function () {
        if (destroyed) return;
        state.setError(snapshot.channels.length
          ? "Actualisation impossible."
          : "Impossible de charger les chaînes.");
        renderStatus();
      }).then(function () {
        if (destroyed) return;
        state.setLoading(false);
        renderStatus();
        focusLater();
      });
    }

    if (dependencies.initialCatalog) {
      applyCatalog(dependencies.initialCatalog);
      if (dependencies.notice) {
        state.setNotice(dependencies.notice);
        renderStatus();
      }
      focusLater();
    } else {
      renderCategories();
      renderStatus();
      renderGrid();
      focusLater();
      dependencies.storage.loadCatalog().then(function (cached) {
        if (destroyed) return;
        if (cached && cached.channels && cached.channels.length) applyCatalog(cached);
        return refreshCatalog();
      }).catch(function () {
        if (!destroyed) refreshCatalog();
      });
    }

    return {
      handleKey: function (key) {
        var current = dependencies.focusManager.currentElement();
        if (zoneOf(current) === "categories") {
          if (key === "UP" && current === categories.firstChild && dependencies.onUp) return dependencies.onUp();
          if (key === "DOWN" || key === "UP" || key === "LEFT") {
            var next = key === "UP" ? current.previousElementSibling : current.nextElementSibling;
            if (next && key !== "LEFT") dependencies.focusManager.focus(next);
            return true;
          }
        }
        if (zoneOf(current) === "channels" && key === "RIGHT") {
          var sibling = current.nextElementSibling;
          if (sibling && sibling.offsetTop === current.offsetTop) dependencies.focusManager.focus(sibling);
          return true;
        }
        return handleZoneKey(key);
      },
      destroy: function () {
        destroyed = true;
        root.clearTimeout(timer);
      }
    };
  }

  var api = {
    initialsFor: initialsFor,
    statusFor: statusFor,
    isFirstChannelRow: isFirstChannelRow,
    createZoneKeyHandler: createZoneKeyHandler,
    mount: mount
  };
  root.PopcornLiveScreen = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
