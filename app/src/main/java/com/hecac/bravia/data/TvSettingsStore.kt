package com.hecac.bravia.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "tv_settings")

data class TvSettings(val ip: String = "", val psk: String = "")

class TvSettingsStore(private val context: Context) {
    private val ipKey = stringPreferencesKey("ip")
    private val pskKey = stringPreferencesKey("psk")

    val settings: Flow<TvSettings> = context.dataStore.data.map {
        TvSettings(it[ipKey].orEmpty(), it[pskKey].orEmpty())
    }

    suspend fun save(s: TvSettings) {
        context.dataStore.edit { it[ipKey] = s.ip.trim(); it[pskKey] = s.psk }
    }
}
