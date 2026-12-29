package com.popcorn.live.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.popcorn.live.BuildConfig
import com.popcorn.live.di.XtreamServices
import com.popcorn.live.sports.sportsInstant
import com.popcorn.live.ui.live.LiveViewModel
import com.popcorn.live.ui.media.MovieDetailsViewModel
import com.popcorn.live.ui.media.MoviesViewModel
import com.popcorn.live.ui.media.SeriesViewModel
import com.popcorn.live.ui.onboarding.PremiereSession
import com.popcorn.live.ui.player.PlaybackViewModel
import com.popcorn.live.user.LibraryOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class CatalogSessionViewModel : ViewModel() {
    private val current = MutableStateFlow<CatalogViewModels?>(null)
    val catalog = current.asStateFlow()
    private val switching = Mutex()

    suspend fun activate(services: XtreamServices, owner: LibraryOwner?) = switching.withLock {
        val previous = current.value
        if (previous?.services === services && previous.owner == owner) return@withLock
        current.value = null
        if (previous != null) {
            withContext(NonCancellable) { previous.close() }
        }
        if (owner != null) current.value = CatalogViewModels(services, owner)
    }

    override fun onCleared() {
        current.value?.store?.clear()
    }
}

internal class CatalogViewModels(val services: XtreamServices, val owner: LibraryOwner) {
    val premiere = PremiereSession(services.profilePreferences.premiere(services.accountKey, owner)) { value ->
        services.profilePreferences.savePremiere(services.accountKey, owner, value)
    }
    val navigation = TvNavigation()
    val store = ViewModelStore()
    val library = services.library(owner)
    private val categoryChoice = MutableStateFlow(services.profilePreferences.usesPopcornCategories(services.accountKey, owner))
    val popcornCategories = categoryChoice.asStateFlow()

    fun setPopcornCategories(enabled: Boolean) {
        services.profilePreferences.setPopcornCategories(services.accountKey, owner, enabled)
        categoryChoice.value = enabled
    }

    private val sportsPreviewAt = sportsInstant(BuildConfig.SPORTS_PREVIEW_AT)
    private val moviesOpened = CompletableDeferred<Unit>()
    private val seriesOpened = CompletableDeferred<Unit>()
    private val provider = ViewModelProvider.create(
        store = store,
        factory = viewModelFactory {
            initializer {
                LiveViewModel(
                    repository = services.liveCatalogRepository,
                    userLibraryRepository = library,
                    programmeRepository = services.liveProgrammeRepository,
                    sportsRepository = services.sportsRepository,
                    popcornCategories = popcornCategories,
                    sportsClock = {
                        sportsPreviewAt ?: System.currentTimeMillis()
                    },
                )
            }
            initializer { MoviesViewModel(services.mediaCatalogRepository, library, firstOpen = moviesOpened) }
            initializer { MovieDetailsViewModel(services.mediaCatalogRepository) }
            initializer { SeriesViewModel(services.mediaCatalogRepository, library, firstOpen = seriesOpened) }
            initializer {
                PlaybackViewModel(
                    services.xtreamUrlFactory,
                    library,
                    mediaCatalogRepository = services.mediaCatalogRepository,
                )
            }
        },
    )

    val live get() = provider[LiveViewModel::class]

    fun prepareMediaPreviews() {
        provider[MoviesViewModel::class]
        provider[SeriesViewModel::class]
    }

    val movies get() = provider[MoviesViewModel::class].also { moviesOpened.complete(Unit) }
    val movieDetails get() = provider[MovieDetailsViewModel::class]
    val series get() = provider[SeriesViewModel::class].also { seriesOpened.complete(Unit) }
    private val playbackProvider = lazy { provider[PlaybackViewModel::class] }
    val playback get() = playbackProvider.value

    suspend fun close() {
        if (playbackProvider.isInitialized()) playback.retire()
        store.clear()
    }
}
