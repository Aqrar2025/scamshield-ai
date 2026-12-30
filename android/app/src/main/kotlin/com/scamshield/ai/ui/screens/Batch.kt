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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.Origin
import com.scamshield.ai.data.Scan
import com.scamshield.ai.data.ScanRepository
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BatchViewModel @Inject constructor(h: SavedStateHandle, private val repo: ScanRepository, val engine: Analyzer) : ViewModel() {
    private val ids = h.get<String>("ids").orEmpty().split(",")
    private val _s = MutableStateFlow<List<Scan>?>(null); val state = _s.asStateFlow()
    init { viewModelScope.launch { _s.value = ids.mapNotNull { repo.get(it) } } }
    fun saveAll() = viewModelScope.launch { val l = _s.value ?: return@launch; l.forEach { repo.setSaved(it.id, true) }; _s.value = l.map { it.copy(saved = true) } }
}

/** Several links or numbers, riskiest first, so the one that matters is never at the bottom. */
@Composable
fun BatchScreen(onBack: () -> Unit, onResult: (String) -> Unit, vm: BatchViewModel = hiltViewModel()) {
    val list by vm.state.collectAsStateWithLifecycle(); val d = vm.engine.d
    Page(stringResource(R.string.results), onBack) {
        val l = list; if (l == null) { CircularProgressIndicator(Modifier.padding(32.dp), shield.cyan); return@Page }
        if (l.isEmpty()) { Empty(Icons.Rounded.SearchOff, stringResource(R.string.gone), stringResource(R.string.gone_body), R.drawable.art_robot); return@Page }
        val risky = l.count { it.analysis.level == "high" || it.analysis.level == "critical" }
        Text(if (risky == 0) stringResource(R.string.batch_none, l.size) else stringResource(R.string.batch_some, risky, l.size), Modifier.testTag("batch_title"), style = MaterialTheme.typography.headlineMedium)
        Soft(stringResource(if (risky == 0) R.string.basis_low else R.string.batch_hint), Modifier.padding(top = 6.dp, bottom = 14.dp))
        l.sortedByDescending { it.analysis.score }.forEach { s ->
            Panel(Modifier.padding(bottom = 10.dp).testTag("batch_row"), padding = 14.dp, onClick = { onResult(s.id) }) { Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.analysis.verdict != null) Icon(Icons.Rounded.QuestionMark, null, Modifier.widthIn(min = 48.dp).size(28.dp), shield.cyan) else Text("${s.analysis.score}", Modifier.widthIn(min = 48.dp), color = shield.level(s.analysis.level), style = MaterialTheme.typography.headlineMedium)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(s.analysis.details["display"] ?: s.content, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(listOfNotNull(s.outcome(vm.engine)?.show(), d.countries[s.analysis.details["region"]]?.show(), s.analysis.indicators.firstOrNull { it.status == "confirmed" || it.status == "suspicion" }?.title?.show()).joinToString(". "), color = shield.soft, style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft)
            } }
        }
        QuietButton(stringResource(if (l.all { it.saved }) R.string.saved else R.string.save_all), { vm.saveAll() }, Modifier.fillMaxWidth().testTag("save_all"), Icons.Rounded.BookmarkAdd, !l.all { it.saved })
        Text(stringResource(if (l.first().origin == Origin.SERVER) R.string.batch_server else R.string.batch_phone), Modifier.padding(top = 14.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall)
    }
}
