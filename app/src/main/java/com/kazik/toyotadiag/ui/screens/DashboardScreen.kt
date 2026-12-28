package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import com.kazik.toyotadiag.obd.ObdPid
import com.kazik.toyotadiag.uds.EpsDidReference
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.ui.components.*
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(vm: MainViewModel) {
    val liveData by vm.liveData.collectAsState()
    val foundModules by vm.foundModules.collectAsState()
    val selectedModule by vm.selectedModule.collectAsState()
    val selectedPids by vm.selectedPids.collectAsState()
    val isLogging by vm.isLogging.collectAsState()
    val lastCsv by vm.lastCsvFile.collectAsState()
    var showPidPicker by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        vm.startDashboardPolling()
        onDispose { vm.stopDashboardPolling() }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = selectedModule == null, onClick = { vm.selectModule(null, poll = true) }, label = { Text("Silnik (OBD)") })
            foundModules.filter { it != ToyotaEcu.ENGINE }.forEach { ecu ->
                FilterChip(selected = selectedModule == ecu, onClick = { vm.selectModule(ecu) }, label = { Text(ecu.displayName) })
            }
        }

        if (selectedModule != null && selectedModule != ToyotaEcu.EPS_EMPS) {
            EmptyState("Dla tego modułu aplikacja nie zna jeszcze definicji parametrów. Dane na żywo działają dla silnika.")
        }

        if (selectedModule == ToyotaEcu.EPS_EMPS) {
            EpsReferencePanel(vm)
        }

        if (selectedModule == null) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { showPidPicker = true }, enabled = selectedModule == null) {
                Icon(Icons.Filled.Checklist, null)
                Spacer(Modifier.width(6.dp))
                Text("Parametry")
            }
            Button(
                onClick = { if (isLogging) vm.stopCsvLogging() else vm.startCsvLogging() },
                enabled = selectedModule == null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLogging) StatusError else ToyotaRed
                ),
            ) {
                Icon(if (isLogging) Icons.Filled.Stop else Icons.Filled.FiberManualRecord, null)
                Spacer(Modifier.width(6.dp))
                Text(if (isLogging) "Zatrzymaj" else "Nagraj CSV")
            }
        }
        lastCsv?.let {
            Text(
                "Ostatni log zapisany: ${it.name}",
                color = StatusOk,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(selectedPids) { pid ->
                val reading = liveData[pid]
                val def = ObdPid.MODE01[pid]
                MetricCard(
                    label = def?.label ?: "PID %02X".format(pid),
                    value = reading?.value?.let { "%.1f".format(it) } ?: "--",
                    unit = def?.unit ?: "",
                    modifier = Modifier.fillMaxWidth(),
                    accent = when (pid) {
                        0x0C -> ToyotaRedBright
                        0x05 -> AccentAmber
                        else -> TextPrimary
                    }
                )
            }
        }
        }
    }

    if (showPidPicker) {
        AlertDialog(
            onDismissRequest = { showPidPicker = false },
            title = { Text("Parametry silnika do wyświetlenia") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    ObdPid.FULL_PIDS.forEach { pid ->
                        val def = ObdPid.MODE01[pid]
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(checked = pid in selectedPids, onCheckedChange = { vm.togglePid(pid) })
                            Text(def?.label ?: "PID %02X".format(pid))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPidPicker = false }) { Text("Gotowe") } },
        )
    }
}

/**
 * Named DIDs confirmed for one specific EPS software id (see [EpsDidReference]) — a
 * one-shot read, not continuous polling, since no decode formula was recovered for
 * these (raw hex only). Deliberately labelled with its narrow scope.
 */
@Composable
private fun EpsReferencePanel(vm: MainViewModel) {
    val values by vm.epsDidValues.collectAsState()
    val reading by vm.epsReading.collectAsState()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "Znane DID-y EPS (potwierdzone dla ${EpsDidReference.CONFIRMED_VEHICLE}, " +
                    "software id ${EpsDidReference.CONFIRMED_SOFTWARE_ID})",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Nazwy i długości potwierdzone, bez wzoru przeliczeniowego — wartości surowe (hex). " +
                    "Na innym wariancie sterownika EPS te same DID-y mogą oznaczać co innego.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.readEpsReference() }, enabled = !reading) {
                Text(if (reading) "Odczytywanie…" else "Odczytaj znane DID-y EPS")
            }
            if (values.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                EpsDidReference.DIDS.forEach { entry ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(entry.name, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Text(
                            values[entry.did] ?: "—",
                            color = AccentCyan,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
