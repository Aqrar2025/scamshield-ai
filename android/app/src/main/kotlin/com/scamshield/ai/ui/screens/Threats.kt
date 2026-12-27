package com.scamshield.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.scamshield.engine.Analyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

data class ThreatState(val lists: Map<OfficialList, SourceInfo> = emptyMap(), val newest: List<AlertEntity> = emptyList(), val syncing: Boolean = false, val failed: Set<OfficialList> = emptySet(), val q: String = "", val hits: List<AlertEntity>? = null)

@HiltViewModel
class ThreatsViewModel @Inject constructor(private val intel: IntelRepository, val engine: Analyzer) : ViewModel() {
    private val m = MutableStateFlow(ThreatState())
    val state = combine(m, intel.sources, intel.newest(8)) { s, l, n -> s.copy(lists = l, newest = n) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThreatState())
    fun sync() = viewModelScope.launch {
        m.update { it.copy(syncing = true, failed = emptySet()) }
        val bad = OfficialList.entries.filterNot { l -> try { intel.sync(l); true } catch (_: IOException) { false } catch (_: HttpException) { false } catch (_: SerializationException) { false } }
        m.update { it.copy(syncing = false, failed = bad.toSet()) }
    }
    fun search(q: String) { m.update { it.copy(q = q) }; viewModelScope.launch { val r = if (q.trim().length < 3) null else intel.search(q); m.update { if (it.q == q) it.copy(hits = r) else it } } }
}

/** Only what Malaysian authorities publish. No user reports and no AI output on this screen. */
@Composable
fun ThreatsScreen(vm: ThreatsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle(); val ctx = LocalContext.current; val d = vm.engine.d
    Body(Modifier.background(shield.ink).statusBarsPadding()) {
        Text(stringResource(R.string.threats_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium); Soft(stringResource(R.string.threats_sub), Modifier.padding(top = 4.dp, bottom = 16.dp))
        Panel(border = shield.cyan.copy(alpha = .5f)) {
            OfficialList.entries.forEach { l -> val i = s.lists[l]
                Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).testTag("list_$l"), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AccountBalance, null, Modifier.size(26.dp), shield.cyan)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(l.source, style = MaterialTheme.typography.titleMedium); Text(stringResource(if (l == OfficialList.BNM) R.string.list_bnm else R.string.list_sc), color = shield.soft, style = MaterialTheme.typography.bodySmall)
                        Text(if (l in s.failed) stringResource(R.string.list_error) else if (i == null) stringResource(R.string.list_none) else stringResource(R.string.list_have, i.names, ago(i.fetchedAt)), color = if (l in s.failed) shield.caution else shield.text, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            if (s.lists.isEmpty()) BigButton(stringResource(R.string.list_get), { vm.sync() }, Modifier.testTag("list_sync"), Icons.Rounded.Download, busy = s.syncing) else QuietButton(stringResource(if (s.syncing) R.string.list_updating else R.string.list_update), { vm.sync() }, Modifier.fillMaxWidth().testTag("list_sync"), Icons.Rounded.Refresh, !s.syncing)
        }
        if (s.lists.isNotEmpty()) {
            Heading(stringResource(R.string.list_search_title)); Field(s.q, vm::search, stringResource(R.string.list_search), Modifier.testTag("list_search"))
            s.hits?.let { h -> if (h.isEmpty()) Soft(stringResource(R.string.list_nohit), Modifier.padding(top = 10.dp)) else h.take(30).forEach { Entry(it) } }
            if (s.hits == null && s.newest.isNotEmpty()) { Heading(stringResource(R.string.list_newest)); s.newest.forEach { Entry(it) } }
        }
        Heading(stringResource(R.string.authorities)); Row2(Icons.Rounded.Phone, d.emergency.hotline.name, stringResource(R.string.nsrc_b), shield.critical, { dial(ctx, d.emergency.hotline.number) })
        d.emergency.links.forEach { l -> Row2(Icons.Rounded.OpenInNew, l.name, l.what.show(), onClick = { open(ctx, l.url) }) }
        Text(stringResource(R.string.list_credit), Modifier.padding(top = 16.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Entry(a: AlertEntity) = Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    Text(a.name, style = MaterialTheme.typography.titleSmall)
    Text(listOf(a.website, listOf(a.source, a.addedOn).filter { it.isNotBlank() }.joinToString(", ")).filter { it.isNotBlank() }.joinToString("\n"), color = shield.soft, style = MaterialTheme.typography.bodySmall)
}
