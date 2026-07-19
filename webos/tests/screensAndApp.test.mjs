import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
require("../js/xtream/urlFactory.js");
const configScreen = require("../js/screens/configScreen.js");
const appModule = require("../js/app.js");

test("validates and normalizes configuration without exposing the password", () => {
  assert.deepEqual(configScreen.validateConfig({
    baseUrl: " https://x.test/// ",
    username: " user ",
    password: " secret "
  }), {
    ok: true,
    config: {
      baseUrl: "https://x.test",
      username: "user",
      password: " secret "
    }
  });
  assert.deepEqual(configScreen.validateConfig({
    baseUrl: "",
    username: "",
    password: ""
  }), {
    ok: false,
    message: "Tous les champs sont obligatoires."
  });
});

test("boots to config without credentials and live with credentials", async () => {
  const routes = [];
  const appWithoutConfig = appModule.createApp({
    storage: { loadConfig: async () => null },
    showConfig: () => routes.push("config"),
    showLive: () => routes.push("live")
  });
  await appWithoutConfig.start();

  const appWithConfig = appModule.createApp({
    storage: {
      loadConfig: async () => ({
        baseUrl: "https://x.test",
        username: "u",
        password: "p"
      })
    },
    showConfig: () => routes.push("config"),
    showLive: () => routes.push("live")
  });
  await appWithConfig.start();

  assert.deepEqual(routes, ["config", "live"]);
});
