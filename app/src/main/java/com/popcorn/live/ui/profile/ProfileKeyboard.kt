package com.popcorn.live.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.user.ProfileTheme
import java.text.Normalizer

private const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
private const val ACCENTS = "ÀÂÄÆÇÉÈÊËÎÏÔÖŒÙÛÜŸÁÍÓÚÑÃÕØ"
private const val MAX_NAME_LENGTH = 24
private const val ERASE = 26
private const val CHANGE_PAGE = 27
private const val SPACE = 28
private const val HYPHEN = 29
private const val APOSTROPHE = 30

internal fun appendToName(name: String, input: Char): String {
    if (name.length >= MAX_NAME_LENGTH) return name
    val start = name.isEmpty() || !name.last().isLetter()
    val ch = if (input == '\'') '’' else input
    return when {
        ch.isLetter() -> name + if (start) ch.uppercaseChar() else ch.lowercaseChar()
        !start && ch in " -’" -> name + ch
        else -> name
    }
}

@Composable
internal fun ProfileKeyboard(
    nameState: MutableState<String>,
    letter: Char,
    theme: ProfileTheme,
    onPreview: (Char) -> Unit,
    onContinue: () -> Unit,
) {
    // Multiple key events can arrive before Compose renders the next frame.
    var name by nameState
    var accents by rememberSaveable { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val keys = remember { List(APOSTROPHE + 1) { FocusRequester() } }
    val next = remember { FocusRequester() }
    val alphabet = if (accents) ACCENTS else LETTERS
    var lastColumn by remember { mutableIntStateOf(0) }
    var lastKey by remember { mutableIntStateOf(ERASE) }

    LaunchedEffect(Unit) {
        if (name.isEmpty()) keys.first().requestFocus() else next.requestFocus()
    }
    BackHandler(enabled = accents) {
        accents = false
        keys[CHANGE_PAGE].requestFocus()
    }
    fun append(ch: Char) {
        val updated = appendToName(name, ch)
        if (updated == name) return
        name = updated
        if (accents && ch.isLetter()) {
            accents = false
            val base = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD).first().uppercaseChar()
            keys[LETTERS.indexOf(base).coerceAtLeast(0)].requestFocus()
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(top = 11.dp).heightIn(min = 96.dp).fillMaxWidth(),
    ) {
        ProfileInitial(letter, theme, Modifier.size(77.dp))
        val field = name.ifEmpty { "Écris ton prénom" }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            BasicText(
                text = field,
                style = MaterialTheme.typography.headlineLarge.copy(
                    color = if (name.isEmpty()) Color(0xFFC3BEC2) else Color(0xFFFFFAF4),
                    letterSpacing = (-.6).sp,
                    lineHeight = 53.sp,
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = if (name.isEmpty()) 25.sp else 44.sp),
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics {
                    contentDescription = field
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Spacer(Modifier.width(2.dp).height(if (name.isEmpty()) 25.dp else 43.dp).background(CinemaFocus))
        }
    }
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .4f)))
    Spacer(Modifier.height(16.dp))
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
                return@onPreviewKeyEvent false
            }
            when (event.key) {
                Key.DirectionDown, Key.DirectionUp, Key.DirectionLeft, Key.DirectionRight -> {
                    typing = false
                    false
                }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    if (!typing || name.isEmpty()) return@onPreviewKeyEvent false
                    onContinue()
                    true
                }
                Key.Backspace, Key.Delete -> {
                    name = name.dropLast(1)
                    keys[ERASE].requestFocus()
                    typing = true
                    true
                }
                else -> {
                    val code = event.nativeKeyEvent.unicodeChar
                    if (code !in 1..Char.MAX_VALUE.code) return@onPreviewKeyEvent false
                    val ch = code.toChar()
                    if (!ch.isLetter() && ch !in " -’'") return@onPreviewKeyEvent false
                    if (event.nativeKeyEvent.repeatCount == 0) {
                        alphabet.indexOf(ch.uppercaseChar()).takeIf { it >= 0 }?.let { keys[it].requestFocus() }
                        append(ch)
                        typing = true
                    }
                    true
                }
            }
        },
    ) {
        for (row in 0..3) {
            val first = row * 9
            val last = if (row == 3) APOSTROPHE else first + 8
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                for (index in first..last) {
                    val label = when (index) {
                        ERASE -> "⌫"
                        CHANGE_PAGE -> if (accents) "ABC" else "Accents"
                        SPACE -> "Espace"
                        HYPHEN -> "-"
                        APOSTROPHE -> "’"
                        else -> alphabet[index].toString()
                    }
                    val span = when (index) {
                        CHANGE_PAGE -> 3.2f
                        SPACE -> 4.3f
                        else -> 1f
                    }
                    ProfileKey(
                        label, wide = span > 1,
                        modifier = Modifier.weight(span).focusRequester(keys[index])
                            .focusProperties {
                                left = keys[if (index == first) last else index - 1]
                                right = keys[if (index == last) first else index + 1]
                                up = when {
                                    row == 0 -> FocusRequester.Cancel
                                    row < 3 -> keys[index - 9]
                                    index == CHANGE_PAGE -> keys[18 + lastColumn.coerceIn(0, 2)]
                                    index == SPACE -> keys[18 + lastColumn.coerceIn(3, 6)]
                                    index == HYPHEN -> keys[25]
                                    else -> keys[ERASE]
                                }
                                down = when {
                                    row < 2 -> keys[index + 9]
                                    row == 3 -> if (name.isEmpty()) FocusRequester.Cancel else next
                                    index <= 20 -> keys[CHANGE_PAGE]
                                    index <= 24 -> keys[SPACE]
                                    index == 25 -> keys[HYPHEN]
                                    else -> keys[APOSTROPHE]
                                }
                            }
                            .onFocusChanged {
                                if (it.isFocused) {
                                    lastKey = index
                                    if (row < 3) lastColumn = index % 9
                                    if (index < ERASE) onPreview(alphabet[index])
                                }
                            },
                        onClick = {
                            typing = false
                            when (index) {
                                ERASE -> name = name.dropLast(1)
                                CHANGE_PAGE -> {
                                    accents = !accents
                                    keys.first().requestFocus()
                                    onPreview(if (accents) ACCENTS.first() else LETTERS.first())
                                }
                                SPACE -> append(' ')
                                HYPHEN -> append('-')
                                APOSTROPHE -> append('’')
                                else -> append(alphabet[index])
                            }
                        },
                    )
                }
            }
        }
        ProfileButton(
            "Continuer", onContinue, enabled = name.isNotEmpty(),
            modifier = Modifier.padding(top = 10.dp).focusRequester(next)
                .focusProperties { up = keys[lastKey] },
        )
    }
}

@Composable
private fun ProfileKey(label: String, wide: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale = animateFloatAsState(if (focused) 1.06f else 1f, tween(PopcornMotion.FOCUS_MILLIS))
    val shape = RoundedCornerShape(11.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 52.dp).onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .background(if (focused) CinemaFocus else Color.White.copy(alpha = .10f), shape)
            .border(1.dp, Color.White.copy(alpha = .2f), shape)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .semantics { if (label == "⌫") contentDescription = "Effacer" },
    ) {
        Text(
            label, maxLines = 1, color = if (focused) Color(0xFF1A110B) else Color.White,
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = if (wide) 19.sp else 26.sp),
        )
    }
}
