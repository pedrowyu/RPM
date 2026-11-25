package com.pedrowyu.rpm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedrowyu.rpm.data.Preset
import com.pedrowyu.rpm.data.PresetGroup
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors

@Composable
fun PresetsScreen(title: String, groups: List<PresetGroup>, onBack: () -> Unit) {
    val context = LocalContext.current
    val running by PresenceService.running.collectAsState()
    val status by PresenceService.status.collectAsState()
    var active by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(title, onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Toque em um item para ativar no seu perfil.", color = RpmColors.Muted, style = MaterialTheme.typography.bodyMedium)
            if (running) {
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatusPill(active?.let { "Ativo: $it" } ?: status, RpmColors.Online)
                    GhostButton("Parar", { PresenceService.stop(context); active = null }, icon = Icons.Rounded.Close)
                }
            }

            groups.forEach { group ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel(group.title)
                    group.presets.forEach { preset ->
                        PresetRow(preset, active == preset.name) {
                            PresenceService.start(context, preset.toActivity())
                            active = preset.name
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PresetRow(preset: Preset, isActive: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().glass(16.dp).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(RpmColors.Brand),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                preset.name.trim().firstOrNull()?.uppercase() ?: "?",
                color = RpmColors.OnGold, fontWeight = FontWeight.Black,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(preset.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val verb = when (preset.type) { 2 -> "Ouvindo"; 3 -> "Assistindo"; 5 -> "Competindo"; else -> "Jogando" }
            Text(preset.details ?: verb, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isActive) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(RpmColors.Online))
        } else {
            Icon(Icons.Rounded.PlayArrow, null, tint = RpmColors.Gold)
        }
    }
}
