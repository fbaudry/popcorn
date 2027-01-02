import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
require("../js/storage.js");
const service = require("../services/xtream/xtreamService.js");
const client = require("../js/xtream/client.js");

test("returns one normalized live catalog", async () => {
  const api = service.createServiceApi({
    requestJson: async (url) => url.includes("get_live_categories")
      ? [{ category_id: "1", category_name: " France " }]
      : [{ stream_id: 7, name: " TF1 ", category_id: "1" }]
  });

  const result = await api.liveCatalog({
    baseUrl: "https://x.test",
    username: "u",
    password: "p"
  });

  assert.deepEqual(result, {
    ok: true,
    data: {
      categories: [{ id: "1", name: "France" }],
      channels: [{ streamId: 7, name: "TF1", categoryId: "1", streamIcon: null }]
    }
  });
});

test("service errors never expose credentials or provider URLs", async () => {
  const api = service.createServiceApi({
    requestJson: async () => {
      throw new Error("https://x.test/player_api.php?username=user&password=secret");
    }
  });

  const result = await api.liveCatalog({
    baseUrl: "https://x.test",
    username: "user",
    password: "secret"
  });
  const serialized = JSON.stringify(result);

  assert.equal(result.ok, false);
  assert.doesNotMatch(serialized, /secret|username|player_api|https:\/\/x\.test/i);
});

test("client unwraps successful service responses and normalizes failures", async () => {
  const config = { baseUrl: "https://x.test", username: "u", password: "p" };
  const successful = client.createXtreamClient(
    () => config,
    async () => ({ ok: true, data: { categories: [], channels: [] } })
  );
  assert.deepEqual(await successful.liveCatalog(), { categories: [], channels: [] });

  const failing = client.createXtreamClient(
    () => config,
    async () => ({ ok: false, error: { code: "FAILED", message: "safe" } })
  );
  await assert.rejects(failing.liveCatalog(), { code: "FAILED", message: "safe" });
});

test("the login checks Xtream auth and subscription before requesting or accepting a list", async () => {
  const account = { baseUrl: "https://x.test", username: "u", password: "p" };
  let userInfo;
  let channels = [];
  const requests = [];
  const api = service.createServiceApi({ requestJson: async url => {
    const action = new URL(url).searchParams.get("action");
    requests.push(action);
    if (!action) return { user_info: userInfo };
    if (action === "get_live_categories") return [{ category_id: "1", category_name: "TV" }];
    return channels;
  } });
  const connection = client.createXtreamClient(() => account, (payload, method) => api[method](payload.config, payload));
  for (const user of [undefined, { auth: 0 }, { auth: "1", status: "Expired" }]) {
    userInfo = user;
    await assert.rejects(connection.liveCatalog(true));
    assert.deepEqual(requests.splice(0), [null]);
  }
  userInfo = { auth: 1 };
  await assert.rejects(connection.liveCatalog(true));
  assert.deepEqual(requests.splice(0), [null, "get_live_categories", "get_live_streams"]);
  userInfo = { auth: "1", status: " active " };
  channels = [{ stream_id: 33, name: "TV" }];
  assert.equal((await connection.liveCatalog(true)).channels[0].streamId, 33);
  assert.deepEqual(requests.splice(0), [null, "get_live_categories", "get_live_streams"]);
  await connection.liveCatalog();
  assert.deepEqual(requests, ["get_live_categories", "get_live_streams"]);
});
