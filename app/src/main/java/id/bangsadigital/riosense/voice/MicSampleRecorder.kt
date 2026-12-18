package id.bangsadigital.riosense.voice

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.FileProvider
import id.bangsadigital.riosense.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class MicSampleState {
    object Idle : MicSampleState()
    /** Requested; waiting for [WakeWordService] to have the mic open. */
    object Waiting : MicSampleState()
    data class Recording(val elapsedSec: Int, val totalSec: Int) : MicSampleState()
    data class Done(val wav: File, val log: File, val savedToDownloads: Boolean) : MicSampleState()
    data class Failed(val message: String) : MicSampleState()
}

/**
 * Captures a 30 s sample of exactly what the wake word engine hears (same mic source and audio effects),
 * plus a log of every KWS hit / VAD / verifier decision during the capture, so head-unit wake word
 * behaviour can be replayed and tuned offline. Works in release builds; detections during the capture
 * are logged but do not open the voice assistant.
 *
 * Audio is fed from [WakeWordService]'s listening thread via [onAudio]; [requestStart]/[cancel] come from UI.
 */
object MicSampleRecorder {
    const val DURATION_SEC = 30
    private const val SAMPLE_RATE = 16_000
    private const val DIR = "mic_samples"

    private val _state = MutableStateFlow<MicSampleState>(MicSampleState.Idle)
    val state: StateFlow<MicSampleState> = _state.asStateFlow()

    /** True while samples are being written; [WakeWordService] then logs detections instead of acting on them. */
    val isCapturing: Boolean
        get() = _state.value is MicSampleState.Recording || _state.value is MicSampleState.Waiting

    @Volatile private var cancelRequested = false
    private var out: BufferedOutputStream? = null
    private var wavFile: File? = null
    private var logFile: File? = null
    private var logLines = StringBuilder()
    private var samplesWritten = 0L
    private var startMs = 0L

    fun requestStart() {
        if (isCapturing) return
        cancelRequested = false
        _state.value = MicSampleState.Waiting
    }

    fun cancel() {
        if (isCapturing) cancelRequested = true else _state.value = MicSampleState.Idle
    }

    fun dismiss() {
        if (!isCapturing) _state.value = MicSampleState.Idle
    }

    /** Called on the wake word thread for every raw mic chunk. [describeSetup] is only evaluated at capture start. */
    @Synchronized
    fun onAudio(context: Context, pcm: ShortArray, count: Int, describeSetup: () -> String) {
        if (!isCapturing) return
        if (cancelRequested) {
            abort(deleteFiles = true)
            _state.value = MicSampleState.Idle
            return
        }
        try {
            if (out == null) begin(context, describeSetup())
            val stream = out ?: return
            val bytes = ByteArray(count * 2)
            for (i in 0 until count) {
                val v = pcm[i].toInt()
                bytes[i * 2] = (v and 0xFF).toByte()
                bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
            }
            stream.write(bytes)
            samplesWritten += count
            val elapsed = (samplesWritten / SAMPLE_RATE).toInt()
            val current = _state.value
            if (current !is MicSampleState.Recording || current.elapsedSec != elapsed) {
                _state.value = MicSampleState.Recording(elapsed, DURATION_SEC)
            }
            if (samplesWritten >= DURATION_SEC.toLong() * SAMPLE_RATE) finish(context)
        } catch (err: Throwable) {
            abort(deleteFiles = true)
            _state.value = MicSampleState.Failed(err.message ?: err.javaClass.simpleName)
        }
    }

    /** Appends a timestamped line (seconds into the sample) to the capture log. */
    @Synchronized
    fun event(message: String) {
        if (out == null) return
        val sec = samplesWritten.toDouble() / SAMPLE_RATE
        logLines.append(String.format(Locale.US, "%6.2fs  %s\n", sec, message))
    }

    /** Wake word service stopped or lost the mic mid-capture: keep what was captured if it is useful. */
    @Synchronized
    fun onMicReleased(context: Context, reason: String) {
        if (out == null) return
        event("mic released: $reason")
        if (samplesWritten >= 5L * SAMPLE_RATE) finish(context) else {
            abort(deleteFiles = true)
            _state.value = MicSampleState.Failed(reason)
        }
    }

    fun shareIntent(context: Context, done: MicSampleState.Done): Intent {
        val authority = "${context.packageName}.fileprovider"
        val uris = arrayListOf<Uri>(
            FileProvider.getUriForFile(context, authority, done.wav),
            FileProvider.getUriForFile(context, authority, done.log)
        )
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_SUBJECT, done.wav.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Bagikan sampel mic").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun begin(context: Context, setup: String) {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // keep only the latest sample
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val wav = File(dir, "riosense_mic_$stamp.wav")
        val log = File(dir, "riosense_mic_$stamp.txt")
        wavFile = wav
        logFile = log
        out = BufferedOutputStream(FileOutputStream(wav), 64 * 1024).also { it.write(ByteArray(44)) }
        samplesWritten = 0L
        startMs = SystemClock.elapsedRealtime()
        logLines = StringBuilder()
        logLines.append("RioSense mic sample v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
        logLines.append("device=${Build.MANUFACTURER} ${Build.MODEL} (${Build.HARDWARE}) android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT}\n")
        logLines.append("$setup\n")
        logLines.append("format=16 kHz mono PCM16, raw mic (before RioSense filters/gain)\n\n")
    }

    private fun finish(context: Context) {
        val stream = out ?: return
        val wav = wavFile ?: return
        val log = logFile ?: return
        out = null
        stream.flush()
        stream.close()
        writeWavHeader(wav, samplesWritten)
        logLines.append(String.format(Locale.US, "\nduration=%.1fs\n", samplesWritten.toDouble() / SAMPLE_RATE))
        log.writeText(logLines.toString())
        val saved = copyToDownloads(context, wav, "audio/wav") and copyToDownloads(context, log, "text/plain")
        _state.value = MicSampleState.Done(wav, log, saved)
    }

    private fun abort(deleteFiles: Boolean) {
        runCatching { out?.close() }
        out = null
        if (deleteFiles) {
            wavFile?.delete()
            logFile?.delete()
        }
        cancelRequested = false
    }

    private fun writeWavHeader(file: File, samples: Long) {
        val dataBytes = samples * 2
        RandomAccessFile(file, "rw").use { raf ->
            val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()); h.putInt((36 + dataBytes).toInt()); h.put("WAVE".toByteArray())
            h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(1)
            h.putInt(SAMPLE_RATE); h.putInt(SAMPLE_RATE * 2); h.putShort(2); h.putShort(16)
            h.put("data".toByteArray()); h.putInt(dataBytes.toInt())
            raf.seek(0)
            raf.write(h.array())
        }
    }

    /** Copies into Download/RioSense so it can be pulled off the head unit with a file manager (Android 10+). */
    private fun copyToDownloads(context: Context, file: File, mime: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/RioSense")
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { os -> file.inputStream().use { it.copyTo(os) } } ?: return false
            true
        }.getOrDefault(false)
    }
}
