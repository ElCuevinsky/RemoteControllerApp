package com.hecac.bravia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.hecac.bravia.domain.RemoteViewModel

private val Pad = Color(0xFF232329)
private val Key = Color(0xFF1B1B1F)
private val Rail = Color(0xFF151518)
private val KeyShape = RoundedCornerShape(20.dp)

@Composable
fun RemoteScreen(vm: RemoteViewModel, onOpenSettings: () -> Unit) {
    val error by vm.error.collectAsState()
    val connected by vm.connected.collectAsState()
    val notice by vm.notice.collectAsState()
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RemoteButton(
                onPress = { vm.togglePower() },
                modifier = Modifier.size(48.dp).padding(end = 0.dp),
                shape = CircleShape, color = Color(0xFFC93C3C),
            ) { Icon(Icons.Default.PowerSettingsNew, "Encender/apagar") }
            Spacer(Modifier.width(12.dp))
            Text("BRAVIA KDL-55W950B", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Ajustes") }
        }
        when (connected) {
            false -> Text("TV apagada o sin conexión", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            else -> {}
        }
        notice?.let { Text(it, color = Color.Gray, style = MaterialTheme.typography.bodySmall) }
        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        DPad(vm)

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Rail(vm, "VOL", "VolumeUp", "VolumeDown", Icons.Default.Add, Icons.Default.Remove, Modifier.width(64.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KeyButton("Return", Modifier.weight(1f), vm) { Icon(Icons.AutoMirrored.Filled.Undo, "Atrás") }
                    KeyButton("Home", Modifier.weight(1f), vm) { Icon(Icons.Default.Home, "Home") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KeyButton("Mute", Modifier.weight(1f), vm) { Icon(Icons.AutoMirrored.Filled.VolumeOff, "Mute") }
                    // La TV no tiene código "Apps": por ahora abre el menú Home.
                    KeyButton("Home", Modifier.weight(1f), vm) { Text("Apps") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KeyButton("Input", Modifier.weight(1f), vm) { Text("Fuente") }
                    KeyButton("Exit", Modifier.weight(1f), vm) { Text("Exit") }
                }
            }
            Rail(vm, "CH", "ChannelUp", "ChannelDown", Icons.Default.KeyboardArrowUp, Icons.Default.KeyboardArrowDown, Modifier.width(64.dp))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Media(vm, "Rewind", Icons.Default.FastRewind)
            Media(vm, "Play", Icons.Default.PlayArrow)
            Media(vm, "Pause", Icons.Default.Pause)
            Media(vm, "Forward", Icons.Default.FastForward)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ColorKey(vm, "Red", Color(0xFFB53A3A))
            ColorKey(vm, "Green", Color(0xFF3A9150))
            ColorKey(vm, "Yellow", Color(0xFFC49A35))
            ColorKey(vm, "Blue", Color(0xFF3F67C9))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (n in 1..4) {
                RemoteButton(
                    onPress = { vm.setHdmi(n) },
                    modifier = Modifier.weight(1f).height(56.dp),
                    shape = KeyShape, color = Key,
                ) { Text("HDMI $n") }
            }
        }
    }
}

@Composable
private fun RowScope.Media(vm: RemoteViewModel, name: String, icon: ImageVector) =
    KeyButton(name, Modifier.weight(1f), vm) { Icon(icon, name, Modifier.size(30.dp)) }

@Composable
private fun RowScope.ColorKey(vm: RemoteViewModel, name: String, color: Color) =
    RemoteButton(
        onPress = { vm.press(name) },
        modifier = Modifier.weight(1f).height(44.dp),
        shape = RoundedCornerShape(22.dp), color = color,
    ) {}

/** Columna vertical VOL / CH con repetición al mantener. */
@Composable
private fun Rail(
    vm: RemoteViewModel, label: String, up: String, down: String,
    upIcon: ImageVector, downIcon: ImageVector, modifier: Modifier,
) = Column(
    modifier.clip(RoundedCornerShape(32.dp)).background(Rail).padding(6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
) {
    RemoteButton({ vm.press(up) }, Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(26.dp), Key, repeat = true) {
        Icon(upIcon, up)
    }
    Text(label, style = MaterialTheme.typography.labelMedium, color = Color.Gray)
    RemoteButton({ vm.press(down) }, Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(26.dp), Key, repeat = true) {
        Icon(downIcon, down)
    }
}

@Composable
private fun KeyButton(
    name: String, modifier: Modifier, vm: RemoteViewModel, content: @Composable () -> Unit,
) = RemoteButton(
    onPress = { vm.press(name) },
    modifier = modifier.height(64.dp),
    shape = KeyShape,
    color = Key,
    content = content,
)

@Composable
private fun DPad(vm: RemoteViewModel) {
    Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(Pad))
        arrow("Up", Alignment.TopCenter, Icons.Default.KeyboardArrowUp, vm)
        arrow("Down", Alignment.BottomCenter, Icons.Default.KeyboardArrowDown, vm)
        arrow("Left", Alignment.CenterStart, Icons.AutoMirrored.Filled.KeyboardArrowLeft, vm)
        arrow("Right", Alignment.CenterEnd, Icons.AutoMirrored.Filled.KeyboardArrowRight, vm)
        RemoteButton(
            onPress = { vm.press("Confirm") },
            modifier = Modifier.size(110.dp),
            shape = CircleShape, color = Key,
        ) { Text("OK", style = MaterialTheme.typography.headlineMedium) }
    }
}

@Composable
private fun BoxScope.arrow(name: String, at: Alignment, icon: ImageVector, vm: RemoteViewModel) =
    RemoteButton(
        onPress = { vm.press(name) },
        modifier = Modifier.align(at).size(72.dp),
        shape = CircleShape, color = Pad, repeat = true,
    ) { Icon(icon, name, Modifier.size(36.dp)) }
