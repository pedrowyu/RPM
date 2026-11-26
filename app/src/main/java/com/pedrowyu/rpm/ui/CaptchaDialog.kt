package com.pedrowyu.rpm.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pedrowyu.rpm.data.LoginResult
import com.pedrowyu.rpm.ui.theme.RpmColors
import org.json.JSONObject

/**
 * Mostra o desafio "não sou um robô" (hCaptcha) que o Discord pediu, dentro do app.
 * A página é carregada como se fosse do discord.com, porque o hCaptcha só aceita o
 * desafio no site dono dele. A pessoa resolve e a resposta volta para o login.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CaptchaDialog(
    pedido: LoginResult.NeedsCaptcha,
    onResolvido: (String) -> Unit,
    onCancelar: () -> Unit,
) {
    val resolvido by rememberUpdatedState(onResolvido)
    var falha by remember { mutableStateOf<String?>(null) }

    val html = remember(pedido) {
        """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <style>
          html,body{margin:0;background:#080607;color:#F6EFE2;font-family:sans-serif}
          #c{display:flex;justify-content:center;padding-top:24px}
        </style>
        <script>
          function iniciar(){
            var id = hcaptcha.render('c', {
              sitekey: ${JSONObject.quote(pedido.sitekey)},
              theme: 'dark',
              callback: function(t){ RPM.token(t); },
              'error-callback': function(e){ RPM.erro(String(e)); },
              'expired-callback': function(){ RPM.erro('expirou, resolva de novo'); }
            });
            var rq = ${pedido.rqdata?.let { JSONObject.quote(it) } ?: "null"};
            if (rq) hcaptcha.setData(id, { rqdata: rq });
          }
        </script>
        <script src="https://js.hcaptcha.com/1/api.js?render=explicit&onload=iniciar" async defer></script>
        </head><body><div id="c"></div></body></html>
        """.trimIndent()
    }

    Dialog(onDismissRequest = onCancelar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(RpmColors.Bg).safeDrawingPadding()) {
            TopBar("Verificação de robô", onCancelar)
            Text(
                "O Discord quer confirmar que você não é um robô. Resolva o desafio abaixo e o login continua sozinho.",
                color = RpmColors.Muted,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            falha?.let {
                Text("Erro no captcha: $it", color = RpmColors.Danger, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                        setBackgroundColor(0xFF080607.toInt())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = WebViewClient()
                        val main = Handler(Looper.getMainLooper())
                        addJavascriptInterface(object {
                            @JavascriptInterface fun token(t: String) { main.post { resolvido(t) } }
                            @JavascriptInterface fun erro(e: String) { main.post { falha = e } }
                        }, "RPM")
                        loadDataWithBaseURL("https://discord.com/login", html, "text/html", "utf-8", null)
                    }
                },
            )
        }
    }
}
