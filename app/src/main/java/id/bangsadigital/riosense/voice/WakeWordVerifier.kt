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

    /** Full transcript of [audio] with the Indonesian STT, or null if the model is unavailable. */
    fun transcribe(audio: FloatArray): String? {
        val recognizer = ZipformerIdModel.recognizer ?: ZipformerIdModel.ensureLoaded(context) ?: return null
        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(audio, SAMPLE_RATE)
            stream.acceptWaveform(FloatArray(TAIL_PAD_SAMPLES), SAMPLE_RATE)
            stream.inputFinished()
            while (recognizer.isReady(stream)) recognizer.decode(stream)
            recognizer.getResult(stream).text.trim()
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { stream.release() }
        }
    }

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
        private val WHITESPACE = Regex("\\s+")

        /**
         * "Halo Rio" as the Indonesian STT writes it, after joining up to 4 consecutive words:
         * halo/hallo/alo/hello/helo + rio/ryo/rieu/riyo/dio, optionally clipped into "rium"/"rion" ("HALLORIO", "HALO RIO", "HA LO RI O", "ALO RYO").
         * The greeting is required, so "Rio, tadi ke mana?", "nyalakan radio" or "halo dia" are rejected.
         */
        private val HALO_RIO = Regex("^h?[ae]l{1,2}o{1,2}w?[rd]h?[iye]{1,2}[yw]?[oue]{1,2}[mnh]?$")

        fun matchesPhrase(text: String): Boolean = findPhrase(text.lowercase().split(NON_LETTERS).filter { it.isNotEmpty() }) != null

        /**
         * Removes everything up to and including the first "Halo Rio" so "halo rio jam berapa sekarang" becomes
         * "jam berapa sekarang". Text without the wake phrase is returned unchanged (trimmed).
         */
        fun stripWakePhrase(text: String): String {
            val words = text.trim().split(WHITESPACE).filter { it.isNotEmpty() }
            val letters = words.map { it.lowercase().replace(NON_LETTERS, "") }
            val end = findPhrase(letters) ?: return text.trim()
            return words.drop(end + 1).joinToString(" ").trim().trimStart(',', '.', '!', '?').trim()
        }

        /** Index of the last word of the first wake phrase occurrence, or null. Empty entries are skipped. */
        private fun findPhrase(words: List<String>): Int? {
            for (i in words.indices) {
                if (words[i].isEmpty()) continue
                val joined = StringBuilder()
                var used = 0
                var j = i
                while (j < words.size && used < 4) {
                    if (words[j].isNotEmpty()) {
                        joined.append(words[j])
                        used++
                        if (HALO_RIO.matches(joined)) return j
                    }
                    j++
                }
            }
            return null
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

    /** Total 32 ms windows judged as speech since creation (callers diff it to count speech after a point). */
    var speechWindows = 0L
        private set

    /** Consecutive 32 ms non-speech windows up to now. */
    var silentRunWindows = 0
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
                if (prob >= SPEECH_PROB) {
                    lastSpeechMs = SystemClock.elapsedRealtime()
                    speechWindows++
                    silentRunWindows = 0
                } else {
                    silentRunWindows++
                }
            }
        }
    }

    fun speechWithin(ms: Long): Boolean =
        lastSpeechMs != 0L && SystemClock.elapsedRealtime() - lastSpeechMs <= ms

    fun reset() {
        filled = 0
        lastSpeechMs = 0L
        silentRunWindows = 0
        runCatching { vad?.reset() }
    }

    fun release() {
        runCatching { vad?.release() }
    }

    companion object {
        const val WINDOW_MS = 32L
        private const val WINDOW = 512 // 32 ms at 16 kHz (Silero window)
        private const val SPEECH_PROB = 0.5f
    }
}
