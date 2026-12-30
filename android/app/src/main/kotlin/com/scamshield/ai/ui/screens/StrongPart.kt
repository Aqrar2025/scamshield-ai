package com.scamshield.ai.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StrongViewModel @Inject constructor(private val strong: Strong) : ViewModel() {
    val state = strong.state
    fun fetch(mobile: Boolean) = strong.fetch(mobile)
    fun remove() { viewModelScope.launch { strong.remove() } }
}

private val MB = StrongFile.BYTES / 1_000_000

/** On the home screen while mmBERT is on its way, so that nobody wonders what is being downloaded. */
@Composable
fun StrongOnItsWay(onMore: () -> Unit, vm: StrongViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle(); val waiting = s.phase == StrongState.Phase.WAITING
    if (!waiting && s.phase != StrongState.Phase.LOADING && s.phase != StrongState.Phase.CHECKING) return
    Panel(Modifier.padding(bottom = 14.dp).testTag("strong_home"), padding = 14.dp, onClick = onMore) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Download, null, Modifier.size(28.dp), shield.cyan)
            Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(stringResource(R.string.st_way), style = MaterialTheme.typography.titleMedium); Soft(if (waiting) stringResource(R.string.st_way_wifi, MB) else stringResource(R.string.st_way_now, (s.part * MB).toInt().toLong(), MB)) }
            TextButton(vm::remove, Modifier.testTag("strong_stop")) { Text(stringResource(R.string.st_stop), color = shield.cyan) }
        }
        if (!waiting) LinearProgressIndicator({ s.part.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 12.dp), color = shield.cyan)
    }
}

/** Shows where the larger language model is, and lets a person fetch or remove it. */
@Composable
fun StrongPart(online: Boolean, vm: StrongViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle(); var mobile by rememberSaveable { mutableStateOf(false) }
    Heading(stringResource(R.string.st_title)); Panel(Modifier.testTag("strong"), padding = 14.dp) {
        Soft(stringResource(R.string.st_what))
        when (s.phase) {
            StrongState.Phase.READY -> { Done(stringResource(R.string.st_ready), Modifier.testTag("strong_ready")); TextButton(vm::remove, Modifier.testTag("strong_remove")) { Text(stringResource(R.string.st_remove, MB), color = shield.cyan) } }
            StrongState.Phase.WAITING, StrongState.Phase.LOADING, StrongState.Phase.CHECKING -> {
                LinearProgressIndicator({ s.part.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp).testTag("strong_progress"), color = shield.cyan)
                Soft(stringResource(when (s.phase) { StrongState.Phase.WAITING -> R.string.st_waiting; StrongState.Phase.CHECKING -> R.string.st_checking; else -> R.string.st_loading }, (s.part * MB).toInt().toLong(), MB))
                TextButton(vm::remove) { Text(stringResource(R.string.st_cancel), color = shield.cyan) }
                if (s.phase == StrongState.Phase.WAITING && online) TextButton({ vm.fetch(true) }, Modifier.testTag("strong_mobile")) { Text(stringResource(R.string.st_now, MB), color = shield.cyan) }
            }
            else -> if (!s.fits) Notice(stringResource(R.string.st_small), modifier = Modifier.padding(top = 14.dp).testTag("strong_small"), icon = Icons.Rounded.Memory) else {
                if (s.phase == StrongState.Phase.FAILED) Notice(stringResource(R.string.st_failed), modifier = Modifier.padding(top = 14.dp), icon = Icons.Rounded.CloudOff)
                if (s.phase == StrongState.Phase.NO_ROOM) Notice(stringResource(R.string.st_room, MB * 2), modifier = Modifier.padding(top = 14.dp), icon = Icons.Rounded.Storage)
                Toggle(Icons.Rounded.SignalCellularAlt, stringResource(R.string.st_mobile), stringResource(R.string.st_mobile_b, MB), mobile) { mobile = it }
                BigButton(stringResource(R.string.st_get, MB), { vm.fetch(mobile) }, Modifier.testTag("strong_get"), Icons.Rounded.Download, enabled = online)
                Soft(stringResource(R.string.st_from), Modifier.padding(top = 10.dp))
            }
        }
    }
}
