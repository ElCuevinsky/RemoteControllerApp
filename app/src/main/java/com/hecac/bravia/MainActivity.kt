package com.hecac.bravia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import com.hecac.bravia.data.BraviaClient
import com.hecac.bravia.data.TvSettingsStore
import com.hecac.bravia.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val client = BraviaClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = TvSettingsStore(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface { SettingsScreen(store, client) }
            }
        }
    }
}
