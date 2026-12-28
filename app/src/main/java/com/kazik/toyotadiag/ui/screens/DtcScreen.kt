package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.obd.DtcStatus
import com.kazik.toyotadiag.ui.components.EmptyState
import com.kazik.toyotadiag.ui.components.WarningBanner
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

@Composable
fun DtcScreen(vm: MainViewModel) {
    val dtcs by vm.dtcList.collectAsState()
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.scanDtc() }, modifier = Modifier.weight(1f)) { Text("Skanuj wszystkie sterowniki") }
            OutlinedButton(
                onClick = { showClearConfirm = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError)
            ) { Text("Kasuj kody") }
        }
        Spacer(Modifier.height(12.dp))

        if (dtcs.isEmpty()) {
            EmptyState("Nie znaleziono kodów błędów. Dotknij \"Skanuj wszystkie sterowniki\".")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(dtcs, key = { it.code + it.ecuName + it.status }) { dtc ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(dtc.code, fontWeight = FontWeight.Bold, color = statusColor(dtc.status))
                                Spacer(Modifier.width(8.dp))
                                AssistChip(onClick = {}, label = { Text(dtc.status.name) })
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
            text = { Text("Spowoduje to skasowanie kodów potwierdzonych, oczekujących i stałych we wszystkich odpowiadających sterownikach. Rób to tylko przy wyłączonym silniku i włączonym zapłonie.") },
            confirmButton = {
                TextButton(onClick = { showClearConfirm = false; vm.clearDtc() }) { Text("Kasuj", color = StatusError) }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Anuluj") } }
        )
    }
}

private fun statusColor(status: DtcStatus) = when (status) {
    DtcStatus.CONFIRMED -> StatusError
    DtcStatus.PENDING -> StatusWarn
    DtcStatus.PERMANENT -> AccentAmber
}
