package com.popcorn.live.ui.config

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.AccentDeep
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
fun ConfigScreen(
    state: ConfigUiState,
    onBaseUrlChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val serverFocus = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    var wasSaving by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(enabled = state.isSaving && !state.isEditing) {
        if (!state.isCommitting) onCancel()
    }
    LaunchedEffect(Unit) {
        if (!state.isSaving) serverFocus.requestFocus()
    }
    LaunchedEffect(state.isSaving, state.isCommitting, state.errorMessage, state.canSave) {
        if (state.isSaving && !state.isCommitting) cancelFocus.requestFocus()
        if ((wasSaving || state.errorMessage != null) && state.canSave) saveFocus.requestFocus()
        wasSaving = state.isSaving
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(CatalogBackground)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SurfaceLow.copy(alpha = 0.88f))
                .border(BorderStroke(1.dp, OutlineGhost), RoundedCornerShape(22.dp))
                .padding(24.dp),
        ) {
            PopcornBrand(Modifier.width(152.dp).height(64.dp))
            Text(
                text = if (state.isEditing) "Modifier la connexion Xtream" else "Connexion Xtream",
                color = TextSecondary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            ConfigTextField(
                value = state.baseUrl,
                label = "URL du serveur",
                placeholder = "https://example.com:8080",
                keyboardType = KeyboardType.Uri,
                onValueChanged = onBaseUrlChanged,
                readOnly = state.isSaving,
                modifier = Modifier.focusRequester(serverFocus),
            )
            ConfigTextField(
                value = state.username,
                label = "Identifiant",
                placeholder = "Identifiant Xtream",
                keyboardType = KeyboardType.Text,
                onValueChanged = onUsernameChanged,
                readOnly = state.isSaving,
            )
            ConfigTextField(
                value = state.password,
                label = "Mot de passe",
                placeholder = "Mot de passe Xtream",
                keyboardType = KeyboardType.Password,
                password = true,
                onValueChanged = onPasswordChanged,
                readOnly = state.isSaving,
            )
            state.errorMessage?.let { errorMessage ->
                Text(
                    text = errorMessage,
                    color = Accent,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            SaveButton(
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
                TvActionButton(
                    label = "Annuler",
                    onClick = onCancel,
                    modifier = Modifier.focusRequester(cancelFocus),
                    enabled = !state.isCommitting,
                )
            }
        }
    }
}

@Composable
private fun ConfigTextField(
    value: String,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType,
    onValueChanged: (String) -> Unit,
    readOnly: Boolean,
    modifier: Modifier = Modifier,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChanged,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        readOnly = readOnly,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedContainerColor = SurfaceHigh,
            unfocusedContainerColor = SurfaceHigh.copy(alpha = 0.84f),
            cursorColor = Accent,
            focusedBorderColor = FocusSurface,
            unfocusedBorderColor = OutlineGhost,
            focusedLabelColor = Accent,
            unfocusedLabelColor = TextSecondary,
            focusedPlaceholderColor = TextSecondary,
            unfocusedPlaceholderColor = TextSecondary,
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().focusProperties { canFocus = !readOnly },
    )
}

@Composable
private fun SaveButton(
    enabled: Boolean,
    isSaving: Boolean,
    isCommitting: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = CircleShape
    val active = enabled && !isSaving
    val background = if (active) AccentDeep else SurfaceHigh.copy(alpha = 0.68f)
    val contentColor = if (active) TextPrimary else TextSecondary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .heightIn(min = 40.dp)
            .clickable(
                enabled = active,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onSave,
            )
            .focusable(enabled = active, interactionSource = interactionSource)
            .padding(vertical = 3.dp)
            .background(background, shape)
            .border(1.5.dp, if (focused && active) FocusSurface else Color.Transparent, shape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        if (isSaving) {
            CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .height(20.dp)
                    .width(20.dp),
            )
        }
        Text(
            text = when {
                isCommitting -> "Enregistrement…"
                isSaving -> "Vérification de la connexion…"
                else -> "Vérifier et enregistrer"
            },
            color = contentColor,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
