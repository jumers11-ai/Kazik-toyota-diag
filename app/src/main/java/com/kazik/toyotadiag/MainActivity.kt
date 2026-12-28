package com.kazik.toyotadiag

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import com.kazik.toyotadiag.ui.components.SectionHeader
import com.kazik.toyotadiag.ui.components.StatusPill
import com.kazik.toyotadiag.ui.nav.Destination
import com.kazik.toyotadiag.ui.nav.NavGroup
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
    val state by vm.connectionState.collectAsState()
    if (state is ConnectionState.Connected) MainScaffold(vm) else ConnectScreen(vm)
}

/** Bottom bar for the four everyday screens; "Menu" opens the grouped drawer with the rest. */
@Composable
private fun MainScaffold(vm: MainViewModel) {
    val nav = rememberNavController()
    val connection by vm.connectionState.collectAsState()
    val message by vm.statusMessage.collectAsState()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val entry by nav.currentBackStackEntryAsState()
    val current = Destination.entries.firstOrNull { it.route == entry?.destination?.route } ?: Destination.HOME

    fun go(dest: Destination) {
        scope.launch { drawer.close() }
        if (dest == current) return
        nav.navigate(dest.route) {
            launchSingleTop = true
            popUpTo(Destination.HOME.route)
        }
    }
    // From inside a module, keep the previous screen so Back returns to that module.
    fun goDeeper(dest: Destination) = nav.navigate(dest.route) { launchSingleTop = true }

    LaunchedEffect(Unit) { if (vm.foundModules.value.isEmpty()) vm.scanModules() }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.clearStatusMessage() }
    }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = SurfaceDark) {
                Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 16.dp)) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Kazik Toyota Diag", style = MaterialTheme.typography.titleLarge)
                            Text("Wersja ${BuildConfig.VERSION_NAME}", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    NavGroup.entries.forEach { group ->
                        SectionHeader(group.label, Modifier.padding(start = 16.dp, top = 8.dp))
                        Destination.entries.filter { it.group == group }.forEach { dest ->
                            NavigationDrawerItem(
                                label = { Text(dest.label) },
                                icon = { Icon(dest.icon, null) },
                                selected = dest == current,
                                onClick = { go(dest) },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = ToyotaRed,
                                    selectedIconColor = Color.White,
                                    selectedTextColor = Color.White,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextPrimary,
                                ),
                            )
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = CardBorder)
                    NavigationDrawerItem(
                        label = { Text("Rozłącz") },
                        icon = { Icon(Icons.Filled.PowerSettingsNew, null) },
                        selected = false,
                        onClick = { vm.disconnect() },
                        colors = NavigationDrawerItemDefaults.colors(unselectedIconColor = StatusError, unselectedTextColor = StatusError),
                    )
                }
            }
        },
    ) {
        Scaffold(
            containerColor = JetBlack,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = { Text(current.label, style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Filled.Menu, "Otwórz menu") }
                    },
                    actions = {
                        val simulated = (connection as? ConnectionState.Connected)?.simulated == true
                        StatusPill(if (simulated) "Symulacja" else "Połączono", if (simulated) AccentBlue else StatusOk)
                        Spacer(Modifier.width(16.dp))
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = JetBlack),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = SurfaceDark) {
                    val colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = TextPrimary,
                        indicatorColor = ToyotaRed,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                    )
                    Destination.entries.filter { it.inBottomBar }.forEach { dest ->
                        NavigationBarItem(
                            selected = dest == current,
                            onClick = { go(dest) },
                            icon = { Icon(dest.icon, null) },
                            label = { Text(dest.shortLabel, maxLines = 1) },
                            colors = colors,
                        )
                    }
                    NavigationBarItem(
                        selected = !current.inBottomBar,
                        onClick = { scope.launch { drawer.open() } },
                        icon = { Icon(Icons.Filled.Apps, null) },
                        label = { Text("Menu", maxLines = 1) },
                        colors = colors,
                    )
                }
            },
        ) { padding ->
            NavHost(nav, startDestination = Destination.HOME.route, modifier = Modifier.padding(padding)) {
                composable(Destination.HOME.route) {
                    HomeScreen(vm, onNavigate = { go(it) }, onOpenModule = { vm.openModule(it); go(Destination.ECU_INFO) })
                }
                composable(Destination.ECU_INFO.route) { EcuInfoScreen(vm) { goDeeper(it) } }
                composable(Destination.DTC_READ.route) { DtcScreen(vm) }
                composable(Destination.LIVE.route) { DashboardScreen(vm) }
                composable(Destination.ADAPT.route) { AdaptationsScreen(vm) }
                composable(Destination.CODING.route) { CodingScreen(vm) }
                composable(Destination.TESTS.route) { ActiveTestsScreen(vm) }
                composable(Destination.SERVICE.route) { ServiceScreen(vm) }
                composable(Destination.SETTINGS.route) { SettingsScreen(vm) }
                composable(Destination.ABOUT.route) { AboutScreen() }
            }
        }
    }
}
