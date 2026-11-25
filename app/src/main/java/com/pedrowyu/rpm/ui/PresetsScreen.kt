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
import com.pedrowyu.rpm.data.PlatformBadge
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
    var editandoPlataforma by remember { mutableStateOf<String?>(null) }
    var versao by remember { mutableIntStateOf(0) }   // força recarregar depois de trocar imagem

    /** Ativa o preset e, em seguida, acrescenta a imagem quando houver. */
    /** Plataformas que o próprio Discord sabe desenhar ("Jogando no …" com a logo dele). */
    fun codigoDiscord(plataforma: String): String? = when (plataforma) {
        "Xbox" -> "xbox"
        "PlayStation" -> "ps5"
        else -> null
    }

    fun ativar(preset: Preset, plataforma: String) {
        val nativa = codigoDiscord(plataforma)
        active = preset.name
        erroImagem = null
        // Vai de imediato com o nome da plataforma; a imagem entra logo depois.
        PresenceService.start(context, preset.toActivity().copy(smallText = plataforma, platform = nativa))
        val token = TokenStore(context).get() ?: return
        scope.launch {
            preparando = true
            var grande: String? = null
            var pequena: String? = null
            var appIdUsado: String? = null
            try {
                val appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                appIdUsado = appId

                val url = prefs.presetImage(preset.name)
                    ?: preset.imageUrl
                    ?: SteamArt.headerUrl(preset.name)
                val png = if (url == null) preset.packageName?.let { AppDetector(context).iconPng(it) } else null
                grande = when {
                    url != null -> DiscordApi.externalAsset(token, appId, url)
                    png != null -> DiscordApi.imageRef(token, appId, png)
                    else -> null
                }
                // Logo da plataforma: a do usuário, senão o emblema próprio do RPM.
                val logo = prefs.platformImage(plataforma)
                // No Xbox/PlayStation o Discord já põe a logo no cabeçalho; dispensa o selo.
                if (nativa == null) pequena = runCatching {
                    if (logo != null) DiscordApi.externalAsset(token, appId, logo)
                    else PlatformBadge.png(plataforma)?.let { DiscordApi.imageRef(token, appId, it) }
                }.getOrNull()
            } catch (e: Exception) {
                erroImagem = e.message?.take(140)
            }
            preparando = false
            if ((grande != null || pequena != null) && active == preset.name) {
                PresenceService.start(
                    context,
                    preset.toActivity().copy(
                        largeImage = grande,
                        largeText = preset.name,
                        smallImage = pequena,
                        smallText = plataforma,
                        applicationId = appIdUsado,
                        platform = nativa,
                    ),
                )
            }
        }
    }

    editando?.let { preset ->
        LinkDialog(
            titulo = "Imagem de ${preset.name}",
            descricao = "Cole o link de uma imagem (termina em .png ou .jpg). Deixe vazio para voltar ao padrão.",
            atual = prefs.presetImage(preset.name),
            onFechar = { editando = null },
            onSalvar = { link ->
                prefs.setPresetImage(preset.name, link)
                versao++
                editando = null
            },
        )
    }

    editandoPlataforma?.let { plataforma ->
        LinkDialog(
            titulo = "Logo de $plataforma",
            descricao = "Cole o link da logo desta plataforma. Ela aparece como ícone pequeno na presença de todos os jogos do grupo.",
            atual = prefs.platformImage(plataforma),
            onFechar = { editandoPlataforma = null },
            onSalvar = { link ->
                prefs.setPlatformImage(plataforma, link)
                versao++
                editandoPlataforma = null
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
                "Toque para ativar. Toque na capa para trocar a imagem, ou no nome da plataforma para definir a logo dela.",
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
                    key(group.title, versao) {
                        CabecalhoPlataforma(
                            titulo = group.title,
                            logo = prefs.platformImage(group.title),
                            onTrocarLogo = { editandoPlataforma = group.title },
                        )
                    }
                    group.presets.forEach { preset ->
                        key(preset.name, versao) {
                            PresetRow(
                                preset = preset,
                                isActive = active == preset.name,
                                custom = prefs.presetImage(preset.name),
                                onClick = { ativar(preset, group.title) },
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
private fun CabecalhoPlataforma(titulo: String, logo: String?, onTrocarLogo: () -> Unit) {
    val emblema: ImageBitmap? = remember(titulo) {
        if (logo != null) null
        else PlatformBadge.png(titulo, 96)?.let {
            android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size).asImageBitmap()
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onTrocarLogo),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (logo != null) {
            AsyncImage(
                logo, null,
                Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.width(8.dp))
        } else if (emblema != null) {
            Image(emblema, null, Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
            Spacer(Modifier.width(8.dp))
        }
        SectionLabel(titulo)
        Spacer(Modifier.width(8.dp))
        Text(
            if (logo == null) "trocar logo" else "trocar",
            style = MaterialTheme.typography.labelSmall, color = RpmColors.Gold,
        )
    }
}

@Composable
private fun LinkDialog(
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
