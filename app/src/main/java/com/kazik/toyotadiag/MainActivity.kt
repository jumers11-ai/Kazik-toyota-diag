package com.kazik.toyotadiag

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kazik.toyotadiag.repository.ConnectionState
import com.kazik.toyotadiag.ui.nav.Destination
import com.kazik.toyotadiag.ui.nav.ROUTE_CONNECT
import com.kazik.toyotadiag.ui.nav.ROUTE_MAIN
import com.kazik.toyotadiag.ui.screens.*
import com.kazik.toyotadiag.ui.theme.*
import com.kazik.toyotadiag.viewmodel.MainViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRuntimePermissions()
        setContent {
            KazikToyotaDiagTheme {
                Surface(color = JetBlack, modifier = Modifier.fillMaxSize()) {
                    AppRoot()
                }
            }
        }
    }

    private fun requestRuntimePermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            needed += Manifest.permission.BLUETOOTH_CONNECT
            needed += Manifest.permission.BLUETOOTH_SCAN
        } else {
            needed += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        val toRequest = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (toRequest.isNotEmpty()) permissionLauncher.launch(toRequest.toTypedArray())
    }
}

@Composable
private fun AppRoot() {
    val vm: MainViewModel = viewModel()
    val navController = rememberNavController()
    val connectionState by vm.connectionState.collectAsState()

    val startRoute = if (connectionState is ConnectionState.Connected) ROUTE_MAIN else ROUTE_CONNECT

    NavHost(navController = navController, startDestination = startRoute) {
        composable(ROUTE_CONNECT) {
            ConnectScreen(vm = vm, onConnected = {
                navController.navigate(ROUTE_MAIN) { popUpTo(ROUTE_CONNECT) { inclusive = true } }
            })
        }
        composable(ROUTE_MAIN) {
            MainScaffold(vm = vm, onDisconnected = {
                navController.navigate(ROUTE_CONNECT) { popUpTo(ROUTE_MAIN) { inclusive = true } }
            })
        }
    }
}

/**
 * Modern shell: a left-hand slide-out drawer for navigation (matching the reference
 * design), a top bar with the drawer toggle and live connection status, and a bottom
 * status strip showing the selected vehicle / interface / protocol — always visible so
 * the person always knows what they're connected to and talking with.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(vm: MainViewModel, onDisconnected: () -> Unit) {
    val tabNav = rememberNavController()
    val connectionState by vm.connectionState.collectAsState()
    val selectedProfile by vm.selectedProfile.collectAsState()
    val selectedVehicle by vm.selectedVehicle.collectAsState()
    val selectedModule by vm.selectedModule.collectAsState()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by tabNav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    fun navigateTo(dest: Destination) {
        tabNav.navigate(dest.route) {
            launchSingleTop = true
            restoreState = true
        }
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = SurfaceDark) {
                Column(Modifier.fillMaxHeight()) {
                    LazyColumn(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        items(Destination.entries.toList()) { dest ->
                            val selected = currentRoute == dest.route
                            NavigationDrawerItem(
                                label = { Text(dest.label) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = ToyotaRed,
                                    selectedIconColor = Color.White,
                                    selectedTextColor = Color.White,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("TOYOTA", color = ToyotaRed, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) {
        Scaffold(
            containerColor = JetBlack,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menu")
                        }
                    },
                    title = {
                        Row {
                            Text("Kazik ", color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text("Toyota diag", color = ToyotaRed, fontWeight = FontWeight.Bold)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark, titleContentColor = TextPrimary),
                    actions = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(10.dp).clip(RoundedCornerShape(50))
                                    .background(if (connectionState is ConnectionState.Connected) StatusOk else StatusError)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column {
                                val label = when (val s = connectionState) {
                                    is ConnectionState.Connected -> if (s.simulated) "Symulacja" else "Połączony"
                                    else -> "Rozłączony"
                                }
                                Text(label, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            }
                            Spacer(Modifier.width(10.dp))
                            IconButton(onClick = { vm.disconnect(); onDisconnected() }) {
                                Icon(Icons.Filled.BluetoothDisabled, contentDescription = "Rozłącz", tint = StatusError)
                            }
                        }
                    }
                )
            },
            bottomBar = {
                VehicleStatusBar(
                    vehicleLabel = selectedProfile?.let { "${it.model} (${it.generation.generationName})" }
                        ?: selectedVehicle?.name ?: "Pojazd nieznany",
                    interfaceLabel = (connectionState as? ConnectionState.Connected)?.deviceName ?: "—",
                    protocolLabel = (connectionState as? ConnectionState.Connected)?.protocol?.label ?: "—",
                    moduleLabel = selectedModule?.displayName,
                    connected = connectionState is ConnectionState.Connected,
                )
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                NavHost(navController = tabNav, startDestination = Destination.HOME.route) {
                    composable(Destination.HOME.route) { HomeScreen(vm) { dest -> navigateTo(dest) } }
                    composable(Destination.DTC_READ.route) { DtcScreen(vm) }
                    composable(Destination.DTC_CLEAR.route) { DtcScreen(vm, focusClear = true) }
                    composable(Destination.LIVE.route) { DashboardScreen(vm) }
                    composable(Destination.ADAPT.route) { AdaptationsScreen(vm) }
                    composable(Destination.CODING.route) { CodingScreen(vm) }
                    composable(Destination.TESTS.route) { ActiveTestsScreen(vm) }
                    composable(Destination.ECU_INFO.route) { EcuInfoScreen(vm) { dest -> navigateTo(dest) } }
                    composable(Destination.SERVICE.route) { ServiceScreen(vm) }
                    composable(Destination.SETTINGS.route) { SettingsScreen(vm) }
                    composable(Destination.ABOUT.route) { AboutScreen() }
                }
            }
        }
    }

}

@Composable
private fun VehicleStatusBar(
    vehicleLabel: String,
    interfaceLabel: String,
    protocolLabel: String,
    moduleLabel: String?,
    connected: Boolean,
) {
    Surface(color = SurfaceDark, tonalElevation = 2.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.DirectionsCar, null, tint = ToyotaRed, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(vehicleLabel, color = TextPrimary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))

            StatusDivider()

            Icon(Icons.Filled.Usb, null, tint = AccentCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Column {
                Text("Interfejs: $interfaceLabel", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                Text("Protokół: $protocolLabel", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
            }
            if (moduleLabel != null) {
                Spacer(Modifier.width(8.dp))
                Text("· $moduleLabel", color = AccentCyan, style = MaterialTheme.typography.labelSmall)
            }

            StatusDivider()

            Icon(
                Icons.Filled.CheckCircle,
                null,
                tint = if (connected) StatusOk else StatusError,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(if (connected) "OK" else "—", color = if (connected) StatusOk else StatusError, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun StatusDivider() {
    Box(Modifier.padding(horizontal = 10.dp).width(1.dp).height(28.dp).background(SurfaceElevated))
}
