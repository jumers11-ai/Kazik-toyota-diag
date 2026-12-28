package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.obd.ObdPid
import com.kazik.toyotadiag.repository.ConnectionState
import com.kazik.toyotadiag.ui.components.MetricCard
import com.kazik.toyotadiag.ui.components.SectionHeader
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

@Composable
fun DashboardScreen(vm: MainViewModel) {
    val liveData by vm.liveData.collectAsState()
    val connection by vm.connectionState.collectAsState()
    val simulated = (connection as? ConnectionState.Connected)?.simulated == true

    DisposableEffect(Unit) {
        vm.startDashboardPolling()
        onDispose { vm.stopDashboardPolling() }
    }

    Column(Modifier.fillMaxSize()) {
        if (simulated) {
            Surface(color = AccentCyan.copy(alpha = 0.15f)) {
                Text(
                    "Tryb symulacji — wartości są syntetyczne",
                    color = AccentCyan,
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        SectionHeader("Dane na żywo")
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(ObdPid.CORE_FAST_PIDS.toList()) { pid ->
                val reading = liveData[pid]
                val def = ObdPid.MODE01[pid]
                MetricCard(
                    label = def?.label ?: "PID %02X".format(pid),
                    value = reading?.value?.let { "%.1f".format(it) } ?: "--",
                    unit = def?.unit ?: "",
                    modifier = Modifier.fillMaxWidth(),
                    accent = when (pid) {
                        0x0C -> ToyotaRed
                        0x05 -> AccentAmber
                        else -> AccentCyan
                    }
                )
            }
        }
    }
}
