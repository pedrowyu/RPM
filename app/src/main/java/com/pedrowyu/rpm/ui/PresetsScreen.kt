package com.pedrowyu.rpm.ui

import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.material.icons.rounded.StarBorder

import androidx.compose.material.icons.rounded.Star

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
import coil.request.ImageRequest
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.GameArt
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.data.Preset
import com.pedrowyu.rpm.data.PresetGroup
import com.pedrowyu.rpm.data.Presets
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.launch

/** Plataformas que o próprio Discord desenha ("Jogando no …" com a logo dele). */
private fun codigoDiscord(plataforma: String): String? = when (plataforma) {
    "Xbox" -> "xbox"
    "PlayStation" -> "ps5"
    else -> null
}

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
    var versao by remember { mutableIntStateOf(0) }
    var busca by rememberSaveable { mutableStateOf("") }
    var favoritos by remember { mutableStateOf(prefs.favoritos) }
    fun alternaFavorito(chave: String) {
        favoritos = if (chave in favoritos) favoritos - chave else favoritos + chave
        prefs.favoritos = favoritos
    }

    /** Ativa na hora só com o nome; capa e botões entram em seguida. */
    fun ativar(preset: Preset, plataforma: String) {
        val chave = "$plataforma/${preset.name}"
        val nativa = codigoDiscord(plataforma)
        active = chave
        erroImagem = null
        PresenceService.start(context, preset.toActivity().copy(platform = nativa))

        val token = TokenStore(context).get() ?: return
        scope.launch {
            preparando = true
            var capa: String? = null
            var appIdUsado: String? = null
            val steamId = if (preset.steam) GameArt.steamAppId(preset.searchName) else null
            try {
                val appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                appIdUsado = appId
                val url = prefs.presetImage(preset.name)?.let { GameArt.personalizada(it).discord }
                    ?: GameArt.capa(context, preset)?.discord
                capa = if (url != null) {
                    DiscordApi.externalAsset(token, appId, url)
                } else {
                    preset.packageName?.let { AppDetector(context).iconPng(it) }
                        ?.let { DiscordApi.imageRef(token, appId, it) }
                }
            } catch (e: Exception) {
                erroImagem = e.message?.take(140)
            }
            preparando = false
            val botoes = Presets.botoes(preset, plataforma, steamId)
            // Sem imagem não manda o aplicativo (senão o Discord mostra a logo do RPM no lugar).
            if (active == chave && capa != null) {
                PresenceService.start(
                    context,
                    preset.toActivity().copy(
                        largeImage = capa,
                        largeText = preset.name,
                        applicationId = appIdUsado,
                        platform = nativa,
                        buttons = botoes,
                    ),
                )
            }
        }
    }

    editando?.let { preset ->
        LinkDialog(
            titulo = "Capa de ${preset.name}",
            descricao = "Cole o link de uma imagem (termina em .png ou .jpg). Deixe vazio para voltar à capa automática.",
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
                "Toque para ativar. Toque na capa para trocar a imagem. PlayStation e Xbox aparecem com a logo do próprio Discord.",
                color = RpmColors.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            if (running) {
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // O aviso ocupa o espaço que sobrar; o botão fica do tamanho dele (antes o texto quebrava "P/ar/ar").
                    Box(Modifier.weight(1f)) {
                        StatusPill(
                            if (preparando) "Preparando capa…" else active?.substringAfter('/')?.let { "Ativo: $it" } ?: status,
                            RpmColors.Online,
                        )
                    }
                    GhostButton("Parar", { PresenceService.stop(context); active = null }, icon = Icons.Rounded.Close)
                }
            }
            erroImagem?.let {
                Text("Capa: $it", color = RpmColors.Danger, style = MaterialTheme.typography.bodySmall)
            }

            RpmTextField(
                busca, { busca = it }, "Buscar jogo",
                trailing = {
                    if (busca.isNotEmpty()) IconButton(onClick = { busca = "" }) { Icon(Icons.Rounded.Close, "Limpar", tint = RpmColors.Muted) }
                },
            )

            // Normaliza para achar "pokemon" em "Pokémon" e "gta" em "Grand Theft Auto".
            fun norm(x: String) = java.text.Normalizer.normalize(x.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
            val termo = norm(busca.trim())
            fun combina(p: Preset): Boolean {
                if (termo.isEmpty()) return true
                val n = norm(p.name)
                val sigla = p.name.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }.joinToString("") { it.take(1) }.lowercase()
                return n.contains(termo) || sigla.startsWith(termo)
            }

            // Favoritos primeiro, guardados como "Plataforma/Nome".
            val favs = groups.flatMap { g -> g.presets.filter { "${g.title}/${it.name}" in favoritos && combina(it) }.map { g.title to it } }
            val grupos = groups.map { g -> g.title to g.presets.filter(::combina) }.filter { it.second.isNotEmpty() }

            if (favs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel("Favoritos")
                    favs.forEach { (plat, preset) ->
                        key("fav", plat, preset.name, versao) {
                            PresetRow(
                                preset = preset,
                                subtitulo = plat,
                                isActive = active == "$plat/${preset.name}",
                                custom = prefs.presetImage(preset.name),
                                favorito = true,
                                onFavorito = { alternaFavorito("$plat/${preset.name}") },
                                onClick = { ativar(preset, plat) },
                                onTrocarImagem = { editando = preset },
                            )
                        }
                    }
                }
            }

            if (grupos.isEmpty()) {
                Text("Nenhum jogo encontrado.", color = RpmColors.Muted)
            }

            grupos.forEach { (titulo, presets) ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel(titulo)
                    presets.forEach { preset ->
                        val chave = "$titulo/${preset.name}"
                        key(titulo, preset.name, versao) {
                            PresetRow(
                                preset = preset,
                                subtitulo = null,
                                isActive = active == chave,
                                custom = prefs.presetImage(preset.name),
                                favorito = chave in favoritos,
                                onFavorito = { alternaFavorito(chave) },
                                onClick = { ativar(preset, titulo) },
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
    subtitulo: String?,
    isActive: Boolean,
    custom: String?,
    favorito: Boolean,
    onFavorito: () -> Unit,
    onClick: () -> Unit,
    onTrocarImagem: () -> Unit,
) {
    val context = LocalContext.current

    val icone: ImageBitmap? = remember(preset.packageName) {
        preset.packageName?.let { pkg ->
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    var capa by remember(preset.name) { mutableStateOf<GameArt.Capa?>(null) }
    LaunchedEffect(preset.name, custom) {
        capa = if (custom != null) GameArt.personalizada(custom) else GameArt.capa(context, preset)
    }
    val url = capa?.lista

    Row(
        Modifier.fillMaxWidth().glass(16.dp).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (url == null && icone == null) RpmColors.Brand else SolidColor(RpmColors.GlassStrong))
                .clickable(onClick = onTrocarImagem),
            contentAlignment = Alignment.Center,
        ) {
            when {
                url != null -> AsyncImage(
                    model = ImageRequest.Builder(context).data(url).crossfade(true).build(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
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
            Text(
                subtitulo ?: capa?.fonte?.let { "Jogando · $it" } ?: "Jogando",
                style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onFavorito) {
            Icon(
                if (favorito) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                if (favorito) "Tirar dos favoritos" else "Favoritar",
                tint = if (favorito) RpmColors.Gold else RpmColors.Muted,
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
internal fun LinkDialog(
    titulo: String,
    descricao: String,
    atual: String?,
    onFechar: () -> Unit,
    onSalvar: (String?) -> Unit,
) {
    var link by remember { mutableStateOf(atual.orEmpty()) }
    AlertDialog(
        onDismissRequest = onFechar,
        containerColor = RpmColors.BgElev,
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(descricao, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                RpmTextField(link, { link = it }, "Link da imagem")
            }
        },
        confirmButton = { TextButton(onClick = { onSalvar(link) }) { Text("Salvar", color = RpmColors.Gold) } },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar", color = RpmColors.Muted) } },
    )
}
