package com.pedrowyu.rpm.ui

import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.data.Preset
import com.pedrowyu.rpm.data.PresetGroup
import com.pedrowyu.rpm.data.SteamArt
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.launch

@Composable
fun PresetsScreen(title: String, groups: List<PresetGroup>, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Prefs(context) }
    val running by PresenceService.running.collectAsState()
    val status by PresenceService.status.collectAsState()

    var active by remember { mutableStateOf<String?>(null) }
    var preparando by remember { mutableStateOf(false) }
    var erroImagem by remember { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<Preset?>(null) }
    var versao by remember { mutableIntStateOf(0) }   // força recarregar depois de trocar imagem

    /** Ativa o preset e, em seguida, acrescenta a imagem quando houver. */
    fun ativar(preset: Preset) {
        active = preset.name
        erroImagem = null
        PresenceService.start(context, preset.toActivity())
        val token = TokenStore(context).get() ?: return
        scope.launch {
            preparando = true
            val resultado = try {
                val appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                val url = prefs.presetImage(preset.name)
                    ?: preset.imageUrl
                    ?: SteamArt.headerUrl(preset.name)
                val png = if (url == null) preset.packageName?.let { AppDetector(context).iconPng(it) } else null
                when {
                    url != null -> appId to DiscordApi.externalAsset(token, appId, url)
                    png != null -> appId to DiscordApi.imageRef(token, appId, png)
                    else -> null
                }
            } catch (e: Exception) {
                erroImagem = e.message?.take(140)
                null
            }
            preparando = false
            if (resultado != null && active == preset.name) {
                PresenceService.start(
                    context,
                    preset.toActivity().copy(
                        largeImage = resultado.second,
                        largeText = preset.name,
                        applicationId = resultado.first,
                    ),
                )
            }
        }
    }

    editando?.let { preset ->
        ImagemDialog(
            preset = preset,
            atual = prefs.presetImage(preset.name),
            onFechar = { editando = null },
            onSalvar = { link ->
                prefs.setPresetImage(preset.name, link)
                versao++
                editando = null
            },
        )
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(title, onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                "Toque para ativar. Toque na capa para trocar a imagem.",
                color = RpmColors.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            if (running) {
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatusPill(
                        if (preparando) "Preparando imagem…" else active?.let { "Ativo: $it" } ?: status,
                        RpmColors.Online,
                    )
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
                        key(preset.name, versao) {
                            PresetRow(
                                preset = preset,
                                isActive = active == preset.name,
                                custom = prefs.presetImage(preset.name),
                                onClick = { ativar(preset) },
                                onTrocarImagem = { editando = preset },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PresetRow(
    preset: Preset,
    isActive: Boolean,
    custom: String?,
    onClick: () -> Unit,
    onTrocarImagem: () -> Unit,
) {
    val context = LocalContext.current

    // Ícone do app, quando instalado no aparelho.
    val icone: ImageBitmap? = remember(preset.packageName) {
        preset.packageName?.let { pkg ->
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    // Capa da Steam, buscada pelo nome.
    var steam by remember(preset.name) { mutableStateOf<String?>(null) }
    LaunchedEffect(preset.name) {
        if (custom == null && preset.imageUrl == null && icone == null) {
            steam = SteamArt.headerUrl(preset.name)
        }
    }
    val url = custom ?: preset.imageUrl ?: steam

    Row(
        Modifier.fillMaxWidth().glass(16.dp).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 76.dp, height = 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (url == null && icone == null) RpmColors.Brand else SolidColor(RpmColors.GlassStrong))
                .clickable(onClick = onTrocarImagem),
            contentAlignment = Alignment.Center,
        ) {
            when {
                url != null -> AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                icone != null -> Image(icone, null, Modifier.size(34.dp))
                else -> Text(
                    preset.name.trim().firstOrNull()?.uppercase() ?: "?",
                    color = RpmColors.OnGold, fontWeight = FontWeight.Black,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(preset.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val verbo = when (preset.type) { 2 -> "Ouvindo"; 3 -> "Assistindo"; 5 -> "Competindo"; else -> "Jogando" }
            Text(
                preset.details ?: verbo,
                style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (isActive) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(RpmColors.Online))
        } else {
            Icon(Icons.Rounded.PlayArrow, null, tint = RpmColors.Gold)
        }
    }
}

@Composable
private fun ImagemDialog(preset: Preset, atual: String?, onFechar: () -> Unit, onSalvar: (String?) -> Unit) {
    var link by remember { mutableStateOf(atual.orEmpty()) }
    AlertDialog(
        onDismissRequest = onFechar,
        containerColor = RpmColors.BgElev,
        title = { Text("Imagem de ${preset.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Cole o link de uma imagem (termina em .png ou .jpg). Deixe vazio para voltar ao padrão.",
                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                )
                RpmTextField(link, { link = it }, "Link da imagem")
            }
        },
        confirmButton = { TextButton(onClick = { onSalvar(link) }) { Text("Salvar", color = RpmColors.Gold) } },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar", color = RpmColors.Muted) } },
    )
}
