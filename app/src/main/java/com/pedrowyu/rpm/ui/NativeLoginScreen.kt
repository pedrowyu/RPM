package com.pedrowyu.rpm.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.LoginResult
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.launch

@Composable
fun NativeLoginScreen(
    onBack: () -> Unit,
    onWebFallback: () -> Unit,
    onTokenFallback: () -> Unit,
    onToken: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }

    var mfaTicket by remember { mutableStateOf<String?>(null) }
    var mfaCode by remember { mutableStateOf("") }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var captcha by remember { mutableStateOf(false) }

    fun handle(result: LoginResult) {
        loading = false
        when (result) {
            is LoginResult.Success -> onToken(result.token)
            is LoginResult.NeedsMfa -> { mfaTicket = result.ticket; error = null }
            is LoginResult.NeedsCaptcha -> captcha = true
            is LoginResult.InvalidCredentials -> error = result.message
            is LoginResult.Error -> error = result.message
        }
    }

    fun submit() {
        error = null
        captcha = false
        loading = true
        scope.launch {
            val ticket = mfaTicket
            handle(
                if (ticket != null) DiscordApi.loginMfa(ticket, mfaCode)
                else DiscordApi.login(email.trim(), password)
            )
        }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding(),
    ) {
        TopBar(if (mfaTicket == null) "Entrar no Discord" else "Verificação", onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (mfaTicket == null) {
                Text(
                    "Entre com a sua conta do Discord. O RPM manda direto pro Discord e guarda só o token, criptografado neste aparelho.",
                    color = RpmColors.Muted,
                )
                RpmTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = "E-mail ou telefone",
                )
                RpmTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Senha",
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailing = {
                        TextButton(onClick = { showPass = !showPass }) {
                            Text(if (showPass) "Ocultar" else "Mostrar", color = RpmColors.Violet)
                        }
                    },
                )
            } else {
                Text(
                    "Sua conta tem verificação em duas etapas. Digite o código de 6 dígitos do seu app autenticador (ou um código de backup).",
                    color = RpmColors.Muted,
                )
                RpmTextField(
                    value = mfaCode,
                    onValueChange = { mfaCode = it.filter { c -> c.isDigit() }.take(8) },
                    label = "Código de verificação",
                )
            }

            if (error != null) {
                Text(error!!, color = RpmColors.Danger, style = MaterialTheme.typography.bodyMedium)
            }

            if (captcha) {
                WarningCard(
                    "O Discord pediu uma confirmação de robô (captcha), que não dá para resolver aqui. " +
                        "Use o login pelo navegador ou entre com o token."
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Pelo navegador", onWebFallback, Modifier.weight(1f))
                    GhostButton("Por token", onTokenFallback, Modifier.weight(1f))
                }
            }

            val canSubmit = if (mfaTicket == null) email.isNotBlank() && password.isNotBlank() else mfaCode.length >= 6
            GradientButton(
                text = if (loading) "Entrando…" else if (mfaTicket == null) "Entrar" else "Confirmar",
                onClick = { if (!loading) submit() },
                modifier = Modifier.fillMaxWidth(),
                enabled = canSubmit && !loading,
            )

            if (loading) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = RpmColors.Violet, modifier = Modifier.size(22.dp))
                }
            }

            if (mfaTicket == null && !captcha) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onWebFallback) { Text("Login pelo navegador", color = RpmColors.Muted) }
                    Text("·", color = RpmColors.Muted)
                    TextButton(onClick = onTokenFallback) { Text("Usar token", color = RpmColors.Muted) }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = RpmColors.Online, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Seu e-mail e senha não são salvos, só o token fica no aparelho.",
                    style = MaterialTheme.typography.labelMedium,
                    color = RpmColors.Muted,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
