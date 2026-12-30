package com.scamshield.ai.ui.screens

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.OwnerNotice
import com.scamshield.ai.guard.PhoneCheck
import com.scamshield.ai.guard.PhoneState
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

val toolIcons = listOf(Icons.Rounded.Sms, Icons.Rounded.Link, Icons.Rounded.QrCodeScanner, Icons.Rounded.Phone)

data class HomeState(val recent: List<Scan> = emptyList(), val levels: Map<String, Int> = emptyMap(), val settings: Settings = Settings(), val phone: PhoneState? = null, val notice: OwnerNotice? = null, val online: Boolean = true)

@HiltViewModel
class HomeViewModel @Inject constructor(scans: ScanRepository, store: SettingsStore, phone: PhoneCheck, private val news: News, online: Online, val engine: Analyzer) : ViewModel() {
    val state = combine(combine(scans.history(3), scans.levels, store.settings, phone.state, news.now) { r, l, s, p, n -> HomeState(r, l, s, p, n) }, online.now) { h, o -> h.copy(online = o) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeState())
    fun close(n: OwnerNotice) = viewModelScope.launch { news.close(n) }
}

@Composable
fun HomeScreen(vm: HomeViewModel = hiltViewModel(), quick: ScanViewModel = hiltViewModel(), onScan: (String) -> Unit, onQr: () -> Unit, onResults: (List<String>) -> Unit, onHelp: () -> Unit, onHistory: () -> Unit, onProtection: () -> Unit, onAccount: () -> Unit, onPractice: () -> Unit, onGuide: () -> Unit, onOffline: () -> Unit, onServer: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); val q by quick.state.collectAsStateWithLifecycle()
    LaunchedEffect(q.done) { q.done?.let { quick.opened(); quick.text(""); onResults(it) } }
    Body(Modifier.backdrop().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) { ShieldMark(32.dp); Brand(Modifier.weight(1f).padding(start = 10.dp, end = 10.dp)); AccountButton(onClick = onAccount) }
        s.notice?.let { FromUs(it) { vm.close(it) } }
        if (!s.online) NoInternet(s.settings.usesServer, onOffline) { quick.useThisPhone() }
        StrongOnItsWay(onOffline)
        QuickCheck(q, quick, onServer, samples = s.recent.isEmpty())
        Spacer(Modifier.height(12.dp))
        val tools = listOf(R.string.t_message to { onScan("message") }, R.string.t_url to { onScan("url") }, R.string.t_qr to onQr, R.string.t_phone to { onScan("phone") })
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { tools.forEachIndexed { k, (l, go) -> Tool(toolIcons[k], stringResource(l), Modifier.weight(1f).testTag("tool_$k"), go) } }
        Spacer(Modifier.height(14.dp)); Protection(s, onProtection)
        Spacer(Modifier.height(12.dp))
        Panel(color = shield.critical.copy(alpha = .12f), border = shield.critical.copy(alpha = .6f), padding = 14.dp, onClick = onHelp, modifier = Modifier.testTag("help")) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Sos, null, Modifier.size(28.dp), shield.critical); Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(stringResource(R.string.lost_money), style = MaterialTheme.typography.titleMedium); Soft(stringResource(R.string.lost_money_body)) } } }

        if (s.settings.week == Settings.thisWeek() && s.settings.weekChecked > 0) { Spacer(Modifier.height(12.dp)); Panel(padding = 14.dp, modifier = Modifier.testTag("week")) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Insights, null, Modifier.size(28.dp), shield.cyan); Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(stringResource(R.string.week), style = MaterialTheme.typography.titleMedium); Soft(stringResource(if (s.settings.weekRisky > 0) R.string.week_risky else R.string.week_calm, s.settings.weekChecked, s.settings.weekRisky)) } } } }
        if (s.recent.isNotEmpty()) {
            Heading(stringResource(R.string.recent))
            Panel(padding = 8.dp) { s.recent.forEach { ScanRow(it, vm.engine) { onResults(listOf(it.id)) } } }; TextButton(onHistory) { Text(stringResource(R.string.see_all), color = shield.cyan, style = MaterialTheme.typography.labelLarge) }
        }
        Spacer(Modifier.height(12.dp))
        Panel(padding = 14.dp, onClick = onPractice, modifier = Modifier.testTag("practice")) { Row(verticalAlignment = Alignment.CenterVertically) { Art(R.drawable.art_robot, Modifier.size(64.dp)); Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(stringResource(R.string.pr_title), style = MaterialTheme.typography.titleMedium); Soft(stringResource(R.string.pr_card)) }; Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) } }
        Spacer(Modifier.height(12.dp))
        Panel(padding = 14.dp, onClick = onGuide, modifier = Modifier.testTag("guide")) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.MenuBook, null, Modifier.size(28.dp), shield.cyan); Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(stringResource(R.string.guide_title), style = MaterialTheme.typography.titleMedium); Soft(stringResource(R.string.guide_card)) }; Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) } }
        Heading(stringResource(R.string.habits))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Row2(Icons.Rounded.Password, stringResource(R.string.habit1), stringResource(R.string.habit1b)); Row2(Icons.Rounded.PhoneCallback, stringResource(R.string.habit2), stringResource(R.string.habit2b)); Row2(Icons.Rounded.VerifiedUser, stringResource(R.string.habit3), stringResource(R.string.habit3b)) }
    }
}

/** Shown only while there is no connection. Someone who chose the server is offered this phone, never moved to it. */
@Composable
private fun NoInternet(server: Boolean, onMore: () -> Unit, onPhone: () -> Unit) = Panel(Modifier.padding(bottom = 14.dp).testTag("no_internet"), border = shield.caution, padding = 14.dp, onClick = onMore) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.CloudOff, null, Modifier.size(28.dp), shield.caution)
        Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(stringResource(R.string.off_none), style = MaterialTheme.typography.titleMedium); Soft(stringResource(if (server) R.string.off_banner_server else R.string.off_banner)) }
        Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft)
    }
    if (server) { Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.switch_local), onPhone, Modifier.fillMaxWidth().testTag("no_internet_phone"), Icons.Rounded.PhoneAndroid) }
}

/** A notice from the owner. Plain words only: an address in it cannot be tapped. */
@Composable
private fun FromUs(n: OwnerNotice, onClose: () -> Unit) = Panel(Modifier.padding(bottom = 14.dp).testTag("notice"), border = shield.cyan, padding = 14.dp) { Row(verticalAlignment = Alignment.Top) {
    Icon(Icons.Rounded.Campaign, null, Modifier.size(28.dp), shield.cyan)
    Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(stringResource(R.string.from_us), style = MaterialTheme.typography.titleMedium); Text(if (lang == "ms") n.ms else n.en, style = MaterialTheme.typography.bodyMedium) }
    IconButton(onClose, Modifier.testTag("notice_close")) { Icon(Icons.Rounded.Close, stringResource(R.string.from_us_close), tint = shield.soft) }
} }

/** The main job of the app, one paste away: any message, link or number goes in the same box. */
@Composable
private fun QuickCheck(q: ScanState, vm: ScanViewModel, onServer: () -> Unit, samples: Boolean) {
    val clip = LocalClipboardManager.current; val focus = LocalFocusManager.current; val shape = MaterialTheme.shapes.extraLarge; val white = Color(0xFFF4F7FF); val pale = Color(0xFFC6D3F8)
    Box(Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(shield.heroTop, shield.heroBottom))).border(1.dp, Color(0xFF3C62C4), shape)) {
        Image(painterResource(R.drawable.art_city), null, Modifier.matchParentSize(), Alignment.BottomCenter, ContentScale.FillWidth, .42f)
        Art(R.drawable.art_hero, Modifier.align(Alignment.TopEnd).width(196.dp).offset(x = 34.dp, y = (-6).dp))
        Column(Modifier.padding(18.dp)) {
            Box(Modifier.fillMaxWidth(.60f).heightIn(min = 124.dp), Alignment.CenterStart) { Text(stringResource(R.string.hero_title), color = white, style = MaterialTheme.typography.headlineMedium) }; Spacer(Modifier.height(8.dp))
            TextField(q.text, vm::text, Modifier.fillMaxWidth().border(1.5.dp, Color(0xFF4A76DE), MaterialTheme.shapes.medium).testTag("quick_input"), placeholder = { Text(stringResource(R.string.quick_hint), color = pale) }, minLines = 2, maxLines = 5, shape = MaterialTheme.shapes.medium, textStyle = MaterialTheme.typography.bodyLarge,
                colors = TextFieldDefaults.colors(focusedContainerColor = Color(0xFF071647), unfocusedContainerColor = Color(0xFF071647), focusedTextColor = white, unfocusedTextColor = white, cursorColor = Color(0xFF69BDFF), focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                trailingIcon = { IconButton({ if (q.text.isEmpty()) clip.getText()?.text?.let(vm::text) else vm.text("") }) { Icon(if (q.text.isEmpty()) Icons.Rounded.ContentPaste else Icons.Rounded.Close, stringResource(if (q.text.isEmpty()) R.string.paste else R.string.clear), tint = Color(0xFF69BDFF)) } })
            q.error?.let { Text(stringResource(it), Modifier.padding(top = 10.dp).testTag("quick_error"), color = Color(0xFFFFC4CB), style = MaterialTheme.typography.titleSmall) }
            if (q.failed) TextButton({ vm.switchToLocal(ScanType.MESSAGE) }) { Text(stringResource(R.string.switch_local), color = white, style = MaterialTheme.typography.labelLarge) }
            if (q.failed) TextButton(onServer) { Text(stringResource(R.string.change_where), color = white, style = MaterialTheme.typography.labelLarge) }
            Spacer(Modifier.height(12.dp))
            BigButton(stringResource(if (q.busy) R.string.checking else R.string.check), { focus.clearFocus(); vm.run(ScanType.MESSAGE) }, Modifier.testTag("scan_now"), Icons.Rounded.Search, busy = q.busy, color = Color(0xFF0B5FFF), onColor = Color.White)
            Text(stringResource(if (q.server) R.string.goes_server else R.string.stays_here), Modifier.padding(top = 10.dp), color = pale, style = MaterialTheme.typography.bodySmall)
            if (samples) Samples(q.busy) { focus.clearFocus(); vm.text(it); vm.run(ScanType.MESSAGE) }
        }
    }
}

/** For someone with nothing to check yet. Gone once there is a scan in the history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Samples(busy: Boolean, onPick: (String) -> Unit) = Column(Modifier.padding(top = 8.dp)) {
    Text(stringResource(R.string.or_try), color = Color(0xFFC6D3F8), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf(R.string.try_bank to R.string.try_bank_text, R.string.try_family to R.string.try_family_text, R.string.try_plain to R.string.try_plain_text).forEachIndexed { i, (l, t) -> val text = stringResource(t)
        TextButton({ onPick(text) }, Modifier.testTag("sample_$i"), !busy, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) { Text(stringResource(l), color = Color(0xFF7CCBFF), style = MaterialTheme.typography.labelMedium) } } }
}

/** States only what is true right now. */
@Composable
private fun Protection(s: HomeState, onClick: () -> Unit) {
    val on = s.settings.guarding; val n = s.phone?.problems?.size
    val tint = if (!on) shield.caution else if ((n ?: 0) > 0) shield.caution else shield.cyan
    Panel(padding = 14.dp, onClick = onClick, modifier = Modifier.testTag("protection_card")) { Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (on) Icons.Rounded.Shield else Icons.Rounded.GppMaybe, null, Modifier.size(28.dp), tint)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(stringResource(if (on) R.string.guard_on else R.string.guard_off), style = MaterialTheme.typography.titleMedium)
            Soft(if (!on) stringResource(R.string.guard_off_b) else if (n == null) stringResource(R.string.guard_looking) else if (n == 0) stringResource(R.string.guard_note_ok) else androidx.compose.ui.res.pluralStringResource(R.plurals.guard_note_look, n, n))
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft)
    } }
}

@Composable
private fun Tool(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) = Column(modifier.clip(MaterialTheme.shapes.large).background(Brush.linearGradient(listOf(shield.glassTop, shield.glassBottom))).border(1.dp, shield.edge, MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick).heightIn(min = 84.dp).padding(horizontal = 4.dp, vertical = 14.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Icon(icon, null, Modifier.size(28.dp), shield.cyan); Spacer(Modifier.height(8.dp)); Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The words for a result: its level, or what the app says in place of a score. */
fun Scan.outcome(e: Analyzer): com.scamshield.engine.LocalText? = analysis.verdict?.let { e.d.verdicts[it]?.title } ?: e.d.levels[analysis.level]

@Composable
fun ScanRow(s: Scan, engine: Analyzer, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(10.dp).testTag("scan_row"), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(46.dp).clip(MaterialTheme.shapes.small).background(shield.level(s.analysis.level).copy(alpha = .18f)), Alignment.Center) { if (s.analysis.verdict != null) Icon(Icons.Rounded.QuestionMark, null, Modifier.size(22.dp), shield.cyan) else Text("${s.analysis.score}", color = shield.level(s.analysis.level), style = MaterialTheme.typography.titleMedium) }
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Text(s.content.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        Text("${s.outcome(engine)?.show()}, ${ago(s.createdAt)}", color = shield.soft, style = MaterialTheme.typography.bodySmall)
    }
}
