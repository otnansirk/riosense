package id.bangsadigital.riosense.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import id.bangsadigital.riosense.BuildConfig
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Embedded offline Speech-to-Text engine powered by Sherpa-ONNX Whisper Base (INT8).
 *
 * - Works completely without Google App / Speech Services (e.g. Android Head Units) or offline packs.
 * - Lazy-loads on demand (0 MB startup RAM) and auto-unloads after 3 minutes of inactivity.
 * - Releases the microphone before Whisper decoding runs so [WakeWordService] resumes promptly.
 */
class SherpaOfflineSttEngine(context: Context) {

    companion object {
        private const val TAG = "RioSenseOfflineStt"
        private const val STT_ENCODER = "stt/base-encoder.int8.onnx"
        private const val STT_DECODER = "stt/base-decoder.int8.onnx"
        private const val STT_TOKENS = "stt/base-tokens.txt"

        private const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 800 // 50 ms
        private const val PRE_ROLL_FRAMES = 8 // 400 ms pre-roll
        private const val CALIBRATION_FRAMES = 5 // 250 ms ambient baseline
        private const val END_SILENCE_FRAMES = 24 // ~1.2 s trailing silence
        private const val NO_SPEECH_TIMEOUT_FRAMES = 110 // ~5.5 s
        private const val MAX_SPEECH_FRAMES = 160 // 8.0 s
        private const val MIN_DECODE_SAMPLES = 4_000 // 250 ms
        private const val IDLE_UNLOAD_MS = 180_000L

        private val BRACKET_NOISE_REGEX = Regex("\\[[^\\]]*]|\\([^)]*\\)|<\\|[^|]*\\|>")
        private val WHITESPACE_REGEX = Regex("\\s+")
    }

    private data class RecorderSession(
        val recorder: AudioRecord,
        val aec: AcousticEchoCanceler?,
        val ns: NoiseSuppressor?,
        val agc: AutomaticGainControl?
    )

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val modelLock = Any()
    private val sessionSeq = AtomicLong(0L)

    @Volatile private var recognizer: OfflineRecognizer? = null
    @Volatile private var stopRequested = false
    @Volatile private var cancelled = false
    @Volatile private var activeSessionId = 0L

    private val idleUnloadRunnable = Runnable {
        thread(name = "riosense-stt-unload", isDaemon = true) { unload() }
    }

    val isActive: Boolean
        get() = activeSessionId != 0L && !cancelled

    fun startCapture(
        language: AppLanguage,
        onLoading: () -> Unit,
        onListening: () -> Unit,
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
        mainHandler.removeCallbacks(idleUnloadRunnable)

        fun isCurrent(): Boolean = !cancelled && activeSessionId == mySession

        thread(name = "riosense-offline-stt-$mySession", isDaemon = true) {
            var recorderSession: RecorderSession? = null
            try {
                if (recognizer == null) {
                    if (isCurrent()) mainHandler.post { if (isCurrent()) onLoading() }
                }
                val rec = ensureLoaded()
                if (!isCurrent()) return@thread
                if (rec == null) {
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

                recorderSession = openRecorder()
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

                val capturedChunks = captureWithVad(
                    activeRec = recorderSession.recorder,
                    isCurrent = ::isCurrent,
                    onAudioLevel = { level -> mainHandler.post { if (isCurrent()) onAudioLevel(level) } }
                )

                // Release mic immediately so WakeWordService isn't blocked during Whisper decoding
                releaseRecorder(recorderSession)
                recorderSession = null

                if (!isCurrent()) return@thread

                val totalSamples = capturedChunks.sumOf { it.size }
                if (totalSamples < MIN_DECODE_SAMPLES) {
                    activeSessionId = 0L
                    scheduleIdleUnload()
                    mainHandler.post { onNoSpeech() }
                    return@thread
                }

                mainHandler.post { if (isCurrent()) onProcessing() }

                val pcm = FloatArray(totalSamples)
                var offset = 0
                for (chunk in capturedChunks) {
                    chunk.copyInto(pcm, destinationOffset = offset)
                    offset += chunk.size
                }

                var maxAbs = 0f
                for (sample in pcm) {
                    val a = abs(sample)
                    if (a > maxAbs) maxAbs = a
                }
                val normGain = if (maxAbs in 0.003f..0.85f) {
                    (0.85f / maxAbs).coerceAtMost(16.0f)
                } else {
                    1.0f
                }
                if (normGain != 1.0f) {
                    for (i in pcm.indices) {
                        pcm[i] = (pcm[i] * normGain).coerceIn(-0.98f, 0.98f)
                    }
                }

                val (rawText, detectedLang) = decodePcm(rec, pcm)
                if (!isCurrent()) return@thread

                val cleaned = cleanTranscript(rawText)
                VoiceDebugLog.log(
                    appContext,
                    TAG,
                    "uiLang=$language detectedLang=$detectedLang maxAbs=${"%.4f".format(maxAbs)} " +
                        "gain=${"%.2f".format(normGain)} durMs=${totalSamples * 1000 / SAMPLE_RATE} " +
                        "raw=\"$rawText\" cleaned=\"$cleaned\""
                )

                activeSessionId = 0L
                scheduleIdleUnload()
                mainHandler.post {
                    if (cleaned.isNotBlank()) onResult(cleaned) else onNoSpeech()
                }
            } catch (err: Throwable) {
                if (BuildConfig.DEBUG) android.util.Log.e(TAG, "Offline STT failure", err)
                if (activeSessionId == mySession) activeSessionId = 0L
                scheduleIdleUnload()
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
                releaseRecorder(recorderSession)
            }
        }
    }

    /** Stops capture early and decodes any speech collected so far. */
    fun stopAndDecode() {
        stopRequested = true
    }

    /** Aborts any active capture without emitting results. */
    fun cancel() {
        cancelled = true
        stopRequested = true
        activeSessionId = 0L
    }

    /** Releases active capture and unloads the Whisper ONNX runtime from memory. */
    fun destroy() {
        cancel()
        mainHandler.removeCallbacks(idleUnloadRunnable)
        thread(name = "riosense-stt-destroy", isDaemon = true) { unload() }
    }

    private fun captureWithVad(
        activeRec: AudioRecord,
        isCurrent: () -> Boolean,
        onAudioLevel: (Float) -> Unit
    ): List<FloatArray> {
        val shorts = ShortArray(FRAME_SAMPLES)
        val preRoll = ArrayDeque<FloatArray>(PRE_ROLL_FRAMES + 1)
        val speechChunks = ArrayList<FloatArray>(MAX_SPEECH_FRAMES)

        var hpPrevX = 0f
        var hpPrevY = 0f
        var frameIndex = 0
        var noiseSum = 0f
        var noiseRms = 0.01f
        var speechStarted = false
        var loudStreak = 0
        var quietFrames = 0
        var speechFrames = 0
        var readErrors = 0
        var lastLevelPostMs = 0L

        while (isCurrent() && !stopRequested) {
            val read = activeRec.read(shorts, 0, shorts.size)
            if (read <= 0) {
                if (++readErrors >= 6) break
                continue
            }
            readErrors = 0

            val frame = FloatArray(read)
            var sumSq = 0.0
            for (i in 0 until read) {
                val x = shorts[i].toInt() / 32768.0f
                val y = 0.9677f * (hpPrevY + x - hpPrevX)
                hpPrevX = x
                hpPrevY = y
                frame[i] = y
                sumSq += (y * y).toDouble()
            }

            val rms = sqrt(sumSq / read.coerceAtLeast(1)).toFloat()
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastLevelPostMs >= 80L) {
                lastLevelPostMs = nowMs
                onAudioLevel((rms * 10f).coerceIn(0f, 1f))
            }

            frameIndex++
            if (frameIndex <= CALIBRATION_FRAMES) {
                noiseSum += rms
                noiseRms = (noiseSum / frameIndex).coerceIn(0.0015f, 0.035f)
                if (preRoll.size >= PRE_ROLL_FRAMES) preRoll.removeFirst()
                preRoll.addLast(frame)
                continue
            }

            val speechThr = maxOf(0.0045f, noiseRms * 2.2f)
            val isSpeechFrame = rms >= speechThr

            if (!speechStarted) {
                if (preRoll.size >= PRE_ROLL_FRAMES) preRoll.removeFirst()
                preRoll.addLast(frame)

                if (isSpeechFrame) {
                    loudStreak++
                    if (loudStreak >= 2) {
                        speechStarted = true
                        speechChunks.addAll(preRoll)
                        speechFrames = speechChunks.size
                        quietFrames = 0
                    }
                } else {
                    loudStreak = 0
                    noiseRms = (noiseRms * 0.92f + rms * 0.08f).coerceIn(0.0015f, 0.035f)
                    if (frameIndex >= NO_SPEECH_TIMEOUT_FRAMES) break
                }
            } else {
                speechChunks.add(frame)
                speechFrames++
                if (isSpeechFrame) {
                    quietFrames = 0
                } else {
                    quietFrames++
                }
                if (quietFrames >= END_SILENCE_FRAMES || speechFrames >= MAX_SPEECH_FRAMES) break
            }
        }

        // If the user tapped stop during speech or before timeout with voice captured, return it
        return if (speechStarted) speechChunks else emptyList()
    }

    private fun decodePcm(rec: OfflineRecognizer, pcm: FloatArray): Pair<String, String> {
        val stream = rec.createStream()
        return try {
            stream.acceptWaveform(pcm, SAMPLE_RATE)
            rec.decode(stream)
            val res = rec.getResult(stream)
            res.text to res.lang
        } finally {
            runCatching { stream.release() }
        }
    }

    private fun cleanTranscript(raw: String): String {
        val stripped = BRACKET_NOISE_REGEX.replace(raw, " ")
        return WHITESPACE_REGEX.replace(stripped, " ")
            .trim()
            .trim('.', ',', '!', '?', ';', ':')
            .trim()
    }

    private fun ensureLoaded(): OfflineRecognizer? = synchronized(modelLock) {
        recognizer?.let { return@synchronized it }

        return@synchronized runCatching {
            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(
                    sampleRate = SAMPLE_RATE,
                    featureDim = 80
                ),
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = STT_ENCODER,
                        decoder = STT_DECODER,
                        language = "",
                        task = "transcribe",
                        tailPaddings = 1000
                    ),
                    tokens = STT_TOKENS,
                    numThreads = 2,
                    debug = BuildConfig.DEBUG,
                    provider = "cpu",
                    modelType = ""
                )
            )
            OfflineRecognizer(assetManager = appContext.assets, config = config).also {
                recognizer = it
                VoiceDebugLog.log(appContext, TAG, "Whisper Base loaded (auto-bilingual)")
            }
        }.onFailure { err ->
            android.util.Log.e(TAG, "Failed to initialize Whisper Base", err)
            VoiceDebugLog.log(appContext, TAG, "Whisper Base init failed: ${err.message}")
        }.getOrNull()
    }

    private fun scheduleIdleUnload() {
        mainHandler.removeCallbacks(idleUnloadRunnable)
        mainHandler.postDelayed(idleUnloadRunnable, IDLE_UNLOAD_MS)
    }

    private fun unload() = synchronized(modelLock) {
        if (activeSessionId != 0L) return@synchronized
        val current = recognizer ?: return@synchronized
        runCatching { current.release() }
        recognizer = null
        VoiceDebugLog.log(appContext, TAG, "Whisper Base unloaded on idle")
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
        // Prefer MIC first for full volume on HU / MediaTek HALs; never use VOICE_COMMUNICATION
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
        val agc = runCatching {
            if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(sessionId)?.apply { enabled = true } else null
        }.getOrNull()
        activeRec.startRecording()
        if (activeRec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            releaseRecorder(RecorderSession(activeRec, aec, ns, agc))
            return@runCatching null
        }
        VoiceDebugLog.log(
            appContext,
            TAG,
            "stt mic source=$chosenSource aec=${aec?.enabled == true} ns=${ns?.enabled == true} agc=${agc?.enabled == true}"
        )
        RecorderSession(activeRec, aec, ns, agc)
    }.getOrNull()

    private fun releaseRecorder(session: RecorderSession?) {
        session?.let {
            runCatching { it.aec?.release() }
            runCatching { it.ns?.release() }
            runCatching { it.agc?.release() }
            runCatching { it.recorder.stop() }
            runCatching { it.recorder.release() }
        }
    }
}
