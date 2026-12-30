package com.popcorn.live.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.popcorn.live.BuildConfig
import com.popcorn.live.R
import com.popcorn.live.ui.components.CinemaButton
import com.popcorn.live.ui.components.CinemaDialog
import com.popcorn.live.ui.components.CinemaMenuTicket
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.update.AppUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val CinemaShade = Brush.horizontalGradient(
    0f to Color(0xFF060509), .33f to Color(0xCC060509), .71f to Color.Transparent,
)

@Composable
internal fun SettingsScreen(
    onManageProfiles: () -> Unit,
    onPremiere: (() -> Unit)? = null,
    profileName: String?,
    popcornCategories: Boolean,
    onCategoriesChanged: (Boolean) -> Unit,
    updates: AppUpdates,
    onUpdateOpened: () -> Unit,
    onSignOut: suspend () -> Unit,
    onBack: () -> Unit,
) {
    CinemaDialog(onDismissRequest = onBack) {
        val profiles = remember { FocusRequester() }
        val categoriesFocus = remember { FocusRequester() }
        var choosingCategories by remember { mutableStateOf(false) }
        val updateFocus = remember { FocusRequester() }
        var updating by remember { mutableStateOf(false) }
        var confirming by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { profiles.requestFocus() }

        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val width = maxWidth
            val ring = CinemaStyle.FocusPadding
            AsyncImage(
                model = R.drawable.connection_cinema,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Spacer(Modifier.matchParentSize().background(CinemaShade))
            Column(
                modifier = Modifier.padding(start = width * .07f - ring)
                    .width(width * .41f + ring * 2)
                    .verticalScroll(rememberScrollState())
                    .padding(top = maxHeight * .06f, bottom = 18.dp),
            ) {
                Row(Modifier.padding(start = ring), verticalAlignment = Alignment.CenterVertically) {
                    PopcornBrand(Modifier.width(width * .12f).aspectRatio(720f / 224f))
                    Spacer(Modifier.padding(horizontal = 19.dp).size(1.dp, 24.dp).background(TextSecondary.copy(alpha = .4f)))
                    Text("Version", color = TextSecondary, style = CinemaStyle.ActionLabel, fontWeight = FontWeight.Normal)
                    Text(
                        BuildConfig.VERSION_NAME, modifier = Modifier.padding(start = 9.dp),
                        color = TextPrimary, style = CinemaStyle.ActionLabel, fontSize = 21.sp,
                    )
                }
                Spacer(Modifier.height(width * .018f))
                Text(
                    "Paramètres",
                    color = TextPrimary,
                    style = CinemaStyle.Title,
                    modifier = Modifier.padding(start = ring).semantics { heading() },
                )
                Spacer(Modifier.height(width * .018f - ring))
                Column(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    CinemaMenuTicket(
                        "Gérer les profils", "Ajouter ou modifier un profil", R.drawable.ic_settings_profiles,
                        onClick = onManageProfiles,
                        modifier = Modifier.fillMaxWidth().weight(1f).focusRequester(profiles),
                    )
                    if (onPremiere != null) {
                        CinemaMenuTicket(
                            "Mon univers", "Mes goûts, mes chaînes et mon accueil", R.drawable.ic_settings_profiles,
                            onClick = onPremiere,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                    CinemaMenuTicket(
                        "Catégories TV",
                        listOfNotNull(if (popcornCategories) "Popcorn" else "Catalogue", profileName).joinToString(" · "),
                        R.drawable.ic_settings_tv,
                        onClick = { choosingCategories = true },
                        modifier = Modifier.fillMaxWidth().weight(1f).focusRequester(categoriesFocus),
                    )
                    CinemaMenuTicket(
                        "Mise à jour", "Vérifier maintenant", R.drawable.ic_settings_update,
                        onClick = {
                            onUpdateOpened()
                            updating = true
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f).focusRequester(updateFocus),
                    )
                    CinemaMenuTicket(
                        "Se déconnecter", "Sur cette TV uniquement", R.drawable.ic_settings_sign_out,
                        onClick = { confirming = true },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
                Spacer(Modifier.height(18.dp))
                var backFocused by remember { mutableStateOf(false) }
                val color = if (backFocused) CinemaFocus else TextSecondary
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.onFocusChanged { backFocused = it.isFocused }
                        .border(1.5.dp, if (backFocused) CinemaFocus else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onBack)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_settings_back), null, Modifier.size(22.dp), tint = color)
                    Text("Retour", color = color, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        if (choosingCategories) {
            TvCategoriesDialog(popcornCategories, onCategoriesChanged) {
                choosingCategories = false
                categoriesFocus.requestFocus()
            }
        } else if (updating) {
            UpdateDialog(updates, initial = null) {
                updating = false
                updateFocus.requestFocus()
            }
        } else if (confirming) {
            SignOutConfirmation(onCancel = { confirming = false }, onSignOut = onSignOut)
        }
    }
}

@Composable
private fun TvCategoriesDialog(useThemes: Boolean, onSelect: (Boolean) -> Unit, onBack: () -> Unit) {
    CinemaDialog(onDismissRequest = onBack) {
        val current = remember { FocusRequester() }
        LaunchedEffect(Unit) { current.requestFocus() }
        Column(
            modifier = Modifier.fillMaxSize().background(Color(0xEB09080B)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "Catégories TV", color = TextPrimary, style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Garde les bouquets du catalogue ou regroupe les chaînes par thème avec Popcorn.",
                color = TextSecondary, style = CinemaStyle.Instruction,
            )
            Spacer(Modifier.height(30.dp))
            Row(
                modifier = Modifier.fillMaxWidth(.44f).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                CinemaButton(
                    "Catalogue", {
                        onSelect(false)
                        onBack()
                    },
                    Modifier.weight(1f).fillMaxHeight().semantics { selected = !useThemes }
                        .then(if (!useThemes) Modifier.focusRequester(current) else Modifier),
                    actionIcon = R.drawable.ic_settings_check.takeIf { !useThemes },
                )
                CinemaButton(
                    "Popcorn", {
                        onSelect(true)
                        onBack()
                    },
                    Modifier.weight(1f).fillMaxHeight().semantics { selected = useThemes }
                        .then(if (useThemes) Modifier.focusRequester(current) else Modifier),
                    actionIcon = R.drawable.ic_settings_check.takeIf { useThemes },
                )
            }
        }
    }
}

@Composable
private fun SignOutConfirmation(onCancel: () -> Unit, onSignOut: suspend () -> Unit) {
    var pending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val cancel = { if (!pending) onCancel() }
    CinemaDialog(onDismissRequest = cancel) {
        val cancelFocus = remember { FocusRequester() }
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) { cancelFocus.requestFocus() }

        Column(
            modifier = Modifier.fillMaxSize().background(Color(0xEB09080B)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "Se déconnecter de cette TV ?", color = TextPrimary, style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                if (failed) "La déconnexion a échoué. Réessaie." else "Tu devras te reconnecter pour accéder à tes profils.",
                color = if (failed) MaterialTheme.colorScheme.error else TextSecondary,
                style = CinemaStyle.Instruction,
            )
            Spacer(Modifier.height(30.dp))
            Row(
                modifier = Modifier.fillMaxWidth(.44f).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                CinemaButton(
                    "Annuler", cancel,
                    Modifier.weight(1f).fillMaxHeight().focusRequester(cancelFocus),
                )
                CinemaButton(
                    label = if (pending) "Déconnexion…" else "Se déconnecter",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = {
                        if (!pending) {
                            pending = true
                            scope.launch {
                                try {
                                    onSignOut()
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    pending = false
                                    failed = true
                                    cancelFocus.requestFocus()
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}
