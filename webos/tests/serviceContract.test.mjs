import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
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
