package com.popcorn.live.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    previewMode: LivePreviewMode,
    onPreviewModeSelected: (LivePreviewMode) -> Unit,
    onEditConnection: () -> Unit,
    onBack: () -> Unit,
) {
    val modeFocus = remember { LivePreviewMode.entries.associateWith { FocusRequester() } }
    LaunchedEffect(Unit) { modeFocus.getValue(previewMode).requestFocus() }
    BackHandler(onBack = onBack)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().background(CatalogBackground).padding(28.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .background(SurfaceLow, RoundedCornerShape(24.dp))
                .border(1.dp, OutlineGhost, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Text(
                "Paramètres",
                color = TextPrimary,
                style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.semantics { heading() },
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Aperçu du direct",
                    color = TextPrimary,
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "Démarre après une seconde sur une chaîne.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LivePreviewMode.entries.forEach { mode ->
                    val label = when (mode) {
                        LivePreviewMode.WithSound -> "Avec son"
                        LivePreviewMode.Muted -> "Sans son"
                        LivePreviewMode.Off -> "Désactivé"
                    }
                    TvActionButton(
                        label,
                        { onPreviewModeSelected(mode) },
                        Modifier.weight(1f).focusRequester(modeFocus.getValue(mode)),
                        selected = mode == previewMode,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvActionButton("Connexion Xtream", onEditConnection)
                TvActionButton("Retour", onBack)
            }
        }
    }
}
