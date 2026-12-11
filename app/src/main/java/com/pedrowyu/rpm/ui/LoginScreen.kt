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
fun WelcomeScreen(onSiteLogin: () -> Unit, onSemLogin: () -> Unit, onTokenLogin: () -> Unit) {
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
            GradientButton("Entrar com Discord", onSiteLogin, Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            Spacer(Modifier.height(10.dp))
            GhostButton("Usar sem login (app do Discord)", onSemLogin, Modifier.fillMaxWidth())
            Text(
                "Sem login, o status sai pelo app do Discord instalado neste celular, na conta logada nele.",
                style = MaterialTheme.typography.labelSmall, color = RpmColors.Muted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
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
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(RpmColors.Gold.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = RpmColors.Gold, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
        }
    }
}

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
                        Text(if (visible) "Ocultar" else "Mostrar", color = RpmColors.Gold)
                    }
                },
            )
            WarningCard("Nunca envie seu token para ninguém. Quem tem o token tem acesso total à sua conta.")
            GradientButton("Continuar", { onToken(text) }, Modifier.fillMaxWidth(), enabled = text.length > 20)
        }
    }
}
