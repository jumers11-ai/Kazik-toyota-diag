package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.ui.components.EmptyState
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

/** Module scan + per-ECU identification (VIN, software/hardware/serial numbers). */
@Composable
fun EcuInfoScreen(vm: MainViewModel) {
    val foundModules by vm.foundModules.collectAsState()
    val scanning by vm.scanningModules.collectAsState()
    val vin by vm.vin.collectAsState()
    val ecuInfo by vm.ecuInfo.collectAsState()
    val loading by vm.ecuInfoLoading.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("VIN: ${vin ?: "nieznane"}", color = TextSecondary, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.readVinFromEcu() }) { Text("Odczytaj VIN") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.scanModules() }, enabled = !scanning) {
                Icon(Icons.Filled.Search, null)
                Spacer(Modifier.width(6.dp))
                Text(if (scanning) "Skanowanie…" else "Skanuj moduły")
            }
            if (scanning) LinearProgressIndicator(Modifier.weight(1f).align(Alignment.CenterVertically))
        }
        Spacer(Modifier.height(12.dp))

        if (foundModules.isEmpty() && !scanning) {
            EmptyState("Brak zeskanowanych modułów — dotknij \"Skanuj moduły\".")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(foundModules) { ecu ->
                    val info = ecuInfo[ecu]
                    Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ecu.displayName, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                                Button(onClick = { vm.readEcuInfo(ecu) }, enabled = !loading) { Text("Odczytaj") }
                            }
                            Text("Adres: %03X".format(ecu.txId), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            if (info != null) {
                                Spacer(Modifier.height(6.dp))
                                info.forEach { (label, value) ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(label, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                        Text(value, color = AccentCyan, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
