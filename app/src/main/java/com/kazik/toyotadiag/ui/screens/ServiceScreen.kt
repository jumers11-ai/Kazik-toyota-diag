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
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.ui.components.*
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

private data class ServiceFunction(
    val title: String,
    val description: String,
    val ecu: ToyotaEcu,
    val routineId: Int,
)

/**
 * UNCONFIRMED: these routine IDs are placeholders, not taken from the factory catalog or
 * Toyota documentation. The UI says so and asks before sending any of them.
 */
private val SERVICE_FUNCTIONS = listOf(
    ServiceFunction("Reset licznika wymiany oleju", "Zeruje przypomnienie o terminie wymiany oleju", ToyotaEcu.ENGINE, 0x0201),
    ServiceFunction("Nauka przepustnicy", "Uczy sterownik położenia zamkniętej przepustnicy", ToyotaEcu.ENGINE, 0x0301),
    ServiceFunction("Rejestracja nowego akumulatora (EMPS)", "Informuje sterownik EPS o zamontowaniu nowego akumulatora 12 V", ToyotaEcu.EPS_EMPS, 0x0202),
    ServiceFunction("Kalibracja czujnika kąta skrętu kierownicy", "Zeruje czujnik kąta skrętu kierownicy", ToyotaEcu.ABS_VSC, 0x0302),
    ServiceFunction("Tryb serwisowy elektrycznego hamulca postojowego", "Cofa szczęki EPB na czas wymiany klocków/tarcz", ToyotaEcu.ABS_VSC, 0x0401),
    ServiceFunction("Rejestracja czujników TPMS", "Rejestruje nowe ID czujników ciśnienia w sterowniku nadwozia", ToyotaEcu.BODY_GATEWAY, 0x0501),
)

@Composable
fun ServiceScreen(vm: MainViewModel) {
    var pending by remember { mutableStateOf<ServiceFunction?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        WarningBanner("Numery procedur są orientacyjne i nie zostały potwierdzone dla Twojego auta. Sprawdź je w dokumentacji serwisowej, zanim uruchomisz cokolwiek w prawdziwym samochodzie.")
        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(SERVICE_FUNCTIONS) { fn ->
                AppCard {
                    Column(Modifier.padding(14.dp)) {
                        Text(fn.title, fontWeight = FontWeight.Bold)
                        Text(fn.description, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        Text("${fn.ecu.displayName} · procedura 0x%04X".format(fn.routineId), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { pending = fn }) { Text("Uruchom") }
                    }
                }
            }
        }
    }

    pending?.let { fn ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(fn.title) },
            text = {
                Text(
                    "Aplikacja wyśle procedurę 0x%04X do modułu: %s. Numer nie jest potwierdzony dla tego auta i może uruchomić inną funkcję. Auto musi stać, z włączonym zapłonem."
                        .format(fn.routineId, fn.ecu.displayName),
                )
            },
            confirmButton = { TextButton(onClick = { vm.runRoutine(fn.ecu, fn.routineId, true); pending = null }) { Text("Uruchom", color = StatusError) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Anuluj") } },
        )
    }
}
