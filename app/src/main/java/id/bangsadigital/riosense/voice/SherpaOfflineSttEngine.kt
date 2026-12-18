package id.bangsadigital.riosense.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import id.bangsadigital.riosense.BuildConfig
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Embedded offline streaming Indonesian Speech-to-Text engine powered by Sherpa-ONNX Zipformer2-ID (INT8).
 *
 * - Works completely without Google App / Speech Services (e.g. Nakamichi Head Units) or offline packs.
 * - Lazy-loads on demand (0 MB startup RAM) and auto-unloads after 3 minutes of inactivity.
 * - Streams audio directly into the transducer decoder and emits live partial transcripts.
 * - Releases the microphone before releasing control so [WakeWordService] resumes promptly.
 */
class SherpaOfflineSttEngine(context: Context) {

    companion object {
        private const val TAG = "RioSenseOfflineStt"

        private const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 800 // 50 ms
        private const val MAX_PENDING_FRAMES = 60 // up to 3.0 s during cold model load
        private const val MAX_STREAM_FRAMES = 180 // 9.0 s max utterance
        private const val NO_SPEECH_MAX_FRAMES = 110 // 5.5 s timeout if nothing spoken
        private const val EMPTY_ENDPOINT_MIN_FRAMES = 85 // 4.25 s before early endpoint on empty text
        private const val TAIL_PAD_SAMPLES = 4_800 // 300 ms silence tail flush

        private val ID_LOCALE = Locale("id", "ID")
        private val WHITESPACE_REGEX = Regex("\\s+")
    }

    private data class RecorderSession(
        val recorder: AudioRecord,
        val aec: AcousticEchoCanceler?,
        val ns: NoiseSuppressor?
    )

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionSeq = AtomicLong(0L)

    @Volatile private var stopRequested = false
    @Volatile private var cancelled = false
    @Volatile private var activeSessionId = 0L

    val isActive: Boolean
        get() = activeSessionId != 0L && !cancelled

    fun startCapture(
        language: AppLanguage,
        onLoading: () -> Unit,
        onListening: () -> Unit,
        onPartialResult: (String) -> Unit = {},
        onAudioLevel: (Float) -> Unit,
        onProcessing: () -> Unit,
        onResult: (String) -> Unit,
        onNoSpeech: () -> Unit,
        onError: (String) -> Unit
    ) {
        val mySession = sessionSeq.incrementAndGet()
        activeSessionId = mySession
        stopRequested = false
        cancelled = false
        // Keeps the shared Zipformer2-ID model resident for this session; released in the thread's finally.
        ZipformerIdModel.pin()

        fun isCurrent(): Boolean = !cancelled && activeSessionId == mySession

        thread(name = "riosense-offline-stt-$mySession", isDaemon = true) {
            var recorderSession: RecorderSession? = null
            var stream: OnlineStream? = null
            try {
                // Preload Zipformer2-ID in background while opening mic immediately so opening words aren't lost
                if (ZipformerIdModel.recognizer == null) {
                    thread(name = "riosense-stt-preload-$mySession", isDaemon = true) {
                        ZipformerIdModel.ensureLoaded(appContext)
                    }
                }

                recorderSession = openRecorder()
                if (recorderSession == null && isCurrent()) {
                    Thread.sleep(60L)
                    if (isCurrent()) recorderSession = openRecorder()
                }
                if (!isCurrent()) {
                    releaseRecorder(recorderSession)
                    recorderSession = null
                    return@thread
                }
                if (recorderSession == null) {
                    activeSessionId = 0L
                    mainHandler.post {
                        val msg = if (language == AppLanguage.ID) {
                            "Mikrofon tidak tersedia saat ini."
                        } else {
                            "Microphone is currently unavailable."
                        }
                        onError(msg)
                    }
                    return@thread
                }

                mainHandler.post { if (isCurrent()) onListening() }

                val shorts = ShortArray(FRAME_SAMPLES)
                val pendingFrames = ArrayDeque<FloatArray>(MAX_PENDING_FRAMES + 1)
                var activeRec: OnlineRecognizer? = ZipformerIdModel.recognizer

                var hpPrevX = 0f
                var hpPrevY = 0f
                var totalFrames = 0
                var readErrors = 0
                var lastLevelPostMs = 0L
                var maxAbsObserved = 0f
                var lastPartial = ""

                while (isCurrent() && !stopRequested) {
                    val read = recorderSession.recorder.read(shorts, 0, shorts.size)
                    if (read <= 0) {
                        if (++readErrors >= 6) break
                        continue
                    }
                    readErrors = 0
                    totalFrames++

                    val frame = FloatArray(read)
                    var sumSq = 0.0
                    var frameMaxAbs = 0f
                    for (i in 0 until read) {
                        val x = shorts[i].toInt() / 32768.0f
                        val y = 0.9677f * (hpPrevY + x - hpPrevX)
                        hpPrevX = x
                        hpPrevY = y
                        val clamped = y.coerceIn(-0.98f, 0.98f)
                        frame[i] = clamped
                        val ay = abs(clamped)
                        if (ay > frameMaxAbs) frameMaxAbs = ay
                        sumSq += (clamped * clamped).toDouble()
                    }

                    val rms = sqrt(sumSq / read.coerceAtLeast(1)).toFloat()
                    if (frameMaxAbs > maxAbsObserved) maxAbsObserved = frameMaxAbs

                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastLevelPostMs >= 80L) {
                        lastLevelPostMs = nowMs
                        onAudioLevel((rms * 10f).coerceIn(0f, 1f))
                    }

                    val recNow = activeRec ?: ZipformerIdModel.recognizer?.also { activeRec = it }
                    if (recNow == null) {
                        if (pendingFrames.size >= MAX_PENDING_FRAMES) pendingFrames.removeFirst()
                        pendingFrames.addLast(frame)
                    } else {
                        val activeStream = stream ?: recNow.createStream().also { created ->
                            stream = created
                            while (pendingFrames.isNotEmpty() && isCurrent()) {
                                created.acceptWaveform(pendingFrames.removeFirst(), SAMPLE_RATE)
                                while (recNow.isReady(created)) recNow.decode(created)
                            }
                        }

                        activeStream.acceptWaveform(frame, SAMPLE_RATE)
                        while (recNow.isReady(activeStream)) {
                            recNow.decode(activeStream)
                        }

                        val partialFormatted = formatTranscript(recNow.getResult(activeStream).text)
                        if (partialFormatted.isNotBlank() && partialFormatted != lastPartial) {
                            lastPartial = partialFormatted
                            mainHandler.post { if (isCurrent()) onPartialResult(partialFormatted) }
                        }

                        val endpointReached = recNow.isEndpoint(activeStream) &&
                            (lastPartial.isNotBlank() || totalFrames >= EMPTY_ENDPOINT_MIN_FRAMES)
                        if (endpointReached) break
                    }

                    if (totalFrames >= MAX_STREAM_FRAMES) break
                    if (lastPartial.isBlank() && totalFrames >= NO_SPEECH_MAX_FRAMES && recNow != null) break
                }

                // Release mic promptly so WakeWordService isn't held up during finalization
                releaseRecorder(recorderSession)
                recorderSession = null

                if (!isCurrent()) return@thread

                if (activeRec == null) {
                    if (ZipformerIdModel.recognizer == null) {
                        mainHandler.post { if (isCurrent()) onLoading() }
                    }
                    activeRec = ZipformerIdModel.ensureLoaded(appContext)
                    if (!isCurrent()) return@thread
                    if (activeRec == null) {
                        activeSessionId = 0L
                        mainHandler.post {
                            val msg = if (language == AppLanguage.ID) {
                                "Gagal memuat model suara offline."
                            } else {
                                "Failed to load offline voice model."
                            }
                            onError(msg)
                        }
                        return@thread
                    }
                }

                val recFinal = activeRec ?: return@thread
                val finalStream = stream ?: recFinal.createStream().also { created ->
                    stream = created
                    while (pendingFrames.isNotEmpty() && isCurrent()) {
                        created.acceptWaveform(pendingFrames.removeFirst(), SAMPLE_RATE)
                        while (recFinal.isReady(created)) recFinal.decode(created)
                    }
                }

                mainHandler.post { if (isCurrent()) onProcessing() }

                finalStream.acceptWaveform(FloatArray(TAIL_PAD_SAMPLES), SAMPLE_RATE)
                finalStream.inputFinished()
                while (recFinal.isReady(finalStream)) {
                    recFinal.decode(finalStream)
                }

                if (!isCurrent()) return@thread

                val rawText = recFinal.getResult(finalStream).text
                val cleaned = formatTranscript(rawText)
                val durMs = totalFrames * FRAME_SAMPLES * 1000 / SAMPLE_RATE

                VoiceDebugLog.log(
                    appContext,
                    TAG,
                    "uiLang=$language durMs=$durMs maxAbs=${"%.4f".format(maxAbsObserved)} " +
                        "raw=\"$rawText\" cleaned=\"$cleaned\""
                )

                activeSessionId = 0L
                mainHandler.post {
                    if (cleaned.isNotBlank()) onResult(cleaned) else onNoSpeech()
                }
            } catch (err: Throwable) {
                if (BuildConfig.DEBUG) android.util.Log.e(TAG, "Offline STT failure", err)
                if (activeSessionId == mySession) activeSessionId = 0L
                if (!cancelled) {
                    mainHandler.post {
                        val msg = if (language == AppLanguage.ID) {
                            "Terjadi gangguan saat memproses suara offline."
                        } else {
                            "Error processing offline speech."
                        }
                        onError(msg)
                    }
                }
            } finally {
                runCatching { stream?.release() }
                releaseRecorder(recorderSession)
                ZipformerIdModel.unpin()
            }
        }
    }

    /** Stops capture early and finalizes any speech streamed so far. */
    fun stopAndDecode() {
        stopRequested = true
    }

    /** Aborts any active capture without emitting results. */
    fun cancel() {
        cancelled = true
        stopRequested = true
        activeSessionId = 0L
    }

    /** Releases active capture; the shared Zipformer2 model unloads once no one else (e.g. wake word) pins it. */
    fun destroy() {
        cancel()
        ZipformerIdModel.scheduleUnloadIfIdle(delayMs = 0L)
    }

    private fun formatTranscript(raw: String): String {
        val collapsed = WHITESPACE_REGEX.replace(raw, " ")
            .trim()
            .trim('.', ',', '!', '?', ';', ':')
            .trim()
        if (collapsed.isEmpty()) return ""
        val lower = collapsed.lowercase(ID_LOCALE)
        return lower.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(ID_LOCALE) else ch.toString()
        }
    }

    private fun openRecorder(): RecorderSession? = runCatching {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@runCatching null
        }
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        // Prefer MIC first for full volume on HU / MediaTek HALs; never use VOICE_COMMUNICATION or hardware AGC
        val sources = listOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.DEFAULT
        )
        var rec: AudioRecord? = null
        var chosenSource = -1
        for (source in sources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf, FRAME_SAMPLES * 8)
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                rec = candidate
                chosenSource = source
                break
            } else {
                runCatching { candidate?.release() }
            }
        }
        val activeRec = rec ?: return@runCatching null
        val sessionId = activeRec.audioSessionId
        val aec = runCatching {
            if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(sessionId)?.apply { enabled = true } else null
        }.getOrNull()
        val ns = runCatching {
            if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(sessionId)?.apply { enabled = true } else null
        }.getOrNull()
        activeRec.startRecording()
        if (activeRec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            releaseRecorder(RecorderSession(activeRec, aec, ns))
            return@runCatching null
        }
        VoiceDebugLog.log(
            appContext,
            TAG,
            "stt mic source=$chosenSource aec=${aec?.enabled == true} ns=${ns?.enabled == true} agc=false"
        )
        RecorderSession(activeRec, aec, ns)
    }.getOrNull()

    private fun releaseRecorder(session: RecorderSession?) {
        session?.let {
            runCatching { it.aec?.release() }
            runCatching { it.ns?.release() }
            runCatching { it.recorder.stop() }
            runCatching { it.recorder.release() }
        }
    }
}

/**
 * Process-wide holder for the Zipformer2-ID recognizer, shared by [SherpaOfflineSttEngine] (voice commands)
 * and [WakeWordService] (second-stage wake word verification) so the ~70 MB model is loaded at most once.
 *
 * Users [pin] before use and [unpin] after; the model unloads [IDLE_UNLOAD_MS] after the last unpin.
 */
internal object ZipformerIdModel {
    private const val TAG = "RioSenseOfflineStt"
    private const val STT_ENCODER = "stt/zipformer-id-encoder.int8.onnx"
    private const val STT_DECODER = "stt/zipformer-id-decoder.onnx"
    private const val STT_JOINER = "stt/zipformer-id-joiner.onnx"
    private const val STT_TOKENS = "stt/zipformer-id-tokens.txt"
    private const val SAMPLE_RATE = 16_000
    private const val IDLE_UNLOAD_MS = 180_000L

    /** Serializes the slow model load; never taken on the main thread. */
    private val loadLock = Any()
    /** Guards [pins] and the publish/release of [recognizer]; held only briefly. */
    private val stateLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pins = 0
    private var appContext: Context? = null

    @Volatile
    var recognizer: OnlineRecognizer? = null
        private set

    private val unloadRunnable = Runnable {
        thread(name = "riosense-stt-unload", isDaemon = true) { unloadIfIdle() }
    }

    fun pin() {
        synchronized(stateLock) { pins++ }
        mainHandler.removeCallbacks(unloadRunnable)
    }

    fun unpin() {
        val idle = synchronized(stateLock) {
            pins = (pins - 1).coerceAtLeast(0)
            pins == 0
        }
        if (idle) scheduleUnloadIfIdle(IDLE_UNLOAD_MS)
    }

    fun scheduleUnloadIfIdle(delayMs: Long) {
        mainHandler.removeCallbacks(unloadRunnable)
        mainHandler.postDelayed(unloadRunnable, delayMs)
    }

    /** Blocking load (call off the main thread). Returns null if the model cannot be initialized. */
    fun ensureLoaded(context: Context): OnlineRecognizer? {
        recognizer?.let { return it }
        val loaded = synchronized(loadLock) {
            recognizer?.let { return@synchronized it }
            val ctx = context.applicationContext
            appContext = ctx
            runCatching {
                val config = OnlineRecognizerConfig(
                    featConfig = FeatureConfig(
                        sampleRate = SAMPLE_RATE,
                        featureDim = 80
                    ),
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = STT_ENCODER,
                            decoder = STT_DECODER,
                            joiner = STT_JOINER
                        ),
                        tokens = STT_TOKENS,
                        numThreads = 2,
                        debug = BuildConfig.DEBUG,
                        provider = "cpu",
                        modelType = "zipformer2"
                    ),
                    endpointConfig = EndpointConfig(
                        rule1 = EndpointRule(false, 4.5f, 0.0f),
                        rule2 = EndpointRule(true, 1.0f, 0.0f),
                        rule3 = EndpointRule(false, 0.0f, 9.0f)
                    ),
                    enableEndpoint = true,
                    decodingMethod = "greedy_search"
                )
                OnlineRecognizer(assetManager = ctx.assets, config = config).also { created ->
                    synchronized(stateLock) { recognizer = created }
                    VoiceDebugLog.log(ctx, TAG, "Zipformer2-ID loaded (streaming)")
                }
            }.onFailure { err ->
                android.util.Log.e(TAG, "Failed to initialize Zipformer2-ID", err)
                VoiceDebugLog.log(ctx, TAG, "Zipformer2-ID init failed: ${err.message}")
            }.getOrNull()
        }
        // Loaded for a user who has already unpinned (e.g. cancelled during cold load): still unload later.
        if (loaded != null && synchronized(stateLock) { pins == 0 }) scheduleUnloadIfIdle(IDLE_UNLOAD_MS)
        return loaded
    }

    private fun unloadIfIdle() = synchronized(loadLock) {
        val released = synchronized(stateLock) {
            if (pins > 0) return@synchronized false
            val current = recognizer ?: return@synchronized false
            recognizer = null
            runCatching { current.release() }
            true
        }
        if (released) appContext?.let { VoiceDebugLog.log(it, TAG, "Zipformer2-ID unloaded on idle") }
    }
}
