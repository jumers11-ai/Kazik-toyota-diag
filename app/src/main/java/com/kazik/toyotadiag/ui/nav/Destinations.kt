package com.kazik.toyotadiag.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

/** Section headings used to group the drawer. */
enum class NavGroup(val label: String) {
    DIAGNOSTICS("Diagnostyka"),
    MODULE("Praca ze sterownikiem"),
    APP("Aplikacja"),
}

/** One entry per screen. [inBottomBar] marks the four most used ones. */
enum class Destination(
    val route: String,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val group: NavGroup,
    val inBottomBar: Boolean = false,
) {
    HOME("home", "Pulpit", "Pulpit", Icons.Filled.Home, NavGroup.DIAGNOSTICS, true),
    ECU_INFO("ecu_info", "Moduły", "Moduły", Icons.Filled.Memory, NavGroup.DIAGNOSTICS, true),
    DTC_READ("dtc_read", "Kody błędów", "Błędy", Icons.Filled.ReportProblem, NavGroup.DIAGNOSTICS, true),
    LIVE("live", "Parametry na żywo", "Na żywo", Icons.Filled.Speed, NavGroup.DIAGNOSTICS, true),
    ADAPT("adapt", "Adaptacje", "Adaptacje", Icons.Filled.Tune, NavGroup.MODULE),
    CODING("coding", "Kodowanie", "Kodowanie", Icons.Filled.Code, NavGroup.MODULE),
    TESTS("tests", "Testy elementów", "Testy", Icons.Filled.PlayCircle, NavGroup.MODULE),
    SERVICE("service", "Funkcje serwisowe", "Serwis", Icons.Filled.Build, NavGroup.MODULE),
    SETTINGS("settings", "Ustawienia", "Ustawienia", Icons.Filled.Settings, NavGroup.APP),
    ABOUT("about", "O programie", "O programie", Icons.Filled.Info, NavGroup.APP),
}
