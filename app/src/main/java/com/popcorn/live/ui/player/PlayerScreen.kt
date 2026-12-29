package com.popcorn.live.ui.player

import android.content.Context
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.BehindLiveWindowException
import androidx.media3.ui.PlayerView
import com.popcorn.live.R
import com.popcorn.live.ui.live.onRemoteHold
import com.popcorn.live.ui.theme.PopcornMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

data class PlayerContent(
    val key: String,
    val title: String,
    val imageUrl: String?,
    val label: String,
    val backdropUrl: String? = null,
    val loadingTitle: String = title,
    val loadingLabel: String = label,
)

/** Kept above individual player sessions so a held zap key stays consumed until release. */
class LiveRemoteInputState {
    var consumedKey by mutableStateOf<Key?>(null)
    internal var panel by mutableStateOf(PlayerPanel.Hidden)
    internal var controlsFocus = PlayerControlsFocus.Play
    internal var hasShownShortcutGuide = false

    internal var confirmedStreamId by mutableStateOf<Int?>(null)
    internal var controlsHeight by mutableIntStateOf(0)

    @OptIn(UnstableApi::class)
    internal fun applySubtitleInsets(view: PlayerView) {
        val edge = (view.width * PANEL_WIDTH).toInt()
        view.subtitleView?.setPadding(
            if (panel == PlayerPanel.Tracks) edge else 0, 0,
            if (panel == PlayerPanel.Source || panel == PlayerPanel.Zapper) edge else 0,
            if (panel == PlayerPanel.Controls) controlsHeight else 0,
        )
    }

    internal var seekDraftMillis by mutableStateOf<Long?>(null)

    internal fun adjustSeek(position: Long, duration: Long, forward: Boolean) {
        val step = if (forward) 30_000L else -30_000L
        seekDraftMillis = ((seekDraftMillis ?: position) + step).coerceIn(0L, duration)
    }

    internal fun showControls(focus: PlayerControlsFocus = PlayerControlsFocus.Play) {
        seekDraftMillis = null
        controlsFocus = focus
        panel = PlayerPanel.Controls
    }

    internal fun closePanel(): Boolean {
        if (seekDraftMillis != null) {
            seekDraftMillis = null
            return true
        }
        when (panel) {
            PlayerPanel.Zapper -> showControls(PlayerControlsFocus.Zapper)
            PlayerPanel.Source -> showControls(PlayerControlsFocus.Source)
            PlayerPanel.Tracks -> showControls(PlayerControlsFocus.Tracks)
            PlayerPanel.Controls -> panel = PlayerPanel.Hidden
            PlayerPanel.Hidden -> return false
        }
        return true
    }
}

internal enum class PlayerPanel { Hidden, Controls, Zapper, Source, Tracks }

@OptIn(UnstableApi::class)
internal fun playbackRenderers(context: Context) = DefaultRenderersFactory(context)
    .setEnableDecoderFallback(true)
    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

internal enum class HiddenPlayerCommand { PreviousChannel, NextChannel, OpenMenu, ToggleVideo }

internal fun hiddenPlayerCommand(key: Key, isLive: Boolean, canZap: Boolean): HiddenPlayerCommand? = when (key) {
    Key.DirectionLeft, Key.DirectionRight -> HiddenPlayerCommand.OpenMenu
    Key.DirectionUp -> HiddenPlayerCommand.PreviousChannel.takeIf { isLive && canZap }
    Key.DirectionDown -> HiddenPlayerCommand.NextChannel.takeIf { isLive && canZap }
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (isLive) HiddenPlayerCommand.OpenMenu else HiddenPlayerCommand.ToggleVideo
    else -> null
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
    onFinalPlaybackProgress: (positionMillis: Long, durationMillis: Long) -> Unit = onPlaybackProgress,
    onFirstFrameRendered: () -> Unit = {},
    onPlaybackEnded: (positionMillis: Long, durationMillis: Long) -> Boolean = { _, _ -> true },
    episodeControls: EpisodeControls? = null,
    liveRemoteInputState: LiveRemoteInputState? = null,
    playingPreview: Player? = null,
    allowLiveControls: Boolean = true,
) {
    val context = LocalContext.current
    val fadeHeight = with(LocalDensity.current) { PlayerFadeHeight.roundToPx() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val isLive = liveChannelControls != null
    val player = playingPreview ?: remember(content.key) {
        ExoPlayer.Builder(context, playbackRenderers(context))
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()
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
    var trackSelection by remember(content.key) {
        mutableStateOf(playerTrackSelectionState(player.currentTracks, player.trackSelectionParameters))
    }
    var interactionVersion by remember { mutableIntStateOf(0) }
    // Consume the matching release as well: opening controls must not also click Pause.
    val remoteInput = liveRemoteInputState ?: remember { LiveRemoteInputState() }
    val controlsVisible = remoteInput.panel == PlayerPanel.Controls
    val showTrackSelection = remoteInput.panel == PlayerPanel.Tracks
    val videoFocus = remember { FocusRequester() }
    val livePlayFocus = remember { FocusRequester() }
    var catalogueFocused by remember { mutableStateOf(false) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    var firstVideoFrame by remember(content.key) { mutableStateOf(playingPreview != null) }
    val showingEpisodeEnd = hasEnded && episodeControls != null
    val handleBack: () -> Unit = {
        if (remoteInput.panel == PlayerPanel.Source && errorMessage != null) remoteInput.showControls()
        else if (errorMessage != null || showingEpisodeEnd || !remoteInput.closePanel()) onBack()
    }
    BackHandler(onBack = handleBack)

    val viewer = LocalPremiere.current
    // Resolve once per playback. A manual selection takes precedence over the next manifest update.
    var appliedProfile by remember(player, content.key) { mutableStateOf(false) }
    LaunchedEffect(player, content.key) {
        if (viewer != null) player.setPremiereQuality(viewer.prefs[5])
    }
    LaunchedEffect(player, content.key, trackSelection.audio.isNotEmpty()) {
        if (viewer != null && !appliedProfile && trackSelection.audio.isNotEmpty()) {
            appliedProfile = true
            if (player.applyPremiereAudio(trackSelection, viewer.prefs)) remoteInput.panel = PlayerPanel.Tracks
        }
    }

    // These callbacks belong to this playback session, including its final disposal write.
    DisposableEffect(player, urls) {
        val resume = if (!isLive && startPositionMillis > 0L) PendingResume(startPositionMillis) else null
        val listener = object : Player.Listener {
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                // A shorter replacement can make Media3 briefly play the very end of the file.
                if (resume?.shouldRestart(player.duration) == true) player.seekTo(0L)
            }

            override fun onRenderedFirstFrame() {
                firstVideoFrame = true
                if (isLive) {
                    remoteInput.confirmedStreamId = liveChannelControls.currentStreamId
                    onFirstFrameRendered()
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_READY) hasEnded = false
                if (state == Player.STATE_ENDED && !hasEnded) {
                    if (isLive) {
                        hasEnded = true
                        errorMessage = LIVE_STOPPED_MESSAGE
                        remoteInput.showControls()
                    } else {
                        // Media3 can reach the end of a resume before playback actually starts.
                        hasEnded = onPlaybackEnded(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
                        remoteInput.showControls()
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                // VOD playback can start with audio alone, and replay without a new surface.
                if (!isLive && playing) onFirstFrameRendered()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                wantsToPlay = playWhenReady
                if (!isLive && !playWhenReady && !hasEnded &&
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
                ) {
                    reportPlaybackProgress(player, onPlaybackProgress)
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (!isLive && !player.playWhenReady && !hasEnded && reason == Player.DISCONTINUITY_REASON_SEEK) {
                    reportPlaybackProgress(player, onPlaybackProgress)
                }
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
                remoteInput.showControls()
                errorMessage = playbackErrorMessage(error.errorCode)
            }
        }
        player.addListener(listener)
        if (playingPreview != null) {
            remoteInput.confirmedStreamId = liveChannelControls?.currentStreamId
            onFirstFrameRendered()
        }
        onDispose {
            player.removeListener(listener)
            if (playingPreview == null) {
                if (!isLive) reportPlaybackProgress(player, onFinalPlaybackProgress)
                player.release()
            }
        }
    }

    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (!isLive && !hasEnded) reportPlaybackProgress(player, onPlaybackProgress)
                player.pause()
                remoteInput.showControls()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (playingPreview == null) {
        LaunchedEffect(content.key, urls.url, startPositionMillis) {
            errorMessage = null
            player.setMediaItem(MediaItem.fromUri(urls.url), startPositionMillis.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = true
        }
    }
    if (!isLive && isPlaying && !hasEnded) {
        LaunchedEffect(player, content.key) {
            while (isActive) {
                delay(PROGRESS_REPORT_INTERVAL_MILLIS)
                if (player.isPlaying) reportPlaybackProgress(player, onPlaybackProgress)
            }
        }
    }
    val waiting = errorMessage == null && !showingEpisodeEnd &&
        (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_BUFFERING)
    val canShowLiveOverlay = allowLiveControls && isLive && errorMessage == null && !showTrackSelection
    val showLiveOverlay = canShowLiveOverlay && controlsVisible
    val showVideoOverlay = !isLive && controlsVisible && errorMessage == null && !showingEpisodeEnd
    val showLiveZapper = canShowLiveOverlay && remoteInput.panel == PlayerPanel.Zapper
    val showSources = allowLiveControls && isLive && remoteInput.panel == PlayerPanel.Source
    LaunchedEffect(showSources, liveChannelControls?.sources?.size) {
        if (showSources && liveChannelControls.sources.size < 2) remoteInput.showControls()
    }
    val offer = liveChannelControls?.catalogueOffer
    val programmeStart = offer?.programme?.startAtMillis
    var catalogueDeadline by remember(content.key, programmeStart) { mutableLongStateOf(0L) }
    var catalogueDismissed by remember(content.key, programmeStart) { mutableStateOf(false) }
    val showCatalogueTile = showLiveOverlay && offer != null && !catalogueDismissed &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val autoHide = (showLiveOverlay || showVideoOverlay) && isPlaying && remoteInput.seekDraftMillis == null
    LaunchedEffect(autoHide, interactionVersion) {
        if (autoHide) {
            delay(CONTROLS_TIMEOUT_MILLIS)
            remoteInput.panel = PlayerPanel.Hidden
        }
    }
    val videoOnly = remoteInput.panel == PlayerPanel.Hidden && errorMessage == null && !showingEpisodeEnd
    val canShowShortcutGuide = videoOnly && (firstVideoFrame || playbackState == Player.STATE_READY) &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && (!isLive || allowLiveControls)
    var showShortcutGuide by remember { mutableStateOf(false) }
    LaunchedEffect(canShowShortcutGuide) {
        if (canShowShortcutGuide && !remoteInput.hasShownShortcutGuide) {
            remoteInput.hasShownShortcutGuide = true
            showShortcutGuide = true
            delay(SHORTCUT_GUIDE_MILLIS)
            showShortcutGuide = false
        } else {
            showShortcutGuide = false
        }
    }
    LaunchedEffect(videoOnly) {
        if (videoOnly) videoFocus.requestFocus()
    }

    Box(
        modifier = Modifier.fillMaxSize().background(if (playingPreview == null) Color.Black else Color.Transparent)
            .onRemoteHold(
                key = Key.DirectionCenter,
                enabled = videoOnly && liveChannelControls?.onFavoriteToggled != null && allowLiveControls,
                onShortPress = { remoteInput.showControls() },
                onLongPress = {
                    remoteInput.consumedKey = Key.DirectionCenter
                    liveChannelControls?.onFavoriteToggled?.invoke()
                    remoteInput.showControls(PlayerControlsFocus.Favorite)
                },
            )
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                    if (event.type == KeyEventType.KeyUp) handleBack()
                    return@onPreviewKeyEvent true
                }
                if (event.type == KeyEventType.KeyUp && remoteInput.consumedKey == event.key) {
                    remoteInput.consumedKey = null
                    return@onPreviewKeyEvent true
                }
                val nativeKey = event.nativeKeyEvent
                val repeatSeek = !isLive && (nativeKey.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ||
                    nativeKey.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_REWIND)
                if (event.type == KeyEventType.KeyDown && remoteInput.consumedKey == event.key && nativeKey.repeatCount > 0 && !repeatSeek) {
                    return@onPreviewKeyEvent true
                }
                if (nativeKey.repeatCount > 0 && (event.key == Key.DirectionCenter || event.key == Key.Enter ||
                    event.key == Key.NumPadEnter)
                ) return@onPreviewKeyEvent true
                if (showingEpisodeEnd || errorMessage != null || event.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                interactionVersion++
                if (!isLive && playerView?.dispatchMediaKeyEvent(nativeKey) == true) {
                    remoteInput.showControls()
                    remoteInput.consumedKey = event.key
                    return@onPreviewKeyEvent true
                }
                when (nativeKey.keyCode) {
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (nativeKey.repeatCount == 0) player.playWhenReady = !player.playWhenReady
                        remoteInput.showControls()
                        remoteInput.consumedKey = event.key
                        true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        player.playWhenReady = nativeKey.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY
                        remoteInput.showControls()
                        remoteInput.consumedKey = event.key
                        true
                    }
                    else -> {
                        if (remoteInput.panel != PlayerPanel.Hidden) return@onPreviewKeyEvent false
                        val command = hiddenPlayerCommand(event.key, isLive, liveChannelControls?.canChangeChannel == true)
                            ?: return@onPreviewKeyEvent false
                        remoteInput.consumedKey = event.key
                        if (nativeKey.repeatCount == 0) {
                            when (command) {
                                HiddenPlayerCommand.PreviousChannel -> liveChannelControls?.onPreviousChannel?.invoke()
                                HiddenPlayerCommand.NextChannel -> liveChannelControls?.onNextChannel?.invoke()
                                HiddenPlayerCommand.OpenMenu -> remoteInput.showControls()
                                HiddenPlayerCommand.ToggleVideo -> {
                                    Util.handlePlayPauseButtonAction(player)
                                    remoteInput.showControls()
                                }
                            }
                        }
                        true
                    }
                }
            }
            .focusRequester(videoFocus)
            .focusable(enabled = videoOnly),
    ) {
        if (playingPreview == null) {
            // A channel change must never wait for, or replay, the cinema entrance.
            val videoModifier = if (isLive) Modifier else {
                val reveal = remember(content.key) { Animatable(0f) }
                LaunchedEffect(firstVideoFrame) {
                    if (firstVideoFrame) reveal.animateTo(1f, tween(PopcornMotion.PLAYER_OPEN_MILLIS, easing = PopcornMotion.Easing))
                }
                Modifier.drawWithContent {
                    val inset = size.height * .15f * (1f - reveal.value)
                    clipRect(top = inset, bottom = size.height - inset) {
                        this@drawWithContent.drawContent()
                    }
                }
            }
            AndroidView(
                modifier = Modifier.fillMaxSize().then(videoModifier),
                factory = { viewContext ->
                    (LayoutInflater.from(viewContext).inflate(R.layout.popcorn_player_view, null) as PlayerView).apply {
                        // Media3 still handles physical media keys. Compose owns the visible D-pad controls.
                        useController = !isLive
                        controllerAutoShow = false
                        setKeepContentOnPlayerReset(true)
                        isClickable = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        this.player = player
                        setEnableComposeSurfaceSyncWorkaround(true)
                        keepScreenOn = true
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        playerView = this
                    }
                },
                onRelease = { released ->
                    released.player = null
                    if (playerView === released) playerView = null
                },
                update = { view ->
                    view.player = player
                    // Explicitly positioned cues (e.g. tx3g) ignore Media3's bottom padding fraction.
                    remoteInput.applySubtitleInsets(view)
                },
            )
        }
        if (waiting) {
            PlaybackLoadingOverlay(content, liveChannelControls, lineOnly = firstVideoFrame || !videoOnly)
        }
        PlayerLayer(showShortcutGuide && canShowShortcutGuide, Modifier.align(Alignment.TopCenter)) {
            PlayerShortcutGuide(
                isLive = isLive,
                canZap = liveChannelControls?.canChangeChannel == true,
            )
        }
        val controlsSize = Modifier.onSizeChanged {
            // The transparent lead-in of the gradient is free for captions.
            remoteInput.controlsHeight = (it.height - fadeHeight).coerceAtLeast(0)
        }
        if (isLive) {
            val controls = checkNotNull(liveChannelControls)
            PlayerLayer(showLiveOverlay, Modifier.align(Alignment.BottomCenter)) {
                com.popcorn.live.ui.theme.TvCanvas {
                    LivePlaybackOverlay(
                        content = content,
                        controls = controls.copy(
                            onPreviousChannel = {
                                remoteInput.controlsFocus = PlayerControlsFocus.Previous
                                controls.onPreviousChannel()
                            },
                            onNextChannel = {
                                remoteInput.controlsFocus = PlayerControlsFocus.Next
                                controls.onNextChannel()
                            },
                        ),
                        isPlaying = wantsToPlay,
                        onBack = onBack,
                        canPause = player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE),
                        onTogglePlay = { player.playWhenReady = !player.playWhenReady },
                        onTrackSelection = if (trackSelection.hasAvailableTracks) {
                            { remoteInput.panel = PlayerPanel.Tracks }
                        } else null,
                        onOpenZapper = if (controls.zapChannels.size > 1) {
                            { remoteInput.panel = PlayerPanel.Zapper }
                        } else null,
                        onOpenSources = if (controls.sources.size > 1) {
                            { remoteInput.panel = PlayerPanel.Source }
                        } else null,
                        playFocus = livePlayFocus,
                        initialFocus = remoteInput.controlsFocus,
                        showOffer = showCatalogueTile,
                        onOfferFocusChanged = { catalogueFocused = it },
                        modifier = controlsSize,
                    )
                }
            }
            if (controls.sources.size > 1) {
                PlayerLayer(showSources, Modifier.align(Alignment.CenterEnd), edge = 1) {
                    LiveSourceSelection(controls, remoteInput.confirmedStreamId, handleBack)
                }
            }
            if (controls.zapChannels.size > 1) {
                PlayerLayer(showLiveZapper, Modifier.align(Alignment.CenterEnd), edge = 1) {
                    LiveZapper(
                        controls = controls.copy(onZapChannel = { id ->
                            remoteInput.panel = PlayerPanel.Hidden
                            controls.onZapChannel(id)
                        }),
                        confirmedStreamId = remoteInput.confirmedStreamId,
                        onClose = handleBack,
                    )
                }
            }
        } else {
            PlayerLayer(showVideoOverlay, Modifier.align(Alignment.BottomCenter)) {
                VideoPlaybackOverlay(
                    content = content,
                    player = player,
                    wantsToPlay = wantsToPlay,
                    ended = playbackState == Player.STATE_ENDED,
                    remote = remoteInput,
                    nextEpisodeLabel = episodeControls?.nextEpisodeLabel,
                    onNextEpisode = {
                        reportPlaybackProgress(player, onPlaybackProgress)
                        episodeControls?.onNextEpisode?.invoke()
                    },
                    modifier = controlsSize,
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
        }
        val failure = errorMessage
        if (!showSources && failure != null) {
            val position = player.currentPosition
            PlayerLayer(true, Modifier.align(Alignment.BottomCenter)) {
                PlaybackFailureOverlay(
                    context = if (isLive || position <= 0) content.title else "${content.title} · ${Util.getStringForTime(position)}",
                    message = failure,
                    onRetry = {
                        errorMessage = null
                        hasEnded = false
                        remoteInput.showControls()
                        if (isLive) player.seekToDefaultPosition()
                        player.prepare()
                        player.playWhenReady = true
                    },
                    onBack = onBack,
                    onNextChannel = liveChannelControls?.takeIf { it.canChangeChannel }?.onNextChannel,
                    onOpenSources = if (liveChannelControls != null && liveChannelControls.sources.size > 1) {
                        { remoteInput.panel = PlayerPanel.Source }
                    } else null,
                )
            }
        }
        if (showingEpisodeEnd) {
            PlayerLayer(true, Modifier.align(Alignment.BottomCenter)) { EpisodePlaybackEnd(episodeControls) }
        }
        PlayerLayer(showTrackSelection && errorMessage == null && !showingEpisodeEnd, Modifier.align(Alignment.CenterStart), edge = -1) {
            PlayerTrackSelectionPanel(
                state = trackSelection,
                onTrackSelected = { player.selectPlaybackTrack(it) },
                onSubtitlesDisabled = { player.disablePlaybackSubtitles() },
                speedPlayer = if (isLive) null else player,
            )
        }
    }
}

private const val LIVE_STOPPED_MESSAGE = "Direct interrompu"

private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is T) return true
        current = current.cause
    }
    return false
}

internal class PendingResume(private val positionMillis: Long) {
    private var checked = false

    fun shouldRestart(durationMillis: Long): Boolean {
        if (checked || durationMillis <= 0L) return false
        checked = true
        return positionMillis >= durationMillis
    }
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
        "Connexion perdue"
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
        "Vidéo momentanément indisponible"
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
        "Format incompatible avec cet appareil"
    else -> "Lecture interrompue"
}

private const val PROGRESS_REPORT_INTERVAL_MILLIS = 5_000L
private const val CONTROLS_TIMEOUT_MILLIS = 5_000L
private const val LIVE_CATALOGUE_TILE_TIMEOUT_MILLIS = 5_000L
