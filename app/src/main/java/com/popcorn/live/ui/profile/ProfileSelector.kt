package com.popcorn.live.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.R
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.user.AccountProfiles
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileTheme
import com.popcorn.live.user.ViewerProfile

private enum class Step { Picker, Name, Theme }

internal val CinemaFocus = Color(0xFFFFF4DD)
private val ProfileTheme.label: String
    get() = when (this) {
        ProfileTheme.PREMIERE -> "Première"
        ProfileTheme.NEON -> "Néon"
        ProfileTheme.ART_DECO -> "Art déco"
        ProfileTheme.COSMOS -> "Cosmos"
        ProfileTheme.WESTERN -> "Western"
        ProfileTheme.GIVRE -> "Givre"
    }

@Composable
internal fun ProfileSelector(
    account: AccountProfiles,
    onSelect: (AccountProfiles) -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    val profiles = account.profiles
    val historyIndex = if (account.hasLegacyHistory) profiles.size else -1
    val historyActive = account.owner == LibraryOwner.Legacy
    val firstProfile = profiles.isEmpty() && !account.hasLegacyHistory
    var step by rememberSaveable { mutableStateOf(if (firstProfile) Step.Name else Step.Picker) }
    var highlighted by rememberSaveable {
        mutableIntStateOf(if (historyActive) historyIndex else profiles.indexOf(account.selected).coerceAtLeast(0))
    }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val nameState = rememberSaveable { mutableStateOf("") }
    var name by nameState
    var theme by rememberSaveable { mutableStateOf(ProfileTheme.PREMIERE) }
    var previewLetter by remember { mutableStateOf('A') }

    fun showKeyboard(profile: ViewerProfile?) {
        editingId = profile?.id
        name = profile?.name.orEmpty()
        theme = profile?.theme ?: ProfileTheme.PREMIERE
        previewLetter = 'A'
        step = Step.Name
    }

    val canGoBack = when (step) {
        Step.Picker -> onDismiss != null
        Step.Name -> !firstProfile || name.isNotEmpty()
        Step.Theme -> true
    }
    BackHandler(enabled = canGoBack) {
        when (step) {
            Step.Picker -> onDismiss?.invoke()
            Step.Name -> if (!firstProfile) step = Step.Picker else name = name.dropLast(1)
            Step.Theme -> step = Step.Name
        }
    }

    val preview = profiles.getOrNull(highlighted)?.takeIf { step == Step.Picker }
    val historyHighlighted = step == Step.Picker && highlighted == historyIndex
    val letter = when {
        historyHighlighted -> 'H'
        step == Step.Picker -> preview?.name?.first() ?: '+'
        else -> name.firstOrNull() ?: previewLetter
    }
    val previewTheme = when {
        historyHighlighted -> ProfileTheme.ART_DECO
        step == Step.Picker -> preview?.theme ?: ProfileTheme.PREMIERE
        else -> theme
    }
    ProfileCinema(letter, previewTheme, name, canGoBack, typing = step == Step.Name) {
        key(step) {
            val entrance = remember { Animatable(0f) }
            LaunchedEffect(Unit) { entrance.animateTo(1f, tween(270, easing = PopcornMotion.Easing)) }
            Column(
                Modifier.offset(x = 76.dp, y = 120.dp).width(568.dp).heightIn(max = 535.dp)
                    .verticalScroll(rememberScrollState())
                    .graphicsLayer {
                        alpha = entrance.value
                        translationY = (1f - entrance.value) * 15.dp.toPx()
                    },
            ) {
                Text(
                    text = when (step) {
                        Step.Name -> "Ton prénom"
                        Step.Theme -> "Ton univers"
                        Step.Picker -> stringResource(R.string.profile_choose)
                    },
                    color = Color(0xFFFFFAF4),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 48.sp, lineHeight = 53.sp, letterSpacing = (-2.4).sp,
                    ),
                    modifier = Modifier.semantics { heading() },
                )
                when (step) {
                    Step.Name -> ProfileKeyboard(
                        nameState = nameState,
                        letter = letter,
                        theme = theme,
                        onPreview = { previewLetter = it },
                        onContinue = {
                            name = name.trimEnd(' ', '-', '’')
                            step = Step.Theme
                        },
                    )
                    Step.Theme -> {
                        Text(
                            "Choisis le décor de ton initiale, $name.",
                            color = Color(0xFFD5D1D6),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
                            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
                        )
                        ProfileChoices(
                            count = ProfileTheme.entries.size,
                            highlighted = theme.ordinal,
                            onHighlight = { theme = ProfileTheme.entries[it] },
                            onChoose = null,
                            onAction = {
                                val id = editingId
                                onSelect(if (id == null) account.create(name, theme) else account.edit(id, name, theme))
                            },
                            actionLabel = if (editingId == null) "Créer mon profil" else "Enregistrer",
                        ) { index, focused ->
                            val style = ProfileTheme.entries[index]
                            ProfileMedal(style.label, letter, style, focused, picker = false)
                        }
                    }
                    Step.Picker -> {
                        Spacer(Modifier.height(24.dp))
                        ProfileChoices(
                            count = minOf(profiles.size + 1, AccountProfiles.MAX_PROFILES) + if (account.hasLegacyHistory) 1 else 0,
                            highlighted = highlighted,
                            onHighlight = { highlighted = it },
                            onChoose = { index ->
                                val profile = profiles.getOrNull(index)
                                when {
                                    index == historyIndex && historyActive -> onDismiss?.invoke()
                                    index == historyIndex -> onSelect(account.copy(selectedId = null))
                                    profile == null -> showKeyboard(null)
                                    profile == account.selected -> onDismiss?.invoke()
                                    else -> onSelect(account.copy(selectedId = profile.id))
                                }
                            },
                            onAction = { showKeyboard(preview) },
                            actionLabel = if (preview == null) null else "Modifier le profil",
                        ) { index, focused ->
                            if (index == historyIndex) {
                                ProfileMedal(
                                    stringResource(R.string.profile_history), 'H', ProfileTheme.ART_DECO, focused,
                                    picker = true, active = historyActive,
                                )
                                return@ProfileChoices
                            }
                            val profile = profiles.getOrNull(index)
                            ProfileMedal(
                                profile?.name ?: "Ajouter", profile?.name?.first(), profile?.theme, focused,
                                picker = true, active = profile != null && profile == account.selected,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileChoices(
    count: Int,
    highlighted: Int,
    onHighlight: (Int) -> Unit,
    onChoose: ((Int) -> Unit)?,
    onAction: () -> Unit,
    actionLabel: String?,
    card: @Composable (Int, Boolean) -> Unit,
) {
    val cards = remember(count) { List(count) { FocusRequester() } }
    val action = if (actionLabel == null) FocusRequester.Cancel else remember { FocusRequester() }
    val picker = onChoose != null
    // Keep Edit reachable from either row, even with six profiles and local history.
    val columns = if (count > 6) 4 else 3
    LaunchedEffect(Unit) { cards[highlighted].requestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        for (start in 0 until count step columns) {
            val end = minOf(count, start + columns)
            val width = if (end - start == 4) 131.dp else 180.dp
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (index in start until end) {
                    var focused by remember { mutableStateOf(false) }
                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier.width(width).focusRequester(cards[index])
                            .focusProperties {
                                left = cards[if (index == start) end - 1 else index - 1]
                                right = cards[if (index == end - 1) start else index + 1]
                                up = cards.getOrNull(index - columns) ?: if (picker) action else FocusRequester.Cancel
                                down = cards.getOrNull(index + columns) ?: action
                            }
                            .onFocusChanged {
                                focused = it.isFocused
                                if (it.isFocused) onHighlight(index)
                            }
                            .clickable(interactionSource = null, indication = null, role = Role.Button) {
                                if (onChoose != null) onChoose(index) else action.requestFocus()
                            },
                    ) {
                        card(index, focused)
                    }
                }
            }
        }
    }
    if (actionLabel == null) return
    Spacer(Modifier.height(22.dp))
    ProfileButton(
        actionLabel, onAction,
        modifier = Modifier.focusRequester(action).focusProperties {
            up = cards[highlighted]
            down = FocusRequester.Cancel
        },
        edit = picker,
    )
}

@Composable
private fun ProfileMedal(
    label: String,
    letter: Char?,
    theme: ProfileTheme?,
    focused: Boolean,
    picker: Boolean,
    active: Boolean = false,
) {
    val size = if (picker) 132.dp else 120.dp
    val scale = animateFloatAsState(if (focused) 1.05f else 1f, tween(PopcornMotion.FOCUS_MILLIS))
    val activeLabel = stringResource(R.string.profile_active)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics { if (active) stateDescription = activeLabel },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
                .border(2.5.dp, if (focused) CinemaFocus else Color.Transparent, CircleShape)
                .padding(5.dp).width(size).aspectRatio(1f),
        ) {
            if (letter != null && theme != null) {
                ProfileInitial(letter, theme, Modifier.size(size))
            } else {
                Icon(
                    Icons.Rounded.Add, contentDescription = null, tint = Color.White,
                    modifier = Modifier.size(size).background(Color.White.copy(alpha = .09f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = .25f), CircleShape).padding(46.dp),
                )
            }
            if (active) {
                Icon(
                    Icons.Rounded.Check, contentDescription = null, tint = Color.Black,
                    modifier = Modifier.align(Alignment.BottomEnd).size(30.dp).background(CinemaFocus, CircleShape).padding(5.dp),
                )
            }
        }
        Text(
            text = label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = if (picker) 21.sp else 19.sp,
                lineHeight = 25.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (focused) Color.White else Color(0xFFDEDADD),
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
internal fun ProfileButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    edit: Boolean = false,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val ink = when {
        focused -> Color(0xFF1A110B)
        enabled -> Color(0xFFFFFAF4)
        else -> Color(0xFFB9B5B8)
    }
    val fill = when {
        focused -> CinemaFocus
        enabled -> Color.White.copy(alpha = .2f)
        else -> Color.White.copy(alpha = .09f)
    }
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).background(fill, RoundedCornerShape(32.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, interactionSource = null, indication = null, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (edit) Icon(Icons.Rounded.Edit, null, Modifier.size(21.dp), tint = ink)
        Text(label, color = ink, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 25.sp))
        if (!edit) Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(22.dp), tint = ink)
    }
}
