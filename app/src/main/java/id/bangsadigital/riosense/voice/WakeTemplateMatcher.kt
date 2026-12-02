package id.bangsadigital.riosense.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Personal wake word: each driver (up to [MAX_VOICES] people) records "Hai Rio" a few times, and each heard utterance is compared to
 * those samples (MFCC + dynamic time warping). No model and no download: a few KB of audio and a little
 * CPU only when someone speaks. It works with any accent, because it learns from the driver's own voice.
 */
object WakeTemplateMatcher {
    const val SAMPLE_RATE = 16_000
    const val SAMPLES_NEEDED = 3

    /** Max DTW distance that counts as the wake phrase (real car-mic data: match ~1.1–1.8, other speech 2.2+). */
    const val MATCH_THRESHOLD = 2.0f

    /** An enrollment sample must resemble the earlier ones this much (else: "say it again"). */
    const val ENROLL_CONSISTENCY = 2.4f

    private const val FRAME = 400
    private const val HOP = 160
    private const val NFFT = 512
    private const val NMEL = 26
    private const val NCEP = 13

    private val window = FloatArray(FRAME) { (0.54 - 0.46 * cos(2 * PI * it / (FRAME - 1))).toFloat() }
    private val melBank: Array<FloatArray> = buildMelBank()
    private val dct: Array<FloatArray> = Array(NCEP) { k ->
        FloatArray(NMEL) { n -> cos(PI / NMEL * k * (n + 0.5)).toFloat() }
    }

    // ---- Template storage: files/wake_templates/v<voice>_t<n>.pcm (one voice per person) ----

    const val MAX_VOICES = 5

    private fun dir(context: Context) = File(context.filesDir, "wake_templates")

    private val NAME = Regex("v(\\d+)_t(\\d+)\\.pcm")

    /** Voices that have all their samples recorded, sorted (1, 2, ...). */
    fun voiceIds(context: Context): List<Int> {
        val d = dir(context)
        // Migrate the single-voice layout (t0.pcm ...) to voice 1
        d.listFiles { f -> f.name.matches(Regex("t\\d+\\.pcm")) }?.forEach { it.renameTo(File(d, "v1_${it.name}")) }
        return d.listFiles().orEmpty()
            .mapNotNull { NAME.matchEntire(it.name)?.groupValues?.get(1)?.toInt() }
            .groupingBy { it }.eachCount()
            .filterValues { it >= SAMPLES_NEEDED }
            .keys.sorted()
    }

    /** Lowest free voice number (fills the gap left by a deleted voice). */
    fun nextVoiceId(context: Context): Int {
        val used = voiceIds(context).toSet()
        return (1..MAX_VOICES + 1).first { it !in used }
    }

    fun deleteVoice(context: Context, voice: Int) {
        dir(context).listFiles { f -> f.name.startsWith("v${voice}_") }?.forEach { it.delete() }
    }

    fun save(context: Context, voice: Int, index: Int, pcm: ShortArray) {
        val d = dir(context).apply { mkdirs() }
        val bb = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        pcm.forEach { bb.putShort(it) }
        File(d, "v${voice}_t$index.pcm").writeBytes(bb.array())
    }

    private val previewSeq = AtomicLong(0L)

    fun loadSamplePcm(context: Context, voice: Int): ShortArray? {
        val d = dir(context)
        val file = File(d, "v${voice}_t0.pcm").takeIf { it.exists() }
            ?: d.listFiles { f -> NAME.matchEntire(f.name)?.groupValues?.get(1)?.toInt() == voice }
                ?.minByOrNull { it.name }
            ?: return null
        return runCatching {
            val sb = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            ShortArray(sb.remaining()).also { sb.get(it) }
        }.getOrNull()
    }

    /** Plays the first recorded sample of [voice] while pausing wake-word listening so echo doesn't trigger it. */
    suspend fun playPreview(context: Context, voice: Int) = withContext(Dispatchers.IO) {
        val raw = loadSamplePcm(context, voice)?.takeIf { it.isNotEmpty() } ?: return@withContext
        val peak = raw.maxOf { s ->
            val v = kotlin.math.abs(s.toInt())
            if (v > Short.MAX_VALUE) Short.MAX_VALUE.toInt() else v
        }
        val pcm = if (peak in 1..20_000) {
            val gain = minOf(24_000f / peak, 3.0f)
            ShortArray(raw.size) { i ->
                (raw[i] * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        } else {
            raw
        }

        val token = previewSeq.incrementAndGet()
        WakeWordSignals.pausedByRioSense = true

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, 4096))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        try {
            val durationMs = (pcm.size * 1000L) / SAMPLE_RATE
            val startMs = SystemClock.elapsedRealtime()
            track.play()
            track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
            val remainingMs = (durationMs + 180L) - (SystemClock.elapsedRealtime() - startMs)
            if (remainingMs > 0L) delay(remainingMs)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
            withContext(NonCancellable) {
                delay(250L)
                if (previewSeq.get() == token) {
                    WakeWordSignals.pausedByRioSense = false
                }
            }
        }
    }

    /** Features of every complete voice's samples (empty if none recorded yet). */
    fun loadTemplates(context: Context): List<Array<FloatArray>> {
        val voices = voiceIds(context).toSet()
        return dir(context).listFiles().orEmpty()
            .filter { f -> NAME.matchEntire(f.name)?.groupValues?.get(1)?.toInt() in voices }
            .sortedBy { it.name }
            .mapNotNull { f ->
                runCatching {
                    val sb = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val pcm = ShortArray(sb.remaining()).also { sb.get(it) }
                    features(pcm)
                }.getOrNull()
            }
    }

    // ---- Matching ----

    /** Smallest distance between [utterance] and any template (lower = more alike). */
    fun bestDistance(utterance: Array<FloatArray>, templates: List<Array<FloatArray>>): Float =
        templates.minOfOrNull { dtw(utterance, it) } ?: Float.MAX_VALUE

    /** 12 MFCCs per 10 ms frame, normalized per utterance (so loudness and mic distance don't matter). */
    fun features(pcm: ShortArray): Array<FloatArray> {
        if (pcm.size < FRAME + HOP) return emptyArray()
        val x = FloatArray(pcm.size)
        x[0] = pcm[0] / 32768f
        for (i in 1 until pcm.size) x[i] = (pcm[i] - 0.97f * pcm[i - 1]) / 32768f
        val frames = (x.size - FRAME + HOP - 1) / HOP
        val re = FloatArray(NFFT)
        val im = FloatArray(NFFT)
        val power = FloatArray(NFFT / 2 + 1)
        val logMel = FloatArray(NMEL)
        val out = Array(frames) { FloatArray(NCEP - 1) }
        for (f in 0 until frames) {
            val off = f * HOP
            re.fill(0f); im.fill(0f)
            for (i in 0 until FRAME) re[i] = x[off + i] * window[i]
            fft(re, im)
            for (k in power.indices) power[k] = re[k] * re[k] + im[k] * im[k]
            for (m in 0 until NMEL) {
                var s = 0f
                val bank = melBank[m]
                for (k in bank.indices) s += bank[k] * power[k]
                logMel[m] = ln(s + 1e-6f)
            }
            for (c in 1 until NCEP) {
                var s = 0f
                val row = dct[c]
                for (n in 0 until NMEL) s += row[n] * logMel[n]
                out[f][c - 1] = s
            }
        }
        // Per-utterance mean/variance normalization
        for (c in 0 until NCEP - 1) {
            var mean = 0f
            for (f in 0 until frames) mean += out[f][c]
            mean /= frames
            var v = 0f
            for (f in 0 until frames) { val d = out[f][c] - mean; v += d * d }
            val sd = sqrt(v / frames) + 1e-6f
            for (f in 0 until frames) out[f][c] = (out[f][c] - mean) / sd
        }
        return out
    }

    private fun dtw(a: Array<FloatArray>, b: Array<FloatArray>): Float {
        val n = a.size
        val m = b.size
        if (n == 0 || m == 0) return Float.MAX_VALUE
        var prev = FloatArray(m + 1) { Float.POSITIVE_INFINITY }
        var cur = FloatArray(m + 1)
        prev[0] = 0f
        for (i in 1..n) {
            cur[0] = Float.POSITIVE_INFINITY
            val ai = a[i - 1]
            for (j in 1..m) {
                val bj = b[j - 1]
                var d = 0f
                for (k in ai.indices) { val t = ai[k] - bj[k]; d += t * t }
                cur[j] = sqrt(d) + min(prev[j], min(cur[j - 1], prev[j - 1]))
            }
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[m] / (n + m)
    }

    private fun buildMelBank(): Array<FloatArray> {
        fun mel(f: Double) = 2595 * log10(1 + f / 700)
        fun hz(m: Double) = 700 * (10.0.pow(m / 2595) - 1)
        val lo = mel(100.0)
        val hi = mel(7600.0)
        val bins = IntArray(NMEL + 2) { i ->
            val f = hz(lo + (hi - lo) * i / (NMEL + 1))
            ((NFFT + 1) * f / SAMPLE_RATE).toInt()
        }
        return Array(NMEL) { idx ->
            val i = idx + 1
            FloatArray(NFFT / 2 + 1).also { bank ->
                for (k in bins[i - 1] until bins[i]) bank[k] = (k - bins[i - 1]).toFloat() / maxOf(1, bins[i] - bins[i - 1])
                for (k in bins[i] until bins[i + 1]) bank[k] = (bins[i + 1] - k).toFloat() / maxOf(1, bins[i + 1] - bins[i])
            }
        }
    }

    /** In-place radix-2 FFT (size = NFFT). */
    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang).toFloat()
            val wi = kotlin.math.sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f
                var ci = 0f
                for (k in 0 until len / 2) {
                    val a = i + k
                    val b = a + len / 2
                    val tr = re[b] * cr - im[b] * ci
                    val ti = re[b] * ci + im[b] * cr
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/**
 * Cuts the mic stream into short utterances (0.25–2.5 s of sound followed by ~0.4 s of quiet).
 * The loudness threshold follows the background noise (road / AC), so it works in a moving car.
 */
class UtteranceSegmenter(private val onUtterance: (ShortArray) -> Unit) {
    private companion object {
        const val FRAME = 320 // 20 ms
        const val END_QUIET_FRAMES = 20 // 400 ms
        const val MIN_FRAMES = 12 // 240 ms
        const val MAX_FRAMES = 125 // 2.5 s
        const val PAD = 800 // 50 ms kept before/after
        const val HISTORY = 16_000 * 4
        const val MIN_THRESHOLD = 1_300
    }

    private val history = ShortArray(HISTORY)
    private var written = 0L // total samples seen
    private var framePeak = 0
    private var frameFill = 0
    private var frameIndex = 0L
    private var noiseFloor = 300f
    private var speechStart = -1L
    private var lastLoud = -1L
    private var quiet = 0

    fun reset(resetNoiseFloor: Boolean = false) {
        speechStart = -1; quiet = 0; frameFill = 0; framePeak = 0
        if (resetNoiseFloor) noiseFloor = 300f
    }

    fun accept(data: ShortArray, n: Int, minThreshold: Int = MIN_THRESHOLD) {
        for (i in 0 until n) {
            val s = data[i]
            history[(written % HISTORY).toInt()] = s
            written++
            val a = kotlin.math.abs(s.toInt())
            if (a > framePeak) framePeak = a
            if (++frameFill == FRAME) {
                onFrame(framePeak, minThreshold)
                frameIndex++
                frameFill = 0
                framePeak = 0
            }
        }
    }

    private fun onFrame(peak: Int, minThreshold: Int) {
        val threshold = maxOf(minThreshold.toFloat(), noiseFloor * 3f)
        val loud = peak > threshold
        if (!loud && speechStart < 0) noiseFloor = noiseFloor * 0.97f + peak * 0.03f
        if (loud) {
            if (speechStart < 0) speechStart = frameIndex
            lastLoud = frameIndex
            quiet = 0
            if (frameIndex - speechStart > MAX_FRAMES) speechStart = -1 // too long: talking/music, not a wake word
            return
        }
        if (speechStart < 0) return
        if (++quiet > END_QUIET_FRAMES) {
            val frames = lastLoud - speechStart + 1
            if (frames in MIN_FRAMES..MAX_FRAMES) {
                val from = maxOf(speechStart * FRAME - PAD, written - HISTORY)
                val to = minOf((lastLoud + 1) * FRAME + PAD, written)
                onUtterance(ShortArray((to - from).toInt()) { history[((from + it) % HISTORY).toInt()] })
            }
            speechStart = -1
            quiet = 0
        }
    }
}
