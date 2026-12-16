package com.hecac.bravia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import com.hecac.bravia.domain.RemoteViewModel
import com.hecac.bravia.ui.RemoteScreen
import com.hecac.bravia.ui.SettingsScreen
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private val vm: RemoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface {
                    var showSettings by remember { mutableStateOf<Boolean?>(null) }
                    LaunchedEffect(Unit) { showSettings = vm.store.settings.first().ip.isBlank() }
                    when (showSettings) {
                        null -> {}
                        true -> {
                            BackHandler { showSettings = false; vm.settingsChanged() }
                            SettingsScreen(vm.store, vm.client)
                        }
                        false -> RemoteScreen(vm) { showSettings = true }
                    }
                }
            }
        }
    }
}
