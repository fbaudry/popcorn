package com.popcorn.live.catalog

import android.annotation.SuppressLint
import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class CatalogPreparation { Checking, Channels, Movies, Series, Ready, Failed }

/** One import per account. A profile only observes its progress. */
internal class InitialCatalogSync(
    private val live: LiveCatalogRepository,
    private val media: MediaCatalogRepository,
    private val preferences: SharedPreferences,
    private val io: CoroutineDispatcher,
) {
    private val importing = Mutex()
    private val progress = MutableStateFlow(CatalogPreparation.Checking)
    val state = progress.asStateFlow()

    @SuppressLint("UseKtx") // The KTX edit extension discards the result of the synchronous commit.
    suspend fun prepare() = withContext(io) {
        importing.withLock {
            if (progress.value == CatalogPreparation.Ready) return@withLock
            try {
                progress.value = CatalogPreparation.Checking
                // A missing marker can also be an upgrade from a version that predates it.
                // Persist the start before replacing any list, even if old timestamps still exist.
                val complete = !preferences.getBoolean("initialSyncInProgress", false) &&
                    live.hasCatalog() &&
                    media.hasCatalog(MediaKind.Movies) && media.hasCatalog(MediaKind.Series)
                if (!complete) {
                    check(preferences.edit().remove("initialSyncCompletedAt")
                        .putBoolean("initialSyncInProgress", true).commit())
                    progress.value = CatalogPreparation.Channels
                    check(live.refresh() is RefreshResult.Success)
                    progress.value = CatalogPreparation.Movies
                    check(media.refresh(MediaKind.Movies) is RefreshResult.Success)
                    progress.value = CatalogPreparation.Series
                    check(media.refresh(MediaKind.Series) is RefreshResult.Success)
                }
                media.prepareSearch()
                currentCoroutineContext().ensureActive()
                if (!preferences.contains("initialSyncCompletedAt")) {
                    check(preferences.edit().remove("initialSyncInProgress")
                        .putLong("initialSyncCompletedAt", System.currentTimeMillis()).commit())
                }
                progress.value = CatalogPreparation.Ready
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                progress.value = CatalogPreparation.Failed
            }
        }
    }
}
