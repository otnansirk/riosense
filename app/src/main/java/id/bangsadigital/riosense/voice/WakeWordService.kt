package id.bangsadigital.riosense.voice

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import id.bangsadigital.riosense.BuildConfig
import id.bangsadigital.riosense.MainActivity
import id.bangsadigital.riosense.R
import id.bangsadigital.riosense.launcher.CallBridge
import id.bangsadigital.riosense.launcher.CallPhase
import id.bangsadigital.riosense.launcher.ExternalProjectionGuard
import id.bangsadigital.riosense.launcher.ForegroundAppTracker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Debug-only persistent voice log (`filesDir/voice_debug.log`, auto-capped to 16 KB)
 * so KWS and offline STT diagnostics remain inspectable on OEM ROMs that filter logcat.
 */
internal object VoiceDebugLog {
    private const val FILE_NAME = "voice_debug.log"
    private const val MAX_BYTES = 16_384L
    private const val TRIM_KEEP_BYTES = 8_192

    fun log(context: Context, tag: String, msg: String) {
        if (!BuildConfig.DEBUG) return
        android.util.Log.w(tag, msg)
        runCatching {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            synchronized(this) {
                if (file.exists() && file.length() > MAX_BYTES) {
                    val bytes = file.readBytes()
                    val start = (bytes.size - TRIM_KEEP_BYTES).coerceAtLeast(0)
                    file.writeBytes(bytes.copyOfRange(start, bytes.size))
                }
                val ts = android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis())
                file.appendText("$ts [$tag] $msg\n")
            }
        }
    }
}

/**
 * KWS stage tuning. Deliberately permissive: the English-phoneme KWS under-scores Indonesian accents, and every
 * hit is re-checked by the Indonesian STT verifier, so a missed call costs more than an extra verification.
 */
enum class WakeWordSensitivity(val keywordsScore: Float, val keywordsThreshold: Float) {
    STRICT(keywordsScore = 2.0f, keywordsThreshold = 0.12f),
    BALANCED(keywordsScore = 2.5f, keywordsThreshold = 0.08f),
    SENSITIVE(keywordsScore = 3.0f, keywordsThreshold = 0.05f)
}

sealed class WakeEvent {
    /** "Halo Rio" heard and the driver paused: start normal voice command listening. */
    object Detected : WakeEvent()
    /** "Halo Rio" heard and the driver kept talking: the wake word service is capturing the command itself. */
    object OneShotListening : WakeEvent()
    /** Command spoken in the same breath as the wake phrase, already transcribed (wake phrase removed). */
    data class Command(val text: String) : WakeEvent()
}

/**
 * Wake word configuration & runtime signals shared between Settings UI, MainActivity, and [WakeWordService].
 */
object WakeWordSignals {
    private const val PREFS = "riosense_persistent_state"
    private const val KEY_ENABLED = "wake_word_enabled"
    private const val KEY_SENSITIVITY = "wake_word_sensitivity"

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _sensitivity = MutableStateFlow(WakeWordSensitivity.BALANCED)
    val sensitivity: StateFlow<WakeWordSensitivity> = _sensitivity.asStateFlow()

    /** The single fixed wake phrase (see [WakeWordVerifier] for the transcripts it accepts). */
    const val PHRASE_LABEL = "Halo Rio"

    /**
     * Wake word events, in order: [WakeEvent.OneShotListening] then [WakeEvent.Command] when the driver keeps
     * talking after "Halo Rio" ("halo rio jam berapa sekarang"), or just [WakeEvent.Detected] when they pause
     * and the normal voice command listening should start.
     */
    private val _events = MutableSharedFlow<WakeEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<WakeEvent> = _events.asSharedFlow()

    /** Emits when wake word is enabled without RECORD_AUDIO permission. */
    private val _permissionNeeded = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val permissionNeeded: SharedFlow<Long> = _permissionNeeded.asSharedFlow()

    /** RioSense itself is using the mic / speaking (voice command, spoken reply): release the mic. */
    @Volatile
    var pausedByRioSense: Boolean = false

    /** Current detector status ("", "loading", "listening", "modelError", "micError", "paused:..."). */
    private val _liveStatus = MutableStateFlow("")
    val liveStatus: StateFlow<String> = _liveStatus.asStateFlow()

    /** Incremented when sensitivity changes so [WakeWordService] hot-reloads the spotter. */
    @Volatile
    internal var configVersion = 0
        private set

    internal fun setLiveStatus(status: String) {
        _liveStatus.value = status
    }

    fun init(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _enabled.value = sp.getBoolean(KEY_ENABLED, false)
        _sensitivity.value = runCatching {
            WakeWordSensitivity.valueOf(
                sp.getString(KEY_SENSITIVITY, WakeWordSensitivity.BALANCED.name) ?: WakeWordSensitivity.BALANCED.name
            )
        }.getOrDefault(WakeWordSensitivity.BALANCED)
        MicCalibration.init(context)
    }

    fun setSensitivity(context: Context, sensitivity: WakeWordSensitivity) {
        if (_sensitivity.value == sensitivity) return
        _sensitivity.value = sensitivity
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_SENSITIVITY, sensitivity.name)
            .apply()
        configVersion++
    }

    fun setEnabled(context: Context, value: Boolean) {
        _enabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, value)
            .apply()
        if (value) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                _permissionNeeded.tryEmit(System.currentTimeMillis())
            } else {
                WakeWordService.start(context)
            }
        } else {
            setLiveStatus("")
            WakeWordService.stop(context)
        }
    }

    internal fun emit(event: WakeEvent) {
        _events.tryEmit(event)
    }

    fun isLowRamHeadUnit(context: Context): Boolean = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.totalMem in 1L..(2_500L * 1024L * 1024L)
    }.getOrDefault(false)
}

/**
 * Always-listening offline neural wake-word service powered by Sherpa-ONNX Zipformer KWS (~3.3M INT8).
 *
 * - Runs completely offline without Google App or voice enrollment recordings.
 * - Only "Halo Rio" is spotted (`assets/kws/keywords.txt`); hits must coincide with Silero VAD speech and are then
 *   confirmed by the Indonesian Zipformer2 STT ([WakeWordVerifier]) so look-alike chatter/music is rejected.
 * - Hardware AGC is disabled; software gain only boosts while VAD hears speech (no amplified AC/engine hiss).
 * - Automatically yields the microphone during phone calls, Android Auto/CarPlay projection,
 *   third-party voice capture, or RioSense's own STT/TTS turns.
 */
class WakeWordService : Service() {

    companion object {
        private const val CHANNEL_ID = "riosense_wake_word"
        private const val NOTIF_ID = 4052
        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 1_600 // 100 ms

        private const val KWS_ENCODER = "kws/encoder-epoch-13-avg-2-chunk-16-left-64.int8.onnx"
        private const val KWS_DECODER = "kws/decoder-epoch-13-avg-2-chunk-16-left-64.onnx"
        private const val KWS_JOINER = "kws/joiner-epoch-13-avg-2-chunk-16-left-64.int8.onnx"
        private const val KWS_TOKENS = "kws/tokens.txt"
        private const val KWS_KEYWORDS = "kws/keywords.txt"

        /** Audio kept for the STT verifier: covers "Halo Rio" plus the KWS trailing-blank latency. */
        private const val VERIFY_WINDOW_SAMPLES = 40_000 // 2.5 s
        /** A KWS hit counts only if VAD heard speech this recently. */
        private const val VAD_RECENT_MS = 1_500L

        // One-shot "Halo Rio <command>": after the wake phrase, wait this long for the driver to keep talking...
        private const val ONE_SHOT_WAIT_SAMPLES = 11_200 // 0.7 s
        // ...needing this much new speech to treat it as a command rather than the tail of "Rio"...
        private const val ONE_SHOT_START_SPEECH_MS = 250L
        // ...then capture until this much silence, or the hard cap.
        private const val ONE_SHOT_END_SILENCE_MS = 700L
        private const val ONE_SHOT_MAX_SAMPLES = 128_000 // 8 s

        @Volatile
        var isRunning = false
            private set

        fun start(context: Context) {
            if (!WakeWordSignals.enabled.value) return
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java)) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, WakeWordService::class.java)) }
        }
    }

    private data class RecorderSession(
        val recorder: AudioRecord,
        val source: Int,
        val aec: AcousticEchoCanceler?,
        val ns: NoiseSuppressor?,
        val agc: AutomaticGainControl?
    )

    @Volatile private var running = false
    @Volatile private var lastFgCheckMs = 0L
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (!running) {
            running = true
            isRunning = true
            worker = Thread({ listenLoop() }, "riosense-wakeword").apply {
                priority = Thread.NORM_PRIORITY - 1
                start()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        isRunning = false
        WakeWordSignals.setLiveStatus("")
        worker?.interrupt()
        worker = null
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "RioSense Panggil Suara", NotificationManager.IMPORTANCE_MIN).apply {
                    setShowBadge(false)
                }
            )
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        })
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Panggil suara aktif")
            .setContentText("Mendengarkan \"${WakeWordSignals.PHRASE_LABEL}\" secara offline")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    /** Why listening is paused right now (null = listen). Mic belongs to someone else / RioSense itself. */
    private fun pauseReason(audioManager: AudioManager, ownSessionId: Int): String? {
        if (ExternalProjectionGuard.active.value) return "externalProjection"
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastFgCheckMs >= 2_000L) {
            lastFgCheckMs = nowMs
            val fg = ForegroundAppTracker.currentForegroundPackage(this)
            ExternalProjectionGuard.syncFromForeground(fg)
            if (ExternalProjectionGuard.active.value) return "externalProjection"
        }
        if (WakeWordSignals.pausedByRioSense) return "rioSenseVoice"
        if (CallBridge.state.value.phase != CallPhase.NONE) return "call"
        val mode = audioManager.mode
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE) {
            return "audioMode=$mode"
        }
        // Check other active recorders while accounting for OEM HU hotword daemons (e.g. Toppal)
        // that hold a concurrent HOTWORD / system stream without silencing our AudioRecord.
        val configs = runCatching { audioManager.activeRecordingConfigurations }.getOrDefault(emptyList())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val own = if (ownSessionId >= 0) {
                configs.firstOrNull { it.clientAudioSessionId == ownSessionId }
            } else {
                null
            }
            if (own != null) {
                return if (own.isClientSilenced) "micSilenced" else null
            }
            if (ownSessionId < 0) {
                val blocking = configs.firstOrNull {
                    val src = it.clientAudioSource
                    !it.isClientSilenced &&
                        src < 1997 &&
                        src != MediaRecorder.AudioSource.REMOTE_SUBMIX &&
                        (src == MediaRecorder.AudioSource.VOICE_COMMUNICATION ||
                            src == MediaRecorder.AudioSource.CAMCORDER)
                }
                if (blocking != null) return "otherRecorder(source=${blocking.clientAudioSource})"
            }
            return null
        }

        val blockingLegacy = configs.firstOrNull {
            val src = it.clientAudioSource
            it.clientAudioSessionId != ownSessionId &&
                src < 1997 &&
                src != MediaRecorder.AudioSource.REMOTE_SUBMIX &&
                (src == MediaRecorder.AudioSource.VOICE_COMMUNICATION ||
                    src == MediaRecorder.AudioSource.CAMCORDER ||
                    src == MediaRecorder.AudioSource.MIC)
        }
        return blockingLegacy?.let { "otherRecorder(source=${it.clientAudioSource})" }
    }

    private fun log(msg: String) {
        VoiceDebugLog.log(this, "RioSenseWakeWord", msg)
    }

    private fun createSpotter(sensitivity: WakeWordSensitivity): KeywordSpotter {
        val config = KeywordSpotterConfig(
            featConfig = FeatureConfig(
                sampleRate = SAMPLE_RATE,
                featureDim = 80
            ),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = KWS_ENCODER,
                    decoder = KWS_DECODER,
                    joiner = KWS_JOINER
                ),
                tokens = KWS_TOKENS,
                numThreads = 2,
                debug = BuildConfig.DEBUG,
                provider = "cpu",
                modelType = ""
            ),
            maxActivePaths = 32,
            keywordsFile = KWS_KEYWORDS,
            keywordsScore = sensitivity.keywordsScore,
            keywordsThreshold = sensitivity.keywordsThreshold,
            numTrailingBlanks = 1
        )
        return KeywordSpotter(assetManager = applicationContext.assets, config = config)
    }

    private fun listenLoop() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        var spotter: KeywordSpotter? = null
        var stream: OnlineStream? = null
        var recorderSession: RecorderSession? = null

        var activeSensitivity = WakeWordSignals.sensitivity.value
        var loadedConfigVersion = WakeWordSignals.configVersion

        var readErrors = 0
        var lastReason: String? = "init"
        var silentChunks = 0
        // Source that just produced only silence; pushed to the back of the order on the next open.
        var demotedSource = -1
        var triedSourceFallback = false
        var cooldownUntilMs = 0L
        var lastHeartbeatMs = SystemClock.elapsedRealtime()
        var windowPeak = 0
        var windowChunks = 0
        var windowDecodes = 0
        var hpPrevX = 0f
        var hpPrevY = 0f
        var agcGain = 1.0f
        var recentPeak = 0

        val shorts = ShortArray(CHUNK_SAMPLES)
        val floats = FloatArray(CHUNK_SAMPLES)

        val speechGate = WakeSpeechGate(this)
        val verifier = WakeWordVerifier(this)
        val lowRam = WakeWordSignals.isLowRamHeadUnit(this)
        var sttPinned = false
        val activePhrase = WakeWordSignals.PHRASE_LABEL

        // Pre-gain audio history handed to the STT verifier on a KWS hit.
        val verifyRing = FloatArray(VERIFY_WINDOW_SAMPLES)
        var verifyRingPos = 0
        var verifyRingFilled = 0

        fun snapshotVerifyAudio(): FloatArray {
            val n = verifyRingFilled
            val out = FloatArray(n)
            val start = (verifyRingPos - n + verifyRing.size) % verifyRing.size
            for (i in 0 until n) out[i] = verifyRing[(start + i) % verifyRing.size]
            return out
        }

        /**
         * Keeps the mic after an accepted "Halo Rio". If the driver continues talking within 0.7 s, captures until
         * they stop and returns the transcribed command (wake phrase removed, may be empty). Returns null when they
         * paused, so the regular voice command listening takes over.
         */
        fun captureOneShot(rec: AudioRecord, wakeAudio: FloatArray): String? {
            val speechAtAccept = speechGate.speechWindows
            val follow = ArrayList<FloatArray>()
            var samples = 0
            var started = false
            while (running) {
                val n = rec.read(shorts, 0, shorts.size)
                if (n <= 0) break
                val chunk = FloatArray(n)
                for (i in 0 until n) {
                    val x = shorts[i] / 32768.0f
                    val y = 0.9677f * (hpPrevY + x - hpPrevX)
                    hpPrevX = x
                    hpPrevY = y
                    chunk[i] = y
                }
                speechGate.accept(chunk, n)
                follow.add(chunk)
                samples += n
                if (!started) {
                    val newSpeechMs = (speechGate.speechWindows - speechAtAccept) * WakeSpeechGate.WINDOW_MS
                    if (newSpeechMs >= ONE_SHOT_START_SPEECH_MS) {
                        started = true
                        WakeWordSignals.emit(WakeEvent.OneShotListening)
                    } else if (samples >= ONE_SHOT_WAIT_SAMPLES) {
                        return null
                    }
                } else {
                    val silentMs = speechGate.silentRunWindows * WakeSpeechGate.WINDOW_MS
                    if (silentMs >= ONE_SHOT_END_SILENCE_MS || samples >= ONE_SHOT_MAX_SAMPLES) break
                }
            }
            if (!started) return null
            val all = FloatArray(wakeAudio.size + samples)
            System.arraycopy(wakeAudio, 0, all, 0, wakeAudio.size)
            var pos = wakeAudio.size
            for (c in follow) {
                System.arraycopy(c, 0, all, pos, c.size)
                pos += c.size
            }
            val t0 = SystemClock.elapsedRealtime()
            if (lowRam) ZipformerIdModel.pin()
            val text = try {
                verifier.transcribe(all)
            } finally {
                if (lowRam) ZipformerIdModel.unpin()
            }
            val command = WakeWordVerifier.stripWakePhrase(text.orEmpty())
            log(
                "ONE-SHOT stt=\"${text.orEmpty()}\" command=\"$command\" " +
                    "speechMs=${samples * 1000L / SAMPLE_RATE} sttMs=${SystemClock.elapsedRealtime() - t0}"
            )
            return command
        }

        fun sampleSetup(session: RecorderSession): String =
            "source=${session.source} aec=${session.aec?.enabled == true} ns=${session.ns?.enabled == true} " +
                "agc=${session.agc?.enabled == true} phrase=\"$activePhrase\" sens=${activeSensitivity.name} " +
                "score=${activeSensitivity.keywordsScore} thr=${activeSensitivity.keywordsThreshold} " +
                "vad=${speechGate.available} sttVerify=${if (lowRam) "onDemand" else "preloaded"}"

        fun loadOrReloadSpotter(): Boolean {
            WakeWordSignals.setLiveStatus("loading")
            runCatching { stream?.release() }
            runCatching { spotter?.release() }
            stream = null
            spotter = null

            val sens = WakeWordSignals.sensitivity.value
            loadedConfigVersion = WakeWordSignals.configVersion
            activeSensitivity = sens

            val loaded = runCatching {
                createSpotter(sens)
            }.onFailure { err ->
                android.util.Log.e("RioSenseWakeWord", "Failed to load Sherpa-ONNX KWS", err)
                log("Failed to load Sherpa-ONNX KWS: ${err.message}")
            }.getOrNull()

            if (loaded == null) {
                WakeWordSignals.setLiveStatus("modelError")
                return false
            }

            spotter = loaded
            stream = loaded.createStream("")
            log(
                "KWS loaded phrase=\"$activePhrase\" " +
                    "sens=${sens.name} score=${sens.keywordsScore} thr=${sens.keywordsThreshold} vad=${speechGate.available}"
            )
            return true
        }

        try {
            if (!loadOrReloadSpotter()) return
            if (!lowRam) {
                // Keep the Indonesian STT resident so verification adds ~0.3 s instead of a cold load.
                ZipformerIdModel.pin()
                sttPinned = true
                Thread({ ZipformerIdModel.ensureLoaded(this) }, "riosense-wake-stt-preload").apply {
                    isDaemon = true
                    start()
                }
            }

            while (running) {
                if (loadedConfigVersion != WakeWordSignals.configVersion) {
                    if (!loadOrReloadSpotter()) break
                    lastReason = "reload"
                }

                if (MicCalibration.consumeRequest()) {
                    if (recorderSession != null) MicSampleRecorder.onMicReleased(this, "mic calibration")
                    releaseRecorder(recorderSession)
                    recorderSession = null
                    WakeWordSignals.setLiveStatus("calibrating")
                    log("CALIBRATION start")
                    val activeSpotter = spotter
                    if (activeSpotter != null) {
                        var calSession: RecorderSession? = null
                        MicCalibrator(
                            context = this,
                            spotter = activeSpotter,
                            verifier = verifier,
                            openSource = { src ->
                                releaseRecorder(calSession)
                                calSession = openRecorder(listOf(src))
                                calSession?.recorder
                            },
                            closeSource = {
                                releaseRecorder(calSession)
                                calSession = null
                            },
                            log = { log(it) }
                        ).run()
                    } else {
                        MicCalibration.publish(MicCalibrationState.Failed(MicCalibrationState.Reason.MIC_UNAVAILABLE))
                    }
                    demotedSource = -1
                    triedSourceFallback = false
                    lastReason = "calibrated"
                    continue
                }

                val ownSession = recorderSession?.recorder?.audioSessionId ?: -1
                val reason = pauseReason(audioManager, ownSession)
                if (reason != lastReason) {
                    log(if (reason == null) "listening KWS \"$activePhrase\"" else "paused: $reason")
                    lastReason = reason
                }
                if (reason != null) {
                    WakeWordSignals.setLiveStatus("paused:$reason")
                    if (recorderSession != null) MicSampleRecorder.onMicReleased(this, "paused: $reason")
                    releaseRecorder(recorderSession)
                    recorderSession = null
                    val s = spotter
                    val st = stream
                    if (s != null && st != null) runCatching { s.reset(st) }
                    Thread.sleep(400)
                    continue
                }

                if (recorderSession == null) {
                    val opened = openRecorder(sourceOrder(demotedSource))
                    if (opened == null) {
                        log("mic open failed")
                        WakeWordSignals.setLiveStatus("micError")
                        Thread.sleep(1_000)
                        continue
                    }
                    recorderSession = opened
                    val s = spotter
                    val st = stream
                    if (s != null && st != null) runCatching { s.reset(st) }
                    silentChunks = 0
                    readErrors = 0
                    hpPrevX = 0f
                    hpPrevY = 0f
                    agcGain = 1.0f
                    recentPeak = 0
                    speechGate.reset()
                    verifyRingFilled = 0
                }

                WakeWordSignals.setLiveStatus("listening")
                val activeRec = recorderSession.recorder
                val read = activeRec.read(shorts, 0, shorts.size)
                if (read <= 0) {
                    if (++readErrors >= 5) {
                        log("AudioRecord read=$read repeatedly, reopening")
                        releaseRecorder(recorderSession)
                        recorderSession = null
                        readErrors = 0
                        Thread.sleep(200)
                    }
                    continue
                }
                readErrors = 0

                val sampleSession = recorderSession
                MicSampleRecorder.onAudio(this, shorts, read) { sampleSetup(sampleSession) }

                var peak = 0
                var sumSq = 0.0
                for (i in 0 until read) {
                    val sample = shorts[i].toInt()
                    val absVal = kotlin.math.abs(sample)
                    if (absVal > peak) peak = absVal
                    val x = sample / 32768.0f
                    // 85 Hz high-pass filter cuts cabin engine/road/AC rumble
                    val y = 0.9677f * (hpPrevY + x - hpPrevX)
                    hpPrevX = x
                    hpPrevY = y
                    floats[i] = y
                    sumSq += (y * y).toDouble()
                }

                if (peak < 35 && !triedSourceFallback) {
                    if (++silentChunks >= 30) {
                        silentChunks = 0
                        triedSourceFallback = true
                        demotedSource = recorderSession.source
                        if (demotedSource == MicCalibration.preferredSource.value) MicCalibration.markStale()
                        log("live silent input on source=$demotedSource, trying the next source")
                        releaseRecorder(recorderSession)
                        recorderSession = null
                        continue
                    }
                } else {
                    silentChunks = 0
                }

                speechGate.accept(floats, read)
                for (i in 0 until read) {
                    verifyRing[verifyRingPos] = floats[i]
                    verifyRingPos = (verifyRingPos + 1) % verifyRing.size
                }
                verifyRingFilled = minOf(verifyRingFilled + read, verifyRing.size)

                val rms = kotlin.math.sqrt(sumSq / read.coerceAtLeast(1)).toFloat()
                // Boost only while someone is talking so quiet cabin noise is never amplified into "speech".
                val speaking = if (speechGate.available) speechGate.speechWithin(400L) else rms >= 0.02f
                val targetGain = if (!speaking || rms < 0.006f) {
                    1.0f
                } else {
                    (0.14f / rms).coerceIn(0.85f, 2.5f)
                }
                val smooth = if (targetGain < agcGain) 0.45f else 0.18f
                agcGain += (targetGain - agcGain) * smooth
                if (kotlin.math.abs(agcGain - 1.0f) > 0.02f) {
                    for (i in 0 until read) {
                        val boosted = floats[i] * agcGain
                        floats[i] = when {
                            boosted > 0.85f -> 0.85f + (boosted - 0.85f) / (1f + (boosted - 0.85f) * 4f)
                            boosted < -0.85f -> -0.85f + (boosted + 0.85f) / (1f + (-boosted - 0.85f) * 4f)
                            else -> boosted
                        }.coerceIn(-0.98f, 0.98f)
                    }
                }

                recentPeak = maxOf(peak, (recentPeak * 0.90f).toInt())

                val activeSpotter = spotter ?: continue
                val activeStream = stream ?: continue
                val chunk = if (read == floats.size) floats else floats.copyOf(read)
                activeStream.acceptWaveform(chunk, SAMPLE_RATE)

                if (peak > windowPeak) windowPeak = peak
                windowChunks++

                while (activeSpotter.isReady(activeStream)) {
                    activeSpotter.decode(activeStream)
                    windowDecodes++
                    val result = activeSpotter.getResult(activeStream)
                    val detectedKeyword = result.keyword.trim()
                    if (detectedKeyword.isNotEmpty()) {
                        activeSpotter.reset(activeStream)
                        val tokens = result.tokens.joinToString(" ")
                        val minVoicePeak = when (activeSensitivity) {
                            WakeWordSensitivity.STRICT -> 1800
                            WakeWordSensitivity.BALANCED -> 1400
                            WakeWordSensitivity.SENSITIVE -> 1000
                        }
                        if (recentPeak < minVoicePeak) {
                            log("SUPPRESSED quiet keyword=\"$detectedKeyword\" tokens=\"$tokens\" recentPeak=$recentPeak")
                            MicSampleRecorder.event("KWS $detectedKeyword [$tokens] -> rejected: too quiet (peak=$recentPeak)")
                            break
                        }
                        if (speechGate.available && !speechGate.speechWithin(VAD_RECENT_MS)) {
                            log("SUPPRESSED noSpeech(VAD) keyword=\"$detectedKeyword\" tokens=\"$tokens\" peak=$peak")
                            MicSampleRecorder.event("KWS $detectedKeyword [$tokens] -> rejected: no speech (VAD)")
                            break
                        }
                        if (SystemClock.elapsedRealtime() < cooldownUntilMs) break

                        val audio = snapshotVerifyAudio()
                        if (lowRam) ZipformerIdModel.pin()
                        val verdict = try {
                            verifier.verify(audio)
                        } finally {
                            if (lowRam) ZipformerIdModel.unpin()
                        }
                        val verdictInfo = "stt=\"${verdict.text}\" ${verdict.note} ${verdict.elapsedMs}ms"
                        if (!verdict.accepted) {
                            log("REJECTED keyword=\"$detectedKeyword\" tokens=\"$tokens\" $verdictInfo")
                            MicSampleRecorder.event("KWS $detectedKeyword [$tokens] -> rejected by STT: $verdictInfo")
                            cooldownUntilMs = SystemClock.elapsedRealtime() + 600L
                            break
                        }

                        val hitMs = SystemClock.elapsedRealtime()
                        cooldownUntilMs = hitMs + 2_500L
                        recentPeak = 0
                        if (MicSampleRecorder.isCapturing) {
                            log("DETECTED (sample capture, not opening assistant) keyword=\"$detectedKeyword\" $verdictInfo")
                            MicSampleRecorder.event("KWS $detectedKeyword [$tokens] -> ACCEPTED: $verdictInfo")
                            break
                        }
                        log(
                            "DETECTED KWS keyword=\"$detectedKeyword\" tokens=\"$tokens\" " +
                                "sens=${activeSensitivity.name} peak=$peak $verdictInfo"
                        )
                        // "Halo Rio jam berapa sekarang" in one breath: keep the mic and capture the command here,
                        // since handing over to a fresh recognizer would lose the words spoken in the meantime.
                        val oneShot = recorderSession?.recorder?.let { captureOneShot(it, audio) }
                        WakeWordSignals.pausedByRioSense = true
                        WakeWordSignals.setLiveStatus("paused:rioSenseVoice")
                        releaseRecorder(recorderSession)
                        recorderSession = null
                        WakeWordSignals.emit(
                            if (oneShot.isNullOrBlank()) WakeEvent.Detected else WakeEvent.Command(oneShot)
                        )
                        break
                    }
                }

                val nowMs = SystemClock.elapsedRealtime()
                if (nowMs - lastHeartbeatMs >= 4_000L) {
                    lastHeartbeatMs = nowMs
                    log(
                        "KWS heartbeat peak=$windowPeak chunks=$windowChunks decodes=$windowDecodes " +
                            "gain=${"%.2f".format(agcGain)} sens=${activeSensitivity.name} " +
                            "speechAgoMs=${if (speechGate.lastSpeechMs == 0L) -1 else nowMs - speechGate.lastSpeechMs}"
                    )
                    windowPeak = 0
                    windowChunks = 0
                    windowDecodes = 0
                }
            }
        } catch (_: InterruptedException) {
            // service stopping
        } finally {
            WakeWordSignals.setLiveStatus("")
            MicSampleRecorder.onMicReleased(this, "wake word stopped")
            releaseRecorder(recorderSession)
            runCatching { stream?.release() }
            runCatching { spotter?.release() }
            speechGate.release()
            if (sttPinned) ZipformerIdModel.unpin()
        }
    }

    private fun releaseRecorder(session: RecorderSession?) {
        session?.let {
            runCatching { it.aec?.release() }
            runCatching { it.ns?.release() }
            runCatching { it.agc?.release() }
            runCatching { it.recorder.stop() }
            runCatching { it.recorder.release() }
        }
    }

    /** Calibrated source first, then the built-in order; [demoted] (went silent) is tried last. */
    private fun sourceOrder(demoted: Int): List<Int> {
        val order = buildList {
            MicCalibration.preferredSource.value.takeIf { it >= 0 }?.let { add(it) }
            // MIC first for full sensitivity on HU / MediaTek HALs; never VOICE_COMMUNICATION (HU call mode)
            add(MediaRecorder.AudioSource.MIC)
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            add(MediaRecorder.AudioSource.DEFAULT)
        }.distinct()
        return if (demoted in order) order.filter { it != demoted } + demoted else order
    }

    private fun openRecorder(sources: List<Int>): RecorderSession? = runCatching {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return@runCatching null
        }
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        var rec: AudioRecord? = null
        var chosenSource = -1
        for (source in sources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    // 1 s of headroom: audio keeps queuing while a hit is verified, so one-shot commands lose nothing
                    maxOf(minBuf, CHUNK_SAMPLES * 10)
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
        // Explicitly OFF: HAL AGC pumps up cabin noise in quiet moments and distorts speech for the KWS.
        val agc = runCatching {
            if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(sessionId)?.apply { enabled = false } else null
        }.getOrNull()
        log(
            "mic opened source=$chosenSource order=$sources session=$sessionId " +
                "aec=${aec?.enabled == true} ns=${ns?.enabled == true} agc=${agc?.enabled == true}"
        )
        activeRec.startRecording()
        RecorderSession(activeRec, chosenSource, aec, ns, agc)
    }.getOrNull()
}
