package com.wa.beastclient.data.media

import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import android.content.Context
import android.content.SharedPreferences
import android.os.Process
import android.util.Log
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.bridge.whatsbridge.VoiceTranscriber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

sealed interface TranscriptModelDownloadState {
    data object Idle : TranscriptModelDownloadState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : TranscriptModelDownloadState

    data class Error(val message: String) : TranscriptModelDownloadState
}

data class VoiceTranscriptState(
    val enabled: Boolean = false,
    /** What the user picked: a [TranscriptLanguage.code], or [TranscriptCatalog.AUTO]. */
    val languageCode: String = "en",
    /** Whether the picked language is ready to use. */
    val isModelDownloaded: Boolean = false,
    /** Sizes on the phone, by [TranscriptFile.name]. */
    val downloadedFiles: Map<String, Long> = emptyMap(),
    val downloadState: TranscriptModelDownloadState = TranscriptModelDownloadState.Idle,
    val activeMessageIds: Set<String> = emptySet(),
    val failedMessageIds: Map<String, String> = emptyMap(),
    /** The text so far of messages being transcribed. */
    val liveTexts: Map<String, String> = emptyMap(),
    /** Messages in a language that isn't on the phone yet (auto-detect only), with that language's code. */
    val missingLanguages: Map<String, String> = emptyMap()
) {
    val isReady: Boolean get() = enabled && isModelDownloaded
}

/**
 * Turns voice messages into text on the phone with tinyasr (GPL-3.0-or-later). No sound or text
 * leaves the phone; only the model files are downloaded, once.
 *
 * Each model knows a few languages and takes about 32 MB to download. With auto-detect, the
 * language of every message is found first, and a model that's missing is offered in the bubble.
 */
object VoiceTranscriptionManager {
    private const val TAG = "VoiceTranscript"
    private const val PREFS_NAME = "wupp_voice_transcripts"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LANGUAGE = "language_code"
    private const val MODEL_DIR = "transcript_models"
    private const val MODEL_IDLE_UNLOAD_MS = 120_000L
    private const val BYTES_PER_MB = 1024L * 1024L

    /** The detector hears at most 30 seconds of speech; pauses don't count. */
    private const val DETECT_SAMPLES = 60 * SpeechReader.SAMPLE_RATE

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Everything native happens on this one thread, one message at a time. It's a little less
     * important than the screen's, so scrolling stays smooth.
     */
    private val worker by lazy {
        Executors.newSingleThreadExecutor { task ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT + 4 * Process.THREAD_PRIORITY_LESS_FAVORABLE)
                task.run()
            }, "wupp-transcribe")
        }.asCoroutineDispatcher()
    }
    private val downloadMutex = Mutex()
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var prefs: SharedPreferences? = null
    private var downloadJob: Job? = null

    @Volatile
    private var downloadCall: Call? = null

    // Only touched on `worker`.
    private var loadedHandle = 0L
    private var loadedModel: String? = null

    @Volatile
    private var idleUnloadJob: Job? = null

    private val _state = MutableStateFlow(VoiceTranscriptState())
    val state: StateFlow<VoiceTranscriptState> = _state.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        val sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        // Left by versions that used Whisper: about 150 MB nothing reads anymore.
        runCatching { File(ctx.filesDir, "whisper_models").deleteRecursively() }
        runCatching { File(ctx.cacheDir, "whisper_tmp").deleteRecursively() }

        val savedLang = sp.getString(KEY_LANGUAGE, null)?.takeIf(::isKnown)
            ?: TranscriptCatalog.deviceLanguage(Locale.getDefault()).code
        val files = downloadedFiles(ctx)
        _state.update {
            it.withFiles(files, savedLang).let { s ->
                s.copy(enabled = sp.getBoolean(KEY_ENABLED, false) && s.isModelDownloaded)
            }
        }
    }

    private fun isKnown(code: String) =
        code == TranscriptCatalog.AUTO || TranscriptCatalog.language(code) != null

    /** The phone's own language first, like WhatsApp, then auto-detect, then the rest. */
    fun orderedLanguages(locale: Locale = Locale.getDefault()): List<TranscriptLanguage?> {
        val device = TranscriptCatalog.deviceLanguage(locale)
        return listOf(device, null) + TranscriptCatalog.LANGUAGES.filterNot { it.code == device.code }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        ensureInit(context)
        val effective = enabled && _state.value.isModelDownloaded
        prefs?.edit()?.putBoolean(KEY_ENABLED, effective)?.apply()
        _state.update { it.copy(enabled = effective) }
    }

    fun setLanguage(context: Context, languageCode: String) {
        ensureInit(context)
        if (!isKnown(languageCode)) return
        prefs?.edit()?.putString(KEY_LANGUAGE, languageCode)?.apply()
        _state.update { it.withFiles(it.downloadedFiles, languageCode) }
    }

    private fun VoiceTranscriptState.withFiles(files: Map<String, Long>, code: String) = copy(
        languageCode = code,
        downloadedFiles = files,
        isModelDownloaded = missingFiles(code, files.keys).isEmpty()
    ).let { s ->
        // A language picked by hand beats what was heard before, and a model that has arrived since
        // isn't missing anymore. Those messages can simply be tapped again.
        val still = if (code != languageCode) emptyMap() else missingLanguages.filterValues {
            missingFiles(it, files.keys).isNotEmpty()
        }
        s.copy(
            missingLanguages = still,
            failedMessageIds = failedMessageIds.filterKeys { it !in missingLanguages || it in still }
        )
    }

    private fun missingFiles(code: String, have: Set<String>): List<TranscriptFile> =
        TranscriptCatalog.filesFor(code, TranscriptCatalog.deviceLanguage(Locale.getDefault()), have)
            .filterNot { it.name in have }

    /** What's left to download for [code], in MB. 0 when it's ready. */
    fun downloadMb(code: String, state: VoiceTranscriptState): Int =
        roundUpMb(missingFiles(code, state.downloadedFiles.keys).sumOf { it.size })

    /** How much [deleteModel] frees, in MB. */
    fun removableMb(code: String, state: VoiceTranscriptState): Int =
        roundUpMb(removableFiles(code, state.downloadedFiles.keys).sumOf { state.downloadedFiles[it] ?: 0L })

    private fun roundUpMb(bytes: Long): Int = ((bytes + BYTES_PER_MB - 1) / BYTES_PER_MB).toInt()

    /** The language's own model. With auto-detect, or when it's the last model, everything. */
    internal fun removableFiles(code: String, have: Set<String>): Set<String> {
        val model = TranscriptCatalog.language(code)?.modelFile ?: return have
        val others = TranscriptCatalog.MODELS.any { it.name != model && it.name in have }
        return if (others) setOf(model) else have
    }

    /**
     * Picks [languageCode], downloads what it needs, turns transcripts on, and calls [onComplete] on
     * the main thread.
     */
    fun startModelDownload(context: Context, languageCode: String, onComplete: (() -> Unit)? = null) {
        ensureInit(context)
        val ctx = context.applicationContext
        if (downloadJob?.isActive == true) return
        if (missingFiles(languageCode, _state.value.downloadedFiles.keys).isEmpty()) {
            setLanguage(ctx, languageCode)
            setEnabled(ctx, true)
            onComplete?.invoke()
            return
        }
        downloadJob = scope.launch {
            try {
                download(ctx, languageCode, showError = true)
                // Only now, so calling off the download leaves the language that already works.
                setLanguage(ctx, languageCode)
                setEnabled(ctx, true)
                if (onComplete != null) withContext(Dispatchers.Main) { onComplete() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Model download failed", e)
            }
        }
    }

    fun cancelModelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        // Or it would wait for the network first. This also stops one started from a message.
        downloadCall?.cancel()
        _state.update { it.copy(downloadState = TranscriptModelDownloadState.Idle) }
    }

    fun deleteModel(context: Context, languageCode: String) {
        ensureInit(context)
        val ctx = context.applicationContext
        cancelModelDownload()
        scope.launch {
            // On the worker, so nothing is reading them.
            withContext(worker) {
                unload()
                removableFiles(languageCode, _state.value.downloadedFiles.keys)
                    .forEach { runCatching { file(ctx, it).delete() } }
            }
            _state.update { it.withFiles(downloadedFiles(ctx), it.languageCode) }
            setEnabled(ctx, _state.value.enabled)
        }
    }

    /** Downloads what [code] still needs. [showError] is for the setup screen; a message shows its own. */
    private suspend fun download(context: Context, code: String, showError: Boolean) = downloadMutex.withLock {
        val missing = missingFiles(code, _state.value.downloadedFiles.keys)
        if (missing.isEmpty()) return@withLock
        val total = missing.sumOf { it.size }
        var done = 0L
        fun report(bytes: Long) = _state.update {
            it.copy(
                downloadState = TranscriptModelDownloadState.Downloading(
                    progress = (bytes.toFloat() / total).coerceIn(0f, 1f),
                    downloadedBytes = bytes,
                    totalBytes = total
                )
            )
        }
        try {
            report(0L)
            for (file in missing) {
                fetch(context, file) { report(done + it) }
                done += file.size
                _state.update { it.withFiles(downloadedFiles(context), it.languageCode) }
            }
            _state.update { it.copy(downloadState = TranscriptModelDownloadState.Idle) }
        } catch (e: CancellationException) {
            _state.update { it.copy(downloadState = TranscriptModelDownloadState.Idle) }
            throw e
        } catch (e: Throwable) {
            val cancelled = e is DownloadCancelled || !currentCoroutineContext().isActive
            _state.update {
                it.copy(
                    downloadState = if (cancelled || !showError) TranscriptModelDownloadState.Idle
                    else TranscriptModelDownloadState.Error(e.message ?: appString(R.string.transcript_download_failed))
                )
            }
            throw e
        }
    }

    /** Downloads one file, unpacks it on the way, and keeps it only if it's exactly the right one. */
    private suspend fun fetch(context: Context, file: TranscriptFile, onBytes: (Long) -> Unit) {
        val target = file(context, file.name)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, "${file.name}.part")
        val job = currentCoroutineContext()
        // "identity": the file is packed already, and its checksum is of the packed bytes.
        val request = Request.Builder().url(file.url).header("Accept-Encoding", "identity").build()
        val call = httpClient.newCall(request)
        downloadCall = call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                var lastReport = 0L
                val packed = CheckedDownload(response.body.byteStream()) { bytes ->
                    job.ensureActive()
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= 120L) {
                        lastReport = now
                        onBytes(bytes)
                    }
                }
                FileOutputStream(part).use { output ->
                    GZIPInputStream(packed, 64 * 1024).copyTo(output, 64 * 1024)
                }
                packed.readToEnd()
                if (packed.count != file.size || packed.sha256() != file.sha256) {
                    throw IOException("The downloaded file is damaged")
                }
            }
            target.delete()
            if (!part.renameTo(target)) throw IOException("Couldn't save the file")
        } catch (e: IOException) {
            throw if (call.isCanceled()) DownloadCancelled() else e
        } finally {
            downloadCall = null
            part.delete()
        }
    }

    private class DownloadCancelled : IOException("Download cancelled")

    /** Counts and checksums a download while it's being read. */
    internal class CheckedDownload(source: InputStream, private val onBytes: (Long) -> Unit) :
        FilterInputStream(source) {
        private val digest = MessageDigest.getInstance("SHA-256")
        var count = 0L
            private set

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) == -1) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                digest.update(b, off, n)
                count += n
                onBytes(count)
            }
            return n
        }

        fun readToEnd() {
            val buffer = ByteArray(8 * 1024)
            while (read(buffer, 0, buffer.size) != -1) Unit
        }

        fun sha256(): String = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    private fun downloadedFiles(context: Context): Map<String, Long> =
        File(context.filesDir, MODEL_DIR).listFiles().orEmpty()
            .filterNot { it.name.endsWith(".part") }
            .associate { it.name to it.length() }

    private fun file(context: Context, name: String) = File(File(context.filesDir, MODEL_DIR), name)

    /**
     * Writes down a voice message and saves the text with it. The text shows up in
     * [VoiceTranscriptState.liveTexts] sentence by sentence.
     *
     * When auto-detect heard a language that isn't on the phone, asking again downloads it.
     *
     * @param names the chat's and the sender's name, so they're spelled right when they're said
     */
    fun transcribeMessage(
        context: Context,
        messageId: String,
        localMediaPath: String,
        names: List<String> = emptyList()
    ) {
        ensureInit(context)
        val ctx = context.applicationContext
        if (!_state.value.isModelDownloaded) return
        if (messageId in _state.value.activeMessageIds) return
        val wanted = _state.value.missingLanguages[messageId]

        _state.update {
            it.copy(
                activeMessageIds = it.activeMessageIds + messageId,
                failedMessageIds = it.failedMessageIds - messageId
            )
        }

        scope.launch {
            var failure: String? = null
            var missing: String? = null
            try {
                val source = File(localMediaPath)
                if (!source.exists() || source.length() <= 64L) throw IOException("Audio file unavailable")
                if (wanted != null) {
                    missing = wanted
                    download(ctx, wanted, showError = false)
                    missing = null
                }
                val text = withContext(worker) {
                    val choice = when (val code = wanted ?: _state.value.languageCode) {
                        TranscriptCatalog.AUTO -> detect(ctx, source)
                        else -> LanguageChoice.Use(TranscriptCatalog.language(code)!!)
                    }
                    when (choice) {
                        is LanguageChoice.Use -> transcribe(ctx, messageId, source, choice.language, names)
                        is LanguageChoice.Download -> {
                            missing = choice.language.code
                            ""
                        }
                        LanguageChoice.NoSpeech -> ""
                    }
                }
                if (text.isNotBlank()) {
                    WaUiDatabase.getInstance(ctx).waDao().updateAudioTranscript(messageId, text)
                } else {
                    failure = if (missing != null) "missing_language" else "no_speech"
                }
            } catch (e: CancellationException) {
                failure = "cancelled"
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Transcription failed for $messageId", e)
                failure = e.message ?: "error"
            } finally {
                val failed = failure
                val needed = missing
                _state.update {
                    it.copy(
                        activeMessageIds = it.activeMessageIds - messageId,
                        // The finished text stays: the chat reads it from the database a moment later,
                        // and the bubble would flash empty until then.
                        liveTexts = if (failed == null) it.liveTexts else it.liveTexts - messageId,
                        failedMessageIds = if (failed == null) it.failedMessageIds - messageId
                        else it.failedMessageIds + (messageId to failed),
                        missingLanguages = if (needed == null) it.missingLanguages - messageId
                        else it.missingLanguages + (messageId to needed)
                    )
                }
            }
        }
    }

    private suspend fun detect(context: Context, source: File): LanguageChoice {
        val start = SpeechReader(source).use { reader ->
            val pcm = ShortArray(DETECT_SAMPLES)
            var count = 0
            while (count < pcm.size) {
                currentCoroutineContext().ensureActive()
                val chunk = reader.read() ?: break
                val n = minOf(chunk.size, pcm.size - count)
                chunk.copyInto(pcm, count, 0, n)
                count += n
            }
            pcm.copyOf(count)
        }
        val heard = VoiceTranscriber.detect(
            detector = file(context, TranscriptCatalog.LANGUAGE_DETECTOR.name).path,
            vad = file(context, TranscriptCatalog.VAD.name).path,
            candidates = TranscriptCatalog.LANGUAGES.map { it.spokenCode }.distinct(),
            pcm = start
        )
        return chooseLanguage(
            heard,
            TranscriptCatalog.deviceLanguage(Locale.getDefault()),
            _state.value.downloadedFiles.keys
        )
    }

    internal sealed interface LanguageChoice {
        data class Use(val language: TranscriptLanguage) : LanguageChoice
        data class Download(val language: TranscriptLanguage) : LanguageChoice
        data object NoSpeech : LanguageChoice
    }

    /**
     * Which language to write a message in, from what the detector heard (best first). When it isn't
     * sure, the phone's own language wins, then one that's already downloaded: close languages such
     * as Hindi and Urdu are easy to mix up. A download is only offered when it's likely the right one.
     */
    internal fun chooseLanguage(
        heard: List<Pair<String, Float>>,
        device: TranscriptLanguage,
        downloaded: Set<String>
    ): LanguageChoice {
        if (heard.isEmpty()) return LanguageChoice.NoSpeech
        val known = heard.mapNotNull { (code, p) -> TranscriptCatalog.spoken(code, device)?.let { it to p } }
        val (best, chance) = known.firstOrNull() ?: return LanguageChoice.NoSpeech
        // Mostly "other": a language nothing here can write.
        if (heard.any { (code, p) -> p > 0.5f && TranscriptCatalog.spoken(code, device) == null }) {
            return LanguageChoice.NoSpeech
        }
        val ready = known.filter { (language, p) -> language.modelFile in downloaded && p >= PLAUSIBLE }
        val pick = ready.firstOrNull { it.first == device }
            ?: ready.firstOrNull()
            // Only a guess: rather one that's here than a download for nothing.
            ?: known.firstOrNull { (language, _) -> chance < 0.5f && language.modelFile in downloaded }
        return when {
            pick != null -> LanguageChoice.Use(pick.first)
            else -> LanguageChoice.Download(best)
        }
    }

    private const val PLAUSIBLE = 0.4f

    private suspend fun transcribe(
        context: Context,
        messageId: String,
        source: File,
        language: TranscriptLanguage,
        names: List<String>
    ): String {
        val job = currentCoroutineContext()
        idleUnloadJob?.cancel()
        try {
            val handle = load(context, language.modelFile)
            return SpeechReader(source).use { reader ->
                VoiceTranscriber.transcribe(
                    handle = handle,
                    language = language.modelCode,
                    names = names.map { it.removePrefix("~").trim() }
                        .filter { name -> name.any(Char::isLetter) }
                        .distinct(),
                    io = object : VoiceTranscriber.Io {
                        override fun read(): ShortArray? {
                            job.ensureActive()
                            return reader.read()
                        }

                        override fun onText(text: String): Boolean {
                            _state.update { it.copy(liveTexts = it.liveTexts + (messageId to text)) }
                            return job.isActive
                        }
                    }
                ).orEmpty()
            }
        } finally {
            scheduleIdleUnload()
        }
    }

    /** Keeps the last model in memory for a while, as people often play a few messages in a row. */
    private fun load(context: Context, model: String): Long {
        if (loadedModel == model && loadedHandle != 0L) return loadedHandle
        unload()
        loadedHandle = VoiceTranscriber.open(
            model = file(context, model).path,
            vad = file(context, TranscriptCatalog.VAD.name).path,
            paragraphs = file(context, TranscriptCatalog.PARAGRAPHS.name).path
        )
        loadedModel = model
        return loadedHandle
    }

    private fun unload() {
        val handle = loadedHandle
        loadedHandle = 0L
        loadedModel = null
        if (handle != 0L) VoiceTranscriber.close(handle)
    }

    private fun scheduleIdleUnload() {
        idleUnloadJob?.cancel()
        idleUnloadJob = scope.launch {
            delay(MODEL_IDLE_UNLOAD_MS)
            withContext(worker) { unload() }
        }
    }

    private fun ensureInit(context: Context) {
        if (prefs == null) init(context)
    }
}
