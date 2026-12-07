package com.popcorn.live.ui.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

internal val LocalMediaCardLoader = staticCompositionLocalOf<(suspend (MediaKind, Int) -> MediaItem?)?> { null }

internal data class MediaCardLoad(
    val item: MediaItem? = null,
    val isLoading: Boolean = false,
)

@Composable
internal fun rememberLoadedMediaCard(kind: MediaKind, id: Int?, catalogRevision: Long?): MediaCardLoad {
    val loadCard = LocalMediaCardLoader.current ?: return MediaCardLoad()
    if (id == null) return MediaCardLoad()

    return key(loadCard, kind, id) {
        produceState(MediaCardLoad(isLoading = true), catalogRevision) {
            value = value.copy(isLoading = true)
            val item = try {
                loadCard(kind, id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            ensureActive()
            value = MediaCardLoad(item?.takeIf { it.kind == kind && it.id == id })
        }.value
    }
}
