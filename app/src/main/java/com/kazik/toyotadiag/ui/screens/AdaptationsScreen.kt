package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.viewmodel.AdaptationUiState
import com.kazik.toyotadiag.ui.components.*
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

/**
 * Techstream-style "Customize" screen: the factory customization items for the selected
 * vehicle, grouped into categories (Entry & Start, Seat, Security, A/C, …) exactly like
 * the dealer tool's "Comfort Customizations" panel, with a category filter on top.
 */
@Composable
fun AdaptationsScreen(vm: MainViewModel) {
    val adaptations by vm.adaptations.collectAsState()
    val selectedVehicle by vm.selectedVehicle.collectAsState()
    var category by rememberSaveable { mutableStateOf(ALL_CATEGORIES) }

    val categories = remember(adaptations) {
        listOf(ALL_CATEGORIES) + adaptations.map { it.item.groupName }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val visible = remember(adaptations, category) {
        if (category == ALL_CATEGORIES) adaptations else adaptations.filter { it.item.groupName == category }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            selectedVehicle?.name ?: "Wybierz pojazd w zakładce Ustawienia, aby wczytać jego fabryczną listę dostosowań (Customize).",
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium
        )

        if (adaptations.isEmpty()) {
            EmptyState("Brak wczytanych dostosowań. Wybierz pojazd w zakładce Ustawienia, połącz się i zeskanuj moduły.")
            return
        }

        Spacer(Modifier.height(10.dp))
        Text("Kategorie", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = cat == category,
                    onClick = { category = cat },
                    label = { Text(cat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ToyotaRed,
                        selectedLabelColor = androidx.compose.ui.graphics.Color.White,
                    ),
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (category == ALL_CATEGORIES) {
                // Group with headers, like the Techstream category list.
                val grouped = visible.groupBy { it.item.groupName.ifBlank { "Inne" } }.toSortedMap()
                grouped.forEach { (group, itemsInGroup) ->
                    item(key = "hdr_$group") {
                        Text("$group (${itemsInGroup.size})", style = MaterialTheme.typography.titleSmall, color = AccentCyan)
                    }
                    items(itemsInGroup, key = { it.item.itemId }) { state ->
                        AdaptationCard(state, onRead = { vm.readAdaptation(state) }, onWrite = { vm.writeAdaptation(state, it) })
                    }
                }
            } else {
                items(visible, key = { it.item.itemId }) { state ->
                    AdaptationCard(state, onRead = { vm.readAdaptation(state) }, onWrite = { vm.writeAdaptation(state, it) })
                }
            }
        }
    }
}

private const val ALL_CATEGORIES = "Wszystkie"

@Composable
private fun AdaptationCard(state: AdaptationUiState, onRead: () -> Unit, onWrite: (String) -> Unit) {
    var choice by remember { mutableStateOf("") }
    AppCard {
        Column(Modifier.padding(14.dp)) {
            Text(state.item.itemName, fontWeight = FontWeight.Bold)
            Text("${state.item.groupName} · ${state.item.ecuName}", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("Aktualnie: ${state.currentValue ?: "—"}", color = AccentCyan)
            if (state.verifyFailed) {
                Text("Zapisano, ale odczyt weryfikacyjny się nie zgadza (niepotwierdzone)", color = StatusWarn, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRead) { Text("Odczytaj") }
                if (state.item.choices.isNotEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { expanded = true }) {
                            Text(choice.ifBlank { "Wybierz wartość" })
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
                        label = { Text("Wartość (hex)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.width(140.dp)
                    )
                }
                Button(
                    onClick = { if (choice.isNotBlank()) onWrite(choice) },
                    enabled = choice.isNotBlank() && !state.verifying,
                    colors = ButtonDefaults.buttonColors(containerColor = ToyotaRed)
                ) { Text(if (state.verifying) "…" else "Zapisz") }
            }
        }
    }
}
