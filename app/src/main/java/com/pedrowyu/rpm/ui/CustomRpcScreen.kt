package com.pedrowyu.rpm.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.DiscordUser
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.gateway.RpcActivity
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.launch

private val TYPES = listOf(0 to "Jogando", 2 to "Ouvindo", 3 to "Assistindo", 5 to "Competindo")

/** Estado de uma imagem: a URL de prévia e o "mp:" já processado pelo Discord. */
private class ImageState {
    var preview by mutableStateOf<String?>(null)
    var mp by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var step by mutableStateOf<String?>(null)
    fun clear() { preview = null; mp = null; error = null; step = null }
}

@Composable
fun CustomRpcScreen(user: DiscordUser?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val token = remember { TokenStore(context).get() }
    val prefs = remember { Prefs(context) }

    val running by PresenceService.running.collectAsState()
    val status by PresenceService.status.collectAsState()

    var name by rememberSaveable { mutableStateOf("Rich Presence Mobile") }
    var details by rememberSaveable { mutableStateOf("Feito no celular") }
    var state by rememberSaveable { mutableStateOf("via RPM") }
    var type by rememberSaveable { mutableIntStateOf(0) }
    var showTime by rememberSaveable { mutableStateOf(true) }

    val large = remember { ImageState() }
    val small = remember { ImageState() }

    fun process(img: ImageState, link: String?, uri: Uri?) {
        if (token == null) { img.error = "Sem token. Entre de novo."; return }

        img.loading = true; img.error = null; img.mp = null
        var stage = "início"
        scope.launch {
            try {
                stage = "app do Discord"
                val appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                img.step = "1/3 app=$appId"

                if (uri != null) {
                    // Arquivo: vira asset do próprio aplicativo (sem site de terceiro).
                    stage = "envio do arquivo"
                    val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    img.preview = uri.toString()
                    img.step = "2/3 enviando ${bytes.size / 1024}KB…"
                    val ref = DiscordApi.imageRef(token, appId, bytes)
                    img.mp = ref
                    img.step = "3/3 ${ref.take(46)}"
                } else if (!link.isNullOrBlank()) {
                    stage = "proxy do Discord"
                    img.preview = link
                    val mp = DiscordApi.externalAsset(token, appId, com.pedrowyu.rpm.data.GameArt.quadrado(link))
                    img.mp = mp
                    img.step = "3/3 ${mp.take(48)}"
                } else {
                    img.loading = false
                    return@launch
                }
            } catch (e: Exception) {
                img.error = "Falhou em $stage: ${e.message ?: e.javaClass.simpleName}"
                img.mp = null
            } finally {
                img.loading = false
            }
        }
    }

    fun start() = PresenceService.start(
        context,
        RpcActivity(
            name = name.ifBlank { "App" },
            type = type,
            details = details.ifBlank { null },
            state = state.ifBlank { null },
            startTimestamp = if (showTime) System.currentTimeMillis() else null,
            largeImage = large.mp,
            largeText = name.ifBlank { null },
            smallImage = small.mp,
            applicationId = if (large.mp != null || small.mp != null) prefs.appId.ifBlank { null } else null,
        ),
    )

    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Custom RPC", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (running) StatusPill(status, RpmColors.Online)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Prévia")
                ActivityPreviewCard(user, type, name, details, state, showTime)
            }

            SectionCard("Textos") {
                RpmTextField(name, { name = it }, "Nome da atividade")
                RpmTextField(details, { details = it }, "Detalhes (linha 1)")
                RpmTextField(state, { state = it }, "Estado (linha 2)")
                Text("Tipo", style = MaterialTheme.typography.labelLarge, color = RpmColors.Muted)
                TypeSelector(type) { type = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tempo decorrido", fontWeight = FontWeight.SemiBold)
                        Text("Mostra há quanto tempo está ativo", style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                    }
                    Switch(
                        showTime, { showTime = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = RpmColors.OnGold, checkedTrackColor = RpmColors.Gold,
                            uncheckedThumbColor = RpmColors.Muted, uncheckedTrackColor = RpmColors.GlassStrong,
                            uncheckedBorderColor = RpmColors.Outline,
                        ),
                    )
                }
            }

            SectionCard("Imagens") {
                ImageRow("Imagem grande", large) { link, uri -> process(large, link, uri) }
                ImageRow("Imagem pequena", small) { link, uri -> process(small, link, uri) }
            }

            if (!running) {
                GradientButton("Ativar presença", { start() }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GhostButton("Parar", { PresenceService.stop(context) }, Modifier.weight(1f), icon = Icons.Rounded.Close)
                    GradientButton("Atualizar", { start() }, Modifier.weight(1f), icon = Icons.Rounded.Refresh)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ImageRow(label: String, img: ImageState, onPick: (link: String?, uri: Uri?) -> Unit) {
    var link by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onPick(null, uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = RpmColors.Muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(RpmColors.GlassStrong),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    img.loading -> CircularProgressIndicator(Modifier.size(20.dp), color = RpmColors.Gold, strokeWidth = 2.dp)
                    img.preview != null -> AsyncImage(img.preview, null, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    else -> Icon(Icons.Rounded.Image, null, tint = RpmColors.Muted)
                }
            }
            RpmTextField(link, { link = it }, "Colar link", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Usar link", { onPick(link, null) }, Modifier.weight(1f))
            GhostButton("Arquivo", { picker.launch("image/*") }, Modifier.weight(1f))
            if (img.mp != null || img.preview != null) {
                GhostButton("Limpar", { img.clear(); link = "" }, color = RpmColors.Danger)
            }
        }
        img.step?.let { Text(it, color = RpmColors.Muted, style = MaterialTheme.typography.labelSmall) }
        img.error?.let { Text(it, color = RpmColors.Danger, style = MaterialTheme.typography.bodySmall) }
        if (img.mp != null) Text("Imagem pronta ✓", color = RpmColors.Online, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TypeSelector(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RpmColors.GlassStrong).padding(4.dp),
    ) {
        TYPES.forEach { (value, label) ->
            val isSel = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (isSel) Modifier.background(RpmColors.Brand) else Modifier)
                    .clickable { onSelect(value) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSel) RpmColors.OnGold else RpmColors.Muted,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}
