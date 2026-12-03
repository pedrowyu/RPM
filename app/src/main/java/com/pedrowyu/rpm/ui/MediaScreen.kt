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
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pedrowyu.rpm.data.MediaReader
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors

/**
 * Espelha no Discord o que está tocando agora em qualquer app.
 * listening = true → "Ouvindo" (música); false → "Assistindo" (vídeo).
 */
@Composable
fun MediaScreen(title: String, listening: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val mediaOn by PresenceService.media.collectAsState()
    val detected by PresenceService.detected.collectAsState()
    val status by PresenceService.status.collectAsState()
    val imageError by PresenceService.imageError.collectAsState()
    val mediaDiag by PresenceService.mediaDiag.collectAsState()

    var hasAccess by remember { mutableStateOf(MediaReader.hasAccess(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) hasAccess = MediaReader.hasAccess(context)
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    // Prévia do que está tocando, atualizada enquanto a tela está aberta.
    var now by remember { mutableStateOf<MediaReader.Playing?>(null) }
    var diag by remember { mutableStateOf("") }
    LaunchedEffect(hasAccess) {
        if (!hasAccess) return@LaunchedEffect
        val reader = MediaReader(context)
        val kind = if (listening) MediaReader.Kind.MUSIC else MediaReader.Kind.VIDEO
        while (true) {
            now = reader.active(kind)
            diag = reader.diag
            kotlinx.coroutines.delay(2_000)
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(title, onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.size(78.dp).clip(CircleShape).background(RpmColors.Brand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (listening) Icons.Rounded.MusicNote else Icons.Rounded.PlayCircle,
                    null, tint = RpmColors.OnGold, modifier = Modifier.size(38.dp),
                )
            }
            Text(
                if (listening)
                    "Mostra no seu perfil a música que você está ouvindo, com capa e barra de progresso."
                else
                    "Mostra no seu perfil o vídeo que você está assistindo, com capa e tempo.",
                color = RpmColors.Muted, textAlign = TextAlign.Center,
            )

            if (!hasAccess) {
                SectionCard("Permissão necessária") {
                    Text(
                        "O Android só entrega o que está tocando para apps com acesso a notificações. " +
                            "Toque abaixo, ache o RPM na lista e ative.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                    GradientButton(
                        "Abrir configuração",
                        { context.startActivity(MediaReader.settingsIntent()) },
                        Modifier.fillMaxWidth(),
                    )
                }
            } else {
                SectionCard("Tocando agora") {
                    val p = now
                    if (p == null) {
                        Text("Nada tocando. Abra seu app de música ou vídeo e dê play.", color = RpmColors.Muted)
                        Text("diag · $diag", color = RpmColors.Muted, style = MaterialTheme.typography.labelSmall)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(if (p.playing) RpmColors.Online else RpmColors.Idle))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(p.artist, p.appLabel).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (p.textos.isNotEmpty()) {
                            Text(
                                "o app mandou: " + p.textos.take(6).joinToString(" | "),
                                style = MaterialTheme.typography.labelSmall, color = RpmColors.Muted,
                                maxLines = 3, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (p.durationMs > 0) {
                            LinearProgressIndicator(
                                progress = { (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = RpmColors.Gold, trackColor = RpmColors.GlassStrong,
                            )
                            Text(
                                "${time(p.positionMs)} / ${time(p.durationMs)}",
                                style = MaterialTheme.typography.labelSmall, color = RpmColors.Muted,
                            )
                        }
                    }
                }

                if (listening) {
                    NomeNaMusica()
                    AparecerComo()
                }
                if (!listening) {
                    SerieAtual()
                    AnimeAtual()
                }
                IconeOficial()
                if (!listening) {
                    ChaveYouTube()
                }

                if (!mediaOn) {
                    GradientButton(
                        if (listening) "Ligar música no perfil" else "Ligar vídeo no perfil",
                        { PresenceService.startMedia(context, listening) },
                        Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow,
                    )
                } else {
                    StatusPill(detected?.let { "No perfil: $it" } ?: status, RpmColors.Online)
                    mediaDiag?.let {
                        Text(
                            "capa · $it",
                            color = if (imageError != null) RpmColors.Danger else RpmColors.Muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    GhostButton("Desligar", { PresenceService.stop(context) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Close)
                }
            }

            WarningCard("Funciona com qualquer app que mostre controles de mídia: Spotify, YouTube, YouTube Music, Netflix, navegador e outros.")
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Escolha do que aparece como nome no Discord ("Ouvindo …"). */
@Composable
private fun NomeNaMusica() {
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }
    var modo by remember { mutableIntStateOf(prefs.musicNameMode) }
    val opcoes = listOf("App", "Artista", "Música")

    SectionCard("O que aparece no seu status") {
        Text(
            when (modo) {
                1 -> "Ouvindo [artista] · a música e o app aparecem embaixo."
                2 -> "Ouvindo [música] · o artista e o app aparecem embaixo."
                else -> "Ouvindo [app] · a música e o artista aparecem embaixo."
            },
            style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RpmColors.GlassStrong).padding(4.dp),
        ) {
            opcoes.forEachIndexed { i, rotulo ->
                val sel = i == modo
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .then(if (sel) Modifier.background(RpmColors.Brand) else Modifier)
                        .clickable { modo = i; prefs.musicNameMode = i }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        rotulo,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (sel) RpmColors.OnGold else RpmColors.Muted,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
        Text("Muda na hora, mesmo com a música tocando.", style = MaterialTheme.typography.labelSmall, color = RpmColors.Muted)
    }
}

/** Para apps que não mandam o nome do anime (como o Tomato): a pessoa escreve uma vez. */
@Composable
private fun AnimeAtual() {
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }
    var nome by remember { mutableStateOf(prefs.animeManual) }
    var salvo by remember { mutableStateOf(prefs.animeManual) }
    SectionCard("Anime que estou vendo") {
        Text(
            "Alguns apps (como o Tomato) mandam só o nome do episódio. Escreva o anime aqui " +
                "(ex.: Black Clover) para aparecer \"Assistindo Black Clover\" com a capa. Vale até você trocar ou apagar.",
            style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
        )
        RpmTextField(nome, { nome = it }, "Nome do anime (opcional)")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Salvar", { prefs.animeManual = nome; salvo = nome.trim() }, Modifier.weight(1f))
            if (nome.isNotBlank()) GhostButton(
                "Apagar", { nome = ""; prefs.animeManual = ""; salvo = "" }, Modifier.weight(1f), color = RpmColors.Danger,
            )
        }
        Text(
            if (salvo.isBlank()) "Nenhum anime salvo." else "Salvo: $salvo · a capa atualiza em alguns segundos.",
            style = MaterialTheme.typography.labelSmall,
            color = if (salvo.isBlank()) RpmColors.Muted else RpmColors.Online,
        )
    }
}

/** Liga/desliga o ícone oficial do app ao lado do nome. */
@Composable
private fun IconeOficial() {
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }
    var oficial by remember { mutableStateOf(prefs.officialAppIcon) }
    SectionCard("Ícone oficial do app") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (oficial)
                    "Ligado: o Discord mostra o ícone do YouTube/Spotify ao lado do nome, mas costuma ignorar a capa (aparece \"?\")."
                else
                    "Desligado: a capa/thumbnail aparece. O ícone pequeno do app ao lado do nome some.",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
            )
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = oficial,
                onCheckedChange = { oficial = it; prefs.officialAppIcon = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = RpmColors.OnGold, checkedTrackColor = RpmColors.Gold,
                    uncheckedThumbColor = RpmColors.Muted, uncheckedTrackColor = RpmColors.GlassStrong,
                    uncheckedBorderColor = RpmColors.Outline,
                ),
            )
        }
    }
}

/** Chave opcional da API oficial do YouTube (mais precisa que a busca). */
@Composable
private fun ChaveYouTube() {
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }
    var aberto by remember { mutableStateOf(false) }
    var chave by remember { mutableStateOf(prefs.youtubeApiKey) }
    SectionCard("API do YouTube (opcional)") {
        Text(
            "Sem chave, o RPM acha o vídeo buscando pelo título. Com uma chave da YouTube Data API v3 " +
                "(grátis no Google Cloud), a busca fica mais precisa. Cada chave tem um limite diário de buscas.",
            style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
        )
        if (!aberto) {
            GhostButton(if (chave.isBlank()) "Adicionar chave" else "Trocar chave", { aberto = true }, Modifier.fillMaxWidth())
        } else {
            RpmTextField(chave, { chave = it.trim() }, "Chave da API")
            GhostButton("Salvar", { prefs.youtubeApiKey = chave; aberto = false }, Modifier.fillMaxWidth())
        }
    }
}

private fun time(ms: Long): String {
    val s = ms / 1000
    val m = s / 60
    return "%d:%02d".format(m, s % 60)
}

/** Mostrar a música como se fosse em outro app (Spotify, YouTube Music…), com o ícone dele. */
@Composable
private fun AparecerComo() {
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }
    var como by remember { mutableStateOf(prefs.musicComo) }
    SectionCard("Aparecer como") {
        Text(
            "Mostra o nome e o ícone do app escolhido no status, mesmo tocando em outro app. A capa da música continua.",
            style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
        )
        (listOf("" to "O app de verdade") + com.pedrowyu.rpm.data.COMO_APPS.map { (k, v) -> k to v.first }).forEach { (k, nome) ->
            OpcaoComPrevia(nome, como == k, { como = k; prefs.musicComo = k })
        }
    }
}

/** Filme ou série que está passando em apps que não mandam o nome (ex.: Seekee). */
@Composable
private fun SerieAtual() {
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }
    var ehSerie by remember { mutableStateOf(prefs.serieEhSerie) }
    var nome by remember { mutableStateOf(prefs.serieNome) }
    var temp by remember { mutableStateOf(prefs.serieTemporada.toString()) }
    var ep by remember { mutableStateOf(prefs.serieEpisodio.toString()) }
    var salvo by remember { mutableStateOf(prefs.serieNome) }

    fun salvar() {
        prefs.serieEhSerie = ehSerie
        prefs.serieNome = nome
        prefs.serieTemporada = temp.toIntOrNull()?.coerceAtLeast(1) ?: 1
        prefs.serieEpisodio = ep.toIntOrNull()?.coerceAtLeast(1) ?: 1
        salvo = nome.trim()
    }

    SectionCard("Filme ou série que estou vendo") {
        Text(
            "Para apps que não mandam o nome do que está passando (como o Seekee). Escreva o nome e, " +
                "se for série, a temporada e o episódio: aparece a capa e o nome do episódio.",
            style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
        )
        OpcaoComPrevia("Série", ehSerie, { ehSerie = true })
        OpcaoComPrevia("Filme", !ehSerie, { ehSerie = false })
        RpmTextField(nome, { nome = it }, if (ehSerie) "Nome da série" else "Nome do filme")
        if (ehSerie) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RpmTextField(temp, { temp = it.filter(Char::isDigit).take(3) }, "Temporada", Modifier.weight(1f))
                RpmTextField(ep, { ep = it.filter(Char::isDigit).take(4) }, "Episódio", Modifier.weight(1f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Salvar", { salvar() }, Modifier.weight(1f))
            if (ehSerie && salvo.isNotBlank()) GhostButton("+1 episódio", {
                ep = ((ep.toIntOrNull() ?: 0) + 1).toString(); salvar()
            }, Modifier.weight(1f))
        }
        if (nome.isNotBlank()) {
            TextButton(onClick = { nome = ""; prefs.serieNome = ""; salvo = "" }) { Text("Apagar", color = RpmColors.Danger) }
        }
        Text(
            if (salvo.isBlank()) "Nada salvo." else "Salvo: $salvo · a capa atualiza em alguns segundos.",
            style = MaterialTheme.typography.labelSmall,
            color = if (salvo.isBlank()) RpmColors.Muted else RpmColors.Online,
        )
    }
}
