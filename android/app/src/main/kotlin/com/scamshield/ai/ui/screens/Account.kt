package com.scamshield.ai.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.AccountError
import com.scamshield.ai.data.AccountRepository
import com.scamshield.ai.data.AccountState
import com.scamshield.ai.data.SignInStep
import com.scamshield.ai.data.remote.DayCount
import com.scamshield.ai.data.remote.Member
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import com.scamshield.engine.DetectionData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class AccountViewModel @Inject constructor(private val account: AccountRepository, val engine: Analyzer) : ViewModel() {
    /** Null until the saved account has been read, so a signed-in person never sees "Sign in" flash by. */
    val state = account.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null as AccountState?)
    fun begin(language: String, open: (String) -> Unit) = viewModelScope.launch { open(account.begin(language)) }
    fun refresh() = viewModelScope.launch { account.refresh() }
    /** Asks again every half minute while the page is open, so a check on the website shows up here by itself. */
    suspend fun watch(): Unit = withContext(Dispatchers.IO) { while (true) { account.refresh(); delay(30_000) } }
    fun change(sync: Boolean? = null, clear: Boolean = false, done: (Boolean) -> Unit) = viewModelScope.launch { done(account.change(sync, clear)) }
    fun signOut() = viewModelScope.launch { account.signOut() }
}

/** Opens a page of the website in the person's own browser, on top of the app. False when the phone has no browser. */
fun browse(ctx: Context, url: String): Boolean = try { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(ctx, Uri.parse(url)); true } catch (_: ActivityNotFoundException) { false }

/** The first letter of the name or address, never a picture, which would have to be downloaded. */
@Composable
fun Initial(m: Member, size: Dp) = Box(Modifier.size(size).clip(CircleShape).background(shield.electric), Alignment.Center) { Text(m.name.ifBlank { m.email }.trim().take(1).uppercase().ifEmpty { "?" }, color = shield.onElectric, style = MaterialTheme.typography.titleMedium) }

/** Top right on the home screen, like on the website. */
@Composable
fun AccountButton(vm: AccountViewModel = hiltViewModel(), onClick: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); val st = s ?: return; val m = st.member; val title = stringResource(R.string.acc_title)
    if (m != null) Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = title }.testTag("account"), Alignment.Center) { Initial(m, 38.dp) }
    else Box(Modifier.heightIn(min = 44.dp).clip(CircleShape).background(shield.electric).clickable(role = Role.Button, onClick = onClick).testTag("account").padding(horizontal = 18.dp), Alignment.Center) { Text(stringResource(R.string.acc_sign_in), color = shield.onElectric, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}

@Composable
fun leftText(m: Member) = if (m.admin) stringResource(R.string.acc_no_limit) else stringResource(R.string.acc_left, m.left, m.limit)
/** What they can use, whoever pays for it. A website that is older than this app only says [Member.plus]. */
@Composable
fun planName(m: Member) = stringResource(if (m.admin) R.string.acc_admin else if (m.plan == "pro") R.string.acc_pro else if (m.plus) R.string.acc_plus else R.string.acc_free)

@Composable
fun AccountScreen(onBack: () -> Unit, onManage: () -> Unit, vm: AccountViewModel = hiltViewModel(), form: SignInViewModel = hiltViewModel()) {
    val signIn by form.state.collectAsStateWithLifecycle(); val inside = signIn.step != SignInStep.START; val leave = { if (inside) { form.go(SignInStep.START) } else onBack() }
    BackHandler(inside, leave)
    val s by vm.state.collectAsStateWithLifecycle(); val ctx = LocalContext.current; val lg = lang; var noBrowser by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }; var clearing by remember { mutableStateOf(false) }; val life = LocalLifecycleOwner.current
    LaunchedEffect(life) { life.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.watch() } }
    Page(stringResource(if (s != null && s?.member == null) signInTitle(signIn.step) else R.string.acc_title), leave, actions = { if (s?.member != null) IconButton({ failed = false; vm.refresh() }, Modifier.testTag("refresh")) { Icon(Icons.Rounded.Refresh, stringResource(R.string.d_refresh), tint = shield.cyan) } }) {
        val st = s ?: return@Page
        if (st.member == null) st.error?.let { Notice(stringResource(when (it) { AccountError.EXPIRED -> R.string.acc_e_expired; AccountError.OFFLINE -> R.string.acc_e_offline; AccountError.SIGNED_OUT -> R.string.acc_e_out }), modifier = Modifier.padding(bottom = 14.dp).testTag("account_error"), icon = Icons.Rounded.ErrorOutline) }
        if (noBrowser) Notice(stringResource(R.string.acc_no_browser), modifier = Modifier.padding(bottom = 14.dp), icon = Icons.Rounded.ErrorOutline)
        val m = st.member
        if (m == null) {
            SignInForm(signIn, form) { vm.begin(lg) { noBrowser = !browse(ctx, it) } }
            return@Page
        }
        Panel { Row(verticalAlignment = Alignment.CenterVertically) { Initial(m, 52.dp); Column(Modifier.padding(start = 14.dp)) {
            Text(m.name.ifBlank { m.email }, Modifier.testTag("member"), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (m.name.isNotBlank() && m.email.isNotBlank()) Soft(m.email)
            if (m.since.isNotBlank()) Soft(stringResource(R.string.d_since, date(remember(m.since) { malaysianDay(m.since) }, "d MMMM yyyy")))
        } } }
        if (m.blocked) Notice(stringResource(R.string.acc_blocked), modifier = Modifier.padding(top = 14.dp).testTag("blocked"), icon = Icons.Rounded.Block)
        if (st.stale) Notice(stringResource(R.string.d_stale, if (st.updatedAt > 0) ago(st.updatedAt) else stringResource(R.string.d_before)), modifier = Modifier.padding(top = 14.dp).testTag("stale"), icon = Icons.Rounded.CloudOff)
        else if (st.updatedAt > 0) Soft(stringResource(R.string.d_fresh, ago(st.updatedAt)), Modifier.padding(top = 12.dp))
        if (failed) Notice(stringResource(R.string.d_failed), modifier = Modifier.padding(top = 14.dp).testTag("change_failed"), icon = Icons.Rounded.ErrorOutline)
        Dashboard(m, vm.engine.d, onSave = { vm.change(sync = it) { ok -> failed = !ok } })
        Spacer(Modifier.height(14.dp))
        Panel(padding = 14.dp, modifier = Modifier.testTag("manage")) { Row2(Icons.Rounded.ManageAccounts, stringResource(R.string.acc_manage), stringResource(R.string.acc_manage_b), onClick = onManage) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) } }
        if (m.sync != null) { Spacer(Modifier.height(14.dp)); Panel(padding = 14.dp, modifier = Modifier.testTag("saving")) {
            Toggle(Icons.Rounded.Sync, stringResource(R.string.d_saving), stringResource(if (m.sync) R.string.d_saving_on else R.string.d_saving_off), m.sync) { vm.change(sync = it) { ok -> failed = !ok } }
            if (m.recent.isNotEmpty()) Row2(Icons.Rounded.DeleteSweep, stringResource(R.string.d_clear), stringResource(R.string.d_clear_b), onClick = { clearing = true })
        } }
        Spacer(Modifier.height(18.dp))
        QuietButton(stringResource(R.string.acc_sign_out), { vm.signOut() }, Modifier.fillMaxWidth().testTag("sign_out"), Icons.AutoMirrored.Rounded.Logout)
        Soft(stringResource(R.string.acc_sign_out_b), Modifier.padding(top = 10.dp))
    }
    if (clearing) Confirm(stringResource(R.string.d_clear_t), stringResource(R.string.d_clear_c), stringResource(R.string.d_clear), { vm.change(clear = true) { ok -> failed = !ok } }, { clearing = false })
}

/** The day in Malaysia, as on the website. */
internal fun malaysianDay(at: String) = runCatching { java.time.Instant.parse(at).atZone(java.time.ZoneId.of("Asia/Kuala_Lumpur")).toLocalDate().toString() }.getOrDefault(at.take(10))
/** A date from the website, in the app's language. */
@Composable
internal fun date(day: String, pattern: String): String { val l = LocalConfiguration.current.locales[0]; return remember(day, pattern, l) { runCatching { java.time.LocalDate.parse(day).format(java.time.format.DateTimeFormatter.ofPattern(pattern, l)) }.getOrDefault(day) } }
private val KINDS = listOf("message" to R.string.d_message, "url" to R.string.d_link, "phone" to R.string.d_phone, "qr" to R.string.t_qr)
private fun icon(kind: String) = when (kind) { "url" -> Icons.Rounded.Link; "phone" -> Icons.Rounded.Phone; "qr" -> Icons.Rounded.QrCode2; else -> Icons.Rounded.Sms }

@Composable
private fun Big(n: Int, text: String) = Row(verticalAlignment = Alignment.Bottom) { Text("$n", style = MaterialTheme.typography.displayMedium); Text(text, Modifier.padding(start = 8.dp, bottom = 5.dp), style = MaterialTheme.typography.titleMedium) }
@Composable
private fun Line(name: String, n: Int) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics(true) { }) { Text(name, Modifier.weight(1f), color = shield.soft, style = MaterialTheme.typography.bodyMedium); Text("$n", style = MaterialTheme.typography.titleSmall) }

/** The same numbers in the same order as on the website (web/components/account-view.tsx). They all come from the account, never from this phone alone. */
@Composable
private fun Dashboard(m: Member, d: DetectionData, onSave: (Boolean) -> Unit) {
    if (m.sync == null && m.since.isNotBlank()) { Spacer(Modifier.height(16.dp)); Panel(border = shield.cyan, modifier = Modifier.testTag("save_offer")) {
        Text(stringResource(R.string.d_offer), style = MaterialTheme.typography.titleLarge); Text(stringResource(R.string.d_offer_b), Modifier.padding(top = 6.dp, bottom = 14.dp), style = MaterialTheme.typography.bodyMedium)
        BigButton(stringResource(R.string.d_offer_yes), { onSave(true) }, Modifier.testTag("save_yes")); Spacer(Modifier.height(8.dp)); QuietButton(stringResource(R.string.d_offer_no), { onSave(false) }, Modifier.fillMaxWidth())
    } }
    Heading(planName(m), Modifier.testTag("plan"))
    m.gift?.takeIf { !m.admin && it.plan == m.plan && m.paid != m.plan }?.let { g -> Soft(g.until?.let { stringResource(R.string.acc_gift_until, date(malaysianDay(it), "d MMMM yyyy")) } ?: stringResource(R.string.acc_gift), Modifier.padding(bottom = 10.dp)) }
    Panel(padding = 16.dp) {
        Text(stringResource(R.string.acc_p1), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(6.dp))
        if (m.admin) { Big(m.limit - m.left, stringResource(R.string.d_used)); Soft(stringResource(R.string.d_used_b), Modifier.padding(top = 6.dp)); return@Panel }
        Big(m.left, stringResource(R.string.d_left, m.limit)); Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(shield.line)) { Box(Modifier.fillMaxWidth(if (m.limit > 0) (m.left.toFloat() / m.limit).coerceIn(0f, 1f) else 0f).fillMaxHeight().background(shield.electric)) }
        if (m.resets.isNotBlank()) Soft(stringResource(R.string.d_resets, (m.limit - m.left).coerceAtLeast(0), m.limit, date(m.resets, "d MMMM")), Modifier.padding(top = 10.dp))
    }
    if (m.since.isBlank()) return
    Spacer(Modifier.height(14.dp))
    Panel(padding = 16.dp, modifier = Modifier.testTag("checks")) {
        Text(stringResource(R.string.d_checks), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(6.dp)); Big(m.month, stringResource(R.string.d_month)); Spacer(Modifier.height(8.dp))
        Line(stringResource(R.string.d_risky), m.risky); Line(stringResource(R.string.d_app), m.app); Line(stringResource(R.string.d_web), m.web); Line(stringResource(R.string.d_total), m.total)
    }
    if (m.total > 0) {
        if (m.days.isNotEmpty()) { Spacer(Modifier.height(14.dp)); Panel(padding = 16.dp, modifier = Modifier.testTag("days")) { Text(stringResource(R.string.d_days), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium); Days(m.days) } }
        Spacer(Modifier.height(14.dp)); Panel(padding = 16.dp) { Text(stringResource(R.string.d_levels), Modifier.padding(bottom = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium); LevelStrip(m.levels, d.levels.mapValues { it.value.show() }) }
        Spacer(Modifier.height(14.dp)); Panel(padding = 16.dp) { Text(stringResource(R.string.d_kinds), Modifier.padding(bottom = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium); BarList(KINDS.map { (k, t) -> stringResource(t) to (m.kinds[k] ?: 0) }, shield.electric) }
        if (m.types.isNotEmpty()) { Spacer(Modifier.height(14.dp)); Panel(padding = 16.dp) { Text(stringResource(R.string.d_types), Modifier.padding(bottom = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium); BarList(m.types.map { (d.categories[it.id]?.show() ?: it.id) to it.n }, shield.electric) } }
    }
    Heading(stringResource(R.string.d_recent))
    Panel(padding = 14.dp, modifier = Modifier.testTag("recent")) {
        if (m.recent.isEmpty()) Soft(stringResource(R.string.d_none))
        m.recent.take(10).forEachIndexed { n, r ->
            if (n > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = shield.line)
            Row(Modifier.fillMaxWidth().semantics(true) { }, verticalAlignment = Alignment.CenterVertically) {
                Icon(icon(r.kind), null, Modifier.size(24.dp), shield.cyan); val kind = stringResource(KINDS.firstOrNull { it.first == r.kind }?.second ?: R.string.d_message)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(if (r.what == "opinion") stringResource(R.string.d_opinion, kind.lowercase()) else kind, style = MaterialTheme.typography.titleSmall)
                    Soft(stringResource(if (r.source == "app") R.string.d_in_app else R.string.d_in_web, ago(remember(r.at) { runCatching { java.time.Instant.parse(r.at).toEpochMilli() }.getOrDefault(0L) })))
                }
                if (r.level != null) Column(horizontalAlignment = Alignment.End) { Text("${r.score ?: 0}", color = shield.level(r.level), style = MaterialTheme.typography.titleLarge); Soft(d.levels[r.level]?.show().orEmpty()) }
                else Soft(stringResource(R.string.d_no_answer), Modifier.widthIn(max = 120.dp))
            }
        }
    }
    Soft(stringResource(R.string.d_recent_b), Modifier.padding(top = 10.dp))
}

/** One bar a day. The highest and today carry their number, and a screen reader hears every day that has one. */
@Composable
private fun Days(days: List<DayCount>) {
    val top = days.maxOf { it.n }.coerceAtLeast(1); val said = days.filter { it.n > 0 }.map { stringResource(R.string.d_day, date(it.day, "d MMMM"), it.n, it.risky) }.joinToString(". "); val high = days.indexOfFirst { it.n == top }
    Column(Modifier.padding(top = 10.dp).clearAndSetSemantics { contentDescription = said }) {
        Row(Modifier.fillMaxWidth().height(120.dp), Arrangement.spacedBy(3.dp), Alignment.Bottom) { days.forEachIndexed { i, x -> Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Bottom, Alignment.CenterHorizontally) {
            if (x.n > 0 && (i == high || i == days.lastIndex)) Text("${x.n}", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
            if (x.n > 0) Box(Modifier.fillMaxWidth().height((92 * x.n / top).coerceAtLeast(4).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(shield.electric))
        } } }
        HorizontalDivider(color = shield.line)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) { listOf(days.first(), days[days.size / 2], days.last()).forEach { Text(date(it.day, "d MMM"), color = shield.soft, style = MaterialTheme.typography.bodySmall) } }
    }
}
