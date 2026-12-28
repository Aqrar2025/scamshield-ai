package com.scamshield.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HistoryState(val loaded: Boolean = false, val total: Int = 0, val items: List<Scan> = emptyList(), val query: String = "", val type: String? = null, val level: String? = null)

@HiltViewModel
class HistoryViewModel @Inject constructor(private val repo: ScanRepository, val engine: Analyzer) : ViewModel() {
    private val f = MutableStateFlow(Triple("", null as String?, null as String?))
    val state = combine(repo.history(), f) { all, (q, t, l) -> HistoryState(true, all.size, ScanRepository.filter(all, q, t, l), q, t, l) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HistoryState())
    fun query(q: String) = f.update { it.copy(first = q) }
    fun type(t: String?) = f.update { it.copy(second = if (it.second == t) null else t) }
    fun level(l: String?) = f.update { it.copy(third = if (it.third == l) null else l) }
    fun delete(id: String) = viewModelScope.launch { repo.delete(id) }
    fun deleteAll() = viewModelScope.launch { repo.deleteAll() }
}

@Composable
fun HistoryScreen(onResult: (String) -> Unit, vm: HistoryViewModel = hiltViewModel(), onScan: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); var wipe by remember { mutableStateOf(false) }; var one by remember { mutableStateOf<Scan?>(null) }
    Box(Modifier.fillMaxSize().backdrop().statusBarsPadding(), Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize(), contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 32.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.tab_history), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium); if (s.total > 0) TextButton({ wipe = true }) { Text(stringResource(R.string.delete_all), color = shield.critical, style = MaterialTheme.typography.labelLarge) } }
                if (s.total > 0) {
                    Spacer(Modifier.height(10.dp)); Field(s.query, vm::query, stringResource(R.string.search_history), Modifier.testTag("history_search"))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                        listOf("critical", "high", "caution", "low").forEach { l -> Chip(vm.engine.d.levels.getValue(l).show(), s.level == l) { vm.level(l) } }
                        listOf("message" to R.string.f_message, "url" to R.string.f_url, "qr" to R.string.f_qr, "phone" to R.string.f_phone).forEach { (t, r) -> Chip(stringResource(r), s.type == t) { vm.type(t) } }
                    }
                }
            }
            if (s.loaded && s.total == 0) item { Empty(Icons.Rounded.BookmarkBorder, stringResource(R.string.hist_empty), stringResource(R.string.hist_empty_b), R.drawable.art_robot) { BigButton(stringResource(R.string.scan_now), onScan, icon = Icons.Rounded.Search) } }
            else if (s.loaded && s.items.isEmpty()) item { Empty(Icons.Rounded.SearchOff, stringResource(R.string.no_match), stringResource(R.string.no_match_b)) }
            items(s.items, { it.id }) { x -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { ScanRow(x, vm.engine) { onResult(x.id) } }; IconButton({ one = x }) { Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.delete), tint = shield.soft) } } }
        }
    }
    if (wipe) Confirm(stringResource(R.string.wipe_title), stringResource(R.string.wipe_body), stringResource(R.string.delete_all), vm::deleteAll, { wipe = false })
    one?.let { x -> Confirm(stringResource(R.string.del_title), stringResource(R.string.del_body), stringResource(R.string.delete), { vm.delete(x.id) }, { one = null }) }
}
