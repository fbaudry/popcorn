package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MovieDetails
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

@Composable
internal fun MovieDetailsScreen(
    movie: MediaItem,
    isFavorite: Boolean,
    progress: PlaybackProgress? = null,
    details: MovieDetails? = null,
    isLoading: Boolean = false,
    error: String? = null,
    onPlay: (fromBeginning: Boolean) -> Unit,
    onFavoriteToggled: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    posterOrigin: Rect? = null,
    onOpened: () -> Unit = {},
    watched: Boolean = false,
    versions: List<MediaItem> = emptyList(),
    versionProgress: Map<String, PlaybackProgress> = emptyMap(),
    onChangeVersion: (MediaItem) -> Unit = {},
    onOpenVersions: () -> Unit = {},
    showVersions: Boolean = false,
    onCloseVersions: () -> Unit = {},
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
) {
    val opening = remember(movie.id) { Animatable(if (posterOrigin == null) 1f else 0f) }
    LaunchedEffect(opening) {
        if (posterOrigin != null) {
            opening.animateTo(1f, tween(PopcornMotion.MOVIE_OPEN_MILLIS, easing = CubicBezierEasing(.35f, .05f, .16f, 1f)))
            onOpened()
        }
    }
    val enriched = details?.takeIf { it.movie.id == movie.id }
    val display = enriched?.movie ?: movie
    val hasVersions = versions.any { it.id != movie.id }
    var returnToVersions by remember(movie.id) { mutableStateOf(false) }
    if (showVersions && versions.isNotEmpty()) {
        MovieVersionMenu(
            movie, versions, versionProgress, onChangeVersion,
            onBack = {
                returnToVersions = true
                onCloseVersions()
            },
            selectedId = movie.id,
            backdropUrl = enriched?.backdropUrl,
            loadFocusDetails = loadFocusDetails,
        )
        return
    }

    // The details title may have lost the edition tags of the selected catalogue entry.
    val releaseDate = display.releaseDate ?: movie.releaseDate
    val presentation = mediaTitlePresentation(movie.name, releaseDate)
    val labels = presentation.versionLabels.ifEmpty {
        mediaTitlePresentation(display.name, releaseDate).versionLabels
    }
    val title = if (releaseDate == null) presentation.movieTitleWithoutYear() else presentation.title
    val version = listOfNotNull(
        movieDubLabel(labels),
        movieDeclaration(labels),
    ).joinToString("  ·  ").ifEmpty { "Version non précisée" }
    val plot = (display.plot ?: movie.plot)?.takeIf(String::isNotBlank)
    val hasSynopsis = plot != null || enriched?.cast != null || enriched?.director != null
    val resume = movie.movieResume(progress)
    val duration = movieRuntimeMillis(resume, enriched?.durationMillis)
    val metadata = listOfNotNull(
        catalogMetadataLabel(releaseDate ?: presentation.movieYear(), display.rating ?: movie.rating).takeIf(String::isNotBlank),
        (display.genre ?: movie.genre)?.takeIf(String::isNotBlank),
        duration?.let(::movieTimeLabel),
    ).joinToString("   ·   ")
    var showSynopsis by remember(movie.id) { mutableStateOf(false) }
    var returnToSynopsis by remember(movie.id) { mutableStateOf(false) }
    var fromBeginning by rememberSaveable(movie.id) { mutableStateOf(false) }
    val playFocus = remember { FocusRequester() }
    val restartFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val synopsisFocus = remember { FocusRequester() }
    val versionsFocus = remember { FocusRequester() }
    val listFocus = remember { FocusRequester() }
    val favoriteScale = remember { Animatable(1f) }
    var previousFavorite by remember { mutableStateOf(isFavorite) }
    LaunchedEffect(isFavorite) {
        if (previousFavorite == isFavorite) return@LaunchedEffect
        previousFavorite = isFavorite
        favoriteScale.snapTo(.62f)
        favoriteScale.animateTo(1f, keyframes {
            durationMillis = PopcornMotion.FAVORITE_MILLIS
            1.15f at 155
        })
    }
    fun closeSynopsis() {
        showSynopsis = false
        returnToSynopsis = true
    }
    BackHandler { if (showSynopsis) closeSynopsis() else onBack() }
    Box(Modifier.fillMaxSize()) {
        // Crop the backdrop, never stretch the poster or move the focus targets.
        Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = (opening.value * 4f).coerceAtMost(1f)
        }.drawWithContent {
            if (posterOrigin == null || opening.value >= 1f) {
                drawContent()
            } else {
                val frame = lerp(posterOrigin, Rect(Offset.Zero, size), opening.value)
                val zoom = maxOf(frame.width / size.width, frame.height / size.height)
                clipRect(frame.left, frame.top, frame.right, frame.bottom) {
                    translate(frame.right - size.width * zoom, frame.top) {
                        scale(zoom, Offset.Zero) { this@drawWithContent.drawContent() }
                    }
                }
            }
        }) {
            MovieArtwork(enriched?.backdropUrl, display.posterUrl ?: movie.posterUrl)
        }
        if (showSynopsis) {
            MediaSynopsis(title, plot, ::closeSynopsis, enriched?.director, enriched?.cast)
            return@Box
        }
        // Late metadata and progress updates must never steal the remote's focus.
        LaunchedEffect(movie.id) {
            when {
                returnToSynopsis && hasSynopsis -> synopsisFocus
                returnToVersions && hasVersions -> versionsFocus
                fromBeginning && resume != null -> restartFocus
                else -> playFocus
            }.requestFocus()
            returnToSynopsis = false
            returnToVersions = false
            fromBeginning = false
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 62.dp, vertical = 36.dp).graphicsLayer {
            alpha = ((opening.value - .4f) / .6f).coerceIn(0f, 1f)
            translationY = (1f - alpha) * 10.dp.toPx()
        }) {
            MovieAction(
                "Retour", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onBack,
                Modifier.focusRequester(backFocus).focusProperties { down = playFocus },
            )
            Column(
                Modifier.weight(1f).fillMaxWidth(.54f),
                verticalArrangement = Arrangement.spacedBy(15.dp, Alignment.CenterVertically),
            ) {
                if (metadata.isNotBlank()) {
                    Text(
                        metadata, color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    title, color = TextPrimary, style = MaterialTheme.typography.displayMedium,
                    fontSize = if (title.length > 32) 32.sp else 36.sp, lineHeight = 40.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                val description = when {
                    error != null -> error
                    plot != null -> plot
                    isLoading -> "Chargement des détails…"
                    else -> null
                }
                if (description != null) {
                    Text(
                        description, color = TextPrimary, style = MaterialTheme.typography.bodyLarge,
                        fontSize = 18.sp, lineHeight = 25.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).fillMaxWidth(.7f),
                    )
                }
                Text(
                    version, color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (description == null && resume == null) {
                    Text("Pistes audio à vérifier dans le lecteur.", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                }
                if (resume != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                        if (duration != null) {
                            MovieProgressLine(resume.copy(durationMillis = duration), Modifier.fillMaxWidth(.44f))
                        }
                        val position = movieTimeLabel(resume.positionMillis)
                        Text(
                            if (duration != null) "$position sur ${movieTimeLabel(duration)}" else "Reprise à $position",
                            color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Reserve the secondary row even while the full synopsis is still loading.
            val firstColumn = if (LocalDensity.current.fontScale > 1.1f) 344.dp else 286.dp
            val lowerLeft = if (hasVersions) versionsFocus else listFocus
            Row {
                MovieAction(
                    when {
                        resume != null -> "Reprendre à ${movieTimeLabel(resume.positionMillis)}"
                        watched -> "Revoir"
                        else -> "Lire"
                    },
                    Icons.Rounded.PlayArrow, { onPlay(false) },
                    Modifier.width(firstColumn).focusRequester(playFocus).focusProperties {
                        up = backFocus
                        down = lowerLeft
                    },
                )
                if (resume != null) {
                    MovieAction(
                        "Depuis le début", Icons.Rounded.Refresh,
                        {
                            fromBeginning = true
                            onPlay(true)
                        },
                        Modifier.focusRequester(restartFocus).focusProperties {
                            up = backFocus
                            down = listFocus
                        },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row {
                if (hasVersions) {
                    MovieAction(
                        "Changer de version", Icons.AutoMirrored.Rounded.List, onOpenVersions,
                        Modifier.width(firstColumn).focusRequester(versionsFocus).focusProperties { up = playFocus },
                    )
                }
                MovieAction(
                    "Ma liste", if (isFavorite) Icons.Rounded.Check else Icons.Rounded.Add, onFavoriteToggled,
                    Modifier.focusRequester(listFocus).focusProperties {
                        up = if (hasVersions && resume != null) restartFocus else playFocus
                    },
                    description = if (isFavorite) "Retirer de ma liste" else "Ajouter à ma liste",
                    iconModifier = Modifier.graphicsLayer {
                        scaleX = favoriteScale.value
                        scaleY = favoriteScale.value
                        rotationZ = -18f * ((1f - scaleX) / .38f).coerceAtLeast(0f)
                    },
                )
            }
            Row(Modifier.height(54.dp)) {
                if (hasSynopsis) {
                    MovieAction(
                        "Synopsis et équipe", Icons.Rounded.Info, { showSynopsis = true },
                        Modifier.width(firstColumn).focusRequester(synopsisFocus).focusProperties { up = lowerLeft },
                    )
                }
                if (error != null) {
                    MovieAction(
                        "Réessayer", Icons.Rounded.Refresh,
                        {
                            playFocus.requestFocus()
                            onRetry()
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun MovieAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = label,
    iconModifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.height(50.dp).onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, interactionSource = null, indication = null, onClick = onClick)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(38.dp).background(if (focused) CinemaFocus else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, iconModifier.size(24.dp), tint = if (focused) FocusText else TextPrimary)
        }
        Text(
            label, Modifier.clearAndSetSemantics { }, color = TextPrimary,
            style = MaterialTheme.typography.titleLarge, fontSize = 18.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
