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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.Preset
import com.pedrowyu.rpm.data.PresetGroup
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.service.PresenceService
import kotlinx.coroutines.launch
import com.pedrowyu.rpm.ui.theme.RpmColors

@Composable
fun PresetsScreen(title: String, groups: List<PresetGroup>, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val running by PresenceService.running.collectAsState()
    val status by PresenceService.status.collectAsState()
    var active by remember { mutableStateOf<String?>(null) }
    var preparando by remember { mutableStateOf(false) }
    var erroImagem by remember { mutableStateOf<String?>(null) }

    /** Ativa o preset, com a imagem quando houver (ícone do app ou link). */
    fun ativar(preset: Preset) {
        active = preset.name
        PresenceService.start(context, preset.toActivity())
        val token = TokenStore(context).get() ?: return
        val prefs = Prefs(context)
        scope.launch {
            preparando = true
            erroImagem = null
            val imagem = try {
                val appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                val png = preset.packageName?.let { AppDetector(context).iconPng(it) }
                when {
                    png != null -> appId to DiscordApi.imageRef(token, appId, png)
                    preset.imageUrl != null -> appId to DiscordApi.externalAsset(token, appId, preset.imageUrl)
                    else -> null
                }
            } catch (e: Exception) {
                erroImagem = e.message?.take(140)
                null
            }
            preparando = false
            if (imagem != null && active == preset.name) {
                PresenceService.start(
                    context,
                    preset.toActivity().copy(
                        largeImage = imagem.second,
                        largeText = preset.name,
                        applicationId = imagem.first,
                    ),
                )
            }
        }
    }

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
                    StatusPill(if (preparando) "Preparando imagem…" else active?.let { "Ativo: $it" } ?: status, RpmColors.Online)
                    GhostButton("Parar", { PresenceService.stop(context); active = null }, icon = Icons.Rounded.Close)
                }
            }

            erroImagem?.let {
                Text("Imagem: $it", color = RpmColors.Danger, style = MaterialTheme.typography.bodySmall)
            }

            groups.forEach { group ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel(group.title)
                    group.presets.forEach { preset ->
                        PresetRow(preset, active == preset.name) { ativar(preset) }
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
        val context = LocalContext.current
        val icone: ImageBitmap? = remember(preset.packageName) {
            preset.packageName?.let { pkg ->
                runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            }
        }
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(11.dp))
                .background(if (icone == null) RpmColors.Brand else SolidColor(RpmColors.GlassStrong)),
            contentAlignment = Alignment.Center,
        ) {
            if (icone != null) {
                androidx.compose.foundation.Image(icone, null, Modifier.size(34.dp))
            } else {
                Text(
                    preset.name.trim().firstOrNull()?.uppercase() ?: "?",
                    color = RpmColors.OnGold, fontWeight = FontWeight.Black,
                )
            }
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
