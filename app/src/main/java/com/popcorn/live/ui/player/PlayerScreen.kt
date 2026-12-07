package com.popcorn.live.ui.player

import android.os.SystemClock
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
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
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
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
    internal var panel by mutableStateOf(LivePlayerPanel.Hidden)
    internal var controlsFocus = LiveControlsFocus.Play
}

internal enum class LivePlayerPanel { Hidden, Controls, Zapper }

@Composable
@OptIn(UnstableApi::class)
fun PlayerScreen(
    content: PlayerContent,
    urls: PlaybackUrls,
    onBack: () -> Unit,
    liveChannelControls: LiveChannelControls? = null,
    startPositionMillis: Long = 0L,
    onPlaybackProgress: (positionMillis: Long, durationMillis: Long) -> Unit = { _, _ -> },
    onFinalPlaybackProgress: (positionMillis: Long, durationMillis: Long) -> Unit = onPlaybackProgress,
    onFirstFrameRendered: () -> Unit = {},
    onPlaybackEnded: () -> Unit = {},
    episodeControls: EpisodeControls? = null,
    liveRemoteInputState: LiveRemoteInputState? = null,
    playingPreview: Player? = null,
    allowLiveControls: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val isLive = liveChannelControls != null
    val player = playingPreview ?: remember(content.key) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context).setRenderersFactory(renderersFactory).build()
    }
    var errorMessage by remember(content.key) {
        mutableStateOf(
            player.playerError?.let { playbackErrorMessage(it.errorCode) }
                ?: LIVE_STOPPED_MESSAGE.takeIf { isLive && player.playbackState == Player.STATE_ENDED },
        )
    }
    var hasEnded by remember(content.key) { mutableStateOf(false) }
    var playbackState by remember(content.key) { mutableIntStateOf(player.playbackState) }
    var isPlaying by remember(content.key) { mutableStateOf(player.isPlaying) }
    var wantsToPlay by remember(content.key) { mutableStateOf(playingPreview?.playWhenReady ?: true) }
    var showTrackSelection by remember(content.key) { mutableStateOf(false) }
    var trackSelection by remember(content.key) {
        mutableStateOf(playerTrackSelectionState(player.currentTracks, player.trackSelectionParameters))
    }
    var interactionVersion by remember { mutableIntStateOf(0) }
    // Consume the matching release as well: opening controls must not also click Pause.
    val remoteInput = liveRemoteInputState ?: remember { LiveRemoteInputState() }
    val liveControlsVisible = remoteInput.panel == LivePlayerPanel.Controls
    val liveFocus = remember { FocusRequester() }
    val livePlayFocus = remember { FocusRequester() }
    val catalogueFocus = remember { FocusRequester() }
    var catalogueFocused by remember { mutableStateOf(false) }
    val nativeControlsVisible = remember { mutableStateOf(true) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    var showLoading by remember(content.key) { mutableStateOf(false) }
    val showingEpisodeEnd = hasEnded && episodeControls != null
    val closeTrackSelection: () -> Unit = {
        showTrackSelection = false
        remoteInput.controlsFocus = LiveControlsFocus.Play
        remoteInput.panel = LivePlayerPanel.Controls
        interactionVersion++
    }
    val handleBack: () -> Unit = {
        if (!isLive && showTrackSelection) closeTrackSelection() else onBack()
    }
    BackHandler(onBack = handleBack)

    // These callbacks belong to this playback session, including its final disposal write.
    DisposableEffect(player, urls) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() = onFirstFrameRendered()

            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_READY) hasEnded = false
                if (state == Player.STATE_ENDED && !hasEnded) {
                    hasEnded = true
                    if (isLive) {
                        errorMessage = LIVE_STOPPED_MESSAGE
                        remoteInput.controlsFocus = LiveControlsFocus.Play
                        remoteInput.panel = LivePlayerPanel.Controls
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
        if (playingPreview != null) onFirstFrameRendered()
        onDispose {
            player.removeListener(listener)
            if (playingPreview == null) {
                if (!hasEnded) reportPlaybackProgress(player, onFinalPlaybackProgress)
                player.release()
            }
        }
    }

    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (!hasEnded) reportPlaybackProgress(player, onPlaybackProgress)
                player.pause()
                remoteInput.controlsFocus = LiveControlsFocus.Play
                remoteInput.panel = LivePlayerPanel.Controls
                playerView?.showController()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (playingPreview == null) {
        LaunchedEffect(content.key, urls.url, startPositionMillis) {
            errorMessage = null
            nativeControlsVisible.value = true
            player.setMediaItem(MediaItem.fromUri(urls.url), startPositionMillis.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = true
        }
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
    val canShowLiveOverlay = allowLiveControls && isLive && errorMessage == null && !showTrackSelection
    val showLiveOverlay = canShowLiveOverlay && liveControlsVisible
    val showLiveZapper = canShowLiveOverlay && remoteInput.panel == LivePlayerPanel.Zapper
    val offer = liveChannelControls?.catalogueOffer
    val programmeStart = offer?.programme?.startAtMillis
    var catalogueDeadline by remember(content.key, programmeStart) { mutableLongStateOf(0L) }
    var catalogueDismissed by remember(content.key, programmeStart) { mutableStateOf(false) }
    val showCatalogueTile = showLiveOverlay && offer != null && !catalogueDismissed &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(
        allowLiveControls, isLive, liveControlsVisible, interactionVersion,
        isPlaying, errorMessage, showTrackSelection,
    ) {
        if (showLiveOverlay && isPlaying) {
            delay(LIVE_CONTROLS_TIMEOUT_MILLIS)
            remoteInput.panel = LivePlayerPanel.Hidden
        }
    }
    LaunchedEffect(isLive, remoteInput.panel, errorMessage, showingEpisodeEnd, showTrackSelection) {
        if (errorMessage == null && !showingEpisodeEnd && !showTrackSelection) {
            withFrameNanos { }
            if (isLive && remoteInput.panel == LivePlayerPanel.Hidden) {
                liveFocus.requestFocus()
            } else if (!isLive) {
                playerView?.requestFocus()
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(if (playingPreview == null) Color.Black else Color.Transparent)
            .onPreviewKeyEvent { event ->
                if (isLive && event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                    if (event.type == KeyEventType.KeyUp) handleBack()
                    return@onPreviewKeyEvent true
                }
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
                        remoteInput.controlsFocus = LiveControlsFocus.Play
                        remoteInput.panel = LivePlayerPanel.Controls
                        remoteInput.consumedKey = event.key
                        true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        player.playWhenReady = nativeKey.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY
                        remoteInput.controlsFocus = LiveControlsFocus.Play
                        remoteInput.panel = LivePlayerPanel.Controls
                        remoteInput.consumedKey = event.key
                        true
                    }
                    else -> {
                        val confirm = event.key == Key.DirectionCenter || event.key == Key.Enter ||
                            event.key == Key.NumPadEnter
                        if (remoteInput.panel != LivePlayerPanel.Hidden || showTrackSelection) return@onPreviewKeyEvent false
                        val previous = event.key == Key.DirectionUp
                        val next = event.key == Key.DirectionDown
                        val wake = previous || next || confirm || event.key == Key.DirectionLeft ||
                            event.key == Key.DirectionRight
                        if (wake) {
                            remoteInput.consumedKey = event.key
                            if (nativeKey.repeatCount == 0) {
                                remoteInput.controlsFocus = LiveControlsFocus.Play
                                remoteInput.panel = LivePlayerPanel.Controls
                                if (liveChannelControls.canChangeChannel && (previous || next)) {
                                    if (previous) liveChannelControls.onPreviousChannel() else liveChannelControls.onNextChannel()
                                }
                            }
                        }
                        wake
                    }
                }
            }
            .focusRequester(liveFocus)
            .focusable(enabled = isLive && errorMessage == null && !showTrackSelection),
    ) {
        if (playingPreview == null) {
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
        }
        if (showLoading && errorMessage == null && !showingEpisodeEnd) PlaybackLoadingOverlay()
        if (showLiveOverlay) {
            val controls = checkNotNull(liveChannelControls)
            LivePlaybackOverlay(
                content = content,
                controls = controls.copy(
                    onPreviousChannel = {
                        remoteInput.controlsFocus = LiveControlsFocus.Previous
                        controls.onPreviousChannel()
                    },
                    onNextChannel = {
                        remoteInput.controlsFocus = LiveControlsFocus.Next
                        controls.onNextChannel()
                    },
                ),
                isPlaying = wantsToPlay,
                onTogglePlay = { player.playWhenReady = !player.playWhenReady },
                onBack = onBack,
                onTrackSelection = if (trackSelection.hasAvailableTracks) {
                    { showTrackSelection = true }
                } else null,
                onOpenZapper = if (controls.zapChannels.size > 1) {
                    { remoteInput.panel = LivePlayerPanel.Zapper }
                } else null,
                playFocus = livePlayFocus,
                initialFocus = remoteInput.controlsFocus,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (showLiveZapper) {
            LiveZapper(
                controls = checkNotNull(liveChannelControls),
                onClose = {
                    remoteInput.controlsFocus = LiveControlsFocus.Zapper
                    remoteInput.panel = LivePlayerPanel.Controls
                },
                modifier = Modifier.align(Alignment.TopEnd),
            )
        } else if (isLive && remoteInput.panel == LivePlayerPanel.Hidden && errorMessage == null && !showLoading) {
            Text(
                text = "OK · Commandes",
                color = TextPrimary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.BottomEnd).padding(28.dp)
                    .background(SurfaceLow.copy(alpha = .86f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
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
        if (showCatalogueTile) {
            LaunchedEffect(programmeStart) {
                withFrameNanos { }
                val now = SystemClock.elapsedRealtime()
                if (catalogueDeadline == 0L) catalogueDeadline = now + LIVE_CATALOGUE_TILE_TIMEOUT_MILLIS
                val timeLeft = minOf(
                    catalogueDeadline - now,
                    offer.programme.endAtMillis - System.currentTimeMillis(),
                )
                if (timeLeft > 0) delay(timeLeft)
                if (catalogueFocused) livePlayFocus.requestFocus()
                catalogueDismissed = true
            }
            LiveCatalogueSuggestion(
                offer = offer,
                buttonModifier = Modifier.focusRequester(catalogueFocus)
                    .onFocusChanged { catalogueFocused = it.hasFocus },
                modifier = Modifier.align(Alignment.TopEnd).zIndex(1f).padding(top = 28.dp, end = 36.dp)
                    .widthIn(max = 340.dp),
            )
        }
        errorMessage?.let { message ->
            PlaybackFailureOverlay(
                message = message,
                onRetry = {
                    errorMessage = null
                    hasEnded = false
                    remoteInput.controlsFocus = LiveControlsFocus.Play
                    remoteInput.panel = LivePlayerPanel.Controls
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

private const val LIVE_STOPPED_MESSAGE = "Le direct s’est arrêté. Réessaie pour te reconnecter."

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
private const val LIVE_CATALOGUE_TILE_TIMEOUT_MILLIS = 5_000L
private const val LOADING_INDICATOR_DELAY_MILLIS = 650L
