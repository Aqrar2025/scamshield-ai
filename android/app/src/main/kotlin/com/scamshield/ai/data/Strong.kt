package com.scamshield.ai.data

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.content.edit
import com.scamshield.ai.R
import com.scamshield.engine.Fusion
import com.scamshield.engine.Pieces
import com.scamshield.engine.Reader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.LongBuffer
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Gives the larger language model when the person has it on this phone. */
interface Deep {
    suspend fun reader(): Reader?
    object None : Deep { override suspend fun reader(): Reader? = null }
}

/** [part] runs from 0 to 1 while the file arrives. [fits]: this phone has the memory and the kind of processor for it. */
data class StrongState(val phase: Phase = Phase.NONE, val part: Float = 0f, val fits: Boolean = true) { enum class Phase { NONE, WAITING, LOADING, CHECKING, READY, NO_ROOM, FAILED } }

/**
 * mmBERT, a language model hundreds of times larger than the one in the app. It is too large to travel with the app, so phones that can run it fetch
 * it once, by themselves, and use it without internet. Android's own download service does the fetching and shows it, on Wi-Fi unless the person
 * allows mobile data. A person can stop it or remove it, and it then stays away until they ask for it. The small model answers until it is there,
 * and on phones that cannot run it. The file is used only when its fingerprint is the one written below. Messages never leave the phone for it.
 */
@Singleton
class Strong @Inject constructor(@ApplicationContext private val ctx: Context) : Deep {
    private val dir = File(ctx.filesDir, "strong"); private val file = File(dir, "${StrongFile.SHA256.take(12)}.onnx")
    private val prefs by lazy { ctx.getSharedPreferences("strong", Context.MODE_PRIVATE) }
    private val dm by lazy { ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _s = MutableStateFlow(StrongState(if (file.exists()) StrongState.Phase.READY else StrongState.Phase.NONE, fits = fits())); val state = _s.asStateFlow()
    private var watch: Job? = null

    init { if (prefs.contains(ID)) follow() }

    private fun fits(): Boolean = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty() && ActivityManager.MemoryInfo().also { (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }.totalMem >= MEMORY
    private fun set(p: StrongState.Phase, part: Float = 0f) { _s.value = _s.value.copy(phase = p, part = part) }

    /** The app was opened, and the terms, which tell about this download, are accepted. After a few failures the app stops trying by itself. */
    fun offer(from: String = StrongFile.URL, able: Boolean = _s.value.fits) {
        val n = prefs.getInt(TRIES, 0)
        if (!able || n >= 3 || prefs.getBoolean(OFF, false) || prefs.contains(ID) || file.exists() || !room()) return
        prefs.edit { putInt(TRIES, n + 1) }; start(false, from)
    }
    /** The person asked for it. That also takes the place of a download that is still waiting for Wi-Fi. */
    fun fetch(mobileData: Boolean, from: String = StrongFile.URL) {
        if (file.exists() || _s.value.phase == StrongState.Phase.CHECKING) return
        prefs.edit { remove(OFF) }; if (!room()) return set(StrongState.Phase.NO_ROOM)
        watch?.cancel(); if (prefs.contains(ID)) dm.remove(prefs.getLong(ID, -1)); start(mobileData, from)
    }
    private fun room() = ctx.filesDir.usableSpace >= StrongFile.BYTES * 2 + ROOM
    private fun start(mobileData: Boolean, from: String) {
        val here = part(); here.delete()
        val id = runCatching { dm.enqueue(DownloadManager.Request(Uri.parse(from)).setTitle(ctx.getString(R.string.st_title)).setAllowedOverMetered(mobileData).setAllowedOverRoaming(false).setDestinationInExternalFilesDir(ctx, null, here.name)) }.getOrNull() ?: return set(StrongState.Phase.FAILED)
        prefs.edit { putLong(ID, id) }; set(StrongState.Phase.WAITING); follow()
    }
    private fun part() = File(ctx.getExternalFilesDir(null), "mmbert.part")

    /** Follows the download until it ends, also after the app was closed in between. */
    private fun follow() { watch = scope.launch {
        val id = prefs.getLong(ID, -1)
        while (true) {
            val now = dm.query(DownloadManager.Query().setFilterById(id)).use { c -> if (!c.moveToFirst()) null else c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) to c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)) }
            when (now?.first) {
                DownloadManager.STATUS_PENDING, DownloadManager.STATUS_PAUSED -> set(StrongState.Phase.WAITING, now.second.toFloat() / StrongFile.BYTES)
                DownloadManager.STATUS_RUNNING -> set(StrongState.Phase.LOADING, now.second.toFloat() / StrongFile.BYTES)
                DownloadManager.STATUS_SUCCESSFUL -> { set(StrongState.Phase.CHECKING, 1f); set(if (keep()) StrongState.Phase.READY else StrongState.Phase.FAILED); break }
                else -> { set(StrongState.Phase.FAILED); break }   // failed, or taken away in Android's own list
            }
            delay(700)
        }
        dm.remove(id); part().delete(); prefs.edit { remove(ID) }
    } }

    /** Moves the file to where only this app can write, and measures its fingerprint on the way. */
    private suspend fun keep(): Boolean = withContext(Dispatchers.IO) {
        val fresh = File(dir, "new"); val sum = MessageDigest.getInstance("SHA-256")
        try {
            dir.deleteRecursively(); dir.mkdirs(); val b = ByteArray(1 shl 16)
            part().inputStream().use { i -> fresh.outputStream().use { o -> while (true) { val n = i.read(b); if (n < 0) break; sum.update(b, 0, n); o.write(b, 0, n) } } }
            sum.digest().joinToString("") { "%02x".format(it) } == StrongFile.SHA256 && fresh.renameTo(file)
        } catch (_: IOException) { false }.also { if (!it) fresh.delete() }
    }

    suspend fun remove() {
        prefs.edit { putBoolean(OFF, true) }
        watch?.cancel(); if (prefs.contains(ID)) { dm.remove(prefs.getLong(ID, -1)); prefs.edit { remove(ID) } }
        part().delete(); lock.withLock { shut() }; withContext(Dispatchers.IO) { dir.deleteRecursively() }; set(StrongState.Phase.NONE)
    }

    // ---------- reading ----------
    private val lock = Mutex(); private var net: OrtSession? = null; private var pieces: Pieces? = null; private var rest: Job? = null
    private val env by lazy { OrtEnvironment.getEnvironment() }

    /** The model stays in memory for two minutes after a check, because loading it takes a moment and keeping it takes memory. */
    override suspend fun reader(): Reader? {
        if (!file.exists()) return null
        val ready = lock.withLock { rest?.cancel(); runCatching { open() }.isSuccess }
        rest = scope.launch { delay(REST); lock.withLock { shut() } }
        return if (ready) Reader(StrongFile.NAME, StrongFile.FUSION, ::read) else null
    }
    private fun open() {
        if (pieces == null) pieces = Pieces(Pieces::class.java.getResourceAsStream("/pieces.txt")!!.bufferedReader())
        if (net == null) net = env.createSession(file.path, OrtSession.SessionOptions().apply { setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4)); setCPUArenaAllocator(false); setMemoryPatternOptimization(false); addConfigEntry("session.intra_op.allow_spinning", "0") })
    }
    private fun shut() { net?.close(); net = null; pieces = null }

    /** Reads a long message in overlapping parts. The strongest part counts, so that nothing at the end is lost. */
    private fun read(text: String): Double {
        val n = checkNotNull(net); val cut = checkNotNull(pieces).cut(text); val most = Pieces.PART - 2; var at = 0; var top = Double.NEGATIVE_INFINITY
        do {
            val ids = checkNotNull(pieces).part(cut, at); val shape = longArrayOf(1, ids.size.toLong())
            OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { a -> OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { 1 }), shape).use { b ->
                n.run(mapOf("input_ids" to a, "attention_mask" to b)).use { top = maxOf(top, (it[0].value as FloatArray)[0].toDouble()) }
            } }
            at += STEP
        } while (at + most - STEP < cut.size && at < PARTS * STEP)
        return top
    }

    private companion object { const val ID = "download"; const val OFF = "off"; val TRIES = "tries_" + StrongFile.SHA256.take(8); const val STEP = 96; const val PARTS = 6; const val REST = 120_000L; const val MEMORY = 3_400_000_000L; const val ROOM = 50_000_000L }
}

/** The one file this version of the app accepts, and the weights that go with it (ml/mmbert_compare.py). Rules weigh as much as beside the small model. */
object StrongFile {
    const val NAME = "mmbert-2"
    const val URL = "https://github.com/Aqrar2025/scamshield-ai/releases/download/mmbert-2/mmbert-2.onnx"
    const val SHA256 = "1328677847b035d715495c0190af2ac288c746f77eaccb18a8583089c809c76b"
    const val BYTES = 156_391_781L
    val FUSION = Fusion(-1.5275, .91186, 2.23464, 6.8015, 0.0)
}
