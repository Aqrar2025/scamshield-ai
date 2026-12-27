package com.scamshield.ai.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.SystemStatus
import com.scamshield.ai.guard.Alerts
import com.scamshield.ai.guard.Guard
import com.scamshield.ai.guard.UpdatePush
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.ai.work.WorkScheduler
import com.scamshield.engine.Analyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

data class SettingsState(val s: Settings = Settings(), val reports: List<ReportEntity> = emptyList())
data class TestState(val busy: Boolean = false, val ok: SystemStatus? = null, val error: Int? = null)

@HiltViewModel
class SettingsViewModel @Inject constructor(private val store: SettingsStore, private val scans: ScanRepository, private val reports: ReportRepository, private val intel: IntelRepository, private val work: WorkScheduler, private val guard: Guard, private val alerts: Alerts, private val push: UpdatePush, val engine: Analyzer) : ViewModel() {
    val state = combine(store.settings, reports.all) { a, b -> SettingsState(a, b) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsState())
    private val _t = MutableStateFlow(TestState()); val test = _t.asStateFlow()
    fun set(f: (Settings) -> Settings) = viewModelScope.launch { store.update(f) }
    fun alertSync(on: Boolean) = viewModelScope.launch { store.update { it.copy(alertSync = on) }; work.setAlertSync(on) }
    fun updateNotices(on: Boolean) = viewModelScope.launch { store.update { it.copy(updateNotices = on) }; push.restore() }
    fun deleteScans() = viewModelScope.launch { scans.deleteAll(); alerts.deleteAll() }
    fun forgetReports(done: (Boolean) -> Unit) = viewModelScope.launch { done(reports.forget()) }
    fun deleteEverything() = viewModelScope.launch { work.setAlertSync(false); guard.set(false); if (!reports.forget()) reports.deleteAll(); scans.deleteAll(); alerts.deleteAll(); store.clear(); push.restore() }
    fun test(raw: String) = viewModelScope.launch {
        val url = intel.normalise(raw); if (url == null) { _t.value = TestState(error = R.string.err_address); return@launch }
        _t.value = TestState(true)
        _t.value = try { TestState(ok = intel.status(url)) } catch (_: IOException) { TestState(error = R.string.err_unreachable) } catch (_: HttpException) { TestState(error = R.string.err_not_shield) } catch (_: SerializationException) { TestState(error = R.string.err_not_shield) }
    }
    fun saveServer(mode: ScanMode, address: String, consent: Boolean) = set { it.copy(mode = mode, serverUrl = intel.normalise(address).orEmpty(), uploadConsent = consent && mode == ScanMode.SERVER) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel(), onServer: () -> Unit, onLegal: (String) -> Unit, onReports: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle(); val s = st.s; val act = LocalActivity.current as? AppCompatActivity; val ctx = LocalContext.current
    var dialog by remember { mutableStateOf<String?>(null) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> vm.set { it.copy(notifications = ok) } }
    Body(Modifier.background(shield.ink).statusBarsPadding()) {
        Text(stringResource(R.string.tab_settings), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium)
        Heading(stringResource(R.string.scanning)); Panel(padding = 14.dp) {
            Row2(Icons.Rounded.Dns, stringResource(R.string.where), stringResource(if (s.usesServer) R.string.m_server else R.string.m_device), onClick = onServer) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
            Toggle(Icons.Rounded.Update, stringResource(R.string.auto_list), stringResource(R.string.auto_list_b), s.alertSync) { vm.alertSync(it) }
            Toggle(Icons.Rounded.SystemUpdate, stringResource(R.string.upd_notices), stringResource(R.string.upd_notices_b), s.updateNotices) { vm.updateNotices(it) }
            Toggle(Icons.Rounded.Notifications, stringResource(R.string.notifs), stringResource(R.string.notifs_b), s.notifications, s.alertSync) { on -> if (on && Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.set { it.copy(notifications = on) } }
        }
        Heading(stringResource(R.string.language)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("en" to "English", "ms" to "Bahasa Melayu").forEach { (k, l) -> Chip(l, lang == k) { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(k)) } } }
        Heading(stringResource(R.string.theme)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(ThemeMode.DARK to R.string.dark, ThemeMode.LIGHT to R.string.light, ThemeMode.SYSTEM to R.string.system).forEach { (k, l) -> Chip(stringResource(l), s.theme == k) { vm.set { it.copy(theme = k) } } } }
        Heading(stringResource(R.string.privacy)); Panel(padding = 14.dp) {
            Toggle(Icons.Rounded.BookmarkAdd, stringResource(R.string.auto_save), stringResource(R.string.auto_save_b), s.autoSave) { on -> vm.set { it.copy(autoSave = on) } }
            Toggle(Icons.Rounded.Fingerprint, stringResource(R.string.app_lock), stringResource(if (canLock(ctx)) R.string.app_lock_b else R.string.app_lock_none), s.appLock, canLock(ctx)) { on -> if (act != null) prompt(act) { vm.set { it.copy(appLock = on) } } }
            Row2(Icons.Rounded.Campaign, stringResource(R.string.my_reports), stringResource(R.string.my_reports_n, st.reports.size), onClick = onReports) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
            Row2(Icons.Rounded.DeleteOutline, stringResource(R.string.del_scans), stringResource(R.string.del_scans_b), shield.critical, { dialog = "scans" }); Row2(Icons.Rounded.DeleteForever, stringResource(R.string.del_every), stringResource(R.string.del_every_b), shield.critical, { dialog = "all" })
        }
        Heading(stringResource(R.string.about)); Panel(padding = 14.dp) { listOf(Triple(Icons.Rounded.Info, R.string.about_app, "about"), Triple(Icons.Rounded.Gavel, R.string.terms, "terms"), Triple(Icons.Rounded.PrivacyTip, R.string.policy, "privacy")).forEach { (i, l, r) -> Row2(i, stringResource(l), onClick = { onLegal(r) }) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) } } }
    }
    when (dialog) {
        "scans" -> Confirm(stringResource(R.string.wipe_title), stringResource(R.string.wipe_body), stringResource(R.string.delete_all), { vm.deleteScans() }, { dialog = null })
        "all" -> Confirm(stringResource(R.string.every_title), stringResource(R.string.every_body), stringResource(R.string.delete_all), { vm.deleteEverything() }, { dialog = null })
    }
}

/** Two places, one choice. */
@Composable
fun ServerScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle(); val t by vm.test.collectAsStateWithLifecycle(); val s = st.s
    var mode by remember(s.mode) { mutableStateOf(s.mode) }; var address by remember(s.serverUrl) { mutableStateOf(s.serverUrl) }; var consent by remember(s.uploadConsent) { mutableStateOf(s.uploadConsent) }; var saved by remember { mutableStateOf(false) }
    Page(stringResource(R.string.where), onBack) {
        Soft(stringResource(R.string.where_intro)); Spacer(Modifier.height(14.dp))
        listOf(Triple(ScanMode.DEVICE, R.string.m_device, R.string.m_device_b), Triple(ScanMode.SERVER, R.string.m_server, R.string.m_server_b)).forEach { (m, a, b) ->
            Panel(Modifier.padding(bottom = 10.dp).selectable(mode == m, role = Role.RadioButton) { mode = m; saved = false }.testTag("mode_$m"), border = if (mode == m) shield.cyan else null, padding = 14.dp) { Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(mode == m, null, colors = RadioButtonDefaults.colors(shield.cyan, shield.soft)); Column(Modifier.padding(start = 12.dp)) { Text(stringResource(a), style = MaterialTheme.typography.titleSmall); Text(stringResource(b), color = shield.soft, style = MaterialTheme.typography.bodySmall) } } } }
        if (mode == ScanMode.SERVER) {
            Field(address, { address = it; saved = false }, stringResource(R.string.server_addr), Modifier.testTag("server_url"), mono = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri), placeholder = "https://api.example.my"); Spacer(Modifier.height(10.dp))
            if (address.isNotBlank()) { QuietButton(stringResource(if (t.busy) R.string.testing else R.string.test_conn), { vm.test(address) }, Modifier.fillMaxWidth().testTag("test_server"), Icons.Rounded.NetworkCheck, !t.busy); Spacer(Modifier.height(10.dp)) }
            t.error?.let { Notice(stringResource(it), shield.critical, Icons.Rounded.CloudOff) }
            t.ok?.let { o -> Panel(border = shield.cyan, modifier = Modifier.testTag("server_ok")) {
                Text(stringResource(R.string.conn_ok), style = MaterialTheme.typography.titleSmall); Soft(stringResource(R.string.conn_model, o.modelVersion, o.engineVersion))
                Soft(stringResource(when (o.scamai) { "active" -> R.string.conn_sa_on; "not_set_up" -> R.string.conn_sa_off; else -> R.string.conn_sa_paused }))
                o.adapters.filter { it.access == "open_data" }.forEach { a -> Text("${a.name}: ${a.records}", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall) } } }
            Spacer(Modifier.height(8.dp)); Row(Modifier.fillMaxWidth().selectable(consent, role = Role.Checkbox) { consent = !consent; saved = false }.padding(vertical = 10.dp).testTag("consent")) { Checkbox(consent, null, colors = CheckboxDefaults.colors(shield.electric, shield.soft)); Text(stringResource(R.string.consent), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium) }
        }
        Spacer(Modifier.height(14.dp)); val ready = mode == ScanMode.DEVICE || (address.isNotBlank() && consent); if (!ready) Soft(stringResource(R.string.need_both), Modifier.padding(bottom = 10.dp))
        BigButton(stringResource(if (saved) R.string.saved else R.string.save_settings), { vm.saveServer(mode, address, consent); saved = true }, Modifier.testTag("save_server"), enabled = ready)
    }
}

@Composable
fun ReportsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle(); var ask by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }
    Page(stringResource(R.string.my_reports), onBack) {
        if (st.reports.isEmpty()) { Empty(Icons.Rounded.Campaign, stringResource(R.string.rep_empty), stringResource(R.string.rep_empty_b)); return@Page }
        st.reports.forEach { r -> Row2(Icons.Rounded.Campaign, vm.engine.d.categories[r.category]?.show() ?: r.category, ago(r.createdAt) + "\n" + stringResource(when (r.state) { "SENT" -> R.string.rs_sent; "QUEUED" -> R.string.rs_queued; "REJECTED" -> R.string.rs_rejected; else -> R.string.rs_local })) }
        if (failed) Notice(stringResource(R.string.rep_forget_failed), shield.critical, Icons.Rounded.CloudOff, Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(16.dp)); QuietButton(stringResource(R.string.rep_forget), { ask = true }, Modifier.fillMaxWidth().testTag("forget_reports"), Icons.Rounded.DeleteOutline)
    }
    if (ask) Confirm(stringResource(R.string.rep_forget), stringResource(R.string.rep_forget_b), stringResource(R.string.delete_all), { vm.forgetReports { failed = !it } }, { ask = false })
}
