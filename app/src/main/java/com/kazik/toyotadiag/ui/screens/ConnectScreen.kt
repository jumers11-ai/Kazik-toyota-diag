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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.repository.ConnectionState
import com.kazik.toyotadiag.R
import com.kazik.toyotadiag.ui.components.*
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

private enum class Method(val label: String, val icon: ImageVector) {
    BLUETOOTH("Bluetooth", Icons.Filled.Bluetooth),
    WIFI("Wi-Fi", Icons.Filled.Wifi),
    USB("Mini VCI", Icons.Filled.Usb),
    DEMO("Symulacja", Icons.Filled.SmartToy),
}

/** Step 1: the car. Step 2: how to reach it. */
@Composable
fun ConnectScreen(vm: MainViewModel) {
    val state by vm.connectionState.collectAsState()
    var method by rememberSaveable { mutableStateOf(Method.BLUETOOTH) }

    // Plain scrolling Column: nothing inside may be a LazyColumn, nesting one here crashes.
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Kazik Toyota Diag", style = MaterialTheme.typography.headlineSmall)
                Text("Wybierz auto i sposób połączenia", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        }
        SectionHeader("1. Pojazd")
        VehiclePickerCard(vm)

        SectionHeader("2. Połączenie")
        Method.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { m ->
                    val selected = m == method
                    AppCard(
                        Modifier.weight(1f),
                        onClick = { method = m },
                        border = if (selected) ToyotaRedBright else CardBorder,
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(m.icon, if (selected) ToyotaRedBright else TextSecondary)
                            Spacer(Modifier.width(10.dp))
                            Text(m.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        }
                    }
                }
            }
        }

        when (val s = state) {
            is ConnectionState.Connecting -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is ConnectionState.Failed -> Text("Nie udało się połączyć: ${s.message}", color = StatusError, style = MaterialTheme.typography.bodyMedium)
            else -> {}
        }

        when (method) {
            Method.BLUETOOTH -> BluetoothTab(vm)
            Method.WIFI -> WifiTab(vm)
            Method.USB -> UsbVciTab(vm)
            Method.DEMO -> SimulationTab(vm)
        }
    }
}

@Composable
private fun BluetoothTab(vm: MainViewModel) {
    var devices by remember { mutableStateOf(vm.pairedBluetoothDevices()) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (devices.isEmpty()) {
            Text(
                "Brak sparowanych urządzeń. Sparuj adapter ELM327 w ustawieniach Bluetooth telefonu, a potem odśwież listę.",
                color = TextSecondary, style = MaterialTheme.typography.bodyMedium,
            )
        }
        devices.forEach { device ->
            NavRow(runCatching { device.name }.getOrNull() ?: device.address, device.address, Icons.Filled.Bluetooth, tint = AccentBlue) {
                vm.connectBluetooth(device)
            }
        }
        OutlinedButton(onClick = { devices = vm.pairedBluetoothDevices() }, modifier = Modifier.fillMaxWidth()) { Text("Odśwież listę") }
    }
}

@Composable
private fun WifiTab(vm: MainViewModel) {
    var host by remember { mutableStateOf(vm.prefs.lastWifiHost) }
    var port by remember { mutableStateOf(vm.prefs.lastWifiPort.toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Adres IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.connectWifi(host, port.toIntOrNull() ?: 35000) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Połącz przez Wi-Fi") }
    }
}

private const val ACTION_USB_PERMISSION = "com.kazik.toyotadiag.USB_PERMISSION"

@Composable
private fun UsbVciTab(vm: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var devices by remember { mutableStateOf(vm.attachedUsbDevices()) }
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
            devices.forEach { device ->
                NavRow(
                    device.productName ?: "Adapter USB",
                    "VID %04X · PID %04X".format(device.vendorId, device.productId),
                    Icons.Filled.Usb, tint = AccentBlue,
                ) {
                    permissionDenied = false
                    val manager = vm.usbManager()
                    if (manager.hasPermission(device)) {
                        vm.connectUsb(device)
                    } else {
                        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                        // Explicit package: Android 14+ rejects a mutable PendingIntent on an implicit intent.
                        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
                        manager.requestPermission(device, PendingIntent.getBroadcast(context, 0, intent, flags))
                    }
                }
            }
        }
    }
}

@Composable
private fun SimulationTab(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Wirtualny sterownik w telefonie. Wypróbujesz każdy ekran bez adaptera i auta. Wszystkie wartości są zmyślone.",
            color = TextSecondary, style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = { vm.connectSimulation() }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Uruchom symulację") }
    }
}
