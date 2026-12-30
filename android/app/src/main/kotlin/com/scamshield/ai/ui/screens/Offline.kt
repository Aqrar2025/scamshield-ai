package com.scamshield.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.OfficialList
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.DetectionAssets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class OfflineState(val online: Boolean = true, val rules: RulesState = RulesState(), val lists: Map<OfficialList, SourceInfo> = emptyMap(), val opinions: Int = 0, val answers: Int = 0, val reports: Int = 0, val busy: Boolean = false, /** null until the button was pressed */ val worked: Boolean? = null)

@HiltViewModel
class OfflineViewModel @Inject constructor(online: Online, private val rules: Rules, private val intel: IntelRepository, later: Later, reports: ReportRepository) : ViewModel() {
    private val run = MutableStateFlow(false to null as Boolean?)
    private val waits = combine(later.waiting, reports.all) { w, r -> Triple(w.opinions.size, w.answers.size, r.count { it.state == "QUEUED" }) }
    val state = combine(online.now, rules.state, intel.sources, waits, run) { o, r, l, w, (busy, worked) -> OfflineState(o, r, l, w.first, w.second, w.third, busy, worked) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OfflineState())
    /** Everything that checks can use without internet, in one go. */
    fun refresh() = viewModelScope.launch {
        if (run.value.first) return@launch
        run.value = true to null
        var ok = rules.update()
        for (l in OfficialList.entries) try { intel.sync(l) } catch (_: IOException) { ok = false } catch (_: HttpException) { ok = false } catch (_: SerializationException) { ok = false }
        run.value = false to ok
    }
}

/** 2026123001 is the first change made on 30 December 2026. */
private fun date(revision: Int): String = runCatching { LocalDate.parse("${revision / 100}", DateTimeFormatter.BASIC_ISO_DATE).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault("$revision")
private const val OLD = 7 * 24 * 3600_000L

/** What works without internet, how fresh it is, and what is waiting. It says only what is true right now. */
@Composable
fun OfflineScreen(onBack: () -> Unit, onGuide: () -> Unit, onPractice: () -> Unit, onHelp: () -> Unit, vm: OfflineViewModel = hiltViewModel()) = Page(stringResource(R.string.off_title), onBack) {
    val s by vm.state.collectAsStateWithLifecycle(); val now = System.currentTimeMillis()
    Panel(border = if (s.online) null else shield.caution, padding = 14.dp, modifier = Modifier.testTag("off_status")) { Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (s.online) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null, Modifier.size(28.dp), if (s.online) shield.cyan else shield.caution)
        Column(Modifier.padding(start = 14.dp)) { Text(stringResource(if (s.online) R.string.off_have else R.string.off_none), style = MaterialTheme.typography.titleMedium); Soft(stringResource(if (s.online) R.string.off_have_b else R.string.off_none_b)) }
    } }

    Heading(stringResource(R.string.off_kept)); Panel(padding = 14.dp) {
        Fresh(stringResource(R.string.off_rules), stringResource(R.string.off_rules_date, date(s.rules.inUse)) + if (s.rules.ready > 0) "\n" + stringResource(R.string.off_rules_ready) else "", false, "off_rules")
        OfficialList.entries.forEach { l -> val i = s.lists[l]; Fresh(l.source, if (i == null) stringResource(R.string.list_none) else stringResource(R.string.list_have, i.names, ago(i.fetchedAt)), i == null || now - i.fetchedAt > OLD, "off_$l") }
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(if (s.busy) R.string.list_updating else R.string.off_update), { vm.refresh() }, Modifier.testTag("off_update"), Icons.Rounded.Download, busy = s.busy)
        if (!s.online) Soft(stringResource(R.string.off_update_wait), Modifier.padding(top = 10.dp))
        else s.worked?.let { if (it) Done(stringResource(R.string.off_updated), Modifier.testTag("off_updated")) else Notice(stringResource(R.string.off_failed), modifier = Modifier.padding(top = 10.dp).testTag("off_failed"), icon = Icons.Rounded.CloudOff) }
    }

    StrongPart(s.online)

    Heading(stringResource(R.string.off_works)); Panel(padding = 14.dp) {
        listOf(R.string.off_w1, R.string.off_w2, R.string.off_w3, R.string.off_w4).forEach { Row(Modifier.padding(vertical = 7.dp)) { Icon(Icons.Rounded.Check, null, Modifier.padding(top = 2.dp).size(20.dp), shield.cyan); Text(stringResource(it), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge) } }
        Row2(Icons.Rounded.MenuBook, stringResource(R.string.guide_title), stringResource(R.string.guide_card), onClick = onGuide) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
        Row2(Icons.Rounded.School, stringResource(R.string.pr_title), stringResource(R.string.pr_card), onClick = onPractice) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
        Row2(Icons.Rounded.Sos, stringResource(R.string.lost_money), stringResource(R.string.off_help), onClick = onHelp) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
    }

    Heading(stringResource(R.string.off_needs)); Soft(stringResource(R.string.off_needs_b))
    val waiting = listOf(R.string.off_opinions to s.opinions, R.string.off_reports to s.reports, R.string.off_answers to s.answers).filter { it.second > 0 }
    if (waiting.isEmpty()) Text(stringResource(R.string.off_nothing), Modifier.padding(top = 10.dp).testTag("off_nothing"), style = MaterialTheme.typography.titleSmall)
    else Panel(Modifier.padding(top = 12.dp).testTag("off_waiting"), padding = 14.dp) { waiting.forEach { (l, n) -> Row(Modifier.padding(vertical = 5.dp)) { Text(stringResource(l), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Text("$n", style = MaterialTheme.typography.titleMedium) } } }
}

@Composable
private fun Fresh(name: String, text: String, old: Boolean, tag: String) = Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
    Icon(if (old) Icons.Rounded.Schedule else Icons.Rounded.CheckCircle, null, Modifier.size(26.dp), if (old) shield.caution else shield.cyan)
    Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(name, style = MaterialTheme.typography.titleMedium); Text(text, color = shield.soft, style = MaterialTheme.typography.bodyMedium) }
}

/** The same ten scams as on the website's guide. They are part of the app, so they open without internet. */
@Composable
fun GuideScreen(onBack: () -> Unit) = Page(stringResource(R.string.guide_title), onBack) {
    Soft(stringResource(R.string.guide_intro), Modifier.padding(bottom = 14.dp))
    DetectionAssets.guide.forEach { g -> Panel(Modifier.padding(bottom = 12.dp).testTag("guide_${g.id}")) {
        Text(g.name.show(), style = MaterialTheme.typography.titleLarge)
        Text("“${g.says.show()}”", Modifier.padding(vertical = 10.dp), color = shield.caution, style = MaterialTheme.typography.bodyLarge)
        Soft(g.how.show())
        Row(Modifier.padding(top = 12.dp)) { Icon(Icons.Rounded.VerifiedUser, null, Modifier.padding(top = 1.dp).size(22.dp), shield.cyan); Text(g.act.show(), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleSmall) }
    } }
}
