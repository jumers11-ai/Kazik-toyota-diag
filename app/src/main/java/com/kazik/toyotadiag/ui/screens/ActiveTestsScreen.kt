package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.kwp.KwpActiveTest
import com.kazik.toyotadiag.ui.components.WarningBanner
import com.kazik.toyotadiag.ui.theme.SurfaceElevated
import com.kazik.toyotadiag.ui.theme.TextSecondary
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.viewmodel.MainViewModel

/** Engine ECU address used for the K-Line active test catalogue (toyota_active_tests.py). */
private const val ENGINE_KLINE_ADDR = 0xEA

@Composable
fun ActiveTestsScreen(vm: MainViewModel) {
    val statusMessage by vm.statusMessage.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        WarningBanner("Active tests actuate real components. Use only on a parked vehicle with a stable battery (≥ 12.2 V).")
        Spacer(Modifier.height(12.dp))

        statusMessage?.let {
            Text(it, color = TextSecondary, modifier = Modifier.padding(bottom = 8.dp))
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Legacy K-Line engine ECU (ISO 9141-2 / KWP2000)", fontWeight = FontWeight.Bold, color = TextSecondary)
            }
            items(vm.klineActiveTests) { test ->
                KwpTestCard(test, onRun = { on -> vm.runKwpTest(test, ENGINE_KLINE_ADDR, on) })
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Text("Modern CAN ECUs — RoutineControl (service 0x31)", fontWeight = FontWeight.Bold, color = TextSecondary)
            }
            item {
                RoutineCard(
                    title = "Radiator fan relay test",
                    ecu = ToyotaEcu.ENGINE,
                    routineId = 0x0203,
                    onStart = { vm.runRoutine(ToyotaEcu.ENGINE, 0x0203, true) },
                    onStop = { vm.runRoutine(ToyotaEcu.ENGINE, 0x0203, false) },
                )
            }
            item {
                RoutineCard(
                    title = "EVAP purge VSV test",
                    ecu = ToyotaEcu.ENGINE,
                    routineId = 0x0301,
                    onStart = { vm.runRoutine(ToyotaEcu.ENGINE, 0x0301, true) },
                    onStop = { vm.runRoutine(ToyotaEcu.ENGINE, 0x0301, false) },
                )
            }
        }
    }
}

@Composable
private fun KwpTestCard(test: KwpActiveTest, onRun: (Boolean) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(test.nameRes, fontWeight = FontWeight.Bold)
            Text(test.descRes, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            if (test.requiresEngineStopped) {
                Text("Requires engine stopped (0 rpm)", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onRun(true) }, modifier = Modifier.weight(1f)) { Text("Run") }
                OutlinedButton(onClick = { onRun(false) }, modifier = Modifier.weight(1f)) { Text("Stop") }
            }
        }
    }
}

@Composable
private fun RoutineCard(title: String, ecu: ToyotaEcu, routineId: Int, onStart: () -> Unit, onStop: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text("${ecu.displayName} · routine 0x%04X".format(routineId), color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStart, modifier = Modifier.weight(1f)) { Text("Run") }
                OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) { Text("Stop") }
            }
        }
    }
}
