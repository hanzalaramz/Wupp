package com.wa.beastclient.core.calling

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.wa.bridge.whatsbridge.Whatsbridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

enum class CallNoiseSuppressionMode(val storageKey: String) {
    AUTO("auto"),
    RNNOISE("rnnoise"),
    DEEPFILTER("deepfilter"),
    WEBRTC_STANDARD("webrtc_standard");

    companion object {
        fun fromStorageKey(raw: String?): CallNoiseSuppressionMode =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class DeepFilterDownloadState {
    NOT_ELIGIBLE,
    IDLE,
    DOWNLOADING,
    READY,
    FAILED
}

data class ResolvedNoiseSuppression(
    val engineCode: Int,
    val modelPath: String?
)

internal const val NS_ENGINE_WEBRTC_STANDARD = 0
internal const val NS_ENGINE_RNNOISE = 1
internal const val NS_ENGINE_DEEPFILTER = 2

internal fun isDeviceEligibleForDeepFilterSpecs(
    nativeSupported: Boolean,
    cpuCores: Int,
    totalRamBytes: Long,
    isLowRam: Boolean
): Boolean {
    val minRamBytes = 4L * 1024L * 1024L * 1024L // 4 GiB
    return nativeSupported && !isLowRam && cpuCores >= 6 && totalRamBytes >= minRamBytes
}

internal fun resolveNoiseSuppressionPlan(
    mode: CallNoiseSuppressionMode,
    deviceEligible: Boolean,
    nativeSupported: Boolean,
    modelFilePath: String?
): ResolvedNoiseSuppression {
    val hasModel = !modelFilePath.isNullOrBlank()
    return when (mode) {
        CallNoiseSuppressionMode.WEBRTC_STANDARD ->
            ResolvedNoiseSuppression(NS_ENGINE_WEBRTC_STANDARD, null)
        CallNoiseSuppressionMode.RNNOISE ->
            ResolvedNoiseSuppression(NS_ENGINE_RNNOISE, null)
        CallNoiseSuppressionMode.DEEPFILTER ->
            if (nativeSupported && hasModel) {
                ResolvedNoiseSuppression(NS_ENGINE_DEEPFILTER, modelFilePath)
            } else {
                ResolvedNoiseSuppression(NS_ENGINE_RNNOISE, null)
            }
        CallNoiseSuppressionMode.AUTO ->
            if (deviceEligible && hasModel) {
                ResolvedNoiseSuppression(NS_ENGINE_DEEPFILTER, modelFilePath)
            } else {
                ResolvedNoiseSuppression(NS_ENGINE_RNNOISE, null)
            }
    }
}

/**
 * Manages two-tier neural call noise suppression:
 * - Built-in pure-Rust `nnnoiseless` (RNNoise) works immediately on all devices.
 * - Optional `DeepFilterNet3` Studio model (~7.6 MiB) is downloaded quietly in the
 *   background on eligible 64-bit devices over unmetered Wi-Fi with SHA-256 verification.
 */
object CallNoiseSuppressionManager {
    private const val TAG = "CallNoiseSuppression"

    // Pinned immutable commit of Rikorose/DeepFilterNet (MIT / Apache-2.0)
    internal const val MODEL_URL =
        "https://raw.githubusercontent.com/Rikorose/DeepFilterNet/7b14b895fe7fc42cab72b4a4c1e49c982bd6404b/models/DeepFilterNet3_onnx.tar.gz"
    internal const val MODEL_SHA256 =
        "c94d91f70911001c946e0fabb4aa9adc37045f45a03b56008cb0c8244cb63616"
    private const val MODEL_DIR_NAME = "audio_models"
    private const val MODEL_FILE_NAME = "DeepFilterNet3_onnx.tar.gz"
    private const val MIN_EXPECTED_BYTES = 1_000_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloading = AtomicBoolean(false)
    private val scheduledInitial = AtomicBoolean(false)

    private val _downloadState = MutableStateFlow(DeepFilterDownloadState.IDLE)
    val downloadState: StateFlow<DeepFilterDownloadState> = _downloadState.asStateFlow()

    fun modelFile(context: Context): File =
        File(File(context.applicationContext.filesDir, MODEL_DIR_NAME), MODEL_FILE_NAME)

    fun isNativeDeepFilterSupported(): Boolean =
        runCatching { Whatsbridge.isDeepFilterSupported() }.getOrDefault(false)

    fun isDeviceEligibleForDeepFilter(context: Context): Boolean {
        val nativeSupported = isNativeDeepFilterSupported()
        if (!nativeSupported) return false
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val isLowRam = am?.isLowRamDevice ?: true
        val totalRam = memInfo.totalMem
        val cores = Runtime.getRuntime().availableProcessors()
        return isDeviceEligibleForDeepFilterSpecs(
            nativeSupported = true,
            cpuCores = cores,
            totalRamBytes = totalRam,
            isLowRam = isLowRam
        )
    }

    fun isModelReady(context: Context): Boolean {
        val f = modelFile(context)
        return f.isFile && f.length() >= MIN_EXPECTED_BYTES
    }

    fun refreshState(context: Context): DeepFilterDownloadState {
        val ctx = context.applicationContext
        val next = when {
            downloading.get() -> DeepFilterDownloadState.DOWNLOADING
            isModelReady(ctx) -> DeepFilterDownloadState.READY
            !isNativeDeepFilterSupported() -> DeepFilterDownloadState.NOT_ELIGIBLE
            !isDeviceEligibleForDeepFilter(ctx) -> DeepFilterDownloadState.NOT_ELIGIBLE
            else -> DeepFilterDownloadState.IDLE
        }
        _downloadState.value = next
        return next
    }

    fun resolveEngineForCall(
        context: Context,
        mode: CallNoiseSuppressionMode
    ): ResolvedNoiseSuppression {
        val ctx = context.applicationContext
        val nativeSupported = isNativeDeepFilterSupported()
        val eligible = isDeviceEligibleForDeepFilter(ctx)
        val readyPath = if (isModelReady(ctx)) modelFile(ctx).absolutePath else null
        return resolveNoiseSuppressionPlan(
            mode = mode,
            deviceEligible = eligible,
            nativeSupported = nativeSupported,
            modelFilePath = readyPath
        )
    }

    /**
     * Schedules a single quiet background download on unmetered Wi-Fi ~15s after app launch
     * if the device is eligible for DeepFilterNet3 and doesn't have the model yet.
     */
    fun scheduleBackgroundDownloadIfEligible(context: Context) {
        val ctx = context.applicationContext
        val current = refreshState(ctx)
        if (current == DeepFilterDownloadState.READY || current == DeepFilterDownloadState.NOT_ELIGIBLE) {
            return
        }
        if (!scheduledInitial.compareAndSet(false, true)) return

        scope.launch {
            delay(15_000L)
            if (isModelReady(ctx)) {
                _downloadState.value = DeepFilterDownloadState.READY
                return@launch
            }
            if (CallStateManager.uiState.value.phase != CallPhase.IDLE) {
                scheduledInitial.set(false)
                return@launch
            }
            if (!isUnmeteredNetwork(ctx)) {
                scheduledInitial.set(false)
                Log.d(TAG, "Deferring DeepFilterNet3 background download until unmetered Wi-Fi")
                return@launch
            }
            downloadModelInternal(ctx, allowMetered = false)
        }
    }

    /**
     * Manually triggers DeepFilterNet3 model download (e.g. from Call Settings).
     */
    fun downloadNow(context: Context, allowMetered: Boolean = true) {
        val ctx = context.applicationContext
        if (!isNativeDeepFilterSupported()) {
            _downloadState.value = DeepFilterDownloadState.NOT_ELIGIBLE
            return
        }
        if (isModelReady(ctx)) {
            _downloadState.value = DeepFilterDownloadState.READY
            return
        }
        scope.launch {
            downloadModelInternal(ctx, allowMetered = allowMetered)
        }
    }

    fun deleteModel(context: Context) {
        val ctx = context.applicationContext
        runCatching {
            val target = modelFile(ctx)
            if (target.exists()) target.delete()
            val tmp = File(target.parentFile, "$MODEL_FILE_NAME.tmp")
            if (tmp.exists()) tmp.delete()
        }
        refreshState(ctx)
    }

    private fun isUnmeteredNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun downloadModelInternal(context: Context, allowMetered: Boolean) {
        if (!downloading.compareAndSet(false, true)) return
        _downloadState.value = DeepFilterDownloadState.DOWNLOADING
        val target = modelFile(context)
        val tmp = File(target.parentFile ?: context.filesDir, "$MODEL_FILE_NAME.tmp")
        var conn: HttpURLConnection? = null
        try {
            if (!allowMetered && !isUnmeteredNetwork(context)) {
                _downloadState.value = DeepFilterDownloadState.IDLE
                return
            }
            target.parentFile?.mkdirs()
            if (tmp.exists()) tmp.delete()

            conn = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Wupp-Android")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code downloading DeepFilterNet3 model")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(16_384)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                        output.write(buf, 0, read)
                    }
                    output.fd.sync()
                }
            }

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(MODEL_SHA256, ignoreCase = true)) {
                tmp.delete()
                throw SecurityException(
                    "DeepFilterNet3 SHA-256 mismatch (got $actualHash)"
                )
            }

            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            Log.i(TAG, "DeepFilterNet3 model verified and installed (${target.length()} bytes)")
            _downloadState.value = DeepFilterDownloadState.READY
        } catch (t: Throwable) {
            runCatching { if (tmp.exists()) tmp.delete() }
            Log.w(TAG, "DeepFilterNet3 model download failed: ${t.message}")
            _downloadState.value = DeepFilterDownloadState.FAILED
        } finally {
            runCatching { conn?.disconnect() }
            downloading.set(false)
        }
    }
}
