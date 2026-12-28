package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.obd.DtcStatus
import com.kazik.toyotadiag.obd.ObdPid
import com.kazik.toyotadiag.ui.components.*
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

@Composable
fun DtcScreen(vm: MainViewModel) {
    val dtcs by vm.dtcList.collectAsState()
    val freezeFrame by vm.freezeFrame.collectAsState()
    val freezeFrameLoading by vm.freezeFrameLoading.collectAsState()
    var showClearConfirm by remember { mutableStateOf(false) }
    val scanning by vm.dtcScanning.collectAsState()
    val scanned by vm.dtcScanned.collectAsState()
    val selectedModule by vm.selectedModule.collectAsState()
    var filter by remember { mutableStateOf(selectedModule?.displayName) }
    val sources = (dtcs.map { it.ecuName } + listOfNotNull(filter)).distinct()
    val visible = dtcs.filter { filter == null || it.ecuName == filter }
    var showFreezeFrame by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = { vm.scanDtc() }, enabled = !scanning, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (scanning) "Odczytywanie…" else "Odczytaj kody ze wszystkich modułów")
        }
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { showFreezeFrame = true; vm.readFreezeFrame() }, modifier = Modifier.weight(1f)) { Text("Freeze Frame") }
            OutlinedButton(
                onClick = { showClearConfirm = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
            ) { Text("Kasuj kody") }
        }
        if (sources.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("Wszystkie") })
                sources.forEach { name -> FilterChip(selected = filter == name, onClick = { filter = name }, label = { Text(name) }) }
            }
        }

        if (visible.isEmpty()) {
            if (!scanning) {
                EmptyState(
                    if (scanned) "Brak kodów błędów." else "Kody nie były jeszcze odczytywane.",
                    icon = if (scanned) Icons.Filled.CheckCircle else Icons.Filled.ReportProblem,
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(visible, key = { it.code + it.ecuName + it.status }) { dtc ->
                    AppCard {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(dtc.code, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                StatusPill(statusLabel(dtc.status), statusColor(dtc.status))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(dtc.ecuName, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                            if (dtc.description.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(dtc.description, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (dtc.comment.isNotBlank() && dtc.comment != dtc.description) {
                                Spacer(Modifier.height(4.dp))
                                Text(dtc.comment, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Skasować wszystkie kody błędów?") },
            text = { Text("Kody znikną ze wszystkich modułów, nie tylko z wybranego. Kody stałe sterownik kasuje sam, po usunięciu usterki. Rób to tylko przy wyłączonym silniku i włączonym zapłonie.") },
            confirmButton = {
                TextButton(onClick = { showClearConfirm = false; vm.clearDtc() }) { Text("Kasuj", color = StatusError) }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Anuluj") } }
        )
    }

    if (showFreezeFrame) {
        AlertDialog(
            onDismissRequest = { showFreezeFrame = false },
            title = { Text("Freeze Frame — klatka danych") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "Zapis parametrów silnika w chwili wystąpienia pierwszego potwierdzonego błędu.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (freezeFrameLoading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else if (freezeFrame.isEmpty()) {
                        Text("Brak zapisanej klatki danych.", color = TextSecondary)
                    } else {
                        freezeFrame.forEach { (pid, value) ->
                            val def = ObdPid.MODE01[pid]
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(def?.label ?: "PID %02X".format(pid), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                Text("%.1f %s".format(value.value, def?.unit ?: ""), color = AccentCyan, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFreezeFrame = false }) { Text("Zamknij") } },
        )
    }
}

private fun statusColor(status: DtcStatus) = when (status) {
    DtcStatus.CONFIRMED -> StatusError
    DtcStatus.PENDING -> StatusWarn
    DtcStatus.PERMANENT -> AccentAmber
}

private fun statusLabel(status: DtcStatus) = when (status) {
    DtcStatus.CONFIRMED -> "Potwierdzony"
    DtcStatus.PENDING -> "Oczekujący"
    DtcStatus.PERMANENT -> "Stały"
}
