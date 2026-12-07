package com.popcorn.live.xtream

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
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
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url(urlFactory.accountInfoUrl()).get().build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        Result.success(response.use { decodeJson<XtreamAccountResponseDto>(it) })
                    } catch (failure: Exception) {
                        Result.failure(failure)
                    }
                    continuation.resumeWith(result)
                }
            })
        }

    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> =
        getJson(urlFactory.liveCategoriesUrl())

    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> =
        getJson(urlFactory.liveStreamsUrl(categoryId))

    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> =
        getJson(urlFactory.vodCategoriesUrl())

    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> =
        getJson(urlFactory.vodStreamsUrl(categoryId))

    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto =
        getJson(urlFactory.vodInfoUrl(vodId))

    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> =
        getJson(urlFactory.seriesCategoriesUrl())

    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> =
        getJson(urlFactory.seriesUrl(categoryId))

    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto =
        getJson(urlFactory.seriesInfoUrl(seriesId))

    override suspend fun shortEpg(streamId: Int, limit: Int): XtreamEpgResponseDto =
        getJson(urlFactory.shortEpgUrl(streamId, limit))

    override suspend fun epg(streamId: Int): XtreamEpgResponseDto =
        getJson(urlFactory.epgUrl(streamId))

    private suspend inline fun <reified T> getJson(url: String): T = withContext(ioDispatcher) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { decodeJson<T>(it) }
    }

    private inline fun <reified T> decodeJson(response: Response): T {
        if (!response.isSuccessful) {
            throw XtreamHttpException(response.code)
        }
        return json.decodeFromString(response.body.string())
    }
}
