package com.lifeforms.exchange.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lifeforms.exchange.MainViewModel

object Routes {
    const val SPLASH = "splash"; const val ONBOARDING = "onboarding"
    const val HOME = "home"; const val EXPLORER = "explorer"; const val CREATOR = "creator"; const val LAB = "lab"
    const val EVOLUTION = "evolution"; const val PASSPORT = "passport/{id}"; const val EXCHANGE = "exchange"
    const val DISCOVERY = "discovery"; const val BIOMES = "biomes"; const val CONTROLS = "controls"
    const val COLLECTION = "collection"; const val STATS = "stats"; const val SETTINGS = "settings"; const val GRAPHICS = "graphics"
    fun passport(id: String) = "passport/$id"
}

private class NavTab(val route: String, val label: String, val icon: ImageVector)

@Composable
fun AppNav(vm: MainViewModel) {
    val nav = rememberNavController()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Routes.SPLASH
    val tabs = listOf<NavTab>(
        NavTab(Routes.HOME, "World", Icons.Default.Home), NavTab(Routes.COLLECTION, "Species", Icons.Default.List),
        NavTab(Routes.EXCHANGE, "Exchange", Icons.Default.Share), NavTab(Routes.DISCOVERY, "Discover", Icons.Default.Search),
        NavTab(Routes.SETTINGS, "Settings", Icons.Default.Settings)
    )
    val isTab = tabs.any { it.route == route }
    val immersive = route == Routes.SPLASH || route == Routes.ONBOARDING || route == Routes.EXPLORER
    val wide = LocalConfiguration.current.screenWidthDp >= 600

    fun go(r: String) = nav.navigate(r) { launchSingleTop = true }
    fun goTab(r: String) = nav.navigate(r) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
    fun home() { nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = false }; launchSingleTop = true } }

    val host: @Composable (Modifier) -> Unit = { mod ->
        NavHost(nav, startDestination = Routes.SPLASH, modifier = mod) {
            composable(Routes.SPLASH) {
                SplashScreen(ready = prefs != null) {
                    val target = if (prefs?.onboarded == true) Routes.HOME else Routes.ONBOARDING
                    nav.navigate(target) { popUpTo(Routes.SPLASH) { inclusive = true } }
                }
            }
            composable(Routes.ONBOARDING) {
                var finishing by remember { mutableStateOf(false) }
                OnboardingScreen { vm.completeOnboarding(); finishing = true }
                if (finishing && prefs?.onboarded == true && prefs?.activeEco != null && (prefs?.activeEco ?: -1L) > 0)
                    LaunchedEffect(Unit) { nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } } }
            }
            composable(Routes.HOME) {
                HomeScreen(vm, { go(Routes.EXPLORER) }, { go(Routes.CONTROLS) }, { go(Routes.EVOLUTION) }, { go(Routes.STATS) }, { go(Routes.passport(it)) }, { go(Routes.LAB) })
            }
            composable(Routes.EXPLORER) { ExplorerScreen(vm) { nav.popBackStack() } }
            composable(Routes.CONTROLS) { SimControlsScreen(vm) { nav.popBackStack() } }
            composable(Routes.CREATOR) { CreatorScreen(vm, { nav.popBackStack() }) { id -> nav.popBackStack(); go(Routes.passport(id)) } }
            composable(Routes.LAB) { LabScreen(vm, { nav.popBackStack() }) { go(Routes.passport(it)) } }
            composable(Routes.EVOLUTION) { EvolutionScreen(vm, { nav.popBackStack() }) { go(Routes.passport(it)) } }
            composable(Routes.PASSPORT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                PassportScreen(vm, e.arguments?.getString("id") ?: "", { nav.popBackStack() }, { go(Routes.passport(it)) }, { go(Routes.LAB) })
            }
            composable(Routes.EXCHANGE) { ExchangeScreen(vm) { go(Routes.passport(it)) } }
            composable(Routes.DISCOVERY) { DiscoveryScreen(vm) { home() } }
            composable(Routes.BIOMES) { BiomeScreen(vm, { nav.popBackStack() }) { home() } }
            composable(Routes.COLLECTION) { CollectionScreen(vm, { go(Routes.CREATOR) }) { go(Routes.passport(it)) } }
            composable(Routes.STATS) { StatsScreen(vm) { nav.popBackStack() } }
            composable(Routes.SETTINGS) {
                SettingsScreen(vm, { go(Routes.GRAPHICS) }, { go(Routes.BIOMES) }, { go(Routes.STATS) }, { go(Routes.EVOLUTION) },
                    { nav.navigate(Routes.SPLASH) { popUpTo(0) } })
            }
            composable(Routes.GRAPHICS) { GraphicsScreen(vm) { nav.popBackStack() } }
        }
    }

    Box(Modifier.fillMaxSize().background(Lf.bg)) {
        when {
            immersive -> host(Modifier.fillMaxSize())
            wide -> Row(Modifier.fillMaxSize()) {
                if (isTab) NavigationRail(containerColor = Lf.surface) {
                    Spacer(Modifier.weight(1f))
                    tabs.forEach { t -> NavigationRailItem(route == t.route, { vm.click(); goTab(t.route) }, { Icon(t.icon, t.label) }, label = { Text(t.label) },
                        colors = NavigationRailItemDefaults.colors(selectedIconColor = Color(0xFF00201C), indicatorColor = Lf.mint, selectedTextColor = Lf.mint, unselectedIconColor = Lf.textDim, unselectedTextColor = Lf.textDim)) }
                    Spacer(Modifier.weight(1f))
                }
                host(Modifier.weight(1f).fillMaxHeight().navigationBarsPadding())
            }
            else -> Column(Modifier.fillMaxSize()) {
                host(Modifier.weight(1f).fillMaxWidth().let { if (isTab) it else it.navigationBarsPadding() })
                if (isTab) NavigationBar(containerColor = Lf.surface) {
                    tabs.forEach { t -> NavigationBarItem(route == t.route, { vm.click(); goTab(t.route) }, { Icon(t.icon, t.label) }, label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Color(0xFF00201C), indicatorColor = Lf.mint, selectedTextColor = Lf.mint, unselectedIconColor = Lf.textDim, unselectedTextColor = Lf.textDim)) }
                }
            }
        }
    }
}
