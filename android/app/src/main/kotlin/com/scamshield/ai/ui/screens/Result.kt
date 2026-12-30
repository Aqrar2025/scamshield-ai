package com.scamshield.ai.ui.screens

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalClipboardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.*
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.ai.work.WorkScheduler
import com.scamshield.engine.Analyzer
import com.scamshield.engine.Indicator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

enum class Answered { SENT, LATER, FAILED }
data class OpinionState(val busy: Boolean = false, val left: Int? = null, val failed: OpinionResult.Failed? = null)
sealed interface ResultState { data object Loading : ResultState; data object Gone : ResultState; data class Ready(val scan: Scan) : ResultState }

@HiltViewModel
class ResultViewModel @Inject constructor(h: SavedStateHandle, private val repo: ScanRepository, private val reports: ReportRepository, private val work: WorkScheduler, private val account: AccountRepository, private val store: SettingsStore, private val later: Later, private val online: Online, val engine: Analyzer) : ViewModel() {
    private val id: String = checkNotNull(h["id"])
    private val _s = MutableStateFlow<ResultState>(ResultState.Loading); val state = _s.asStateFlow()
    init { viewModelScope.launch { _s.value = repo.get(id)?.let { ResultState.Ready(it) } ?: ResultState.Gone } }
    fun toggleSave() = viewModelScope.launch { val r = _s.value as? ResultState.Ready ?: return@launch; repo.setSaved(id, !r.scan.saved); _s.value = ResultState.Ready(r.scan.copy(saved = !r.scan.saved)) }
    /** Sends the score and the answer, never what was checked. Only ever called from the buttons that say so. */
    fun answer(answer: String, done: (Answered) -> Unit) = viewModelScope.launch {
        val s = (_s.value as? ResultState.Ready)?.scan ?: return@launch
        done(if (reports.answer(s, answer)) Answered.SENT else if (online.check()) Answered.FAILED else { later.answer(s, answer); work.sendLater(); Answered.LATER })
    }
    /** True while this check waits for internet to be sent to scam.ai. */
    val waiting = later.waiting.map { id in it.opinions }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    /** Only ever called from the button that says it will be sent later. */
    fun askLater(language: String) = viewModelScope.launch { later.ask(id, language); work.sendLater(); _o.value = OpinionState() }
    fun cancelLater() = viewModelScope.launch { later.cancel(id) }
    private val _o = MutableStateFlow(OpinionState()); val opinion = _o.asStateFlow()
    /** Sends this one item to the website and on to scam.ai. Only ever called from the button that says so. */
    fun ask(language: String) = viewModelScope.launch {
        val s = (_s.value as? ResultState.Ready)?.scan ?: return@launch; if (_o.value.busy) return@launch
        _o.value = OpinionState(busy = true)
        _o.value = when (val r = account.opinion(s, language, store.settings.first().homeRegion)) {
            is OpinionResult.Done -> { val saved = (_s.value as? ResultState.Ready)?.scan?.saved ?: s.saved; _s.value = ResultState.Ready(repo.replace(s.copy(saved = saved), r.analysis)); OpinionState(left = r.left) }
            is OpinionResult.Failed -> OpinionState(failed = r)
        }
    }
    fun report(category: String, note: String, done: (Boolean) -> Unit) = viewModelScope.launch {
        val s = (_s.value as? ResultState.Ready)?.scan ?: return@launch
        val (kind, value) = when (s.type) { "url" -> "url" to s.content; "phone" -> "phone" to (s.analysis.details["e164"] ?: s.content); "qr" -> (if (s.analysis.details["qr"] == "url") "url" else "message") to s.content; else -> "message" to s.content }
        val sent = reports.submit(kind, value, category, note); done(sent)
        // Send it now, and finish even if this screen is closed meanwhile. The background job sends whatever is left, for example while offline.
        if (sent) { work.uploadReports(); withContext(NonCancellable) { reports.upload() } }
    }
}

fun open(ctx: Context, url: String) { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) { } }
fun dial(ctx: Context, n: String) { try { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$n"))) } catch (_: ActivityNotFoundException) { } }

@Composable
fun signalName(k: String) = stringResource(when (k) { "language" -> R.string.sig_language; "rules" -> R.string.sig_rules; "link" -> R.string.sig_link; "scamai" -> R.string.sig_scamai; else -> R.string.sig_number })

/** Whole points per part that always add up to the score shown, giving spare points to the largest remainders. */
fun wholePoints(parts: List<Double>, score: Int): List<Int> {
    val sum = parts.sum(); if (sum <= 0) return parts.map { 0 }
    val exact = parts.map { it / sum * score }; val out = exact.map { it.toInt() }.toMutableList()
    exact.indices.sortedByDescending { exact[it] - out[it] }.take(score - out.sum()).forEach { out[it]++ }
    return out
}

@Composable
fun Legend(parts: List<Pair<String, Double>>, score: Int) { val t = segmentTints(); val points = wholePoints(parts.map { it.second }, score); Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { parts.forEachIndexed { i, (k, _) -> if (points[i] > 0) Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(14.dp).clip(MaterialTheme.shapes.extraSmall).background(t[i % t.size])); Text(signalName(k), Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium); Text("+${points[i]}", style = MaterialTheme.typography.titleSmall) } } } }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ResultScreen(onBack: () -> Unit, onHelp: () -> Unit, onAccount: () -> Unit, vm: ResultViewModel = hiltViewModel(), onScan: (String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle(); val ctx = LocalContext.current; val d = vm.engine.d; val lg = lang
    var reporting by remember { mutableStateOf(false) }; var opening by remember { mutableStateOf(false) }; var sent by remember { mutableStateOf<Boolean?>(null) }
    Page(stringResource(R.string.result), onBack) {
        val r = when (val x = state) { ResultState.Loading -> { SkeletonResult(); return@Page }; ResultState.Gone -> { Empty(Icons.Rounded.SearchOff, stringResource(R.string.gone), stringResource(R.string.gone_body), R.drawable.art_robot) { BigButton(stringResource(R.string.scan_now), { onScan("message") }) }; return@Page }; is ResultState.Ready -> x.scan }
        val a = r.analysis; val color = shield.level(a.level); val levelName = d.levels.getValue(a.level).show(); val parts = a.contributions.toList()

        val told = a.verdict?.let { d.verdicts[it] }
        if (told != null) Told(told, a, r, ctx, d)
        else {
        // The number counts up once. A risky result is also felt, for someone who is not looking closely.
        var seen by rememberSaveable { mutableStateOf(false) }; val haptic = LocalHapticFeedback.current; val counted by animateIntAsState(if (seen) a.score else 0, tween(650), label = "score")
        LaunchedEffect(Unit) { if (!seen) { seen = true; if (a.level == "high" || a.level == "critical") haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
        Panel(border = color.copy(alpha = .55f)) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(color.copy(alpha = .16f)), Alignment.Center) { Icon(levelIcon(a.level), null, Modifier.size(44.dp), color) }
            Text(levelName, Modifier.padding(top = 10.dp).testTag("level"), color = color, textAlign = TextAlign.Center, style = MaterialTheme.typography.displayMedium)
            if (a.category != "none") Text(d.categories[a.category]?.show().orEmpty(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.padding(top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) { Text("$counted", Modifier.testTag("score"), style = MaterialTheme.typography.displayLarge); Text(stringResource(R.string.out_of), Modifier.padding(start = 8.dp, bottom = 11.dp), color = shield.soft, style = MaterialTheme.typography.titleMedium) }
            ScoreBar(a.score, parts, d.thresholds, stringResource(R.string.score_desc, a.score, levelName))
            if (parts.size > 1) { Spacer(Modifier.height(10.dp)); Legend(parts, a.score) }
        } }
        Text(stringResource(if (a.basis == "confirmed") R.string.basis_confirmed else if (a.level == "low") R.string.basis_low else R.string.basis_model), Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodyLarge)
        }
        scamAiNote(a.details["scamai"])?.let { Notice(stringResource(it), shield.cyan, Icons.Rounded.TravelExplore, Modifier.padding(top = 12.dp).testTag("scamai_note")) }

        if (a.level == "high" || a.level == "critical") { Spacer(Modifier.height(18.dp)); Panel(color = shield.critical.copy(alpha = .13f), border = shield.critical.copy(alpha = .6f)) { Text(stringResource(R.string.paid_title), style = MaterialTheme.typography.titleMedium); Soft(stringResource(R.string.paid_body), Modifier.padding(top = 4.dp, bottom = 12.dp)); BigButton(stringResource(R.string.call_997), { dial(ctx, d.emergency.hotline.number) }, icon = Icons.Rounded.Phone, color = shield.danger, onColor = shield.onElectric); TextButton(onHelp) { Text(stringResource(R.string.all_steps), color = shield.text, style = MaterialTheme.typography.labelLarge) } } }

        Heading(stringResource(when (r.type) { "message" -> R.string.sec_message; "phone" -> R.string.sec_phone; "qr" -> R.string.sec_qr; else -> R.string.sec_url }))
        Evidence(if (r.type == "phone") a.details["display"] ?: r.content else r.content, a.highlights, color, mono = r.type != "message")
        if (r.type == "url" || a.details["qr"] == "url") a.details["domain"]?.takeIf { it.isNotEmpty() }?.let { Text(stringResource(R.string.real_domain, it), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall) }
        if (r.type == "phone") a.details["country"]?.takeIf { it.isNotEmpty() }?.let { Text(stringResource(R.string.phone_where, it, stringResource(kindName(a.details["kind"]))), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall) }
        if (a.details["qr"] == "payment") PaymentFacts(a.details)

        Group(R.string.g_confirmed, R.string.g_confirmed_b, a.indicators.filter { it.status == "confirmed" }, Icons.Rounded.GppBad, shield.confirmed, r.type)
        Group(R.string.g_signs, null, a.indicators.filter { it.status == "suspicion" }.sortedByDescending { if (it.source == "model") .8 else it.weight }, Icons.Rounded.Flag, color, r.type)
        Group(R.string.g_community, R.string.g_community_b, a.indicators.filter { it.status == "unverified" }, Icons.Rounded.Groups, shield.caution, r.type)
        Group(R.string.g_info, null, a.indicators.filter { it.status == "info" }, Icons.Rounded.Info, shield.cyan, r.type)

        Heading(stringResource(R.string.what_to_do)); Panel(padding = 14.dp) { a.actions.filter { it != "already_paid" }.forEach { d.actions[it]?.let { t -> Row(Modifier.padding(vertical = 7.dp)) { Icon(Icons.Rounded.Check, null, Modifier.padding(top = 2.dp).size(20.dp), shield.cyan); Text(t.show(), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge) } } } }
        Heading(stringResource(R.string.check_yourself)); d.emergency.links.filter { l -> when (r.type) { "phone" -> l.id == "semakmule" && a.details["region"] in setOf("MY", "", null); else -> l.id != "interpol" } }.forEach { l -> Row2(Icons.Rounded.OpenInNew, l.name, l.what.show(), onClick = { open(ctx, l.url) }) }

        SecondOpinion(r, vm, onAccount)
        if (r.type != "qr" && told == null) WasRight(a.level) { answer, done -> vm.answer(answer, done) }
        Spacer(Modifier.height(24.dp)); val clip = LocalClipboardManager.current; var copied by remember { mutableStateOf(false) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(stringResource(if (r.saved) R.string.saved else R.string.save), { vm.toggleSave() }, Modifier.testTag("save"), if (r.saved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd)
            QuietButton(stringResource(R.string.share), { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(ctx, r, vm.engine, lg)), null)) }, icon = Icons.Rounded.Share)
            if (a.level == "high" || a.level == "critical") QuietButton(stringResource(R.string.warn_family), { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, familyText(ctx, r, vm.engine, lg)), null)) }, Modifier.testTag("warn_family"), Icons.Rounded.Groups)
            QuietButton(stringResource(R.string.copy_summary), { clip.setText(AnnotatedString(summaryText(ctx, r, vm.engine, lg))); copied = true }, Modifier.testTag("copy"), Icons.Rounded.ContentCopy)
            QuietButton(stringResource(R.string.report), { reporting = true }, Modifier.testTag("report"), Icons.Rounded.Campaign)
            if (r.type == "url" || a.details["qr"] == "url") QuietButton(stringResource(R.string.open_link), { opening = true }, icon = Icons.Rounded.OpenInNew)
        }
        if (copied) Done(stringResource(R.string.copied), Modifier.testTag("copied"))
        sent?.let { ok -> Done(stringResource(if (ok) R.string.report_sent else R.string.report_local)) }
        Text(if (a.level == "low") stringResource(R.string.meta_plain, stringResource(originName(r.origin)), a.modelVersion, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.createdAt))) else stringResource(R.string.meta, d.confidence.getValue(a.confidence).show(), stringResource(originName(r.origin)), a.modelVersion, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.createdAt))), Modifier.padding(top = 24.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall)

        if (opening) Confirm(stringResource(R.string.open_title), stringResource(if (a.level == "low") R.string.open_low else R.string.open_high, a.details["host"].orEmpty()), stringResource(R.string.open_anyway), { open(ctx, if ("://" in r.content) r.content.trim() else "https://${r.content.trim()}") }, { opening = false })
        if (reporting) ModalBottomSheet({ reporting = false }, containerColor = shield.panel, contentColor = shield.text) { ReportSheet(vm, a.category) { sent = it; reporting = false } }
    }
}

/** For what cannot be judged: a language the app does not read, or a number nobody has listed. Words in place of a number that would look like good news. */
@Composable
private fun Told(v: com.scamshield.engine.Verdict, a: com.scamshield.engine.Analysis, r: Scan, ctx: Context, d: com.scamshield.engine.DetectionData) {
    Panel(Modifier.testTag("told"), border = shield.cyan.copy(alpha = .55f)) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(when (a.verdict) { "unread" -> Icons.Rounded.Translate; "official" -> Icons.Rounded.VerifiedUser; else -> Icons.Rounded.QuestionMark }, null, Modifier.size(52.dp), shield.cyan)
        Text(v.title.show(), Modifier.padding(top = 10.dp).testTag("level"), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
        Text(v.body.show(), Modifier.padding(top = 8.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        if (a.verdict == "no_record" && a.details["region"] in setOf("MY", "", null)) { Spacer(Modifier.height(16.dp)); BigButton(stringResource(R.string.mule_open), { open(ctx, d.emergency.links.first { it.id == "semakmule" }.url) }, Modifier.testTag("mule_open"), Icons.Rounded.OpenInNew); Soft(stringResource(R.string.mule_note), Modifier.padding(top = 8.dp)) }
        if (a.verdict == "official") { Spacer(Modifier.height(16.dp)); BigButton(stringResource(R.string.dial_it, a.details["display"] ?: r.content), { dial(ctx, a.details["display"] ?: r.content) }, icon = Icons.Rounded.Phone) }
    } }
}

private fun kindName(k: String?) = when (k) { "mobile" -> R.string.k_mobile; "landline" -> R.string.k_land; "landline_or_mobile" -> R.string.k_either; "toll_free" -> R.string.k_free; "premium" -> R.string.k_premium; "voip" -> R.string.k_voip; "short_code" -> R.string.k_short; else -> R.string.k_unknown }
fun originName(o: Origin) = when (o) { Origin.DEVICE -> R.string.on_phone; Origin.GUARD -> R.string.by_guard; Origin.SERVER -> R.string.on_server }
/** Says plainly whether scam.ai took part, so a missing check never looks like a clean one. */
private fun scamAiNote(state: String?) = when (state) { null, "not_applicable" -> null; "not_set_up" -> R.string.sa_off; "limit", "no_credit" -> R.string.sa_limit; "failed" -> R.string.sa_failed; else -> R.string.sa_done }

@Composable
private fun PaymentFacts(f: Map<String, String>) = Panel(Modifier.padding(top = 12.dp), padding = 14.dp) {
    listOf(R.string.pay_to to f["name"], R.string.pay_city to f["city"], R.string.pay_amount to f["amount"]).forEach { (l, v) -> Row(Modifier.padding(vertical = 4.dp)) { Text(stringResource(l), Modifier.weight(1f), color = shield.soft, style = MaterialTheme.typography.bodyMedium); Text(v?.ifBlank { null } ?: stringResource(R.string.not_given), Modifier.weight(1.4f), style = MaterialTheme.typography.titleSmall) } }
}

@Composable
private fun Group(title: Int, sub: Int?, items: List<Indicator>, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, type: String) {
    if (items.isEmpty()) return
    Heading(stringResource(title)); if (sub != null) Soft(stringResource(sub), Modifier.padding(bottom = 10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { items.forEach { i -> Row(Modifier.testTag("ind_${i.id}")) { Icon(icon, null, Modifier.padding(top = 1.dp).size(22.dp), tint); Column(Modifier.padding(start = 14.dp)) {
        Text(i.title.show(), style = MaterialTheme.typography.titleMedium)
        if (type == "message" && i.source in setOf("rule", "url") && i.evidence.isNotBlank()) Text("“${i.evidence}”", Modifier.padding(vertical = 3.dp), color = tint, style = MaterialTheme.typography.bodyMedium)
        Soft(i.why.show()) } } } }
}

@Composable
fun Done(text: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().padding(top = 14.dp).clip(MaterialTheme.shapes.medium).background(shield.cyan.copy(alpha = .13f)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) { SuccessCheck(22.dp); Spacer(Modifier.width(10.dp)); Text(text, style = MaterialTheme.typography.bodyMedium) }

/** The same question as on the website. Nothing leaves the phone until a button is pressed, and the text above it says what does. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WasRight(level: String, send: (String, (Answered) -> Unit) -> Unit) {
    var state by remember { mutableStateOf<Answered?>(null) }; var busy by remember { mutableStateOf(false) }
    val press: (String) -> Unit = { a -> if (!busy) { busy = true; send(a) { state = it; busy = false } } }
    Heading(stringResource(R.string.was_right))
    if (state == Answered.LATER) { Done(stringResource(R.string.right_later), Modifier.testTag("right_later")); return }
    if (state == Answered.SENT) { Done(stringResource(R.string.right_thanks), Modifier.testTag("right_thanks")); return }
    Soft(stringResource(R.string.was_right_b), Modifier.padding(bottom = 10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        QuietButton(stringResource(R.string.right_yes), { press("right") }, Modifier.testTag("right_yes"), enabled = !busy)
        if (level != "low") QuietButton(stringResource(R.string.right_high), { press("too_high") }, enabled = !busy)
        if (level != "critical") QuietButton(stringResource(R.string.right_low), { press("too_low") }, enabled = !busy)
    }
    if (state == Answered.FAILED) Notice(stringResource(R.string.right_failed), modifier = Modifier.padding(top = 10.dp).testTag("right_failed"), icon = Icons.Rounded.CloudOff)
}

/** What can be passed on without passing on the message itself. */
/** A warning to pass on. It names the kind of scam and its signs, and never holds the message, the link or the number itself. */
fun familyText(ctx: Context, s: Scan, e: Analyzer, lg: String): String = buildString {
    val a = s.analysis; val kind = if (a.category == "none") "" else e.d.categories[a.category]?.get(lg).orEmpty()
    appendLine(if (kind.isEmpty()) ctx.getString(R.string.warn_head) else ctx.getString(R.string.warn_head_kind, kind)); appendLine()
    a.indicators.filter { it.status == "suspicion" && it.source != "model" }.sortedByDescending { it.weight }.take(3).forEach { appendLine("- ${it.title.get(lg)}") }
    appendLine(); appendLine(ctx.getString(R.string.warn_do)); append(ctx.getString(R.string.warn_site, com.scamshield.ai.BuildConfig.SITE_URL))
}

fun summaryText(ctx: Context, s: Scan, e: Analyzer, lg: String): String = buildString {
    val a = s.analysis
    appendLine(a.verdict?.let { v -> ctx.getString(R.string.share_told, e.d.verdicts[v]?.title?.get(lg).orEmpty()) } ?: ctx.getString(R.string.share_head, e.d.levels.getValue(a.level).get(lg), a.score)); if (a.category != "none") appendLine(e.d.categories[a.category]?.get(lg).orEmpty())
    a.indicators.filter { it.status != "info" }.take(6).forEach { appendLine("- ${it.title.get(lg)}") }
    append(a.verdict?.let { v -> e.d.verdicts[v]?.body?.get(lg) } ?: ctx.getString(if (a.level == "low") R.string.basis_low else R.string.share_foot))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportSheet(vm: ResultViewModel, initial: String, done: (Boolean) -> Unit) {
    val cats = vm.engine.d.categories.filterKeys { it !in setOf("none", "phone", "payment_qr") }; var cat by remember { mutableStateOf(if (initial in cats) initial else "general") }; var note by remember { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
        Text(stringResource(R.string.report_title), style = MaterialTheme.typography.headlineMedium); Soft(stringResource(R.string.report_body), Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.report_type), Modifier.padding(top = 10.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { cats.forEach { (k, v) -> Chip(v.show(), cat == k) { cat = k } } }
        Spacer(Modifier.height(14.dp)); Field(note, { note = it.take(500) }, stringResource(R.string.report_note), minLines = 3); Spacer(Modifier.height(16.dp))
        BigButton(stringResource(R.string.report_send), { vm.report(cat, note, done) }, Modifier.testTag("report_send"), Icons.Rounded.Campaign)
    }
}

fun shareText(ctx: Context, s: Scan, e: Analyzer, lg: String): String = buildString {
    val a = s.analysis
    appendLine(a.verdict?.let { v -> ctx.getString(R.string.share_told, e.d.verdicts[v]?.title?.get(lg).orEmpty()) } ?: ctx.getString(R.string.share_head, e.d.levels.getValue(a.level).get(lg), a.score)); if (a.category != "none") appendLine(e.d.categories[a.category]?.get(lg).orEmpty()); appendLine()
    // Break links so nobody taps a scam link inside a warning
    appendLine("\"" + s.content.take(400).replace("://", "[:]//").replace(Regex("(?<=[A-Za-z0-9])\\.(?=[A-Za-z]{2,})"), "[.]") + "\""); appendLine()
    a.indicators.filter { it.status != "info" }.take(5).forEach { appendLine("- ${it.title.get(lg)}") }; appendLine(); append(ctx.getString(R.string.share_foot))
}

/**
 * For one result made on this phone. Live protection's own finds are left out, because the app promises that they never leave the phone,
 * and so are QR codes, which can hold a password.
 */
@Composable
private fun SecondOpinion(r: Scan, vm: ResultViewModel, onAccount: () -> Unit, me: AccountViewModel = hiltViewModel()) {
    val o by vm.opinion.collectAsStateWithLifecycle(); val st by me.state.collectAsStateWithLifecycle(); val lg = lang
    val left = o.left; if (left != null) { Done(if (st?.member?.admin == true) stringResource(R.string.op_done_admin) else stringResource(R.string.op_done, left), Modifier.testTag("opinion_done")); return }
    if (r.origin != Origin.DEVICE || r.type !in setOf("message", "url", "phone")) return
    val known = st ?: return; val m = known.member
    Heading(stringResource(R.string.op_title))
    val later by vm.waiting.collectAsStateWithLifecycle()
    if (later) { Notice(stringResource(R.string.op_waiting), modifier = Modifier.testTag("opinion_waiting"), icon = Icons.Rounded.Schedule); Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.op_cancel), { vm.cancelLater() }, Modifier.testTag("opinion_cancel"), Icons.Rounded.Close); return }
    if (m == null) { Soft(stringResource(R.string.op_need), Modifier.padding(bottom = 10.dp)); QuietButton(stringResource(R.string.acc_sign_in), onAccount, Modifier.testTag("opinion_sign_in"), Icons.Rounded.AccountCircle) }
    else {
        Soft(stringResource(R.string.op_sends)); Text(leftText(m), Modifier.padding(top = 6.dp, bottom = 10.dp), style = MaterialTheme.typography.titleSmall)
        QuietButton(stringResource(if (o.busy) R.string.op_asking else R.string.op_ask), { vm.ask(lg) }, Modifier.testTag("opinion_ask"), Icons.Rounded.TravelExplore, enabled = !o.busy && m.left > 0)
    }
    if (o.failed == OpinionResult.Failed.OFFLINE && !later) { Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.op_later), { vm.askLater(lg) }, Modifier.testTag("opinion_later"), Icons.Rounded.Schedule) }
    o.failed?.let { Notice(stringResource(when (it) { OpinionResult.Failed.SIGNED_OUT -> R.string.acc_e_out; OpinionResult.Failed.USED_UP -> R.string.op_used; OpinionResult.Failed.WAIT -> R.string.op_wait; OpinionResult.Failed.NO_ANSWER -> R.string.op_no_answer; OpinionResult.Failed.OFFLINE -> R.string.op_offline }), modifier = Modifier.padding(top = 10.dp).testTag("opinion_failed"), icon = Icons.Rounded.CloudOff) }
}
