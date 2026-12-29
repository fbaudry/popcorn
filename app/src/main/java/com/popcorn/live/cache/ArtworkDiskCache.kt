package com.popcorn.live.cache

import coil3.disk.DiskCache
import okio.ByteString.Companion.encodeUtf8
import java.io.File
import java.io.IOException

/** Import only requested Coil 2 entries. Never open the old journal for writing. */
internal class ArtworkDiskCache(
    private val cache: DiskCache,
    private val legacy: File,
) : DiskCache by cache {
    override fun openSnapshot(key: String): DiskCache.Snapshot? {
        cache.openSnapshot(key)?.let { return it }
        val name = key.encodeUtf8().sha256().hex()
        val data = legacy.resolve("$name.1")
        if (data.length() == 0L || legacy.resolve("$name.0.tmp").exists() || legacy.resolve("$name.1.tmp").exists()) {
            return null
        }

        // Coil 2 stored successful responses as request time, response time, TLS flag and headers.
        // Coil 3 expects the status code first and no TLS flag. Preserve freshness and validators.
        val metadata = try {
            legacy.resolve("$name.0").readLines()
        } catch (_: IOException) {
            return null
        }
        if (metadata.size < 4 || metadata[0].toLongOrNull() == null || metadata[1].toLongOrNull() == null ||
            metadata[2].toIntOrNull() !in 0..1 || metadata[3].toIntOrNull() != metadata.size - 4 ||
            metadata.drop(4).any { ':' !in it }
        ) return null

        val editor = cache.openEditor(key) ?: return cache.openSnapshot(key)
        try {
            editor.metadata.toFile().bufferedWriter().use { output ->
                output.write("200\n${metadata[0]}\n${metadata[1]}\n${metadata[3]}\n")
                for (header in metadata.drop(4)) {
                    output.write(header.replaceFirst(": ", ":") + "\n")
                }
            }
            editor.data.toFile().outputStream().use { output -> data.inputStream().use { it.copyTo(output) } }
        } catch (_: IOException) {
            editor.abort()
            return null
        }
        return editor.commitAndOpenSnapshot()
    }
}
