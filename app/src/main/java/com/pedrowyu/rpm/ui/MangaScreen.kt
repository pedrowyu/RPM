package com.pedrowyu.rpm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pedrowyu.rpm.data.AniList
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.launch

/** Mostra no Discord o mangá lido no Mihon (e forks), pelo rastreamento do AniList. */
@Composable
fun MangaScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Prefs(context) }

    val ligado by PresenceService.manga.collectAsState()
    val detectado by PresenceService.detected.collectAsState()

    var usuario by remember { mutableStateOf(prefs.anilistUser) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var conferindo by remember { mutableStateOf(false) }
    var leitura by remember { mutableStateOf<AniList.Leitura?>(null) }

    var temPermissao by remember { mutableStateOf(AppDetector.hasPermission(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) temPermissao = AppDetector.hasPermission(context)
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(prefs.anilistUser) {
        if (prefs.anilistUser.isNotBlank()) leitura = AniList.mangaAtual(prefs.anilistUser)
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Mangás", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(78.dp).clip(CircleShape).background(RpmColors.Brand),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.AutoStories, null, tint = RpmColors.OnGold, modifier = Modifier.size(38.dp)) }
            Text(
                "Quando o Mihon (ou Komikku, TachiyomiSY, J2K, Kotatsu) estiver aberto, o seu perfil mostra o mangá, a capa e o capítulo.",
                color = RpmColors.Muted, textAlign = TextAlign.Center,
            )

            SectionCard("1. Conta do AniList") {
                Text(
                    "Ler mangá não aparece como mídia no Android, então o RPM usa o rastreamento do AniList. " +
                        "No Mihon: Mais → Configurações → Rastreamento → AniList, e entre na sua conta. " +
                        "Depois coloque aqui o seu nome de usuário do AniList.",
                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                )
                RpmTextField(usuario, { usuario = it.trim() }, "Usuário do AniList")
                GhostButton(
                    if (conferindo) "Conferindo…" else "Salvar",
                    {
                        if (!conferindo && usuario.isNotBlank()) {
                            conferindo = true
                            scope.launch {
                                if (AniList.existe(usuario)) {
                                    prefs.anilistUser = usuario
                                    leitura = AniList.mangaAtual(usuario)
                                    aviso = if (leitura == null) "Conta encontrada, mas sem mangá na lista \"Lendo\" ainda." else null
                                } else aviso = "Não achei esse usuário no AniList."
                                conferindo = false
                            }
                        }
                    },
                    Modifier.fillMaxWidth(),
                )
                aviso?.let { Text(it, color = RpmColors.Idle, style = MaterialTheme.typography.bodySmall) }
                leitura?.let {
                    Text(
                        "Último lido: ${it.obra.titulo} · capítulo ${it.progresso}",
                        color = RpmColors.Online, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            SectionCard("2. Acesso de uso") {
                Text(
                    if (temPermissao) "Liberado: o RPM sabe quando o Mihon está aberto."
                    else "Para saber quando o Mihon está aberto, o Android pede a permissão de Acesso de uso.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (temPermissao) RpmColors.Online else RpmColors.Muted,
                )
                if (!temPermissao) {
                    GradientButton("Abrir configuração", { context.startActivity(AppDetector.permissionIntent()) }, Modifier.fillMaxWidth())
                }
            }

            if (ligado) {
                StatusPill(detectado ?: "Esperando você abrir o Mihon", RpmColors.Online)
                GhostButton("Desligar", { PresenceService.stop(context) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Close)
            } else {
                GradientButton(
                    "Ligar mangás no perfil",
                    { PresenceService.startManga(context) },
                    Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow,
                    enabled = temPermissao,
                )
            }

            WarningCard(
                "O AniList só é atualizado quando o Mihon marca o capítulo como lido, então o capítulo " +
                    "mostrado é o último que você terminou. Sem conta do AniList, aparece só \"Lendo mangá\"."
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
