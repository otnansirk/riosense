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
    const val ENROLL_CONSISTENCY = 2.65f

    const val FRAME = 400
    const val HOP = 160
    private const val NFFT = 512
    private const val NMEL = 26
    const val NCEP = 13

    data class VoiceTemplateGroup(val voiceId: Int, val templates: List<Array<FloatArray>>)
    data class MatchScore(val matched: Boolean, val best: Float, val top2Avg: Float)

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
    fun loadTemplates(context: Context): List<Array<FloatArray>> =
        loadVoiceTemplates(context).flatMap { it.templates }

    /** Complete voice templates grouped per enrolled person (enables multi-sample consensus). */
    fun loadVoiceTemplates(context: Context): List<VoiceTemplateGroup> {
        val voices = voiceIds(context)
        if (voices.isEmpty()) return emptyList()
        val files = dir(context).listFiles().orEmpty()
        return voices.mapNotNull { voiceId ->
            val templates = files
                .filter { f -> NAME.matchEntire(f.name)?.groupValues?.get(1)?.toInt() == voiceId }
                .sortedBy { it.name }
                .mapNotNull { f ->
                    runCatching {
                        val sb = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val pcm = ShortArray(sb.remaining()).also { sb.get(it) }
                        features(pcm)
                    }.getOrNull()?.takeIf { it.isNotEmpty() }
                }
            if (templates.isEmpty()) null else VoiceTemplateGroup(voiceId = voiceId, templates = templates)
        }
    }

    // ---- Matching ----

    /** Smallest distance between [utterance] and any template (lower = more alike). */
    fun bestDistance(utterance: Array<FloatArray>, templates: List<Array<FloatArray>>): Float =
        templates.minOfOrNull { dtw(utterance, it) } ?: Float.MAX_VALUE

    /**
     * Scores a segmented utterance against enrolled voice groups.
     * Enforces duration-ratio sanity (~0.55x..1.70x template length) and multi-sample consensus
     * so brief noises ("eh", coughs, door clicks) cannot false-trigger.
     */
    fun evaluateUtterance(
        utterance: Array<FloatArray>,
        groups: List<VoiceTemplateGroup>,
        noisy: Boolean
    ): MatchScore {
        if (utterance.isEmpty() || groups.isEmpty()) return MatchScore(false, Float.MAX_VALUE, Float.MAX_VALUE)
        var bestD1 = Float.MAX_VALUE
        var bestTop2 = Float.MAX_VALUE
        for (group in groups) {
            val ds = group.templates.map { t ->
                val minLen = (t.size * 0.55f).toInt().coerceAtLeast(15)
                val maxLen = (t.size * 1.70f).toInt().coerceAtLeast(minLen)
                if (utterance.size in minLen..maxLen) dtw(utterance, t) else Float.MAX_VALUE
            }.sorted()
            if (ds.isEmpty() || ds[0] >= Float.MAX_VALUE * 0.5f) continue
            val d1 = ds[0]
            val top2 = if (ds.size >= 2) (ds[0] + ds[1]) * 0.5f else ds[0]
            if (d1 < bestD1) {
                bestD1 = d1
                bestTop2 = top2
            }
        }
        val matched = (bestD1 <= 2.05f && bestTop2 <= 2.18f) ||
            (noisy && bestD1 <= 2.15f && bestTop2 <= 2.28f)
        return MatchScore(matched = matched, best = bestD1, top2Avg = bestTop2)
    }

    private data class SubsequenceHit(val distance: Float, val startIdx: Int, val endIdx: Int)

    /**
     * 2-stage continuous sliding-window detector (used when cabin noise / music is active):
     * 1) Subsequence DTW over window-normalized features locates a span matching wake phrase duration.
     * 2) Verifies the candidate span has real speech energy (rejects silence-padded grunts like "eh")
     *    and passes exact local-CMVN DTW consensus across that person's recorded templates.
     */
    fun evaluateStream(
        rawWindow: StreamingMfccBuffer.RawWindow,
        groups: List<VoiceTemplateGroup>
    ): MatchScore {
        val rawFrames = rawWindow.rawFrames
        val energies = rawWindow.energies
        val n = rawFrames.size
        if (n < 45 || energies.size != n || groups.isEmpty()) {
            return MatchScore(false, Float.MAX_VALUE, Float.MAX_VALUE)
        }
        val windowNorm = normalizeWindow(rawFrames)
        val sortedE = energies.sortedArray()
        val floor25 = sortedE[n / 4]
        val activeThreshold = maxOf(0.0018f, floor25 * 1.45f)

        var bestD1 = Float.MAX_VALUE
        var bestTop2 = Float.MAX_VALUE
        for (group in groups) {
            var bestHit: SubsequenceHit? = null
            for (t in group.templates) {
                val hit = subsequenceDtwHit(windowNorm, t)
                if (bestHit == null || hit.distance < bestHit.distance) {
                    bestHit = hit
                }
            }
            val hit = bestHit ?: continue
            if (hit.distance > 2.15f || hit.endIdx <= hit.startIdx || hit.endIdx > n) continue

            var activeFrames = 0
            for (k in hit.startIdx until hit.endIdx) {
                if (energies[k] >= activeThreshold) activeFrames++
            }
            val spanLen = hit.endIdx - hit.startIdx
            val activeRatio = activeFrames.toFloat() / spanLen
            if (activeRatio < 0.55f) continue

            val sliceRaw = rawFrames.copyOfRange(hit.startIdx, hit.endIdx)
            val localNorm = normalizeWindow(sliceRaw)
            val ds = group.templates.map { t ->
                val minLen = (t.size * 0.58f).toInt().coerceAtLeast(15)
                val maxLen = (t.size * 1.60f).toInt().coerceAtLeast(minLen)
                if (localNorm.size in minLen..maxLen) dtw(localNorm, t) else Float.MAX_VALUE
            }.sorted()
            if (ds.isEmpty() || ds[0] >= Float.MAX_VALUE * 0.5f) continue
            val d1 = ds[0]
            val top2 = if (ds.size >= 2) (ds[0] + ds[1]) * 0.5f else ds[0]
            if (d1 < bestD1) {
                bestD1 = d1
                bestTop2 = top2
            }
        }
        val matched = bestD1 <= 2.05f && bestTop2 <= 2.18f
        return MatchScore(matched = matched, best = bestD1, top2Avg = bestTop2)
    }

    internal fun extractRawFrame(
        preEmph: FloatArray,
        offset: Int,
        re: FloatArray,
        im: FloatArray,
        power: FloatArray,
        logMel: FloatArray,
        out: FloatArray
    ) {
        re.fill(0f); im.fill(0f)
        for (i in 0 until FRAME) re[i] = preEmph[offset + i] * window[i]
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
            out[c - 1] = s
        }
    }

    internal fun normalizeWindow(rawFrames: Array<FloatArray>): Array<FloatArray> {
        val frames = rawFrames.size
        if (frames == 0) return emptyArray()
        val dim = NCEP - 1
        val out = Array(frames) { FloatArray(dim) }
        for (c in 0 until dim) {
            var mean = 0f
            for (f in 0 until frames) mean += rawFrames[f][c]
            mean /= frames
            var v = 0f
            for (f in 0 until frames) {
                val d = rawFrames[f][c] - mean
                v += d * d
            }
            val sd = sqrt(v / frames) + 1e-6f
            for (f in 0 until frames) out[f][c] = (rawFrames[f][c] - mean) / sd
        }
        return out
    }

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
            extractRawFrame(x, f * HOP, re, im, power, logMel, out[f])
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

    private fun subsequenceDtwHit(stream: Array<FloatArray>, template: Array<FloatArray>): SubsequenceHit {
        val n = stream.size
        val m = template.size
        val minSpan = (m * 0.60f).toInt().coerceAtLeast(18)
        if (n < minSpan || m == 0) return SubsequenceHit(Float.MAX_VALUE, 0, 0)
        val maxSpan = (m * 1.55f).toInt().coerceAtLeast(minSpan)

        var prevCost = FloatArray(m + 1) { Float.POSITIVE_INFINITY }
        var curCost = FloatArray(m + 1)
        var prevStart = IntArray(m + 1)
        var curStart = IntArray(m + 1)
        prevCost[0] = 0f
        prevStart[0] = 0

        var best = Float.MAX_VALUE
        var bestStart = 0
        var bestEnd = 0
        for (i in 1..n) {
            curCost[0] = 0f
            curStart[0] = i
            val ai = stream[i - 1]
            for (j in 1..m) {
                val bj = template[j - 1]
                var d = 0f
                for (k in ai.indices) {
                    val t = ai[k] - bj[k]
                    d += t * t
                }
                val step = sqrt(d)
                val cDiag = prevCost[j - 1]
                val cUp = prevCost[j]
                if (j == 1) {
                    if (cDiag <= cUp) {
                        curCost[1] = step + cDiag
                        curStart[1] = prevStart[0]
                    } else {
                        curCost[1] = step + cUp
                        curStart[1] = prevStart[1]
                    }
                } else {
                    val cLeft = curCost[j - 1]
                    if (cDiag <= cUp && cDiag <= cLeft) {
                        curCost[j] = step + cDiag
                        curStart[j] = prevStart[j - 1]
                    } else if (cUp <= cLeft) {
                        curCost[j] = step + cUp
                        curStart[j] = prevStart[j]
                    } else {
                        curCost[j] = step + cLeft
                        curStart[j] = curStart[j - 1]
                    }
                }
            }
            val endCost = curCost[m]
            if (endCost < Float.POSITIVE_INFINITY) {
                val startIdx = curStart[m]
                val span = i - startIdx
                if (span in minSpan..maxSpan) {
                    val norm = endCost / (span + m)
                    if (norm < best) {
                        best = norm
                        bestStart = startIdx
                        bestEnd = i
                    }
                }
            }
            val tmpC = prevCost; prevCost = curCost; curCost = tmpC
            val tmpS = prevStart; prevStart = curStart; curStart = tmpS
        }
        return SubsequenceHit(best, bestStart, bestEnd)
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
        // Speech band (250-4500 Hz) ignores car engine/road rumble (<250 Hz) and music hi-hat hiss (>4.5 kHz)
        val lo = mel(250.0)
        val hi = mel(4500.0)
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
 * Incremental raw MFCC circular buffer (~1.8 s window) for continuous subsequence DTW detection
 * when road noise or cabin music prevents clean silence-based segmentation.
 */
class StreamingMfccBuffer(private val capacityFrames: Int = 180) {
    data class RawWindow(val rawFrames: Array<FloatArray>, val energies: FloatArray)

    private val ring = Array(capacityFrames) { FloatArray(WakeTemplateMatcher.NCEP - 1) }
    private val energyRing = FloatArray(capacityFrames)
    private var writePos = 0
    private var frameCount = 0

    private var sampleBuf = FloatArray(4096)
    private var sampleCount = 0
    private var prevRawSample = 0f
    private var hasPrevSample = false

    private var hpState = 0f
    private var hpPrevIn = 0f

    private val re = FloatArray(512)
    private val im = FloatArray(512)
    private val power = FloatArray(257)
    private val logMel = FloatArray(26)

    fun clear() {
        writePos = 0
        frameCount = 0
        sampleCount = 0
        prevRawSample = 0f
        hasPrevSample = false
        hpState = 0f
        hpPrevIn = 0f
    }

    /** Appends [count] PCM samples, extracts all complete MFCC frames, and returns high-pass (~270 Hz) peak. */
    fun push(pcm: ShortArray, count: Int): Int {
        if (count <= 0) return 0
        if (sampleCount + count > sampleBuf.size) {
            sampleBuf = sampleBuf.copyOf(sampleCount + count + 1024)
        }
        var hpPeak = 0
        for (i in 0 until count) {
            val raw = pcm[i].toFloat()
            val hp = 0.90f * (hpState + raw - hpPrevIn)
            hpState = hp
            hpPrevIn = raw
            val hpAbs = kotlin.math.abs(hp.roundToInt())
            if (hpAbs > hpPeak) hpPeak = hpAbs

            val pre = if (!hasPrevSample) {
                hasPrevSample = true
                raw / 32768f
            } else {
                (raw - 0.97f * prevRawSample) / 32768f
            }
            prevRawSample = raw
            sampleBuf[sampleCount++] = pre
        }

        var pos = 0
        while (pos + WakeTemplateMatcher.FRAME <= sampleCount) {
            var sumAbs = 0f
            for (k in 0 until WakeTemplateMatcher.FRAME) {
                sumAbs += kotlin.math.abs(sampleBuf[pos + k])
            }
            energyRing[writePos] = sumAbs / WakeTemplateMatcher.FRAME
            WakeTemplateMatcher.extractRawFrame(sampleBuf, pos, re, im, power, logMel, ring[writePos])
            writePos = (writePos + 1) % capacityFrames
            if (frameCount < capacityFrames) frameCount++
            pos += WakeTemplateMatcher.HOP
        }
        val leftover = sampleCount - pos
        if (leftover > 0 && pos > 0) {
            System.arraycopy(sampleBuf, pos, sampleBuf, 0, leftover)
        }
        sampleCount = leftover
        return hpPeak
    }

    /** Returns raw MFCC frames + energies for the last [maxFrames] (or null if < 45 frames captured). */
    fun snapshotRaw(maxFrames: Int = 160): RawWindow? {
        val count = minOf(frameCount, maxFrames)
        if (count < 45) return null
        val start = (writePos - count + capacityFrames) % capacityFrames
        val windowRaw = Array(count) { i -> ring[(start + i) % capacityFrames].copyOf() }
        val energies = FloatArray(count) { i -> energyRing[(start + i) % capacityFrames] }
        return RawWindow(windowRaw, energies)
    }
}

/**
 * Cuts the mic stream into short utterances (0.36–2.5 s of sound followed by ~0.3 s of quiet).
 * Uses a ~270 Hz high-pass filter so low-frequency car engine rumble / music bass does not drown out voice onset.
 */
class UtteranceSegmenter(private val onUtterance: (ShortArray) -> Unit) {
    private companion object {
        const val FRAME = 320 // 20 ms
        const val END_QUIET_FRAMES = 15 // 300 ms
        const val MIN_FRAMES = 18 // 360 ms (rejects short grunts like "eh")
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
    private var hpState = 0f
    private var hpPrevIn = 0f
    private var speechStart = -1L
    private var lastLoud = -1L
    private var quiet = 0
    private var calibrationFramesLeft = 0
    private val calibPeaks = IntArray(12)
    private var calibCount = 0
    private var spanPeakSum = 0L
    private var spanPeakCount = 0

    val currentNoiseFloor: Float
        get() = noiseFloor

    fun reset(resetNoiseFloor: Boolean = false) {
        speechStart = -1; quiet = 0; frameFill = 0; framePeak = 0
        hpState = 0f; hpPrevIn = 0f
        spanPeakSum = 0L; spanPeakCount = 0
        if (resetNoiseFloor) {
            noiseFloor = 300f
            calibrationFramesLeft = 12
            calibCount = 0
        }
    }

    fun accept(
        data: ShortArray,
        n: Int,
        minThreshold: Int = MIN_THRESHOLD,
        noiseRatio: Float = 2.1f,
        minFrames: Int = MIN_FRAMES,
        endQuietFrames: Int = END_QUIET_FRAMES,
        blendRawHalf: Boolean = false
    ) {
        for (i in 0 until n) {
            val s = data[i]
            history[(written % HISTORY).toInt()] = s
            written++
            val raw = s.toFloat()
            val hp = 0.90f * (hpState + raw - hpPrevIn)
            hpState = hp
            hpPrevIn = raw
            val hpAbs = kotlin.math.abs(hp.roundToInt())
            val a = if (blendRawHalf) {
                maxOf(hpAbs, kotlin.math.abs(s.toInt()) / 2)
            } else {
                hpAbs
            }
            if (a > framePeak) framePeak = a
            if (++frameFill == FRAME) {
                onFrame(framePeak, minThreshold, noiseRatio, minFrames, endQuietFrames)
                frameIndex++
                frameFill = 0
                framePeak = 0
            }
        }
    }

    private fun onFrame(
        peak: Int,
        minThreshold: Int,
        noiseRatio: Float,
        minFrames: Int,
        endQuietFrames: Int
    ) {
        // Fast initial calibration (~240 ms) so hot mics never get stuck in 2.5s MAX_FRAMES lockouts.
        if (calibrationFramesLeft > 0) {
            if (calibCount < calibPeaks.size) calibPeaks[calibCount++] = peak
            calibrationFramesLeft--
            if (calibrationFramesLeft == 0 && calibCount > 0) {
                val sorted = calibPeaks.copyOf(calibCount).also { it.sort() }
                val p60 = sorted[(calibCount * 3) / 5]
                noiseFloor = p60.toFloat().coerceIn(120f, 3_500f)
            }
            return
        }
        val threshold = maxOf(minThreshold.toFloat(), noiseFloor * noiseRatio)
        val loud = peak > threshold
        if (!loud && speechStart < 0) noiseFloor = noiseFloor * 0.97f + peak * 0.03f
        if (loud) {
            if (speechStart < 0) {
                speechStart = frameIndex
                spanPeakSum = 0L
                spanPeakCount = 0
            }
            spanPeakSum += peak
            spanPeakCount++
            lastLoud = frameIndex
            quiet = 0
            if (frameIndex - speechStart > MAX_FRAMES) {
                // Continuous cabin noise / hot mic: jump noise floor immediately instead of locking out repeatedly.
                val spanAvg = if (spanPeakCount > 0) spanPeakSum.toFloat() / spanPeakCount else peak.toFloat()
                noiseFloor = maxOf(noiseFloor * 1.25f, spanAvg * 1.05f).coerceAtMost(4_500f)
                speechStart = -1
                quiet = 0
                spanPeakSum = 0L
                spanPeakCount = 0
            }
            return
        }
        if (speechStart < 0) return
        if (++quiet > endQuietFrames) {
            val frames = lastLoud - speechStart + 1
            if (frames in minFrames..MAX_FRAMES) {
                val from = maxOf(speechStart * FRAME - PAD, written - HISTORY)
                val to = minOf((lastLoud + 1) * FRAME + PAD, written)
                onUtterance(ShortArray((to - from).toInt()) { history[((from + it) % HISTORY).toInt()] })
            }
            speechStart = -1
            quiet = 0
            spanPeakSum = 0L
            spanPeakCount = 0
        }
    }
}
