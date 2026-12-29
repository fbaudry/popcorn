package com.popcorn.live.xtream

import com.popcorn.live.catalog.LiveProgramme
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.io.encoding.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement

object XtreamEpgNormalizer {
    private val json = Json { ignoreUnknownKeys = true }

    fun programmes(
        response: XtreamEpgResponseDto,
        serverTimeZone: TimeZone? = null,
    ): List<LiveProgramme> = listings(response).mapNotNull { element ->
        val dto = runCatching { json.decodeFromJsonElement<XtreamEpgProgrammeDto>(element) }
            .getOrNull() ?: return@mapNotNull null
        val start = timestamp(dto.startTimestamp) ?: date(dto.start, serverTimeZone)
            ?: return@mapNotNull null
        val end = timestamp(dto.stopTimestamp) ?: timestamp(dto.endTimestamp)
            ?: date(dto.end, serverTimeZone) ?: return@mapNotNull null
        if (end <= start) return@mapNotNull null
        val title = text(dto.title).takeIf(String::isNotBlank) ?: "Programme sans titre"
        LiveProgramme(
            id = dto.id.primitiveText().ifBlank { "$start-$end" },
            title = title,
            description = text(dto.description).takeIf(String::isNotBlank),
            startAtMillis = start,
            endAtMillis = end,
            backdropUrl = XtreamNormalizer.imageUrl(dto.backdropPath),
        )
    }.distinctBy { it.startAtMillis to it.endAtMillis }
        .sortedWith(compareBy<LiveProgramme> { it.startAtMillis }.thenBy { it.endAtMillis })

    fun needsServerTimeZone(response: XtreamEpgResponseDto): Boolean =
        listings(response).any { element ->
            val dto = runCatching { json.decodeFromJsonElement<XtreamEpgProgrammeDto>(element) }
                .getOrNull() ?: return@any false
            (timestamp(dto.startTimestamp) == null && isLocalDate(dto.start)) ||
                (timestamp(dto.stopTimestamp) == null && timestamp(dto.endTimestamp) == null && isLocalDate(dto.end))
        }

    fun serverTimeZone(name: String?): TimeZone? {
        val cleaned = name?.trim()?.takeIf(String::isNotBlank) ?: return null
        // getTimeZone silently returns GMT for unknown names; do not invent a timezone.
        if (cleaned !in availableTimeZones) return null
        return TimeZone.getTimeZone(cleaned)
    }

    private fun listings(response: XtreamEpgResponseDto): List<JsonElement> =
        when (val listings = response.listings) {
            is JsonArray -> listings
            is JsonObject -> if ("start" in listings || "start_timestamp" in listings) {
                listOf(listings)
            } else {
                listings.values.toList()
            }
            else -> emptyList()
        }

    private fun timestamp(element: JsonElement?): Long? {
        val number = element.primitiveText().toDoubleOrNull() ?: return null
        if (!number.isFinite() || number <= 0) return null
        val millis = if (number < 100_000_000_000) number * 1_000 else number
        return millis.takeIf { it <= MAX_TIMESTAMP_MILLIS }?.toLong()
    }

    private fun date(element: JsonElement?, serverTimeZone: TimeZone?): Long? {
        timestamp(element)?.let { return it }
        val value = element.primitiveText()
        if (value.isBlank()) return null
        val hasOffset = offsetSuffix.containsMatchIn(value)
        val timeZone = if (hasOffset) utc else serverTimeZone ?: return null
        val normalized = if (hasOffset) {
            value.replace(Regex("Z$"), "+0000").replace(Regex("([+-]\\d{2}):(\\d{2})$"), "$1$2")
        } else {
            value
        }
        val formats = if (hasOffset) offsetFormats else localFormats
        for (pattern in formats) {
            val formatter = SimpleDateFormat(pattern, Locale.ROOT).apply {
                isLenient = false
                this.timeZone = timeZone
            }
            val position = ParsePosition(0)
            val parsed = formatter.parse(normalized, position)
            if (parsed != null && position.index == normalized.length) {
                return parsed.time.takeIf { it in 1..MAX_TIMESTAMP_MILLIS }
            }
        }
        return null
    }

    private fun isLocalDate(element: JsonElement?): Boolean {
        val value = element.primitiveText()
        return value.isNotBlank() && timestamp(element) == null && !offsetSuffix.containsMatchIn(value)
    }

    private fun text(element: JsonElement?): String {
        val raw = element.primitiveText()
        if (raw.isBlank()) return ""
        val compact = raw.replace(Regex("\\s"), "")
        val decoded = if (compact.length >= 4 && compact.length % 4 != 1 && base64Alphabet.matches(compact)) {
            runCatching {
                Base64.decode(compact.replace('-', '+').replace('_', '/').padEnd((compact.length + 3) / 4 * 4, '='))
                    .decodeToString(throwOnInvalidSequence = true)
                    .takeIf { text -> text.isNotBlank() && text.none { it.isISOControl() && it !in "\n\r\t" } }
            }.getOrNull()
        } else {
            null
        }
        return cleanText(decoded ?: raw)
    }

    private fun cleanText(value: String): String = value
        .replace(Regex("(?i)<br\\s*/?>|</p>"), "\n")
        .replace(Regex("<[^>]*>"), "")
        .replace(entityPattern) { match ->
            val entity = match.groupValues[1]
            when (entity.lowercase(Locale.ROOT)) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos", "#39" -> "'"
                "nbsp" -> " "
                else -> {
                    val codePoint = if (entity.startsWith("#x", ignoreCase = true)) {
                        entity.drop(2).toIntOrNull(16)
                    } else {
                        entity.removePrefix("#").toIntOrNull()
                    }
                    codePoint?.takeIf { Character.isValidCodePoint(it) && it !in 0xD800..0xDFFF }
                        ?.let { String(Character.toChars(it)) } ?: match.value
                }
            }
        }
        .replace(Regex("[\\p{Cntrl}&&[^\\n\\r\\t]]"), "")
        .replace(Regex("[\\t ]+"), " ")
        .replace(Regex("\\n[ \\n]+"), "\n")
        .trim()

    private fun JsonElement?.primitiveText(): String =
        (this as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private val availableTimeZones = TimeZone.getAvailableIDs().toSet()
    private val utc = TimeZone.getTimeZone("UTC")
    private val offsetSuffix = Regex("(?:Z|[+-]\\d{2}:?\\d{2})$")
    private val base64Alphabet = Regex("[A-Za-z0-9+/_-]+={0,2}")
    private val entityPattern = Regex("&(#x[0-9a-fA-F]+|#\\d+|amp|lt|gt|quot|apos|nbsp);", RegexOption.IGNORE_CASE)
    private val localFormats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss.SSS")
    private val offsetFormats = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSZ", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd HH:mm:ssZ")
    private const val MAX_TIMESTAMP_MILLIS = 4_102_444_800_000L
}
