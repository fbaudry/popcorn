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

test("preserves the existing config and live catalog", async () => {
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

test("readable storage remains available at quota and future formats are left intact", async () => {
  const local = fakeLocalStorage();
  const config = { baseUrl: "https://local.test", username: "demo", password: "fake" };
  const legacy = { categories: [], channels: [{ streamId: 1, name: "TV" }], updatedAtMillis: 200 };
  local.setItem("popcorn.webos.live.config", JSON.stringify(config));
  local.setItem("popcorn.webos.live.catalog", JSON.stringify(legacy));
  const write = local.setItem;
  local.setItem = () => { throw new Error("quota"); };
  const store = storageModule.createStorage(local);
  await assert.rejects(store.saveCatalog({ ...legacy, updatedAtMillis: 300 }), /quota/);
  assert.deepEqual(await store.loadConfig(), config);
  assert.deepEqual(await store.loadCatalog(), legacy);
  local.setItem = write;
  const future = JSON.stringify({ version: 55, data: [12] });
  local.setItem("popcorn.webos.live.catalog", future);
  local.setItem("popcorn.webos.profiles", future);
  await assert.rejects(store.saveCatalog(legacy), /Unknown/);
  assert.throws(() => store.saveProfiles({ version: 1 }), /Unknown/);
  assert.equal(local.getItem("popcorn.webos.live.catalog"), future);
  assert.equal(local.getItem("popcorn.webos.profiles"), future);
});

test("a switch isolates new data, preserves the original account and scopes late writes", async () => {
  const local = fakeLocalStorage();
  const original = { baseUrl: "https://one.test/", username: "a", password: "old" };
  const other = { baseUrl: "https://two.test", username: "a", password: "new" };
  const first = { categories: [], channels: [{ streamId: 11 }], updatedAtMillis: 10 };
  const profile = { version: 1, active: 0, profiles: [{ name: "Sam" }] };
  local.setItem("popcorn.webos.live.config", JSON.stringify(original));
  local.setItem("popcorn.webos.live.catalog", JSON.stringify(first));
  local.setItem("popcorn.webos.profiles", JSON.stringify(profile));

  const a = storageModule.createStorage(local);
  const b = await a.saveConfig(other);
  assert.notEqual(b.suffix, a.suffix);
  assert.equal(b.loadProfiles(), null);
  assert.deepEqual((await b.loadCatalog()).channels, []);
  b.saveProfiles({ version: 1, profiles: [{ name: "Jo" }] });
  await a.saveCatalog({ ...first, updatedAtMillis: 77 });
  const reboot = storageModule.createStorage(local);
  assert.equal(reboot.suffix, b.suffix);
  assert.equal(reboot.loadProfiles().profiles[0].name, "Jo");
  assert.deepEqual(await reboot.loadConfig(), other);
  const c = await reboot.saveConfig({ ...other, username: "b" });
  assert.equal(c.loadProfiles(), null);
  const back = await c.saveConfig({ ...original, baseUrl: "https://one.test", password: "changed" });
  assert.deepEqual(back.loadProfiles(), profile);
  assert.deepEqual(await back.loadCatalog(), { ...first, updatedAtMillis: 77 });
  assert.equal((await back.saveConfig(other)).loadProfiles().profiles[0].name, "Jo");
});

test("an interrupted account change still opens the previous profile and configuration", async () => {
  const local = fakeLocalStorage();
  const store = storageModule.createStorage(local);
  const old = { baseUrl: "https://one.test", username: "a", password: "secret" };
  await store.saveConfig(old);
  store.saveProfiles({ version: 1, profiles: [{ name: "Alex" }] });
  const setItem = local.setItem;
  local.setItem = (key, value) => {
    if (key === "popcorn.webos.live.config") throw new Error("quota");
    setItem(key, value);
  };
  await assert.rejects(store.saveConfig({ ...old, username: "b" }), /quota/);
  const reboot = storageModule.createStorage(local);
  assert.deepEqual(await reboot.loadConfig(), old);
  assert.equal(reboot.loadProfiles().profiles[0].name, "Alex");
});

test("webOS cache reopens compatible lists and checks all blocks of a versioned catalog", async () => {
  const { gzipSync } = await import("node:zlib");
  const old = {
    categories: [{ id: "1", name: "Cinéma" }], updatedAtMillis: 123,
    items: [{ id: 1, name: "Le cinéma" }, { id: 2, name: "En tournée" }]
  };
  const record = {
    version: 1, count: old.items.length, categories: old.categories, updatedAtMillis: old.updatedAtMillis,
    blocks: old.items.map(item => gzipSync(JSON.stringify([item])).toString("base64"))
  };
  assert.deepEqual(await storageModule.decodeCatalog("movies", old), old);
  assert.deepEqual(await storageModule.decodeCatalog("movies", record), old);
  await assert.rejects(storageModule.decodeCatalog("movies", { ...record, version: 2 }), /Unknown/);
  await assert.rejects(storageModule.decodeCatalog("movies", { ...record, blocks: record.blocks.slice(1) }), /Incomplete/);
  await assert.rejects(storageModule.decodeCatalog("movies", { ...record, blocks: ["xxxx"] }));
});

test("cache replacement keeps old data after a quota abort, refuses future formats and retries in the same slot", async () => {
  const { gzipSync } = await import("node:zlib");
  const old = { channels: [{ streamId: 1, name: "TV" }], categories: [], updatedAtMillis: 123 };
  const next = { channels: [{ streamId: 2, name: "TV 2" }], categories: [], updatedAtMillis: 456 };
  const block = gzipSync(JSON.stringify(next.channels)).toString("base64");
  const records = { tv: old, "tv.1": old, "tv.2": { version: 99 } };
  let quota = true;
  const database = { open() {
    const request = { result: { transaction() {
      const tx = {
        abort() { tx.onabort(); },
        objectStore() {
          return {
            get(key) {
              const req = { result: records[key] };
              queueMicrotask(() => req.onsuccess());
              return req;
            },
            put(value, key) {
              if (quota) { tx.error = new Error("QuotaExceededError"); tx.abort(); return; }
              records[key] = value;
              tx.oncomplete();
            }
          };
        }
      };
      return tx;
    } } };
    queueMicrotask(() => request.onsuccess());
    return request;
  } };
  const cache = storageModule.createMediaCache(database, ".1");
  await assert.rejects(cache.save("tv", { ...next, blocks: [block] }), /Quota/);
  assert.deepEqual(await cache.load("tv"), old);
  quota = false;
  await cache.save("tv", { ...next, blocks: [block] });
  assert.deepEqual(records["tv.1"], { version: 1, count: 1, categories: [], updatedAtMillis: 456, blocks: [block] });
  assert.deepEqual(await cache.load("tv"), next);
  assert.deepEqual(records.tv, old);
  const future = storageModule.createMediaCache(database, ".2");
  await assert.rejects(future.save("tv", { ...next, blocks: [block] }));
  assert.deepEqual(records["tv.2"], { version: 99 });
});

test("the LG service keeps compressed catalogs private per account when IndexedDB is full", async t => {
  const { mkdtemp, readdir, readFile, rm, writeFile } = await import("node:fs/promises");
  const { join } = await import("node:path");
  const { tmpdir } = await import("node:os");
  const { gzipSync } = await import("node:zlib");
  const directory = await mkdtemp(join(tmpdir(), "popcorn-storage-"));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const service = require("../services/xtream/xtreamService.js");
  const { createXtreamClient } = require("../js/xtream/client.js");
  const handlers = {};
  const caller = "com.popcorn.live.webos";
  let sender = caller;
  service.register(class { register(name, handler) { handlers[name] = handler; } }, directory);
  const account = { baseUrl: "http://catalog.test/", username: "bob", password: "private" };
  const session = config => createXtreamClient(() => config, (payload, method) =>
    new Promise(resolve => handlers[method]({ payload, sender, respond: resolve }))
  );
  const local = session(account);
  const items = [{ name: "Premier titre", id: 1 }, { name: "Dernier titre", id: 2 }];
  const categories = [{ id: "1", name: "Films" }];
  const record = {
    version: 1, categories, updatedAtMillis: 123, count: 2,
    blocks: items.map(item => gzipSync(JSON.stringify([item])).toString("base64"))
  };
  const legacy = { categories: [], items: [{ name: "Ancien titre" }], updatedAtMillis: 5 };
  const database = { open() {
    const request = { result: { transaction() {
      const tx = {
        objectStore() {
          return {
            get() {
              const req = { result: legacy };
              queueMicrotask(() => req.onsuccess());
              return req;
            },
            put() { tx.error = new Error("QuotaExceededError"); tx.onabort(); }
          };
        }
      };
      return tx;
    } } };
    queueMicrotask(() => request.onsuccess());
    return request;
  } };
  const cache = storageModule.createMediaCache(database, ".1", local);
  assert.deepEqual(await cache.load("movies"), legacy);
  await cache.save("movies", { items, categories, updatedAtMillis: 123, blocks: record.blocks });
  assert.deepEqual(await local.readCatalog("movies"), record);
  const [file] = await readdir(directory);
  assert.doesNotMatch(file + await readFile(join(directory, file), "utf8"), /catalog\.test|bob|private/);
  const reopened = session({ ...account, baseUrl: "http://catalog.test", password: "new" });
  assert.deepEqual(await storageModule.createMediaCache(database, ".1", reopened).load("movies"),
    { items, categories, updatedAtMillis: 123 });
  assert.equal(await session({ ...account, username: "Bob" }).readCatalog("movies"), null);
  assert.equal(await local.readCatalog("series"), null);
  await assert.rejects(local.writeCatalog("../movies", record));
  await assert.rejects(local.writeCatalog("movies", { ...record, blocks: [] }));
  sender = caller + ".other";
  await assert.rejects(local.readCatalog("movies"));
  await assert.rejects(local.writeCatalog("movies", record));
  sender = caller;
  assert.deepEqual(await local.readCatalog("movies"), record);
  const rename = t.mock.method(require("node:fs"), "rename", (_source, _destination, callback) => {
    callback(Object.assign(new Error("No space"), { code: "ENOSPC" }));
  });
  await assert.rejects(cache.save("movies", { items, categories, updatedAtMillis: 456, blocks: record.blocks }), /Quota/);
  rename.mock.restore();
  assert.deepEqual(await readdir(directory), [file]);
  assert.deepEqual(await local.readCatalog("movies"), record);
  legacy.updatedAtMillis = 789;
  assert.deepEqual(await cache.load("movies"), legacy);
  await writeFile(join(directory, file), '{"version":3}');
  await assert.rejects(local.writeCatalog("movies", record));
  assert.equal(await readFile(join(directory, file), "utf8"), '{"version":3}');
  assert.deepEqual(await cache.load("movies"), legacy);
});
