package com.scamshield.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.lifecycleScope
import com.scamshield.ai.data.Settings
import com.scamshield.ai.data.SettingsStore
import com.scamshield.ai.data.ThemeMode
import com.scamshield.ai.guard.Guard
import com.scamshield.ai.ui.AppRoot
import com.scamshield.ai.ui.Shared
import com.scamshield.ai.ui.screens.LockScreen
import com.scamshield.ai.ui.screens.TermsGate
import com.scamshield.ai.ui.theme.ScamShieldTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var store: SettingsStore
    @Inject lateinit var guard: Guard
    @Inject lateinit var updates: com.scamshield.ai.guard.Updates
    @Inject lateinit var news: com.scamshield.ai.data.News
    /** The emulator tests reach the saved account through this. */
    @Inject lateinit var account: com.scamshield.ai.data.AccountRepository
    @Inject lateinit var strong: com.scamshield.ai.data.Strong
    @Inject lateinit var sync: com.scamshield.ai.data.ActivitySync
    @Inject lateinit var work: com.scamshield.ai.work.WorkScheduler
    private val shared = MutableStateFlow<Shared?>(null)
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val state = store.settings.stateIn(lifecycleScope, SharingStarted.Eagerly, null as Settings?)
        splash.setKeepOnScreenCondition { state.value == null }
        if (savedInstanceState == null) read(intent)
        // Asked once, after the terms and the introduction. Warnings and update notices need it; everything else works without it.
        if (Build.VERSION.SDK_INT >= 33) lifecycleScope.launch {
            store.settings.first { it.accepted && it.onboarded && !it.askedNotify }; store.update { it.copy(askedNotify = true) }
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // mmBERT, the larger language model. Phones that can run it get it by themselves, on Wi-Fi.
        lifecycleScope.launch { store.settings.first { it.accepted && it.onboarded }; strong.offer() }
        // A new check reaches the account within a second. Without internet it is sent later, also if the app is closed by then.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { sync.waiting.conflate().collect { n -> if (n > 0) { delay(700); if (sync.flush()) account.refresh() else work.sendActivity() } } } }
        setContent {
            val s by state.collectAsStateWithLifecycle()
            val settings = s ?: return@setContent
            val dark = when (settings.theme) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> isSystemInDarkTheme() }
            LaunchedEffect(dark) { val t = android.graphics.Color.TRANSPARENT; val st = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t); enableEdgeToEdge(st, st) }
            ScamShieldTheme(settings.theme) {
                var unlocked by remember { mutableStateOf(!settings.appLock) }
                // Sets the text colour for every screen. Without it, screens outside the main layout would use black text.
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                    when {
                        // Nothing else in the app can be reached before the terms are accepted. Declining, or going back, closes it.
                        !settings.accepted -> TermsGate(onDecline = { finishAndRemoveTask() })
                        !unlocked -> LockScreen(this@MainActivity) { unlocked = true }
                        else -> AppRoot(settings, shared)
                    }
                }
            }
        }
    }

    /** Android can refuse to start the service while the app is in the background, so make sure it runs once the app is open. */
    override fun onStart() { super.onStart(); lifecycleScope.launch { guard.restore() }; lifecycleScope.launch { updates.check() }; lifecycleScope.launch { news.load() }; lifecycleScope.launch { account.refresh() } }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); read(intent) }

    private fun read(i: Intent?) {
        when (i?.action) {
            Intent.ACTION_SEND ->
                if (i.type?.startsWith("image/") == true) IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { shared.value = Shared(image = it) }
                else i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { shared.value = Shared(text = it.take(10_000)) }
            // Text selected in another app, then "Check for scams" in the menu that opens over it.
            Intent.ACTION_PROCESS_TEXT -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let { shared.value = Shared(text = it.take(10_000), now = true) }
            // From one of our own notifications or the widget. Other apps could send this too, so only a few harmless screens are accepted.
            ACTION_OPEN -> i.getStringExtra(EXTRA_ROUTE)?.takeIf { Regex("protection|threats|account|practice|qr|scan/message|result/[0-9a-f-]{36}").matches(it) }?.let { shared.value = Shared(route = it) }
        }
    }

    companion object { const val ACTION_OPEN = "com.scamshield.ai.OPEN"; const val EXTRA_ROUTE = "route" }
}
