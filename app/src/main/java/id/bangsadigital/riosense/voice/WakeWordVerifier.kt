package id.bangsadigital.riosense.voice

import android.content.Context
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/**
 * Second-stage wake word check: the English-phoneme KWS is kept permissive so Indonesian-accented calls are
 * caught, then the last ~2.5 s of audio is transcribed by the Indonesian Zipformer2 STT and only accepted when
 * the text actually contains "Halo Rio". Rejects other greetings, conversation, music and noise that merely
 * sound similar to the KWS.
 */
internal class WakeWordVerifier(private val context: Context) {

    data class Verdict(val accepted: Boolean, val text: String, val elapsedMs: Long, val note: String)

    fun verify(audio: FloatArray): Verdict {
        val t0 = SystemClock.elapsedRealtime()
        val recognizer = ZipformerIdModel.recognizer ?: ZipformerIdModel.ensureLoaded(context)
            // Fail open: without the STT model behave like the plain KWS rather than going deaf.
            ?: return Verdict(true, "", SystemClock.elapsedRealtime() - t0, "sttUnavailable")
        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(audio, SAMPLE_RATE)
            stream.acceptWaveform(FloatArray(TAIL_PAD_SAMPLES), SAMPLE_RATE)
            stream.inputFinished()
            while (recognizer.isReady(stream)) recognizer.decode(stream)
            val text = recognizer.getResult(stream).text.trim()
            val ok = matchesPhrase(text)
            Verdict(ok, text, SystemClock.elapsedRealtime() - t0, if (ok) "phraseHeard" else "phraseMissing")
        } catch (err: Throwable) {
            Verdict(true, "", SystemClock.elapsedRealtime() - t0, "sttError:${err.javaClass.simpleName}")
        } finally {
            runCatching { stream.release() }
        }
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val TAIL_PAD_SAMPLES = 4_800 // 300 ms of silence flushes the last word
        private val NON_LETTERS = Regex("[^a-z]+")

        /**
         * "Halo Rio" as the Indonesian STT writes it, after joining up to 4 consecutive words:
         * halo/hallo/alo/hello/helo + rio/ryo/rieu/riyo/dio, optionally clipped into "rium"/"rion" ("HALLORIO", "HALO RIO", "HA LO RI O", "ALO RYO").
         * The greeting is required, so "Rio, tadi ke mana?", "nyalakan radio" or "halo dia" are rejected.
         */
        private val HALO_RIO = Regex("^h?[ae]l{1,2}o{1,2}w?[rd]h?[iye]{1,2}[yw]?[oue]{1,2}[mnh]?$")

        fun matchesPhrase(text: String): Boolean {
            val words = text.lowercase().split(NON_LETTERS).filter { it.isNotEmpty() }
            for (i in words.indices) {
                val joined = StringBuilder()
                for (j in i until minOf(i + 4, words.size)) {
                    joined.append(words[j])
                    if (HALO_RIO.matches(joined)) return true
                }
            }
            return false
        }
    }
}

/**
 * Silero VAD (~0.6 MB) used as a cheap speech gate: KWS hits without recent human speech (turn signal clicks,
 * road thumps, AC hiss) are dropped, and the software gain only boosts audio while someone is talking.
 */
internal class WakeSpeechGate(context: Context) {
    private val vad: Vad? = runCatching {
        Vad(
            assetManager = context.applicationContext.assets,
            config = VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(
                    model = "vad/silero_vad.onnx",
                    threshold = SPEECH_PROB,
                    minSilenceDuration = 0.25f,
                    minSpeechDuration = 0.25f,
                    windowSize = WINDOW
                ),
                sampleRate = 16_000,
                numThreads = 1,
                provider = "cpu",
                debug = false
            )
        )
    }.getOrNull()

    private val window = FloatArray(WINDOW)
    private var filled = 0

    val available: Boolean get() = vad != null

    /** Elapsed-realtime of the last 32 ms window judged as speech (0 = never). */
    var lastSpeechMs = 0L
        private set

    fun accept(samples: FloatArray, count: Int) {
        val v = vad ?: return
        var i = 0
        while (i < count) {
            val n = minOf(WINDOW - filled, count - i)
            System.arraycopy(samples, i, window, filled, n)
            filled += n
            i += n
            if (filled == WINDOW) {
                filled = 0
                val prob = runCatching { v.compute(window) }.getOrDefault(0f)
                if (prob >= SPEECH_PROB) lastSpeechMs = SystemClock.elapsedRealtime()
            }
        }
    }

    fun speechWithin(ms: Long): Boolean =
        lastSpeechMs != 0L && SystemClock.elapsedRealtime() - lastSpeechMs <= ms

    fun reset() {
        filled = 0
        lastSpeechMs = 0L
        runCatching { vad?.reset() }
    }

    fun release() {
        runCatching { vad?.release() }
    }

    private companion object {
        const val WINDOW = 512 // 32 ms at 16 kHz (Silero window)
        const val SPEECH_PROB = 0.5f
    }
}
