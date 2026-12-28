package com.kazik.toyotadiag.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    DASHBOARD("dashboard", "Pulpit", Icons.Filled.Speed),
    DTC("dtc", "Kody błędów", Icons.Filled.ReportProblem),
    TESTS("tests", "Testy aktywne", Icons.Filled.PlayCircle),
    ADAPT("adapt", "Adaptacje", Icons.Filled.Tune),
    SERVICE("service", "Serwis", Icons.Filled.Build),
    SETTINGS("settings", "Ustawienia", Icons.Filled.Settings),
}

const val ROUTE_CONNECT = "connect"
const val ROUTE_MAIN = "main"
