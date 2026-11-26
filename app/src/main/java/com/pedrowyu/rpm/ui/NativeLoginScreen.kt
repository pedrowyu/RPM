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
import com.pedrowyu.rpm.data.CaptchaResposta
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.LoginResult
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.launch

@Composable
fun NativeLoginScreen(
    onBack: () -> Unit,
    onTokenFallback: () -> Unit,
    onToken: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }

    var mfa by remember { mutableStateOf<LoginResult.NeedsMfa?>(null) }
    var mfaTipo by remember { mutableStateOf("totp") }
    var mfaCode by remember { mutableStateOf("") }
    var smsInfo by remember { mutableStateOf<String?>(null) }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var captcha by remember { mutableStateOf(false) }
    var desafio by remember { mutableStateOf<LoginResult.NeedsCaptcha?>(null) }

    fun handle(result: LoginResult) {
        loading = false
        when (result) {
            is LoginResult.Success -> onToken(result.token)
            is LoginResult.NeedsMfa -> {
                mfa = result; error = null; mfaCode = ""
                mfaTipo = when { result.totp -> "totp"; result.sms -> "sms"; else -> "backup" }
            }
            is LoginResult.NeedsCaptcha -> desafio = result
            is LoginResult.InvalidCredentials -> error = result.message
            is LoginResult.Error -> error = result.message
        }
    }

    fun submit(resposta: CaptchaResposta? = null) {
        error = null
        captcha = false
        loading = true
        scope.launch {
            val m = mfa
            if (m == null) {
                handle(DiscordApi.login(email.trim(), password, resposta))
                return@launch
            }
            var r = DiscordApi.loginMfa(m, mfaCode, mfaTipo, resposta)
            // O "ticket" da verificação vence rápido e o Discord passa a recusar qualquer código.
            // Se o código for recusado, refaz o login por trás (ticket novo) e tenta o mesmo código.
            if (r is LoginResult.InvalidCredentials && mfaTipo != "sms") {
                val novo = DiscordApi.login(email.trim(), password)
                if (novo is LoginResult.NeedsMfa) {
                    mfa = novo
                    r = DiscordApi.loginMfa(novo, mfaCode, mfaTipo)
                } else if (novo !is LoginResult.InvalidCredentials) {
                    r = novo
                }
            }
            handle(r)
        }
    }

    desafio?.let { d ->
        CaptchaDialog(
            pedido = d,
            onResolvido = { key ->
                desafio = null
                submit(CaptchaResposta(key, d.rqtoken, d.sessionId))
            },
            onCancelar = { desafio = null; captcha = true },
        )
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding(),
    ) {
        TopBar(if (mfa == null) "Entrar no Discord" else "Verificação", onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (mfa == null) {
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
                            Text(if (showPass) "Ocultar" else "Mostrar", color = RpmColors.Gold)
                        }
                    },
                )
            } else {
                val m = mfa!!
                Text(
                    when (mfaTipo) {
                        "sms" -> "Toque em \"Enviar SMS\" e digite o código de 6 dígitos que chegar no seu celular."
                        "backup" -> "Digite um dos seus códigos de backup do Discord (8 caracteres, com letras e números)."
                        else -> "Digite o código de 6 dígitos que aparece AGORA no seu app autenticador (Google Authenticator, Authy…). Ele muda a cada 30 segundos."
                    },
                    color = RpmColors.Muted,
                )
                // Escolha do tipo de código, só com os que a conta aceita.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOfNotNull(
                        "totp" to "Autenticador",
                        if (m.sms) "sms" to "SMS" else null,
                        "backup" to "Backup",
                    ).filter { it.first != "totp" || m.totp }.forEach { (tipo, nome) ->
                        val sel = mfaTipo == tipo
                        TextButton(onClick = { mfaTipo = tipo; mfaCode = ""; error = null }) {
                            Text(nome, color = if (sel) RpmColors.Gold else RpmColors.Muted)
                        }
                    }
                }
                if (mfaTipo == "sms") {
                    GhostButton(if (smsInfo == null) "Enviar SMS" else "Reenviar SMS", {
                        scope.launch {
                            DiscordApi.enviarSms(m)
                                .onSuccess { smsInfo = "Código enviado para $it"; error = null }
                                .onFailure { error = "Não deu para enviar o SMS: ${it.message}" }
                        }
                    }, Modifier.fillMaxWidth())
                    smsInfo?.let { Text(it, color = RpmColors.Muted, style = MaterialTheme.typography.bodySmall) }
                }
                RpmTextField(
                    value = mfaCode,
                    onValueChange = {
                        mfaCode = if (mfaTipo == "backup") it.filter { c -> c.isLetterOrDigit() || c == '-' }.take(9)
                        else it.filter { c -> c.isDigit() }.take(6)
                    },
                    label = "Código de verificação",
                )
            }

            if (error != null) {
                Text(error!!, color = RpmColors.Danger, style = MaterialTheme.typography.bodyMedium)
            }

            if (captcha) {
                WarningCard(
                    "O Discord pediu uma confirmação de robô (captcha). Toque em Entrar para resolver de novo, " +
                        "ou entre com o token."
                )
                GhostButton("Entrar por token", onTokenFallback, Modifier.fillMaxWidth())
            }

            val canSubmit = if (mfa == null) email.isNotBlank() && password.isNotBlank() else mfaCode.replace("-", "").length >= 6
            GradientButton(
                text = if (loading) "Entrando…" else if (mfa == null) "Entrar" else "Confirmar",
                onClick = { if (!loading) submit() },
                modifier = Modifier.fillMaxWidth(),
                enabled = canSubmit && !loading,
            )

            if (loading) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = RpmColors.Gold, modifier = Modifier.size(22.dp))
                }
            }

            if (mfa == null && !captcha) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
