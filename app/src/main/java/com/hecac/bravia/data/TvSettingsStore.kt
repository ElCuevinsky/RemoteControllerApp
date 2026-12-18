package com.hecac.bravia.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "tv_settings")

data class TvSettings(val ip: String = "", val psk: String = "")

class TvSettingsStore(private val context: Context) {
    private val ipKey = stringPreferencesKey("ip")
    private val pskKey = stringPreferencesKey("psk")
    private val irccKey = stringPreferencesKey("ircc_codes")
    private val macKey = stringPreferencesKey("mac")

    val settings: Flow<TvSettings> = context.dataStore.data.map {
        TvSettings(it[ipKey].orEmpty(), it[pskKey].orEmpty())
    }

    suspend fun save(s: TvSettings) {
        // Al cambiar de TV, los códigos cacheados dejan de valer.
        context.dataStore.edit {
            it[ipKey] = s.ip.trim(); it[pskKey] = s.psk; it.remove(irccKey); it.remove(macKey)
        }
    }

    /** Cambia solo la IP (misma TV): conserva MAC y códigos IRCC. */
    suspend fun updateIp(ip: String) { context.dataStore.edit { it[ipKey] = ip } }

    suspend fun mac(): String? = context.dataStore.data.first()[macKey]
    suspend fun saveMac(mac: String) { context.dataStore.edit { it[macKey] = mac } }

    /** Mapa nombre -> código IRCC en JSON {"Home":"AAAA..."}; null si no hay caché. */
    suspend fun irccCache(): String? = context.dataStore.data.first()[irccKey]
    suspend fun saveIrccCache(json: String) { context.dataStore.edit { it[irccKey] = json } }
}
