package com.popcorn.live.ui.player

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.BehindLiveWindowException
import androidx.media3.ui.PlayerView
import com.popcorn.live.R
import com.popcorn.live.ui.components.TvActionButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

data class PlayerContent(
    val key: String,
    val title: String,
    val imageUrl: String?,
    val label: String,
)

/** Kept above individual player sessions so a held zap key stays consumed until release. */
class LiveRemoteInputState {
    var consumedKey by mutableStateOf<Key?>(null)
}

@Composable
@OptIn(UnstableApi::class)
fun PlayerScreen(
    content: PlayerContent,
    urls: PlaybackUrls,
    onBack: () -> Unit,
    liveChannelControls: LiveChannelControls? = null,
    startPositionMillis: Long = 0L,
    onPlaybackProgress: (positionMillis: Long, durationMillis: Long) -> Unit = { _, _ -> },
    onPlaybackEnded: () -> Unit = {},
    episodeControls: EpisodeControls? = null,
    liveRemoteInputState: LiveRemoteInputState? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isLive = liveChannelControls != null
    var errorMessage by remember(content.key) { mutableStateOf<String?>(null) }
    var hasEnded by remember(content.key) { mutableStateOf(false) }
    var playbackState by remember(content.key) { mutableIntStateOf(Player.STATE_IDLE) }
    var isPlaying by remember(content.key) { mutableStateOf(false) }
    var wantsToPlay by remember(content.key) { mutableStateOf(true) }
    var liveControlsVisible by remember(content.key) { mutableStateOf(true) }
    var showTrackSelection by remember(content.key) { mutableStateOf(false) }
    var trackSelection by remember(content.key) { mutableStateOf(PlayerTrackSelectionState()) }
    var interactionVersion by remember { mutableIntStateOf(0) }
    // Consume the matching release as well: opening controls must not also click Pause.
    val remoteInput = liveRemoteInputState ?: remember { LiveRemoteInputState() }
    val liveFocus = remember { FocusRequester() }
    val nativeControlsVisible = remember { mutableStateOf(true) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    var showLoading by remember(content.key) { mutableStateOf(false) }
    val showingEpisodeEnd = hasEnded && episodeControls != null
    val closeTrackSelection: () -> Unit = {
        showTrackSelection = false
        liveControlsVisible = true
        interactionVersion++
    }
    BackHandler { if (showTrackSelection) closeTrackSelection() else onBack() }
    val player = remember(content.key) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context).setRenderersFactory(renderersFactory).build()
    }

    // These callbacks belong to this playback session, including its final disposal write.
    DisposableEffect(player, urls) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_READY) hasEnded = false
                if (state == Player.STATE_ENDED && !hasEnded) {
                    hasEnded = true
                    if (isLive) {
                        errorMessage = "Le direct s’est arrêté. Réessaie pour te reconnecter."
                        liveControlsVisible = true
                    } else {
                        reportPlaybackProgress(player, onPlaybackProgress)
                        onPlaybackEnded()
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                wantsToPlay = playWhenReady
            }

            override fun onTracksChanged(tracks: Tracks) {
                trackSelection = playerTrackSelectionState(tracks, player.trackSelectionParameters)
            }

            override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) {
                trackSelection = playerTrackSelectionState(player.currentTracks, parameters)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.hasCause<BehindLiveWindowException>()) {
                    errorMessage = null
                    player.seekToDefaultPosition()
                    player.prepare()
                    player.playWhenReady = true
                    return
                }
                // Provider URLs include credentials. Only safe, curated messages reach the UI.
                errorMessage = playbackErrorMessage(error.errorCode)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            if (!hasEnded) reportPlaybackProgress(player, onPlaybackProgress)
            player.release()
        }
    }

    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (!hasEnded) reportPlaybackProgress(player, onPlaybackProgress)
                player.pause()
                liveControlsVisible = true
                playerView?.showController()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(content.key, urls.url, startPositionMillis) {
        errorMessage = null
        liveControlsVisible = true
        nativeControlsVisible.value = true
        player.setMediaItem(MediaItem.fromUri(urls.url), startPositionMillis.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = true
    }
    LaunchedEffect(player, content.key) {
        while (isActive) {
            delay(PROGRESS_REPORT_INTERVAL_MILLIS)
            if (!hasEnded) reportPlaybackProgress(player, onPlaybackProgress)
        }
    }
    LaunchedEffect(playbackState, errorMessage) {
        showLoading = false
        if (errorMessage == null && (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_BUFFERING)) {
            delay(LOADING_INDICATOR_DELAY_MILLIS)
            showLoading = true
        }
    }
    LaunchedEffect(errorMessage, showingEpisodeEnd) {
        if (errorMessage != null || showingEpisodeEnd) showTrackSelection = false
    }
    LaunchedEffect(isLive, liveControlsVisible, interactionVersion, isPlaying, errorMessage, showTrackSelection) {
        if (isLive && liveControlsVisible && isPlaying && errorMessage == null && !showTrackSelection) {
            delay(LIVE_CONTROLS_TIMEOUT_MILLIS)
            liveControlsVisible = false
        }
    }
    LaunchedEffect(isLive, liveControlsVisible, errorMessage, showingEpisodeEnd, showTrackSelection) {
        if (errorMessage == null && !showingEpisodeEnd && !showTrackSelection) {
            withFrameNanos { }
            if (isLive && !liveControlsVisible) {
                liveFocus.requestFocus()
            } else if (!isLive) {
                playerView?.requestFocus()
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && remoteInput.consumedKey == event.key) {
                    remoteInput.consumedKey = null
                    return@onPreviewKeyEvent true
                }
                if (event.type == KeyEventType.KeyDown && remoteInput.consumedKey == event.key && event.nativeKeyEvent.repeatCount > 0) {
                    return@onPreviewKeyEvent true
                }
                if (!isLive || errorMessage != null || event.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                interactionVersion++
                val nativeKey = event.nativeKeyEvent
                when (nativeKey.keyCode) {
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (nativeKey.repeatCount == 0) player.playWhenReady = !player.playWhenReady
                        liveControlsVisible = true
                        remoteInput.consumedKey = event.key
                        true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        player.playWhenReady = nativeKey.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY
                        liveControlsVisible = true
                        remoteInput.consumedKey = event.key
                        true
                    }
                    else -> {
                        if (liveControlsVisible || showTrackSelection) return@onPreviewKeyEvent false
                        val previous = event.key == Key.DirectionUp
                        val next = event.key == Key.DirectionDown
                        val wake = previous || next || event.key == Key.DirectionCenter ||
                            event.key == Key.Enter || event.key == Key.NumPadEnter ||
                            event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                        if (wake) {
                            remoteInput.consumedKey = event.key
                            if (nativeKey.repeatCount == 0 && liveChannelControls.canChangeChannel && (previous || next)) {
                                if (previous) liveChannelControls.onPreviousChannel() else liveChannelControls.onNextChannel()
                            } else if (nativeKey.repeatCount == 0) {
                                liveControlsVisible = true
                            }
                        }
                        wake
                    }
                }
            }
            .focusRequester(liveFocus)
            .focusable(enabled = isLive && errorMessage == null && !showTrackSelection),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                (LayoutInflater.from(viewContext).inflate(R.layout.popcorn_player_view, null) as PlayerView).apply {
                    this.player = player
                    setEnableComposeSurfaceSyncWorkaround(true)
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    controllerShowTimeoutMs = 3_500
                    setShowPreviousButton(false)
                    setShowNextButton(false)
                    setShowSubtitleButton(!isLive)
                    syncControllerVisibility(nativeControlsVisible)
                    playerView = this
                    if (!isLive) post { requestFocus() }
                }
            },
            onRelease = { released ->
                released.player = null
                if (playerView === released) playerView = null
            },
            update = { view ->
                val nativeControlsEnabled = !isLive && !showingEpisodeEnd && errorMessage == null && !showTrackSelection
                view.useController = nativeControlsEnabled
                view.isFocusable = nativeControlsEnabled
                view.isFocusableInTouchMode = nativeControlsEnabled
                view.descendantFocusability = if (nativeControlsEnabled) ViewGroup.FOCUS_BEFORE_DESCENDANTS else ViewGroup.FOCUS_BLOCK_DESCENDANTS
                view.importantForAccessibility = if (nativeControlsEnabled) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                view.player = player
                view.syncControllerVisibility(nativeControlsVisible)
            },
        )
        if (showLoading && errorMessage == null && !showingEpisodeEnd) PlaybackLoadingOverlay()
        if (liveChannelControls != null && liveControlsVisible && errorMessage == null && !showTrackSelection) {
            LivePlaybackOverlay(
                content = content,
                controls = liveChannelControls,
                isPlaying = wantsToPlay,
                onTogglePlay = { player.playWhenReady = !player.playWhenReady },
                onBack = onBack,
                onTrackSelection = if (trackSelection.hasAvailableTracks) {
                    { showTrackSelection = true }
                } else null,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (!isLive && nativeControlsVisible.value && errorMessage == null && !showingEpisodeEnd) {
            PlayerTitleOverlay(
                content,
                Modifier.align(Alignment.TopStart).padding(24.dp)
                    .widthIn(max = if (episodeControls?.nextEpisodeLabel != null) 580.dp else 900.dp),
            )
            if (!hasEnded && episodeControls?.nextEpisodeLabel != null) {
                TvActionButton(
                    label = "Suivant · ${episodeControls.nextEpisodeLabel}",
                    onClick = {
                        reportPlaybackProgress(player, onPlaybackProgress)
                        episodeControls.onNextEpisode()
                    },
                    modifier = Modifier.align(Alignment.TopEnd).padding(24.dp).widthIn(max = 330.dp),
                )
            }
        }
        errorMessage?.let { message ->
            PlaybackFailureOverlay(
                message = message,
                onRetry = {
                    errorMessage = null
                    hasEnded = false
                    liveControlsVisible = true
                    if (isLive) player.seekToDefaultPosition()
                    player.prepare()
                    player.playWhenReady = true
                },
                onBack = onBack,
                onNextChannel = liveChannelControls?.takeIf { it.canChangeChannel }?.onNextChannel,
            )
        }
        if (showingEpisodeEnd) EpisodePlaybackEnd(episodeControls, onBack)
        if (showTrackSelection && errorMessage == null && !showingEpisodeEnd) {
            PlayerTrackSelectionPanel(
                state = trackSelection,
                onTrackSelected = { player.selectPlaybackTrack(it) },
                onSubtitlesDisabled = { player.disablePlaybackSubtitles() },
                onBack = closeTrackSelection,
            )
        }
    }
}

@OptIn(UnstableApi::class)
private fun PlayerView.syncControllerVisibility(visible: MutableState<Boolean>) {
    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
        visible.value = visibility == View.VISIBLE
    })
    visible.value = isControllerFullyVisible
}

private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is T) return true
        current = current.cause
    }
    return false
}

private fun reportPlaybackProgress(
    player: Player,
    onPlaybackProgress: (positionMillis: Long, durationMillis: Long) -> Unit,
) {
    onPlaybackProgress(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
}

internal fun playbackErrorMessage(errorCode: Int): String = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
        "Connexion au serveur impossible. Vérifie la connexion Internet, puis réessaie."
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
        "Cette vidéo est momentanément indisponible auprès de ton fournisseur."
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
        "Le format de cette vidéo ne peut pas être lu sur cet appareil."
    else -> "La vidéo ne peut pas être chargée. Tu peux réessayer ou revenir au catalogue."
}

private const val PROGRESS_REPORT_INTERVAL_MILLIS = 5_000L
private const val LIVE_CONTROLS_TIMEOUT_MILLIS = 5_000L
private const val LOADING_INDICATOR_DELAY_MILLIS = 650L
