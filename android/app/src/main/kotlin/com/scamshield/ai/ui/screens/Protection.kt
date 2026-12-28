package com.scamshield.ai.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
import android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
import android.provider.Settings.ACTION_SECURITY_SETTINGS
import android.provider.Settings.ACTION_SETTINGS
import android.provider.Settings.ACTION_WIFI_SETTINGS
import android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.EventEntity
import com.scamshield.ai.data.Settings
import com.scamshield.ai.data.SettingsStore
import com.scamshield.ai.guard.*
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProtectionState(val s: Settings = Settings(), val phone: PhoneState? = null, val events: List<EventEntity> = emptyList(), val reading: Boolean = false)

@HiltViewModel
class ProtectionViewModel @Inject constructor(private val store: SettingsStore, private val check: PhoneCheck, private val guard: Guard, private val alerts: Alerts, val engine: Analyzer) : ViewModel() {
    private val access = MutableStateFlow(false)
    val state = combine(store.settings, check.state, alerts.recent, access) { s, p, e, a -> ProtectionState(s, p, e, a) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProtectionState())
    /** Runs each time the screen comes back, because the person may have just changed something in Android's settings. */
    fun look() { access.value = guard.canReadNotifications(); viewModelScope.launch { check.refresh() } }
    fun on(v: Boolean) = viewModelScope.launch { if (v) store.update { it.copy(notifications = true) }; guard.set(v) }
    fun messages(v: Boolean) = viewModelScope.launch { store.update { it.copy(guardMessages = v) } }
    fun trust(pkg: String) = viewModelScope.launch { store.update { it.copy(trustedApps = it.trustedApps + pkg) }; check.refresh() }
    fun forgetTrust() = viewModelScope.launch { store.update { it.copy(trustedApps = emptySet()) }; check.refresh() }
    fun clearEvents() = viewModelScope.launch { alerts.deleteAll() }
}

private fun go(c: Context, vararg tries: Intent) { for (i in tries) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { } }
private fun appInfo(pkg: String) = Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))

@Composable
fun ProtectionScreen(onResult: (String) -> Unit, vm: ProtectionViewModel = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle(); val ctx = LocalContext.current; val on = st.s.guarding
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.look() }
    var ask by remember { mutableStateOf(false) }
    // Protection starts either way. Without the permission Android hides our warnings, and the screen says so.
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.on(true) }
    var muted by remember { mutableStateOf(false) }; LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { muted = !androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    Body(Modifier.backdrop().statusBarsPadding()) {
        Text(stringResource(R.string.guard_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium); Soft(stringResource(R.string.guard_sub), Modifier.padding(top = 4.dp, bottom = 16.dp))
        Panel(border = if (on) shield.cyan else shield.line) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Art(R.drawable.art_podium, Modifier.height(if (on) 200.dp else 150.dp), if (on) 1f else .45f); Column(Modifier.fillMaxWidth().padding(top = 6.dp)) { Text(stringResource(if (on) R.string.guard_on else R.string.guard_off), Modifier.testTag("guard_state"), style = MaterialTheme.typography.titleLarge); Soft(stringResource(if (on) R.string.guard_on_b else R.string.guard_off_long)) }
            }
            Spacer(Modifier.height(14.dp))
            if (on) QuietButton(stringResource(R.string.guard_stop), { vm.on(false) }, Modifier.fillMaxWidth().testTag("guard_stop")) else BigButton(stringResource(R.string.guard_start), { ask = true }, Modifier.testTag("guard_start"), Icons.Rounded.Shield)
        }
        if (on && muted) Notice(stringResource(R.string.guard_muted), icon = Icons.Rounded.NotificationsOff, modifier = Modifier.padding(top = 12.dp))

        Heading(stringResource(R.string.guard_messages)); Panel(padding = 14.dp) {
            Soft(stringResource(R.string.guard_messages_b)); Spacer(Modifier.height(8.dp))
            if (!st.reading) { QuietButton(stringResource(R.string.guard_allow), { go(ctx, if (Build.VERSION.SDK_INT >= 30) Intent(ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, MessageGuard.component(ctx).flattenToString()) else Intent(ACTION_NOTIFICATION_LISTENER_SETTINGS), Intent(ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, Modifier.fillMaxWidth().testTag("guard_allow"), Icons.Rounded.OpenInNew)
                if (Build.VERSION.SDK_INT >= 33) { Text(stringResource(R.string.guard_restricted), Modifier.padding(top = 12.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall); TextButton({ go(ctx, appInfo(ctx.packageName)) }) { Text(stringResource(R.string.open_app_info), color = shield.cyan, style = MaterialTheme.typography.labelLarge) } } }
            else Toggle(Icons.Rounded.MarkChatRead, stringResource(R.string.guard_msg_on), stringResource(if (on) R.string.guard_msg_on_b else R.string.guard_msg_wait), st.s.guardMessages) { vm.messages(it) }
        }

        Heading(stringResource(R.string.this_phone)); val p = st.phone
        if (p == null) LinearProgressIndicator(Modifier.fillMaxWidth(), shield.electric, shield.raised)
        else {
            Soft(stringResource(R.string.phone_checked, p.apps, ago(p.at)), Modifier.padding(bottom = 6.dp).testTag("phone_checked"))
            p.findings.forEach { f -> FindingRow(f, ctx) { vm.trust(f.pkg) } }
            if (st.s.trustedApps.isNotEmpty()) TextButton({ vm.forgetTrust() }) { Text(stringResource(R.string.untrust, st.s.trustedApps.size), color = shield.cyan, style = MaterialTheme.typography.labelLarge) }
            Text(stringResource(R.string.phone_limits), Modifier.padding(top = 10.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall)
        }

        Heading(stringResource(R.string.warnings))
        if (st.events.isEmpty()) Soft(stringResource(R.string.warnings_none)) else {
            st.events.forEach { e -> EventRow(e, vm.engine) { if (e.kind == "message") onResult(e.ref) else if (e.kind == "app") go(ctx, appInfo(e.ref)) } }
            TextButton({ vm.clearEvents() }) { Text(stringResource(R.string.warnings_clear), color = shield.critical, style = MaterialTheme.typography.labelLarge) }
        }
    }
    if (ask) AlertDialog({ ask = false }, { TextButton({ ask = false; if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.on(true) }, Modifier.testTag("guard_agree")) { Text(stringResource(R.string.guard_agree), color = shield.cyan, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton({ ask = false }) { Text(stringResource(R.string.not_now), color = shield.text, style = MaterialTheme.typography.labelLarge) } }, title = { Text(stringResource(R.string.guard_ask), style = MaterialTheme.typography.titleLarge) }, text = { Text(stringResource(R.string.guard_ask_b), style = MaterialTheme.typography.bodyMedium) }, containerColor = shield.panel)
}

@Composable
private fun FindingRow(f: Finding, ctx: Context, onTrust: () -> Unit) {
    val ok = f.severity == Severity.OK
    val icon: ImageVector; val title: String; val body: String; val fix: Intent
    when (f.check) {
        Check.LOCK -> { icon = Icons.Rounded.Lock; title = stringResource(if (ok) R.string.f_lock_ok else R.string.f_lock); body = stringResource(if (ok) R.string.f_lock_ok_b else R.string.f_lock_b); fix = Intent(ACTION_SECURITY_SETTINGS) }
        Check.UPDATES -> { icon = Icons.Rounded.SystemUpdate; title = stringResource(if (ok) R.string.f_patch_ok else R.string.f_patch); body = if (f.number < 2) stringResource(R.string.f_patch_new) else stringResource(R.string.f_patch_b, f.number); fix = Intent(ACTION_DEVICE_INFO_SETTINGS) }
        Check.DEBUGGING -> { icon = Icons.Rounded.Usb; title = stringResource(if (ok) R.string.f_adb_ok else R.string.f_adb); body = stringResource(if (ok) R.string.f_adb_ok_b else R.string.f_adb_b); fix = Intent(ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }
        Check.WIFI -> { icon = Icons.Rounded.Wifi; title = stringResource(if (ok) R.string.f_wifi_ok else R.string.f_wifi); body = stringResource(if (ok) R.string.f_wifi_ok_b else R.string.f_wifi_b); fix = Intent(ACTION_WIFI_SETTINGS) }
        Check.REMOTE_APP -> { icon = Icons.Rounded.ScreenShare; title = stringResource(R.string.f_remote, f.app); body = stringResource(R.string.f_remote_b); fix = appInfo(f.pkg) }
        Check.SIDELOADED -> { icon = Icons.Rounded.InstallMobile; title = stringResource(R.string.f_side, f.app); body = stringResource(if (f.severity == Severity.ACT) R.string.f_side_act_b else R.string.f_side_b); fix = appInfo(f.pkg) }
        Check.SCREEN_READER -> { icon = Icons.Rounded.Visibility; title = stringResource(R.string.f_reader, f.app); body = stringResource(if (f.severity == Severity.ACT) R.string.f_reader_act_b else R.string.f_reader_b); fix = Intent(ACTION_ACCESSIBILITY_SETTINGS) }
        Check.ADMIN -> { icon = Icons.Rounded.AdminPanelSettings; title = stringResource(R.string.f_admin, f.app); body = stringResource(R.string.f_admin_b); fix = Intent(ACTION_SECURITY_SETTINGS) }
    }
    val tint = when (f.severity) { Severity.OK -> shield.cyan; Severity.LOOK -> shield.caution; Severity.ACT -> shield.critical }
    if (ok) Row2(icon, title, body, tint) else Panel(Modifier.padding(vertical = 5.dp).testTag("finding_${f.check}"), color = tint.copy(alpha = .11f), border = tint.copy(alpha = .55f), padding = 14.dp) {
        Row { Icon(icon, null, Modifier.size(24.dp), tint); Column(Modifier.padding(start = 14.dp)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(body, color = shield.soft, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { QuietButton(stringResource(if (f.pkg.isEmpty()) R.string.fix else R.string.open_app_info), { go(ctx, fix, Intent(ACTION_SETTINGS)) }); if (f.pkg.isNotEmpty()) TextButton(onTrust) { Text(stringResource(R.string.trust_app), color = shield.cyan, style = MaterialTheme.typography.labelMedium) } } } }
    }
}

@Composable
private fun EventRow(e: EventEntity, engine: Analyzer, onClick: () -> Unit) {
    val (icon, title) = when (e.kind) { "message" -> Icons.Rounded.Sms to stringResource(R.string.warn_message, e.label); "wifi" -> Icons.Rounded.Wifi to stringResource(R.string.f_wifi); else -> Icons.Rounded.InstallMobile to stringResource(if (e.category == Check.REMOTE_APP.name) R.string.warn_remote else R.string.warn_app, e.label) }
    Row2(icon, title, listOfNotNull(engine.d.categories[e.category]?.show(), ago(e.createdAt)).joinToString(", "), shield.level(e.level), if (e.kind == "wifi") null else onClick)
}
