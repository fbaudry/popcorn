(function (root) {
  function element(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function playerModel(channel) {
    return {
      title: channel && channel.name || "Lecture",
      loading: true,
      error: ""
    };
  }

  function mount(container, dependencies) {
    var channel = dependencies.channel;
    var model = playerModel(channel);
    var screen = element("main", "player-screen screen");
    var video = element("video", "video-player");
    var overlay = element("div", "player-overlay");
    var title = element("h1", "player-title", model.title);
    var status = element("p", "player-status", "Chargement…");
    var error = element("p", "player-error", "");
    var back = element("button", "player-back", "Retour");
    var source = dependencies.urlFactory.hlsPlaybackUrl(channel.streamId);
    var destroyed = false;

    video.autoplay = true;
    video.controls = false;
    video.setAttribute("playsinline", "true");
    error.setAttribute("role", "alert");
    back.type = "button";
    back.id = "player-back";
    back.setAttribute("data-focusable", "true");
    back.addEventListener("click", dependencies.onBack);

    overlay.appendChild(title);
    overlay.appendChild(status);
    overlay.appendChild(error);
    overlay.appendChild(back);
    screen.appendChild(video);
    screen.appendChild(overlay);
    container.innerHTML = "";
    container.appendChild(screen);

    function onCanPlay() {
      var promise;
      if (destroyed) return;
      promise = video.play();
      if (promise && promise.catch) promise.catch(function () {});
    }

    function onPlaying() {
      if (destroyed) return;
      status.textContent = "";
      overlay.classList.add("is-playing");
    }

    function onError() {
      if (destroyed) return;
      status.textContent = "";
      error.textContent = "Cette chaîne ne peut pas être lue sur cette TV.";
      overlay.classList.remove("is-playing");
      if (dependencies.focusManager) dependencies.focusManager.restore(back.id);
    }

    video.addEventListener("canplay", onCanPlay);
    video.addEventListener("playing", onPlaying);
    video.addEventListener("error", onError);
    video.src = source;
    video.load();
    if (dependencies.focusManager) dependencies.focusManager.restore(back.id);

    return {
      destroy: function () {
        destroyed = true;
        video.removeEventListener("canplay", onCanPlay);
        video.removeEventListener("playing", onPlaying);
        video.removeEventListener("error", onError);
        video.pause();
        video.removeAttribute("src");
        video.load();
      }
    };
  }

  var api = { playerModel: playerModel, mount: mount };
  root.PopcornPlayerScreen = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
