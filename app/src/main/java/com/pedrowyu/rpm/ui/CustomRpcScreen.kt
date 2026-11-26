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
import androidx.compose.material.icons.rounded.Check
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
    // Tempo: 0 sem tempo, 1 desde agora, 2 já faz…, 3 tempo restante, 4 barra de progresso
    var tempoModo by rememberSaveable { mutableIntStateOf(1) }
    var jaFaz by rememberSaveable { mutableStateOf("1:00:00") }
    var restante by rememberSaveable { mutableStateOf("30:00") }
    var posicao by rememberSaveable { mutableStateOf("1:30") }
    var total by rememberSaveable { mutableStateOf("3:45") }
    val showTime = tempoModo != 0

    // Botões clicáveis (aparecem para quem vê o seu perfil)
    var b1Texto by rememberSaveable { mutableStateOf("") }
    var b1Link by rememberSaveable { mutableStateOf("") }
    var b2Texto by rememberSaveable { mutableStateOf("") }
    var b2Link by rememberSaveable { mutableStateOf("") }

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

    fun start() {
        val agora = System.currentTimeMillis()
        var inicio: Long? = null
        var fim: Long? = null
        when (tempoModo) {
            1 -> inicio = agora
            2 -> inicio = agora - segundos(jaFaz) * 1000
            3 -> fim = agora + segundos(restante) * 1000
            4 -> {
                val dur = segundos(total).coerceAtLeast(1)
                inicio = agora - segundos(posicao).coerceIn(0, dur) * 1000
                fim = inicio + dur * 1000
            }
        }
        val botoes = listOf(b1Texto to b1Link, b2Texto to b2Link)
            .filter { (t, l) -> t.isNotBlank() && l.isNotBlank() }
            .map { (t, l) -> t.trim().take(32) to linkCompleto(l) }
        val precisaApp = large.mp != null || small.mp != null || botoes.isNotEmpty()
        PresenceService.start(
            context,
            RpcActivity(
                name = name.ifBlank { "App" },
                type = type,
                details = details.ifBlank { null },
                state = state.ifBlank { null },
                startTimestamp = inicio,
                endTimestamp = fim,
                largeImage = large.mp,
                largeText = name.ifBlank { null },
                smallImage = small.mp,
                // Botões só funcionam com um aplicativo; usa o do RPM se não houver outro.
                applicationId = if (precisaApp) prefs.appId.ifBlank { DiscordApi.DEFAULT_APP_ID } else null,
                buttons = botoes,
            ),
        )
    }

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
            }

            SectionCard("Tempo") {
                Column {
                    listOf(
                        0 to "Sem tempo",
                        1 to "Contar a partir de agora",
                        2 to "Já começou faz um tempo",
                        3 to "Tempo restante (contagem regressiva)",
                        4 to "Barra de progresso",
                    ).forEach { (m, nome) ->
                        val sel = tempoModo == m
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (sel) RpmColors.Gold.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable { tempoModo = m }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(nome, Modifier.weight(1f), color = if (sel) RpmColors.Gold else RpmColors.Text,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                            if (sel) Icon(Icons.Rounded.Check, null, tint = RpmColors.Gold, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                when (tempoModo) {
                    2 -> RpmTextField(jaFaz, { jaFaz = it }, "Começou há (h:mm:ss)")
                    3 -> RpmTextField(restante, { restante = it }, "Termina em (h:mm:ss)")
                    4 -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RpmTextField(posicao, { posicao = it }, "Onde está", Modifier.weight(1f))
                        RpmTextField(total, { total = it }, "Duração total", Modifier.weight(1f))
                    }
                    else -> {}
                }
                if (tempoModo >= 2) Text(
                    "Use horas:minutos:segundos, tipo 1:30:00 ou 45:00. Só um número conta como minutos.",
                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                )
            }

            SectionCard("Botões") {
                Text(
                    "Até 2 botões com link. Eles aparecem para quem vê o seu perfil, não para você mesmo.",
                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                )
                RpmTextField(b1Texto, { b1Texto = it.take(32) }, "Botão 1: texto")
                RpmTextField(b1Link, { b1Link = it.trim() }, "Botão 1: link")
                RpmTextField(b2Texto, { b2Texto = it.take(32) }, "Botão 2: texto")
                RpmTextField(b2Link, { b2Link = it.trim() }, "Botão 2: link")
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

/** "1:30:00" → 5400, "45:00" → 2700, "90" → 5400 (só número = minutos). */
private fun segundos(texto: String): Long {
    val partes = texto.trim().split(":").map { it.trim().toLongOrNull() ?: 0L }
    return when (partes.size) {
        1 -> partes[0] * 60
        2 -> partes[0] * 60 + partes[1]
        else -> partes[0] * 3600 + partes[1] * 60 + partes[2]
    }.coerceAtLeast(0)
}

private fun linkCompleto(l: String): String {
    val x = l.trim()
    return if (x.startsWith("http://") || x.startsWith("https://")) x else "https://$x"
}
