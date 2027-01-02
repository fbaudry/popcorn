var crypto = require("crypto");
var fs = require("fs");

// LG reserves /media/internal for service data. Never use a provider value as a path.
var CACHE_DIR = "/media/internal/com.popcorn.live.webos.xtream";

function read(file) {
  return new Promise(function (resolve, reject) {
    fs.readFile(file, "utf8", function (error, text) {
      if (error && error.code === "ENOENT") return resolve(null);
      if (error) return reject(error);
      try { resolve(JSON.parse(text)); } catch (invalid) { reject(invalid); }
    });
  });
}

function replace(directory, file, record) {
  if (!record || record.version !== 1 || !Array.isArray(record.categories) ||
      !(record.updatedAtMillis > 0) || !(record.count > 0) || !Array.isArray(record.blocks) ||
      !record.blocks.length || record.blocks.some(function (block) { return !block || typeof block !== "string"; })) {
    return Promise.reject(new Error("Incomplete catalog"));
  }
  var text = JSON.stringify({
    version: 1, categories: record.categories, updatedAtMillis: record.updatedAtMillis,
    count: record.count, blocks: record.blocks
  });
  var temporary = file + "." + crypto.randomBytes(8).toString("hex") + ".tmp";
  return new Promise(function (resolve, reject) {
    fs.mkdir(directory, 448, function (error) { // 0700 on the service's Node 0.12 runtime.
      if (error && error.code !== "EEXIST") return reject(error);
      fs.writeFile(temporary, text, { mode: 384, flag: "wx" }, function (failure) { // 0600
        function clean(reason) { fs.unlink(temporary, function () { reject(reason); }); }
        if (failure) return failure.code === "EEXIST" ? reject(failure) : clean(failure);
        fs.rename(temporary, file, function (renameError) {
          if (renameError) return clean(renameError);
          resolve(true);
        });
      });
    });
  });
}

module.exports = function (config, payload, directory) {
  directory = directory || CACHE_DIR;
  if (["tv", "movies", "series"].indexOf(payload.kind) === -1) throw new Error("Invalid catalog");
  var account = crypto.createHash("sha256").update(JSON.stringify([config.baseUrl, config.username]), "utf8").digest("hex");
  var file = directory + "/" + account + "-" + payload.kind + ".json";
  return read(file).then(function (old) {
    if (old && old.version !== 1) throw new Error("Unknown catalog");
    if (payload.operation === "read") return old;
    if (payload.operation !== "write") throw new Error("Invalid operation");
    if (old && payload.record && old.updatedAtMillis > payload.record.updatedAtMillis) throw new Error("Outdated catalog");
    return replace(directory, file, payload.record);
  });
};
