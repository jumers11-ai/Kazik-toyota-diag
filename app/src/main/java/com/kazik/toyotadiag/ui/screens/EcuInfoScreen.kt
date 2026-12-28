package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.obd.ObdPid
import com.kazik.toyotadiag.ui.components.EmptyState
import com.kazik.toyotadiag.ui.nav.Destination
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.viewmodel.MainViewModel

/**
 * "Moduły" hub: scan the bus, see every responding ECU as a card (name, address, and
 * identification once read), tap one to "connect" to it (select it as the active
 * module) and drop into a tile menu of what you can do with that module — kody błędów,
 * dane rzeczywiste, kodowanie, adaptacje, testy elementów, informacje — mirroring the
 * reference design's module-centric flow.
 */
@Composable
fun EcuInfoScreen(vm: MainViewModel, onNavigate: (Destination) -> Unit) {
    val foundModules by vm.foundModules.collectAsState()
    val scanning by vm.scanningModules.collectAsState()
    val selectedModule by vm.selectedModule.collectAsState()
    val ecuInfo by vm.ecuInfo.collectAsState()
    val loading by vm.ecuInfoLoading.collectAsState()
    val vin by vm.vin.collectAsState()

    var openedModule by remember { mutableStateOf<ToyotaEcu?>(null) }

    if (openedModule != null) {
        ModuleDetailView(
            ecu = openedModule!!,
            vm = vm,
            onBack = { openedModule = null },
            onNavigate = onNavigate,
        )
        return
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("VIN: ${vin ?: "nieznane"}", color = TextSecondary, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.readVinFromEcu() }) { Text("Odczytaj VIN") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.scanModules() }, enabled = !scanning, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Search, null)
                Spacer(Modifier.width(6.dp))
                Text(if (scanning) "Skanowanie…" else "Skanuj moduły")
            }
        }
        if (scanning) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Dotknij moduł, aby się z nim połączyć i zobaczyć dostępne funkcje.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(12.dp))

        if (foundModules.isEmpty() && !scanning) {
            EmptyState("Brak zeskanowanych modułów — dotknij \"Skanuj moduły\".")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(foundModules) { ecu ->
                    val info = ecuInfo[ecu]
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            vm.selectModule(ecu)
                            vm.readEcuInfo(ecu)
                            openedModule = ecu
                        },
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ecu.displayName, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                                AssistChip(
                                    onClick = {},
                                    label = { Text(if (info != null) "OK" else "wykryty") },
                                    colors = AssistChipDefaults.assistChipColors(
                                        labelColor = if (info != null) StatusOk else TextSecondary
                                    ),
                                )
                            }
                            Text("Adres: %03X".format(ecu.txId), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            val part = info?.get("Numer części systemu")
                            if (part != null && part != "—") {
                                Text("Numer części: $part", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(Icons.Filled.ChevronRight, null, tint = TextSecondary, modifier = Modifier.align(Alignment.End))
                        }
                    }
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@Composable
private fun ModuleDetailView(
    ecu: ToyotaEcu,
    vm: MainViewModel,
    onBack: () -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    val ecuInfo by vm.ecuInfo.collectAsState()
    val info = ecuInfo[ecu]
    val selectedPids by vm.selectedPids.collectAsState()
    val klineTests = vm.klineActiveTests

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ArrowBack, contentDescription = "Wstecz") }
            Column {
                Text(ecu.displayName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text("Adres: %03X".format(ecu.txId), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(12.dp))

        ModuleTile("Kody błędów", "Odczyt i kasowanie kodów tego modułu.", Icons.Filled.ReportProblem) {
            onNavigate(Destination.DTC_READ)
        }
        ModuleTile(
            "Dane rzeczywiste",
            if (ecu == ToyotaEcu.ENGINE) "Parametry na żywo (${selectedPids.size} wybranych z ${ObdPid.FULL_PIDS.size})."
            else "Dekodowane dane na żywo są dziś dostępne tylko dla silnika (OBD).",
            Icons.Filled.ShowChart,
        ) { onNavigate(Destination.LIVE) }
        ModuleTile("Kodowanie", "Odczyt/zapis dowolnego DID tego sterownika.", Icons.Filled.Code) {
            onNavigate(Destination.CODING)
        }
        ModuleTile("Adaptacje", "Procedury adaptacyjne i kalibracje z katalogu fabrycznego.", Icons.Filled.Tune) {
            onNavigate(Destination.ADAPT)
        }
        ModuleTile(
            "Testy elementów",
            if (ecu == ToyotaEcu.ENGINE) "${klineTests.size} testów aktywnych (K-Line) + RoutineControl (UDS)."
            else "RoutineControl (UDS) — uruchamiane z zakładki Testy elementów.",
            Icons.Filled.PlayCircle,
        ) { onNavigate(Destination.TESTS) }

        Spacer(Modifier.height(8.dp))
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Informacje o module", fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.readEcuInfo(ecu) }) { Text("Odśwież") }
                }
                if (info != null) {
                    info.forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            Text(value, color = AccentCyan, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    Text("Brak jeszcze odczytanych danych.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ModuleTile(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = ToyotaRed)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = TextSecondary)
        }
    }
}
