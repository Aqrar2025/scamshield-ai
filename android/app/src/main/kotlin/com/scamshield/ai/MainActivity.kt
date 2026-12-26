package com.scamshield.ai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.scamshield.ai.data.Settings
import com.scamshield.ai.data.SettingsStore
import com.scamshield.ai.data.ThemeMode
import com.scamshield.ai.ui.AppRoot
import com.scamshield.ai.ui.Shared
import com.scamshield.ai.ui.screens.LockScreen
import com.scamshield.ai.ui.theme.ScamShieldTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var store: SettingsStore
    private val shared = MutableStateFlow<Shared?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val state = store.settings.stateIn(lifecycleScope, SharingStarted.Eagerly, null as Settings?)
        splash.setKeepOnScreenCondition { state.value == null }
        if (savedInstanceState == null) read(intent)
        setContent {
            val s by state.collectAsStateWithLifecycle()
            val settings = s ?: return@setContent
            val dark = when (settings.theme) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> isSystemInDarkTheme() }
            LaunchedEffect(dark) { val t = android.graphics.Color.TRANSPARENT; val st = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t); enableEdgeToEdge(st, st) }
            ScamShieldTheme(settings.theme) {
                var unlocked by remember { mutableStateOf(!settings.appLock) }
                if (!unlocked) LockScreen(this) { unlocked = true } else AppRoot(settings, shared)
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); read(intent) }

    private fun read(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        if (i.type?.startsWith("image/") == true) IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { shared.value = Shared(image = it) }
        else i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { shared.value = Shared(text = it.take(10_000)) }
    }
}
