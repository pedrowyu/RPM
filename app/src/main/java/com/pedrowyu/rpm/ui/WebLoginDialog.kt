package com.pedrowyu.rpm.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.delay
import org.json.JSONArray

// Chrome de celular sem o "; wv" (com ele o Discord serve a página "abrir no app").
private const val UA_CELULAR =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val UA_PC =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

// O Discord esconde window.localStorage da página; um iframe novo ainda enxerga o token.
private const val PEGA_TOKEN_JS = """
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

private fun lerToken(raw: String?): String? {
    if (raw == null || raw == "null") return null
    val v = runCatching { JSONArray("[$raw]").getString(0) }.getOrNull() ?: return null
    return v.trim('"').takeIf { it.length > 20 }
}

/**
 * Login pelo próprio site do Discord, como o Kizzy faz: a pessoa entra normalmente
 * (com captcha e código de 2 etapas do próprio Discord) e o RPM só lê o token no fim.
 *
 * Fica numa janela própria (Dialog) de propósito: dentro das telas animadas do app a
 * página da web era desenhada numa camada que o Android pinta de preto.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginDialog(onClose: () -> Unit, onToken: (String) -> Unit) {
    var progresso by remember { mutableIntStateOf(0) }
    var modoPc by remember { mutableStateOf(false) }
    var capturado by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val tokenOk by rememberUpdatedState(onToken)

    // Procura o token a cada segundo; ele aparece assim que o login termina.
    LaunchedEffect(web) {
        val v = web ?: return@LaunchedEffect
        while (!capturado) {
            delay(1_000)
            v.evaluateJavascript(PEGA_TOKEN_JS) { raw ->
                val t = lerToken(raw)
                if (t != null && !capturado) {
                    capturado = true
                    // Limpa a sessão do site: o token continua valendo, só não fica nada salvo aqui.
                    CookieManager.getInstance().removeAllCookies(null)
                    WebStorage.getInstance().deleteAllData()
                    tokenOk(t)
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(RpmColors.Bg).safeDrawingPadding()) {
            TopBar("Entrar pelo Discord", onClose)
            Row(Modifier.padding(start = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = RpmColors.Online, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("discord.com · site oficial", style = MaterialTheme.typography.labelMedium, color = RpmColors.Muted)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    modoPc = !modoPc
                    web?.settings?.userAgentString = if (modoPc) UA_PC else UA_CELULAR
                    web?.loadUrl("https://discord.com/login")
                }) {
                    Text(if (modoPc) "Versão celular" else "Versão PC", color = RpmColors.Gold)
                }
            }
            if (progresso in 1..99) {
                LinearProgressIndicator(
                    progress = { progresso / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = RpmColors.Gold,
                    trackColor = Color.Transparent,
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        // Começa sempre limpo, para não reaproveitar uma sessão antiga.
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                        WebView(ctx).apply {
                            // Sem isto a página mede altura 0 e o Discord não desenha nada.
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(0xFF080607.toInt())
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.userAgentString = UA_CELULAR
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) {
                                    progresso = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                // Links discord:// e intent:// ("abrir no app") são ignorados.
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val s = request.url.scheme
                                    return s != "http" && s != "https"
                                }
                            }
                            loadUrl("https://discord.com/login")
                            web = this
                        }
                    },
                    onRelease = { it.destroy() },
                )
                if (capturado) {
                    Column(
                        Modifier.matchParentSize().background(RpmColors.Bg),
                        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = RpmColors.Gold)
                        Text("Entrando…", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text(
                "Tela preta ou travada? Toque em \"Versão PC\" acima.",
                color = RpmColors.Muted,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.fillMaxWidth().padding(10.dp),
            )
        }
    }
}
