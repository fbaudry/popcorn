package com.popcorn.live.xtream

import com.popcorn.live.network.awaitDecoded
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

internal class XtreamHttpException(val code: Int) : IOException("Xtream request failed with HTTP $code")

interface XtreamApi {
    suspend fun account(): XtreamAccountResponseDto
    suspend fun liveCategories(): List<XtreamLiveCategoryDto>
    suspend fun liveStreams(categoryId: String? = null): List<XtreamLiveStreamDto>
    suspend fun vodCategories(): List<XtreamMediaCategoryDto>
    suspend fun vodStreams(categoryId: String? = null): List<XtreamVodStreamDto>
    suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto
    suspend fun seriesCategories(): List<XtreamMediaCategoryDto>
    suspend fun series(categoryId: String? = null): List<XtreamSeriesDto>
    suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto
    suspend fun shortEpg(streamId: Int, limit: Int = 12): XtreamEpgResponseDto = XtreamEpgResponseDto()
    suspend fun epg(streamId: Int): XtreamEpgResponseDto = XtreamEpgResponseDto()
}

class OkHttpXtreamApi(
    private val urlFactory: XtreamUrlFactory,
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : XtreamApi {
    override suspend fun account(): XtreamAccountResponseDto =
        getJson(urlFactory.accountInfoUrl())

    internal suspend fun accountForConnectionCheck(): XtreamAccountResponseDto =
        getCancellableJson(urlFactory.accountInfoUrl())

    private suspend inline fun <reified T> getCancellableJson(url: String): T {
        val request = Request.Builder().url(url).get().build()
        return client.newCall(request).awaitDecoded { decodeJson<T>(it) }
    }

    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> =
        getJson(urlFactory.liveCategoriesUrl())

    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> =
        getJson(urlFactory.liveStreamsUrl(categoryId), streamCatalog = true)

    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> =
        getJson(urlFactory.vodCategoriesUrl())

    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> =
        getJson(urlFactory.vodStreamsUrl(categoryId), streamCatalog = true)

    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto =
        getCancellableJson(urlFactory.vodInfoUrl(vodId))

    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> =
        getJson(urlFactory.seriesCategoriesUrl())

    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> =
        getJson(urlFactory.seriesUrl(categoryId), streamCatalog = true)

    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto =
        getCancellableJson(urlFactory.seriesInfoUrl(seriesId))

    override suspend fun shortEpg(streamId: Int, limit: Int): XtreamEpgResponseDto =
        getJson(urlFactory.shortEpgUrl(streamId, limit))

    override suspend fun epg(streamId: Int): XtreamEpgResponseDto =
        getJson(urlFactory.epgUrl(streamId))

    private suspend inline fun <reified T> getJson(url: String, streamCatalog: Boolean = false): T = withContext(ioDispatcher) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { decodeJson<T>(it, streamCatalog) }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private inline fun <reified T> decodeJson(response: Response, streamCatalog: Boolean = false): T {
        if (!response.isSuccessful) {
            throw XtreamHttpException(response.code)
        }
        val body = response.body
        if (streamCatalog && (body.contentType()?.charset() ?: Charsets.UTF_8) == Charsets.UTF_8) {
            val source = body.source()
            // OkHttp handles byte order marks and non-UTF-8 providers on the string path.
            if (source.request(1) && source.buffer[0] >= 0) return json.decodeFromStream(body.byteStream())
        }
        return json.decodeFromString(body.string())
    }
}
