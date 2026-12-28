package com.kazik.toyotadiag.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.R
import com.kazik.toyotadiag.ui.nav.Destination
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel

/**
 * The landing screen behind the "Diagnostyka" drawer item: a Toyota-branded hero panel
 * with one-tap shortcuts into the most common tasks, matching the reference design.
 */
@Composable
fun HomeScreen(vm: MainViewModel, onNavigate: (Destination) -> Unit) {
    val profile by vm.selectedProfile.collectAsState()
    val selectedVehicle by vm.selectedVehicle.collectAsState()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(96.dp),
        )
        Text(
            "Kazik Toyota diag",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            "Diagnostyka • Adaptacje • Serwis",
            color = ToyotaRed,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(16.dp))

        val vehicleLabel = profile?.let { "${it.model} ${it.generation.generationName} · ${it.engine.displayText}" }
            ?: selectedVehicle?.name
        if (vehicleLabel != null) {
            Text(vehicleLabel, color = AccentCyan, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(8.dp))

        HomeShortcut("Odczyt błędów", Icons.Filled.ReportProblem) { onNavigate(Destination.DTC_READ) }
        HomeShortcut("Kasowanie błędów", Icons.Filled.DeleteSweep) { onNavigate(Destination.DTC_CLEAR) }
        HomeShortcut("Parametry na żywo", Icons.Filled.ShowChart) { onNavigate(Destination.LIVE) }
        HomeShortcut("Adaptacje", Icons.Filled.Tune) { onNavigate(Destination.ADAPT) }
        HomeShortcut("Kodowanie", Icons.Filled.Code) { onNavigate(Destination.CODING) }
        HomeShortcut("Testy elementów", Icons.Filled.PlayCircle) { onNavigate(Destination.TESTS) }
        HomeShortcut("Informacje o ECU", Icons.Filled.Memory) { onNavigate(Destination.ECU_INFO) }
        HomeShortcut("Dane serwisowe", Icons.Filled.Build) { onNavigate(Destination.SERVICE) }
    }
}

@Composable
private fun HomeShortcut(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(56.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
        border = androidx.compose.foundation.BorderStroke(1.dp, ToyotaRed.copy(alpha = 0.5f)),
    ) {
        Icon(icon, null, tint = ToyotaRed)
        Spacer(Modifier.width(12.dp))
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Icon(Icons.Filled.ChevronRight, null, tint = TextSecondary)
    }
}
