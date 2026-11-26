package com.pedrowyu.rpm.ui

import androidx.compose.material.icons.rounded.Check

import androidx.compose.ui.graphics.Color

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedrowyu.rpm.data.DiscordUser
import com.pedrowyu.rpm.data.Presets
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.launch

private sealed interface Route {
    object Home : Route
    object Custom : Route
    object AppRpm : Route
    object Media : Route
    object Music : Route
    object Roblox : Route
    object Auto : Route
    object Settings : Route
}

@Composable
fun HomeScreen(user: DiscordUser?, onLogout: () -> Unit) {
    var route by remember { mutableStateOf<Route>(Route.Home) }
    BackHandler(enabled = route != Route.Home) { route = Route.Home }

    Box(Modifier.fillMaxSize().glowBackground()) {
        when (route) {
            Route.Home -> FuncoesGrid(user, go = { route = it })
            Route.Custom -> CustomRpcScreen(user) { route = Route.Home }
            Route.AppRpm -> PresetsScreen("Presets RPM", Presets.appRpm) { route = Route.Home }
            Route.Media -> MediaScreen("Vídeos", listening = false) { route = Route.Home }
            Route.Music -> MediaScreen("Músicas", listening = true) { route = Route.Home }
            Route.Roblox -> RobloxScreen { route = Route.Home }
            Route.Auto -> AutoScreen { route = Route.Home }
            Route.Settings -> SettingsScreen(user, onLogout) { route = Route.Home }
        }
    }
}

@Composable
private fun FuncoesGrid(user: DiscordUser?, go: (Route) -> Unit) {
    val auto by PresenceService.auto.collectAsState()
    val running by PresenceService.running.collectAsState()

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Bem-vindo", color = RpmColors.Muted, style = MaterialTheme.typography.bodyMedium)
                Text(
                    user?.displayName ?: "…",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Avatar(user?.avatarUrl, 44.dp, dotColor = if (running) RpmColors.Online else null)
        }

        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionLabel("Funções")
            FuncGrid(
                listOf(
                    FuncItem(Icons.Filled.Edit, "Custom RPC", "Você cria do zero", Route.Custom),
                    FuncItem(Icons.Rounded.AutoMode, "Detecção automática", if (auto) "Ligado" else "Captura o app aberto", Route.Auto, active = auto),
                    FuncItem(Icons.Rounded.SportsEsports, "Presets RPM", "Jogos prontos com capa", Route.AppRpm),
                    FuncItem(Icons.Rounded.PlayCircle, "Vídeos", "YouTube, animes, séries", Route.Media),
                    FuncItem(Icons.Rounded.MusicNote, "Músicas", "O que você está ouvindo", Route.Music),
                    FuncItem(Icons.Rounded.Apps, "Roblox", "Mostre seu jogo", Route.Roblox),
                ),
                go,
            )
            Spacer(Modifier.height(4.dp))
            SectionLabel("Mais")
            GhostButton("Ajustes", { go(Route.Settings) }, icon = Icons.Rounded.Settings)
            Spacer(Modifier.height(16.dp))
        }
    }
}

private data class FuncItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val route: Route,
    val active: Boolean = false,
)

@Composable
private fun FuncGrid(items: List<FuncItem>, go: (Route) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { item -> FuncCard(item, Modifier.weight(1f)) { go(item.route) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FuncCard(item: FuncItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(150.dp).glass(22.dp).clickable(onClick = onClick).padding(16.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(RpmColors.Gold.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.icon, null, tint = RpmColors.Gold, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(item.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.active) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(RpmColors.Online))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (item.active) RpmColors.Online else RpmColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------- Ajustes ----------

@Composable
private fun SettingsScreen(user: DiscordUser?, onLogout: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }
    var appId by remember { mutableStateOf(prefs.appId) }


    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Ajustes", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard("Conta") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(user?.avatarUrl, 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(user?.displayName ?: "—", fontWeight = FontWeight.SemiBold)
                        if (user != null) Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                    }
                }
                GhostButton("Sair da conta", onLogout, Modifier.fillMaxWidth(),
                    icon = Icons.AutoMirrored.Rounded.ExitToApp, color = RpmColors.Danger)
            }

            SectionCard("Imagens") {
                Text(
                    "As imagens passam pelo aplicativo oficial do RPM. Não precisa configurar nada.",
                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Online,
                )
                Text(
                    "Avançado: usar outro aplicativo seu. Deixe vazio para usar o do RPM. " +
                        "Não use o ID de um bot: imagens por arquivo trocam a foto do aplicativo usado.",
                    style = MaterialTheme.typography.labelSmall, color = RpmColors.Muted,
                )
                RpmTextField(appId, { appId = it.filter { c -> c.isDigit() } }, "Application ID (opcional)")
                GhostButton("Salvar", { prefs.appId = appId }, Modifier.fillMaxWidth())
            }

            SectionCard("Idioma") {
                // Uma opção por linha: em inglês os nomes ficavam apertados lado a lado.
                Column {
                    listOf("auto" to "Automático", "pt" to "Português", "en" to "English").forEach { (m, nome) ->
                        val sel = I18n.modo == m
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (sel) RpmColors.Gold.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { I18n.escolher(context, m) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                nome, Modifier.weight(1f),
                                color = if (sel) RpmColors.Gold else RpmColors.Text,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            if (sel) Icon(Icons.Rounded.Check, null, tint = RpmColors.Gold, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            SectionCard("Sobre") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, null, tint = RpmColors.Gold)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("RPM · Rich Presence Mobile", fontWeight = FontWeight.SemiBold)
                        Text("Versão 2.0.1", style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                    }
                }
            }

            WarningCard(
                "O RPM usa a sua conta para mostrar a presença, assim como o Kizzy. Isso vai contra os " +
                    "Termos do Discord e existe um risco pequeno de punição. Use por sua conta e risco."
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
