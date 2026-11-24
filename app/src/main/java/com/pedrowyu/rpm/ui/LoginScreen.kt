package com.pedrowyu.rpm.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.delay
import org.json.JSONArray

// ---------- Boas-vindas ----------

@Composable
fun WelcomeScreen(onDiscordLogin: () -> Unit, onTokenLogin: () -> Unit) {
    Box(Modifier.fillMaxSize().glowBackground()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            BrandLogo(size = 96.dp)
            Spacer(Modifier.height(22.dp))
            Text("RPM", fontSize = 40.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
            Text("Rich Presence Mobile", color = RpmColors.Muted, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(40.dp))

            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Feature(Icons.Rounded.Edit, "Custom RPC do seu jeito", "Nome, textos, tipo e tempo no seu perfil")
                Feature(Icons.Rounded.Refresh, "Detecção automática", "Reconhece o app aberto · em breve")
                Feature(Icons.Rounded.Notifications, "Sempre ligado", "Continua ativo com o app fechado")
            }

            Spacer(Modifier.weight(1f))
            GradientButton("Entrar com Discord", onDiscordLogin, Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onTokenLogin) { Text("Tenho um token", color = RpmColors.Muted) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = RpmColors.Muted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Seu token fica só neste aparelho", style = MaterialTheme.typography.labelMedium, color = RpmColors.Muted)
            }
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(RpmColors.Violet.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = RpmColors.Violet, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
        }
    }
}

// ---------- Login pelo site do Discord ----------

/*
 * Correções do login:
 * - User-Agent de navegador de PC: com o padrão da WebView o Discord manda para a página
 *   "abrir no app" (link discord:// / intent://) e a tela ficava vazia.
 * - Links que não são http/https são bloqueados em vez de quebrar a página.
 * - Cookies de terceiros liberados para o captcha (hCaptcha) funcionar.
 * - O token é procurado a cada 1,5 s em qualquer página, sem depender da URL /channels.
 */
// UA de Chrome de celular SEM o "; wv": com o "wv" o Discord trata como WebView e
// entrega a página em branco. Assim ele serve o site mobile normal, mais leve e que renderiza.
private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginScreen(onBack: () -> Unit, onTokenFallback: () -> Unit, onToken: (String) -> Unit) {
    var progress by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var captured by remember { mutableStateOf(false) }
    var stuck by remember { mutableStateOf(false) }
    var diag by remember { mutableStateOf("iniciando…") }
    var webView by remember { mutableStateOf<WebView?>(null) }

    // Se em 12 s a página ainda não carregou direito, oferece a entrada por token.
    LaunchedEffect(progress) {
        if (progress < 100) {
            stuck = false
            delay(12_000)
            if (progress < 100) stuck = true
        }
    }

    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        while (!captured) {
            delay(1_500)
            view.evaluateJavascript(GRAB_TOKEN_JS) { raw ->
                val token = parseToken(raw)
                if (token != null && !captured) {
                    captured = true
                    CookieManager.getInstance().removeAllCookies(null)
                    WebStorage.getInstance().deleteAllData()
                    onToken(token)
                }
            }
            // Espia o conteudo real da pagina para o diag (so enquanto nao logou).
            if (!captured) view.evaluateJavascript(PROBE_JS) { raw ->
                val r = runCatching { JSONArray("[$raw]").getString(0) }.getOrNull()
                if (!r.isNullOrBlank() && r != "null") diag = r
            }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Entrar no Discord", onBack)
        Row(Modifier.padding(start = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = RpmColors.Online, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("discord.com · conexão segura", style = MaterialTheme.typography.labelMedium, color = RpmColors.Muted)
        }

        // Sem .clip() aqui: recortar uma WebView no Compose faz ela renderizar preta.
        Box(
            Modifier
                .fillMaxSize()
                .background(RpmColors.Surface),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        WebView.setWebContentsDebuggingEnabled(true)
                        // A pagina carrega mas nao pinta pela GPU nesta WebView;
                        // forcar renderizacao por software resolve a tela preta.
                        setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                        setBackgroundColor(RpmColors.Surface.toArgb())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.userAgentString = MOBILE_UA
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress
                            }

                            override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                                if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                                    diag = "JS: ${m.message().take(90)}"
                                }
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val scheme = request.url.scheme
                                if (scheme != "http" && scheme != "https") {
                                    diag = "link externo bloqueado: $scheme"
                                    return true
                                }
                                return false
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                diag = "carregando: ${url?.take(60)}"
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                diag = "carregou: ${url?.take(60)}"
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) {
                                    diag = "erro ${error.errorCode}: ${error.description}"
                                    failed = true
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView,
                                request: WebResourceRequest,
                                response: android.webkit.WebResourceResponse,
                            ) {
                                if (request.isForMainFrame) diag = "HTTP ${response.statusCode} em ${request.url.path}"
                            }

                            override fun onReceivedSslError(
                                view: WebView,
                                handler: android.webkit.SslErrorHandler,
                                error: android.net.http.SslError,
                            ) {
                                diag = "SSL erro ${error.primaryError}"
                                handler.cancel()
                            }
                        }
                        loadUrl("https://discord.com/login")
                        post { webView = this }
                    }
                },
                onRelease = { it.destroy() },
            )

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.TopCenter),
                    color = RpmColors.Violet,
                    trackColor = Color.Transparent,
                )
            }

            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Faixa de diagnóstico: manda um print disto se a tela ficar escura.
                Text(
                    "diag · ${progress}% · $diag",
                    color = RpmColors.Muted,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RpmColors.Bg.copy(alpha = 0.6f))
                        .padding(8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Recarregar", { webView?.reload() }, Modifier.weight(1f), icon = Icons.Rounded.Refresh)
                    GradientButton("Entrar por token", onTokenFallback, Modifier.weight(1f))
                }
            }

            if (failed) {
                Overlay {
                    Icon(Icons.Rounded.Warning, null, tint = RpmColors.Idle, modifier = Modifier.size(40.dp))
                    Text("Não foi possível abrir o Discord", fontWeight = FontWeight.Bold)
                    Text(diag, color = RpmColors.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                    GradientButton("Tentar de novo", { failed = false; webView?.reload() }, icon = Icons.Rounded.Refresh)
                    GhostButton("Entrar por token", onTokenFallback)
                }
            }

            if (captured) {
                Overlay {
                    CircularProgressIndicator(color = RpmColors.Violet)
                    Text("Entrando…", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.Overlay(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.matchParentSize().background(RpmColors.Surface).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

// ---------- Login por token ----------

@Composable
fun TokenLoginScreen(onBack: () -> Unit, onToken: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Entrar com token", onBack)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                "Cole o token da sua conta do Discord. Ele fica guardado criptografado só neste aparelho.",
                color = RpmColors.Muted,
            )
            RpmTextField(
                value = text,
                onValueChange = { text = it.trim() },
                label = "Token",
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                trailing = {
                    TextButton(onClick = { visible = !visible }) {
                        Text(if (visible) "Ocultar" else "Mostrar", color = RpmColors.Violet)
                    }
                },
            )
            WarningCard("Nunca envie seu token para ninguém. Quem tem o token tem acesso total à sua conta.")
            GradientButton("Continuar", { onToken(text) }, Modifier.fillMaxWidth(), enabled = text.length > 20)
        }
    }
}

// ---------- Captura do token ----------

// O Discord remove window.localStorage da página; um iframe novo ainda dá acesso a ele.
private const val GRAB_TOKEN_JS = """
(function(){
  try {
    if (!document.body) return null;
    var f = document.createElement('iframe');
    f.style.display = 'none';
    document.body.appendChild(f);
    var t = f.contentWindow.localStorage.getItem('token');
    f.remove();
    return t;
  } catch (e) { return null; }
})()
"""

// Relata o que existe no HTML: tamanho do texto, filhos do app-mount e um trecho do texto.
private const val PROBE_JS = """
(function(){
  try {
    var b = document.body;
    var txt = b ? b.innerText.replace(/\s+/g,' ').trim() : '';
    var m = document.querySelector('#app-mount');
    var kids = m ? m.children.length : -1;
    return 'len='+txt.length+' mount='+kids+' | '+txt.slice(0,70);
  } catch (e) { return 'probe erro: '+e; }
})()
"""

private fun parseToken(raw: String?): String? {
    if (raw == null || raw == "null") return null
    // evaluateJavascript devolve o valor como JSON; o token em si também vem entre aspas.
    val value = runCatching { JSONArray("[$raw]").getString(0) }.getOrNull() ?: return null
    return value.trim('"').takeIf { it.length > 20 }
}
