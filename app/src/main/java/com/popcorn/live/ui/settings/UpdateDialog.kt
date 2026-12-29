package com.popcorn.live.ui.settings

import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.Obsidian
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import com.popcorn.live.BuildConfig
import com.popcorn.live.R
import com.popcorn.live.ui.components.CinemaButton
import com.popcorn.live.ui.components.CinemaDialog
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.components.cinemaTicket
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.update.AppRelease
import com.popcorn.live.update.AppUpdates
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class UpdateStep {
    Idle, Checking, Current, Unavailable, Offer, Permission, Downloading, Failed, Installing, Cancelled,
}

@Suppress("DEPRECATION")
private fun Context.installAllowed() = if (Build.VERSION.SDK_INT >= 26) {
    packageManager.canRequestPackageInstalls()
} else {
    Settings.Secure.getInt(contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 0) == 1
}

@Composable
internal fun UpdateDialog(updates: AppUpdates, initial: AppRelease?, onDismiss: () -> Unit) {
    CinemaDialog(onDismissRequest = onDismiss) {
        val context = LocalContext.current
        var release by remember { mutableStateOf(initial) }
        var step by remember { mutableStateOf(if (initial == null) UpdateStep.Idle else UpdateStep.Offer) }
        var downloaded by remember { mutableLongStateOf(0L) }
        var checkedAt by remember { mutableStateOf("") }
        var verifiedApk by remember { mutableStateOf<File?>(null) }
        val first = remember { FocusRequester() }
        val legacyInstaller = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) onDismiss() else step = UpdateStep.Cancelled
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (context.installAllowed()) step = UpdateStep.Offer
        }
        val busy = step == UpdateStep.Checking || step == UpdateStep.Downloading || step == UpdateStep.Installing
        LaunchedEffect(step) {
            first.requestFocus()
            try {
                when (step) {
                    UpdateStep.Checking -> {
                        release = updates.check(manual = true)
                        if (release == null) {
                            checkedAt = SimpleDateFormat("HH 'h' mm", Locale.FRANCE).format(Date())
                            step = UpdateStep.Current
                        } else step = UpdateStep.Offer
                    }
                    UpdateStep.Downloading -> {
                        downloaded = 0L
                        verifiedApk = updates.download(checkNotNull(release)) { downloaded = it }
                        step = UpdateStep.Installing
                    }
                    UpdateStep.Installing -> {
                        val apk = checkNotNull(verifiedApk)
                        try {
                            if (updates.install(apk) { context.startActivity(it) }) onDismiss()
                            else step = UpdateStep.Cancelled
                        } catch (error: Exception) {
                            if (Build.VERSION.SDK_INT >= 26 ||
                                (error !is ActivityNotFoundException && error !is UnsupportedOperationException)
                            ) throw error
                            // Some older Fire OS installers can only open the APK directly.
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
                            legacyInstaller.launch(
                                Intent(Intent.ACTION_VIEW)
                                    .setDataAndType(uri, "application/vnd.android.package-archive")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            )
                        }
                    }
                    else -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                step = if (step == UpdateStep.Checking) UpdateStep.Unavailable else UpdateStep.Failed
            }
        }

        val offered = release
        val title = when (step) {
            UpdateStep.Current -> "Popcorn est à jour"
            UpdateStep.Offer -> "Mise à jour disponible"
            UpdateStep.Downloading -> "Téléchargement"
            UpdateStep.Installing -> "Installation"
            UpdateStep.Unavailable -> "Vérification impossible"
            UpdateStep.Failed -> "Mise à jour interrompue"
            else -> "Mise à jour"
        }
        val message = when (step) {
            UpdateStep.Idle -> "Popcorn vérifie les mises à jour au lancement, au maximum une fois toutes les 24 h."
            UpdateStep.Checking -> "Recherche en cours…"
            UpdateStep.Current -> "Vérification terminée à $checkedAt.\nTu peux relancer la recherche à tout moment."
            UpdateStep.Unavailable -> "Impossible de joindre GitHub ou de lire la dernière version. Réessaie plus tard."
            UpdateStep.Offer -> checkNotNull(offered).notes
            UpdateStep.Permission -> if (Build.VERSION.SDK_INT >= 26) {
                "Dans les paramètres de la TV, autorise Popcorn à installer des applications inconnues, puis reviens ici."
            } else {
                "Sur Fire TV, ouvre Ma Fire TV › Options pour les développeurs › Applications de sources inconnues, puis reviens ici."
            }
            UpdateStep.Downloading -> if (downloaded == offered?.sizeBytes) "Vérification du fichier…" else ""
            UpdateStep.Failed -> "Impossible de télécharger, vérifier ou ouvrir la mise à jour. Ta version reste utilisable."
            UpdateStep.Installing -> "Confirme l’installation sur ta TV."
            UpdateStep.Cancelled -> "Installation interrompue. Tu peux continuer avec Popcorn ${BuildConfig.VERSION_NAME}."
        }
        val action = when (step) {
            UpdateStep.Idle -> "Vérifier maintenant"
            UpdateStep.Current -> "Vérifier à nouveau"
            UpdateStep.Permission -> "Ouvrir les paramètres"
            UpdateStep.Offer -> "Mettre à jour"
            else -> "Réessayer"
        }
        val scroll = remember(step) { ScrollState(0) }
        val scope = rememberCoroutineScope()
        val largeText = LocalDensity.current.fontScale > 1f
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            if (Build.VERSION.SDK_INT >= 31 && window != null) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = 10 }
            }
        }
        Box(
            Modifier.fillMaxSize().background(Obsidian.copy(alpha = .5f)),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(
                Modifier.fillMaxWidth(if (largeText) .88f else .8f).fillMaxHeight(if (largeText) .78f else .64f)
                    .cinemaTicket(.67f, 17.dp, OutlineGhost, Accent.copy(alpha = .5f))
                    .background(SurfaceLow)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown || scroll.maxValue == 0) return@onPreviewKeyEvent false
                        val direction = when (event.key) {
                            Key.DirectionDown -> 1
                            Key.DirectionUp -> -1
                            else -> return@onPreviewKeyEvent false
                        }
                        scope.launch { scroll.scrollBy(direction * scroll.viewportSize * .75f) }
                        true
                    },
            ) {
                val width = maxWidth
                val height = maxHeight
                AsyncImage(
                    R.drawable.connection_cinema, contentDescription = null,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.8f),
                    contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd,
                )
                Spacer(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(
                            0f to SurfaceLow, .42f to SurfaceHigh,
                            .61f to SurfaceHighest.copy(alpha = .90f), .78f to Color.Transparent,
                        ),
                    ),
                )
                Column(
                    Modifier.padding(start = width * .055f - CinemaStyle.FocusPadding)
                        .width(width * .555f).fillMaxHeight()
                        .padding(vertical = height * .094f),
                ) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().padding(horizontal = CinemaStyle.FocusPadding)
                            .drawWithContent {
                                drawContent()
                                if (scroll.maxValue > 0 && scroll.viewportSize > 0) {
                                    val track = size.height / (scroll.viewportSize + scroll.maxValue)
                                    val x = size.width - 1.dp.toPx()
                                    drawLine(
                                        CinemaFocus.copy(alpha = .7f), Offset(x, scroll.value * track),
                                        Offset(x, (scroll.value + scroll.viewportSize) * track), 2.dp.toPx(),
                                    )
                                }
                            }
                            .verticalScroll(scroll).padding(end = 9.dp),
                    ) {
                        PopcornBrand(Modifier.width(width * .14f).aspectRatio(720f / 224f))
                        Spacer(Modifier.height(height * .045f))
                        Text(
                            title, color = TextPrimary, style = CinemaStyle.Title,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(Modifier.height(height * .022f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (step == UpdateStep.Current) {
                                Icon(
                                    painterResource(R.drawable.ic_settings_check), null,
                                    Modifier.size(22.dp).background(Accent, CircleShape).padding(3.dp),
                                    tint = FocusText,
                                )
                            }
                            Text(
                                if (offered == null) "Version installée · ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                                else "Version ${offered.versionName}",
                                color = TextPrimary, style = MaterialTheme.typography.headlineSmall,
                            )
                            if (offered != null) {
                                Text("·   ${megabytes(offered.sizeBytes)}", color = TextSecondary, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                        Spacer(Modifier.height(height * .045f))
                        if (step == UpdateStep.Downloading && offered != null) {
                            val progress = downloaded.toFloat() / offered.sizeBytes
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${megabytes(downloaded)} sur ${megabytes(offered.sizeBytes)}",
                                    color = TextPrimary, style = MaterialTheme.typography.titleLarge,
                                )
                                Text("${downloaded * 100 / offered.sizeBytes} %", color = CinemaFocus, style = CinemaStyle.ActionLabel)
                            }
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = CinemaFocus, trackColor = CinemaStyle.Outline,
                            )
                        }
                        if (message.isNotBlank()) {
                            Text(message, color = TextSecondary, style = CinemaStyle.Instruction)
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!busy) {
                            CinemaButton(
                                action,
                                onClick = {
                                    when (step) {
                                        UpdateStep.Offer, UpdateStep.Cancelled, UpdateStep.Failed -> {
                                            step = if (context.installAllowed()) UpdateStep.Downloading else UpdateStep.Permission
                                        }
                                        UpdateStep.Permission -> {
                                            if (context.installAllowed()) {
                                                step = UpdateStep.Offer
                                            } else {
                                                val settings = if (Build.VERSION.SDK_INT >= 26) {
                                                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                                                } else Intent(Settings.ACTION_SECURITY_SETTINGS)
                                                try {
                                                    permission.launch(settings)
                                                } catch (_: ActivityNotFoundException) {
                                                    permission.launch(Intent(Settings.ACTION_SETTINGS))
                                                }
                                            }
                                        }
                                        else -> step = UpdateStep.Checking
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight().focusRequester(first),
                                actionIcon = if (step == UpdateStep.Offer) R.drawable.ic_settings_update else R.drawable.ic_refresh,
                            )
                        }
                        CinemaButton(
                            if (busy) "Annuler" else if (initial != null) "Plus tard" else "Retour",
                            onDismiss,
                            Modifier.weight(1f).fillMaxHeight().then(if (busy) Modifier.focusRequester(first) else Modifier),
                            actionIcon = when {
                                busy -> R.drawable.ic_settings_cancel
                                initial != null -> R.drawable.ic_settings_later
                                else -> R.drawable.ic_settings_back
                            },
                        )
                        if (busy) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun megabytes(bytes: Long) = String.format(Locale.FRANCE, "%.1f Mo", bytes / 1_000_000.0)
