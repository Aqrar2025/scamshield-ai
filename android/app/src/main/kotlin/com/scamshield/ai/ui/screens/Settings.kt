package com.scamshield.ai.ui.screens

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.SystemStatus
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

data class SettingsState(val s: Settings = Settings(), val session: Session? = null, val reports: List<ReportEntity> = emptyList())
data class TestState(val busy: Boolean = false, val url: String = "", val ok: SystemStatus? = null, val ms: Long = 0, val error: Int? = null)

@HiltViewModel
class SettingsViewModel @Inject constructor(private val store: SettingsStore, private val scans: ScanRepository, private val reports: ReportRepository, private val account: AccountRepository, private val intel: IntelRepository, private val work: WorkScheduler, val engine: Analyzer) : ViewModel() {
    val state = combine(store.settings, store.session, reports.all) { a, b, c -> SettingsState(a, b, c) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsState())
    private val _t = MutableStateFlow(TestState()); val test = _t.asStateFlow()
    fun set(f: (Settings) -> Settings) = viewModelScope.launch { store.update(f) }
    fun alertSync(on: Boolean) = viewModelScope.launch { store.update { it.copy(alertSync = on) }; work.setAlertSync(on) }
    fun deleteScans() = viewModelScope.launch { scans.deleteAll() }
    fun deleteEverything() = viewModelScope.launch { work.setAlertSync(false); scans.deleteAll(); reports.deleteAll(); store.clear() }
    fun logout() = viewModelScope.launch { account.logout() }
    fun deleteAccount(pw: String, done: (AuthResult) -> Unit) = viewModelScope.launch { done(account.deleteAccount(pw)) }
    fun test(raw: String) = viewModelScope.launch {
        val url = intel.normalise(raw); if (url == null) { _t.value = TestState(error = R.string.err_address); return@launch }
        _t.value = TestState(true, url); val t = System.nanoTime()
        _t.value = try { TestState(url = url, ok = intel.status(url), ms = (System.nanoTime() - t) / 1_000_000) } catch (_: IOException) { TestState(url = url, error = R.string.err_unreachable) } catch (_: HttpException) { TestState(url = url, error = R.string.err_not_shield) } catch (_: SerializationException) { TestState(url = url, error = R.string.err_not_shield) }
    }
    fun saveServer(mode: ScanMode, edge: String, cloud: String, consent: Boolean, fallback: Boolean) = set { it.copy(mode = mode, edgeUrl = intel.normalise(edge).orEmpty(), cloudUrl = intel.normalise(cloud).orEmpty(), uploadConsent = consent && mode != ScanMode.DEVICE, cloudFallback = fallback) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel(), onAccount: () -> Unit, onServer: () -> Unit, onLegal: (String) -> Unit, onReports: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle(); val s = st.s; val act = LocalActivity.current as? AppCompatActivity; val ctx = LocalContext.current
    var dialog by remember { mutableStateOf<String?>(null) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> vm.set { it.copy(notifications = ok) } }
    Body(Modifier.background(shield.ink).statusBarsPadding()) {
        Text(stringResource(R.string.tab_settings), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium)
        Heading(stringResource(R.string.language)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("en" to "English", "ms" to "Bahasa Melayu").forEach { (k, l) -> Chip(l, lang == k) { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(k)) } } }
        Heading(stringResource(R.string.theme)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(ThemeMode.DARK to R.string.dark, ThemeMode.LIGHT to R.string.light, ThemeMode.SYSTEM to R.string.system).forEach { (k, l) -> Chip(stringResource(l), s.theme == k) { vm.set { it.copy(theme = k) } } } }

        Heading(stringResource(R.string.scanning)); Panel(padding = 14.dp) {
            Row2(Icons.Rounded.Dns, stringResource(R.string.where), stringResource(when (s.mode) { ScanMode.DEVICE -> R.string.m_device; ScanMode.EDGE -> R.string.m_edge; ScanMode.CLOUD -> R.string.m_cloud }), onClick = onServer) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
            Toggle(Icons.Rounded.Update, stringResource(R.string.auto_list), stringResource(R.string.auto_list_b), s.alertSync) { vm.alertSync(it) }
            Toggle(Icons.Rounded.Notifications, stringResource(R.string.notifs), stringResource(R.string.notifs_b), s.notifications, s.alertSync) { on -> if (on && Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.set { it.copy(notifications = on) } }
        }
        Heading(stringResource(R.string.privacy)); Panel(padding = 14.dp) {
            Toggle(Icons.Rounded.BookmarkAdd, stringResource(R.string.auto_save), stringResource(R.string.auto_save_b), s.autoSave) { on -> vm.set { it.copy(autoSave = on) } }
            Toggle(Icons.Rounded.Fingerprint, stringResource(R.string.app_lock), stringResource(if (canLock(ctx)) R.string.app_lock_b else R.string.app_lock_none), s.appLock, canLock(ctx)) { on -> if (act != null) prompt(act) { vm.set { it.copy(appLock = on) } } }
            Toggle(Icons.Rounded.Insights, stringResource(R.string.anon), stringResource(R.string.anon_b), s.shareAnonymous, s.mode != ScanMode.DEVICE) { on -> vm.set { it.copy(shareAnonymous = on) } }
        }
        Heading(stringResource(R.string.account)); Panel(padding = 14.dp) {
            val u = st.session
            if (u == null) Row2(Icons.Rounded.PersonOutline, stringResource(R.string.guest), stringResource(R.string.guest_b), onClick = onAccount) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
            else { Row2(Icons.Rounded.Person, u.name.ifBlank { u.email }, u.email + if (u.verified) "" else "\n" + stringResource(R.string.unverified), onClick = if (u.verified) null else onAccount); Row2(Icons.Rounded.Logout, stringResource(R.string.logout), onClick = { vm.logout() }); Row2(Icons.Rounded.PersonRemove, stringResource(R.string.del_account), stringResource(R.string.del_account_b), shield.critical, { dialog = "account" }) }
        }
        Heading(stringResource(R.string.data)); Panel(padding = 14.dp) {
            Row2(Icons.Rounded.Campaign, stringResource(R.string.my_reports), stringResource(R.string.my_reports_n, st.reports.size), onClick = onReports) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
            Row2(Icons.Rounded.DeleteOutline, stringResource(R.string.del_scans), stringResource(R.string.del_scans_b), shield.critical, { dialog = "scans" }); Row2(Icons.Rounded.DeleteForever, stringResource(R.string.del_every), stringResource(R.string.del_every_b), shield.critical, { dialog = "all" })
        }
        Heading(stringResource(R.string.about)); Panel(padding = 14.dp) { listOf(Triple(Icons.Rounded.Info, R.string.about_app, "about"), Triple(Icons.Rounded.Gavel, R.string.terms, "terms"), Triple(Icons.Rounded.PrivacyTip, R.string.policy, "privacy")).forEach { (i, l, r) -> Row2(i, stringResource(l), onClick = { onLegal(r) }) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) } } }
    }
    when (dialog) {
        "scans" -> Confirm(stringResource(R.string.wipe_title), stringResource(R.string.wipe_body), stringResource(R.string.delete_all), { vm.deleteScans() }, { dialog = null })
        "all" -> Confirm(stringResource(R.string.every_title), stringResource(R.string.every_body), stringResource(R.string.delete_all), { vm.deleteEverything() }, { dialog = null })
        "account" -> { var pw by remember { mutableStateOf("") }; var err by remember { mutableStateOf<Int?>(null) }
            AlertDialog({ dialog = null }, { TextButton({ vm.deleteAccount(pw) { r -> if (r is AuthResult.Error) err = authError(r.kind) else dialog = null } }) { Text(stringResource(R.string.delete), color = shield.critical) } }, dismissButton = { TextButton({ dialog = null }) { Text(stringResource(R.string.cancel), color = shield.text) } }, title = { Text(stringResource(R.string.del_account)) },
                text = { Column { Text(stringResource(R.string.del_account_long)); Spacer(Modifier.height(12.dp)); Field(pw, { pw = it }, stringResource(R.string.password), error = err?.let { stringResource(it) }, visual = PasswordVisualTransformation(), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password)) } }, containerColor = shield.panel) }
    }
}

@Composable
fun ServerScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle(); val t by vm.test.collectAsStateWithLifecycle(); val s = st.s
    var mode by remember(s.mode) { mutableStateOf(s.mode) }; var edge by remember(s.edgeUrl) { mutableStateOf(s.edgeUrl) }; var cloud by remember(s.cloudUrl) { mutableStateOf(s.cloudUrl) }; var consent by remember(s.uploadConsent) { mutableStateOf(s.uploadConsent) }; var fb by remember(s.cloudFallback) { mutableStateOf(s.cloudFallback) }; var saved by remember { mutableStateOf(false) }
    Page(stringResource(R.string.where), onBack) {
        Soft(stringResource(R.string.where_intro)); Spacer(Modifier.height(14.dp))
        listOf(Triple(ScanMode.DEVICE, R.string.m_device, R.string.m_device_b), Triple(ScanMode.EDGE, R.string.m_edge, R.string.m_edge_b), Triple(ScanMode.CLOUD, R.string.m_cloud, R.string.m_cloud_b)).forEach { (m, a, b) ->
            Panel(Modifier.padding(bottom = 10.dp).selectable(mode == m, role = Role.RadioButton) { mode = m; saved = false }.testTag("mode_$m"), border = if (mode == m) shield.cyan else null, padding = 14.dp) { Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(mode == m, null, colors = RadioButtonDefaults.colors(shield.cyan, shield.soft)); Column(Modifier.padding(start = 12.dp)) { Text(stringResource(a), style = MaterialTheme.typography.titleSmall); Text(stringResource(b), color = shield.soft, style = MaterialTheme.typography.bodySmall) } } } }
        val uri = KeyboardOptions(keyboardType = KeyboardType.Uri)
        if (mode == ScanMode.EDGE) { Field(edge, { edge = it; saved = false }, stringResource(R.string.edge_addr), Modifier.testTag("edge_url"), mono = true, keyboard = uri, placeholder = "https://pi.example.ts.net"); Spacer(Modifier.height(8.dp)) }
        Field(cloud, { cloud = it; saved = false }, stringResource(R.string.cloud_addr), Modifier.testTag("cloud_url"), mono = true, keyboard = uri, placeholder = "https://api.example.my"); Text(stringResource(R.string.cloud_note), Modifier.padding(vertical = 8.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall)
        val target = if (mode == ScanMode.EDGE) edge else cloud
        if (target.isNotBlank()) { QuietButton(stringResource(if (t.busy) R.string.testing else R.string.test_conn), { vm.test(target) }, Modifier.fillMaxWidth(), Icons.Rounded.NetworkCheck, !t.busy); Spacer(Modifier.height(10.dp)) }
        t.error?.let { Notice(stringResource(it), shield.critical, Icons.Rounded.CloudOff) }
        t.ok?.let { o -> Panel(border = shield.cyan) { Text(stringResource(R.string.conn_ok, t.ms), style = MaterialTheme.typography.titleSmall); Soft(stringResource(R.string.conn_model, o.modelVersion, o.engineVersion)); Soft(stringResource(R.string.conn_up, DateUtils.formatElapsedTime(o.uptime))); o.latency?.let { Soft(stringResource(R.string.conn_lat, it)) }; o.adapters.forEach { a -> Text("${a.name}: ${a.status}", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall) } } }
        if (mode != ScanMode.DEVICE) { Spacer(Modifier.height(8.dp)); Row(Modifier.fillMaxWidth().selectable(consent, role = Role.Checkbox) { consent = !consent; saved = false }.padding(vertical = 10.dp).testTag("consent")) { Checkbox(consent, null, colors = CheckboxDefaults.colors(shield.electric, shield.soft)); Text(stringResource(R.string.consent), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium) } }
        if (mode == ScanMode.EDGE) Toggle(Icons.Rounded.CloudSync, stringResource(R.string.fallback), stringResource(R.string.fallback_b), fb) { fb = it; saved = false }
        Spacer(Modifier.height(14.dp)); val ready = mode == ScanMode.DEVICE || (target.isNotBlank() && consent); if (!ready) Soft(stringResource(R.string.need_both), Modifier.padding(bottom = 10.dp))
        BigButton(stringResource(if (saved) R.string.saved else R.string.save_settings), { vm.saveServer(mode, edge, cloud, consent, fb); saved = true }, Modifier.testTag("save_server"), enabled = ready)
    }
}

@Composable
fun ReportsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    Page(stringResource(R.string.my_reports), onBack) {
        if (st.reports.isEmpty()) Empty(Icons.Rounded.Campaign, stringResource(R.string.rep_empty), stringResource(R.string.rep_empty_b))
        st.reports.forEach { r -> Row2(Icons.Rounded.Campaign, vm.engine.d.categories[r.category]?.show() ?: r.category, DateUtils.getRelativeTimeSpanString(r.createdAt).toString() + "\n" + stringResource(when (r.state) { "SENT" -> R.string.rs_sent; "QUEUED" -> R.string.rs_queued; "REJECTED" -> R.string.rs_rejected; else -> R.string.rs_local })) }
    }
}
