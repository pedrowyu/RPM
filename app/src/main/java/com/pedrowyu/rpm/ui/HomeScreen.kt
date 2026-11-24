package com.pedrowyu.rpm.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedrowyu.rpm.data.DiscordUser
import com.pedrowyu.rpm.gateway.RpcActivity
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors

private val TYPES = listOf(0 to "Jogando", 2 to "Ouvindo", 3 to "Assistindo", 5 to "Competindo")

@Composable
fun HomeScreen(user: DiscordUser?, onLogout: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        bottomBar = { NavBar(tab) { tab = it } },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).glowBackground()) {
            when (tab) {
                0 -> PresenceTab(user)
                1 -> AutoTab()
                else -> SettingsTab(user, onLogout)
            }
        }
    }
}

@Composable
private fun NavBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        Triple(Icons.Rounded.Home, "Início", 0),
        Triple(Icons.Rounded.Star, "Automático", 1),
        Triple(Icons.Rounded.Settings, "Ajustes", 2),
    )
    Column {
        HorizontalDivider(color = RpmColors.Outline, thickness = 0.5.dp)
        NavigationBar(containerColor = RpmColors.Surface, tonalElevation = 0.dp) {
            items.forEach { (icon, label, index) ->
                NavigationBarItem(
                    selected = selected == index,
                    onClick = { onSelect(index) },
                    icon = { Icon(icon, label) },
                    label = { Text(label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = RpmColors.Text,
                        indicatorColor = RpmColors.Violet.copy(alpha = 0.35f),
                        unselectedIconColor = RpmColors.Muted,
                        unselectedTextColor = RpmColors.Muted,
                    ),
                )
            }
        }
    }
}

// ---------- Início ----------

@Composable
private fun PresenceTab(user: DiscordUser?) {
    val context = LocalContext.current
    val running by PresenceService.running.collectAsState()
    val online by PresenceService.online.collectAsState()
    val status by PresenceService.status.collectAsState()

    var name by rememberSaveable { mutableStateOf("Rich Presence Mobile") }
    var details by rememberSaveable { mutableStateOf("Feito no celular") }
    var state by rememberSaveable { mutableStateOf("via RPM") }
    var type by rememberSaveable { mutableIntStateOf(0) }
    var showTime by rememberSaveable { mutableStateOf(true) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun start() = PresenceService.start(
        context,
        RpcActivity(
            name = name.ifBlank { "App" },
            type = type,
            details = details.ifBlank { null },
            state = state.ifBlank { null },
            startTimestamp = if (showTime) System.currentTimeMillis() else null,
        ),
    )

    val statusColor = when {
        online -> RpmColors.Online
        running -> RpmColors.Idle
        else -> RpmColors.Muted
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Cabeçalho com a conta
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(user?.avatarUrl, 52.dp, dotColor = if (running) statusColor else null)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    user?.let { "Olá, ${it.displayName}" } ?: "Carregando…",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (user != null) Text("@${user.username}", color = RpmColors.Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        StatusPill(if (running) status else "Presença desligada", statusColor)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel("Prévia no seu perfil")
            ActivityPreviewCard(user, type, name, details, state, showTime)
        }

        SectionCard("Personalizar") {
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
                    checked = showTime,
                    onCheckedChange = { showTime = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = RpmColors.Violet,
                        uncheckedThumbColor = RpmColors.Muted,
                        uncheckedTrackColor = RpmColors.SurfaceHigh,
                        uncheckedBorderColor = RpmColors.Outline,
                    ),
                )
            }
        }

        if (!running) {
            GradientButton("Ativar presença", { start() }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton("Parar", { PresenceService.stop(context) }, Modifier.weight(1f), icon = Icons.Rounded.Close)
                GradientButton("Atualizar", { start() }, Modifier.weight(1f), icon = Icons.Rounded.Refresh)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun TypeSelector(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(RpmColors.SurfaceHigh)
            .padding(4.dp),
    ) {
        TYPES.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) RpmColors.Brand else SolidColor(Color.Transparent))
                    .clickable { onSelect(value) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = if (isSelected) Color.White else RpmColors.Muted,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

// ---------- Automático ----------

@Composable
private fun AutoTab() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(RpmColors.Brand),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Text("Detecção automática", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Abriu um app, o RPM muda sua presença sozinho. Sem precisar configurar nada.",
            color = RpmColors.Muted,
            textAlign = TextAlign.Center,
        )
        StatusPill("Em breve", RpmColors.Cyan)
        Spacer(Modifier.height(8.dp))
        Upcoming("Qualquer app", "Nome e ícone do app que estiver aberto")
        Upcoming("Roblox", "Mostra o jogo em que você está, como no PC")
        Upcoming("Spotify e YouTube Music", "Música, artista, capa e tempo")
    }
}

@Composable
private fun Upcoming(title: String, subtitle: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(RpmColors.Surface)
            .border(1.dp, RpmColors.Outline, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(RpmColors.Brand))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
        }
    }
}

// ---------- Ajustes ----------

@Composable
private fun SettingsTab(user: DiscordUser?, onLogout: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Ajustes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        SectionCard("Conta") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(user?.avatarUrl, 48.dp, ringColor = RpmColors.Surface)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(user?.displayName ?: "—", fontWeight = FontWeight.SemiBold)
                    if (user != null) Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                }
            }
            GhostButton(
                "Sair da conta",
                onLogout,
                Modifier.fillMaxWidth(),
                icon = Icons.AutoMirrored.Rounded.ExitToApp,
                color = RpmColors.Danger,
            )
        }

        SectionCard("Sobre") {
            InfoRow(Icons.Rounded.Info, "RPM · Rich Presence Mobile", "Versão 0.2.0")
        }

        WarningCard(
            "O RPM usa a sua conta para mostrar a presença, assim como o Kizzy. Isso vai contra os " +
                "Termos do Discord e existe um risco pequeno de punição. Use por sua conta e risco."
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = RpmColors.Violet)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
        }
    }
}
