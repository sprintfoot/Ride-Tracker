package com.ridehead.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ridehead.app.ui.screens.*

sealed class Screen(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    object Record : Screen("record", "Record", Icons.Filled.PlayCircle)
    object History : Screen("history", "History", Icons.Filled.List)
    object Stats : Screen("stats", "Stats", Icons.Filled.BarChart)
    object Segments : Screen("segments", "Segments", Icons.Filled.Flag)
    object Areas : Screen("areas", "Areas", Icons.Filled.Map)
    object Challenge : Screen("challenge", "Challenge", Icons.Filled.EmojiEvents)
}

val bottomNavItems = listOf(Screen.Record, Screen.History, Screen.Stats, Screen.Segments, Screen.Areas, Screen.Challenge)

@Composable
fun RideheadNavHost() {
    val navController = rememberNavController()

    Scaffold(
        bottomBar = {
            NavigationBar {
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = backStackEntry?.destination
                bottomNavItems.forEach { screen ->
                    NavigationBarItem(
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        label = { Text(screen.label) },
                        selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Record.route,
            modifier = androidx.compose.ui.Modifier.padding(padding)
        ) {
            composable(Screen.Record.route) { RecordScreen(onOpenSettings = { navController.navigate("settings") }) }
            composable(Screen.History.route) { HistoryScreen(navController) }
            composable(
                "historyDetail/{rideId}",
                arguments = listOf(navArgument("rideId") { type = NavType.StringType })
            ) { backStackEntry ->
                val rideId = backStackEntry.arguments?.getString("rideId") ?: return@composable
                HistoryDetailScreen(rideId = rideId, onBack = { navController.popBackStack() })
            }
            composable(Screen.Stats.route) { StatsScreen() }
            composable(Screen.Segments.route) { SegmentsScreen(navController) }
            composable(
                "segmentDetail/{segmentId}",
                arguments = listOf(navArgument("segmentId") { type = NavType.StringType })
            ) { backStackEntry ->
                val segmentId = backStackEntry.arguments?.getString("segmentId") ?: return@composable
                SegmentDetailScreen(segmentId = segmentId, onBack = { navController.popBackStack() })
            }
            composable(Screen.Areas.route) { AreasScreen(navController) }
            composable(
                "areaDetail/{zoneName}",
                arguments = listOf(navArgument("zoneName") { type = NavType.StringType })
            ) { backStackEntry ->
                val zoneName = backStackEntry.arguments?.getString("zoneName") ?: return@composable
                AreaDetailScreen(encodedZoneName = zoneName, onBack = { navController.popBackStack() })
            }
            composable(Screen.Challenge.route) { ChallengeScreen() }
            composable("settings") { SettingsScreen(onBack = { navController.popBackStack() }, onOpenSensors = { navController.navigate("sensors") }) }
            composable("sensors") { SensorsScreen(onBack = { navController.popBackStack() }) }
        }
    }
}
