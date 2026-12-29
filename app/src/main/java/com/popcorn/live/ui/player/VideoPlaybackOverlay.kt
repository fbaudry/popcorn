package com.popcorn.live.ui.player

import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.popcorn.live.R
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.TextPrimary
import kotlinx.coroutines.delay

@Composable
@OptIn(UnstableApi::class)
internal fun VideoPlaybackOverlay(
    content: PlayerContent,
    player: Player,
    wantsToPlay: Boolean,
    ended: Boolean,
    remote: LiveRemoteInputState,
    nextEpisodeLabel: String?,
    onNextEpisode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playFocus = remember { FocusRequester() }
    val tracksFocus = remember { FocusRequester() }
    val timelineFocus = remember { FocusRequester() }
    var position by remember { mutableLongStateOf(player.currentPosition) }
    var duration by remember { mutableLongStateOf(player.duration) }
    var seekable by remember { mutableStateOf(player.isCurrentMediaItemSeekable) }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration
            seekable = player.isCurrentMediaItemSeekable
            delay(500L)
        }
    }
    val canSeek = seekable && duration > 0
    val draft = remote.seekDraftMillis
    LaunchedEffect(ended, draft != null && canSeek) {
        if (draft != null && canSeek) {
            timelineFocus.requestFocus()
        } else {
            remote.seekDraftMillis = null
            if (remote.controlsFocus == PlayerControlsFocus.Tracks && !ended) tracksFocus.requestFocus()
            else playFocus.requestFocus()
        }
    }
    Column(
        modifier.playerScrim().onPreviewKeyEvent { event ->
            if (!canSeek) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionUp -> {
                    if (event.type == KeyEventType.KeyDown && remote.seekDraftMillis == null) {
                        remote.controlsFocus = PlayerControlsFocus.Play
                        remote.seekDraftMillis = player.currentPosition.coerceIn(0L, duration)
                    }
                    true
                }
                Key.DirectionLeft, Key.DirectionRight -> {
                    if (remote.seekDraftMillis == null) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) {
                        remote.adjustSeek(player.currentPosition, duration, forward = event.key == Key.DirectionRight)
                    }
                    true
                }
                Key.DirectionDown -> remote.seekDraftMillis != null
                else -> false
            }
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PlayerHeading(content.label, content.title)
        if (duration > 0) {
            val displayed = (draft ?: position).coerceIn(0L, duration)
            val fraction = displayed.toFloat() / duration
            val time = Util.getStringForTime(displayed)
            Row(
                Modifier.fillMaxWidth().height(48.dp)
                    .focusRequester(timelineFocus)
                    .focusProperties { canFocus = draft != null }
                    .semantics { stateDescription = time }
                    .clickable(
                        enabled = canSeek, role = Role.Button, onClickLabel = "Position dans la vidéo",
                        indication = null, interactionSource = null,
                    ) {
                        if (draft == null) {
                            remote.controlsFocus = PlayerControlsFocus.Play
                            remote.seekDraftMillis = player.currentPosition
                        } else {
                            player.seekTo(draft)
                            position = draft
                            remote.seekDraftMillis = null
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Util.getStringForTime(position), color = TextPrimary, style = MaterialTheme.typography.titleLarge)
                var width by remember { mutableIntStateOf(0) }
                Box(Modifier.weight(1f).onSizeChanged { width = it.width }, contentAlignment = Alignment.CenterStart) {
                    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                        val start = Offset(0f, center.y)
                        val thumb = Offset(size.width * fraction, center.y)
                        val stroke = 2.5.dp.toPx()
                        drawLine(TextPrimary.copy(alpha = .42f), start, Offset(size.width, center.y), stroke, StrokeCap.Round)
                        drawLine(CinemaFocus, start, thumb, stroke, StrokeCap.Round)
                        drawCircle(CinemaFocus, if (draft != null) 7.dp.toPx() else 4.dp.toPx(), thumb)
                    }
                    if (draft != null) {
                        var labelWidth by remember { mutableIntStateOf(0) }
                        Text(
                            time, Modifier.onSizeChanged { labelWidth = it.width }.offset {
                                IntOffset((width * fraction).toInt() - labelWidth / 2, -26.dp.roundToPx())
                            },
                            color = CinemaFocus, style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
                Text(Util.getStringForTime(duration), color = TextPrimary, style = MaterialTheme.typography.titleLarge)
            }
        }
        Row(
            Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (draft != null) {
                Text("←  30 s  →       OK   Valider       Retour   Annuler", color = TextPrimary,
                    style = MaterialTheme.typography.titleLarge)
            } else {
                if (canSeek) {
                    PlayerCommand("Reculer de 10 secondes", { player.seekBack() }) { SeekIcon(it, forward = false) }
                }
                PlayCommand(wantsToPlay, ended, { Util.handlePlayPauseButtonAction(player) }, Modifier.focusRequester(playFocus))
                if (canSeek) {
                    PlayerCommand("Avancer de 10 secondes", { player.seekForward() }) { SeekIcon(it, forward = true) }
                }
                Spacer(Modifier.weight(1f))
                TracksCommand({ remote.panel = PlayerPanel.Tracks }, Modifier.focusRequester(tracksFocus))
                if (nextEpisodeLabel != null) {
                    PlayerCommand("Suivant · $nextEpisodeLabel", onNextEpisode, showText = true) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = it)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TracksCommand(onClick: () -> Unit, modifier: Modifier = Modifier) {
    var showLabel by remember { mutableStateOf(false) }
    val label = "Audio et sous-titres"
    Text(
        label, Modifier.widthIn(max = 190.dp).graphicsLayer { alpha = if (showLabel) 1f else 0f }.clearAndSetSemantics { },
        color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontSize = 18.sp,
        maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    PlayerCommand(label, onClick, modifier.onFocusChanged { showLabel = it.isFocused }) {
        Icon(painterResource(R.drawable.ic_video_tracks), null, Modifier.size(22.dp), tint = it)
    }
}

@Composable
internal fun PlayCommand(wantsToPlay: Boolean, ended: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val label = when {
        ended -> "Revoir"
        wantsToPlay -> "Pause"
        else -> "Reprendre"
    }
    PlayerCommand(label, onClick, modifier) { tint ->
        when {
            ended -> Icon(Icons.Rounded.Refresh, null, Modifier.size(22.dp), tint = tint)
            wantsToPlay -> Canvas(Modifier.size(22.dp)) {
                val bar = 4.dp.toPx()
                drawLine(tint, Offset(center.x - bar, bar), Offset(center.x - bar, size.height - bar), bar, StrokeCap.Round)
                drawLine(tint, Offset(center.x + bar, bar), Offset(center.x + bar, size.height - bar), bar, StrokeCap.Round)
            }
            else -> Icon(Icons.Rounded.PlayArrow, null, Modifier.size(24.dp), tint = tint)
        }
    }
}

@Composable
internal fun PlayerCommand(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showText: Boolean = false,
    icon: @Composable (Color) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1f else .94f,
        tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing),
        label = "Commande du lecteur",
    )
    Row(
        modifier.onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, indication = null, interactionSource = null, onClick = onClick)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(40.dp).graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }.background(if (focused) SurfaceHigh else Color.Transparent)
                    .border(1.dp, if (focused) FocusSurface.copy(alpha = .4f) else Color.Transparent)
                    .padding(1.dp).border(1.dp, if (focused) FocusSurface else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                icon(TextPrimary)
            }
        }
        if (showText) {
            Text(description, modifier = Modifier.clearAndSetSemantics { }, color = TextPrimary,
                style = MaterialTheme.typography.titleLarge, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SeekIcon(tint: Color, forward: Boolean) {
    Icon(
        painterResource(R.drawable.ic_video_seek), null,
        Modifier.size(32.dp).graphicsLayer { scaleX = if (forward) 1f else -1f }, tint = tint,
    )
    Text("10", Modifier.padding(top = 5.dp), color = tint, style = MaterialTheme.typography.labelMedium, fontSize = 12.sp)
}
