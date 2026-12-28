package com.kazik.toyotadiag.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One entry per item in the left-hand navigation drawer. Several entries intentionally
 * share the same underlying screen (e.g. DTC_READ/DTC_CLEAR both open [DtcScreen]) because
 * the drawer in the reference design lists them as separate actions even though one
 * screen already does both.
 */
enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Diagnostyka", Icons.Filled.Speed),
    DTC_READ("dtc_read", "Odczyt błędów", Icons.Filled.ReportProblem),
    DTC_CLEAR("dtc_clear", "Kasowanie błędów", Icons.Filled.DeleteSweep),
    LIVE("live", "Parametry na żywo", Icons.Filled.ShowChart),
    ADAPT("adapt", "Adaptacje", Icons.Filled.Tune),
    CODING("coding", "Kodowanie", Icons.Filled.Code),
    TESTS("tests", "Testy elementów", Icons.Filled.PlayCircle),
    ECU_INFO("ecu_info", "Informacje o ECU", Icons.Filled.Memory),
    SERVICE("service", "Dane serwisowe", Icons.Filled.Build),
    SETTINGS("settings", "Ustawienia", Icons.Filled.Settings),
    ABOUT("about", "O programie", Icons.Filled.Info),
}

const val ROUTE_CONNECT = "connect"
const val ROUTE_MAIN = "main"
