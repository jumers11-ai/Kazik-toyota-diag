package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.repository.ConnectionState
import com.kazik.toyotadiag.ui.components.MetricCard
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

@Composable
fun ConnectScreen(vm: MainViewModel, onConnected: () -> Unit) {
    val state by vm.connectionState.collectAsState()
    var tab by remember { mutableStateOf(0) }
    val devices = remember { vm.pairedBluetoothDevices() }

    LaunchedEffect(state) {
        if (state is ConnectionState.Connected) onConnected()
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(48.dp))
        Text("Kazik Toyota Diag", style = MaterialTheme.typography.headlineSmall, color = ToyotaRed, fontWeight = FontWeight.Bold)
        Text("ELM327 · OBD-II · UDS · KWP2000", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))

        TabRow(
            selectedTabIndex = tab,
            containerColor = SurfaceDark,
            contentColor = ToyotaRed
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Bluetooth") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Wi-Fi") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Simulation") })
        }

        Spacer(Modifier.height(16.dp))

        when (tab) {
            0 -> BluetoothTab(devices = devices, vm = vm)
            1 -> WifiTab(vm = vm)
            2 -> SimulationTab(vm = vm)
        }

        Spacer(Modifier.height(16.dp))

        when (val s = state) {
            is ConnectionState.Connecting -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = ToyotaRed)
            is ConnectionState.Failed -> Text(s.message, color = StatusError, style = MaterialTheme.typography.bodyMedium)
            else -> {}
        }
    }
}

@Composable
private fun BluetoothTab(devices: List<android.bluetooth.BluetoothDevice>, vm: MainViewModel) {
    if (devices.isEmpty()) {
        Text(
            "No paired Bluetooth devices found. Pair your ELM327 adapter first in Android Bluetooth settings.",
            color = TextSecondary
        )
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(devices) { device ->
            Column {
                ListItem(
                    headlineContent = { Text(runCatching { device.name }.getOrNull() ?: device.address) },
                    supportingContent = { Text(device.address, color = TextSecondary) },
                    leadingContent = { Icon(Icons.Filled.Bluetooth, null, tint = AccentCyan) },
                    colors = ListItemDefaults.colors(containerColor = SurfaceElevated),
                )
                Button(onClick = { vm.connectBluetooth(device) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Connect")
                }
            }
        }
    }
}

@Composable
private fun WifiTab(vm: MainViewModel) {
    var host by remember { mutableStateOf(vm.prefs.lastWifiHost) }
    var port by remember { mutableStateOf(vm.prefs.lastWifiPort.toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / IP") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { vm.connectWifi(host, port.toIntOrNull() ?: 35000) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = ToyotaRed)
        ) { Text("Connect over Wi-Fi") }
    }
}

@Composable
private fun SimulationTab(vm: MainViewModel) {
    Column {
        Text(
            "Runs a virtual Toyota ECU entirely on the phone — RPM, temperatures, a couple of " +
                "seeded fault codes, and writable adaptations. Use it to try every screen without " +
                "a real adapter or car.",
            color = TextSecondary
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { vm.connectSimulation() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = JetBlack)
        ) {
            Icon(Icons.Filled.SmartToy, null)
            Spacer(Modifier.width(8.dp))
            Text("Start simulation mode")
        }
    }
}
