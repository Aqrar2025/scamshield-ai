package com.scamshield.ai.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.IOException
import javax.inject.Inject

data class ScanState(val text: String = "", val language: String = "auto", val busy: Boolean = false, val reading: Boolean = false, val error: Int? = null, val mode: ScanMode = ScanMode.DEVICE, val done: String? = null)

/** Reads text from a picture on the phone. The picture is not stored or uploaded. */
class ImageText @Inject constructor(@ApplicationContext private val ctx: Context) {
    suspend fun read(uri: Uri): String = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { it.process(InputImage.fromFilePath(ctx, uri)).await().text }
}

@HiltViewModel
class ScanViewModel @Inject constructor(private val repo: ScanRepository, private val ocr: ImageText, store: SettingsStore) : ViewModel() {
    private val _s = MutableStateFlow(ScanState())
    val state = combine(_s, store.settings) { s, x -> s.copy(mode = if (x.uploadConsent) x.mode else ScanMode.DEVICE) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScanState())
    fun text(t: String) = _s.update { it.copy(text = t.take(MAX), error = null) }
    fun language(l: String) = _s.update { it.copy(language = l) }
    fun image(uri: Uri) = viewModelScope.launch {
        _s.update { it.copy(reading = true, error = null) }
        val t = try { ocr.read(uri) } catch (_: IOException) { "" } catch (_: com.google.mlkit.common.MlKitException) { "" }
        _s.update { it.copy(reading = false, text = t.take(MAX).ifBlank { it.text }, error = if (t.isBlank()) R.string.err_ocr else null) }
    }
    /** The result id goes into the state, not a callback, so a rotation or language change while checking cannot lose it. */
    fun opened() = _s.update { it.copy(done = null) }
    fun run(type: ScanType) {
        val t = _s.value.text.trim()
        if (t.isEmpty()) { _s.update { it.copy(error = R.string.err_empty) }; return }
        if (_s.value.busy) return
        viewModelScope.launch {
            _s.update { it.copy(busy = true, error = null) }
            val real = if (type == ScanType.MESSAGE) detect(t) else type
            val r = repo.analyze(real, t, _s.value.language)
            _s.update { it.copy(busy = false, done = r.id) }
        }
    }
    companion object {
        const val MAX = 10_000
        /** If the box holds nothing but a link or a phone number, use the matching checker. */
        fun detect(t: String): ScanType = when {
            Regex("^(?:https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE).matches(t) || Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)*\\.[a-zA-Z]{2,}(/\\S*)?$").matches(t) -> ScanType.URL
            Regex("^\\+?[0-9][0-9 ()\\-]{6,18}$").matches(t) -> ScanType.PHONE
            else -> ScanType.MESSAGE
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanScreen(type: String, shared: Shared?, consumed: () -> Unit, onBack: () -> Unit, vm: ScanViewModel = hiltViewModel(), onDone: (String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); val clip = LocalClipboardManager.current; val focus = LocalFocusManager.current
    LaunchedEffect(s.done) { s.done?.let { vm.opened(); onDone(it) } }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let(vm::image) }
    LaunchedEffect(shared) { if (shared != null) { shared.text?.let(vm::text); shared.image?.let(vm::image); consumed() } }
    val (st, title, label, hint) = when (type) {
        "url" -> Spec(ScanType.URL, R.string.tool_url, R.string.url_label, R.string.url_hint)
        "phone" -> Spec(ScanType.PHONE, R.string.tool_phone, R.string.phone_label, R.string.phone_hint)
        else -> Spec(ScanType.MESSAGE, R.string.tool_message, R.string.message_label, R.string.message_hint)
    }
    val err = s.error?.let { stringResource(it) }
    Page(stringResource(title), onBack) {
        Soft(stringResource(hint)); Spacer(Modifier.height(16.dp))
        Field(s.text, vm::text, stringResource(label), Modifier.testTag("input"), minLines = if (st == ScanType.MESSAGE) 7 else 1, error = err, mono = st == ScanType.URL,
            placeholder = when (st) { ScanType.URL -> "example.com/page"; ScanType.PHONE -> "012-345 6789"; else -> null },
            keyboard = KeyboardOptions(keyboardType = when (st) { ScanType.URL -> KeyboardType.Uri; ScanType.PHONE -> KeyboardType.Phone; else -> KeyboardType.Text }))
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(stringResource(R.string.paste), { clip.getText()?.text?.let(vm::text) }, icon = Icons.Rounded.ContentPaste)
            if (st == ScanType.MESSAGE) QuietButton(stringResource(if (s.reading) R.string.reading else R.string.from_screenshot), { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, icon = Icons.Rounded.Image, enabled = !s.reading)
            if (s.text.isNotEmpty()) QuietButton(stringResource(R.string.clear), { vm.text("") }, icon = Icons.Rounded.Close)
        }
        if (st == ScanType.MESSAGE) {
            Text(stringResource(R.string.msg_language), Modifier.padding(top = 20.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("auto" to R.string.lang_auto, "en" to R.string.lang_en, "ms" to R.string.lang_ms, "other" to R.string.lang_other).forEach { (k, l) -> Chip(stringResource(l), s.language == k) { vm.language(k) } } }
            if (s.language == "other") Notice(stringResource(R.string.lang_other_note), modifier = Modifier.padding(top = 10.dp), icon = Icons.Rounded.Translate)
        }
        Spacer(Modifier.height(24.dp))
        BigButton(stringResource(if (s.busy) R.string.checking else R.string.check), { focus.clearFocus(); vm.run(st) }, Modifier.testTag("check"), Icons.Rounded.Search, busy = s.busy)
        Row(Modifier.padding(top = 14.dp)) { Icon(if (s.mode == ScanMode.DEVICE) Icons.Rounded.PhoneAndroid else Icons.Rounded.CloudUpload, null, Modifier.size(20.dp), shield.soft); Soft(stringResource(when (s.mode) { ScanMode.DEVICE -> R.string.stays_here; ScanMode.EDGE -> R.string.goes_edge; ScanMode.CLOUD -> R.string.goes_cloud }), Modifier.padding(start = 10.dp)) }
    }
}
private data class Spec(val type: ScanType, val title: Int, val label: Int, val hint: Int)
