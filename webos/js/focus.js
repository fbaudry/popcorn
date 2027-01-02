(function (root) {
  function normalizeKey(event) {
    var code = event && (event.keyCode || event.which);
    return {
      13: "OK",
      27: "BACK",
      415: "PLAY",
      19: "PAUSE",
      413: "STOP",
      412: "REWIND",
      417: "FORWARD",
      37: "LEFT",
      38: "UP",
      39: "RIGHT",
      40: "DOWN",
      461: "BACK"
    }[code] || null;
  }

  function createFocusManager(container) {
    var current = null;

    function visibleItems() {
      return Array.prototype.slice.call(
        container.querySelectorAll("[data-focusable='true']")
      ).filter(function (item) {
        return !item.disabled &&
          item.getAttribute("aria-hidden") !== "true" &&
          (item.offsetWidth > 0 || item.offsetHeight > 0 ||
            item.getClientRects && item.getClientRects().length);
      });
    }

    function focus(item) {
      if (!item || item.disabled || item.getAttribute("aria-hidden") === "true") return false;
      if (item === current && root.document && item === root.document.activeElement) return true;
      if (current && current.classList) current.classList.remove("is-focused");
      current = item;
      if (current.classList) current.classList.add("is-focused");
      if (current.focus) current.focus();
      var parent = item.parentElement;
      while (parent && parent !== container) {
        if (parent.getAttribute("data-scroll-container") === "true") {
          var itemRect = item.getBoundingClientRect();
          var bounds = parent.getBoundingClientRect();
          var scale = bounds.width / parent.offsetWidth || 1;
          if (itemRect.top < bounds.top + 9) parent.scrollTop -= (bounds.top + 9 - itemRect.top) / scale;
          if (itemRect.bottom > bounds.bottom - 9) parent.scrollTop += (itemRect.bottom - bounds.bottom + 9) / scale;
          if (itemRect.left < bounds.left + 9) parent.scrollLeft -= (bounds.left + 9 - itemRect.left) / scale;
          if (itemRect.right > bounds.right - 9) parent.scrollLeft += (itemRect.right - bounds.right + 9) / scale;
          return true;
        }
        parent = parent.parentElement;
      }
      return true;
    }

    function center(rect) {
      return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
    }

    function score(from, to, direction) {
      var a = center(from);
      var b = center(to);
      var primary;
      var secondary;
      if (direction === "RIGHT" && b.x <= a.x) return null;
      if (direction === "LEFT" && b.x >= a.x) return null;
      if (direction === "DOWN" && b.y <= a.y) return null;
      if (direction === "UP" && b.y >= a.y) return null;
      primary = direction === "LEFT" || direction === "RIGHT"
        ? Math.abs(b.x - a.x) : Math.abs(b.y - a.y);
      secondary = direction === "LEFT" || direction === "RIGHT"
        ? Math.abs(b.y - a.y) : Math.abs(b.x - a.x);
      return primary * 1000 + secondary;
    }

    function move(direction) {
      var items = visibleItems();
      var best = null;
      var origin;
      var bestScore = Infinity;
      if (!items.length) return false;
      if (!current || items.indexOf(current) === -1) return focus(items[0]);
      origin = current.getBoundingClientRect();
      items.forEach(function (candidate) {
        var candidateScore;
        if (candidate === current) return;
        candidateScore = score(
          origin,
          candidate.getBoundingClientRect(),
          direction
        );
        if (candidateScore !== null && candidateScore < bestScore) {
          best = candidate;
          bestScore = candidateScore;
        }
      });
      return best ? focus(best) : false;
    }

    return {
      focus: focus,
      focusFirst: function () { return focus(visibleItems()[0]); },
      restore: function (id) {
        var direct = root.document && root.document.getElementById && root.document.getElementById(id);
        if (direct && container.contains(direct) && focus(direct)) return true;
        var match = visibleItems().filter(function (item) { return item.id === id; })[0];
        return focus(match || visibleItems()[0]);
      },
      currentId: function () { return current && current.id || ""; },
      currentElement: function () { return current; },
      handleKey: function (key) {
        if (key === "OK" && current) {
          current.click();
          return true;
        }
        if (/^(LEFT|RIGHT|UP|DOWN)$/.test(key || "")) return move(key);
        return false;
      },
      handlePointerOver: function (event) {
        var target = event && event.target;
        while (target && target !== container) {
          if (target.getAttribute && target.getAttribute("data-focusable") === "true") {
            return focus(target);
          }
          target = target.parentElement;
        }
        return false;
      }
    };
  }

  var api = { normalizeKey: normalizeKey, createFocusManager: createFocusManager };
  root.PopcornFocus = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
