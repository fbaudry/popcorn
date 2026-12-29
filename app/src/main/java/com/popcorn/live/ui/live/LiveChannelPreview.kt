package com.popcorn.live.ui.live

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.popcorn.live.R
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.ui.player.LiveRemoteInputState
import com.popcorn.live.ui.player.PlaybackUrls
import com.popcorn.live.ui.player.SelectedPlayback
import com.popcorn.live.ui.player.playbackRenderers
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

internal data class LivePreviewRequest(
    val streamId: Int,
    val title: String,
    val source: Rect,
    val destination: Rect,
)

private val PreviewCorner = 32.dp

internal class LivePreviewDecoration(destination: Rect, private val viewport: Rect, fullscreen: Boolean) {
    // The muted Home backdrop already fills the viewport before promotion.
    private val expansionWidth = viewport.width - destination.width
    val showBorder = !fullscreen && expansionWidth > 0f

    fun cornerRadius(frame: Rect): Dp {
        if (expansionWidth <= 0f) return 0.dp
        return PreviewCorner * ((viewport.width - frame.width) / expansionWidth).coerceIn(0f, 1f)
    }
}

internal class LivePreviewPlayback(
    val request: LivePreviewRequest,
    val player: Player,
    private val urls: PlaybackUrls,
    val mode: LivePreviewMode,
) {
    var fullscreenKey by mutableStateOf<String?>(null)
        private set

    fun promote(playback: SelectedPlayback) {
        if (playback.liveChannelId != request.streamId || playback.urls != urls || player.playerError != null ||
            player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED
        ) return

        if (fullscreenKey == null && mode == LivePreviewMode.Muted) {
            player.setAudioAttributes(player.audioAttributes, true)
            player.volume = 1f
        }
        fullscreenKey = playback.content.key
    }
}

@Composable
@OptIn(UnstableApi::class)
internal fun LiveChannelPreview(
    request: LivePreviewRequest,
    urls: PlaybackUrls,
    mode: LivePreviewMode,
    fullscreen: Boolean,
    remoteInput: LiveRemoteInputState,
    onReadyChanged: (LivePreviewPlayback, Boolean) -> Unit,
    onFullscreenReached: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var session by remember(urls, mode) { mutableStateOf<ExoPlayer?>(null) }
    var showVideo by remember(urls, mode) { mutableStateOf(false) }

    LaunchedEffect(urls, mode) {
        if (mode == LivePreviewMode.Off) return@LaunchedEffect
        val withSound = mode == LivePreviewMode.WithSound
        delay(1_000)
        val firstFrame = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val player = ExoPlayer.Builder(context, playbackRenderers(context)).build()
        val preview = LivePreviewPlayback(request, player, urls, mode)
        player.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrame.complete(Unit)
            }

            override fun onPlayerError(error: PlaybackException) {
                stopped.complete(Unit)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) stopped.complete(Unit)
            }
        })
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                withSound,
            )
            player.volume = 0f
            player.setMediaItem(MediaItem.fromUri(urls.url))
            session = player
            player.prepare()
            player.playWhenReady = true
            showVideo = withTimeoutOrNull(12_000) {
                select {
                    firstFrame.onAwait { true }
                    stopped.onAwait { false }
                }
            } == true
            if (showVideo) {
                if (withSound) player.volume = 1f
                onReadyChanged(preview, true)
                stopped.await()
                // Fullscreen owns the retry UI. Keep the same player until that screen closes.
                if (preview.fullscreenKey != null) awaitCancellation()
            }
        } finally {
            onReadyChanged(preview, false)
            showVideo = false
            session = null
            player.release()
        }
    }

    val player = session ?: return
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        val viewport = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val target = when {
            fullscreen -> viewport
            showVideo -> request.destination
            else -> request.source
        }
        val bounds = animateValueAsState(
            targetValue = target,
            typeConverter = Rect.VectorConverter,
            animationSpec = tween(PopcornMotion.PLAYER_OPEN_MILLIS, easing = PopcornMotion.Easing),
            label = "Live video bounds",
            finishedListener = { if (fullscreen && it == viewport) onFullscreenReached() },
        )
        val decoration = LivePreviewDecoration(if (request.title.isEmpty()) viewport else request.destination, viewport, fullscreen)
        // Keep one native surface throughout the transition so the decoder never loses its output.
        Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                    val frame = bounds.value
                    alpha = if (showVideo) 1f else 0f
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = frame.width / size.width.coerceAtLeast(1f)
                    scaleY = frame.height / size.height.coerceAtLeast(1f)
                    translationX = frame.left
                    translationY = frame.top
                    shape = RoundedCornerShape(decoration.cornerRadius(frame))
                    clip = true
                }
                .background(Obsidian)
                .then(
                    if (decoration.showBorder) {
                        Modifier.border(1.dp, OutlineGhost, RoundedCornerShape(PreviewCorner))
                    } else Modifier,
                ),
        ) {
            AndroidView(
                modifier = Modifier.matchParentSize(),
                factory = { viewContext ->
                    val parent = FrameLayout(viewContext)
                    (LayoutInflater.from(viewContext).inflate(R.layout.popcorn_player_view, parent, false) as PlayerView).apply {
                        setEnableComposeSurfaceSyncWorkaround(true)
                        useController = false
                        setKeepContentOnPlayerReset(true)
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        isFocusable = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    }
                },
                update = {
                    it.keepScreenOn = fullscreen
                    if (fullscreen) remoteInput.applySubtitleInsets(it) else it.subtitleView?.setPadding(0, 0, 0, 0)
                    it.player = player
                },
                onRelease = { it.player = null },
            )
        }
        val labelWidth = with(LocalDensity.current) { request.destination.width.toDp() }
        AnimatedVisibility(
            visible = showVideo && !fullscreen && request.title.isNotEmpty(),
            enter = EnterTransition.None,
            exit = fadeOut(tween(PopcornMotion.CONTROLS_MILLIS, easing = PopcornMotion.Easing)),
            modifier = Modifier.width(labelWidth).graphicsLayer {
                val frame = bounds.value
                transformOrigin = TransformOrigin(0f, 1f)
                scaleX = frame.width / size.width.coerceAtLeast(1f)
                scaleY = scaleX.coerceAtMost(1f)
                translationX = frame.left
                translationY = frame.bottom - size.height
            },
        ) {
            Text(
                text = request.title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))),
                        RoundedCornerShape(bottomStart = 13.dp, bottomEnd = 13.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}
