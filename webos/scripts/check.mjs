import fs from "node:fs";
import path from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const scripts = [
  "js/state.js",
  "js/storage.js",
  "js/focus.js",
  "js/xtream/urlFactory.js",
  "js/xtream/normalizer.js",
  "js/xtream/client.js",
  "js/screens/configScreen.js",
  "js/screens/liveScreen.js",
  "js/screens/playerScreen.js",
  "js/app.js"
];
const required = [
  "appinfo.json",
  "package.json",
  "index.html",
  "css/app.css",
  "assets/icon.png",
  "assets/largeicon.png",
  "assets/popcorn-icon.svg",
  "assets/popcorn-logo.svg",
  "services/xtream/package.json",
  "services/xtream/services.json",
  "services/xtream/xtreamService.js",
  "services/xtream/lib/urlFactory.js",
  "services/xtream/lib/normalizer.js",
  "scripts/package.sh",
  "scripts/install-lg-tv.sh"
].concat(scripts);

function absolute(file) {
  return path.join(root, file);
}

function json(file) {
  return JSON.parse(fs.readFileSync(absolute(file), "utf8"));
}

function walk(directory) {
  return fs.readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const target = path.join(directory, entry.name);
    return entry.isDirectory() ? walk(target) : [target];
  });
}

for (const file of required) {
  if (!fs.existsSync(absolute(file))) throw new Error(`Missing webOS file: ${file}`);
}

const appInfo = json("appinfo.json");
const packageInfo = json("package.json");
const servicePackage = json("services/xtream/package.json");
const serviceInfo = json("services/xtream/services.json");

if (appInfo.id !== "com.popcorn.live.webos" || appInfo.version !== "0.2.0") {
  throw new Error("Unexpected webOS app identity or version");
}
if (packageInfo.version !== "0.2.0" || servicePackage.version !== "0.2.0") {
  throw new Error("webOS package versions must match appinfo.json");
}
if (appInfo.resolution !== "1920x1080") throw new Error("Resolution must be 1920x1080");
if (appInfo.icon !== "assets/icon.png" || appInfo.largeIcon !== "assets/largeicon.png") {
  throw new Error("appinfo.json must reference packaged PNG icons");
}
for (const permission of ["internet", "luna-service2"]) {
  if (!appInfo.requiredPermissions.includes(permission)) {
    throw new Error(`Missing webOS permission: ${permission}`);
  }
}

const html = fs.readFileSync(absolute("index.html"), "utf8");
const htmlScripts = Array.from(html.matchAll(/src=["']([^"']+\.js)["']/g), (match) => match[1]);
if (JSON.stringify(htmlScripts) !== JSON.stringify(scripts)) {
  throw new Error("index.html script order does not match the reset contract");
}

const packageScript = fs.readFileSync(absolute("scripts/package.sh"), "utf8");
const packageCommand = packageScript
  .split(/\r?\n/)
  .find((line) => line.trimStart().startsWith("ares-package "));
for (const excluded of ["assets/generated", "tests", "scripts"]) {
  if (!packageCommand || !packageCommand.includes(`-e "${excluded}"`)) {
    throw new Error(`WebOS package must exclude ${excluded}`);
  }
}

const commands = serviceInfo.services.flatMap((service) => service.commands || []);
if (
  commands.length !== 1 ||
  commands[0].name !== "liveCatalog" ||
  commands[0].public !== true
) {
  throw new Error("Xtream service must expose only public liveCatalog");
}

for (const name of ["urlFactory.js", "normalizer.js"]) {
  const ui = fs.readFileSync(absolute(`js/xtream/${name}`), "utf8");
  const service = fs.readFileSync(absolute(`services/xtream/lib/${name}`), "utf8");
  if (ui !== service) throw new Error(`${name} service copy is out of sync`);
}

const javascript = [
  ...walk(absolute("js")),
  ...walk(absolute("services"))
].filter((file) => file.endsWith(".js"));
for (const file of javascript) {
  const result = spawnSync(process.execPath, ["--check", file], { encoding: "utf8" });
  if (result.status !== 0) throw new Error(result.stderr || `Syntax failure: ${file}`);
}

if (process.platform !== "win32") {
  for (const file of ["scripts/package.sh", "scripts/install-lg-tv.sh"]) {
    if ((fs.statSync(absolute(file)).mode & 0o111) === 0) {
      throw new Error(`Script is not executable: ${file}`);
    }
  }
}

console.log("webOS live TV project check passed");
