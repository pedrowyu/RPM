package com.pedrowyu.rpm.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pedrowyu.rpm.sdk.SdkOficial
import com.pedrowyu.rpm.ui.theme.RpmColors

/** Tela de teste do SDK oficial do Discord. Não mexe no RPM normal. */
@Composable
fun SdkTesteScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { SdkOficial.ligar(context) }
    val status by SdkOficial.status.collectAsStateWithLifecycle()
    val log by SdkOficial.log.collectAsStateWithLifecycle()
    val logado by SdkOficial.logado.collectAsStateWithLifecycle()

    var nome by remember { mutableStateOf("God of War Ragnarök") }
    var tipo by remember { mutableIntStateOf(0) }
    var detalhes by remember { mutableStateOf("Teste do SDK oficial") }
    var estado by remember { mutableStateOf("RPM") }
    var imagem by remember { mutableStateOf("https://cdn.cloudflare.steamstatic.com/steam/apps/2322010/library_600x900.jpg") }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Teste: SDK oficial", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WarningCard(
                "Teste do login oficial do Discord: sem token, sem captcha e sem código. " +
                    "Precisa do app do Discord instalado. O RPM normal continua funcionando igual."
            )
            SectionCard("1. Login oficial") {
                Text("Situação: $status", color = if (logado) RpmColors.Online else RpmColors.Muted)
                GradientButton(
                    if (logado) "Conectado ✓" else "Entrar com Discord (oficial)",
                    { SdkOficial.entrar() }, Modifier.fillMaxWidth(), enabled = !logado,
                )
                if (logado) GhostButton("Apagar login oficial", { SdkOficial.sair() }, Modifier.fillMaxWidth())
            }
            SectionCard("2. Status de teste") {
                RpmTextField(nome, { nome = it }, "Nome (linha de cima)")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0 to "Jogando", 2 to "Ouvindo", 3 to "Assistindo").forEach { (t, n) ->
                        TextButton(onClick = { tipo = t }) {
                            Text(n, color = if (tipo == t) RpmColors.Gold else RpmColors.Muted)
                        }
                    }
                }
                RpmTextField(detalhes, { detalhes = it }, "Detalhes")
                RpmTextField(estado, { estado = it }, "Estado")
                RpmTextField(imagem, { imagem = it }, "Link da imagem")
                GradientButton("Mostrar no perfil", {
                    SdkOficial.mostrar(nome, tipo, detalhes, estado, imagem, nome,
                        "Página do jogo", "https://store.playstation.com")
                }, Modifier.fillMaxWidth(), enabled = logado)
                GhostButton("Limpar status", { SdkOficial.limpar() }, Modifier.fillMaxWidth())
            }
            SectionCard("Registro") {
                if (log.isEmpty()) Text("—", color = RpmColors.Muted)
                log.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted) }
            }
            Text(
                "Me mande print desta tela e do seu perfil no Discord.",
                fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
