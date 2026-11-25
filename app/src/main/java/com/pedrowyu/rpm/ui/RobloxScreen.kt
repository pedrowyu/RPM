package com.pedrowyu.rpm.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.data.RobloxApi
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun RobloxScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { RobloxApi.store(context) }
    val prefs = remember { Prefs(context) }

    var cookie by remember { mutableStateOf(store.get()) }
    var usuario by remember { mutableStateOf<RobloxApi.Usuario?>(null) }
    var avatar by remember { mutableStateOf<String?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    var tela by remember { mutableStateOf("inicio") }   // inicio | login | cookie
    var detalhe by remember { mutableStateOf(prefs.robloxDetail) }

    val ligado by PresenceService.roblox.collectAsState()
    val detectado by PresenceService.detected.collectAsState()

    LaunchedEffect(cookie) {
        val c = cookie ?: run { usuario = null; return@LaunchedEffect }
        try {
            val u = RobloxApi.eu(c)
            usuario = u
            avatar = RobloxApi.avatar(u.id)
            erro = null
        } catch (e: Exception) {
            erro = e.message
            if (e is RobloxApi.SessaoInvalida) { store.clear(); cookie = null }
        }
    }

    fun salvar(c: String) {
        store.save(c)
        cookie = c
        tela = "inicio"
    }

    when (tela) {
        "login" -> { RobloxLogin(onBack = { tela = "inicio" }, onCookie = ::salvar); return }
        "cookie" -> { RobloxCookieManual(onBack = { tela = "inicio" }, onCookie = ::salvar); return }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Roblox", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (cookie == null) {
                Text(
                    "Conecte sua conta Roblox para o RPM mostrar em qual jogo você está, com a capa " +
                        "do jogo e botões para entrar no mesmo servidor ou ver a página.",
                    color = RpmColors.Muted,
                )
                GradientButton("Conectar conta Roblox", { tela = "login" }, Modifier.fillMaxWidth())
                TextButton(onClick = { tela = "cookie" }) { Text("Colar sessão manualmente", color = RpmColors.Muted) }
                erro?.let { Text(it, color = RpmColors.Danger, style = MaterialTheme.typography.bodySmall) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, null, tint = RpmColors.Online, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "A sessão fica criptografada só neste aparelho.",
                        style = MaterialTheme.typography.labelMedium, color = RpmColors.Muted,
                    )
                }
                return@Column
            }

            SectionCard("Conta") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(RpmColors.GlassStrong)) {
                        avatar?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(usuario?.apelido ?: "Carregando…", fontWeight = FontWeight.SemiBold)
                        usuario?.let { Text("@${it.nome}", style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted) }
                    }
                }
                erro?.let { Text(it, color = RpmColors.Danger, style = MaterialTheme.typography.bodySmall) }
            }

            SectionCard("Mostrar o jogo que estou jogando") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (detalhe) "Aparece o jogo, a capa, quem criou e os botões Entrar no jogo e Página do jogo."
                        else "Aparece só \"Jogando Roblox\".",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted,
                    )
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = detalhe,
                        onCheckedChange = { detalhe = it; prefs.robloxDetail = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = RpmColors.OnGold, checkedTrackColor = RpmColors.Gold,
                            uncheckedThumbColor = RpmColors.Muted, uncheckedTrackColor = RpmColors.GlassStrong,
                            uncheckedBorderColor = RpmColors.Outline,
                        ),
                    )
                }
            }

            if (ligado) {
                StatusPill(detectado ?: "Procurando seu jogo…", RpmColors.Online)
                GhostButton("Desligar", { PresenceService.stop(context) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Close)
            } else {
                GradientButton(
                    "Ativar Roblox no perfil",
                    { PresenceService.startRoblox(context) },
                    Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow,
                )
            }

            WarningCard(
                "Atualiza a cada 15 segundos. Os botões só aparecem para quem vê o seu perfil, " +
                    "não para você mesmo."
            )

            GhostButton(
                "Desconectar conta Roblox",
                {
                    scope.launch {
                        if (ligado) PresenceService.stop(context)
                        store.clear()
                        cookie = null
                    }
                },
                Modifier.fillMaxWidth(), color = RpmColors.Danger,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

/** Login no site do Roblox; quando a sessão aparece nos cookies, ela é guardada. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RobloxLogin(onBack: () -> Unit, onCookie: (String) -> Unit) {
    var pronto by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val cm = CookieManager.getInstance()
        while (!pronto) {
            delay(1_500)
            val c = cm.getCookie("https://www.roblox.com")
                ?.split(";")?.map { it.trim() }
                ?.firstOrNull { it.startsWith(".ROBLOSECURITY=") }
                ?.substringAfter("=")
            if (!c.isNullOrBlank()) {
                pronto = true
                cm.removeAllCookies(null)
                onCookie(c)
            }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Entrar no Roblox", onBack)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                    setBackgroundColor(RpmColors.BgElev.toArgb())
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = MOBILE_UA
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val s = request.url.scheme
                            return s != "http" && s != "https"
                        }
                    }
                    loadUrl("https://www.roblox.com/login")
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

@Composable
private fun RobloxCookieManual(onBack: () -> Unit, onCookie: (String) -> Unit) {
    var texto by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Sessão do Roblox", onBack)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                "Cole o valor do cookie .ROBLOSECURITY da sua conta. Ele fica criptografado só neste aparelho.",
                color = RpmColors.Muted,
            )
            RpmTextField(
                texto, { texto = it.trim().removePrefix(".ROBLOSECURITY=") }, "Sessão",
                visualTransformation = PasswordVisualTransformation(),
            )
            WarningCard("Nunca passe esse valor para ninguém: ele dá acesso total à sua conta Roblox.")
            GradientButton("Salvar", { onCookie(texto) }, Modifier.fillMaxWidth(), enabled = texto.length > 50)
        }
    }
}
