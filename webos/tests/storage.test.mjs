import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const storageModule = require("../js/storage.js");

function fakeLocalStorage() {
  const data = new Map();
  return {
    getItem(key) { return data.has(key) ? data.get(key) : null; },
    setItem(key, value) { data.set(key, String(value)); },
    removeItem(key) { data.delete(key); }
  };
}

test("persists only config and live catalog", async () => {
  const storage = storageModule.createLocalStorageAdapter(fakeLocalStorage());
  const config = { baseUrl: "https://x.test", username: "u", password: "p" };
  const catalog = {
    categories: [{ id: "1", name: "France" }],
    channels: [{ streamId: 7, name: "TF1", categoryId: "1", streamIcon: null }],
    updatedAtMillis: 10
  };

  await storage.saveConfig(config);
  await storage.saveCatalog(catalog);

  assert.deepEqual(await storage.loadConfig(), config);
  assert.deepEqual(await storage.loadCatalog(), catalog);
});

test("returns safe defaults for invalid JSON", async () => {
  const local = fakeLocalStorage();
  local.setItem("popcorn.webos.live.config", "{bad");
  local.setItem("popcorn.webos.live.catalog", "{bad");
  const storage = storageModule.createLocalStorageAdapter(local);

  assert.equal(await storage.loadConfig(), null);
  assert.deepEqual(await storage.loadCatalog(), {
    categories: [],
    channels: [],
    updatedAtMillis: 0
  });
});

test("uses memory storage when the localStorage probe throws", async () => {
  const storage = storageModule.createStorage({
    setItem() { throw new Error("disabled"); },
    getItem() { throw new Error("disabled"); },
    removeItem() { throw new Error("disabled"); }
  });
  await storage.saveConfig({ baseUrl: "https://memory.test", username: "u", password: "p" });
  assert.equal((await storage.loadConfig()).baseUrl, "https://memory.test");
});

test("surfaces a later quota failure as a rejected cache write", async () => {
  const local = fakeLocalStorage();
  const storage = storageModule.createLocalStorageAdapter(local);
  local.setItem = () => {
    throw new Error("quota");
  };

  await assert.rejects(
    storage.saveCatalog({ categories: [], channels: [], updatedAtMillis: 1 }),
    /quota/
  );
});
