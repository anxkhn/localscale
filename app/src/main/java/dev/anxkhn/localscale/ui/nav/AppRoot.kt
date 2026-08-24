package dev.anxkhn.localscale.ui.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.anxkhn.localscale.LocalScaleApp
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.history.HistoryScreen
import dev.anxkhn.localscale.ui.home.HomeScreen
import dev.anxkhn.localscale.ui.profiles.OnboardingScreen
import dev.anxkhn.localscale.ui.settings.SettingsScreen
import dev.anxkhn.localscale.ui.weigh.WeighScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Outlined.Home),
    Tab("weigh", "Weigh", Icons.Outlined.MonitorWeight),
    Tab("history", "History", Icons.AutoMirrored.Outlined.ShowChart),
    Tab("settings", "Settings", Icons.Outlined.Settings),
)

@Composable
fun AppRoot(app: LocalScaleApp, vm: AppViewModel = viewModel()) {
    val state by vm.home.collectAsStateWithLifecycle()
    if (state.needsOnboarding && state.profiles.isEmpty()) {
        OnboardingScreen(onCreate = vm::saveProfile)
        return
    }
    val nav = rememberNavController()
    val back by nav.currentBackStackEntryAsState()
    val current = back?.destination?.route
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = current == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo("home") { inclusive = tab.route == "home" }
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(navController = nav, startDestination = "home", modifier = Modifier.padding(padding)) {
            composable("home") { HomeScreen(state, vm) { nav.navigate("weigh") { launchSingleTop = true } } }
            composable("weigh") { WeighScreen(state, vm) { nav.navigate("home") { popUpTo("home") { inclusive = true }; launchSingleTop = true } } }
            composable("history") { HistoryScreen(state, vm) }
            composable("settings") { SettingsScreen(state, vm) }
        }
    }
}
