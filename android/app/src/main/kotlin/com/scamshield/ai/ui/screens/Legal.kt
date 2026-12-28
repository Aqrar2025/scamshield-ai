package com.scamshield.ai.ui.screens

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.BuildConfig
import com.scamshield.ai.R
import com.scamshield.ai.data.SettingsStore
import com.scamshield.ai.data.TERMS_VERSION
import com.scamshield.ai.guard.UpdatePush
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.ai.work.WorkScheduler
import com.scamshield.engine.Analyzer
import com.scamshield.engine.DetectionAssets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TermsViewModel @Inject constructor(private val store: SettingsStore, private val work: WorkScheduler, private val push: UpdatePush) : ViewModel() {
    fun accept() = viewModelScope.launch { store.update { it.copy(terms = TERMS_VERSION) }; work.restore(); push.restore() }
}

/** "# " starts a heading, a blank line starts a paragraph. */
@Composable
private fun LegalText(id: Int) = stringResource(id).split("\n\n").forEach { p -> if (p.startsWith("# ")) Heading(p.drop(2)) else Text(p, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyLarge) }

@Composable
private fun Contact() { Heading(stringResource(R.string.contact)); Text(BuildConfig.CONTACT.ifBlank { stringResource(R.string.no_contact) }, style = MaterialTheme.typography.bodyLarge) }

/** The first thing anyone sees. The buttons stay on screen; the text scrolls behind them. */
@Composable
fun TermsGate(onDecline: () -> Unit, vm: TermsViewModel = hiltViewModel()) {
    var doc by remember { mutableIntStateOf(R.string.terms_text) }; val scroll = rememberScrollState()
    LaunchedEffect(doc) { scroll.scrollTo(0) }
    BackHandler { if (doc == R.string.policy_text) doc = R.string.terms_text else onDecline() }
    Column(Modifier.fillMaxSize().backdrop().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 640.dp).verticalScroll(scroll).padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                ShieldMark(44.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("en" to "English", "ms" to "Melayu").forEach { (k, l) -> Chip(l, lang == k) { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(k)) } } }
            }
            if (doc == R.string.terms_text) {
                Text(stringResource(R.string.gate_title), Modifier.padding(top = 20.dp), style = MaterialTheme.typography.headlineLarge)
                Column(Modifier.padding(top = 12.dp)) {
                    Row2(Icons.Rounded.Calculate, stringResource(R.string.gate_1), stringResource(R.string.gate_1b)); Row2(Icons.Rounded.PhoneAndroid, stringResource(R.string.gate_2), stringResource(R.string.gate_2b)); Row2(Icons.Rounded.Sos, stringResource(R.string.gate_3), stringResource(R.string.gate_3b))
                }
                QuietButton(stringResource(R.string.read_policy), { doc = R.string.policy_text }, Modifier.fillMaxWidth().padding(top = 10.dp).testTag("read_policy"), Icons.Rounded.PrivacyTip)
                Heading(stringResource(R.string.terms))
            } else {
                QuietButton(stringResource(R.string.back_to_terms), { doc = R.string.terms_text }, Modifier.fillMaxWidth().padding(top = 16.dp), Icons.Rounded.Gavel)
                Heading(stringResource(R.string.policy))
            }
            LegalText(doc); Contact(); Spacer(Modifier.height(20.dp))
        }
        HorizontalDivider(color = shield.line)
        Column(Modifier.widthIn(max = 640.dp).padding(horizontal = 24.dp, vertical = 14.dp)) {
            Soft(stringResource(R.string.gate_agree), Modifier.padding(bottom = 12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuietButton(stringResource(R.string.decline), onDecline, Modifier.weight(1f).heightIn(min = 58.dp).testTag("decline"))
                BigButton(stringResource(R.string.accept), { vm.accept() }, Modifier.weight(1f).testTag("accept"))
            }
        }
    }
}

@Composable
fun LegalScreen(doc: String, onBack: () -> Unit) {
    val (t, b) = when (doc) { "terms" -> R.string.terms to R.string.terms_text; "privacy" -> R.string.policy to R.string.policy_text; else -> R.string.about_app to R.string.about_text }
    Page(stringResource(t), onBack) {
        if (doc == "about") { Art(R.drawable.art_hero, Modifier.align(Alignment.CenterHorizontally).height(210.dp)); Spacer(Modifier.height(8.dp)); Brand(style = MaterialTheme.typography.headlineLarge); Soft(stringResource(R.string.version, BuildConfig.VERSION_NAME, Analyzer.ENGINE_VERSION, DetectionAssets.model.version)); Spacer(Modifier.height(16.dp)) }
        LegalText(b); if (doc != "about") Contact()
    }
}
