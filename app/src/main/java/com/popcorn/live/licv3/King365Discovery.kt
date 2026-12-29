package com.popcorn.live.licv3

import com.popcorn.live.BuildConfig
import com.popcorn.live.network.awaitDecoded
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

internal fun king365Discovery(
    client: OkHttpClient,
    url: String = BuildConfig.LICV3_URL,
    key: String = BuildConfig.ENCRYPTION_KEY_PHP,
    iv: String = BuildConfig.ENCRYPTION_IV_PHP,
): (suspend () -> List<String>)? {
    val endpoint = url.trim().toHttpUrlOrNull() ?: return null
    if (!endpoint.isHttps || endpoint.username.isNotEmpty() || endpoint.password.isNotEmpty() ||
        endpoint.fragment != null || key.isBlank() || key.toByteArray().size !in listOf(16, 24, 32) ||
        iv.isBlank() || iv.toByteArray().size != 16
    ) return null

    val request = Request.Builder().url(endpoint).build()
    return {
        client.newCall(request).awaitDecoded { response ->
            check(response.code == 200)
            val source = response.body.source()
            check(!source.request(1_048_577L))
            val license = Json.parseToJsonElement(decryptLicV3(source.readUtf8(), key, iv)).jsonObject
            check(license["success"]?.jsonPrimitive?.content == "1")
            val app = license.getValue("app").jsonObject
            val status = app["status"]?.jsonPrimitive?.contentOrNull
            check(status == null || status == "1" || status.equals("Active", ignoreCase = true))

            // Only account portals can receive a login. Movie and series URLs have a different role.
            listOf("portal", "portal2", "portal3", "portal4", "portal5").mapNotNull { name ->
                val address = app[name]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
                val portal = address.toHttpUrlOrNull() ?: return@mapNotNull null
                if (portal.username.isNotEmpty() || portal.password.isNotEmpty() ||
                    portal.query != null || portal.fragment != null
                ) return@mapNotNull null
                portal.toString().trimEnd('/')
            }.distinct()
        }
    }
}
