package dev.anxkhn.localscale.ui.nav

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.anxkhn.localscale.LocalScaleApp
import dev.anxkhn.localscale.ui.AppViewModel
import dev.anxkhn.localscale.ui.history.HistoryScreen
import dev.anxkhn.localscale.ui.history.MetricScreen
import dev.anxkhn.localscale.ui.history.ReadingScreen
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
    if (!state.ready) return
    if (state.needsOnboarding && state.profiles.isEmpty()) {
        OnboardingScreen(onCreate = vm::saveProfile)
        return
    }
    val nav = rememberNavController()
    val back by nav.currentBackStackEntryAsState()
    val current = back?.destination?.route
    val hideBar = current?.startsWith("reading") == true
    Scaffold(
        bottomBar = {
            if (!hideBar) {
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
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "home",
            modifier = Modifier.padding(padding),
            enterTransition = {
                slideInHorizontally(tween(160)) { it / 5 } + fadeIn(tween(90))
            },
            exitTransition = {
                slideOutHorizontally(tween(140)) { -it / 8 } + fadeOut(tween(80))
            },
            popEnterTransition = {
                slideInHorizontally(tween(160)) { -it / 5 } + fadeIn(tween(90))
            },
            popExitTransition = {
                slideOutHorizontally(tween(140)) { it / 5 } + fadeOut(tween(80))
            },
        ) {
            composable("home") {
                HomeScreen(
                    state = state,
                    vm = vm,
                    onWeigh = { nav.navigate("weigh") { launchSingleTop = true } },
                    onOpenReading = { id -> nav.navigate("reading/$id") },
                )
            }
            composable("weigh") {
                WeighScreen(
                    state = state,
                    vm = vm,
                    onDone = { nav.navigate("home") { popUpTo("home") { inclusive = true }; launchSingleTop = true } },
                    onSaved = { id -> nav.navigate("reading/$id") },
                )
            }
            composable("history") {
                HistoryScreen(state, vm) { id -> nav.navigate("reading/$id") }
            }
            composable("settings") { SettingsScreen(state, vm) }
            composable(
                "reading/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                ReadingScreen(
                    measurementId = id,
                    state = state,
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onMetric = { metric -> nav.navigate("reading/$id/metric/$metric") },
                )
            }
            composable(
                "reading/{id}/metric/{metricId}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("metricId") { type = NavType.StringType },
                ),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                val metric = entry.arguments?.getString("metricId") ?: return@composable
                MetricScreen(
                    measurementId = id,
                    metricId = metric,
                    state = state,
                    vm = vm,
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}
