package com.popcorn.live.ui.onboarding

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun Grid(
    count: Int,
    columns: Int,
    height: Dp,
    gap: Dp = 17.66.dp,
    rowGap: Dp = gap,
    first: Int = 2,
    cell: @Composable (Int, Modifier) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(rowGap)) {
        for (start in 0 until count step columns) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
                repeat(columns) { column ->
                    val index = start + column
                    val tile = Modifier.weight(1f).height(height)
                    if (index < count) cell(index, tile.premiereEnter(first + index))
                    else Spacer(tile)
                }
            }
        }
    }
}

@Composable
internal fun PremiereControls.Profile(draft: Premiere) {
    Frame("name", Modifier.fillMaxWidth().height(87.68.dp).premiereEnter(2)) {
        Row(
            Modifier.fillMaxSize().background(Color(0x10FFFFFF)).padding(horizontal = 25.6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(50.56.dp).clipToBounds().border(2.dp, Color(0x75F4DBAB)), Alignment.Center) {
                PremiereDecor(draft.theme, Modifier.fillMaxSize())
                val name = draft.name.ifBlank { "?" }
                val initial = name.substring(0, name.offsetByCodePoints(0, 1)).uppercase(Locale.FRENCH)
                PremiereText(initial, 30.72f, color = Color(0xFFFFF1D2), shadow = Shadow(Color.Black, blurRadius = 5f))
            }
            PremiereText(
                draft.name, 34.56f, Modifier.weight(1f).padding(horizontal = 19.2.dp),
                tracking = -.04f, minSize = 25.56f,
            )
            PremiereIcon("pen", 23.8.dp, PremiereGold)
            PremiereText("Modifier", 19.97f, Modifier.padding(start = 9.dp), PremiereGold)
        }
    }
    Grid(PremiereOptions.themeNames.size, 3, 122.24.dp, first = 3) { i, modifier ->
        Tile(
            "theme:$i", PremiereOptions.themeNames[i], modifier, TileKind.Theme, i,
            mark = if (draft.theme == i) "check" else null,
        )
    }
}

internal fun Premiere.preference(index: Int): String {
    val choices = PremiereOptions.prefChoices[index]
    return choices.getOrNull(prefs.getOrNull(index) ?: 0) ?: choices.first()
}

@Composable
internal fun PremiereControls.Preferences(draft: Premiere) {
    Grid(PremiereOptions.prefNames.size, 2, 108.03.dp, gap = 17.28.dp) { i, modifier ->
        Frame("pref:$i", modifier) {
            Column(
                Modifier.fillMaxSize().drawWithCache {
                    val glass = size.linearGradient(115.0, 0f to Color(0x13FFFFFF), 1f to Color(0x09FFFFFF))
                    onDrawBehind { drawRect(glass) }
                }.padding(start = 21.76.dp, end = 46.dp),
                Arrangement.spacedBy(5.63.dp, Alignment.CenterVertically),
            ) {
                PremiereText(PremiereOptions.prefNames[i], 18.56f, color = PremiereSoft, weight = FontWeight.Normal)
                PremiereText(draft.preference(i), 26.75f, tracking = -.032f, height = 1.1f, minSize = 20.25f)
            }
            PremiereIcon("next", 23.8.dp, Color(0xFFFCE0AC), modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp))
        }
    }
}

private val interestIcons = listOf("cinema", "series", "trophy", "globe", "tv", "kite", "spark", "smile", "note")

// Never label unrelated posters as a specific genre. Keep one use per URL.
private fun matchingPosters(labels: List<String>, page: PremierePage): List<String?> {
    val used = mutableSetOf<String>()
    return labels.map { label ->
        if (label == "Sport") return@map null
        page.titles.firstOrNull {
            !it.posterUrl.isNullOrBlank() && it.posterUrl !in used &&
                it.premiereMatches(label, page.categories[it.kind to it.categoryId])
        }?.posterUrl?.also { used.add(it) }
    }
}

@Composable
internal fun PremiereControls.TasteGrid(page: PremierePage) {
    val interests = page.step == "interests"
    val labels = if (interests) PremiereOptions.interests else PremiereOptions.genres
    val posters by produceState<List<String?>>(emptyList(), labels, page.titles, page.categories) {
        value = withContext(Dispatchers.Default) { matchingPosters(labels, page) }
    }
    Grid(labels.size, if (interests) 3 else 4, 119.04.dp) { i, modifier ->
        val label = labels[i]
        val mark = when {
            interests -> if (label in page.draft.interests) "check" else null
            page.draft.genres[label] == -1 -> "no"
            page.draft.genres[label] == 2 -> "adore"
            page.draft.genres[label] == 1 -> "more"
            else -> null
        }
        Tile(
            if (interests) "like:$i" else "genre:$i", label, modifier, TileKind.Taste, i,
            poster = posters.getOrNull(i), mark = mark, leading = if (interests) interestIcons[i] else null,
            sport = if (label == "Sport") 0 else null,
        )
    }
}

internal fun Premiere.followedTeams() = sports.flatMap { clubs[it].orEmpty() }

@Composable
internal fun PremiereControls.Sports(draft: Premiere) {
    Grid(PremiereOptions.sports.size, 3, 111.36.dp) { i, modifier ->
        Tile(
            "sport:$i", PremiereOptions.sports[i], modifier, TileKind.Sport, i,
            sport = i, mark = if (i in draft.sports) "check" else null, count = draft.clubs[i].orEmpty().size,
        )
    }
    val teams = draft.followedTeams()
    val summary = teams.take(3).joinToString(" · ").ifBlank { "Mes sports et mes favoris" } +
        if (teams.size > 3) " +${teams.size - 3}" else ""
    Action(
        "follows", summary, PremiereStyle.Secondary,
        Modifier.fillMaxWidth(), leading = "trophy", trailing = "next",
    )
}

@Composable
internal fun PremiereControls.Channels(page: PremierePage) {
    if (page.channels.isEmpty()) {
        EmptyGrid(page.loading, "Aucune chaîne disponible pour le moment.")
        return
    }
    Grid(page.channels.size.coerceAtMost(12), 4, 120.32.dp, gap = 16.9.dp) { i, modifier ->
        val channel = page.channels[i]
        val number = page.draft.channels.indexOf(channel.streamId) + 1
        val name = catalogDisplayTitle(channel.name)
        val ink = Color(0xFF111421)
        Frame("channel:$i", modifier, PremiereStyle.Station, picked = number > 0) {
            val backdrop = if (number > 0) Modifier.background(Color(0xFFFFEDC9))
            else Modifier.drawWithCache {
                val gradient = size.linearGradient(115.0, 0f to Color(0xFFECECF1), 1f to Color(0xFFC8CBD3))
                onDrawBehind { drawRect(gradient) }
            }
            Column(
                Modifier.fillMaxSize().then(backdrop).padding(horizontal = 14.dp),
                Arrangement.spacedBy(8.58.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                ChannelLogo(
                    name, channel.streamIcon, Modifier.size(190.dp, 44.8.dp),
                    cornerRadius = 0.dp, contentPadding = 0.dp, framed = false,
                    fallbackStyle = MaterialTheme.typography.titleLarge.copy(fontSize = 31.36.sp, color = ink),
                )
                PremiereText(name, 15.23f, color = ink, weight = FontWeight.Medium, minSize = 13.23f)
            }
            if (number > 0) Badge(null, number, station = true)
        }
    }
}

@Composable
internal fun PremiereControls.Casting(page: PremierePage) {
    if (page.titles.isEmpty()) {
        EmptyGrid(page.loading, "Aucun titre disponible pour cette sélection. Reviens aux genres ou passe cette étape.")
        return
    }
    Grid(page.titles.size.coerceAtMost(12), 6, 180.61.dp, gap = 19.2.dp, rowGap = 15.74.dp) { i, modifier ->
        val item = page.titles[i]
        val id = item.premiereId()
        Tile(
            "film:$id", catalogDisplayTitle(item.name), modifier, TileKind.Cast, i,
            poster = item.posterUrl, mark = page.draft.ratings[id],
        )
    }
}

@Composable
private fun EmptyGrid(loading: Boolean, empty: String) {
    PremiereText(
        if (loading) "Chargement du catalogue…" else empty, 22f,
        Modifier.premiereEnter(2), PremiereSoft, FontWeight.Normal, lines = 2,
    )
}

private enum class TileKind { Theme, Taste, Sport, Cast }

private val markLabels = mapOf(
    "adore" to "J’adore", "more" to "J’aime", "no" to "Masqué", "love" to "Coup de cœur",
    "wish" to "À voir", "seen" to "Déjà vu", "less" to "Moins comme ça",
)

@Composable
private fun PremiereControls.Tile(
    command: String,
    title: String,
    modifier: Modifier,
    kind: TileKind,
    index: Int,
    poster: String? = null,
    leading: String? = null,
    mark: String? = null,
    count: Int = 0,
    sport: Int? = null,
) {
    val cast = kind == TileKind.Cast
    val picked = mark != null && mark != "no"
    val description = markLabels[mark]
    val zoom = animateFloatAsState(
        if (focused == command) 1.074f else 1f,
        tween(1500, easing = CubicBezierEasing(.19f, .62f, .22f, 1f)), label = "poster",
    )
    Frame(command, modifier.semantics { if (description != null) stateDescription = description }, picked = picked) {
        Box(Modifier.fillMaxSize().clipToBounds().background(Color(0xFF1B2233))) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom.value
                    scaleY = zoom.value
                    colorFilter = if (mark == "no") mutedImage else null
                }.veil(kind),
            ) {
                val theme = index % PremiereOptions.themeNames.size
                when {
                    sport != null -> PremiereSportArt(sport)
                    poster.isNullOrBlank() -> PremiereDecor(theme, Modifier.fillMaxSize())
                    else -> SubcomposeAsyncImage(
                        poster, null, Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, if (cast) -.5f else -.2f),
                        error = { PremiereDecor(theme, Modifier.fillMaxSize()) },
                    )
                }
            }
            val color = if (picked) Color(0xFFFFE2AE) else PremiereInk
            Row(
                Modifier.align(Alignment.BottomStart).padding(
                    horizontal = if (cast) 11.39.dp else 17.92.dp, vertical = if (cast) 10.75.dp else 15.74.dp,
                ),
                Arrangement.spacedBy(9.86.dp), Alignment.CenterVertically,
            ) {
                if (leading != null) PremiereIcon(leading, 27.dp, color)
                PremiereText(
                    title, if (cast) 18.56f else 25.47f, color = color, tracking = if (cast) -.02f else -.037f,
                    height = 1.09f, lines = if (cast) 2 else 1, minSize = if (cast) 16.06f else 22.47f,
                    shadow = if (cast) Shadow(Color(0x99000000), Offset(0f, 1.5f), 4.64f) else null,
                )
            }
            if (mark != null) Badge(mark, count, cast)
        }
    }
}

private val mutedImage = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(
        .098f, .329f, .033f, 0f, 0f,
        .098f, .329f, .033f, 0f, 0f,
        .098f, .329f, .033f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )),
)

private fun Modifier.veil(kind: TileKind) = drawWithCache {
    val shadow = when (kind) {
        TileKind.Theme -> size.linearGradient(4.0, 0f to Color(0xED080719), .69f to Color.Transparent)
        TileKind.Cast -> Brush.verticalGradient(
            .49f to Color.Transparent, .78f to Color(0x8C0C0D16), 1f to Color(0xF7080914),
        )
        TileKind.Sport -> size.linearGradient(
            20.0, 0f to Color(0xCB080B17), .48f to Color(0x33070B15), .72f to Color.Transparent,
        )
        TileKind.Taste -> size.linearGradient(
            7.0, 0f to Color(0xEB060812), .55f to Color(0x61080A17), .9f to Color(0x08050917),
        )
    }
    val side = size.linearGradient(95.0, 0f to Color(0x5C07101C), .74f to Color.Transparent)
    onDrawWithContent {
        drawContent()
        if (kind == TileKind.Taste) drawRect(side)
        drawRect(shadow)
    }
}

@Composable
private fun BoxScope.Badge(mark: String?, number: Int, cast: Boolean = false, station: Boolean = false) {
    val color = if (mark == "no") PremiereInk else Color(0xFF281B0D)
    val size = if (station) 28.16.dp else 31.74.dp
    val edge = if (station) 6.14.dp else if (cast) 6.91.dp else 9.99.dp
    val font = if (station) 15.87f else if (cast) 15.23f else 16.51f
    Row(
        Modifier.align(Alignment.TopEnd).padding(edge).defaultMinSize(size, size)
            .background(if (mark == "no") Color(0xFF232534) else PremiereGold)
            .padding(horizontal = 7.55.dp, vertical = 3.84.dp),
        Arrangement.spacedBy(4.1.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        val icon = when (mark) {
            "adore", "love", "more" -> "heart"
            "wish" -> "more"
            "no" -> "hide"
            "seen", "check" -> "check"
            "less" -> "less"
            else -> null
        }
        if (icon != null) repeat(if (mark == "adore") 2 else 1) {
            PremiereIcon(icon, (font * 1.19f).dp, color, filled = mark == "adore" || mark == "love")
        }
        if (number > 0) PremiereText(number.toString(), font, color = color, weight = FontWeight.Bold)
    }
}
