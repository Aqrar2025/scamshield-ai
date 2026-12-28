package com.scamshield.ai.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.scamshield.ai.R
import com.scamshield.ai.data.ScanRepository
import com.scamshield.ai.data.ScanType
import com.scamshield.ai.data.ServerException
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.QrAnalyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.util.concurrent.Executors
import javax.inject.Inject

data class QrState(val payload: String? = null, val kind: String = "", val busy: Boolean = false, val error: Int? = null, val done: String? = null)

@HiltViewModel
class QrViewModel @Inject constructor(private val repo: ScanRepository, @ApplicationContext private val ctx: Context) : ViewModel() {
    val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    private val _s = MutableStateFlow(QrState()); val state = _s.asStateFlow()
    fun found(p: String) { if (_s.value.payload == null && p.isNotBlank()) _s.value = QrState(p.take(4000), QrAnalyzer.classify(p).kind) }
    fun reset() { _s.value = QrState() }
    fun image(uri: Uri) = viewModelScope.launch {
        val v = try { scanner.process(InputImage.fromFilePath(ctx, uri)).await().firstOrNull()?.rawValue } catch (_: IOException) { null } catch (_: com.google.mlkit.common.MlKitException) { null }
        if (v != null) found(v) else _s.update { it.copy(error = R.string.err_noqr) }
    }
    fun check() = viewModelScope.launch { val p = _s.value.payload ?: return@launch; if (_s.value.busy) return@launch; _s.update { it.copy(busy = true, error = null) }
        try { val id = repo.analyze(ScanType.QR, p).id; _s.update { it.copy(done = id) } } catch (e: ServerException) { _s.update { it.copy(busy = false, error = when (e.kind) { ServerException.Kind.OFFLINE -> R.string.srv_offline; ServerException.Kind.BUSY -> R.string.srv_busy; ServerException.Kind.FAILED -> R.string.srv_failed }) } } }
    override fun onCleared() = scanner.close()
}

@Composable
fun QrScreen(onBack: () -> Unit, vm: QrViewModel = hiltViewModel(), onDone: (String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); val ctx = LocalContext.current
    LaunchedEffect(s.done) { s.done?.let { vm.reset(); onDone(it) } }
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }; var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; denied = !it }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::image) }
    val gallery = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    Page(stringResource(R.string.tool_qr), onBack) {
        val payload = s.payload
        if (payload != null) {
            Text(stringResource(R.string.qr_found), style = MaterialTheme.typography.headlineMedium); Soft(stringResource(when (s.kind) { "url" -> R.string.qr_is_url; "payment" -> R.string.qr_is_payment; "phone" -> R.string.qr_is_phone; "wifi" -> R.string.qr_is_wifi; else -> R.string.qr_is_text }), Modifier.padding(vertical = 8.dp))
            Evidence(payload, emptyList(), shield.high, mono = true, maxChars = 400); Spacer(Modifier.height(20.dp))
            BigButton(stringResource(R.string.qr_check), { vm.check() }, Modifier.testTag("qr_check"), Icons.Rounded.Search, busy = s.busy); Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.qr_again), vm::reset, Modifier.fillMaxWidth())
        } else if (granted) {
            Soft(stringResource(R.string.qr_hint)); Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().aspectRatio(.8f).clip(MaterialTheme.shapes.extraLarge), Alignment.Center) { Camera(vm); Box(Modifier.fillMaxWidth(.68f).aspectRatio(1f).border(3.dp, shield.cyan, MaterialTheme.shapes.large)) }
            Spacer(Modifier.height(14.dp)); QuietButton(stringResource(R.string.from_gallery), gallery, Modifier.fillMaxWidth(), Icons.Rounded.Image)
        } else {
            Empty(Icons.Rounded.PhotoCamera, stringResource(R.string.cam_title), stringResource(if (denied) R.string.cam_denied else R.string.cam_body)) {
                BigButton(stringResource(if (denied) R.string.open_settings else R.string.cam_allow), { if (denied) ctx.startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) else ask.launch(Manifest.permission.CAMERA) }, Modifier.testTag("cam_allow")); Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.from_gallery), gallery, Modifier.fillMaxWidth(), Icons.Rounded.Image)
            }
        }
        s.error?.let { Notice(stringResource(it), modifier = Modifier.padding(top = 14.dp), icon = Icons.Rounded.ErrorOutline) }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun Camera(vm: QrViewModel) {
    val owner = LocalLifecycleOwner.current; val ctx = LocalContext.current; val exec = remember { Executors.newSingleThreadExecutor() }; val view = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    LaunchedEffect(Unit) {
        val f = ProcessCameraProvider.getInstance(ctx)
        f.addListener({
            val p = f.get(); provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().also { a ->
                a.setAnalyzer(exec) { proxy -> val img = proxy.image; if (img == null) proxy.close() else vm.scanner.process(InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees)).addOnSuccessListener { l -> l.firstOrNull()?.rawValue?.let(vm::found) }.addOnCompleteListener { proxy.close() } }
            }
            val cam = if (runCatching { p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
            runCatching { p.unbindAll(); p.bindToLifecycle(owner, cam, preview, analysis) }
        }, ContextCompat.getMainExecutor(ctx))
    }
    DisposableEffect(Unit) { onDispose { provider?.unbindAll(); exec.shutdown() } }
    AndroidView({ view }, Modifier.fillMaxSize())
}
