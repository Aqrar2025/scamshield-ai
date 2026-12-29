package com.scamshield.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.scamshield.ai.R
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.DetectionAssets
import com.scamshield.engine.PracticeItem
import kotlin.random.Random

/** Nothing here is stored or sent. A round is gone when the screen closes. */
class PracticeViewModel : ViewModel() {
    var round by mutableStateOf<List<PracticeItem>>(emptyList()); private set
    var said by mutableStateOf<List<Boolean>>(emptyList()); private set
    var at by mutableIntStateOf(0); private set
    val right get() = said.indices.count { said[it] == round[it].scam }
    fun start() { round = deal(DetectionAssets.practice, Random.Default); said = emptyList(); at = 0 }
    fun answer(scam: Boolean) { if (said.size == at && at < round.size) said = said + scam }
    fun next() { if (said.size > at) at++ }
    companion object {
        const val ROUND = 8
        /** Always four or five scams, so guessing the same answer every time does not work. */
        fun deal(all: List<PracticeItem>, r: Random): List<PracticeItem> { val n = 4 + r.nextInt(2); return (all.filter { it.scam }.shuffled(r).take(n) + all.filter { !it.scam }.shuffled(r).take(ROUND - n)).shuffled(r) }
    }
}

@Composable
fun PracticeScreen(onBack: () -> Unit, vm: PracticeViewModel = viewModel(), onCheck: () -> Unit) = Page(stringResource(R.string.pr_title), onBack) {
    val n = vm.round.size
    if (n == 0) {
        Art(R.drawable.art_robot, Modifier.align(Alignment.CenterHorizontally).width(210.dp))
        Text(stringResource(R.string.pr_intro), Modifier.padding(vertical = 18.dp), style = MaterialTheme.typography.bodyLarge)
        BigButton(stringResource(R.string.pr_start), vm::start, Modifier.testTag("pr_start"), Icons.Rounded.PlayArrow)
    } else if (vm.at >= n) {
        Text(stringResource(R.string.pr_score, vm.right, n), Modifier.testTag("pr_score"), style = MaterialTheme.typography.displayMedium)
        Text(stringResource(if (vm.right == n) R.string.pr_all else R.string.pr_some), Modifier.padding(top = 8.dp, bottom = 14.dp), style = MaterialTheme.typography.bodyLarge)
        vm.round.forEachIndexed { i, x -> if (vm.said[i] != x.scam) Panel(Modifier.padding(bottom = 10.dp), padding = 14.dp) { Text(x.text.show(), style = MaterialTheme.typography.bodyLarge); Text(stringResource(if (x.scam) R.string.pr_is_scam else R.string.pr_is_fine), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall); Soft(x.why.show()) } }
        Spacer(Modifier.height(8.dp)); BigButton(stringResource(R.string.pr_again), vm::start, Modifier.testTag("pr_again"), Icons.Rounded.Replay)
        Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.scan_now), onCheck, Modifier.fillMaxWidth(), Icons.Rounded.Search)
    } else {
        val x = vm.round[vm.at]; val done = vm.said.size > vm.at
        Soft(stringResource(R.string.pr_count, vm.at + 1, n))
        Box(Modifier.padding(top = 6.dp, bottom = 18.dp).fillMaxWidth().height(10.dp).clip(CircleShape).background(shield.raised)) { Box(Modifier.fillMaxWidth((vm.at + if (done) 1f else 0f) / n).fillMaxHeight().background(shield.electric)) }
        Text(stringResource(if (!done) R.string.pr_ask else if (vm.said[vm.at] == x.scam) R.string.pr_right else R.string.pr_wrong), Modifier.testTag("pr_verdict"), style = MaterialTheme.typography.headlineMedium)
        Panel(Modifier.padding(vertical = 14.dp), color = shield.raised) { Text(x.text.show(), style = MaterialTheme.typography.titleMedium) }
        if (!done) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { BigButton(stringResource(R.string.pr_scam), { vm.answer(true) }, Modifier.testTag("pr_scam"), color = shield.danger, onColor = shield.onElectric) }
            Box(Modifier.weight(1f)) { BigButton(stringResource(R.string.pr_fine), { vm.answer(false) }, Modifier.testTag("pr_fine"), color = shield.raised, onColor = shield.text) }
        } else {
            Notice(stringResource(if (x.scam) R.string.pr_is_scam else R.string.pr_is_fine) + " " + x.why.show(), if (x.scam) shield.critical else shield.cyan, if (x.scam) Icons.Rounded.Report else Icons.Rounded.Info)
            Spacer(Modifier.height(16.dp)); BigButton(stringResource(if (vm.at + 1 < n) R.string.pr_next else R.string.pr_result), vm::next, Modifier.testTag("pr_next"))
        }
    }
}
