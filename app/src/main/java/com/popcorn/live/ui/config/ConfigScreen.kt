package com.popcorn.live.ui.config

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.popcorn.live.R
import com.popcorn.live.ui.components.CinemaMenuTicket
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.components.cinemaFocusRing
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
fun ConfigScreen(
    state: ConfigUiState,
    onChooseSubscription: (Subscription) -> Unit,
    onBaseUrlChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val service = state.subscription
    var lastChoice by rememberSaveable { mutableStateOf(Subscription.King365) }
    val kingFocus = remember { FocusRequester() }
    val xtreamFocus = remember { FocusRequester() }
    val firstField = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    var wasSaving by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val entrance = remember { Animatable(0f) }
    BackHandler(enabled = service != null && !state.isEditing) {
        if (!state.isCommitting) onCancel()
    }
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, tween(220, easing = PopcornMotion.Easing))
    }
    LaunchedEffect(service) {
        when {
            state.isSaving -> Unit
            service != null -> firstField.requestFocus()
            lastChoice == Subscription.King365 -> kingFocus.requestFocus()
            else -> xtreamFocus.requestFocus()
        }
    }
    LaunchedEffect(state.isSaving, state.isCommitting, state.errorMessage, state.canSave) {
        if (state.isSaving && !state.isCommitting) cancelFocus.requestFocus()
        if ((wasSaving || state.errorMessage != null) && state.canSave) saveFocus.requestFocus()
        wasSaving = state.isSaving
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val context = LocalContext.current
        val backdrop = remember(context) {
            ImageRequest.Builder(context)
                .data(R.drawable.connection_cinema)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
        }
        var ready by remember { mutableStateOf(false) }
        val light = animateFloatAsState(
            targetValue = if (ready) 1f else 0f,
            animationSpec = tween(420, easing = PopcornMotion.Easing),
        )
        AsyncImage(
            model = backdrop,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { ready = true },
            modifier = Modifier.matchParentSize().drawWithContent {
                drawContent()
                if (light.value < 1f) drawRect(Color.Black, alpha = 1f - light.value)
            },
        )
        Column(
            modifier = Modifier
                .padding(start = maxWidth * .07f - CinemaStyle.FocusPadding)
                .width(maxWidth * (if (service == null) .41f else .40f))
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(top = maxHeight * .076f, bottom = 32.dp)
                .graphicsLayer {
                    alpha = .55f + .45f * entrance.value
                    translationY = PopcornMotion.CONTROLS_OFFSET_DP.dp.toPx() * (1f - entrance.value)
                },
        ) {
            val alignStart = Modifier.padding(start = CinemaStyle.FocusPadding)
            PopcornBrand(alignStart.width(218.dp).height(68.dp))
            Spacer(Modifier.height(24.dp))
            Text(
                text = when {
                    state.isEditing -> "Connexion"
                    service == Subscription.King365 -> "King365"
                    service == Subscription.XtreamCodes -> "Xtream Codes"
                    else -> "Bienvenue"
                },
                color = TextPrimary,
                style = CinemaStyle.Title,
                modifier = alignStart.semantics { heading() },
            )
            Text(
                text = when {
                    state.isEditing -> "Modifie tes accès Xtream."
                    service == null -> "Choisis ton abonnement."
                    service == Subscription.XtreamCodes -> "Utilise l’URL fournie avec ton abonnement."
                    state.king365Available -> "Popcorn trouve le serveur pour toi."
                    else -> "King365 n’est pas configuré dans cette version."
                },
                color = TextSecondary,
                style = CinemaStyle.Instruction,
                modifier = alignStart,
            )
            Spacer(Modifier.height(26.dp))
            if (service == null) {
                val ticket = Modifier.fillMaxWidth().heightIn(min = 110.dp)
                CinemaMenuTicket(
                    "King365", "Identifiant et mot de passe", R.drawable.ic_connection_crown,
                    onClick = {
                        lastChoice = Subscription.King365
                        onChooseSubscription(Subscription.King365)
                    },
                    modifier = ticket.focusRequester(kingFocus),
                    trailingStub = true,
                )
                Spacer(Modifier.height(14.dp))
                CinemaMenuTicket(
                    "Xtream Codes", "URL du serveur et identifiants", R.drawable.ic_connection_server,
                    onClick = {
                        lastChoice = Subscription.XtreamCodes
                        onChooseSubscription(Subscription.XtreamCodes)
                    },
                    modifier = ticket.focusRequester(xtreamFocus),
                    trailingStub = true,
                )
                return@Column
            }
            if (service == Subscription.XtreamCodes) {
                ConfigTextField(
                    value = state.baseUrl,
                    label = "URL du serveur",
                    icon = { Icon(painterResource(R.drawable.ic_connection_server), contentDescription = null) },
                    keyboardType = KeyboardType.Uri,
                    onValueChanged = onBaseUrlChanged,
                    readOnly = state.isSaving,
                    modifier = Modifier.focusRequester(firstField),
                )
                Spacer(Modifier.height(8.dp))
            }
            ConfigTextField(
                value = state.username,
                label = "Identifiant",
                icon = { Icon(painterResource(R.drawable.ic_person), contentDescription = null) },
                keyboardType = KeyboardType.Text,
                onValueChanged = onUsernameChanged,
                readOnly = state.isSaving,
                modifier = if (service == Subscription.King365) Modifier.focusRequester(firstField) else Modifier,
            )
            Spacer(Modifier.height(8.dp))
            ConfigTextField(
                value = state.password,
                label = "Mot de passe",
                icon = { Icon(painterResource(R.drawable.ic_lock), contentDescription = null) },
                keyboardType = KeyboardType.Password,
                password = true,
                keyboardActions = KeyboardActions(onDone = {
                    keyboard?.hide()
                    if (state.canSave) saveFocus.requestFocus()
                }),
                onValueChanged = onPasswordChanged,
                readOnly = state.isSaving,
            )
            state.errorMessage?.let { errorMessage ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errorMessage,
                    color = Color(0xFFFFB4AB),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = alignStart.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Spacer(Modifier.height(16.dp))
            SaveButton(
                label = if (state.isEditing) "Enregistrer" else "Se connecter",
                enabled = state.canSave,
                isSaving = state.isSaving,
                isCommitting = state.isCommitting,
                onSave = {
                    keyboard?.hide()
                    onSave()
                },
                modifier = Modifier.focusRequester(saveFocus),
            )
            if (state.isEditing || state.isSaving) {
                Spacer(Modifier.height(8.dp))
                TvActionButton(
                    label = "Annuler",
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth().focusRequester(cancelFocus),
                    enabled = !state.isCommitting,
                )
            } else {
                Spacer(Modifier.height(12.dp))
                val interaction = remember { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                val ink = if (focused) CinemaFocus else TextSecondary
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = alignStart.border(1.5.dp, if (focused) CinemaFocus else Color.Transparent, CinemaStyle.Shape)
                        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onCancel)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_settings_back), null, Modifier.size(22.dp), tint = ink)
                    Text("Changer d’abonnement", color = ink, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

@Composable
private fun ConfigTextField(
    value: String,
    label: String,
    icon: @Composable () -> Unit,
    keyboardType: KeyboardType,
    onValueChanged: (String) -> Unit,
    readOnly: Boolean,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // On Fire OS, focusing an editable field immediately opens the system keyboard.
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(focused, editing) {
        if (!focused) editing = false
        else if (editing) keyboard?.show()
    }
    val textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 24.sp)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChanged,
        leadingIcon = icon,
        placeholder = { Text(label, style = textStyle) },
        interactionSource = interaction,
        singleLine = true,
        readOnly = readOnly || !editing,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = if (password) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = keyboardActions,
        textStyle = textStyle,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = FocusText,
            unfocusedTextColor = TextPrimary,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            cursorColor = FocusText,
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = CinemaStyle.Outline,
            focusedLeadingIconColor = FocusText,
            unfocusedLeadingIconColor = TextPrimary,
            focusedPlaceholderColor = FocusText,
            unfocusedPlaceholderColor = TextPrimary,
        ),
        shape = CinemaStyle.Shape,
        modifier = modifier.fillMaxWidth()
            .cinemaFocusRing(focused)
            .heightIn(min = CinemaStyle.ActionHeight)
            // Switch the surface with the text to keep contrast during rapid D-pad moves.
            .background(if (focused) CinemaFocus else CinemaStyle.Glass, CinemaStyle.Shape)
            .semantics { contentDescription = label }
            .focusProperties { canFocus = !readOnly }
            .onPreviewKeyEvent { event ->
                if (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter) {
                    if (event.type == KeyEventType.KeyUp && !readOnly) {
                        if (editing) keyboard?.show() else editing = true
                    }
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                    Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                    else -> false
                }
            },
    )
}

@Composable
private fun SaveButton(
    label: String,
    enabled: Boolean,
    isSaving: Boolean,
    isCommitting: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val active = enabled && !isSaving
    val background = when {
        focused && active -> CinemaFocus
        active -> Color.White.copy(alpha = .32f)
        else -> Color.White.copy(alpha = .18f)
    }
    val contentColor = if (focused && active) FocusText else TextPrimary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinemaStyle.FocusPadding)
            .heightIn(min = CinemaStyle.ActionHeight)
            .background(background, CircleShape)
            .clickable(
                enabled = active,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onSave,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (isSaving) {
            CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = when {
                isCommitting -> "Enregistrement…"
                isSaving -> "Vérification de la connexion…"
                else -> label
            },
            color = contentColor,
            style = CinemaStyle.ActionLabel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (!isSaving) {
            Icon(
                painterResource(R.drawable.ic_arrow_forward),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
