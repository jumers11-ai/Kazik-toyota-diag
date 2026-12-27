package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.ui.components.EmptyState
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.AdaptationUiState
import com.kazik.toyotadiag.viewmodel.MainViewModel

@Composable
fun AdaptationsScreen(vm: MainViewModel) {
    val adaptations by vm.adaptations.collectAsState()
    val selectedVehicle by vm.selectedVehicle.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Adaptations & calibrations", style = MaterialTheme.typography.titleLarge)
        Text(
            selectedVehicle?.name ?: "Select a vehicle on the Dashboard tab to load its factory customization list.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(12.dp))

        if (adaptations.isEmpty()) {
            EmptyState("No adaptation items loaded yet. Download the factory catalog in Settings, then pick a vehicle.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(adaptations, key = { it.item.itemId }) { state ->
                    AdaptationCard(state, onRead = { vm.readAdaptation(state) }, onWrite = { vm.writeAdaptation(state, it) })
                }
            }
        }
    }
}

@Composable
private fun AdaptationCard(state: AdaptationUiState, onRead: () -> Unit, onWrite: (String) -> Unit) {
    var choice by remember { mutableStateOf("") }
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(state.item.itemName, fontWeight = FontWeight.Bold)
            Text("${state.item.groupName} · ${state.item.ecuName}", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("Current: ${state.currentValue ?: "—"}", color = AccentCyan)
            if (state.verifyFailed) {
                Text("Written but read-back verification failed (Unverified)", color = StatusWarn, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRead) { Text("Read") }
                if (state.item.choices.isNotEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { expanded = true }) {
                            Text(choice.ifBlank { "Choose value" })
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            state.item.choices.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text("${opt.name} (${opt.value})") },
                                    onClick = { choice = opt.value; expanded = false }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = choice,
                        onValueChange = { choice = it },
                        label = { Text("Value (hex)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.width(140.dp)
                    )
                }
                Button(
                    onClick = { if (choice.isNotBlank()) onWrite(choice) },
                    enabled = choice.isNotBlank() && !state.verifying,
                    colors = ButtonDefaults.buttonColors(containerColor = ToyotaRed)
                ) { Text(if (state.verifying) "…" else "Write") }
            }
        }
    }
}
