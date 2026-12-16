package com.hecac.bravia.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.hecac.bravia.data.BraviaClient
import com.hecac.bravia.data.TvSettings
import com.hecac.bravia.data.TvSettingsStore
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(store: TvSettingsStore, client: BraviaClient) {
    val scope = rememberCoroutineScope()
    val saved by store.settings.collectAsState(initial = null)
    var ip by remember { mutableStateOf("") }
    var psk by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(saved) {
        val s = saved
        if (s != null && !loaded) { ip = s.ip; psk = s.psk; loaded = true }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Ajustes de la TV", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = ip, onValueChange = { ip = it }, label = { Text("IP de la TV") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedTextField(
            value = psk, onValueChange = { psk = it }, label = { Text("PSK") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
        Button(
            enabled = !busy && ip.isNotBlank(),
            onClick = {
                busy = true; status = "Probando…"
                scope.launch {
                    store.save(TvSettings(ip, psk))
                    status = client.testConnection(ip.trim(), psk).fold(
                        onSuccess = { store.saveMac(it.mac); "Conectado: ${it.model}" },
                        onFailure = { "Error: ${it.message ?: it.javaClass.simpleName}" },
                    )
                    busy = false
                }
            },
        ) { Text("Probar conexión") }
        if (status.isNotEmpty()) Text(status)
    }
}
