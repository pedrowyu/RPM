package com.pedrowyu.rpm.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray

/**
 * Login pelo próprio site do Discord numa WebView.
 * Quando a página chega em /channels, lê o token do localStorage e limpa os dados da WebView.
 */
@Composable
fun LoginScreen(onToken: (String) -> Unit) {
    var manual by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Entre na sua conta do Discord",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = { manual = !manual }) {
                Text(if (manual) "Usar login" else "Colar token")
            }
        }
        if (manual) ManualToken(onToken) else DiscordWebLogin(onToken)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DiscordWebLogin(onToken: (String) -> Unit) {
    var captured by remember { mutableStateOf(false) }

    fun tryGrab(view: WebView, attempt: Int = 0) {
        view.evaluateJavascript(GRAB_TOKEN_JS) { raw ->
            val token = parseToken(raw)
            when {
                captured -> Unit
                token != null -> {
                    captured = true
                    CookieManager.getInstance().removeAllCookies(null)
                    WebStorage.getInstance().deleteAllData()
                    onToken(token)
                }
                attempt < 5 -> view.postDelayed({ tryGrab(view, attempt + 1) }, 1_000)
            }
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = object : WebViewClient() {
                    // O Discord é SPA: a navegação pós-login dispara isto, não onPageFinished.
                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                        if (!captured && url != null && "/channels" in url) tryGrab(view)
                    }
                }
                loadUrl("https://discord.com/login")
            }
        },
    )
}

@Composable
private fun ManualToken(onToken: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.trim() },
            label = { Text("Token") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { onToken(text) }, enabled = text.length > 20) { Text("Salvar") }
    }
}

// O Discord remove window.localStorage da página; um iframe novo ainda dá acesso a ele.
private const val GRAB_TOKEN_JS = """
(function(){
  try {
    var f = document.createElement('iframe');
    document.body.appendChild(f);
    var t = f.contentWindow.localStorage.getItem('token');
    f.remove();
    return t;
  } catch (e) { return null; }
})()
"""

private fun parseToken(raw: String?): String? {
    if (raw == null || raw == "null") return null
    // evaluateJavascript devolve o valor como JSON; o token em si também vem entre aspas.
    val value = runCatching { JSONArray("[$raw]").getString(0) }.getOrNull() ?: return null
    return value.trim('"').takeIf { it.length > 20 }
}
