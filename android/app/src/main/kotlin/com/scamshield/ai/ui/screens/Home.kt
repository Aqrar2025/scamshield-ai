package com.scamshield.ai.ui.screens

import android.text.format.DateUtils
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
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import java.time.LocalTime
import javax.inject.Inject

val toolIcons = listOf(Icons.Rounded.Sms, Icons.Rounded.Link, Icons.Rounded.QrCodeScanner, Icons.Rounded.Phone)

data class HomeState(val recent: List<Scan> = emptyList(), val levels: Map<String, Int> = emptyMap(), val alerts: Int = 0, val lastFetch: Long? = null, val settings: Settings = Settings(), val name: String = "")

@HiltViewModel
class HomeViewModel @Inject constructor(scans: ScanRepository, intel: IntelRepository, store: SettingsStore, val engine: Analyzer) : ViewModel() {
    val state = combine(scans.history(3), scans.levels, combine(intel.count, intel.lastFetch) { n, t -> n to t }, store.settings, store.session) { r, l, (c, f), s, u -> HomeState(r, l, c, f, s, u?.name.orEmpty()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeState())
}

@Composable
fun HomeScreen(vm: HomeViewModel = hiltViewModel(), onScan: (String) -> Unit, onQr: () -> Unit, onResult: (String) -> Unit, onHelp: () -> Unit, onHistory: () -> Unit, onSettings: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    Body(Modifier.background(shield.ink).statusBarsPadding()) {
        val hello = stringResource(when (LocalTime.now().hour) { in 5..11 -> R.string.morning; in 12..18 -> R.string.afternoon; else -> R.string.evening })
        Text(if (s.name.isBlank()) hello else "$hello, ${s.name}", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium)
        Status(s, onSettings)
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(Brush.verticalGradient(listOf(shield.heroTop, shield.heroBottom))).padding(24.dp)) {
            Text(stringResource(R.string.hero_title), color = Color.White, style = MaterialTheme.typography.headlineLarge); Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.hero_body), color = Color(0xFFDCE7FF), style = MaterialTheme.typography.bodyLarge); Spacer(Modifier.height(20.dp))
            BigButton(stringResource(R.string.scan_now), { onScan("message") }, Modifier.testTag("scan_now"), Icons.Rounded.Search, color = Color.White, onColor = Color(0xFF0B2B86))
        }
        Spacer(Modifier.height(14.dp))
        val tools = listOf(R.string.tool_message to { onScan("message") }, R.string.tool_url to { onScan("url") }, R.string.tool_qr to onQr, R.string.tool_phone to { onScan("phone") })
        for (r in 0..1) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { for (i in 0..1) { val k = r * 2 + i; Tool(toolIcons[k], stringResource(tools[k].first), Modifier.weight(1f).testTag("tool_$k"), tools[k].second) } }; if (r == 0) Spacer(Modifier.height(12.dp)) }
        Spacer(Modifier.height(14.dp))
        Panel(color = shield.critical.copy(alpha = .12f), border = shield.critical.copy(alpha = .6f), padding = 14.dp, onClick = onHelp, modifier = Modifier.testTag("help")) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Sos, null, Modifier.size(28.dp), shield.critical); Column(Modifier.padding(start = 14.dp)) { Text(stringResource(R.string.lost_money), style = MaterialTheme.typography.titleMedium); Soft(stringResource(R.string.lost_money_body)) } } }

        Heading(stringResource(R.string.recent))
        if (s.recent.isEmpty()) Panel { Soft(stringResource(if (s.settings.autoSave) R.string.recent_empty_auto else R.string.recent_empty)) }
        else { Panel(padding = 8.dp) { s.recent.forEach { ScanRow(it, vm.engine) { onResult(it.id) } } }; TextButton(onHistory) { Text(stringResource(R.string.see_all), color = shield.cyan, style = MaterialTheme.typography.labelLarge) } }
        if (s.levels.isNotEmpty()) { Heading(stringResource(R.string.overview)); Panel { LevelStrip(s.levels, vm.engine.d.levels.mapValues { it.value.show() }); Spacer(Modifier.height(8.dp)); Text(stringResource(R.string.overview_note), color = shield.soft, style = MaterialTheme.typography.bodySmall) } }
        Heading(stringResource(R.string.habits))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Row2(Icons.Rounded.Password, stringResource(R.string.habit1), stringResource(R.string.habit1b)); Row2(Icons.Rounded.PhoneCallback, stringResource(R.string.habit2), stringResource(R.string.habit2b)); Row2(Icons.Rounded.Android, stringResource(R.string.habit3), stringResource(R.string.habit3b)) }
    }
}

/** States only what is true right now: where scans run and how fresh the official list is. */
@Composable
private fun Status(s: HomeState, onSettings: () -> Unit) {
    val where = stringResource(when (s.settings.mode) { ScanMode.DEVICE -> R.string.status_device; ScanMode.EDGE -> R.string.status_edge; ScanMode.CLOUD -> R.string.status_cloud })
    val list = s.lastFetch?.let { stringResource(R.string.status_list, s.alerts, DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()) } ?: stringResource(R.string.status_nolist)
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onSettings).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.VerifiedUser, null, Modifier.size(20.dp), shield.cyan); Text("$where $list", Modifier.padding(start = 10.dp), color = shield.soft, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun Tool(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) = Column(modifier.clip(MaterialTheme.shapes.large).background(shield.panel).clickable(role = Role.Button, onClick = onClick).heightIn(min = 104.dp).padding(16.dp), Arrangement.SpaceBetween) {
    Icon(icon, null, Modifier.size(30.dp), shield.cyan); Spacer(Modifier.height(12.dp)); Text(label, style = MaterialTheme.typography.titleSmall)
}

@Composable
fun ScanRow(s: Scan, engine: Analyzer, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(10.dp).testTag("scan_row"), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(46.dp).clip(MaterialTheme.shapes.small).background(shield.level(s.analysis.level).copy(alpha = .18f)), Alignment.Center) { Text("${s.analysis.score}", color = shield.level(s.analysis.level), style = MaterialTheme.typography.titleMedium) }
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Text(s.content.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        Text("${engine.d.levels[s.analysis.level]?.show()}, ${DateUtils.getRelativeTimeSpanString(s.createdAt)}", color = shield.soft, style = MaterialTheme.typography.bodySmall)
    }
}
