package com.kazik.toyotadiag.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.BuildConfig
import com.kazik.toyotadiag.catalog.ToyotaVehicleIndex
import com.kazik.toyotadiag.elm.ObdProtocol
import com.kazik.toyotadiag.ui.components.SectionHeader
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.util.UpdateChecker
import com.kazik.toyotadiag.viewmodel.MainViewModel

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val catalogState by vm.catalogState.collectAsState()
    val catalogExtracting by vm.catalogExtracting.collectAsState()
    val updateAvailable by vm.updateAvailable.collectAsState()
    val searchResults by vm.vehicleSearchResults.collectAsState()
    val selectedVehicle by vm.selectedVehicle.collectAsState()
    var query by remember { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {

        updateAvailable?.let { release ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AccentCyan.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Dostępna aktualizacja: w${release.version}", fontWeight = FontWeight.Bold, color = AccentCyan)
                        if (release.notes.isNotBlank()) {
                            Text(release.notes.take(300), color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                UpdateChecker.downloadUpdate(context, release) {}
                            }) { Text("Pobierz i zainstaluj") }
                            TextButton(onClick = { vm.dismissUpdate() }) { Text("Później") }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader("Pojazd")
            VehiclePickerCard(vm)
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(14.dp)) {
                    if (catalogExtracting) {
                        Text("Przygotowywanie wbudowanej bazy pojazdów…", color = TextSecondary)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else if (catalogState.available) {
                        Text("Fabryczny katalog Techstream/GTS wbudowany w aplikację — gotowy (${catalogState.sizeMb} MB).", color = StatusOk)
                    } else {
                        Text("Katalog jeszcze się przygotowuje, spróbuj ponownie za chwilę.", color = TextSecondary)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; vm.searchVehicles(it) },
                label = { Text("Lub wyszukaj w katalogu fabrycznym po nazwie") },
                modifier = Modifier.fillMaxWidth()
            )
            selectedVehicle?.let { Text("Wybrano: ${it.name}", color = AccentCyan, modifier = Modifier.padding(top = 8.dp)) }
        }
        items(searchResults) { v ->
            ListItem(
                headlineContent = { Text(v.name) },
                supportingContent = { Text("${v.vehicleType} · ${v.region}", color = TextSecondary) },
                colors = ListItemDefaults.colors(containerColor = SurfaceElevated),
                modifier = Modifier.fillMaxWidth().clickable { vm.selectVehicle(v) }
            )
        }

        item {
            SectionHeader("Protokół")
            var expanded by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { expanded = true }) { Text("Protokół: ${vm.prefs.protocolOverride}") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    ObdProtocol.entries.forEach { p ->
                        DropdownMenuItem(text = { Text(p.label) }, onClick = { vm.setProtocolOverride(p); expanded = false })
                    }
                }
            }
        }

        item {
            SectionHeader("Aktualizacje")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sprawdzaj automatycznie nowe wersje na GitHubie", modifier = Modifier.weight(1f), color = TextSecondary)
                Switch(
                    checked = vm.prefs.autoCheckUpdates,
                    onCheckedChange = { vm.prefs.autoCheckUpdates = it }
                )
            }
            Button(onClick = { vm.checkForUpdate() }) { Text("Sprawdź aktualizacje teraz") }
        }

        item {
            SectionHeader("O aplikacji")
            Text("Kazik Toyota Diag w${BuildConfig.VERSION_NAME}", color = TextSecondary)
            Text(
                "Aplikacja wysyła komendy diagnostyczne bezpośrednio do sterowników pojazdu. Używaj na własną odpowiedzialność, tylko w zaparkowanym samochodzie.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}")))
            }) { Text("Zobacz kod źródłowy na GitHubie") }
        }
    }
}

/**
 * Cascading Model → Generation (rok/platforma) → Silnik picker, backed by
 * [ToyotaVehicleIndex] — real Toyota chassis/engine data, not free text. Setting the
 * engine immediately sets the correct OBD protocol (K-Line vs CAN) for that chassis and
 * tries to resolve a matching row in the factory catalog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VehiclePickerCard(vm: MainViewModel) {
    val profile by vm.selectedProfile.collectAsState()
    var model by remember { mutableStateOf(profile?.model ?: "") }
    var generation by remember { mutableStateOf(profile?.generation) }
    var engine by remember { mutableStateOf(profile?.engine) }

    var modelExpanded by remember { mutableStateOf(false) }
    var genExpanded by remember { mutableStateOf(false) }
    var engineExpanded by remember { mutableStateOf(false) }

    val generations = remember(model) { if (model.isBlank()) emptyList() else vm.generationsForModel(model) }

    Card(colors = CardDefaults.cardColors(containerColor = SurfaceElevated), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Wybierz dokładnie swój samochód: model, generację/rocznik i silnik — reszta " +
                    "(protokół K-Line/CAN, kompatybilne sterowniki) dobierze się automatycznie.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )

            ExposedDropdownMenuBox(expanded = modelExpanded, onExpandedChange = { modelExpanded = it }) {
                OutlinedTextField(
                    value = model,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Model") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelExpanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                )
                ExposedDropdownMenu(expanded = modelExpanded, onDismissRequest = { modelExpanded = false }) {
                    vm.vehicleModels.forEach { m ->
                        DropdownMenuItem(text = { Text(m) }, onClick = {
                            model = m; generation = null; engine = null; modelExpanded = false
                        })
                    }
                }
            }

            ExposedDropdownMenuBox(expanded = genExpanded, onExpandedChange = { if (model.isNotBlank()) genExpanded = it }) {
                OutlinedTextField(
                    value = generation?.let { "${it.generationName} · ${it.productionSpan}" } ?: "",
                    onValueChange = {},
                    readOnly = true,
                    enabled = model.isNotBlank(),
                    label = { Text("Generacja / rocznik") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = genExpanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                )
                ExposedDropdownMenu(expanded = genExpanded, onDismissRequest = { genExpanded = false }) {
                    generations.forEach { g ->
                        DropdownMenuItem(
                            text = { Text("${g.generationName} · ${g.productionSpan}") },
                            onClick = { generation = g; engine = null; genExpanded = false },
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(expanded = engineExpanded, onExpandedChange = { if (generation != null) engineExpanded = it }) {
                OutlinedTextField(
                    value = engine?.displayText ?: "",
                    onValueChange = {},
                    readOnly = true,
                    enabled = generation != null,
                    label = { Text("Silnik") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = engineExpanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                )
                ExposedDropdownMenu(expanded = engineExpanded, onDismissRequest = { engineExpanded = false }) {
                    generation?.engines?.forEach { e ->
                        DropdownMenuItem(text = { Text(e.displayText) }, onClick = {
                            engine = e; engineExpanded = false
                            vm.selectVehicleByModelYearEngine(model, generation!!, e)
                        })
                    }
                }
            }

            profile?.let {
                Text(
                    "Wybrano: ${it.model} ${it.generation.generationName} · ${it.engine.displayText} · " +
                        "protokół ${it.generation.protocol.label}",
                    color = AccentCyan,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
