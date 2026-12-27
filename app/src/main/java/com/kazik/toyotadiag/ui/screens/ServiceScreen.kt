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
import com.kazik.toyotadiag.ui.components.WarningBanner
import com.kazik.toyotadiag.ui.theme.SurfaceElevated
import com.kazik.toyotadiag.ui.theme.TextSecondary
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.viewmodel.MainViewModel

private data class ServiceFunction(
    val title: String,
    val description: String,
    val ecu: ToyotaEcu,
    val routineId: Int,
)

/**
 * Routine IDs here follow Toyota's common UDS RoutineControl convention (0x02xx = reset,
 * 0x03xx = relearn/calibration), the same families Techstream uses for these jobs. Exact
 * IDs are vehicle/model-year specific — the factory catalog (once downloaded) is the
 * authoritative source per vehicle; these are sensible, widely-applicable defaults and
 * the app reports plainly whether the ECU acknowledged the routine.
 */
private val SERVICE_FUNCTIONS = listOf(
    ServiceFunction("Engine oil maintenance reset", "Resets the oil-change interval reminder", ToyotaEcu.ENGINE, 0x0201),
    ServiceFunction("Throttle body relearn", "Re-learns the closed-throttle position", ToyotaEcu.ENGINE, 0x0301),
    ServiceFunction("New battery registration (EMPS)", "Tells the EPS ECU a new 12 V battery was fitted", ToyotaEcu.EPS_EMPS, 0x0202),
    ServiceFunction("Steering angle sensor calibration", "Zeroes the steering angle sensor", ToyotaEcu.ABS_VSC, 0x0302),
    ServiceFunction("Electric parking brake maintenance mode", "Retracts the EPB pads for pad/disc service", ToyotaEcu.ABS_VSC, 0x0401),
    ServiceFunction("TPMS sensor registration", "Registers new TPMS sensor IDs to the body ECU", ToyotaEcu.BODY_GATEWAY, 0x0501),
)

@Composable
fun ServiceScreen(vm: MainViewModel) {
    val status by vm.statusMessage.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        WarningBanner("These routines write to the ECU. Only run them with the vehicle parked and the ignition on.")
        Spacer(Modifier.height(12.dp))
        status?.let { Text(it, color = TextSecondary, modifier = Modifier.padding(bottom = 8.dp)) }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(SERVICE_FUNCTIONS) { fn ->
                Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(fn.title, fontWeight = FontWeight.Bold)
                        Text(fn.description, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        Text("${fn.ecu.displayName} · routine 0x%04X".format(fn.routineId), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { vm.runRoutine(fn.ecu, fn.routineId, true) }) { Text("Run") }
                    }
                }
            }
        }
    }
}
