(function (root) {
  var titles = { home: "Accueil", tv: "TV", movies: "Films", series: "Séries", search: "Recherche" };
  var helpers = root.PopcornLibrary;
  var pageSize = 48;

  function add(parent, tag, className, text) {
    var node = document.createElement(tag);
    node.className = className;
    if (text !== undefined) node.textContent = text;
    parent.appendChild(node);
    return node;
  }

  function interactive(node, id) {
    node.id = id;
    node.setAttribute("data-focusable", "true");
    node.moves = {};
    return node;
  }

  function button(parent, id, label, action, style) {
    var node = interactive(add(parent, "button", style || "pill", label), id);
    node.type = "button";
    node.addEventListener("click", action);
    return node;
  }

  function scroll(node) {
    node.setAttribute("data-scroll-container", "true");
    return node;
  }

  function grid(nodes, columns, left, up, right, down) {
    nodes.forEach(function (node, i) {
      node.moves.LEFT = i % columns ? nodes[i - 1] : left;
      node.moves.RIGHT = (i + 1) % columns && nodes[i + 1] || right;
      node.moves.UP = nodes[i - columns] || up;
      node.moves.DOWN = nodes[i + columns] ||
        (Math.floor(i / columns) < Math.floor((nodes.length - 1) / columns) ? nodes[nodes.length - 1] : down);
    });
  }

  function logo(parent) {
    var image = add(parent, "img", "brand");
    image.src = "assets/popcorn_brand.png";
    image.alt = "Popcorn";
  }

  function art(parent, url, style, observer) {
    if (!root.PopcornXtreamNormalizer.imageUrl(url)) return;
    var image = add(parent, "img", style);
    image.alt = "";
    image.addEventListener("load", function () { image.classList.add("ready"); });
    image.addEventListener("error", function () { if (image.parentNode) parent.removeChild(image); });
    if (observer) {
      image.pendingUrl = url;
      observer.observe(image);
    } else image.src = url;
  }

  function mount(container, deps) {
    var page = deps.page;
    var name = page.name;
    var focus = deps.focus;
    var lists = deps.catalogs.lists;
    var library = deps.library;
    var user = library.current();
    var body;
    var nav;
    var first;
    var live;
    var generation = 0;
    var changeTimer;
    var searchTimer;
    var refreshMatches;
    var previewTimer;
    var previewKey;
    var destroyed = false;
    // Large poster grids must not compete with the remote for every keystroke.
    var images = root.IntersectionObserver && new root.IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (destroyed || !entry.intersectionRatio || !entry.target.pendingUrl) return;
        images.unobserve(entry.target);
        entry.target.src = entry.target.pendingUrl;
        entry.target.pendingUrl = null;
      });
    });

    function openItem(item) {
      if (item.kind === "tv") deps.open("player", { channel: item.versions[0] });
      else deps.open("detail", { item: item });
    }

    function homeButton() { deps.open("home"); }
    function onUp() {
      page.contentFocus = focus.currentId();
      return focus.focus(nav);
    }

    function header() {
      var bar = add(container, "header", "topbar");
      logo(bar);
      var menu = add(bar, "nav", "main-nav");
      var tools = add(bar, "nav", "tools");
      var buttons = [];
      function link(section, parent, label, style) {
        var b = button(parent, "nav-" + section, label, function () {
          if (section === name) enter();
          else deps.open(section);
        }, style + (name === section ? " selected" : ""));
        if (section === name) nav = b;
        buttons.push(b);
        return b;
      }
      function enter() {
        var candidate = page.contentFocus && document.getElementById(page.contentFocus);
        focus.focus(candidate || first);
      }
      ["home", "tv", "movies", "series"].forEach(function (key) {
        link(key, menu, titles[key], "nav-button");
      });
      var search = link("search", tools, "", "tool");
      search.setAttribute("aria-label", "Rechercher");
      search.innerHTML = '<svg viewBox="0 0 32 32"><circle cx="13" cy="13" r="9"/><path d="M20 20l8 8"/></svg>';
      var settings = link("settings", tools, "", "tool");
      settings.setAttribute("aria-label", "Paramètres");
      settings.innerHTML = '<svg viewBox="0 0 32 32"><path d="M4 10h5m7 0h12M4 22h12m7 0h5"/><circle cx="12.5" cy="10" r="3.5"/><circle cx="19.5" cy="22" r="3.5"/></svg>';
      link("profiles", tools, user.name.charAt(0).toUpperCase(), "tool avatar").setAttribute("aria-label", user.name);
      grid(buttons, buttons.length, null, null, null, enter);
    }

    function stage(parent, style) {
      var backdrop = add(parent, "div", "backdrop");
      var hero = add(parent, "section", style);
      var kicker = add(hero, "p", "eyebrow");
      var heading = add(hero, "h1", "hero-title");
      var description = add(hero, "p", "synopsis");
      function show(item, label, details) {
        var key = item && item.key;
        if (!item || previewKey === key && !details) return;
        previewKey = key;
        root.clearTimeout(previewTimer);
        kicker.textContent = label;
        heading.textContent = item.name;
        description.textContent = item.year || "";
        backdrop.innerHTML = "";
        function populate(info) {
          if (destroyed || previewKey !== key) return;
          description.textContent = info.plot || [item.year, info.genre, info.duration].filter(Boolean).join("   ·   ");
          var wide = info.backdrop;
          art(backdrop, wide || info.cover || item.cover, wide ? "panorama" : "feature-cover");
        }
        if (details) populate(details);
        else if (item.kind !== "tv") {
          previewTimer = root.setTimeout(function () {
            deps.info(item.kind, item.versions[0].id).then(populate, function () { populate({}); });
          }, 250);
        }
      }
      return { node: hero, show: show, heading: heading, kicker: kicker, description: description };
    }

    function card(parent, item, prefix, onFocus) {
      var isTV = item.kind === "tv";
      var node = button(parent, prefix + item.key, "", function () { openItem(item); },
        isTV ? "poster live-poster" : "poster");
      var face = add(node, "span", "cover");
      face.setAttribute("aria-hidden", "true");
      add(face, "span", "initials", isTV ? root.PopcornLiveScreen.initialsFor(item.name) : item.name);
      art(face, item.cover, "card-image", images);
      if (isTV ? library.favoriteChannel(item.versions[0]) : user.favorites[item.key]) add(face, "span", "favorite", "★");
      add(node, "span", "caption", item.name);
      if (onFocus) node.addEventListener("focus", function () { onFocus(item); });
      return node;
    }

    function history(kind, unfinished) {
      var items = [];
      user.history.forEach(function (entry) {
        var item = deps.catalogs.find(entry.key);
        if (!item || kind && item.kind !== kind) return;
        if (unfinished && !library.progress(entry.key, entry.id).time) return;
        if (items.indexOf(item) === -1) items.push(item);
      });
      return items;
    }

    function savedItems() {
      var seen = Object.create(null);
      return Object.keys(user.favorites).reverse().map(deps.catalogs.find).filter(function (item) {
        if (!item || seen[item.key]) return false;
        seen[item.key] = true;
        return true;
      });
    }

    function home() {
      var hero = stage(body, "hero home-hero");
      var rails = scroll(add(body, "div", "shelves"));
      var rows = [];
      var recent = history();
      var unfinished = history(null, true);
      var selected;
      var myList = savedItems();

      function select(item) {
        selected = item;
        hero.show(item, item.kind === "tv" ? "En direct" : (item.kind === "movies" ? "Film" : "Série"));
        first.textContent = item.kind === "tv" ? "▶   Regarder" : "Voir la fiche";
      }

      first = button(hero.node, "home-action", "Voir la TV", function () {
        if (selected) openItem(selected);
        else deps.open("tv");
      }, "pill primary");
      hero.heading.textContent = "Bienvenue, " + user.name;
      hero.kicker.textContent = "Votre espace";
      hero.description.textContent = deps.catalogs.notices.tv || "Chargement du catalogue…";
      function shelf(id, label, items) {
        if (!items || !items.length) return;
        if (!selected) select(items[0]);
        var section = add(rails, "section", "shelf");
        add(section, "h2", "shelf-title", label);
        var row = scroll(add(section, "div", "shelf-row"));
        var nodes = items.slice(0, 12).map(function (item) {
          var node = card(row, item, id + "-", select);
          node.addEventListener("focus", function () {
            rails.scrollTop = section.offsetTop;
          });
          return node;
        });
        rows.push(nodes);
      }
      shelf("resume", "À reprendre", unfinished);
      shelf("list", "Ma liste", myList);
      shelf("recent", "Derniers visionnages", recent);
      shelf("live", "En direct", lists.tv && lists.tv.items);
      shelf("films", "Films", lists.movies && lists.movies.items);
      shelf("shows", "Séries", lists.series && lists.series.items);
      if (!selected && lists.tv) hero.description.textContent = "Explorez les rubriques de votre catalogue.";
      rows.forEach(function (row, r) {
        grid(row, row.length);
        row.forEach(function (node, i) {
          node.moves.UP = r ? rows[r - 1][Math.min(rows[r - 1].length - 1, i)] : first;
          node.moves.DOWN = rows[r + 1] && rows[r + 1][Math.min(rows[r + 1].length - 1, i)];
        });
      });
      first.moves.UP = onUp;
      first.moves.DOWN = rows.length && rows[0][0];
    }

    function browse() {
      var source = lists[name];
      var hero = stage(body, "hero catalog-hero");
      var panel = add(body, "div", "browse");
      var sidebar = scroll(add(panel, "aside", "category-list"));
      var area = add(panel, "section", "results");
      var categories = [];
      var cards = [];
      var selected;
      var category = page.category || "";
      var all = source ? source.items : [];
      var items = category === "@continue" ? history(name, true)
        : category === "@favorites" ? all.filter(function (item) { return user.favorites[item.key]; })
        : category ? all.filter(function (item) { return item.categories.indexOf(category) !== -1; }) : all;

      function option(id, label) {
        var node = button(sidebar, "filter-" + (id || "all"), label, function () {
          page.category = id;
          page.limit = pageSize;
          draw();
        }, "category-button" + (id === category ? " is-selected" : ""));
        if (id === category) selected = node;
        categories.push(node);
      }
      option("", name === "movies" ? "Tous les films" : "Toutes les séries");
      option("@favorites", "Ma liste");
      option("@continue", "À reprendre");
      if (source) source.categories.forEach(function (row) { option(row.id, row.name); });
      selected = selected || categories[0];
      hero.heading.textContent = titles[name];
      var message = deps.catalogs.notices[name] || (!source ? "Chargement du catalogue…" : "");
      add(area, "p", "result-count", message || (!items.length ? "Aucun titre dans cette sélection." :
        items.length + (items.length === 1 ? " titre" : " titres")));
      var results = scroll(add(area, "div", "poster-grid"));
      var limit = page.limit || pageSize;
      function preview(item) { hero.show(item, titles[name]); }
      cards = items.slice(0, limit).map(function (item) { return card(results, item, "result-", preview); });
      if (items.length > limit) {
        cards.push(button(results, "more", "Afficher plus", function () {
          page.limit = limit + pageSize;
          draw("result-" + items[limit].key);
        }, "load-more-button"));
      }
      grid(categories, 1, null, onUp, cards[0]);
      grid(cards, 4, selected, onUp);
      first = cards[0] || selected;
      if (items.length) preview(items[0]);
    }

    function tv() {
      if (!page.liveState) page.liveState = root.PopcornState.createLiveState(library.favoriteChannel);
      live = root.PopcornLiveScreen.mount(body, {
        state: page.liveState, client: deps.client, focusManager: focus, onUp: onUp, images: images,
        initialCatalog: deps.catalogs.live() || { channels: [], categories: [] },
        isFavorite: library.favoriteChannel, restoreFocusId: page.focus,
        notice: deps.catalogs.notices.tv || (lists.tv ? "" : "Chargement des chaînes…"),
        onOpenChannel: function (channel) { deps.open("player", { channel: channel }); }
      });
      first = body.querySelector(".channel-card") || body.querySelector(".category-button");
    }

    function search() {
      var form = add(body, "section", "search-form");
      add(form, "h1", "", "Rechercher");
      var field = interactive(add(form, "input", "config-input"), "query");
      field.value = page.query || "";
      field.placeholder = "Une chaîne, un film, une série…";
      field.maxLength = 80;
      var keyboard = add(form, "div", "keyboard");
      var keys = [];
      var results = add(body, "section", "search-results");
      var heading = add(results, "h2", "shelf-title");
      var matches = scroll(add(results, "div", "poster-grid"));
      var buttons;

      function update() {
        if (destroyed || !body.contains(field)) return;
        root.clearTimeout(searchTimer);
        searchTimer = null;
        var query = helpers.fold(page.query);
        var ready = ["movies", "series", "tv"].every(function (kind) {
          return lists[kind] || deps.catalogs.notices[kind];
        });
        var limit = page.limit || pageSize;
        var found = query ? helpers.searchCatalog(lists, query, limit + 1) : { items: history() };
        heading.textContent = !query ? "Derniers visionnages" : found.total ?
          found.total + (found.total === 1 ? " résultat" : " résultats") :
          (ready ? "Aucun résultat" : "Recherche dans le catalogue…");
        if (images) images.disconnect();
        matches.innerHTML = "";
        buttons = found.items.slice(0, limit).map(function (item) {
          return card(matches, item, "match-", null);
        });
        if (found.items.length > limit) {
          buttons.push(button(matches, "more", "Afficher plus", function () {
            page.limit = limit + pageSize;
            update();
            focus.focus(buttons[limit]);
          }, "load-more-button"));
        }
        grid(buttons, 3, keys[7], onUp);
        grid(keys, 8, null, field, buttons[0]);
        field.moves.DOWN = keys[0];
        field.moves.UP = onUp;
      }

      function input() {
        page.query = field.value;
        page.limit = pageSize;
        root.clearTimeout(searchTimer);
        // Keep rapid remote input off the path that rebuilds the result grid.
        searchTimer = root.setTimeout(refreshMatches, 300);
      }
      field.addEventListener("input", input);
      field.addEventListener("keydown", function (event) {
        if (event.keyCode !== 13) return;
        root.clearTimeout(searchTimer);
        update();
        focus.focus(buttons[0] || keys[0]);
        event.preventDefault();
        event.stopPropagation();
      });
      "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".split("").concat(["-", "·", "␣", "⌫"]).forEach(function (letter, i) {
        keys.push(button(keyboard, "key-" + i, letter, function () {
          if (letter === "⌫") field.value = field.value.slice(0, -1);
          else if (field.value.length < field.maxLength) field.value += letter === "␣" ? " " : letter;
          input();
        }, "letter"));
      });
      first = field;
      refreshMatches = function () {
        var current = focus.currentElement();
        var inResults = matches.contains(current);
        update();
        if (inResults) focus.focus(document.getElementById(current.id) || buttons[0] || field);
      };
      update();
    }

    function detail() {
      var item = page.item;
      var latest = library.latest(item.key);
      var series = item.kind === "series";
      if (!page.version) {
        page.version = item.versions.filter(function (version) {
          return latest && (latest.version || latest.id) === version.id;
        })[0] || item.versions[0];
      }
      var version = page.version;
      var hero = stage(body, "hero detail-hero");
      var section = add(body, "div", "detail-controls");
      var actions = add(section, "div", "actions");
      var controls = [];
      var episodes = [];
      var seasons = [];
      var versionButtons = [];
      var versionRow;
      var go;
      var token = generation;
      var label = [series ? "Série" : "Film", item.year].filter(Boolean).join("   ·   ");
      hero.show(item, label, page.info || {});
      var status = add(section, "p", "detail-status", "");

      function play(entry) {
        var progress = library.progress(item.key, entry.id);
        deps.open("player", { media: {
          name: series ? item.name + "  ·  " + episodeTitle(entry) : item.name,
          kind: item.kind, id: entry.id, key: item.key, version: version.id,
          extension: entry.extension || page.info && page.info.extension,
          start: user.resume ? progress.time : 0
        } });
      }

      function episodeTitle(episode) {
        return (episode.season ? "S" + episode.season + "  ·  " : "Spécial  ·  ") +
          "Épisode " + episode.number;
      }

      function favoriteText() { return user.favorites[item.key] ? "✓   Dans ma liste" : "+   Ma liste"; }
      go = button(actions, "play", series ? "Chargement…" : "▶   Regarder", function () {
        if (page.target) play(page.target);
        else if (series && page.error) {
          page.info = null;
          page.error = false;
          draw();
        }
      }, "pill primary");
      first = go;
      controls.push(go);
      var favorite = button(actions, "favorite", favoriteText(), function () {
        library.toggleFavorite(item.key);
        favorite.textContent = favoriteText();
        deps.save();
      });
      controls.push(favorite);
      controls.push(button(actions, "detail-back", "Retour", deps.back));

      if (item.versions.length > 1) {
        versionRow = scroll(add(section, "div", "versions"));
        item.versions.forEach(function (row, i) {
          var versionName = row.name.replace(/^\|([a-z]{2,6})\|\s*/i, "$1  ·  ");
          var node = button(versionRow, "edition-" + row.id, versionName + "  ·  " +
            (row.extension || "Version " + (i + 1)).toUpperCase(), function () {
            if (page.version === row) { focus.focus(go); return; }
            page.version = row;
            page.info = page.season = page.target = null;
            page.error = false;
            draw();
          }, "variant" + (row === version ? " selected" : ""));
          versionButtons.push(node);
        });
      }

      function seasonList(rows) {
        var panel = add(section, "div", "seasons");
        var menu = scroll(add(panel, "aside", "category-list"));
        var list = scroll(add(panel, "div", "episodes"));
        var previous = rows.filter(function (entry) { return latest && latest.id === entry.id; })[0];
        if (page.season == null) page.season = (previous || rows[0]).season;
        var all = [];
        var inSeason = rows.filter(function (entry) { return entry.season === page.season; });
        page.target = previous && previous.season === page.season ? previous : inSeason[0];
        var index = inSeason.indexOf(page.target);
        if (library.progress(item.key, page.target.id).done && inSeason[index + 1]) page.target = inSeason[index + 1];
        rows.forEach(function (entry) {
          if (all.indexOf(entry.season) === -1) all.push(entry.season);
        });
        all.forEach(function (season) {
          seasons.push(button(menu, "season-" + season, season ? "Saison " + season : "Épisodes spéciaux", function () {
            page.season = season;
            draw("episode-" + rows.filter(function (e) { return e.season === season; })[0].id);
          }, "category-button" + (season === page.season ? " is-selected" : "")));
        });
        inSeason.forEach(function (entry) {
          var progress = library.progress(item.key, entry.id);
          var node = button(list, "episode-" + entry.id, "", function () { play(entry); }, "episode");
          var number = add(node, "span", "episode-art", entry.number);
          art(number, entry.image, "card-image", images);
          add(node, "span", "episode-name", entry.title || episodeTitle(entry));
          add(node, "span", "episode-progress", progress.done ? "Vu" : progress.time ? helpers.clock(progress.time) : "");
          episodes.push(node);
        });
        var above = versionButtons[item.versions.indexOf(version)] || go;
        grid(episodes, 1, seasons[all.indexOf(page.season)], above);
        grid(seasons, 1, null, above, episodes[0]);
      }

      function wire() {
        var row = versionButtons[item.versions.indexOf(version)];
        grid(controls, controls.length, null, null, null, row || episodes[0]);
        grid(versionButtons, versionButtons.length, null, go, null, episodes[0]);
      }

      function ready() {
        if (series) {
          if (page.info && page.info.episodes.length) seasonList(page.info.episodes);
          else {
            page.error = true;
            go.textContent = "Réessayer";
            status.textContent = "Épisodes indisponibles. Essayez une autre version ou réessayez.";
          }
        } else page.target = version;
        if (page.target) {
          var progress = library.progress(item.key, page.target.id);
          var resume = progress.time && user.resume;
          go.textContent = "▶   " + (resume ? "Reprendre" : "Regarder") +
            (series ? "  ·  " + episodeTitle(page.target) : "") + (resume ? "  ·  " + helpers.clock(progress.time) : "");
        }
        wire();
      }

      wire();
      if (!series) ready();
      if (page.info) {
        if (series) ready();
      } else {
        deps.info(item.kind, version.id).then(function (info) {
          if (destroyed || generation !== token) return;
          page.info = info;
          hero.show(item, label, info);
          if (series) ready();
        }, function () {
          if (!destroyed && generation === token && series) ready();
        });
      }
    }

    function settings() {
      var panel = add(body, "section", "personal");
      var nodes = [];
      logo(panel);
      add(panel, "h1", "", "Paramètres");
      function ticket(id, title, subtitle, handler) {
        var node = button(panel, id, "", handler, "ticket");
        add(node, "strong", "", title);
        add(node, "span", "", subtitle);
        nodes.push(node);
        return node;
      }
      first = ticket("profiles", "Gérer les profils", user.name, function () { deps.open("profiles"); });
      function resumeLabel() { return user.resume ? "Au dernier point de lecture" : "Toujours depuis le début"; }
      var resume = ticket("resume", "Reprise automatique", resumeLabel(), function () {
        user.resume = !user.resume;
        deps.save();
        resume.lastChild.textContent = resumeLabel();
      });
      ticket("list", "Ma liste", "Vos films, séries et chaînes préférés", function () { deps.open("favorites"); });
      var refresh = ticket("refresh", "Actualiser le catalogue", "TV, films et séries", function () {
        refresh.lastChild.textContent = "Actualisation…";
        deps.catalogs.load(null, true).then(function () {
          if (destroyed) return;
          var errors = deps.catalogs.notices;
          refresh.lastChild.textContent = errors.tv || errors.movies || errors.series || "Catalogue à jour";
        });
      });
      ticket("account", "Changer de compte", "Se connecter avec un autre abonnement Xtream", function () {
        deps.open("config");
      });
      nodes.push(button(panel, "settings-back", "Retour", deps.back, "back"));
      grid(nodes, 1);
    }

    function profiles() {
      var panel = add(body, "section", "personal");
      var nodes = [];
      logo(panel);
      var initial = add(body, "div", "profile-preview", user.name.charAt(0).toUpperCase());
      if (name === "create") {
        add(panel, "h1", "", "Nouveau profil");
        var field = interactive(add(panel, "input", "config-input"), "profile-name");
        field.maxLength = 18;
        field.placeholder = "Prénom";
        field.addEventListener("input", function () { initial.textContent = field.value.trim().charAt(0).toUpperCase(); });
        initial.textContent = "";
        nodes.push(field);
        nodes.push(button(panel, "create", "Créer mon profil", function () {
          var value = field.value.trim();
          if (!value) { focus.focus(field); return; }
          library.add(value);
          deps.save();
          homeButton();
        }, "pill primary"));
        first = field;
      } else {
        add(panel, "h1", "", "Qui regarde ?");
        var choices = scroll(add(panel, "div", "profile-list"));
        library.data.profiles.forEach(function (profile, index) {
          var active = library.data.active === index;
          var node = button(choices, "profile-" + index, profile.name + (active ? "    ✓" : ""), function () {
            library.data.active = index;
            deps.save();
            homeButton();
          }, "ticket");
          node.addEventListener("focus", function () { initial.textContent = profile.name.charAt(0).toUpperCase(); });
          nodes.push(node);
          if (active) first = node;
        });
        nodes.push(button(panel, "add", "+   Ajouter un profil", function () { deps.open("create"); }, "ticket"));
      }
      nodes.push(button(panel, "profiles-back", "Retour", deps.back, "back"));
      grid(nodes, 1);
    }

    function favorites() {
      var heading = add(body, "header", "favorites-heading");
      var back = button(heading, "back", "Retour", deps.back, "back");
      add(heading, "h1", "", "Ma liste");
      var results = scroll(add(body, "section", "poster-grid favorites-grid"));
      var items = savedItems();
      var cards = items.map(function (item) { return card(results, item, "saved-"); });
      if (!cards.length) add(results, "p", "", "Ajoutez une chaîne depuis le lecteur ou un titre depuis sa fiche.");
      grid(cards, 4, null, back);
      back.moves.DOWN = cards[0];
      first = cards[0] || back;
    }

    function draw(preferred) {
      generation++;
      root.clearTimeout(previewTimer);
      previewKey = null;
      if (images) images.disconnect();
      if (live) live.destroy();
      live = null;
      container.innerHTML = "";
      if (titles[name]) header();
      body = add(container, "main", "page page-" + name);
      if (name === "home") home();
      if (name === "movies" || name === "series") browse();
      if (name === "detail") detail();
      if (name === "tv") {
        page.focus = preferred;
        tv();
        return;
      }
      if (name === "search") search();
      if (name === "settings") settings();
      if (name === "profiles" || name === "create") profiles();
      if (name === "favorites") favorites();
      var requested = preferred && document.getElementById(preferred);
      focus.focus(requested || first);
    }

    draw(page.focus);
    return {
      handleKey: function (key) {
        var node = focus.currentElement();
        if (node && node.moves && /^(UP|DOWN|LEFT|RIGHT)$/.test(key)) {
          if (node.tagName === "INPUT" && (key === "LEFT" || key === "RIGHT")) return false;
          if (searchTimer && node.id.indexOf("key-") === 0) {
            if (key === "RIGHT" && Number(node.id.slice(4)) % 8 === 7) refreshMatches();
            else {
              root.clearTimeout(searchTimer);
              searchTimer = root.setTimeout(refreshMatches, 300);
            }
          }
          var destination = node.moves[key];
          if (typeof destination === "function") destination();
          else if (destination) focus.focus(destination);
          return true;
        }
        return live ? live.handleKey(key) : false;
      },
      changed: function (kind) {
        if (kind !== name && !/^(home|search|favorites)$/.test(name)) return;
        root.clearTimeout(changeTimer);
        changeTimer = root.setTimeout(function () {
          if (destroyed) return;
          if (refreshMatches) refreshMatches();
          else draw(focus.currentId());
        }, 50);
      },
      destroy: function () {
        destroyed = true;
        if (images) images.disconnect();
        root.clearTimeout(changeTimer);
        root.clearTimeout(searchTimer);
        root.clearTimeout(previewTimer);
        if (live) live.destroy();
      }
    };
  }

  root.PopcornLibraryScreen = { mount: mount };
})(typeof window !== "undefined" ? window : globalThis);
