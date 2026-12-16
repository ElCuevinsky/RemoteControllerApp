package com.hecac.bravia.domain

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hecac.bravia.data.BraviaClient
import com.hecac.bravia.data.IrccCodes
import com.hecac.bravia.data.TvSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Cola de comandos: la UI nunca espera a la TV; solo se marca error si falla. */
class RemoteViewModel(app: Application) : AndroidViewModel(app) {
    val client = BraviaClient()
    val store = TvSettingsStore(app)
    private val codes = IrccCodes(client, store)
    private val queue = Channel<String>(Channel.UNLIMITED)

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice

    private fun notify(text: String) {
        _notice.value = text
        viewModelScope.launch { kotlinx.coroutines.delay(6000); if (_notice.value == text) _notice.value = null }
    }

    /** null = comprobando; true = TV encendida y alcanzable; false = apagada o sin conexión. */
    private val _connected = MutableStateFlow<Boolean?>(null)
    val connected: StateFlow<Boolean?> = _connected

    /** Una sola consulta de estado al abrir la app (sin polling). */
    fun checkConnection() {
        viewModelScope.launch(Dispatchers.IO) {
            val s = store.settings.first()
            _connected.value = if (s.ip.isBlank()) false else client.isOn(s.ip, s.psk)
        }
    }

    init {
        checkConnection()
        viewModelScope.launch(Dispatchers.IO) {
            for (name in queue) send(name)
        }
    }

    /** Llamar en tap-down. `name` es el nombre IRCC de la TV (Up, Home, Confirm...). */
    fun press(name: String) { queue.trySend(name) }

    /** Encendido/apagado: si la TV responde "active" se apaga; si no, Wake-on-LAN. */
    fun togglePower() {
        viewModelScope.launch(Dispatchers.IO) {
            val s = store.settings.first()
            if (s.ip.isBlank()) { _error.value = "Configura la IP de la TV"; return@launch }
            if (client.isOn(s.ip, s.psk)) { notify("Apagando la TV…"); send("PowerOff"); return@launch }
            val mac = store.mac()
            if (mac == null) { _error.value = "Falta la MAC: usa Probar conexión con la TV encendida"; return@launch }
            client.wakeOnLan(s.ip, mac).fold(
                onSuccess = {
                    _error.value = null
                    notify("Wake-on-LAN enviado; la TV tarda unos segundos en encender")
                    kotlinx.coroutines.delay(10_000); checkConnection()
                },
                onFailure = { _error.value = "No se pudo enviar Wake-on-LAN: ${it.message}" },
            )
        }
    }

    /** Cambia a HDMI 1..4. */
    fun setHdmi(port: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val s = store.settings.first()
            client.rpc(s.ip, s.psk, "avContent", "setPlayContent",
                """[{"uri":"extInput:hdmi?port=$port"}]""").fold(
                onSuccess = { _error.value = null },
                onFailure = { _error.value = "Sin conexión con la TV" },
            )
        }
    }

    fun settingsChanged() { codes.invalidate(); _error.value = null; checkConnection() }

    private suspend fun send(name: String) {
        val s = store.settings.first()
        if (s.ip.isBlank()) { _error.value = "Configura la IP de la TV"; return }
        val code = codes.codeFor(name, s.ip, s.psk)
        if (code == null) { _error.value = "Sin conexión con la TV"; return }
        client.sendIrcc(s.ip, s.psk, code).fold(
            onSuccess = { _error.value = null },
            onFailure = { _error.value = "Sin conexión con la TV" },
        )
    }
}
