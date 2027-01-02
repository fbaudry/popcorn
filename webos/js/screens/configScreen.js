(function (root) {
  function validateConfig(value) {
    var config = root.PopcornXtreamUrlFactory.normalizeConfig(value || {});
    if (!config.baseUrl || !config.username || !config.password) {
      return { ok: false, message: "Tous les champs sont obligatoires." };
    }
    if (!/^https?:\/\//i.test(config.baseUrl)) {
      return { ok: false, message: "L’adresse doit commencer par http:// ou https://." };
    }
    return { ok: true, config: config };
  }

  function element(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function field(labelText, type, value, id) {
    var wrapper = element("label", "config-field");
    var label = element("span", "config-label", labelText);
    var input = element("input", "config-input");
    input.type = type;
    input.id = id;
    input.value = value || "";
    input.setAttribute("data-focusable", "true");
    wrapper.appendChild(label);
    wrapper.appendChild(input);
    return { wrapper: wrapper, input: input };
  }

  function mount(container, dependencies) {
    var destroyed = false;
    var initial = dependencies.initialConfig || {};
    var screen = element("main", "config-screen screen");
    var panel = element("section", "config-panel");
    var logo = element("img", "config-logo");
    var heading = element("h1", "", "Connexion Xtream");
    var description = element(
      "p",
      "config-description",
      "Saisissez les informations de votre abonnement Xtream."
    );
    var server = field("Adresse du serveur", "url", initial.baseUrl, "config-server");
    var username = field("Utilisateur", "text", initial.username, "config-username");
    var password = field("Mot de passe", "password", initial.password, "config-password");
    var error = element("p", "config-error", "");
    var submit = element("button", "primary-button", "Se connecter");

    logo.src = "assets/popcorn_brand.png";
    logo.alt = "Popcorn";
    error.setAttribute("role", "alert");
    submit.type = "button";
    submit.id = "config-submit";
    submit.setAttribute("data-focusable", "true");

    panel.appendChild(logo);
    panel.appendChild(heading);
    panel.appendChild(description);
    panel.appendChild(server.wrapper);
    panel.appendChild(username.wrapper);
    panel.appendChild(password.wrapper);
    panel.appendChild(error);
    panel.appendChild(submit);
    screen.appendChild(panel);
    container.innerHTML = "";
    container.appendChild(screen);

    function setBusy(busy) {
      submit.disabled = busy;
      submit.textContent = busy ? "Connexion…" : "Se connecter";
      if (!busy && dependencies.focusManager) dependencies.focusManager.restore(submit.id);
    }

    function showError(message) {
      error.textContent = message || "";
    }

    function finishFailure() {
      if (destroyed) return;
      showError("Connexion impossible. Vérifiez vos informations.");
      setBusy(false);
    }

    submit.addEventListener("click", function () {
      if (destroyed || submit.disabled) return;
      var result = validateConfig({
        baseUrl: server.input.value,
        username: username.input.value,
        password: password.input.value
      });
      var client;

      if (!result.ok) {
        showError(result.message);
        return;
      }

      showError("");
      setBusy(true);
      client = dependencies.createClient(function () { return result.config; });
      client.liveCatalog(true).then(function (catalog) {
        if (destroyed) return;
        if (!catalog || !catalog.channels || !catalog.channels.length) return finishFailure();
        var cached = {
          categories: catalog.categories || [],
          channels: catalog.channels || [],
          blocks: catalog.blocks,
          updatedAtMillis: Date.now()
        };
        return dependencies.storage.saveConfig(result.config).then(function (account) {
          if (destroyed) return;
          dependencies.onConnected(result.config, cached, account);
        }, function () {
          if (destroyed) return;
          showError("Espace insuffisant pour enregistrer le compte.");
          setBusy(false);
        });
      }).catch(finishFailure);
    });

    if (dependencies.focusManager) {
      dependencies.focusManager.restore(
        !initial.baseUrl ? server.input.id :
          !initial.username ? username.input.id :
            !initial.password ? password.input.id : submit.id
      );
    }

    return {
      destroy: function () {
        destroyed = true;
      }
    };
  }

  var api = { validateConfig: validateConfig, mount: mount };
  root.PopcornConfigScreen = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
