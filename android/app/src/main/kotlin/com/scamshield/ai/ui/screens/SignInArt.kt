package com.scamshield.ai.ui.screens

import android.app.Activity
import android.provider.Settings
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.scamshield.ai.R
import com.scamshield.ai.data.SignInStep
import com.scamshield.ai.ui.theme.shield
import kotlinx.coroutines.delay

/** Where the shield rests, across the width and down from the status bar, how large, and the colour behind it. The same places as on the website (web/app/globals.css, .auth-art). */
private enum class Spot(val x: Float, val y: Float, val z: Float, val ground: Color) {
    OPEN(.5f, 290f, 0f, Color(0xFF0B5FFF)), IN(.78f, 104f, .8f, Color(0xFF050F38)), UP(.30f, 92f, .8f, Color(0xFF0A3FD2)), CODE(.5f, 98f, .72f, Color(0xFF050F38)), NEW(.82f, 92f, .8f, Color(0xFF07206B))
}
private fun spot(s: SignInStep) = when (s) { SignInStep.START -> Spot.IN; SignInStep.CREATE -> Spot.UP; SignInStep.CODE, SignInStep.DETAILS -> Spot.CODE; SignInStep.NEW_PASSWORD -> Spot.NEW }
private val Glide = CubicBezierEasing(.22f, .8f, .24f, 1f)
/** From the outside in, with the width of each in dp. */
private val Ripples = listOf(Color(0xFF0A2580) to 700f, Color(0xFF0C3BC4) to 530f, Color(0xFF0B5FFF) to 385f, Color(0xFF2E93FF) to 268f, Color(0xFF6CCBFF) to 184f, Color(0xFF061339) to 132f)
private fun path(d: String) = PathParser().parsePathString(d).toPath()
private val Outer by lazy { path("M50,2 C64,13 80,20 97,22 C100,62 85,94 50,114 C15,94 0,62 3,22 C20,20 36,13 50,2 Z") }
private val Inner by lazy { path("M50,15 C61,23 73,28 86,30.5 C87,60.5 76,84.5 50,101 C24,84.5 13,60.5 14,30.5 C27,28 39,23 50,15 Z") }
private val Shackle by lazy { path("M38,56 V45 A12,12 0 0 1 62,45 V56") }
private val Keyhole by lazy { path("M50,61 A5,5 0 0 1 52.6,70.3 L54,77.5 H46 L47.4,70.3 A5,5 0 0 1 50,61 Z") }

/** The opening plays once each time the app is started, and not at all when animations are switched off on the phone. */
internal var opened = false

/**
 * The frame around signing in: our shield with ripples in its own shape. The padlock snaps shut, the ripples spread, the form rises over
 * them, and then the shield glides to a new place for every step with the ripples trailing after it. All of it is decoration.
 */
@Composable
fun SignInFrame(step: SignInStep, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val ctx = LocalContext.current; val view = LocalView.current; val still = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    var open by remember { mutableStateOf(!opened && !still) }; val snap = remember { Animatable(if (open) -11f else 0f) }; val ring = remember { Animatable(1f) }
    LaunchedEffect(Unit) { opened = true; if (open) { delay(260); snap.animateTo(2.5f, tween(300, easing = FastOutLinearInEasing)); snap.animateTo(0f, tween(130)); delay(160); open = false } }
    var last by remember { mutableStateOf(step to open) }
    LaunchedEffect(step, open) { if (last != step to open) { last = step to open; ring.snapTo(0f); ring.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing)) } }
    // The picture is dark in both themes, so the clock and battery above it have to be light while it is there.
    DisposableEffect(view) {
        val w = (view.context as? Activity)?.window; val bars = w?.let { WindowCompat.getInsetsController(it, view) }; val before = bars?.isAppearanceLightStatusBars ?: false
        bars?.isAppearanceLightStatusBars = false; onDispose { bars?.isAppearanceLightStatusBars = before }
    }
    val move = updateTransition(if (open) Spot.OPEN else spot(step), label = "shield")
    val ground by move.animateColor({ tween(900) }, label = "ground") { it.ground }
    // One set of places per ripple, the innermost first to leave. The shield itself moves with the innermost.
    val at = Ripples.indices.map { i ->
        val lag = Ripples.size - 1 - i; val t = tween<Float>(750 + lag * 90, lag * 35, Glide)
        Triple(move.animateFloat({ t }, label = "x$i") { it.x }, move.animateFloat({ t }, label = "y$i") { it.y }, move.animateFloat({ t }, label = "z$i") { it.z })
    }
    val core by move.animateFloat({ tween(750, easing = Glide) }, label = "core") { if (it == Spot.OPEN) 1.7f else it.z }
    val rise by move.animateFloat({ tween(950, easing = Glide) }, label = "rise") { if (it == Spot.OPEN) 1f else 0f }
    val bar = WindowInsets.statusBars.getTop(LocalDensity.current); val scroll = rememberScrollState(); val ink = shield.ink
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().drawWithContent { drawRect(ground); drawContent() }) {
        val full = maxHeight; val head = 270.dp + with(LocalDensity.current) { bar.toDp() }
        Canvas(Modifier.fillMaxSize()) {
            val up = bar - scroll.value.toFloat()
            fun put(x: Float, y: Float, width: Float, f: DrawScope.() -> Unit) { val left = size.width * x; val top = up + y.dp.toPx(); val by = width.dp.toPx() / 100f; if (by > 0f) withTransform({ translate(left, top); scale(by, by, Offset.Zero); translate(-50f, -56f) }, f) }
            Ripples.forEachIndexed { i, (c, w) -> put(at[i].first.value, at[i].second.value, w * at[i].third.value) { drawPath(Outer, c) } }
            val x = at.last().first.value; val y = at.last().second.value
            if (ring.value < 1f) put(x, y, 150f * (.7f + 2.7f * ring.value) * .9f) { drawPath(Outer, Color(0xFFCFE6FF), (1f - ring.value) * .9f, Stroke(1.6f)) }
            put(x, y, 74f * core) {
                drawPath(Outer, Brush.linearGradient(0f to Color(0xFFCFE0FF), .45f to Color(0xFF4C8BFF), 1f to Color(0xFF0B5FFF), start = Offset.Zero, end = Offset(50f, 116f))); drawPath(Inner, Brush.verticalGradient(listOf(Color(0xFF1A3FD6), Color(0xFF0A1C8C)), 15f, 101f))
                translate(0f, snap.value) { drawPath(Shackle, Color(0xFFEAF2FF), style = Stroke(7.5f)) }
                drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFB9D3FF)), 52f, 84f), Offset(30f, 52f), Size(40f, 32f), CornerRadius(6f)); drawPath(Keyhole, Color(0xFF0A1C8C))
            }
        }
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().heightIn(min = head).drawWithContent { drawRect(Brush.verticalGradient(.3f to Color.Transparent, .78f to Color(0xD9030A24)), alpha = 1f - rise); drawContent() }, contentAlignment = Alignment.BottomCenter) {
                if (!open) Words(step, Modifier.padding(top = head - 130.dp, bottom = 44.dp))
            }
            Column(Modifier.fillMaxWidth().graphicsLayer { translationY = size.height * rise }, horizontalAlignment = Alignment.CenterHorizontally) {
                // The top edge of the form has the shoulders of the shield. It is steep while it rises and settles almost flat.
                Canvas(Modifier.fillMaxWidth().height(0.dp)) {
                    val h = (30f + 74f * rise).dp.toPx(); val w = size.width
                    drawPath(Path().apply { moveTo(0f, 1f); lineTo(0f, -h * .45f); cubicTo(w * .175f, -h * .5f, w * .35f, -h * .65f, w * .5f, -h); cubicTo(w * .65f, -h * .65f, w * .825f, -h * .5f, w, -h * .45f); lineTo(w, 1f); close() }, ink)
                }
                Box(Modifier.fillMaxWidth().background(ink).heightIn(min = (full - head).coerceAtLeast(0.dp)), contentAlignment = Alignment.TopCenter) {
                    CompositionLocalProvider(LocalContentColor provides shield.text) { Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp).navigationBarsPadding().padding(bottom = 28.dp), content = content) }
                }
            }
        }
        IconButton(onBack, Modifier.statusBarsPadding().padding(4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White) }
    }
}

/** The heading is wiped in from the left every time the step changes. */
@Composable
private fun Words(step: SignInStep, modifier: Modifier) = key(step) {
    val seen = remember { Animatable(0f) }; LaunchedEffect(Unit) { seen.animateTo(1f, tween(800, 160, Glide)) }
    val (title, body) = when (step) { SignInStep.START -> R.string.si_h_in to R.string.si_h_in_b; SignInStep.CREATE -> R.string.si_h_up to R.string.si_h_up_b; SignInStep.DETAILS -> R.string.si_details to R.string.si_details_b; SignInStep.CODE -> R.string.si_code_title to R.string.si_h_code_b; SignInStep.NEW_PASSWORD -> R.string.si_h_new to R.string.si_h_new_b }
    Column(modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp).drawWithContent { clipRect(right = size.width * seen.value) { this@drawWithContent.drawContent() } }) {
        Text(stringResource(title), Modifier.semantics { heading() }.testTag("sign_in_title"), color = Color.White, style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(body), Modifier.padding(top = 4.dp), color = Color(0xFFD5E3FF), style = MaterialTheme.typography.bodyLarge)
    }
}
