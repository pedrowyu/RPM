package com.pedrowyu.rpm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors

@Composable
fun AutoScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val auto by PresenceService.auto.collectAsState()
    val detected by PresenceService.detected.collectAsState()
    val preview by PresenceService.autoActivity.collectAsState()
    val status by PresenceService.status.collectAsState()
    val imageError by PresenceService.imageError.collectAsState()
    val diag by PresenceService.autoDiag.collectAsState()

    // Reavalia a permissão ao voltar das Configurações do Android.
    var showPicker by remember { mutableStateOf(false) }
    var hasPerm by remember { mutableStateOf(AppDetector.hasPermission(context)) }
    val selectedCount = remember(showPicker) { com.pedrowyu.rpm.data.Prefs(context).selectedApps.size }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) hasPerm = AppDetector.hasPermission(context) }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    if (showPicker) {
        AppPickerScreen { showPicker = false }
        return
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Detecção automática", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(RpmColors.Brand),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.AutoMode, null, tint = RpmColors.OnGold, modifier = Modifier.size(42.dp)) }
            Text(
                "O RPM muda sua presença sozinho conforme o app que você abre.",
                color = RpmColors.Muted, textAlign = TextAlign.Center,
            )

            if (!hasPerm) {
                SectionCard("Permissão necessária") {
                    Text(
                        "Para ver qual app está aberto, o Android pede a permissão de Acesso de uso. " +
                            "Toque abaixo, encontre o RPM na lista e ative.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                    GradientButton("Abrir configuração", { context.startActivity(AppDetector.permissionIntent()) }, Modifier.fillMaxWidth())
                }
            } else {
                SectionCard(if (auto) "Em funcionamento" else "Pronto") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(if (auto) RpmColors.Online else RpmColors.Muted))
                        Spacer(Modifier.width(10.dp))
                        Text(if (auto) (detected?.let { "Mostrando: $it" } ?: status) else "Detecção desligada")
                    }
                    imageError?.let {
                        Text("Ícone: $it", color = RpmColors.Danger, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!auto) {
                        GradientButton("Ligar detecção", { PresenceService.startAuto(context) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
                    } else {
                        GhostButton("Desligar", { PresenceService.stop(context) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Close)
                    }
                }

                if (auto) {
                    preview?.let { activity ->
                        SectionCard("Prévia da atividade") {
                            Text("Prévia local do último status enviado; não confirma a exibição no Discord.",
                                style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                            ActivityPreviewCard(
                                user = null, type = activity.type, name = activity.name,
                                details = activity.details.orEmpty(), state = activity.state.orEmpty(),
                                showTime = activity.startTimestamp != null || activity.endTimestamp != null,
                                imagem = activity.largeImage?.takeIf { it.startsWith("https://") },
                                inicio = activity.startTimestamp, fim = activity.endTimestamp,
                                botoes = activity.buttons.map { it.first },
                            )
                        }
                    }
                }

                SectionCard("Deep Presence") {
                    var deep by remember { mutableStateOf(com.pedrowyu.rpm.data.Prefs(context).deepPresence) }
                    var mediaAccess by remember { mutableStateOf(com.pedrowyu.rpm.data.MediaReader.hasAccess(context)) }
                    DisposableEffect(lifecycle) {
                        val obs = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) mediaAccess = com.pedrowyu.rpm.data.MediaReader.hasAccess(context)
                        }
                        lifecycle.addObserver(obs)
                        onDispose { lifecycle.removeObserver(obs) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Mostrar atividade detalhada", modifier = Modifier.weight(1f))
                        Switch(checked = deep, onCheckedChange = {
                            deep = it
                            com.pedrowyu.rpm.data.Prefs(context).deepPresence = it
                        })
                    }
                    Text("Mostra a mídia do app aberto e o jogo do Roblox vinculado. Sem dados, mostra só o nome do app.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                    Text("Não lê conversas nem mostra IDs de servidores privados. Você escolhe os apps abaixo.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                    if (deep) {
                        var catalogs by remember { mutableStateOf(com.pedrowyu.rpm.data.Prefs(context).activityCatalogs) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Buscar capas e metadados", modifier = Modifier.weight(1f))
                            Switch(checked = catalogs, onCheckedChange = {
                                catalogs = it
                                com.pedrowyu.rpm.data.Prefs(context).activityCatalogs = it
                            })
                        }
                        Text("Opcional: envia títulos de mídias compatíveis ao AniList, TVmaze, iTunes ou Deezer para buscar capas.",
                            style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                    }
                    if (deep) {
                        var bridge by remember { mutableStateOf(com.pedrowyu.rpm.data.Prefs(context).gameBridge) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Game Bridge", modifier = Modifier.weight(1f))
                            Switch(checked = bridge, onCheckedChange = {
                                bridge = it
                                com.pedrowyu.rpm.data.Prefs(context).gameBridge = it
                                if (!it) com.pedrowyu.rpm.data.GamePresenceBridge.store.clear()
                            })
                        }
                        Text("Recebe mapa, modo e progresso de jogos que integram o RPM. Selecione os jogos abaixo.",
                            style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                        if (bridge && selectedCount == 0) Text("Escolha pelo menos um jogo.",
                            color = RpmColors.Gold, style = MaterialTheme.typography.bodySmall)
                    }
                    if (deep) {
                        Text(if (mediaAccess) "Acesso à mídia autorizado" else "Acesso à mídia necessário para títulos, artistas e vídeos.",
                            color = if (mediaAccess) RpmColors.Muted else RpmColors.Danger,
                            style = MaterialTheme.typography.bodySmall)
                        GhostButton("Configurar acesso à mídia", { context.startActivity(com.pedrowyu.rpm.data.MediaReader.settingsIntent()) }, Modifier.fillMaxWidth())
                    }
                }

                SectionCard("Ao sair do app") {
                    var manter by remember { mutableIntStateOf(com.pedrowyu.rpm.data.Prefs(context).autoManter) }
                    Text(
                        "Abrir o Discord para ver seu perfil ou voltar ao RPM nunca tira o status.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                    listOf(
                        0 to "O status some na hora",
                        5 to "Mantém por 5 minutos",
                        10 to "Mantém por 10 minutos",
                        30 to "Mantém por 30 minutos",
                        -1 to "Mantém até abrir outro app da lista",
                    ).forEach { (v, nome) ->
                        OpcaoComPrevia(nome, manter == v, {
                            manter = v
                            com.pedrowyu.rpm.data.Prefs(context).autoManter = v
                        })
                    }
                }

                if (auto && diag.isNotEmpty()) {
                    SectionCard("Diagnóstico") {
                        diag.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted) }
                        Text(
                            "Abra o app que você quer mostrar, volte aqui e tire um print desta parte.",
                            style = MaterialTheme.typography.labelSmall, color = RpmColors.Gold,
                        )
                    }
                }

                SectionCard("Quais apps") {
                    Text(
                        if (selectedCount == 0) "Agora: qualquer app que você abrir."
                        else "Agora: $selectedCount app(s) escolhidos.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                    GhostButton("Escolher apps do aparelho", { showPicker = true }, Modifier.fillMaxWidth())
                }
            }

            WarningCard("Detalhes dependem dos dados que o aplicativo disponibiliza. Alguns apps podem aparecer sem capa.")
            Spacer(Modifier.height(16.dp))
        }
    }
}
