package com.kazik.toyotadiag.ui.screens

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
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
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Mini VCI (USB)") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Symulacja") })
        }

        Spacer(Modifier.height(16.dp))

        when (tab) {
            0 -> BluetoothTab(devices = devices, vm = vm)
            1 -> WifiTab(vm = vm)
            2 -> UsbVciTab(vm = vm)
            3 -> SimulationTab(vm = vm)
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
            "Nie znaleziono sparowanych urządzeń Bluetooth. Sparuj najpierw adapter ELM327 w ustawieniach Bluetooth Androida.",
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
                    Text("Połącz")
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
        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / adres IP") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { vm.connectWifi(host, port.toIntOrNull() ?: 35000) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = ToyotaRed)
        ) { Text("Połącz przez Wi-Fi") }
    }
}

private const val ACTION_USB_PERMISSION = "com.kazik.toyotadiag.USB_PERMISSION"

@Composable
private fun UsbVciTab(vm: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var devices by remember { mutableStateOf(vm.attachedUsbDevices()) }
    var pendingDevice by remember { mutableStateOf<UsbDevice?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != ACTION_USB_PERMISSION) return
                val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                if (granted && device != null) {
                    vm.connectUsb(device)
                } else {
                    permissionDenied = true
                }
                pendingDevice = null
            }
        }
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        onDispose { context.unregisterReceiver(receiver) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Adapter OBD typu \"Mini VCI\" podłączany kablem OTG. Działa z adapterami opartymi " +
                "na układzie USB-serial FTDI lub CH340, które odpowiadają na komendy AT ELM327. " +
                "Oryginalny binarny protokół Xhorse J2534 (sterownik MVCI32.dll tylko pod Windows) " +
                "nie jest obsługiwany — tylko warstwa portu szeregowego / ELM327 tych adapterów.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        Button(
            onClick = { devices = vm.attachedUsbDevices() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text("Szukaj urządzeń USB")
        }

        if (permissionDenied) {
            Text("Odmowa uprawnień USB.", color = StatusError, style = MaterialTheme.typography.bodySmall)
        }

        if (devices.isEmpty()) {
            Text("Nie wykryto zgodnego adaptera USB-serial. Podłącz go kablem OTG.", color = TextSecondary)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(devices) { device ->
                    Column {
                        ListItem(
                            headlineContent = {
                                Text(device.productName ?: "USB VID ${"%04X".format(device.vendorId)}")
                            },
                            supportingContent = {
                                Text(
                                    "VID ${"%04X".format(device.vendorId)} · PID ${"%04X".format(device.productId)}",
                                    color = TextSecondary,
                                )
                            },
                            leadingContent = { Icon(Icons.Filled.Usb, null, tint = AccentCyan) },
                            colors = ListItemDefaults.colors(containerColor = SurfaceElevated),
                        )
                        Button(
                            onClick = {
                                permissionDenied = false
                                val manager = vm.usbManager()
                                if (manager.hasPermission(device)) {
                                    vm.connectUsb(device)
                                } else {
                                    pendingDevice = device
                                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                                        PendingIntent.FLAG_MUTABLE else 0
                                    val pi = PendingIntent.getBroadcast(
                                        context, 0, Intent(ACTION_USB_PERMISSION), flags
                                    )
                                    manager.requestPermission(device, pi)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Połącz") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimulationTab(vm: MainViewModel) {
    Column {
        Text(
            "Uruchamia w pełni wirtualny sterownik Toyoty na telefonie — obroty, temperatury, kilka " +
                "przykładowych kodów błędów oraz zapisywalne adaptacje. Pozwala wypróbować każdy " +
                "ekran bez prawdziwego adaptera i auta.",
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
            Text("Uruchom tryb symulacji")
        }
    }
}
