package id.bangsadigital.riosense.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import com.k2fsa.sherpa.onnx.KeywordSpotter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** Progress of the wake word mic calibration, rendered by the wake word settings page. */
sealed class MicCalibrationState {
    object Idle : MicCalibrationState()
    /** Measuring background noise / music leakage on candidate [sourceIndex] of [sourceCount]; user stays quiet. */
    data class Measuring(val music: Boolean, val sourceIndex: Int, val sourceCount: Int) : MicCalibrationState()
    /** User should say the wake phrase now. */
    data class SayPhrase(val attempt: Int, val attempts: Int, val sourceIndex: Int, val sourceCount: Int) :
        MicCalibrationState()
    data class Done(val source: Int, val hits: Int, val attempts: Int) : MicCalibrationState()
    data class Failed(val reason: Reason) : MicCalibrationState()

    enum class Reason { NOT_RECOGNIZED, MIC_UNAVAILABLE, CANCELLED }
}

/**
 * Per-device choice of the wake word audio source. Head units differ wildly (MediaTek/UIS/AC8227 HALs route,
 * filter and echo-cancel each source differently), so the source is picked by measurement on the actual unit
 * rather than hard-coded. Requested from the UI and executed on [WakeWordService]'s listening thread.
 */
object MicCalibration {
    private const val PREFS = "riosense_persistent_state"
    private const val KEY_SOURCE = "wake_mic_source"
    private const val KEY_HITS = "wake_mic_hits"

    private val _state = MutableStateFlow<MicCalibrationState>(MicCalibrationState.Idle)
    val state: StateFlow<MicCalibrationState> = _state.asStateFlow()

    /** Calibrated source (MediaRecorder.AudioSource), or -1 for the built-in order. */
    private val _preferredSource = MutableStateFlow(-1)
    val preferredSource: StateFlow<Int> = _preferredSource.asStateFlow()

    /** "2/2" style result of the last calibration, shown next to the source name. */
    private val _lastHits = MutableStateFlow("")
    val lastHits: StateFlow<String> = _lastHits.asStateFlow()

    /** Set when the calibrated source went silent at runtime (firmware update, mic re-routed). */
    private val _stale = MutableStateFlow(false)
    val stale: StateFlow<Boolean> = _stale.asStateFlow()

    @Volatile private var requested = false
    @Volatile internal var cancelRequested = false
        private set

    val isRunning: Boolean
        get() = _state.value is MicCalibrationState.Measuring || _state.value is MicCalibrationState.SayPhrase

    fun init(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _preferredSource.value = sp.getInt(KEY_SOURCE, -1)
        _lastHits.value = sp.getString(KEY_HITS, "") ?: ""
    }

    fun request() {
        if (isRunning) return
        cancelRequested = false
        requested = true
        _state.value = MicCalibrationState.Measuring(music = false, sourceIndex = 1, sourceCount = 1)
    }

    fun cancel() {
        if (requested) {
            requested = false
            _state.value = MicCalibrationState.Idle
        }
        if (isRunning) cancelRequested = true
    }

    fun dismiss() {
        if (!isRunning) _state.value = MicCalibrationState.Idle
    }

    fun resetToAuto(context: Context) {
        _preferredSource.value = -1
        _lastHits.value = ""
        _stale.value = false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_SOURCE).remove(KEY_HITS).apply()
    }

    internal fun consumeRequest(): Boolean {
        if (!requested) return false
        requested = false
        return true
    }

    internal fun markStale() {
        if (_preferredSource.value >= 0) _stale.value = true
    }

    internal fun publish(state: MicCalibrationState) {
        _state.value = state
    }

    internal fun save(context: Context, source: Int, hits: Int, attempts: Int) {
        _preferredSource.value = source
        _lastHits.value = "$hits/$attempts"
        _stale.value = false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_SOURCE, source)
            .putString(KEY_HITS, "$hits/$attempts")
            .apply()
    }

    fun sourceLabel(source: Int): String = when (source) {
        MediaRecorder.AudioSource.MIC -> "Mic"
        MediaRecorder.AudioSource.VOICE_RECOGNITION -> "Voice Recognition"
        MediaRecorder.AudioSource.UNPROCESSED -> "Unprocessed"
        MediaRecorder.AudioSource.DEFAULT -> "Default"
        else -> "Source $source"
    }

    /** Candidate sources for this device. VOICE_COMMUNICATION is excluded: it flips many HUs into call mode. */
    internal fun candidateSources(context: Context): List<Int> {
        val list = mutableListOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val unprocessed = runCatching {
                am?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)
            }.getOrNull()
            if (unprocessed == "true") list += MediaRecorder.AudioSource.UNPROCESSED
        }
        return list
    }
}

/**
 * Runs the calibration on the wake word thread. For every candidate source:
 *  1. noise floor (quiet cabin) and music leakage (test sound played through the HU speakers, media stream);
 *  2. two "Halo Rio" attempts through the real KWS + STT verifier, measuring speech level and clipping.
 * Recognition dominates the score; voice-to-music and voice-to-noise ratios break ties. Loudness alone never
 * wins: a louder source is often louder because it also captures the music or has AGC pumping the noise.
 */
internal class MicCalibrator(
    private val context: Context,
    private val spotter: KeywordSpotter,
    private val verifier: WakeWordVerifier,
    private val openSource: (Int) -> AudioRecord?,
    private val closeSource: () -> Unit,
    private val log: (String) -> Unit
) {
    private class SourceResult(
        val source: Int,
        val hits: Int,
        val floorRms: Double,
        val leakRms: Double,
        val speechRms: Double,
        val clipped: Boolean
    ) {
        val score: Double
            get() {
                val voiceVsMusic = db(speechRms, leakRms).coerceIn(-20.0, 40.0)
                val voiceVsNoise = db(speechRms, floorRms).coerceIn(-20.0, 40.0)
                return hits * 100.0 + voiceVsMusic + 0.5 * voiceVsNoise - (if (clipped) 30.0 else 0.0)
            }

        override fun toString(): String =
            "${MicCalibration.sourceLabel(source)} hits=$hits floor=${"%.4f".format(floorRms)} " +
                "music=${"%.4f".format(leakRms)} voice=${"%.4f".format(speechRms)} clip=$clipped " +
                "score=${"%.1f".format(score)}"
    }

    private val shorts = ShortArray(CHUNK)
    private val speechGate = WakeSpeechGate(context)

    fun run() {
        try {
            val sources = MicCalibration.candidateSources(context)
            val results = mutableListOf<SourceResult>()
            for ((idx, source) in sources.withIndex()) {
                if (MicCalibration.cancelRequested) return finishCancelled()
                val result = measureSource(source, idx + 1, sources.size)
                closeSource()
                if (result == null) {
                    if (MicCalibration.cancelRequested) return finishCancelled()
                    log("CALIBRATION ${MicCalibration.sourceLabel(source)} unavailable")
                    continue
                }
                log("CALIBRATION $result")
                results += result
            }
            val best = results.filter { it.hits > 0 }.maxByOrNull { it.score }
            when {
                results.isEmpty() -> MicCalibration.publish(
                    MicCalibrationState.Failed(MicCalibrationState.Reason.MIC_UNAVAILABLE)
                )
                best == null -> MicCalibration.publish(
                    MicCalibrationState.Failed(MicCalibrationState.Reason.NOT_RECOGNIZED)
                )
                else -> {
                    MicCalibration.save(context, best.source, best.hits, ATTEMPTS)
                    MicCalibration.publish(MicCalibrationState.Done(best.source, best.hits, ATTEMPTS))
                    log("CALIBRATION chose ${MicCalibration.sourceLabel(best.source)}")
                }
            }
        } finally {
            closeSource()
            speechGate.release()
        }
    }

    private fun finishCancelled() {
        MicCalibration.publish(MicCalibrationState.Failed(MicCalibrationState.Reason.CANCELLED))
    }

    private fun measureSource(source: Int, index: Int, count: Int): SourceResult? {
        val rec = openSource(source) ?: return null

        MicCalibration.publish(MicCalibrationState.Measuring(music = false, sourceIndex = index, sourceCount = count))
        readRms(rec, SETTLE_SAMPLES) ?: return null
        val floor = readRms(rec, FLOOR_SAMPLES) ?: return null

        MicCalibration.publish(MicCalibrationState.Measuring(music = true, sourceIndex = index, sourceCount = count))
        val tone = TestSoundPlayer().apply { start() }
        val leak = try {
            readRms(rec, SETTLE_SAMPLES) ?: return null
            readRms(rec, LEAK_SAMPLES) ?: return null
        } finally {
            tone.stop()
        }
        readRms(rec, SETTLE_SAMPLES) ?: return null // let the speaker tail die out

        var hits = 0
        var speechSumSq = 0.0
        var speechCount = 0L
        var clipSamples = 0L
        var totalSamples = 0L
        for (attempt in 1..ATTEMPTS) {
            if (MicCalibration.cancelRequested) return null
            MicCalibration.publish(MicCalibrationState.SayPhrase(attempt, ATTEMPTS, index, count))
            val outcome = listenForPhrase(rec) ?: return null
            if (outcome.recognized) hits++
            speechSumSq += outcome.speechSumSq
            speechCount += outcome.speechSamples
            clipSamples += outcome.clipSamples
            totalSamples += outcome.totalSamples
        }
        val speechRms = if (speechCount > 0) sqrt(speechSumSq / speechCount) else 0.0
        val clipped = totalSamples > 0 && clipSamples.toDouble() / totalSamples > 0.002
        return SourceResult(source, hits, floor, leak, speechRms, clipped)
    }

    private class PhraseOutcome(
        val recognized: Boolean,
        val speechSumSq: Double,
        val speechSamples: Long,
        val clipSamples: Long,
        val totalSamples: Long
    )

    /** Up to [PHRASE_TIMEOUT_SAMPLES] of audio through KWS + verifier; stops early once the phrase is confirmed. */
    private fun listenForPhrase(rec: AudioRecord): PhraseOutcome? {
        val stream = spotter.createStream("")
        speechGate.reset()
        val ring = FloatArray(RING_SAMPLES)
        var ringPos = 0
        var ringFilled = 0
        var hpX = 0f
        var hpY = 0f
        var recognized = false
        var speechSumSq = 0.0
        var speechSamples = 0L
        var clip = 0L
        var total = 0L
        var stopAt = Long.MAX_VALUE
        try {
            while (total < PHRASE_TIMEOUT_SAMPLES && total < stopAt) {
                if (MicCalibration.cancelRequested) return null
                val n = rec.read(shorts, 0, shorts.size)
                if (n <= 0) return null
                val chunk = FloatArray(n)
                var sumSq = 0.0
                for (i in 0 until n) {
                    val s = shorts[i].toInt()
                    if (abs(s) >= CLIP_LEVEL) clip++
                    val x = s / 32768f
                    val y = 0.9677f * (hpY + x - hpX)
                    hpX = x
                    hpY = y
                    chunk[i] = y
                    sumSq += (y * y).toDouble()
                    ring[ringPos] = y
                    ringPos = (ringPos + 1) % ring.size
                }
                ringFilled = minOf(ringFilled + n, ring.size)
                total += n
                speechGate.accept(chunk, n)
                if (speechGate.speechWithin(100L)) {
                    speechSumSq += sumSq
                    speechSamples += n
                }
                if (recognized) continue
                stream.acceptWaveform(chunk, SAMPLE_RATE)
                while (spotter.isReady(stream)) {
                    spotter.decode(stream)
                    if (spotter.getResult(stream).keyword.isNotBlank()) {
                        spotter.reset(stream)
                        val audio = FloatArray(ringFilled)
                        val start = (ringPos - ringFilled + ring.size) % ring.size
                        for (i in 0 until ringFilled) audio[i] = ring[(start + i) % ring.size]
                        val verdict = verifier.verify(audio)
                        log("CALIBRATION attempt stt=\"${verdict.text}\" accepted=${verdict.accepted}")
                        if (verdict.accepted && verdict.note == "phraseHeard") {
                            recognized = true
                            stopAt = total + TAIL_SAMPLES
                            break
                        }
                    }
                }
            }
        } finally {
            runCatching { stream.release() }
        }
        return PhraseOutcome(recognized, speechSumSq, speechSamples, clip, total)
    }

    /** RMS of the next [samples] (after the 85 Hz high-pass used everywhere else), or null on read failure. */
    private fun readRms(rec: AudioRecord, samples: Int): Double? {
        var hpX = 0f
        var hpY = 0f
        var sumSq = 0.0
        var got = 0
        while (got < samples) {
            if (MicCalibration.cancelRequested) return null
            val n = rec.read(shorts, 0, minOf(shorts.size, samples - got))
            if (n <= 0) return null
            for (i in 0 until n) {
                val x = shorts[i] / 32768f
                val y = 0.9677f * (hpY + x - hpX)
                hpX = x
                hpY = y
                sumSq += (y * y).toDouble()
            }
            got += n
        }
        return sqrt(sumSq / samples.coerceAtLeast(1))
    }

    /**
     * Broadband music-like test sound (pink noise with a slow chord swell) on the media stream at the user's
     * media volume, so the measured leakage matches what the mic picks up from their own music.
     */
    private class TestSoundPlayer {
        @Volatile private var playing = false
        private var thread: Thread? = null

        fun start() {
            playing = true
            thread = Thread({
                val rate = 16_000
                val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val track = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setSampleRate(rate)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(maxOf(minBuf, rate / 5 * 2))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                }.getOrNull() ?: return@Thread
                val buf = ShortArray(rate / 20)
                var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var b4 = 0.0; var b5 = 0.0; var b6 = 0.0
                var t = 0L
                val rnd = java.util.Random(7)
                try {
                    track.play()
                    while (playing) {
                        for (i in buf.indices) {
                            // Paul Kellet pink noise + A-minor triad, like a dense music bed
                            val white = rnd.nextDouble() * 2 - 1
                            b0 = 0.99886 * b0 + white * 0.0555179
                            b1 = 0.99332 * b1 + white * 0.0750759
                            b2 = 0.96900 * b2 + white * 0.1538520
                            b3 = 0.86650 * b3 + white * 0.3104856
                            b4 = 0.55000 * b4 + white * 0.5329522
                            b5 = -0.7616 * b5 - white * 0.0168980
                            val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.11
                            b6 = white * 0.115926
                            val sec = t.toDouble() / rate
                            val chord = (kotlin.math.sin(2 * Math.PI * 220.0 * sec) +
                                kotlin.math.sin(2 * Math.PI * 261.63 * sec) +
                                kotlin.math.sin(2 * Math.PI * 329.63 * sec)) / 3
                            val v = (pink * 0.6 + chord * 0.25).coerceIn(-1.0, 1.0)
                            buf[i] = (v * 0.5 * Short.MAX_VALUE).toInt().toShort()
                            t++
                        }
                        track.write(buf, 0, buf.size)
                    }
                } finally {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }, "riosense-mic-cal-tone").apply {
                isDaemon = true
                start()
            }
        }

        fun stop() {
            playing = false
            runCatching { thread?.join(500) }
            thread = null
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK = 1_600
        const val ATTEMPTS = 2
        const val SETTLE_SAMPLES = 8_000 // 0.5 s
        const val FLOOR_SAMPLES = 16_000 // 1 s
        const val LEAK_SAMPLES = 32_000 // 2 s
        const val RING_SAMPLES = 40_000 // 2.5 s
        const val TAIL_SAMPLES = 8_000L // keep measuring speech 0.5 s after a hit
        const val PHRASE_TIMEOUT_SAMPLES = 112_000L // 7 s per attempt
        const val CLIP_LEVEL = 32_000

        fun db(signal: Double, noise: Double): Double =
            if (signal <= 0.0) -20.0 else 20 * log10(signal / noise.coerceAtLeast(1e-5))
    }
}
