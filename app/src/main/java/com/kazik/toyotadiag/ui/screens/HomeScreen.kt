package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.repository.ConnectionState
import com.kazik.toyotadiag.ui.components.*
import com.kazik.toyotadiag.ui.nav.Destination
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.viewmodel.MainViewModel

/** Landing screen: a branded hero with what we're connected to, the main tasks, and the modules found. */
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            HeroCard(
                title = profile?.let { "Toyota ${it.model}" } ?: vehicle?.name ?: "Nie wybrano pojazdu",
                subtitle = profile?.let { "${it.generation.generationName} · ${it.engine.displayText}" }
                    ?: "Dotknij, aby wybrać model, rocznik i silnik",
                simulated = connected?.simulated == true,
                deviceName = connected?.deviceName ?: "—",
                protocol = connected?.protocol?.label ?: "—",
                onClick = { onNavigate(Destination.SETTINGS) },
            )
        }

        item { SectionHeader("Szybkie akcje") }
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
            if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
        }
        if (modules.isEmpty() && !scanning) {
            item { EmptyState("Żaden moduł nie odpowiedział. Włącz zapłon i skanuj ponownie.", icon = Icons.Filled.Memory) }
        }
        items(modules, key = { it.name }) { ecu -> ModuleCard(ecu) { onOpenModule(ecu) } }
    }
}

/** Branded gradient header card — the signature "modern" element of the home screen. */
@Composable
private fun HeroCard(
    title: String,
    subtitle: String,
    simulated: Boolean,
    deviceName: String,
    protocol: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.background(HeroGradient).fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.DirectionsCar, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("KAZIK TOYOTA DIAG", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    StatusPill(if (simulated) "Symulacja" else "Połączono", if (simulated) AccentBlue else StatusOk)
                }
                Spacer(Modifier.height(6.dp))
                Text(subtitle, color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Row {
                    HeroFact("Interfejs", deviceName, Modifier.weight(1f))
                    HeroFact("Protokół", protocol, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HeroFact(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
        Text(value, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1)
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
