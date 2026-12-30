package com.scamshield.ai.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.scamshield.ai.R
import com.scamshield.ai.data.*
import com.scamshield.ai.ui.Shared
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import com.scamshield.engine.Batch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.IOException
import javax.inject.Inject

data class ScanState(val text: String = "", val language: String = "auto", val busy: Boolean = false, val reading: Boolean = false, val error: Int? = null,
    /** The chosen server gave no result. canUsePhone: the person may ask for a check on the phone instead. Never offered for links. */
    val failed: Boolean = false, val canUsePhone: Boolean = false, val server: Boolean = false, val home: String = "MY", val done: List<String>? = null)

/** Reads text from a picture on the phone. The picture is not stored or uploaded. */
class ImageText @Inject constructor(@ApplicationContext private val ctx: Context) {
    suspend fun read(uri: Uri): String = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { it.process(InputImage.fromFilePath(ctx, uri)).await().text }
}

@HiltViewModel
class ScanViewModel @Inject constructor(private val repo: ScanRepository, private val ocr: ImageText, private val store: SettingsStore, val engine: Analyzer) : ViewModel() {
    private val _s = MutableStateFlow(ScanState())
    val state = combine(_s, store.settings) { s, x -> s.copy(server = x.usesServer, home = x.homeRegion) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScanState())
    fun text(t: String) = _s.update { it.copy(text = t.take(MAX), error = null, failed = false) }
    fun language(l: String) = _s.update { it.copy(language = l) }
    fun home(region: String) = viewModelScope.launch { store.update { it.copy(homeRegion = region) } }
    fun image(uri: Uri) = viewModelScope.launch {
        _s.update { it.copy(reading = true, error = null) }
        val t = try { ocr.read(uri) } catch (_: IOException) { "" } catch (_: com.google.mlkit.common.MlKitException) { "" }
        _s.update { it.copy(reading = false, text = t.take(MAX).ifBlank { it.text }, error = if (t.isBlank()) R.string.err_ocr else null) }
    }
    /** The result ids go into the state, not a callback, so a rotation or language change while checking cannot lose them. */
    fun opened() = _s.update { it.copy(done = null) }
    /** Server down or in maintenance: switch every future check to this phone, then redo this one. */
    fun switchToLocal(type: ScanType) = viewModelScope.launch { store.update { it.copy(mode = ScanMode.DEVICE) }; run(type) }

    /** Every check from now on runs here. Used from the notice about missing internet. */
    fun useThisPhone() = viewModelScope.launch { store.update { it.copy(mode = ScanMode.DEVICE) }; _s.update { it.copy(error = null, failed = false) } }
    /** For text picked in another app. It starts by itself only when it stays on this phone. */
    fun checkNow() = viewModelScope.launch { if (!store.settings.first().usesServer) run(ScanType.MESSAGE) }
    fun run(type: ScanType, onPhone: Boolean = false) {
        val t = _s.value.text.trim()
        if (t.isEmpty()) { _s.update { it.copy(error = R.string.err_empty) }; return }
        if (_s.value.busy) return
        cannotCheck(t)?.let { m -> _s.update { it.copy(error = m, failed = false) }; return }
        val real = if (type == ScanType.MESSAGE) detect(t) else type
        val items = when (real) { ScanType.URL -> Batch.links(t); ScanType.PHONE -> Batch.phones(t); else -> listOf(t) }
        if (items.isEmpty()) { _s.update { it.copy(error = R.string.err_empty) }; return }
        if (items.size > Batch.MAX) { _s.update { it.copy(error = R.string.err_many) }; return }
        viewModelScope.launch {
            _s.update { it.copy(busy = true, error = null, failed = false) }
            val ui = if (java.util.Locale.getDefault().language in setOf("ms", "in", "id")) "ms" else "en"
            try {
                val ids = if (items.size == 1) listOf(repo.analyze(real, items[0], _s.value.language, ui, onPhone).id) else repo.analyzeMany(real, items, ui).map { it.id }
                _s.update { it.copy(busy = false, done = ids) }
            } catch (e: ServerException) {
                val m = when (e.kind) { ServerException.Kind.OFFLINE -> R.string.srv_offline; ServerException.Kind.BUSY -> R.string.srv_busy; ServerException.Kind.FAILED -> R.string.srv_failed }
                _s.update { it.copy(busy = false, error = m, failed = true, canUsePhone = real != ScanType.URL && items.size == 1) }
            }
        }
    }
    companion object {
        const val MAX = 10_000
        private val link = Regex("(?:https?://|www\\.)\\S+|[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)*\\.[a-zA-Z]{2,}(/\\S*)?", RegexOption.IGNORE_CASE)
        private val number = Regex("\\+?[0-9][0-9 ()\\-]{6,18}")
        private val wallet = Regex("(?:0x[0-9a-f]{40}|T[1-9A-HJ-NP-Za-km-z]{33}|bc1[02-9ac-hj-np-z]{25,87}|[13][1-9A-HJ-NP-Za-km-z]{25,34})", RegexOption.IGNORE_CASE)
        private val address = Regex("[^\\s@/]+@[^\\s@/]+\\.[^\\s@/]{2,}")
        /** A crypto wallet or an email address on its own. The engine knows nothing about them, and a low score would look like good news. */
        fun cannotCheck(t: String): Int? = when { wallet.matches(t) -> R.string.err_wallet; address.matches(t) -> R.string.err_email; else -> null }
        /** If the box holds nothing but links or phone numbers, one or several, use the matching checker. */
        fun detect(t: String): ScanType = when {
            Batch.links(t).let { l -> l.isNotEmpty() && l.all { link.matches(it) } } -> ScanType.URL
            Batch.phones(t).let { l -> l.isNotEmpty() && l.all { number.matches(it) } } -> ScanType.PHONE
            else -> ScanType.MESSAGE
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(type: String, shared: Shared?, consumed: () -> Unit, onBack: () -> Unit, vm: ScanViewModel = hiltViewModel(), onServer: () -> Unit, onDone: (List<String>) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); val clip = LocalClipboardManager.current; val focus = LocalFocusManager.current; var picking by remember { mutableStateOf(false) }
    LaunchedEffect(s.done) { s.done?.let { vm.opened(); onDone(it) } }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let(vm::image) }
    LaunchedEffect(shared) { if (shared != null && shared.route == null) { shared.text?.let(vm::text); shared.image?.let(vm::image); if (shared.now) vm.checkNow(); consumed() } }
    val (st, title, label, hint) = when (type) {
        "url" -> Spec(ScanType.URL, R.string.tool_url, R.string.url_label, if (s.server) R.string.url_hint_server else R.string.url_hint)
        "phone" -> Spec(ScanType.PHONE, R.string.tool_phone, R.string.phone_label, R.string.phone_hint)
        else -> Spec(ScanType.MESSAGE, R.string.tool_message, R.string.message_label, R.string.message_hint)
    }
    val many = st != ScanType.MESSAGE
    val count = remember(s.text, st) { when (st) { ScanType.URL -> Batch.links(s.text).size; ScanType.PHONE -> Batch.phones(s.text).size; else -> 1 } }
    Page(stringResource(title), onBack) {
        Soft(stringResource(hint)); Spacer(Modifier.height(16.dp))
        Field(s.text, vm::text, stringResource(label), Modifier.testTag("input"), minLines = if (many) 3 else 7, singleLine = false, error = if (s.failed) null else s.error?.let { stringResource(it) }, mono = many,
            placeholder = when (st) { ScanType.URL -> "example.com, shop.example.net/pay"; ScanType.PHONE -> "012-345 6789, +65 6123 4567"; else -> null },
            keyboard = KeyboardOptions(keyboardType = when (st) { ScanType.URL -> KeyboardType.Uri; ScanType.PHONE -> KeyboardType.Phone; else -> KeyboardType.Text }))
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(stringResource(R.string.paste), { clip.getText()?.text?.let { p -> vm.text(if (many && s.text.isNotBlank()) s.text.trimEnd(' ', ',') + ", " + p else p) } }, icon = Icons.Rounded.ContentPaste)
            // Phone and web keyboards often hide the comma, so there is a button for it.
            if (many) QuietButton(stringResource(R.string.add_another), { if (s.text.isNotBlank()) vm.text(s.text.trimEnd(' ', ',') + ", ") }, Modifier.testTag("add_another"), Icons.Rounded.Add, s.text.isNotBlank())
            else QuietButton(stringResource(if (s.reading) R.string.reading else R.string.from_screenshot), { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, icon = Icons.Rounded.Image, enabled = !s.reading)
            if (s.text.isNotEmpty()) QuietButton(stringResource(R.string.clear), { vm.text("") }, icon = Icons.Rounded.Close)
        }
        if (st == ScanType.PHONE) {
            val d = vm.engine.d.countries[s.home]
            Spacer(Modifier.height(8.dp)); Row2(Icons.Rounded.Public, stringResource(R.string.home_country, d?.show() ?: s.home, vm.engine.phoneAnalyzer.code(s.home)), stringResource(R.string.home_country_b), onClick = { picking = true }) { Icon(Icons.Rounded.ChevronRight, null, tint = shield.soft) }
        }
        if (st == ScanType.MESSAGE) {
            Text(stringResource(R.string.msg_language), Modifier.padding(top = 20.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("auto" to R.string.lang_auto, "en" to R.string.lang_en, "ms" to R.string.lang_ms, "other" to R.string.lang_other).forEach { (k, l) -> Chip(stringResource(l), s.language == k) { vm.language(k) } } }
            if (s.language == "other") Notice(stringResource(R.string.lang_other_note), modifier = Modifier.padding(top = 10.dp), icon = Icons.Rounded.Translate)
        }
        if (s.failed) {
            Spacer(Modifier.height(16.dp)); Panel(border = shield.caution, padding = 14.dp, modifier = Modifier.testTag("server_failed")) {
                Text(stringResource(R.string.srv_title), style = MaterialTheme.typography.titleMedium); s.error?.let { Soft(stringResource(it), Modifier.padding(top = 4.dp, bottom = 12.dp)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuietButton(stringResource(R.string.switch_local), { vm.switchToLocal(st) }, Modifier.testTag("switch_local"), Icons.Rounded.PhoneAndroid)
                    if (s.canUsePhone) QuietButton(stringResource(R.string.use_phone_once), { vm.run(st, onPhone = true) }, Modifier.testTag("use_phone"), Icons.Rounded.PhoneAndroid)
                    QuietButton(stringResource(R.string.change_where), onServer, icon = Icons.Rounded.Dns)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        BigButton(if (s.busy) stringResource(if (s.server) R.string.checking_server else R.string.checking) else if (s.failed) stringResource(R.string.retry) else if (many && count > 1) stringResource(R.string.check_n, count) else stringResource(R.string.check), { focus.clearFocus(); vm.run(st) }, Modifier.testTag("check"), Icons.Rounded.Search, busy = s.busy)
        Row(Modifier.padding(top = 14.dp)) { Icon(if (s.server) Icons.Rounded.CloudUpload else Icons.Rounded.PhoneAndroid, null, Modifier.size(20.dp), shield.soft); Soft(stringResource(if (!s.server) R.string.stays_here else if (st == ScanType.URL) R.string.goes_server_url else R.string.goes_server), Modifier.padding(start = 10.dp)) }
        if (picking) ModalBottomSheet({ picking = false }, containerColor = shield.panel, contentColor = shield.text) { CountryPicker(vm.engine) { vm.home(it); picking = false } }
    }
}
private data class Spec(val type: ScanType, val title: Int, val label: Int, val hint: Int)

@Composable
private fun CountryPicker(engine: Analyzer, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }; val lg = lang
    val all = remember(lg) { engine.d.countries.map { (r, n) -> Triple(r, n.get(lg), engine.phoneAnalyzer.code(r)) }.sortedBy { it.second } }
    val shown = all.filter { (r, n, c) -> q.isBlank() || n.contains(q.trim(), true) || "+$c".startsWith("+" + q.trim().removePrefix("+")) || r.equals(q.trim(), true) }
    LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(.85f), contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, 32.dp)) {
        item { Text(stringResource(R.string.pick_country), style = MaterialTheme.typography.headlineMedium); Spacer(Modifier.height(10.dp)); Field(q, { q = it }, stringResource(R.string.search_country), Modifier.testTag("country_search")); Spacer(Modifier.height(8.dp)) }
        items(shown, { it.first }) { (r, n, c) -> Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(r) }.heightIn(min = 52.dp).testTag("country_$r"), verticalAlignment = Alignment.CenterVertically) { Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Text("+$c", color = shield.soft, style = MaterialTheme.typography.titleSmall) } }
    }
}
