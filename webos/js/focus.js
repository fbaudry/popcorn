(function (root) {
  function normalizeKey(event) {
    var code = event && (event.keyCode || event.which);
    return {
      13: "OK",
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
      if (!item) return false;
      if (current && current.classList) current.classList.remove("is-focused");
      current = item;
      if (current.classList) current.classList.add("is-focused");
      if (current.focus) current.focus();
      if (current.scrollIntoView) {
        try { current.scrollIntoView({ block: "nearest", inline: "nearest" }); }
        catch (error) { current.scrollIntoView(false); }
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
      var bestScore = Infinity;
      if (!items.length) return false;
      if (!current || items.indexOf(current) === -1) return focus(items[0]);
      items.forEach(function (candidate) {
        var candidateScore;
        if (candidate === current) return;
        candidateScore = score(
          current.getBoundingClientRect(),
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
