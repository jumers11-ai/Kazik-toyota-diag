package com.kazik.toyotadiag

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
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
import com.kazik.toyotadiag.util.UpdateChecker
import com.kazik.toyotadiag.viewmodel.MainViewModel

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

@Composable
private fun MainScaffold(vm: MainViewModel, onDisconnected: () -> Unit) {
    val tabNav = rememberNavController()
    val connectionState by vm.connectionState.collectAsState()
    val updateAvailable by vm.updateAvailable.collectAsState()

    Scaffold(
        containerColor = JetBlack,
        topBar = {
            TopAppBar(
                title = { Text("Kazik Toyota Diag") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark, titleContentColor = TextPrimary),
                actions = {
                    val label = when (val s = connectionState) {
                        is ConnectionState.Connected -> if (s.simulated) "SIM" else s.protocol.label
                        else -> "—"
                    }
                    AssistChip(onClick = {}, label = { Text(label) })
                    IconButton(onClick = { vm.disconnect(); onDisconnected() }) {
                        Icon(Icons.Filled.BluetoothDisabled, contentDescription = "Disconnect", tint = StatusError)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                val backStackEntry by tabNav.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination
                Destination.entries.forEach { dest ->
                    NavigationBarItem(
                        selected = currentRoute?.hierarchy?.any { it.route == dest.route } == true,
                        onClick = {
                            tabNav.navigate(dest.route) {
                                popUpTo(tabNav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                        label = { Text(dest.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ToyotaRed,
                            selectedTextColor = ToyotaRed,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = SurfaceElevated,
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            NavHost(navController = tabNav, startDestination = Destination.DASHBOARD.route) {
                composable(Destination.DASHBOARD.route) { DashboardScreen(vm) }
                composable(Destination.DTC.route) { DtcScreen(vm) }
                composable(Destination.TESTS.route) { ActiveTestsScreen(vm) }
                composable(Destination.ADAPT.route) { AdaptationsScreen(vm) }
                composable(Destination.SERVICE.route) { ServiceScreen(vm) }
                composable(Destination.SETTINGS.route) { SettingsScreen(vm) }
            }
        }
    }
}
