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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TextFields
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
import com.pedrowyu.rpm.data.StatusSalvo
import com.pedrowyu.rpm.data.TokenStore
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

    // "" nenhuma, "ps5" PlayStation, "xbox" Xbox (o Discord desenha "Jogando no …")
    var plataforma by rememberSaveable { mutableStateOf("") }

    // Botões clicáveis (aparecem para quem vê o seu perfil)
    var b1Texto by rememberSaveable { mutableStateOf("") }
    var b1Link by rememberSaveable { mutableStateOf("") }
    var b2Texto by rememberSaveable { mutableStateOf("") }
    var b2Link by rememberSaveable { mutableStateOf("") }

    val large = remember { ImageState() }
    val small = remember { ImageState() }

    // Qual seção está aberta (uma por vez deixa a tela curta).
    var aberta by rememberSaveable { mutableStateOf("textos") }
    fun alterna(s: String) { aberta = if (aberta == s) "" else s }

    var salvos by remember { mutableStateOf(prefs.salvos) }
    var pedindoNome by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }

    fun atual(nome: String = "") = StatusSalvo(
        nome = nome, name = name, type = type, details = details, state = state,
        tempoModo = tempoModo, jaFaz = jaFaz, restante = restante, posicao = posicao, total = total,
        plataforma = plataforma, b1Texto = b1Texto, b1Link = b1Link, b2Texto = b2Texto, b2Link = b2Link,
        grandeLink = large.preview?.takeIf { it.startsWith("http") }, grandeMp = large.mp,
        pequenaLink = small.preview?.takeIf { it.startsWith("http") }, pequenaMp = small.mp,
    )

    fun carregar(st: StatusSalvo) {
        name = st.name; type = st.type; details = st.details; state = st.state
        tempoModo = st.tempoModo; jaFaz = st.jaFaz; restante = st.restante; posicao = st.posicao; total = st.total
        plataforma = st.plataforma
        b1Texto = st.b1Texto; b1Link = st.b1Link; b2Texto = st.b2Texto; b2Link = st.b2Link
        large.clear(); large.preview = st.grandeLink; large.mp = st.grandeMp
        small.clear(); small.preview = st.pequenaLink; small.mp = st.pequenaMp
        aviso = "Carregado: ${st.nome}"
    }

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
                    stage = "envio do arquivo"
                    val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    img.preview = uri.toString()
                    img.step = "2/3 enviando ${bytes.size / 1024}KB…"
                    val ref = DiscordApi.imageRef(token, appId, bytes)
                    img.mp = ref
                    img.step = null
                } else if (!link.isNullOrBlank()) {
                    stage = "proxy do Discord"
                    img.preview = link
                    val mp = DiscordApi.externalAsset(token, appId, com.pedrowyu.rpm.data.GameArt.quadrado(link))
                    img.mp = mp
                    img.step = null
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
        val st = atual()
        prefs.ultimo = st   // o bloco das configurações rápidas religa este
        PresenceService.start(context, st.toActivity(prefs.appId))
    }

    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }

    if (pedindoNome) {
        var nomeNovo by remember { mutableStateOf(name) }
        AlertDialog(
            onDismissRequest = { pedindoNome = false },
            containerColor = RpmColors.BgElev,
            title = { Text("Salvar status") },
            text = { RpmTextField(nomeNovo, { nomeNovo = it.take(30) }, "Nome (ex.: Estudando)") },
            confirmButton = {
                TextButton(onClick = {
                    val n = nomeNovo.trim().ifBlank { name.ifBlank { "Status" } }
                    salvos = salvos.filter { it.nome != n } + atual(n)
                    prefs.salvos = salvos
                    pedindoNome = false
                    aviso = "Salvo: $n"
                }) { Text("Salvar", color = RpmColors.Gold) }
            },
            dismissButton = { TextButton(onClick = { pedindoNome = false }) { Text("Cancelar", color = RpmColors.Muted) } },
        )
    }

    // Prévia do topo: começa/termina calculados a cada mudança, como vai aparecer no Discord.
    val (pIni, pFim) = remember(tempoModo, jaFaz, restante, posicao, total) { atual().tempos() }
    val botoesPrevia = atual().botoes().map { it.first }
    val cabecalho = when (plataforma) {
        "ps5" -> "JOGANDO NO PLAYSTATION"
        "xbox" -> "JOGANDO NO XBOX"
        else -> null
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Custom RPC", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (running) StatusPill(status, RpmColors.Online)

            ActivityPreviewCard(
                user, type, name, details, state, showTime = tempoModo != 0,
                cabecalho = cabecalho, imagem = large.preview,
                inicio = pIni, fim = pFim, botoes = botoesPrevia,
            )

            // ---------- Meus status ----------
            Expansivel(
                "Meus status",
                if (salvos.isEmpty()) "Nenhum salvo ainda" else salvos.joinToString(", ") { it.nome },
                aberta == "salvos", { alterna("salvos") }, Icons.Rounded.Bookmark,
            ) {
                if (salvos.isEmpty()) {
                    Text(
                        "Monte um status e toque em \"Salvar este status\". Depois é só tocar nele para carregar.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                }
                salvos.forEach { st ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RpmColors.GlassStrong)
                            .clickable { carregar(st) }.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(st.nome, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOf(st.name, st.details).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { salvos = salvos - st; prefs.salvos = salvos }) {
                            Icon(Icons.Rounded.Delete, "Apagar", tint = RpmColors.Muted)
                        }
                    }
                }
                GhostButton("Salvar este status", { pedindoNome = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
            }

            // ---------- Textos ----------
            Expansivel(
                "Textos", listOf(name, details).filter { it.isNotBlank() }.joinToString(" · "),
                aberta == "textos", { alterna("textos") }, Icons.Rounded.TextFields,
            ) {
                RpmTextField(name, { name = it }, "Nome da atividade")
                RpmTextField(details, { details = it }, "Detalhes (linha 1)")
                RpmTextField(state, { state = it }, "Estado (linha 2)")
                Text("Tipo", style = MaterialTheme.typography.labelLarge, color = RpmColors.Muted)
                TypeSelector(type) { type = it }
            }

            // ---------- Imagens ----------
            Expansivel(
                "Imagens",
                when {
                    large.mp != null && small.mp != null -> "Grande e pequena prontas"
                    large.mp != null -> "Imagem grande pronta"
                    small.mp != null -> "Imagem pequena pronta"
                    else -> "Sem imagem"
                },
                aberta == "imagens", { alterna("imagens") }, Icons.Rounded.Image,
            ) {
                ImageRow("Imagem grande", large) { link, uri -> process(large, link, uri) }
                ImageRow("Imagem pequena", small) { link, uri -> process(small, link, uri) }
            }

            // ---------- Tempo ----------
            val nomesTempo = listOf(
                "Sem tempo", "Contar a partir de agora", "Já começou faz um tempo",
                "Tempo restante (contagem regressiva)", "Barra de progresso",
            )
            Expansivel("Tempo", nomesTempo[tempoModo], aberta == "tempo", { alterna("tempo") }, Icons.Rounded.Schedule) {
                nomesTempo.forEachIndexed { m, nome ->
                    OpcaoComPrevia(nome, tempoModo == m, { tempoModo = m }) {
                        when (m) {
                            1 -> MiniPrevia("0:12 decorrido", verde = true)
                            2 -> MiniPrevia("1:00:00 decorrido", verde = true)
                            3 -> MiniPrevia("29:48 restante", verde = true)
                            4 -> MiniBarra()
                            else -> {}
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

            // ---------- Plataforma ----------
            val nomePlat = mapOf("" to "Nenhuma", "ps5" to "PlayStation", "xbox" to "Xbox")
            Expansivel("Plataforma", nomePlat[plataforma], aberta == "plataforma", { alterna("plataforma") }, Icons.Rounded.SportsEsports) {
                Text(
                    "Com PlayStation ou Xbox, o Discord mostra \"Jogando no …\" com a logo do console.",
                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                )
                listOf("" to null, "ps5" to "JOGANDO NO PLAYSTATION", "xbox" to "JOGANDO NO XBOX").forEach { (v, cab) ->
                    OpcaoComPrevia(nomePlat[v]!!, plataforma == v, { plataforma = v }) {
                        MiniPrevia(cab ?: "JOGANDO", verde = false)
                    }
                }
            }

            // ---------- Botões ----------
            Expansivel(
                "Botões",
                when (botoesPrevia.size) { 0 -> "Sem botões"; 1 -> botoesPrevia[0]; else -> botoesPrevia.joinToString(" · ") },
                aberta == "botoes", { alterna("botoes") }, Icons.Rounded.Link,
            ) {
                Text(
                    "Até 2 botões com link. Eles aparecem para quem vê o seu perfil, não para você mesmo.",
                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                )
                RpmTextField(b1Texto, { b1Texto = it.take(32) }, "Botão 1: texto")
                RpmTextField(b1Link, { b1Link = it.trim() }, "Botão 1: link")
                RpmTextField(b2Texto, { b2Texto = it.take(32) }, "Botão 2: texto")
                RpmTextField(b2Link, { b2Link = it.trim() }, "Botão 2: link")
            }

            aviso?.let {
                LaunchedEffect(it) { kotlinx.coroutines.delay(2500); aviso = null }
                Text(it, color = RpmColors.Online, style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(4.dp))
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

/** Pedacinho de texto que mostra como a opção aparece no Discord. */
@Composable
private fun MiniPrevia(t: String, verde: Boolean) {
    Text(
        t,
        Modifier.clip(RoundedCornerShape(8.dp)).background(RpmColors.GlassStrong).padding(horizontal = 8.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = if (verde) RpmColors.Online else RpmColors.Muted,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
    )
}

@Composable
private fun MiniBarra() {
    Box(Modifier.width(54.dp).height(4.dp).clip(RoundedCornerShape(4.dp)).background(RpmColors.Outline)) {
        Box(Modifier.fillMaxWidth(0.4f).fillMaxHeight().background(RpmColors.Text))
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
        }
        if (img.mp != null || img.preview != null) {
            TextButton(onClick = { img.clear(); link = "" }) { Text("Remover imagem", color = RpmColors.Danger) }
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
