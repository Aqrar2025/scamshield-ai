package com.scamshield.ai.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.Count
import com.scamshield.ai.data.remote.Overview
import com.scamshield.ai.data.remote.Trends
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

enum class Load { NONE, LOADING, READY, OFFLINE }
data class ThreatState(val count: Int = 0, val last: Long? = null, val syncing: Boolean = false, val syncError: Boolean = false, val q: String = "", val hits: List<AlertEntity>? = null, val server: Load = Load.NONE, val overview: Overview? = null, val trends: Trends? = null, val levels: Map<String, Int> = emptyMap(), val cats: List<CategoryCount> = emptyList())

@HiltViewModel
class ThreatsViewModel @Inject constructor(private val intel: IntelRepository, scans: ScanRepository, store: SettingsStore, val engine: Analyzer) : ViewModel() {
    private val m = MutableStateFlow(ThreatState())
    val state = combine(m, intel.count, intel.lastFetch, scans.levels, scans.categories) { s, c, l, lv, ct -> s.copy(count = c, last = l, levels = lv, cats = ct) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThreatState())
    init { viewModelScope.launch { store.settings.map { it.cloudUrl + it.edgeUrl + it.mode }.distinctUntilChanged().collect { load() } } }
    fun load() = viewModelScope.launch {
        m.update { it.copy(server = Load.LOADING) }
        try { val o = intel.overview(); if (o == null) m.update { it.copy(server = Load.NONE) } else { val t = intel.trends(); m.update { it.copy(server = Load.READY, overview = o, trends = t) } } }
        catch (_: IOException) { off() } catch (_: HttpException) { off() } catch (_: SerializationException) { off() }
    }
    private fun off() = m.update { it.copy(server = Load.OFFLINE) }
    fun sync() = viewModelScope.launch { m.update { it.copy(syncing = true, syncError = false) }; val ok = try { intel.syncBnm(); true } catch (_: IOException) { false } catch (_: HttpException) { false } catch (_: SerializationException) { false }; m.update { it.copy(syncing = false, syncError = !ok) } }
    fun search(q: String) { m.update { it.copy(q = q) }; viewModelScope.launch { val r = if (q.trim().length < 3) null else intel.search(q); m.update { if (it.q == q) it.copy(hits = r) else it } } }
}

/** Three kinds of evidence, never mixed: official lists, unverified user reports, and model output. */
@Composable
fun ThreatsScreen(vm: ThreatsViewModel = hiltViewModel(), onServer: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); val ctx = LocalContext.current; val d = vm.engine.d
    val cat: @Composable (String) -> String = { d.categories[it]?.show() ?: it }
    Body(Modifier.background(shield.ink).statusBarsPadding()) {
        Text(stringResource(R.string.threats_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium); Soft(stringResource(R.string.threats_sub), Modifier.padding(top = 4.dp))

        Heading(stringResource(R.string.official)); Panel(border = shield.cyan.copy(alpha = .5f)) {
            Text(stringResource(R.string.bnm_title), style = MaterialTheme.typography.titleMedium); Soft(stringResource(R.string.bnm_body), Modifier.padding(vertical = 6.dp))
            val last = s.last
            if (last == null) Text(stringResource(R.string.bnm_none), style = MaterialTheme.typography.bodyMedium) else Text(stringResource(R.string.bnm_have, s.count, DateUtils.getRelativeTimeSpanString(last).toString()), Modifier.testTag("bnm_count"), style = MaterialTheme.typography.titleSmall)
            if (s.syncError) Notice(stringResource(R.string.bnm_error), icon = Icons.Rounded.CloudOff, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(12.dp)); BigButton(stringResource(if (last == null) R.string.bnm_get else R.string.bnm_update), { vm.sync() }, Modifier.testTag("bnm_sync"), Icons.Rounded.Download, busy = s.syncing)
            if (last != null) { Spacer(Modifier.height(14.dp)); Field(s.q, vm::search, stringResource(R.string.bnm_search)); s.hits?.let { h ->
                if (h.isEmpty()) Soft(stringResource(R.string.bnm_nohit), Modifier.padding(top = 10.dp)) else h.take(20).forEach { a -> Column(Modifier.padding(vertical = 8.dp)) { Text(a.name, style = MaterialTheme.typography.titleSmall); Text(listOf(a.website, a.addedOn).filter { it.isNotBlank() }.joinToString("\n"), color = shield.soft, style = MaterialTheme.typography.bodySmall) } } } }
        }
        d.emergency.links.forEach { l -> Row2(Icons.Rounded.OpenInNew, l.name, l.what.show(), onClick = { open(ctx, l.url) }) }

        val o = s.overview
        Heading(stringResource(R.string.community)); Notice(stringResource(R.string.community_note), icon = Icons.Rounded.Groups); Spacer(Modifier.height(10.dp))
        when {
            s.server == Load.LOADING -> LinearProgressIndicator(Modifier.fillMaxWidth(), shield.electric, shield.raised)
            s.server == Load.NONE -> { Soft(stringResource(R.string.need_server)); Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.set_server), onServer, icon = Icons.Rounded.Dns) }
            s.server == Load.OFFLINE -> { Notice(stringResource(R.string.server_off), icon = Icons.Rounded.CloudOff); Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.retry), { vm.load() }, icon = Icons.Rounded.Refresh) }
            o != null -> Panel { if (o.demo) Notice(stringResource(R.string.demo_data), icon = Icons.Rounded.Science, modifier = Modifier.padding(bottom = 12.dp)); if (o.community.total == 0) Soft(stringResource(R.string.no_reports)) else { Text(stringResource(R.string.n_reports, o.community.total), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp)); BarList(o.community.byCategory.take(6).map { cat(it.key) to it.count }, shield.caution)
                Text(stringResource(R.string.by_state), Modifier.padding(top = 18.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall); if (o.community.byRegion.isEmpty()) Soft(stringResource(R.string.region_hidden, o.community.minGroup)) else { BarList(o.community.byRegion.take(8).map { it.key to it.count }, shield.caution); Text(stringResource(R.string.region_hidden, o.community.minGroup), Modifier.padding(top = 10.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall) } } }
        }

        Heading(stringResource(R.string.predictions)); Soft(stringResource(R.string.predictions_note), Modifier.padding(bottom = 10.dp))
        if (o != null && s.server == Load.READY && o.model.total > 0) { Panel { if (o.demo) Notice(stringResource(R.string.demo_data), icon = Icons.Rounded.Science, modifier = Modifier.padding(bottom = 12.dp)); Text(stringResource(R.string.n_model, o.model.total), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp)); BarList(o.model.byCategory.take(6).map { cat(it.key) to it.count }, shield.electric) }; s.trends?.let { Spacer(Modifier.height(12.dp)); TrendChart(it) }; Spacer(Modifier.height(12.dp)) }
        Panel { Text(stringResource(R.string.this_phone), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp)); if (s.levels.isEmpty()) Soft(stringResource(R.string.no_saved)) else { LevelStrip(s.levels, d.levels.mapValues { it.value.show() }); if (s.cats.isNotEmpty()) { Spacer(Modifier.height(14.dp)); BarList(s.cats.take(5).map { cat(it.category) to it.n }, shield.electric) } } }
    }
}

@Composable
private fun TrendChart(t: Trends) {
    val c = shield; val max = t.series.maxOfOrNull { it.model + it.community }?.coerceAtLeast(1) ?: 1; val total = t.series.sumOf { it.model + it.community }; val desc = stringResource(R.string.trend_desc, t.days, total, max)
    Panel { Text(stringResource(R.string.trend_title, t.days), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.trend_peak, max), color = c.soft, style = MaterialTheme.typography.bodySmall); Spacer(Modifier.height(12.dp))
        Canvas(Modifier.fillMaxWidth().height(110.dp).clearAndSetSemantics { contentDescription = desc }) {
            val n = t.series.size.coerceAtLeast(1); val gap = 2.dp.toPx(); val w = (size.width - gap * (n - 1)) / n
            t.series.forEachIndexed { i, p -> val x = i * (w + gap); val a = size.height * p.model / max; val b = size.height * p.community / max; val r = CornerRadius(minOf(w / 3, 4.dp.toPx()))
                if (a > 0) drawRoundRect(c.electric, Offset(x, size.height - a), Size(w, a), r); if (b > 0) drawRoundRect(c.caution, Offset(x, size.height - a - b - if (a > 0) gap else 0f), Size(w, b), r); if (a + b == 0f) drawRect(c.raised, Offset(x, size.height - 2.dp.toPx()), Size(w, 2.dp.toPx())) } }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) { listOf(t.series.firstOrNull(), t.series.lastOrNull()).forEach { Text(it?.date.orEmpty(), color = c.soft, style = MaterialTheme.typography.labelSmall) } }
        Spacer(Modifier.height(8.dp)); listOf(c.electric to R.string.predictions, c.caution to R.string.community).forEach { (k, l) -> Row(Modifier.padding(vertical = 2.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Box(Modifier.size(12.dp).background(k, MaterialTheme.shapes.extraSmall)); Text(stringResource(l), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall) } }
    }
}
