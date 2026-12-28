package com.kazik.toyotadiag.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.ui.components.*
import com.kazik.toyotadiag.ui.nav.Destination
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.viewmodel.MainViewModel

/** Module list; opening a module shows everything that can be done with it. */
@Composable
fun EcuInfoScreen(vm: MainViewModel, onNavigate: (Destination) -> Unit) {
    val modules by vm.foundModules.collectAsState()
    val scanning by vm.scanningModules.collectAsState()
    val vin by vm.vin.collectAsState()
    val opened by vm.openedModule.collectAsState()

    opened?.let {
        BackHandler { vm.closeModule() }
        ModuleDetail(it, vm, onNavigate)
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Button(onClick = { vm.scanModules() }, enabled = !scanning, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Search, null)
                Spacer(Modifier.width(8.dp))
                Text(if (scanning) "Skanowanie…" else "Skanuj moduły")
            }
            if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp))
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("VIN: ${vin ?: "nieodczytany"}", color = TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.readVinFromEcu() }) { Text("Odczytaj VIN") }
            }
        }
        if (modules.isEmpty() && !scanning) {
            item { EmptyState("Żaden moduł nie odpowiedział. Włącz zapłon i skanuj ponownie.", icon = Icons.Filled.Memory) }
        }
        items(modules, key = { it.name }) { ecu -> ModuleCard(ecu) { vm.openModule(ecu) } }
    }
}

@Composable
private fun ModuleDetail(ecu: ToyotaEcu, vm: MainViewModel, onNavigate: (Destination) -> Unit) {
    val infoMap by vm.ecuInfo.collectAsState()
    val loading by vm.ecuInfoLoading.collectAsState()
    val info = infoMap[ecu]

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = { vm.closeModule() }, contentPadding = PaddingValues(end = 12.dp)) {
                Icon(Icons.Filled.KeyboardArrowLeft, null)
                Text("Wszystkie moduły")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(moduleIcon(ecu))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(ecu.displayName, style = MaterialTheme.typography.headlineSmall)
                    Text("Adres 0x%03X".format(ecu.txId), color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item { NavRow("Kody błędów", "Kody zgłoszone przez ten moduł", Icons.Filled.ReportProblem, tint = AccentAmber) { onNavigate(Destination.DTC_READ) } }
        item {
            NavRow(
                "Dane rzeczywiste",
                when (ecu) {
                    ToyotaEcu.ENGINE -> "Parametry na żywo i log CSV"
                    ToyotaEcu.EPS_EMPS -> "Surowe odczyty hex"
                    else -> "Niedostępne dla tego modułu"
                },
                Icons.Filled.Speed, tint = AccentBlue,
            ) { onNavigate(Destination.LIVE) }
        }
        item { NavRow("Adaptacje", "Lista z katalogu dla wybranego auta", Icons.Filled.Tune, tint = AccentViolet) { onNavigate(Destination.ADAPT) } }
        item { NavRow("Kodowanie", "Odczyt i zapis DID", Icons.Filled.Code, tint = AccentViolet) { onNavigate(Destination.CODING) } }
        if (ecu == ToyotaEcu.ENGINE) {
            item { NavRow("Testy elementów", "Sterowanie podzespołami silnika", Icons.Filled.PlayCircle, tint = AccentCyan) { onNavigate(Destination.TESTS) } }
        }
        item { NavRow("Funkcje serwisowe", "Procedury dla wszystkich modułów", Icons.Filled.Build, tint = AccentCyan) { onNavigate(Destination.SERVICE) } }
        item {
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Identyfikacja", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.readEcuInfo(ecu) }, enabled = !loading) { Text("Odśwież") }
                    }
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    info?.forEach { (label, value) ->
                        Column {
                            Text(label, color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                            Text(value, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
