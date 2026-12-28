package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.repository.ConnectionState
import com.kazik.toyotadiag.ui.components.*
import com.kazik.toyotadiag.ui.nav.Destination
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.viewmodel.MainViewModel

/** Landing screen: what am I connected to, the four main tasks, and the modules found. */
@Composable
fun HomeScreen(vm: MainViewModel, onNavigate: (Destination) -> Unit, onOpenModule: (ToyotaEcu) -> Unit) {
    val profile by vm.selectedProfile.collectAsState()
    val vehicle by vm.selectedVehicle.collectAsState()
    val connection by vm.connectionState.collectAsState()
    val modules by vm.foundModules.collectAsState()
    val scanning by vm.scanningModules.collectAsState()
    val dtcs by vm.dtcList.collectAsState()
    val dtcScanned by vm.dtcScanned.collectAsState()
    val connected = connection as? ConnectionState.Connected

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            AppCard(onClick = { onNavigate(Destination.SETTINGS) }) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        profile?.let { "Toyota ${it.model} ${it.generation.generationName}" } ?: vehicle?.name ?: "Nie wybrano pojazdu",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        profile?.engine?.displayText ?: "Dotknij, aby wybrać model, rocznik i silnik",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = CardBorder)
                    Spacer(Modifier.height(14.dp))
                    Row {
                        Fact("Interfejs", connected?.deviceName ?: "—", Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        Fact("Protokół", connected?.protocol?.label ?: "—", Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickTile(
                    "Kody błędów",
                    if (dtcScanned) "Znaleziono: ${dtcs.size}" else "Odczyt i kasowanie",
                    Icons.Filled.ReportProblem, AccentAmber, Modifier.weight(1f),
                ) { onNavigate(Destination.DTC_READ) }
                QuickTile("Na żywo", "Parametry i log CSV", Icons.Filled.Speed, AccentBlue, Modifier.weight(1f)) { onNavigate(Destination.LIVE) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickTile("Adaptacje", "Ustawienia z katalogu", Icons.Filled.Tune, AccentViolet, Modifier.weight(1f)) { onNavigate(Destination.ADAPT) }
                QuickTile("Serwis", "Procedury serwisowe", Icons.Filled.Build, AccentCyan, Modifier.weight(1f)) { onNavigate(Destination.SERVICE) }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader(if (modules.isEmpty()) "Moduły" else "Moduły (${modules.size})", Modifier.weight(1f))
                TextButton(onClick = { vm.scanModules() }, enabled = !scanning) { Text(if (scanning) "Skanowanie…" else "Skanuj ponownie") }
            }
            if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (modules.isEmpty() && !scanning) {
            item { EmptyState("Żaden moduł nie odpowiedział. Włącz zapłon i skanuj ponownie.", icon = Icons.Filled.Memory) }
        }
        items(modules, key = { it.name }) { ecu -> ModuleCard(ecu) { onOpenModule(ecu) } }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = TextTertiary, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun QuickTile(title: String, subtitle: String, icon: ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier, onClick = onClick) {
        Column(Modifier.padding(16.dp)) {
            IconBadge(icon, tint)
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

fun moduleIcon(ecu: ToyotaEcu): ImageVector = when (ecu) {
    ToyotaEcu.ENGINE -> Icons.Filled.Bolt
    ToyotaEcu.TRANSMISSION -> Icons.Filled.Settings
    ToyotaEcu.HYBRID -> Icons.Filled.BatteryChargingFull
    ToyotaEcu.METER_CLUSTER -> Icons.Filled.Speed
    ToyotaEcu.AIR_CONDITIONER -> Icons.Filled.AcUnit
    ToyotaEcu.BODY_GATEWAY -> Icons.Filled.DirectionsCar
    ToyotaEcu.ABS_VSC -> Icons.Filled.Album
    ToyotaEcu.EPS_EMPS -> Icons.Filled.TripOrigin
    ToyotaEcu.AIRBAG_SRS -> Icons.Filled.Shield
}

@Composable
fun ModuleCard(ecu: ToyotaEcu, onClick: () -> Unit) {
    NavRow(
        ecu.displayName, "Adres 0x%03X".format(ecu.txId), moduleIcon(ecu),
        trailing = { StatusPill("Odpowiada", StatusOk) }, onClick = onClick,
    )
}
