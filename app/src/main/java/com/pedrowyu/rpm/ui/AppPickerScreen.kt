package com.pedrowyu.rpm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Escolhe quais apps disparam a presença automática. Nenhum marcado = todos. */
@Composable
fun AppPickerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }

    var apps by remember { mutableStateOf<List<AppDetector.InstalledApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(prefs.selectedApps) }
    var basicOnly by remember { mutableStateOf(prefs.basicOnlyApps) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { AppDetector(context).installedApps() }
        loading = false
    }

    fun toggle(pkg: String) {
        selected = if (pkg in selected) selected - pkg else selected + pkg
        prefs.selectedApps = selected
    }

    val shown = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter { it.label.contains(query, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Escolher apps", onBack)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (selected.isEmpty()) "Nenhum marcado: o RPM mostra qualquer app que você abrir."
                else "${selected.size} app(s) marcados: só eles aparecem no seu perfil.",
                color = RpmColors.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            RpmTextField(query, { query = it }, "Buscar app")
            if (selected.isNotEmpty()) {
                GhostButton("Limpar seleção", { selected = emptySet(); prefs.selectedApps = emptySet() })
            }
        }
        Spacer(Modifier.height(12.dp))

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = RpmColors.Gold)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(shown, key = { it.packageName }) { app ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AppRow(app, app.packageName in selected) { toggle(app.packageName) }
                        if (selected.isEmpty() || app.packageName in selected) {
                            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("Somente nome do app", Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                                Switch(checked = app.packageName in basicOnly, onCheckedChange = { enabled ->
                                    basicOnly = if (enabled) basicOnly + app.packageName else basicOnly - app.packageName
                                    prefs.basicOnlyApps = basicOnly
                                    if (enabled) com.pedrowyu.rpm.data.GamePresenceBridge.store.remove(app.packageName)
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppDetector.InstalledApp, checked: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val icon: ImageBitmap? = remember(app.packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }

    Row(
        Modifier.fillMaxWidth().glass(14.dp).clickable(onClick = onToggle).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(RpmColors.GlassStrong),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                androidx.compose.foundation.Image(icon, null, Modifier.size(32.dp))
            } else {
                Text(app.label.firstOrNull()?.uppercase() ?: "?", color = RpmColors.Muted, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = RpmColors.OnGold, checkedTrackColor = RpmColors.Gold,
                uncheckedThumbColor = RpmColors.Muted, uncheckedTrackColor = RpmColors.GlassStrong,
                uncheckedBorderColor = RpmColors.Outline,
            ),
        )
    }
}
