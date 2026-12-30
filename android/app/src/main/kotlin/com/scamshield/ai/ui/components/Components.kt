package com.scamshield.ai.ui.components

import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Info
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.Image
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.scamshield.ai.R
import com.scamshield.ai.ui.theme.AtkinsonMono
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Highlight
import com.scamshield.engine.LocalText
import com.scamshield.engine.Thresholds

val lang: String @Composable get() = if (LocalConfiguration.current.locales[0].language in setOf("ms", "in", "id")) "ms" else "en"
@Composable fun LocalText.show() = get(lang)

/** The deep blue behind every screen, with a soft light at the top. */
@Composable
fun Modifier.backdrop(): Modifier { val c = shield; return this.background(c.ink).drawBehind { drawRect(Brush.radialGradient(listOf(c.glow, Color.Transparent), Offset(size.width * .5f, -size.width * .12f), size.width * 1.1f)) } }

/** The name, with "AI" in the accent colour. */
@Composable
fun Brand(modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleLarge) { val name = stringResource(R.string.app_name); val c = shield.cyan
    Text(buildAnnotatedString { append(name.removeSuffix("AI")); withStyle(SpanStyle(color = c)) { append("AI") } }, modifier, style = style) }

/** One of the drawn pictures. They only decorate, so screen readers skip them. */
@Composable
fun Art(id: Int, modifier: Modifier = Modifier, alpha: Float = 1f) = Image(painterResource(id), null, modifier, alpha = alpha)

/** Each level has its own shape as well as its own colour. Low is an "i", never a tick, because low does not mean safe. */
fun levelIcon(l: String): ImageVector = when (l) { "low" -> Icons.Rounded.Info; "caution" -> Icons.Rounded.WarningAmber; else -> Icons.Rounded.Report }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(Modifier.backdrop(),
        topBar = {
            TopAppBar(title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
                navigationIcon = { if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = actions, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent))
        },
        bottomBar = bottom, containerColor = Color.Transparent, contentColor = shield.text,
    ) { pad -> Body(Modifier.padding(pad), content) }
}

/** One column, capped at a readable width on tablets and foldables. */
@Composable
fun Body(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 32.dp), content = content)
    }
}

@Composable fun Heading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(top = 28.dp, bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
@Composable fun Soft(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = shield.soft, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Panel(modifier: Modifier = Modifier, color: Color? = null, border: Color? = null, padding: Dp = 18.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val s = MaterialTheme.shapes.large; val fill = if (color != null) Brush.linearGradient(listOf(color, color)) else Brush.linearGradient(listOf(shield.glassTop, shield.glassBottom))
    Column(modifier.fillMaxWidth().clip(s).background(fill).border(if (border != null) 1.5.dp else 1.dp, border ?: shield.edge, s).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(padding), content = content)
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, busy: Boolean = false, color: Color = shield.electric, onColor: Color = shield.onElectric) {
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 58.dp), enabled && !busy, CircleShape, ButtonDefaults.buttonColors(color, onColor, shield.raised, shield.soft)) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), onColor, 2.5.dp) else if (icon != null) Icon(icon, null, Modifier.size(22.dp))
        if (busy || icon != null) Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    FilledTonalButton(onClick, modifier.heightIn(min = 50.dp), enabled, CircleShape, ButtonDefaults.filledTonalButtonColors(shield.raised, shield.text), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, minLines: Int = 1, singleLine: Boolean = minLines == 1, error: String? = null, mono: Boolean = false, placeholder: String? = null,
          keyboard: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default, visual: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None, trailing: @Composable (() -> Unit)? = null) {
    // Keeps the cursor at the end when a button changes the text, for example after "Paste" or "Add another".
    var tf by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }; var last by remember { mutableStateOf(value) }
    if (value != last) { last = value; if (value != tf.text) tf = TextFieldValue(value, TextRange(value.length)) }
    OutlinedTextField(tf, { tf = it; if (it.text != value) onChange(it.text) }, modifier.fillMaxWidth(), label = { Text(label) }, placeholder = placeholder?.let { { Text(it, color = shield.soft) } }, minLines = minLines, maxLines = if (singleLine) 1 else 14, singleLine = singleLine, isError = error != null,
        supportingText = error?.let { { Text(it, color = shield.critical) } }, shape = MaterialTheme.shapes.medium, keyboardOptions = keyboard, visualTransformation = visual, trailingIcon = trailing,
        textStyle = MaterialTheme.typography.bodyLarge.let { if (mono) it.copy(fontFamily = AtkinsonMono) else it },
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = shield.panel, focusedContainerColor = shield.panel, errorContainerColor = shield.panel, unfocusedBorderColor = shield.line, focusedBorderColor = shield.cyan, focusedLabelColor = shield.cyan, cursorColor = shield.cyan))
}

@Composable
fun Row2(icon: ImageVector, title: String, body: String? = null, tint: Color = shield.cyan, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 56.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); if (body != null) Text(body, color = shield.soft, style = MaterialTheme.typography.bodySmall) }
        if (trailing != null) { Spacer(Modifier.width(10.dp)); trailing() }
    }
}

@Composable
fun Toggle(icon: ImageVector, title: String, body: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = Row2(icon, title, body, onClick = if (enabled) ({ onChange(!on) }) else null) {
    Switch(on, onChange, enabled = enabled, colors = SwitchDefaults.colors(checkedThumbColor = shield.onElectric, checkedTrackColor = shield.electric, uncheckedTrackColor = shield.raised, uncheckedBorderColor = shield.soft, uncheckedThumbColor = shield.soft))
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) = FilterChip(selected, onClick, { Text(text, style = MaterialTheme.typography.labelMedium) }, Modifier.heightIn(min = 44.dp), shape = CircleShape,
    colors = FilterChipDefaults.filterChipColors(containerColor = shield.panel, labelColor = shield.text, selectedContainerColor = shield.electric, selectedLabelColor = shield.onElectric), border = FilterChipDefaults.filterChipBorder(true, selected, borderColor = shield.line, selectedBorderColor = shield.electric))

@Composable
fun Empty(icon: ImageVector, title: String, body: String, art: Int? = null, action: @Composable (() -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = if (art != null) Alignment.CenterHorizontally else Alignment.Start) {
    if (art != null) Art(art, Modifier.height(190.dp)) else Icon(icon, null, Modifier.size(34.dp), shield.cyan); Spacer(Modifier.height(if (art != null) 18.dp else 10.dp))
    Text(title, style = MaterialTheme.typography.titleMedium); Soft(body, Modifier.padding(top = 4.dp)); if (action != null) { Spacer(Modifier.height(14.dp)); action() }
}

@Composable
fun Notice(text: String, color: Color = shield.caution, icon: ImageVector? = null, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color.copy(alpha = .13f)).padding(14.dp)) {
    if (icon != null) { Icon(icon, null, Modifier.size(20.dp), color); Spacer(Modifier.width(10.dp)) }
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable fun LevelDot(level: String, size: Dp = 12.dp) = Box(Modifier.size(size).clip(CircleShape).background(shield.level(level)))

/**
 * The score, taken apart. The filled length is the score out of 100; each segment is what one signal added.
 * Ticks mark where the risk level changes.
 */
@Composable
fun ScoreBar(score: Int, parts: List<Pair<String, Double>>, th: Thresholds, description: String, animate: Boolean = true) {
    val c = shield; val tints = segmentTints()
    val grow = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val r = CornerRadius(13.dp.toPx()); val h = 26.dp.toPx()
            drawRoundRect(c.raised, size = Size(size.width, h), cornerRadius = r)
            val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, maxOf(size.width * score / 100f, 6.dp.toPx()) * grow.value, h, r)) }
            clipPath(clip) {
                var x = 0f; val total = parts.sumOf { it.second }.coerceAtLeast(.01)
                if (parts.all { it.second <= 0 }) drawRect(c.soft, size = Size(size.width * score / 100f, h))   // a low score that no single part raised
                parts.forEachIndexed { i, (_, v) -> val w = (size.width * score / 100f * (v / total)).toFloat(); drawRect(tints[i % tints.size], Offset(x, 0f), Size(w, h)); if (i > 0 && w > 0 && x > 0) drawRect(c.panel, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), h)); x += w }
            }
            // iOS-glass gloss: a soft highlight across the top of the bar.
            drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (c.isDark) .20f else .32f), Color.White.copy(alpha = 0f)), endY = h * .62f), size = Size(size.width, h), cornerRadius = r)
            for (t in listOf(th.caution, th.high, th.critical)) { val x = size.width * t / 100f; drawLine(c.soft, Offset(x, h + 2.dp.toPx()), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round) }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            for (t in listOf(th.caution, th.high, th.critical)) Text("$t", Modifier.offset(x = maxWidth * (t / 100f) - 9.dp), color = c.soft, style = MaterialTheme.typography.labelSmall)
        }
    }
}
@Composable fun segmentTints() = listOf(Color(0xFF3E82FF), if (shield.isDark) Color(0xFF4FDCF5) else Color(0xFF0A93B5), if (shield.isDark) Color(0xFFA98BFF) else Color(0xFF6A4FD0), if (shield.isDark) Color(0xFFF7B0D6) else Color(0xFFA8326F))

/** The user's own message in a bubble, with the phrases that raised the score marked in place. */
@Composable
fun Evidence(text: String, marks: List<Highlight>, color: Color, mono: Boolean = false, maxChars: Int = 1500) {
    val shown = if (text.length > maxChars) text.take(maxChars) + "…" else text
    val fg = shield.text
    val styled: AnnotatedString = remember(shown, marks, color) {
        buildAnnotatedString {
            append(shown)
            merge(marks.filter { it.start < shown.length }).forEach { (a, b) -> addStyle(SpanStyle(background = color.copy(alpha = .30f), fontWeight = FontWeight.Bold, color = fg), a, minOf(b, shown.length)) }
        }
    }
    Column {
        SelectionContainer { Text(styled, Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)).background(shield.raised).padding(16.dp), style = MaterialTheme.typography.bodyLarge.let { if (mono) it.copy(fontFamily = AtkinsonMono) else it }) }
    }
}
fun merge(marks: List<Highlight>): List<Pair<Int, Int>> {
    val out = mutableListOf<Pair<Int, Int>>()
    for (m in marks.sortedBy { it.start }) { val l = out.lastOrNull(); if (l != null && m.start <= l.second) out[out.lastIndex] = l.first to maxOf(l.second, m.end) else out += m.start to m.end }
    return out
}

/** Counts across the four risk levels as one strip. */
@Composable
fun LevelStrip(counts: Map<String, Int>, names: Map<String, String>) {
    val order = listOf("low", "caution", "high", "critical"); val total = counts.values.sum(); val c = shield
    Column {
        Row(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(6.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) { order.forEach { l -> val n = counts[l] ?: 0; if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(c.level(l))) } }
        Spacer(Modifier.height(12.dp))
        order.forEach { l -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) { LevelDot(l); Text(names[l].orEmpty(), Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium); Text("${counts[l] ?: 0}", style = MaterialTheme.typography.titleSmall) } }
        if (total == 0) Spacer(Modifier.height(0.dp))
    }
}

@Composable
fun BarList(items: List<Pair<String, Int>>, color: Color) {
    val max = items.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (n, v) -> Column(Modifier.semantics(true) {}) { Row { Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("$v", style = MaterialTheme.typography.titleSmall) }
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(shield.raised)) { Box(Modifier.fillMaxWidth(v / max.toFloat()).fillMaxHeight().clip(CircleShape).background(color)) } } }
    }
}

/** The logo: a shield with a padlock. */
@Composable fun ShieldMark(size: Dp) = Image(painterResource(R.drawable.ic_logo), null, Modifier.size(size))

@Composable
fun Confirm(title: String, body: String, yes: String, onYes: () -> Unit, onNo: () -> Unit, danger: Boolean = true) = AlertDialog(onNo, { TextButton({ onYes(); onNo() }) { Text(yes, color = if (danger) shield.critical else shield.cyan, style = MaterialTheme.typography.labelLarge) } }, dismissButton = { TextButton(onNo) { Text(stringResource(R.string.cancel), color = shield.text, style = MaterialTheme.typography.labelLarge) } },
    title = { Text(title, style = MaterialTheme.typography.titleLarge) }, text = { Text(body, style = MaterialTheme.typography.bodyMedium) }, containerColor = shield.panel)

/** "Just now" for the first minute, then the phone's own wording. */
@Composable
fun ago(t: Long): String = if (System.currentTimeMillis() - t < 60_000) stringResource(R.string.just_now) else android.text.format.DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()

/** iOS-style frosted-glass tab bar: a floating translucent pill with a bright top edge and a filled pill under the active tab. */
@Composable
fun GlassBottomBar(items: List<Triple<String, Int, ImageVector>>, current: String?, onSelect: (String) -> Unit) {
    val c = shield
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(c.panel.copy(alpha = .95f), c.raised.copy(alpha = .9f))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (c.isDark) .16f else .5f), Color.White.copy(alpha = 0f))), RoundedCornerShape(26.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            items.forEach { (r, label, icon) ->
                val on = current == r; val text = stringResource(label)
                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.large).clickable(role = Role.Tab) { if (!on) onSelect(r) }.testTag("tab_$r").padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.clip(CircleShape).background(if (on) c.electric else Color.Transparent).padding(horizontal = 18.dp, vertical = 5.dp), Alignment.Center) { Icon(icon, text, Modifier.size(24.dp), tint = if (on) c.onElectric else c.soft) }
                    Spacer(Modifier.height(3.dp)); Text(text, color = if (on) c.text else c.soft, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** A moving sheen used for skeleton placeholders while content loads. */
@Composable
fun shimmerBrush(): Brush {
    val c = shield; val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(0f, 620f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "x")
    return Brush.linearGradient(listOf(c.raised, c.line, c.raised), start = Offset(x - 320f, 0f), end = Offset(x, 0f))
}
@Composable fun Skeleton(modifier: Modifier) = Box(modifier.clip(MaterialTheme.shapes.small).background(shimmerBrush()))

/** Placeholder shaped like a result, shown while a check runs (it feels quicker, and never looks like a finished verdict). */
@Composable
fun SkeletonResult() = Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Skeleton(Modifier.fillMaxWidth(.55f).height(36.dp)); Skeleton(Modifier.fillMaxWidth(.35f).height(20.dp)); Spacer(Modifier.height(2.dp))
    Skeleton(Modifier.fillMaxWidth().height(26.dp)); repeat(3) { Skeleton(Modifier.fillMaxWidth(if (it == 2) .8f else 1f).height(15.dp)) }
    Spacer(Modifier.height(2.dp)); Skeleton(Modifier.fillMaxWidth().height(96.dp))
}

/** A circle that draws itself and then ticks: shown when something the user did has succeeded. */
@Composable
fun SuccessCheck(size: Dp = 24.dp, color: Color = shield.cyan) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(540, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension; val st = Stroke(width = s * .1f, cap = StrokeCap.Round)
        val ring = (p.value / .6f).coerceIn(0f, 1f); val tick = ((p.value - .5f) / .5f).coerceIn(0f, 1f)
        drawArc(color, -90f, 360f * ring, false, style = st, topLeft = Offset(st.width / 2, st.width / 2), size = Size(s - st.width, s - st.width))
        val path = Path().apply { moveTo(s * .28f, s * .52f); lineTo(s * .43f, s * .67f); lineTo(s * .74f, s * .35f) }
        val m = PathMeasure().apply { setPath(path, false) }; val seg = Path(); m.getSegment(0f, m.length * tick, seg, true); drawPath(seg, color, style = st)
    }
}
