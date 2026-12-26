package com.scamshield.ai.ui

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.scamshield.ai.R
import com.scamshield.ai.data.Settings
import com.scamshield.ai.ui.screens.*
import com.scamshield.ai.ui.theme.shield
import kotlinx.coroutines.flow.MutableStateFlow

/** Something the user sent to ScamShield with Android's share sheet. */
data class Shared(val text: String? = null, val image: Uri? = null)

object Route {
    const val SPLASH = "splash"; const val ONBOARDING = "onboarding"; const val HOME = "home"; const val HISTORY = "history"; const val THREATS = "threats"; const val SETTINGS = "settings"
    const val SCAN = "scan/{type}"; const val QR = "qr"; const val RESULT = "result/{id}"; const val AUTH = "auth"; const val HELP = "help"; const val SERVER = "server"; const val LEGAL = "legal/{doc}"; const val REPORTS = "reports"
    fun scan(type: String) = "scan/$type"
    fun result(id: String) = "result/$id"
    fun legal(doc: String) = "legal/$doc"
}

private val tabs = listOf(Triple(Route.HOME, R.string.tab_home, Icons.Rounded.Home), Triple(Route.HISTORY, R.string.tab_history, Icons.Rounded.History), Triple(Route.THREATS, R.string.tab_threats, Icons.Rounded.Policy), Triple(Route.SETTINGS, R.string.tab_settings, Icons.Rounded.Settings))

@Composable
fun AppRoot(settings: Settings, shared: MutableStateFlow<Shared?>, nav: NavHostController = rememberNavController()) {
    val incoming by shared.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState(); val route = entry?.destination?.route
    LaunchedEffect(incoming, settings.onboarded, route) { if (incoming != null && settings.onboarded && route != null && route != Route.SPLASH && route != Route.SCAN) nav.navigate(Route.scan("message")) }
    Scaffold(
        containerColor = shield.ink, contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (tabs.any { it.first == route }) NavigationBar(containerColor = shield.panel, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
                tabs.forEach { (r, label, icon) ->
                    NavigationBarItem(route == r, { if (route != r) nav.navigate(r) { popUpTo(Route.HOME) { saveState = true }; launchSingleTop = true; restoreState = true } }, { Icon(icon, null) }, Modifier.testTag("tab_$r"), label = { Text(stringResource(label), style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = shield.onElectric, indicatorColor = shield.electric, selectedTextColor = shield.text, unselectedIconColor = shield.soft, unselectedTextColor = shield.soft))
                }
            }
        },
    ) { pad ->
        val back: () -> Unit = { nav.popBackStack() }
        val openResult: (String) -> Unit = { nav.navigate(Route.result(it)) }
        NavHost(nav, Route.SPLASH, Modifier.padding(bottom = pad.calculateBottomPadding()).consumeWindowInsets(pad), enterTransition = { fadeIn(tween(180)) }, exitTransition = { fadeOut(tween(120)) }, popEnterTransition = { fadeIn(tween(180)) }, popExitTransition = { fadeOut(tween(120)) }) {
            composable(Route.SPLASH, enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None }) { SplashScreen { nav.navigate(if (settings.onboarded) Route.HOME else Route.ONBOARDING) { popUpTo(Route.SPLASH) { inclusive = true } } } }
            composable(Route.ONBOARDING) { OnboardingScreen { nav.navigate(Route.HOME) { popUpTo(Route.ONBOARDING) { inclusive = true } } } }
            composable(Route.HOME) { HomeScreen(onScan = { nav.navigate(Route.scan(it)) }, onQr = { nav.navigate(Route.QR) }, onResult = openResult, onHelp = { nav.navigate(Route.HELP) }, onHistory = { nav.navigate(Route.HISTORY) }, onSettings = { nav.navigate(Route.SETTINGS) }) }
            composable(Route.HISTORY) { HistoryScreen(openResult) { nav.navigate(Route.scan("message")) } }
            composable(Route.THREATS) { ThreatsScreen { nav.navigate(Route.SERVER) } }
            composable(Route.SETTINGS) { SettingsScreen(onAccount = { nav.navigate(Route.AUTH) }, onServer = { nav.navigate(Route.SERVER) }, onLegal = { nav.navigate(Route.legal(it)) }, onReports = { nav.navigate(Route.REPORTS) }) }
            composable(Route.SCAN, listOf(navArgument("type") { type = NavType.StringType })) { e -> ScanScreen(e.arguments?.getString("type") ?: "message", incoming, { shared.value = null }, back) { nav.navigate(Route.result(it)) { popUpTo(Route.SCAN) { inclusive = true } } } }
            composable(Route.QR) { QrScreen(back) { nav.navigate(Route.result(it)) { popUpTo(Route.QR) { inclusive = true } } } }
            composable(Route.RESULT) { ResultScreen(back, onHelp = { nav.navigate(Route.HELP) }) { nav.navigate(Route.scan(it)) { popUpTo(Route.HOME) } } }
            composable(Route.AUTH) { AuthScreen(back) { nav.navigate(Route.SERVER) } }
            composable(Route.HELP) { HelpScreen(back) }
            composable(Route.SERVER) { ServerScreen(back) }
            composable(Route.LEGAL) { e -> LegalScreen(e.arguments?.getString("doc") ?: "about", back) }
            composable(Route.REPORTS) { ReportsScreen(back) }
        }
    }
}
