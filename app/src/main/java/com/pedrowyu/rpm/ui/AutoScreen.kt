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
    val status by PresenceService.status.collectAsState()
    val imageError by PresenceService.imageError.collectAsState()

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

                SectionCard("Quais apps") {
                    Text(
                        if (selectedCount == 0) "Agora: qualquer app que você abrir."
                        else "Agora: $selectedCount app(s) escolhidos.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                    GhostButton("Escolher apps do aparelho", { showPicker = true }, Modifier.fillMaxWidth())
                }
            }

            WarningCard("A detecção mostra o nome do app aberto. Alguns apps aparecem sem ícone por enquanto.")
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun RobloxScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val running by PresenceService.running.collectAsState()
    var game by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Roblox", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Mostre que você está jogando Roblox. Escreva o nome do jogo (ex.: Blade Ball) " +
                    "e ative. A detecção automática pelo seu perfil do Roblox vem num próximo passo.",
                color = RpmColors.Muted,
            )
            SectionCard("Jogo") {
                RpmTextField(game, { game = it }, "Nome do jogo no Roblox")
            }
            GradientButton(
                "Ativar presença de Roblox",
                {
                    PresenceService.start(
                        context,
                        com.pedrowyu.rpm.gateway.RpcActivity(
                            name = "Roblox",
                            type = 0,
                            details = game.ifBlank { "Jogando Roblox" },
                            state = if (game.isNotBlank()) "Em um jogo" else null,
                            startTimestamp = System.currentTimeMillis(),
                        ),
                    )
                },
                Modifier.fillMaxWidth(),
                icon = Icons.Rounded.PlayArrow,
            )
            if (running) GhostButton("Parar", { PresenceService.stop(context) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Close)
            Spacer(Modifier.height(12.dp))
        }
    }
}
