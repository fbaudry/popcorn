package com.popcorn.live.ui.onboarding

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.content.res.ResourcesCompat
import coil3.compose.AsyncImage
import com.popcorn.live.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

internal data class PremiereCredits(
    val opening: Pair<String, String>,
    val feature: Pair<String, String>,
    val posters: List<String>,
)

internal fun premiereCredits(page: PremierePage): PremiereCredits {
    val draft = page.draft
    val genres = draft.genres.filterValues { it > 0 }.keys.sortedByDescending { draft.genres[it] }
    val theme = PremiereOptions.themeNames.getOrElse(draft.theme) { PremiereOptions.themeNames.first() }
    val opening = when {
        genres.isNotEmpty() -> "Tes genres" to genres.take(2).joinToString(" & ")
        draft.interests.isNotEmpty() -> "Tes univers" to draft.interests.take(2).joinToString(" & ")
        else -> "Ton univers" to theme
    }
    val pick = page.selected.firstOrNull()?.name
    val team = draft.sports.firstNotNullOfOrNull { draft.clubs[it]?.firstOrNull() }
    val channel = page.channels.firstOrNull { it.streamId == draft.channels.firstOrNull() } ?: page.channels.firstOrNull()
    val feature = when {
        !pick.isNullOrBlank() -> "Ta sélection" to pick
        !team.isNullOrBlank() -> "Au premier rang" to team
        !channel?.name.isNullOrBlank() -> "En premier sur ton écran" to channel.name
        else -> "À ton rythme" to draft.pace
    }
    val posters = (page.selected.asSequence().take(3) + page.titles.asSequence())
        .mapNotNull { it.posterUrl?.takeIf(String::isNotBlank) }.distinct().take(8).toList()
    return PremiereCredits(opening, feature, posters)
}

private val ease = CubicBezierEasing(.22f, .65f, .27f, 1f)
private val fold = CubicBezierEasing(.68f, 0f, .24f, 1f)

// All keyframes share one clock. Distances are percentages of the 1280-unit canvas width.
private data class Mark(
    val time: Float,
    val opacity: Float,
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val angle: Float = 0f,
    val height: Float = scale,
    val curve: Easing = LinearEasing,
)

private inline fun List<Mark>.sample(now: Float, apply: (Mark, Mark, Float) -> Unit) {
    var i = 1
    while (i < lastIndex && now > this[i].time) i++
    val a = this[i - 1]
    val b = this[i]
    apply(a, b, a.curve.transform(((now - a.time) / (b.time - a.time)).coerceIn(0f, 1f)))
}

// Keep opacity inside the moving layer. API 28 software canvases otherwise clip posters at their starting bounds.
private fun Modifier.track(clock: State<Float>, marks: List<Mark>) = graphicsLayer {
    marks.sample(clock.value) { a, b, t ->
        scaleX = lerp(a.scale, b.scale, t)
        scaleY = lerp(a.height, b.height, t)
        translationX = lerp(a.x, b.x, t) * 12.8.dp.toPx()
        translationY = lerp(a.y, b.y, t) * 12.8.dp.toPx()
        cameraDistance = 1024.dp.toPx()
        rotationY = lerp(a.angle, b.angle, t)
    }
}.graphicsLayer {
    compositingStrategy = CompositingStrategy.ModulateAlpha
    marks.sample(clock.value) { a, b, t -> alpha = lerp(a.opacity, b.opacity, t) }
}

private val frame = listOf(
    Mark(0f, 0f, scale = .62f, height = .001f, curve = ease),
    Mark(.07f, .78f, scale = .95f, height = .001f, curve = ease),
    Mark(.19f, .45f), Mark(.55f, .28f, scale = 1.02f), Mark(.8f, 0f, scale = 1.06f),
)

private val halo = listOf(
    Mark(.614f, 0f, x = -35f, height = .18f), Mark(.714f, .49f, height = .42f),
    Mark(.81f, 0f, x = 35f, height = .18f),
)

private val starring = listOf(
    Mark(.545f, 0f, scale = .81f, curve = ease), Mark(.655f, 1f, scale = .98f),
    Mark(.835f, 1f, scale = 1.035f, curve = fold), Mark(.932f, 0f, scale = 1.18f),
)

private fun intertitle(at: Float) = listOf(
    Mark(at, 0f, y = 2f, scale = .94f, curve = ease), Mark(at + .055f, 1f, scale = .99f),
    Mark(at + .19f, 1f, scale = 1.025f), Mark(at + .232f, 0f, y = -1.1f, scale = 1.05f),
)

private val titles = listOf(intertitle(.082f), intertitle(.326f))
private val flights = List(8) { index ->
    val side = if (index % 2 == 0) -1 else 1
    val pair = index / 2
    val near = pair >= 2
    val y = listOf(-14f, 14f, 0f, -12f)[pair]
    val x = listOf(36f, 40f, 35f, 51f)[pair] * side
    val at = listOf(.052f, .104f, .255f, .296f)[pair] + (side + 1) * .007f
    val endX = 17f + 14f * (index % 3)
    val endY = 19.5f * (index / 3 - 1) - 4f
    listOf(
        Mark(at, 0f, 62f * side, y + 9 * side, 1.45f, -32f * side, curve = ease),
        Mark(at + .139f, if (near) .82f else .64f, x, y + 3 * side, if (near) 1.05f else .9f, 15f * side),
        Mark(.52f, if (near) .61f else .39f, x - 2 * side, y - 2 * side, if (near) 1f else .84f, 11f * side, curve = ease),
        Mark(.667f, .24f, x + 4 * side, y - 5 * side, .86f, 5f * side),
        Mark(.831f + pair * .008f, .29f, x + 5 * side, y - 6 * side, .87f, 4f * side, curve = fold),
        Mark(.982f, .69f, endX, endY, .9f), Mark(1f, .61f, endX, endY, .9f),
    )
}

@Composable
internal fun PremiereReel(page: PremierePage, onFinish: () -> Unit) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val progress = remember(reduced) { Animatable(if (reduced) .7f else 0f) }
    val finish by rememberUpdatedState(onFinish)
    LaunchedEffect(progress) {
        if (reduced) withContext(Dispatchers.Main.immediate) { delay(1800) }
        else progress.animateTo(1f, tween(8000, easing = LinearEasing))
        finish()
    }
    val clock = progress.asState()
    val name = page.draft.name.ifBlank { "Popcorn" }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!reduced) {
            val credits = remember(page) { premiereCredits(page) }
            ReelFrames(credits.posters, clock)
            Intertitle(credits.opening, Modifier.track(clock, titles[0]))
            Intertitle(credits.feature, Modifier.track(clock, titles[1]))
            Spacer(Modifier.matchParentSize().track(clock, halo).drawWithCache {
                val light = Brush.radialGradient(
                    0f to Color(0xFFFFE7AB), .08f to Color(0x54ED9138), .49f to Color.Transparent,
                    radius = size.width * .707f,
                )
                onDrawBehind { scale(1f, size.height / size.width) { drawRect(light) } }
            })
        }
        val entrance = if (reduced) Modifier else Modifier.track(clock, starring)
        Column(
            entrance.clearAndSetSemantics { contentDescription = "À l’affiche, $name" },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.48.dp),
        ) {
            CreditLabel("À l’affiche")
            CreditName(name, clock, reduced)
        }
        val ink = Color(0xFFDDD9D2)
        Row(
            Modifier.align(Alignment.BottomEnd).padding(end = 57.6.dp, bottom = 35.84.dp)
                .premiereTarget("finish") { onFinish() }.background(Color(0x44080916))
                .height(48.dp).padding(horizontal = 14.59.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.5.dp),
        ) {
            Text("Passer le générique", color = ink, fontWeight = FontWeight.SemiBold, fontSize = 16.13.sp,
                letterSpacing = (-.025).em, style = MaterialTheme.typography.bodyMedium)
            PremiereIcon("skip", 19.2.dp, ink)
        }
    }
}

private val curtain = Brush.horizontalGradient(
    0f to Color.Transparent, .19f to Color(0x44060613), .36f to Color(0xBA060613),
    .64f to Color(0xBA060613), .81f to Color(0x44060613), 1f to Color.Transparent,
)

@Composable
private fun ReelFrames(posters: List<String>, clock: State<Float>) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            onDrawBehind {
                val t = clock.value
                val opacity = if (t <= .23f) lerp(1f, .22f, t / .23f) else lerp(.22f, .05f, (t - .23f) / .77f)
                drawRect(Color(0xFF04050B), alpha = opacity)
            }
        })
        Spacer(Modifier.fillMaxWidth(.936f).fillMaxHeight(.906f).track(clock, frame).border(1.dp, Color(0x70FFC277)))
        flights.forEachIndexed { index, flight ->
            val poster = posters.getOrNull(index)
            var missing by remember(poster) { mutableStateOf(poster == null) }
            Box(Modifier.size(192.dp, 268.8.dp).track(clock, flight).border(1.dp, Color(0x22FFFFFF))) {
                when {
                    !missing -> AsyncImage(
                        poster, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                        onError = { missing = true },
                    )
                    index < 6 -> PremiereDecor(index, Modifier.matchParentSize())
                    else -> AsyncImage(
                        if (index == 6) R.drawable.startup_coast else R.drawable.startup_forest,
                        null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        Spacer(Modifier.matchParentSize().background(curtain))
    }
}

@Composable
private fun CreditLabel(label: String) {
    Text(
        label.uppercase(Locale.FRENCH), fontSize = 21.76.sp, lineHeight = 27.42.sp,
        letterSpacing = .37.em, color = Color(0xFFFFDF9D), fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.bodyLarge.copy(shadow = Shadow(Color(0x88FEB963), Offset.Zero, 25.6f)),
    )
}

@Composable
private fun Intertitle(phrase: Pair<String, String>, modifier: Modifier) {
    Column(
        modifier.widthIn(max = 716.8.dp).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.48.dp),
    ) {
        CreditLabel(phrase.first)
        Text(
            phrase.second, fontSize = 61.44.sp, lineHeight = 65.13.sp, letterSpacing = (-.06).em,
            color = Color(0xFFFFF5DA), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            maxLines = 4, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.displayLarge.copy(
                lineBreak = LineBreak.Heading, shadow = Shadow(Color(0xFF100918), Offset.Zero, 25.6f),
            ),
        )
    }
}

@Composable
private fun CreditName(name: String, clock: State<Float>, reduced: Boolean) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val paint = remember(name, context, density, reduced) {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, R.font.geist_bold)
            textAlign = Paint.Align.CENTER
            letterSpacing = -.068f
            textSize = (if (reduced) 102.4f else 179.2f) * density
            textSize *= minOf(1f, 883.2f * density / measureText(name).coerceAtLeast(1f))
            setShadowLayer(31.36f * density, 0f, 0f, 0x3DFFA646)
        }
    }
    val textHeight = paint.textSize * 1.14f
    Spacer(
        Modifier.fillMaxWidth().padding(bottom = 9.22.dp).height((textHeight / density).dp).drawWithCache {
            val width = paint.measureText(name) + 14.08f * density
            val left = size.width * .5f - width * .5f
            val sweep = width * 2.3f
            val shader = LinearGradient(
                left, 0f, left + sweep, sweep * .268f,
                intArrayOf(0xFFFFA954.toInt(), 0xFFFFE4A8.toInt(), 0xFFFFF5D8.toInt(),
                    0xFFFFFFFF.toInt(), 0xFFFFE8B9.toInt(), 0xFFFFA758.toInt()),
                floatArrayOf(.1f, .4f, .46f, .49f, .52f, .87f), Shader.TileMode.CLAMP,
            )
            val matrix = Matrix()
            val baseline = size.height * .5f - (paint.ascent() + paint.descent()) * .5f
            paint.shader = shader
            onDrawBehind {
                val t = ((clock.value - .594f) / .245f).coerceIn(0f, 1f)
                matrix.setTranslate(-width * 1.3f * .98f * (1f - t), 0f)
                shader.setLocalMatrix(matrix)
                drawContext.canvas.nativeCanvas.drawText(name, center.x, baseline, paint)
            }
        },
    )
}
