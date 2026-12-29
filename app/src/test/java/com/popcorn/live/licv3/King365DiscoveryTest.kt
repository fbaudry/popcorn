package com.popcorn.live.licv3

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class King365DiscoveryTest {
    private val endpoint = "https://provider.test/config?version=3"
    private val key = "k".repeat(32)
    private val iv = "i".repeat(16)

    @Test
    fun missingOrUnsafeConfigurationDisablesDiscovery() {
        val client = OkHttpClient()
        assertNull(king365Discovery(client, "", key, iv))
        assertNull(king365Discovery(client, "http://provider.test", key, iv))
        assertNull(king365Discovery(client, "https://user:pass@provider.test", key, iv))
        assertNull(king365Discovery(client, endpoint, "", iv))
        assertNull(king365Discovery(client, endpoint, key, "short"))
    }

    @Test
    fun onlyDistinctAccountPortalsInProviderOrderReceiveTheLogin() = runTest {
        val calls = mutableListOf<String>()
        val client = providerClient { request ->
            calls += request
            encrypted(
                """{"success":"1","which":"2","app":{
                    "portal":"http://One.test:80/root/", "portal2":"http://one.test/root",
                    "portal3":"", "portal4":"https://two.test", "portal5":"http://three.test:8080/",
                    "portal_vod":"https://movies.test", "portal_series":"https://series.test"
                }}""",
            )
        }
        val discover = requireNotNull(king365Discovery(client, endpoint, key, iv))
        assertEquals(listOf("http://one.test/root", "https://two.test", "http://three.test:8080"), discover())
        assertEquals(listOf("GET https://provider.test/config?version=3"), calls)
    }

    @Test
    fun rejectsNonHttpSchemesAndMalformedAccountUrls() = runTest {
        val client = providerClient {
            encrypted(
                """{"success":1,"app":{"status":"Active",
                    "portal":"ftp://other.test", "portal2":"http://user:pass@other.test",
                    "portal3":"http://other.test/?token=bad", "portal4":"not a URL", "portal5":"https://other.test/#bad"
                }}""",
            )
        }
        val discover = requireNotNull(king365Discovery(client, endpoint, key, iv))
        assertTrue(discover().isEmpty())
    }

    @Test
    fun unknownLicenseOrStatusNeverReturnsAPortal() = runTest {
        val responses = listOf(
            "invalid",
            encrypted("""{"app":{"portal":"https://one.test"}}"""),
            encrypted("""{"success":"0","app":{"portal":"https://one.test"}}"""),
            encrypted("""{"success":"unknown","app":{"portal":"https://one.test"}}"""),
            encrypted("""{"success":"1","app":{"status":"Disabled","portal":"https://one.test"}}"""),
        )
        for (response in responses) {
            val discover = requireNotNull(king365Discovery(providerClient { response }, endpoint, key, iv))
            assertTrue(runCatching { discover() }.isFailure)
        }
    }

    private fun providerClient(body: (String) -> String) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body("${request.method} ${request.url}").toResponseBody())
                .build()
        }
        .build()

    private fun encrypted(json: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"), IvParameterSpec(iv.toByteArray()))
        return cipher.doFinal(json.toByteArray()).toHexString()
    }
}
