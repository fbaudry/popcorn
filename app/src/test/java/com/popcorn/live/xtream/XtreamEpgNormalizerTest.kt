package com.popcorn.live.xtream

import java.time.Instant
import java.util.TimeZone
import kotlin.io.encoding.Base64
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamEpgNormalizerTest {
    @Test
    fun unixTimestampsWinOverLocalDatesAndAcceptStringsOrMilliseconds() {
        val response = response(
            """[
              {"id":1,"title":"First programme","start_timestamp":"1792436400","stop_timestamp":1792440000000,"start":"wrong","end":"wrong"},
              {"id":"2","title":"Following programme","start_timestamp":1792440000,"end_timestamp":"1792443600"}
            ]""",
        )

        val programmes = XtreamEpgNormalizer.programmes(response)

        assertEquals(2, programmes.size)
        assertEquals(1_792_436_400_000L, programmes.first().startAtMillis)
        assertEquals(1_792_440_000_000L, programmes.first().endAtMillis)
        assertEquals("1", programmes.first().id)
        assertFalse(XtreamEpgNormalizer.needsServerTimeZone(response))
    }

    @Test
    fun programmeArtworkComesOnlyFromTheEntryWithAnExplicitRemoteBackdrop() {
        val programmes = XtreamEpgNormalizer.programmes(
            response(
                """[
                  {"title":"Matin","start_timestamp":1000,"stop_timestamp":2000,"backdrop_path":["https://example.com/one.jpg"]},
                  {"title":"Midi","start_timestamp":2000,"stop_timestamp":3000,"backdrop_path":"file:///local"},
                  {"title":"Soir","start_timestamp":3000,"stop_timestamp":4000,"icon":"https://example.com/logo.png"}
                ]""",
            ),
        )

        assertEquals(listOf("https://example.com/one.jpg", null, null), programmes.map { it.backdropUrl })
    }

    @Test
    fun base64Utf8HtmlAndUnencodedTextRemainReadable() {
        val encodedTitle = Base64.encode("Émission &amp; découverte".encodeToByteArray())
        val encodedDescription = Base64.encode("<p>Un récit &#233;tonnant.</p><br>La suite.".encodeToByteArray())
        val programmes = XtreamEpgNormalizer.programmes(
            response(
                """[
                 {"title":"$encodedTitle","description":"$encodedDescription","start_timestamp":1000,"stop_timestamp":2000},
                 {"title":"Le rendez-vous du soir","description":"Déjà en clair","start_timestamp":2000,"stop_timestamp":3000},
                 {"title":"////","description":"TWFu","start_timestamp":3000,"stop_timestamp":4000}
                ]""",
            ),
        )

        assertEquals("Émission & découverte", programmes[0].title)
        assertEquals("Un récit étonnant.\nLa suite.", programmes[0].description)
        assertEquals("Le rendez-vous du soir", programmes[1].title)
        assertEquals("Déjà en clair", programmes[1].description)
        assertEquals("////", programmes[2].title)
        assertEquals("Man", programmes[2].description)
    }

    @Test
    fun declaredServerZoneResolvesDatesWithoutUsingDeviceZone() {
        val response = response(
            """[{"title":"Evening","start":"2026-10-19 21:00:00","end":"2026-10-19 22:00:00"}]""",
        )
        val oldDefault = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Honolulu"))
            val programmes = XtreamEpgNormalizer.programmes(response, TimeZone.getTimeZone("Europe/Paris"))

            assertTrue(XtreamEpgNormalizer.needsServerTimeZone(response))
            assertEquals(Instant.parse("2026-10-19T19:00:00Z").toEpochMilli(), programmes.single().startAtMillis)
            assertTrue(XtreamEpgNormalizer.programmes(response).isEmpty())
        } finally {
            TimeZone.setDefault(oldDefault)
        }
    }

    @Test
    fun explicitOffsetsAndUtcDatesNeedNoServerZone() {
        val response = response(
            """[
              {"title":"Offset","start":"2026-10-19T21:00:00+02:00","end":"2026-10-19T22:00:00+0200"},
              {"title":"UTC","start":"2026-10-19T20:00:00.000Z","end":"2026-10-19T21:00:00Z"}
            ]""",
        )
        val programmes = XtreamEpgNormalizer.programmes(response)

        assertFalse(XtreamEpgNormalizer.needsServerTimeZone(response))
        assertEquals(Instant.parse("2026-10-19T19:00:00Z").toEpochMilli(), programmes[0].startAtMillis)
        assertEquals(programmes[0].endAtMillis, programmes[1].startAtMillis)
    }

    @Test
    fun invalidDatesAndDurationsAreSkippedWhileOtherEntriesSurvive() {
        val response = response(
            """[
              null,
              "invalid",
              {"title":"Invalid calendar date","start":"2026-02-30 21:00:00","end":"2026-03-01 22:00:00"},
              {"title":"DST gap","start":"2026-03-29 02:30:00","end":"2026-03-29 04:00:00"},
              {"title":"Zero duration","start_timestamp":1000,"stop_timestamp":1000},
              {"title":"Reversed","start_timestamp":2000,"stop_timestamp":1000},
              {"title":"Overflow","start_timestamp":"99999999999999999","stop_timestamp":"999999999999999999"},
              {"title":null,"description":{},"start_timestamp":1000,"stop_timestamp":2000}
            ]""",
        )

        val programmes = XtreamEpgNormalizer.programmes(response, TimeZone.getTimeZone("Europe/Paris"))

        assertEquals(1, programmes.size)
        assertEquals("Programme sans titre", programmes.single().title)
        assertNull(programmes.single().description)
    }

    @Test
    fun objectListingsAreSortedAndDuplicateTimeSlotsAreRemoved() {
        val programmes = XtreamEpgNormalizer.programmes(
            response(
                """{
                 "later":{"id":"b","title":"Later","start_timestamp":2000,"stop_timestamp":3000},
                 "first":{"id":"a","title":"First","start_timestamp":1000,"stop_timestamp":2000},
                 "duplicate":{"id":"c","title":"Duplicate","start_timestamp":1000,"stop_timestamp":2000}
                }""",
            ),
        )

        assertEquals(listOf("a", "b"), programmes.map { it.id })
        listOf("null", "{}", "[]").forEach { absent ->
            assertTrue(XtreamEpgNormalizer.programmes(response(absent)).isEmpty())
        }
    }

    @Test
    fun unknownTimeZoneIsRejectedRatherThanSilentlyAssumingGmt() {
        assertEquals("Europe/Paris", XtreamEpgNormalizer.serverTimeZone(" Europe/Paris ")?.id)
        assertNull(XtreamEpgNormalizer.serverTimeZone("Europe/Unknown"))
        assertNull(XtreamEpgNormalizer.serverTimeZone(null))
    }

    private fun response(listings: String) = Json.decodeFromString<XtreamEpgResponseDto>(
        """{"epg_listings":$listings}""",
    )
}
