package com.scamshield.ai.ui.screens

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.SettingsStore
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import com.scamshield.engine.Highlight
import com.scamshield.engine.Thresholds
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class StartViewModel @Inject constructor(private val store: SettingsStore, private val engine: Analyzer) : ViewModel() {
    /** The splash waits for real work: loading the detection model. */
    suspend fun warm() = withContext(Dispatchers.Default) { engine.message("warm up"); Unit }
    fun finishOnboarding(done: () -> Unit) = viewModelScope.launch { store.update { it.copy(onboarded = true) }; done() }
}

@Composable
fun SplashScreen(vm: StartViewModel = hiltViewModel(), onDone: () -> Unit) {
    LaunchedEffect(Unit) { val t = System.currentTimeMillis(); vm.warm(); delay((1150 - (System.currentTimeMillis() - t)).coerceAtLeast(0)); onDone() }
    Column(Modifier.fillMaxSize().backdrop().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        val p = remember { Animatable(0f) }; LaunchedEffect(Unit) { p.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
        Art(R.drawable.art_hero, Modifier.widthIn(max = 340.dp).fillMaxWidth().graphicsLayer { alpha = p.value; scaleX = .9f + .1f * p.value; scaleY = scaleX }); Spacer(Modifier.height(12.dp))
        Brand(style = MaterialTheme.typography.displayMedium); Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.tagline), color = shield.cyan, style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(36.dp))
        LinearProgressIndicator(Modifier.width(120.dp).clip(CircleShape), shield.electric, shield.raised); Spacer(Modifier.height(10.dp)); Soft(stringResource(R.string.loading_model))
    }
}

@Composable
fun OnboardingScreen(vm: StartViewModel = hiltViewModel(), onDone: () -> Unit) {
    val pager = rememberPagerState { 3 }; val scope = rememberCoroutineScope(); val finish = { vm.finishOnboarding(onDone); Unit }
    Column(Modifier.fillMaxSize().backdrop().safeDrawingPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { ShieldMark(36.dp); TextButton(finish, Modifier.testTag("skip")) { Text(stringResource(R.string.skip), color = shield.soft, style = MaterialTheme.typography.labelLarge) } }
        HorizontalPager(pager, Modifier.weight(1f).widthIn(max = 560.dp)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.Center) {
                Art(listOf(R.drawable.art_search, R.drawable.art_alert, R.drawable.art_bars)[page], Modifier.height(104.dp)); Spacer(Modifier.height(20.dp))
                when (page) {
                    0 -> { val t = stringResource(R.string.onb_sample); val marks = listOf(R.string.onb_mark1, R.string.onb_mark2, R.string.onb_mark3).map { stringResource(it) }; Evidence(t, marks.mapNotNull { m -> t.indexOf(m).takeIf { it >= 0 }?.let { Highlight(it, it + m.length, "") } }, shield.high) }
                    1 -> Panel { listOf(R.string.tool_message to R.string.onb_message, R.string.tool_url to R.string.onb_url, R.string.tool_qr to R.string.onb_qr, R.string.tool_phone to R.string.onb_phone).forEachIndexed { i, (a, b) -> Row2(toolIcons[i], stringResource(a), stringResource(b)) } }
                    else -> Panel { Text(stringResource(R.string.onb_example), color = shield.soft, style = MaterialTheme.typography.bodySmall); Text("82", color = shield.critical, style = MaterialTheme.typography.displayLarge); ScoreBar(82, listOf("a" to 30.0, "b" to 34.0, "c" to 18.0), Thresholds(), stringResource(R.string.onb_example), animate = false); Spacer(Modifier.height(12.dp)); Legend(listOf("language" to 30.0, "rules" to 34.0, "link" to 18.0), 82) }
                }
                Spacer(Modifier.height(32.dp))
                Text(stringResource(listOf(R.string.onb_t1, R.string.onb_t2, R.string.onb_t3)[page]), style = MaterialTheme.typography.headlineLarge); Spacer(Modifier.height(12.dp))
                Text(stringResource(listOf(R.string.onb_b1, R.string.onb_b2, R.string.onb_b3)[page]), color = shield.soft, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Row(Modifier.padding(vertical = 18.dp), Arrangement.spacedBy(8.dp)) { repeat(3) { Box(Modifier.height(8.dp).width(if (it == pager.currentPage) 28.dp else 8.dp).clip(CircleShape).background(if (it == pager.currentPage) shield.cyan else shield.raised)) } }
        BigButton(stringResource(if (pager.currentPage == 2) R.string.start else R.string.next), { if (pager.currentPage == 2) finish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, Modifier.widthIn(max = 560.dp).padding(bottom = 16.dp).testTag("next"))
    }
}

fun canLock(a: android.content.Context) = BiometricManager.from(a).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

fun prompt(a: AppCompatActivity, ok: () -> Unit) {
    val p = BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = ok() })
    p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(a.getString(R.string.lock_title)).setSubtitle(a.getString(R.string.lock_body)).setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build())
}

@Composable
fun LockScreen(a: AppCompatActivity, onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { if (canLock(a)) prompt(a, onUnlock) else onUnlock() }
    Column(Modifier.fillMaxSize().backdrop().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) { ShieldMark(96.dp); Spacer(Modifier.height(20.dp)); Text(stringResource(R.string.lock_title), style = MaterialTheme.typography.headlineMedium); Spacer(Modifier.height(24.dp)); BigButton(stringResource(R.string.unlock), { prompt(a, onUnlock) }) }
}
