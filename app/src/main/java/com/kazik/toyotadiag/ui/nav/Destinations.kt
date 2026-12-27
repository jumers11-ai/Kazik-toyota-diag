package com.kazik.toyotadiag.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    DASHBOARD("dashboard", "Dashboard", Icons.Filled.Speed),
    DTC("dtc", "Fault codes", Icons.Filled.ReportProblem),
    TESTS("tests", "Active tests", Icons.Filled.PlayCircle),
    ADAPT("adapt", "Adaptations", Icons.Filled.Tune),
    SERVICE("service", "Service", Icons.Filled.Build),
    SETTINGS("settings", "Settings", Icons.Filled.Settings),
}

const val ROUTE_CONNECT = "connect"
const val ROUTE_MAIN = "main"
