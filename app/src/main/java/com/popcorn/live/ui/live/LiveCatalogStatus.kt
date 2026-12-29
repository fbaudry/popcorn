package com.popcorn.live.ui.live

import com.popcorn.live.ui.theme.Accent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.R
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.delay

internal enum class LiveCatalogMessage(val title: String, val hint: String, val action: String?) {
    Loading("Chargement du catalogue", "Tu peux changer d’onglet en attendant.", null),
    Failed("Catalogue indisponible", "Vérifie ta connexion, puis réessaie.", "Réessayer"),
    Empty("Aucune chaîne", "Le catalogue est chargé. La liste est vide.", "Actualiser"),
}

@Composable
internal fun LiveCatalogStatus(message: LiveCatalogMessage, modifier: Modifier, onRefresh: () -> Unit) {
    val failed = message == LiveCatalogMessage.Failed
    val coral = MaterialTheme.colorScheme.error
    val color = if (failed) coral else CinemaFocus
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    var litDot by remember { mutableIntStateOf(0) }
    if (message == LiveCatalogMessage.Loading && !reduced) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(280)
                litDot = (litDot + 1) % 3
            }
        }
    }

    Column(Modifier.padding(start = 36.dp, top = 14.dp).fillMaxWidth(.65f)) {
        Canvas(Modifier.size(49.dp)) {
            val stroke = 2.5.dp.toPx()
            fun line(x: Float, y: Float, toX: Float, toY: Float) {
                drawLine(color, Offset(size.width * x, size.height * y), Offset(size.width * toX, size.height * toY),
                    stroke, cap = StrokeCap.Round)
            }
            line(.32f, .04f, .5f, .21f)
            line(.68f, .04f, .5f, .21f)
            line(.23f, .8f, .18f, .93f)
            line(.77f, .8f, .82f, .93f)
            drawRoundRect(color, Offset(size.width * .03f, size.height * .21f),
                Size(size.width * .94f, size.height * .59f), CornerRadius(7.dp.toPx()), style = Stroke(stroke))
            when (message) {
                LiveCatalogMessage.Loading -> repeat(3) { i ->
                    val light = if (reduced || litDot == i) 1f else .4f
                    drawCircle(Accent, 2.6.dp.toPx(), Offset(size.width * (.3f + i * .2f), center.y), light)
                }
                LiveCatalogMessage.Failed -> {
                    line(.5f, .37f, .5f, .53f)
                    drawCircle(coral, 1.8.dp.toPx(), Offset(center.x, size.height * .65f))
                }
                LiveCatalogMessage.Empty -> line(.36f, .5f, .64f, .5f)
            }
        }
        Text(message.title, Modifier.padding(top = 22.dp), color = TextPrimary,
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp))
        Text(message.hint, Modifier.padding(top = 9.dp), color = if (failed) coral else TextSecondary,
            style = CinemaStyle.Instruction)
        if (message.action != null) {
            LiveCatalogAction(message.action, R.drawable.ic_refresh, modifier.padding(top = 22.dp), onRefresh)
        }
    }
}

@Composable
internal fun FirstFavoriteGuide(modifier: Modifier, onShowChannels: () -> Unit) {
    // The tickets sit above the first row without moving the filter menu.
    Column(Modifier.padding(start = 50.dp).offset(y = (-56).dp)) {
        Image(painterResource(R.drawable.favorite_tickets), null, Modifier.size(107.dp, 80.dp))
        Text("Aucun favori", Modifier.padding(top = 10.dp), color = TextPrimary, style = CinemaStyle.Title)
        val hintStyle = CinemaStyle.Instruction.copy(fontSize = 22.sp, lineHeight = 32.sp)
        Column(Modifier.padding(top = 12.dp).clearAndSetSemantics {
            contentDescription = "Sur une chaîne, maintiens OK pour l’ajouter aux favoris."
        }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Sur une chaîne, maintiens", style = hintStyle, color = TextSecondary)
                Text(
                    "OK",
                    Modifier.border(1.dp, TextSecondary, RoundedCornerShape(7.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                )
            }
            Text("pour l’ajouter aux favoris.", style = hintStyle, color = TextSecondary)
        }
        LiveCatalogAction(
            "Toutes les chaînes", R.drawable.ic_settings_tv,
            modifier.padding(top = 22.dp), onShowChannels,
        )
    }
}

@Composable
private fun LiveCatalogAction(label: String, @DrawableRes icon: Int, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) FocusText else TextPrimary
    Row(
        modifier.onFocusChanged { focused = it.isFocused }
            .border(2.dp, if (focused) CinemaFocus else Color.Transparent, CircleShape)
            .padding(CinemaStyle.FocusPadding)
            .background(if (focused) CinemaFocus else CinemaStyle.Glass, CircleShape)
            .border(1.dp, if (focused) CinemaFocus else CinemaStyle.Outline, CircleShape)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = ink)
        Text(label, style = CinemaStyle.ActionLabel, color = ink)
    }
}
