package com.hecac.bravia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hecac.bravia.domain.RemoteViewModel

private val Pad = Color(0xFF232329)
private val Key = Color(0xFF1B1B1F)

@Composable
fun RemoteScreen(vm: RemoteViewModel, onOpenSettings: () -> Unit) {
    val error by vm.error.collectAsState()
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("BRAVIA KDL-55W950B", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Ajustes") }
        }
        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        DPad(vm)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KeyButton("Return", Modifier.weight(1f), vm) { Icon(Icons.AutoMirrored.Filled.Undo, "Atrás") }
            KeyButton("Home", Modifier.weight(1f), vm) { Icon(Icons.Default.Home, "Home") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // La TV no tiene código "Apps": por ahora abre el menú Home.
            KeyButton("Home", Modifier.weight(1f), vm) { Text("Apps") }
            KeyButton("Exit", Modifier.weight(1f), vm) { Text("Exit") }
        }
    }
}

@Composable
private fun KeyButton(
    name: String, modifier: Modifier, vm: RemoteViewModel, content: @Composable () -> Unit,
) = RemoteButton(
    onPress = { vm.press(name) },
    modifier = modifier.height(64.dp),
    shape = RoundedCornerShape(20.dp),
    color = Key,
    content = content,
)

@Composable
private fun DPad(vm: RemoteViewModel) {
    Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(Pad))
        arrow("Up", Alignment.TopCenter, Icons.Default.KeyboardArrowUp, vm)
        arrow("Down", Alignment.BottomCenter, Icons.Default.KeyboardArrowDown, vm)
        arrow("Left", Alignment.CenterStart, Icons.Default.KeyboardArrowLeft, vm)
        arrow("Right", Alignment.CenterEnd, Icons.Default.KeyboardArrowRight, vm)
        RemoteButton(
            onPress = { vm.press("Confirm") },
            modifier = Modifier.size(110.dp),
            shape = CircleShape, color = Key,
        ) { Text("OK", style = MaterialTheme.typography.headlineMedium) }
    }
}

@Composable
private fun BoxScope.arrow(name: String, at: Alignment, icon: androidx.compose.ui.graphics.vector.ImageVector, vm: RemoteViewModel) =
    RemoteButton(
        onPress = { vm.press(name) },
        modifier = Modifier.align(at).size(72.dp),
        shape = CircleShape, color = Pad, repeat = true,
    ) { Icon(icon, name, Modifier.size(36.dp)) }
