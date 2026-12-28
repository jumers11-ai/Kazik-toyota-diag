package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.viewmodel.MainViewModel

/**
 * Generic coding/calibration tool: read or write any UDS DataByIdentifier on any module.
 * Where the factory catalog already names a specific adaptation, the "Adaptacje" screen
 * is the friendlier way in — this screen is for raw DID-level coding, e.g. values found
 * in service literature that aren't (yet) catalogued as a named adaptation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodingScreen(vm: MainViewModel) {
    val foundModules by vm.foundModules.collectAsState()
    val selectedModule by vm.selectedModule.collectAsState()
    val result by vm.codingResult.collectAsState()
    val busy by vm.codingBusy.collectAsState()

    var ecuExpanded by remember { mutableStateOf(false) }
    var ecu by remember { mutableStateOf(selectedModule ?: ToyotaEcu.ENGINE) }
    var didHex by remember { mutableStateOf("") }
    var valueHex by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            "Bezpośredni odczyt/zapis identyfikatora danych (DID) dowolnego sterownika — " +
                "usługi UDS 0x22 (odczyt) i 0x2E (zapis). Używaj zgodnie z dokumentacją serwisową pojazdu.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )

        ExposedDropdownMenuBox(expanded = ecuExpanded, onExpandedChange = { ecuExpanded = it }) {
            OutlinedTextField(
                value = ecu.displayName,
                onValueChange = {},
                readOnly = true,
                label = { Text("Sterownik") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = ecuExpanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(),
            )
            ExposedDropdownMenu(expanded = ecuExpanded, onDismissRequest = { ecuExpanded = false }) {
                val options = if (foundModules.isNotEmpty()) foundModules else ToyotaEcu.entries.toList()
                options.forEach { e ->
                    DropdownMenuItem(text = { Text(e.displayName) }, onClick = { ecu = e; ecuExpanded = false })
                }
            }
        }

        OutlinedTextField(
            value = didHex,
            onValueChange = { didHex = it.uppercase() },
            label = { Text("DID (hex, np. F190)") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = valueHex,
            onValueChange = { valueHex = it.uppercase() },
            label = { Text("Wartość do zapisu (bajty hex, np. 01 0A)") },
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.codingRead(ecu, didHex) }, enabled = !busy && didHex.isNotBlank(), modifier = Modifier.weight(1f)) {
                Text("Odczytaj")
            }
            Button(
                onClick = { vm.codingWrite(ecu, didHex, valueHex) },
                enabled = !busy && didHex.isNotBlank() && valueHex.isNotBlank(),
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ToyotaRed),
            ) { Text("Zapisz (koduj)") }
        }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        result?.let {
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text("Wynik", fontWeight = FontWeight.Bold, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = AccentCyan, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
