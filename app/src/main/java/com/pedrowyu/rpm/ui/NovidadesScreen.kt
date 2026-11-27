package com.pedrowyu.rpm.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pedrowyu.rpm.data.Atualizacao
import com.pedrowyu.rpm.ui.theme.RpmColors

/** Histórico de versões (vem do site, então mostra até versões mais novas que a instalada). */
@Composable
fun NovidadesScreen(onBack: () -> Unit) {
    var notas by remember { mutableStateOf<List<Atualizacao.Nota>?>(null) }
    LaunchedEffect(Unit) { notas = Atualizacao.novidades() }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Novidades", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                notas == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = RpmColors.Gold)
                }
                notas!!.isEmpty() -> Text("Não deu para carregar as novidades. Confira sua internet.", color = RpmColors.Muted)
                else -> notas!!.forEach { NotaCard(it) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun NotaCard(n: Atualizacao.Nota) {
    SectionCard("Versão ${n.versao}") {
        val itens = if (I18n.ingles && n.itensEn.isNotEmpty()) n.itensEn else n.itens
        itens.forEach { item ->
            Row {
                Text("•", color = RpmColors.Gold, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(item, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
