import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const focus = require("../js/focus.js");

function node(id, left, top) {
  const classes = new Set();
  return {
    id,
    disabled: false,
    offsetWidth: 100,
    offsetHeight: 60,
    clicks: 0,
    focuses: 0,
    classList: {
      add(value) { classes.add(value); },
      remove(value) { classes.delete(value); },
      contains(value) { return classes.has(value); }
    },
    getAttribute(name) {
      if (name === "aria-hidden") return "false";
      if (name === "data-focusable") return "true";
      return null;
    },
    getBoundingClientRect() {
      return { left, top, right: left + 100, bottom: top + 60, width: 100, height: 60 };
    },
    getClientRects() { return [this.getBoundingClientRect()]; },
    focus() { this.focuses += 1; },
    click() { this.clicks += 1; },
    scrollIntoView() {}
  };
}

test("normalizes LG remote keys", () => {
  assert.equal(focus.normalizeKey({ keyCode: 37 }), "LEFT");
  assert.equal(focus.normalizeKey({ keyCode: 13 }), "OK");
  assert.equal(focus.normalizeKey({ keyCode: 461 }), "BACK");
});

test("moves spatially and activates the focused card", () => {
  const left = node("left", 0, 0);
  const right = node("right", 200, 0);
  const down = node("down", 0, 200);
  const manager = focus.createFocusManager({
    querySelectorAll() { return [left, right, down]; }
  });

  manager.focus(left);
  assert.equal(manager.handleKey("RIGHT"), true);
  assert.equal(right.focuses, 1);
  assert.equal(manager.handleKey("OK"), true);
  assert.equal(right.clicks, 1);
});

test("pointer hover and explicit restoration converge on the same focus state", () => {
  const first = node("first", 0, 0);
  const manager = focus.createFocusManager({
    querySelectorAll() { return [first]; }
  });

  assert.equal(manager.handlePointerOver({ target: first }), true);
  assert.equal(manager.currentId(), "first");
  assert.equal(manager.currentElement(), first);
  manager.restore("first");
  assert.equal(first.focuses, 2);
  assert.equal(manager.currentElement(), first);
});
