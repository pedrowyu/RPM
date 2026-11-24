package com.pedrowyu.rpm.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pedrowyu.rpm.gateway.RpcActivity
import com.pedrowyu.rpm.service.PresenceService

private val TYPES = listOf(0 to "Jogando", 2 to "Ouvindo", 3 to "Assistindo", 5 to "Competindo")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresenceScreen(onLogout: () -> Unit) {
    val context = LocalContext.current
    val status by PresenceService.status.collectAsState()

    var name by rememberSaveable { mutableStateOf("Kotlin") }
    var details by rememberSaveable { mutableStateOf("Criando meu próprio app de presença") }
    var state by rememberSaveable { mutableStateOf("No celular") }
    var type by rememberSaveable { mutableIntStateOf(0) }
    var showTime by rememberSaveable { mutableStateOf(true) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("RPM", style = MaterialTheme.typography.headlineMedium)
        Text(status, color = MaterialTheme.colorScheme.primary)

        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Nome da atividade") })
        OutlinedTextField(details, { details = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Detalhes (linha 1)") })
        OutlinedTextField(state, { state = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Estado (linha 2)") })

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TYPES.forEach { (value, label) ->
                FilterChip(selected = type == value, onClick = { type = value }, label = { Text(label) })
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(showTime, { showTime = it })
            Spacer(Modifier.width(12.dp))
            Text("Mostrar tempo decorrido")
        }

        PreviewCard(name, details, state, TYPES.first { it.first == type }.second, showTime)

        Button(
            onClick = {
                PresenceService.start(
                    context,
                    RpcActivity(
                        name = name.ifBlank { "App" },
                        type = type,
                        details = details.ifBlank { null },
                        state = state.ifBlank { null },
                        startTimestamp = if (showTime) System.currentTimeMillis() else null,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Ativar / atualizar") }

        OutlinedButton(onClick = { PresenceService.stop(context) }, modifier = Modifier.fillMaxWidth()) {
            Text("Parar")
        }
        TextButton(onClick = onLogout) { Text("Sair da conta") }
    }
}

@Composable
private fun PreviewCard(name: String, details: String, state: String, verb: String, showTime: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(verb.uppercase(), style = MaterialTheme.typography.labelSmall)
            Text(name.ifBlank { "App" }, fontWeight = FontWeight.Bold)
            if (details.isNotBlank()) Text(details)
            if (state.isNotBlank()) Text(state)
            if (showTime) Text("00:00 decorrido", style = MaterialTheme.typography.bodySmall)
        }
    }
}
