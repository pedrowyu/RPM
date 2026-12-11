package com.pedrowyu.rpm.ui

import androidx.compose.material.icons.rounded.BatteryAlert

import com.pedrowyu.rpm.data.Atualizacao

import androidx.compose.ui.graphics.Brush

import androidx.compose.material.icons.rounded.SystemUpdate

import androidx.activity.result.contract.ActivityResultContracts

import androidx.activity.compose.rememberLauncherForActivityResult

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
    object Novidades : Route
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
            Route.Settings -> SettingsScreen(user, onLogout, onNovidades = { route = Route.Novidades }) { route = Route.Home }
            Route.Novidades -> NovidadesScreen { route = Route.Settings }
        }
    }
}

@Composable
private fun FuncoesGrid(user: DiscordUser?, go: (Route) -> Unit) {
    val auto by PresenceService.auto.collectAsState()
    val running by PresenceService.running.collectAsState()
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }

    var nova by remember { mutableStateOf<Atualizacao.Versao?>(null) }
    var notaAtual by remember { mutableStateOf<Atualizacao.Nota?>(null) }
    LaunchedEffect(Unit) {
        nova = Atualizacao.novaVersao(context)
        // Acabou de atualizar? Mostra uma vez o que mudou nesta versão.
        val inst = Atualizacao.instalada(context)
        if (prefs.novidadesVistas < inst.codigo) {
            notaAtual = Atualizacao.novidades().firstOrNull { it.versao == inst.nome }
            if (notaAtual == null) prefs.novidadesVistas = inst.codigo
        }
    }
    notaAtual?.let { n ->
        AlertDialog(
            onDismissRequest = { prefs.novidadesVistas = Atualizacao.instalada(context).codigo; notaAtual = null },
            containerColor = RpmColors.BgElev,
            title = { Text("Novidades da versão ${n.versao}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (if (I18n.ingles && n.itensEn.isNotEmpty()) n.itensEn else n.itens).forEach {
                        Row {
                            Text("•", color = RpmColors.Gold, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(it, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { prefs.novidadesVistas = Atualizacao.instalada(context).codigo; notaAtual = null }) {
                    Text("Legal!", color = RpmColors.Gold)
                }
            },
        )
    }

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
            nova?.let { v ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(RpmColors.Gold.copy(alpha = 0.22f), RpmColors.Gold.copy(alpha = 0.06f))))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SystemUpdate, null, tint = RpmColors.Gold)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Nova versão ${v.nome} disponível", fontWeight = FontWeight.Bold)
                            Text("Baixe e instale por cima. Suas configurações continuam.",
                                style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GradientButton("Baixar", {
                            runCatching {
                                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Atualizacao.APK)))
                            }
                        }, Modifier.weight(1f))
                        GhostButton("Novidades", { go(Route.Novidades) }, Modifier.weight(1f))
                    }
                }
            }
            // Sem liberar a bateria, o Android derruba o status com o app em segundo plano.
            var bateriaLivre by remember { mutableStateOf(bateriaSemRestricao(context)) }
            val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
            DisposableEffect(lifecycle) {
                val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                    if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) bateriaLivre = bateriaSemRestricao(context)
                }
                lifecycle.lifecycle.addObserver(obs)
                onDispose { lifecycle.lifecycle.removeObserver(obs) }
            }
            if (!bateriaLivre) {
                Column(
                    Modifier.fillMaxWidth().glass(22.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BatteryAlert, null, tint = RpmColors.Gold)
                        Spacer(Modifier.width(10.dp))
                        Text("Evite que o status caia", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "O Android desliga apps em segundo plano para economizar bateria. Libere o RPM para o status não sumir com a tela apagada ou o app fechado.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                    GradientButton("Liberar bateria", { pedirBateria(context) }, Modifier.fillMaxWidth())
                    Text(
                        "Xiaomi, Redmi e POCO: em Ajustes > Apps > RPM, ative também \"Início automático\" e deixe a bateria em \"Sem restrições\".",
                        style = MaterialTheme.typography.labelSmall, color = RpmColors.Muted,
                    )
                }
            }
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
private fun SettingsScreen(user: DiscordUser?, onLogout: () -> Unit, onNovidades: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { com.pedrowyu.rpm.data.Prefs(context) }
    var appId by remember { mutableStateOf(prefs.appId) }
    val instalada = remember { Atualizacao.instalada(context) }
    val scope = rememberCoroutineScope()
    var verificacao by remember { mutableStateOf<String?>(null) }
    var backupMsg by remember { mutableStateOf<String?>(null) }

    // Backup: status salvos, favoritos e ajustes num arquivo .json (sem token nem sessão do Roblox).
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) backupMsg = runCatching {
            val o = org.json.JSONObject()
                .put("app", "RPM").put("backup", 1).put("versao", instalada.nome)
                .put("idioma", I18n.modo).put("prefs", prefs.exportar())
            context.contentResolver.openOutputStream(uri)!!.use { it.write(o.toString(2).toByteArray()) }
            "Backup salvo."
        }.getOrElse { "Não deu para salvar: ${it.message}" }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backupMsg = runCatching {
            val o = org.json.JSONObject(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
            require(o.optString("app") == "RPM") { "esse arquivo não é um backup do RPM" }
            prefs.importar(o.getJSONObject("prefs"))
            o.optString("idioma").takeIf { it.isNotBlank() }?.let { I18n.escolher(context, it) }
            appId = prefs.appId
            "Backup restaurado."
        }.getOrElse { "Não deu para restaurar: ${it.message}" }
    }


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

            if (com.pedrowyu.rpm.data.TokenStore(context).get() == com.pedrowyu.rpm.data.TokenStore.LOCAL) {
                SectionCard("Modo sem login") {
                    Text(
                        "O status sai pelo app do Discord deste celular, na conta logada nele. Deixe o Discord instalado e logado. " +
                            "Para usar uma conta com login (com o selo do PlayStation/Xbox), toque em Sair da conta e entre com o Discord.",
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                }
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

            SectionCard("Atualizações") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, null, tint = RpmColors.Gold)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("RPM · Rich Presence Mobile", fontWeight = FontWeight.SemiBold)
                        Text("Versão ${instalada.nome}", style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Novidades", onNovidades, Modifier.weight(1f))
                    GhostButton("Verificar", {
                        verificacao = "Verificando…"
                        scope.launch {
                            val v = Atualizacao.novaVersao(context)
                            verificacao = if (v != null) "Nova versão ${v.nome} disponível" else "Você está na versão mais nova."
                        }
                    }, Modifier.weight(1f))
                }
                verificacao?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall,
                        color = if (it.startsWith("Nova")) RpmColors.Gold else RpmColors.Muted)
                    if (it.startsWith("Nova")) GradientButton("Baixar", {
                        runCatching {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Atualizacao.APK)))
                        }
                    }, Modifier.fillMaxWidth())
                }
            }

            SectionCard("Backup") {
                Text(
                    "Leve seus status salvos, favoritos e ajustes para outro celular. O login não vai junto.",
                    style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Exportar", { exportar.launch("rpm-backup.json") }, Modifier.weight(1f))
                    GhostButton("Importar", { importar.launch(arrayOf("application/json", "text/plain", "*/*")) }, Modifier.weight(1f))
                }
                backupMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall,
                        color = if (it.startsWith("Não")) RpmColors.Danger else RpmColors.Online)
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

private fun bateriaSemRestricao(context: android.content.Context): Boolean =
    (context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager)
        .isIgnoringBatteryOptimizations(context.packageName)

@android.annotation.SuppressLint("BatteryLife")
private fun pedirBateria(context: android.content.Context) {
    val pedido = android.content.Intent(
        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        android.net.Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(pedido) }.onFailure {
        // Alguns celulares não têm a janela direta: abre a lista de otimização de bateria.
        runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
}
