package id.bangsadigital.riosense.voice

import android.Manifest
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
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import id.bangsadigital.riosense.MainActivity
import id.bangsadigital.riosense.R
import id.bangsadigital.riosense.launcher.CallBridge
import id.bangsadigital.riosense.launcher.CallPhase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** Wake word on/off (Settings, off by default) + signals between the service and the voice UI. */
object WakeWordSignals {
    private const val PREFS = "riosense_persistent_state"
    private const val KEY_ENABLED = "wake_word_enabled"

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /** Emits each time "Hey Rio" is heard. */
    private val _detected = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val detected: SharedFlow<Long> = _detected.asSharedFlow()

    /** RioSense itself is using the mic / speaking (voice command, spoken reply): release the mic. */
    @Volatile
    var pausedByRioSense: Boolean = false

    /** Recorded voices (one per person): voice numbers 1, 2, ... */
    private val _voices = MutableStateFlow<List<Int>>(emptyList())
    val voices: StateFlow<List<Int>> = _voices.asStateFlow()

    /** The phrase everyone records (one for all voices), shown in the recording modal. */
    private const val KEY_PHRASE = "wake_word_phrase"
    const val DEFAULT_PHRASE = "Hey Rio"
    private val _phrase = MutableStateFlow(DEFAULT_PHRASE)
    val phrase: StateFlow<String> = _phrase.asStateFlow()

    /** Live mic loudness 0..1 while recording a voice (drives the modal animation). */
    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    /**
     * Recording one person's samples: null = not recording. [rejects] counts samples that didn't match
     * (the UI flashes red on each change); [done] = all samples taken, modal shows the finished state.
     */
    data class Enrollment(
        val voice: Int,
        val captured: Int,
        val needed: Int = WakeTemplateMatcher.SAMPLES_NEEDED,
        val rejects: Int = 0,
        val done: Boolean = false
    )
    private val _enrollment = MutableStateFlow<Enrollment?>(null)
    val enrollment: StateFlow<Enrollment?> = _enrollment.asStateFlow()

    /** Service picks up added / removed voices. */
    @Volatile
    internal var templatesVersion = 0
        private set

    fun init(context: Context) {
        _enabled.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
        refreshVoices(context)
        _phrase.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PHRASE, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_PHRASE
    }

    /** Changing the phrase drops the recorded voices (they said the old phrase). */
    fun setPhrase(context: Context, value: String) {
        val clean = value.trim().replace(Regex("\\s+"), " ").ifBlank { DEFAULT_PHRASE }
        if (clean == _phrase.value) return
        _phrase.value = clean
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PHRASE, clean).apply()
        cancelEnrollment(context)
        _voices.value.forEach { deleteVoice(context, it) }
        if (_enabled.value && WakeWordService.isRunning) {
            WakeWordService.start(context)
        }
    }

    /** Record a voice: [voice] = re-record that person, null = add a new person. Turns the wake word on. */
    fun startEnrollment(context: Context, voice: Int? = null) {
        cancelEnrollment(context)
        // Re-recording buffers new samples in memory until all 3 pass, so cancelling keeps the existing voice untouched
        val id = voice ?: WakeTemplateMatcher.nextVoiceId(context)
        _enrollment.value = Enrollment(voice = id, captured = 0)
        if (_enabled.value) WakeWordService.start(context) else setEnabled(context, true)
    }

    /** Stops recording; a half-recorded voice is discarded. */
    fun cancelEnrollment(context: Context) {
        val e = _enrollment.value ?: return
        _enrollment.value = null
        _micLevel.value = 0f
        if (!e.done && e.voice !in _voices.value) WakeTemplateMatcher.deleteVoice(context, e.voice)
    }

    /** Closes the finished modal (the voice was saved when its last sample was taken). */
    fun finishEnrollment() {
        if (_enrollment.value?.done == true) _enrollment.value = null
    }

    internal fun setMicLevel(level: Float) {
        _micLevel.value = level
    }

    fun deleteVoice(context: Context, voice: Int) {
        WakeTemplateMatcher.deleteVoice(context, voice)
        refreshVoices(context)
    }

    private fun refreshVoices(context: Context) {
        _voices.value = WakeTemplateMatcher.voiceIds(context)
        templatesVersion++
    }

    internal fun onEnrollProgress(context: Context, voice: Int, captured: Int, rejected: Boolean) {
        val e = _enrollment.value ?: return
        if (e.voice != voice || e.done) return
        if (captured >= e.needed) {
            _enrollment.value = e.copy(captured = captured, done = true)
            _micLevel.value = 0f
            refreshVoices(context)
        } else {
            _enrollment.value = e.copy(captured = captured, rejects = e.rejects + if (rejected) 1 else 0)
        }
    }

    fun setEnabled(context: Context, value: Boolean) {
        _enabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
        if (value) WakeWordService.start(context) else {
            cancelEnrollment(context)
            WakeWordService.stop(context)
        }
    }

    internal fun emitDetected() {
        _detected.tryEmit(System.currentTimeMillis())
    }
}

/**
 * Always-listening "Hai Rio" detector, fully offline, matched against the driver's own recorded samples
 * ([WakeTemplateMatcher]): no model, works with any accent.
 *
 * Kept light and polite:
 * - Only short bursts of sound are analysed; the full speech recognizer starts only after "Hai Rio".
 * - Releases the microphone during phone calls, while another app records, and while RioSense's own
 *   voice command / spoken reply is active — then resumes automatically.
 * - Runs as a microphone foreground service (required by Android for background mic use); the model is
 *   freed when the service stops.
 */
class WakeWordService : Service() {

    companion object {
        private const val CHANNEL_ID = "riosense_wake_word"
        private const val NOTIF_ID = 4052
        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 1_600 // 100 ms

        @Volatile
        var isRunning = false
            private set

        private const val PREFS = "riosense_persistent_state"
        /** Legacy crash-guard flag of the old keyword model (cleared on start). */
        private const val KEY_STARTING_AT = "wake_word_starting_at"

        fun start(context: Context) {
            if (!WakeWordSignals.enabled.value) return
            // Clear the old native-model crash guard flag (no native model any more)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_STARTING_AT).apply()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java)) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, WakeWordService::class.java)) }
        }
    }

    @Volatile private var running = false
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
        // Not sticky: Android doesn't allow restarting a mic service from the background anyway;
        // RioSense starts it again when it comes to the front.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        isRunning = false
        worker?.interrupt()
        worker = null
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "RioSense \"Hai Rio\"", NotificationManager.IMPORTANCE_MIN).apply {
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
            .setContentTitle("\"${WakeWordSignals.phrase.value}\" aktif")
            .setContentText("Mendengarkan kata panggil secara offline")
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
        if (WakeWordSignals.pausedByRioSense) return "rioSenseVoice"
        if (CallBridge.state.value.phase != CallPhase.NONE) return "call"
        val mode = audioManager.mode
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE) {
            return "audioMode=$mode"
        }
        // Another app actively recording (and not silenced): give way. Silenced clients (e.g. a system
        // hotword that lost the mic) and our own session don't count.
        val others = runCatching {
            audioManager.activeRecordingConfigurations.filter {
                it.clientAudioSessionId != ownSessionId &&
                    (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !it.isClientSilenced)
            }
        }.getOrDefault(emptyList())
        return if (others.isNotEmpty()) "otherRecorder(source=${others.first().clientAudioSource})" else null
    }

    /** Diagnostics for tuning the match threshold: debug builds only. */
    private fun log(msg: String) {
        if (id.bangsadigital.riosense.BuildConfig.DEBUG) android.util.Log.d("RioSenseWakeWord", msg)
    }

    private fun listenLoop() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        var templates = WakeTemplateMatcher.loadTemplates(this)
        var templatesVersion = WakeWordSignals.templatesVersion
        var enrolled = ArrayList<Array<FloatArray>>()
        var enrolledPcm = ArrayList<ShortArray>()
        var enrollVoice = -1
        var lastReason: String? = "init"
        var recorder: AudioRecord? = null
        val shorts = ShortArray(CHUNK_SAMPLES)
        var heard: ShortArray? = null
        val segmenter = UtteranceSegmenter { heard = it }

        try {
            while (running) {
                val enrollment = WakeWordSignals.enrollment.value?.takeIf { !it.done }
                val enrolling = enrollment != null
                if (enrollment == null) {
                    enrollVoice = -1
                    if (enrolled.isNotEmpty()) enrolled.clear()
                    if (enrolledPcm.isNotEmpty()) enrolledPcm.clear()
                }
                val ownSession = recorder?.audioSessionId ?: -1
                val reason = if (enrolling) null else pauseReason(audioManager, ownSession)
                if (reason != lastReason) {
                    log(if (reason == null) "listening (samples=${templates.size})" else "paused: $reason")
                    lastReason = reason
                }
                if (reason != null) {
                    // Hand the mic back while paused
                    recorder?.let { runCatching { it.stop() }; it.release() }
                    recorder = null
                    Thread.sleep(400)
                    continue
                }
                if (recorder == null) {
                    recorder = openRecorder() ?: run { log("mic open failed"); Thread.sleep(1_000); null } ?: continue
                    segmenter.reset()
                }
                val read = recorder.read(shorts, 0, shorts.size)
                if (read <= 0) continue
                segmenter.accept(shorts, read)
                if (enrolling) {
                    var peak = 0
                    for (i in 0 until read) peak = maxOf(peak, kotlin.math.abs(shorts[i].toInt()))
                    WakeWordSignals.setMicLevel((peak / 12_000f).coerceIn(0f, 1f))
                }
                val utterance = heard ?: continue
                heard = null
                val feats = WakeTemplateMatcher.features(utterance)
                if (feats.isEmpty()) continue

                if (enrollment != null) {
                    if (enrollment.voice != enrollVoice) {
                        enrollVoice = enrollment.voice
                        enrolled = ArrayList()
                        enrolledPcm = ArrayList()
                    }
                    // Each new sample must resemble the earlier ones (skips coughs / door slams)
                    val d = if (enrolled.isEmpty()) 0f else WakeTemplateMatcher.bestDistance(feats, enrolled)
                    val ok = d <= WakeTemplateMatcher.ENROLL_CONSISTENCY
                    log("enroll voice=$enrollVoice sample len=${utterance.size} d=$d ok=$ok")
                    if (ok) {
                        enrolled.add(feats)
                        enrolledPcm.add(utterance)
                    }
                    val capturedCount = enrolled.size
                    if (capturedCount >= WakeTemplateMatcher.SAMPLES_NEEDED) {
                        enrolledPcm.forEachIndexed { idx, pcm ->
                            WakeTemplateMatcher.save(this, enrollVoice, idx, pcm)
                        }
                        enrolled.clear()
                        enrolledPcm.clear()
                    }
                    WakeWordSignals.onEnrollProgress(this, enrollVoice, capturedCount, rejected = !ok)
                    continue
                }
                if (templatesVersion != WakeWordSignals.templatesVersion) {
                    templatesVersion = WakeWordSignals.templatesVersion
                    templates = WakeTemplateMatcher.loadTemplates(this)
                }
                if (templates.isEmpty()) continue

                val d = WakeTemplateMatcher.bestDistance(feats, templates)
                log("utterance len=${utterance.size} d=$d")
                if (id.bangsadigital.riosense.BuildConfig.DEBUG) dumpUtterance(utterance, d)
                if (d <= WakeTemplateMatcher.MATCH_THRESHOLD) {
                    log("DETECTED Hai Rio")
                    // Free the mic right away so the voice command recognizer can use it
                    WakeWordSignals.pausedByRioSense = true
                    recorder.let { runCatching { it.stop() }; it.release() }
                    recorder = null
                    WakeWordSignals.emitDetected()
                }
            }
        } catch (_: InterruptedException) {
            // service stopping
        } finally {
            recorder?.let { runCatching { it.stop() }; it.release() }
        }
    }

    /** Debug builds: keep the last heard utterances (files/wake_debug) for offline threshold tuning. */
    private fun dumpUtterance(pcm: ShortArray, d: Float) {
        runCatching {
            val dir = java.io.File(filesDir, "wake_debug").apply { mkdirs() }
            val bb = java.nio.ByteBuffer.allocate(pcm.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            pcm.forEach { bb.putShort(it) }
            java.io.File(dir, "u_${System.currentTimeMillis()}_${"%.2f".format(d)}.pcm").writeBytes(bb.array())
            dir.listFiles()?.sortedBy { it.name }?.dropLast(60)?.forEach { it.delete() }
        }
    }

    private fun openRecorder(): AudioRecord? = runCatching {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return@runCatching null
        }
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, CHUNK_SAMPLES * 4)
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return@runCatching null
        }
        rec.startRecording()
        rec
    }.getOrNull()
}
