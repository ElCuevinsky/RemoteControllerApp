package com.hecac.bravia.domain

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hecac.bravia.data.BraviaClient
import com.hecac.bravia.data.IrccCodes
import com.hecac.bravia.data.TvSettings
import com.hecac.bravia.data.TvSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
        viewModelScope.launch { delay(6000); if (_notice.value == text) _notice.value = null }
    }

    /** null = comprobando; true = TV encendida y alcanzable; false = apagada o sin conexión. */
    private val _connected = MutableStateFlow<Boolean?>(null)
    val connected: StateFlow<Boolean?> = _connected

    private val scanLock = Mutex()
    private var lastScan = 0L

    /**
     * Si la TV cambió de IP, la busca en la misma subred (/24) y actualiza la IP guardada.
     * Como mucho un escaneo cada 20 s. Devuelve la IP nueva o null.
     */
    private suspend fun rediscover(s: TvSettings): String? {
        if (s.ip.isBlank() || !scanLock.tryLock()) return null
        try {
            val now = System.currentTimeMillis()
            if (now - lastScan < 20_000) return null
            lastScan = now
            val prefix = s.ip.substringBeforeLast('.')
            val hosts = (1..254).map { "$prefix.$it" }.filter { it != s.ip }
            val ip = client.findTv(hosts, s.psk, store.mac()) ?: return null
            store.updateIp(ip)
            notify("TV encontrada en una IP nueva: $ip")
            return ip
        } finally { scanLock.unlock() }
    }

    /** Ejecuta `block`; si falla, busca la TV por si cambió de IP y reintenta una vez. */
    private suspend fun <T> withRediscovery(block: suspend (TvSettings) -> Result<T>): Result<T> {
        val s = store.settings.first()
        val r = block(s)
        if (r.isSuccess) return r
        val ip = rediscover(s) ?: return r
        return block(s.copy(ip = ip))
    }

    /** Si aún no hay MAC guardada y la TV responde, la lee y la guarda (necesaria para Wake-on-LAN). */
    private suspend fun ensureMac(s: TvSettings) {
        if (store.mac() != null) return
        client.testConnection(s.ip, s.psk).onSuccess { store.saveMac(it.mac) }
    }

    /** Una sola consulta de estado al abrir la app (sin polling). */
    fun checkConnection() {
        viewModelScope.launch(Dispatchers.IO) {
            val s = store.settings.first()
            if (s.ip.isBlank()) { _connected.value = false; return@launch }
            var on = client.isOn(s.ip, s.psk)
            if (!on && rediscover(s) != null) on = true
            _connected.value = on
            if (on) ensureMac(store.settings.first())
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
                    delay(10_000); checkConnection()
                },
                onFailure = { _error.value = "No se pudo enviar Wake-on-LAN: ${it.message}" },
            )
        }
    }

    /** Cambia a HDMI 1..4. */
    fun setHdmi(port: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val r = withRediscovery { s ->
                client.rpc(s.ip, s.psk, "avContent", "setPlayContent",
                    """[{"uri":"extInput:hdmi?port=$port"}]""")
            }
            _error.value = if (r.isSuccess) null else "Sin conexión con la TV"
        }
    }

    fun settingsChanged() { codes.invalidate(); _error.value = null; checkConnection() }

    private suspend fun send(name: String) {
        if (store.settings.first().ip.isBlank()) { _error.value = "Configura la IP de la TV"; return }
        val r = withRediscovery { s ->
            val code = codes.codeFor(name, s.ip, s.psk)
                ?: return@withRediscovery Result.failure(IllegalStateException("sin código"))
            client.sendIrcc(s.ip, s.psk, code)
        }
        _error.value = if (r.isSuccess) null else "Sin conexión con la TV"
    }
}
