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
        if (isFirstChannelRow(current, channels)) return true;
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
    var state = root.PopcornState.createLiveState();
    var screen = element("main", "catalog-screen screen");
    var rail = element("aside", "catalog-rail");
    var logo = element("img", "catalog-logo");
    var categories = element("nav", "category-list");
    var main = element("section", "catalog-main");
    var header = element("header", "catalog-header");
    var heading = element("h1", "", "Chaînes TV");
    var status = element("p", "catalog-status", "");
    var notice = element("p", "catalog-notice", "");
    var grid = element("div", "channel-grid");

    logo.src = "assets/popcorn-logo.svg";
    logo.alt = "Popcorn";
    grid.setAttribute("data-scroll-container", "true");

    rail.appendChild(logo);
    rail.appendChild(categories);
    header.appendChild(heading);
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
        dependencies.focusManager.restore(
          preferredId ||
          dependencies.restoreFocusId ||
          (state.visibleChannels()[0] && "channel-" + state.visibleChannels()[0].streamId) ||
          (state.snapshot().selectedCategoryId
            ? "category-" + state.snapshot().selectedCategoryId
            : "category-all")
        );
      }, 0);
    }

    var handleZoneKey = createZoneKeyHandler({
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
      var snapshot = state.snapshot();
      var button = element("button", "category-button", name);
      button.type = "button";
      button.id = id ? "category-" + id : "category-all";
      button.setAttribute("data-focusable", "true");
      button.setAttribute("data-focus-zone", "categories");
      if (snapshot.selectedCategoryId === id) button.classList.add("is-selected");
      button.addEventListener("click", function () {
        state.selectCategory(id);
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
      categories.appendChild(categoryButton("", "Toutes"));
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
      artwork.appendChild(fallback);
      if (channel.streamIcon) {
        var image = element("img", "channel-logo");
        image.alt = "";
        image.src = channel.streamIcon;
        image.addEventListener("error", function () {
          if (image.parentNode) image.parentNode.removeChild(image);
        });
        artwork.appendChild(image);
      }
      button.appendChild(artwork);
      button.appendChild(title);
      button.addEventListener("click", function () {
        dependencies.onOpenChannel(channel);
      });
      return button;
    }

    function renderGrid() {
      var snapshot = state.snapshot();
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
      state.setCatalog(catalog || { categories: [], channels: [] });
      state.setError("");
      dependencies.onCatalogChanged({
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
      handleKey: handleZoneKey,
      destroy: function () {
        destroyed = true;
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
