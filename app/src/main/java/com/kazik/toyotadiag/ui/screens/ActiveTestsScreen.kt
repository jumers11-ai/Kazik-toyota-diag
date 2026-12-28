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
        WarningBanner("Testy aktywne sterują rzeczywistymi podzespołami. Używaj tylko w zaparkowanym samochodzie, przy stabilnym napięciu akumulatora (≥ 12,2 V).")
        Spacer(Modifier.height(12.dp))

        statusMessage?.let {
            Text(it, color = TextSecondary, modifier = Modifier.padding(bottom = 8.dp))
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Starszy sterownik silnika K-Line (ISO 9141-2 / KWP2000)", fontWeight = FontWeight.Bold, color = TextSecondary)
            }
            items(vm.klineActiveTests) { test ->
                KwpTestCard(test, onRun = { on -> vm.runKwpTest(test, ENGINE_KLINE_ADDR, on) })
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Text("Nowoczesne sterowniki CAN — RoutineControl (usługa 0x31)", fontWeight = FontWeight.Bold, color = TextSecondary)
            }
            item {
                RoutineCard(
                    title = "Test przekaźnika wentylatora chłodnicy",
                    ecu = ToyotaEcu.ENGINE,
                    routineId = 0x0203,
                    onStart = { vm.runRoutine(ToyotaEcu.ENGINE, 0x0203, true) },
                    onStop = { vm.runRoutine(ToyotaEcu.ENGINE, 0x0203, false) },
                )
            }
            item {
                RoutineCard(
                    title = "Test zaworu VSV układu EVAP",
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
                Text("Wymaga zatrzymanego silnika (0 obr./min)", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onRun(true) }, modifier = Modifier.weight(1f)) { Text("Uruchom") }
                OutlinedButton(onClick = { onRun(false) }, modifier = Modifier.weight(1f)) { Text("Zatrzymaj") }
            }
        }
    }
}

@Composable
private fun RoutineCard(title: String, ecu: ToyotaEcu, routineId: Int, onStart: () -> Unit, onStop: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text("${ecu.displayName} · procedura 0x%04X".format(routineId), color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStart, modifier = Modifier.weight(1f)) { Text("Uruchom") }
                OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) { Text("Zatrzymaj") }
            }
        }
    }
}
