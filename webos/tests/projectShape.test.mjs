import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const expectedScripts = [
  "js/state.js",
  "js/vendor/fflate.js",
  "js/storage.js",
  "js/library.js",
  "js/focus.js",
  "js/xtream/urlFactory.js",
  "js/xtream/normalizer.js",
  "js/xtream/client.js",
  "js/screens/configScreen.js",
  "js/screens/liveScreen.js",
  "js/screens/playerScreen.js",
  "js/screens/libraryScreen.js",
  "js/app.js"
];

test("loads TV and library modules in dependency order", async () => {
  const html = await readFile(new URL("../index.html", import.meta.url), "utf8");
  const scripts = Array.from(html.matchAll(/src=["']([^"']+\.js)["']/g), (match) => match[1]);

  assert.deepEqual(scripts, expectedScripts);
  assert.doesNotMatch(html, /<script[^>]+src=["']https?:/i);
});

test("keeps the Popcorn package identity and limits the public Xtream API", async () => {
  const appInfo = JSON.parse(await readFile(new URL("../appinfo.json", import.meta.url), "utf8"));
  const serviceInfo = JSON.parse(
    await readFile(new URL("../services/xtream/services.json", import.meta.url), "utf8")
  );
  const commands = serviceInfo.services.flatMap((service) => service.commands || []);

  assert.equal(appInfo.id, "com.popcorn.live.webos");
  assert.equal(appInfo.version, "0.3.5");
  assert.equal(appInfo.disableBackHistoryAPI, true);
  assert.equal(appInfo.resolution, "1920x1080");
  assert.deepEqual(commands.map((command) => [command.name, command.public]), [
    ["liveCatalog", true],
    ["mediaCatalog", true],
    ["mediaInfo", true],
    ["programmes", true],
    ["catalogCache", true]
  ]);
});
