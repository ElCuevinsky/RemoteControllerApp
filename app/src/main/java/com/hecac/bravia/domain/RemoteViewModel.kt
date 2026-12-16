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

    init {
        viewModelScope.launch(Dispatchers.IO) {
            for (name in queue) send(name)
        }
    }

    /** Llamar en tap-down. `name` es el nombre IRCC de la TV (Up, Home, Confirm...). */
    fun press(name: String) { queue.trySend(name) }

    fun settingsChanged() { codes.invalidate(); _error.value = null }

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
