package com.scamshield.ai.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.scamshield.ai.R
import com.scamshield.ai.data.Settings
import com.scamshield.ai.ui.components.GlassBottomBar
import com.scamshield.ai.ui.screens.*
import com.scamshield.ai.ui.theme.shield
import kotlinx.coroutines.flow.MutableStateFlow

/** Something sent to ScamShield with Android's share sheet, or a screen opened from one of our notifications. */
data class Shared(val text: String? = null, val image: Uri? = null, val route: String? = null, /** Check it at once instead of only filling in the box. */ val now: Boolean = false)

object Route {
    const val SPLASH = "splash"; const val ONBOARDING = "onboarding"; const val HOME = "home"; const val HISTORY = "history"; const val THREATS = "threats"; const val SETTINGS = "settings"
    const val SCAN = "scan/{type}"; const val QR = "qr"; const val RESULT = "result/{id}"; const val BATCH = "batch/{ids}"; const val PROTECTION = "protection"
    const val HELP = "help"; const val SERVER = "server"; const val LEGAL = "legal/{doc}"; const val REPORTS = "reports"; const val ACCOUNT = "account"; const val MANAGE = "account/manage"; const val PRACTICE = "practice"; const val OFFLINE = "offline"; const val GUIDE = "guide"
    fun scan(type: String) = "scan/$type"
    fun result(id: String) = "result/$id"
    fun batch(ids: List<String>) = "batch/" + ids.joinToString(",")
    /** One result opens directly, several open as a list. */
    fun results(ids: List<String>) = ids.singleOrNull()?.let(::result) ?: batch(ids)
    fun legal(doc: String) = "legal/$doc"
}

private val tabs = listOf(Triple(Route.HOME, R.string.tab_home, Icons.Rounded.Home), Triple(Route.PROTECTION, R.string.tab_protection, Icons.Rounded.Shield), Triple(Route.THREATS, R.string.tab_threats, Icons.Rounded.Policy), Triple(Route.HISTORY, R.string.tab_history, Icons.Rounded.History), Triple(Route.SETTINGS, R.string.tab_settings, Icons.Rounded.Settings))

/** Tabs sit side by side and only fade. Other screens open on top, so they slide a little. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.moves() = tabs.none { it.first == targetState.destination.route } || tabs.none { it.first == initialState.destination.route }

@Composable
fun AppRoot(settings: Settings, shared: MutableStateFlow<Shared?>, nav: NavHostController = rememberNavController()) {
    val incoming by shared.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState(); val route = entry?.destination?.route
    val tab: (String) -> Unit = { r -> nav.navigate(r) { popUpTo(Route.HOME) { saveState = true }; launchSingleTop = true; restoreState = true } }
    LaunchedEffect(incoming, settings.onboarded, route) {
        val x = incoming ?: return@LaunchedEffect
        if (!settings.onboarded || route == null || route == Route.SPLASH || route == Route.ONBOARDING) return@LaunchedEffect
        if (x.route != null) { shared.value = null; if (tabs.any { it.first == x.route }) tab(x.route) else nav.navigate(x.route) { launchSingleTop = true } }
        else if (route != Route.SCAN) nav.navigate(Route.scan("message"))
    }
    Scaffold(
        containerColor = shield.ink, contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (tabs.any { it.first == route }) GlassBottomBar(tabs, route, tab) },
    ) { pad ->
        val back: () -> Unit = { nav.popBackStack() }
        val openResult: (String) -> Unit = { nav.navigate(Route.result(it)) }
        NavHost(nav, Route.SPLASH, Modifier.padding(bottom = pad.calculateBottomPadding()).consumeWindowInsets(pad), enterTransition = { fadeIn(tween(200)) + slideInHorizontally(tween(260)) { if (moves()) it / 10 else 0 } }, exitTransition = { fadeOut(tween(120)) }, popEnterTransition = { fadeIn(tween(200)) }, popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { if (moves()) it / 10 else 0 } }) {
            composable(Route.SPLASH, enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None }) { SplashScreen { nav.navigate(if (settings.onboarded) Route.HOME else Route.ONBOARDING) { popUpTo(Route.SPLASH) { inclusive = true } } } }
            composable(Route.ONBOARDING) { OnboardingScreen { nav.navigate(Route.HOME) { popUpTo(Route.ONBOARDING) { inclusive = true } } } }
            composable(Route.HOME) { HomeScreen(onScan = { nav.navigate(Route.scan(it)) }, onQr = { nav.navigate(Route.QR) }, onResults = { nav.navigate(Route.results(it)) }, onHelp = { nav.navigate(Route.HELP) }, onHistory = { tab(Route.HISTORY) }, onProtection = { tab(Route.PROTECTION) }, onAccount = { nav.navigate(Route.ACCOUNT) }, onPractice = { nav.navigate(Route.PRACTICE) }, onGuide = { nav.navigate(Route.GUIDE) }, onOffline = { nav.navigate(Route.OFFLINE) }, onServer = { nav.navigate(Route.SERVER) }) }
            composable(Route.PROTECTION) { ProtectionScreen(openResult) }
            composable(Route.HISTORY) { HistoryScreen(openResult) { nav.navigate(Route.scan("message")) } }
            composable(Route.THREATS) { ThreatsScreen() }
            composable(Route.SETTINGS) { SettingsScreen(onServer = { nav.navigate(Route.SERVER) }, onLegal = { nav.navigate(Route.legal(it)) }, onReports = { nav.navigate(Route.REPORTS) }, onAccount = { nav.navigate(Route.ACCOUNT) }, onOffline = { nav.navigate(Route.OFFLINE) }) }
            composable(Route.SCAN, listOf(navArgument("type") { type = NavType.StringType })) { e -> ScanScreen(e.arguments?.getString("type") ?: "message", incoming, { shared.value = null }, back, onServer = { nav.navigate(Route.SERVER) }) { nav.navigate(Route.results(it)) { popUpTo(Route.SCAN) { inclusive = true } } } }
            composable(Route.QR) { QrScreen(back) { nav.navigate(Route.result(it)) { popUpTo(Route.QR) { inclusive = true } } } }
            composable(Route.RESULT) { ResultScreen(back, onHelp = { nav.navigate(Route.HELP) }, onAccount = { nav.navigate(Route.ACCOUNT) }) { nav.navigate(Route.scan(it)) { popUpTo(Route.HOME) } } }
            composable(Route.BATCH) { BatchScreen(back, openResult) }
            composable(Route.HELP) { HelpScreen(back) }
            composable(Route.SERVER) { ServerScreen(back) }
            composable(Route.LEGAL) { e -> LegalScreen(e.arguments?.getString("doc") ?: "about", back) }
            composable(Route.PRACTICE) { PracticeScreen(back) { nav.navigate(Route.scan("message")) { popUpTo(Route.HOME) } } }
            composable(Route.OFFLINE) { OfflineScreen(back, onGuide = { nav.navigate(Route.GUIDE) }, onPractice = { nav.navigate(Route.PRACTICE) }, onHelp = { nav.navigate(Route.HELP) }) }
            composable(Route.GUIDE) { GuideScreen(back) }
            composable(Route.ACCOUNT) { AccountScreen(back, onManage = { nav.navigate(Route.MANAGE) }) }
            composable(Route.MANAGE) { ManageScreen(back) }
            composable(Route.REPORTS) { ReportsScreen(back) }
        }
    }
}
