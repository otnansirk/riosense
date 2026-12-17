package id.bangsadigital.riosense.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.log10
import kotlin.math.roundToInt

data class VolumeUiState(
    val percent: Int = 100,
    val muted: Boolean = false,
    val isSoftwareMode: Boolean = false
)

data class VolumeChangeResult(
    val beforePct: Int,
    val afterPct: Int,
    val moved: Boolean,
    val isSoftwareMode: Boolean,
    val fixedBySystem: Boolean
)

/**
 * Unified media volume controller for phones and Android Head Units.
 *
 * On phones and standard Android devices, drives [AudioManager.STREAM_MUSIC].
 * On Android Head Units that lock `STREAM_MUSIC` at 100% (`isVolumeFixed` or ignored
 * `setStreamVolume`), automatically switches to a global output-mix [DynamicsProcessing]
 * master input-gain stage (session 0, API 28+) so both the Obsidian volume slider and
 * voice volume commands smoothly attenuate/mute media playback.
 */
object HeadUnitVolumeController {

    private val _state = MutableStateFlow(VolumeUiState())
    val state: StateFlow<VolumeUiState> = _state.asStateFlow()

    @Volatile
    private var useSoftwareMode = false
    private var softwarePct = 100
    private var softwareMuted = false
    private var lastNonZeroPct = 60
    private var dynamicsProcessing: DynamicsProcessing? = null

    @Synchronized
    fun refreshFromSystem(context: Context): VolumeUiState {
        val am = audioManager(context)
        if (useSoftwareMode) {
            val snapshot = VolumeUiState(
                percent = if (softwareMuted) 0 else softwarePct,
                muted = softwareMuted,
                isSoftwareMode = true
            )
            _state.value = snapshot
            return snapshot
        }
        if (am == null) return _state.value

        val (minVol, maxVol) = streamBounds(am)
        val span = (maxVol - minVol).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVol, maxVol)
        val mutedNow = isStreamMuted(am) || cur <= minVol
        val pct = if (mutedNow) 0 else toPercent(cur, minVol, span)
        if (!mutedNow && pct > 0) {
            lastNonZeroPct = pct
        }

        if (isHardwareFixed(am)) {
            useSoftwareMode = true
            softwarePct = pct.coerceIn(1, 100)
            softwareMuted = mutedNow && pct == 0
            val snapshot = VolumeUiState(
                percent = if (softwareMuted) 0 else softwarePct,
                muted = softwareMuted,
                isSoftwareMode = true
            )
            _state.value = snapshot
            return snapshot
        }

        val snapshot = VolumeUiState(
            percent = pct,
            muted = mutedNow,
            isSoftwareMode = false
        )
        _state.value = snapshot
        return snapshot
    }

    @Synchronized
    fun setPercent(
        context: Context,
        targetPercent: Int,
        showSystemUi: Boolean = false
    ): VolumeChangeResult {
        val clamped = targetPercent.coerceIn(0, 100)
        val am = audioManager(context) ?: return VolumeChangeResult(
            beforePct = _state.value.percent,
            afterPct = clamped,
            moved = false,
            isSoftwareMode = useSoftwareMode,
            fixedBySystem = true
        )

        val beforeState = refreshFromSystem(context)
        if (useSoftwareMode) {
            return applySoftwarePercent(am, beforeState.percent, clamped, showSystemUi)
        }

        val (minVol, maxVol) = streamBounds(am)
        val span = (maxVol - minVol).coerceAtLeast(1)
        val beforeIdx = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVol, maxVol)
        val wasMuted = isStreamMuted(am)
        val targetIdx = minVol + ((clamped / 100f) * span).roundToInt().coerceIn(0, span)
        val uiFlags = if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0

        if (clamped > 0 && wasMuted) {
            runCatching {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
        }
        runCatching {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, uiFlags)
        }
        if (clamped == 0) {
            runCatching {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
            }
        }

        val afterIdx = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVol, maxVol)
        val nowMuted = isStreamMuted(am)
        val rejectedIndexChange = targetIdx != beforeIdx && afterIdx == beforeIdx
        val rejectedMuteZero = clamped == 0 && !nowMuted && afterIdx > minVol

        if (rejectedIndexChange || rejectedMuteZero) {
            useSoftwareMode = true
            softwarePct = beforeState.percent.coerceIn(1, 100)
            softwareMuted = beforeState.muted
            return applySoftwarePercent(am, beforeState.percent, clamped, showSystemUi)
        }

        val afterPct = if (nowMuted || afterIdx <= minVol) 0 else toPercent(afterIdx, minVol, span)
        if (afterPct > 0) lastNonZeroPct = afterPct
        _state.value = VolumeUiState(
            percent = afterPct,
            muted = nowMuted || afterIdx <= minVol,
            isSoftwareMode = false
        )
        return VolumeChangeResult(
            beforePct = beforeState.percent,
            afterPct = afterPct,
            moved = afterIdx != beforeIdx || nowMuted != wasMuted,
            isSoftwareMode = false,
            fixedBySystem = false
        )
    }

    @Synchronized
    fun stepBy(
        context: Context,
        deltaPercent: Int,
        showSystemUi: Boolean = false
    ): VolumeChangeResult {
        val current = refreshFromSystem(context)
        val base = if (current.muted) 0 else current.percent
        return setPercent(context, (base + deltaPercent).coerceIn(0, 100), showSystemUi)
    }

    @Synchronized
    fun setMuted(
        context: Context,
        mute: Boolean,
        showSystemUi: Boolean = false
    ): VolumeChangeResult {
        val before = refreshFromSystem(context)
        val am = audioManager(context) ?: return VolumeChangeResult(
            beforePct = before.percent,
            afterPct = before.percent,
            moved = false,
            isSoftwareMode = useSoftwareMode,
            fixedBySystem = true
        )

        if (useSoftwareMode) {
            val target = if (mute) 0 else lastNonZeroPct.coerceIn(15, 100)
            return applySoftwarePercent(am, before.percent, target, showSystemUi, explicitMute = mute)
        }

        val uiFlags = if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0
        val (minVol, maxVol) = streamBounds(am)
        val beforeIdx = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVol, maxVol)

        if (mute) {
            if (before.percent > 0) lastNonZeroPct = before.percent
            runCatching {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, uiFlags)
            }
            val nowMuted = isStreamMuted(am)
            if (!nowMuted && am.getStreamVolume(AudioManager.STREAM_MUSIC) > minVol) {
                runCatching {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, minVol, uiFlags)
                }
            }
            val stillAudible = !isStreamMuted(am) && am.getStreamVolume(AudioManager.STREAM_MUSIC) > minVol
            if (stillAudible) {
                useSoftwareMode = true
                softwarePct = before.percent.coerceIn(1, 100)
                softwareMuted = false
                return applySoftwarePercent(am, before.percent, 0, showSystemUi, explicitMute = true)
            }
            val after = refreshFromSystem(context)
            return VolumeChangeResult(
                beforePct = before.percent,
                afterPct = after.percent,
                moved = after.muted != before.muted || after.percent != before.percent,
                isSoftwareMode = false,
                fixedBySystem = false
            )
        } else {
            runCatching {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, uiFlags)
            }
            val span = (maxVol - minVol).coerceAtLeast(1)
            val afterIdx = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVol, maxVol)
            if (afterIdx <= minVol) {
                val restorePct = lastNonZeroPct.coerceIn(15, 100)
                val targetIdx = (minVol + ((restorePct / 100f) * span).roundToInt()).coerceIn(minVol + 1, maxVol)
                runCatching {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, uiFlags)
                }
            }
            val after = refreshFromSystem(context)
            return VolumeChangeResult(
                beforePct = before.percent,
                afterPct = after.percent,
                moved = after.muted != before.muted || after.percent != before.percent || afterIdx != beforeIdx,
                isSoftwareMode = false,
                fixedBySystem = false
            )
        }
    }

    @Synchronized
    fun toggleMute(context: Context): VolumeChangeResult {
        val current = refreshFromSystem(context)
        return setMuted(context, mute = !(current.muted || current.percent <= 0), showSystemUi = false)
    }

    @Synchronized
    fun release() {
        runCatching {
            dynamicsProcessing?.enabled = false
            dynamicsProcessing?.release()
        }
        dynamicsProcessing = null
    }

    private fun applySoftwarePercent(
        am: AudioManager,
        beforePct: Int,
        targetPct: Int,
        showSystemUi: Boolean,
        explicitMute: Boolean = targetPct == 0
    ): VolumeChangeResult {
        val clamped = targetPct.coerceIn(0, 100)
        val prevDisplayed = if (softwareMuted) 0 else softwarePct
        val effectiveMuted = explicitMute || clamped == 0

        if (!effectiveMuted && clamped > 0) {
            softwarePct = clamped
            lastNonZeroPct = clamped
        }
        softwareMuted = effectiveMuted

        val applied = applyDynamicsGain(effectiveMuted, if (effectiveMuted) 0 else softwarePct)
        if (!applied && showSystemUi) {
            runCatching {
                am.adjustVolume(AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
            }
        }

        val afterPct = if (softwareMuted) 0 else softwarePct
        _state.value = VolumeUiState(
            percent = afterPct,
            muted = softwareMuted,
            isSoftwareMode = true
        )
        return VolumeChangeResult(
            beforePct = beforePct,
            afterPct = afterPct,
            moved = applied && afterPct != prevDisplayed,
            isSoftwareMode = true,
            fixedBySystem = !applied
        )
    }

    private fun applyDynamicsGain(muted: Boolean, percent: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return runCatching {
            val dp = dynamicsProcessing ?: createDynamicsProcessing().also { dynamicsProcessing = it }
            if (muted || percent <= 0) {
                dp.setInputGainAllChannelsTo(-96f)
                dp.enabled = true
            } else if (percent >= 100) {
                dp.setInputGainAllChannelsTo(0f)
                dp.enabled = false
            } else {
                val linear = (percent / 100f).coerceIn(0.004f, 1f)
                val gainDb = (30f * log10(linear)).coerceIn(-48f, 0f)
                dp.setInputGainAllChannelsTo(gainDb)
                dp.enabled = true
            }
            true
        }.getOrElse {
            release()
            false
        }
    }

    private fun createDynamicsProcessing(): DynamicsProcessing {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw UnsupportedOperationException("DynamicsProcessing requires API 28+")
        }
        val cfg = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,
            false, 0,
            false, 0,
            false, 0,
            false
        ).build()
        return DynamicsProcessing(0, 0, cfg)
    }

    private fun audioManager(context: Context): AudioManager? =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private fun streamBounds(am: AudioManager): Pair<Int, Int> {
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val minVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { am.getStreamMinVolume(AudioManager.STREAM_MUSIC) }
                .getOrDefault(0)
                .coerceIn(0, maxVol - 1)
        } else {
            0
        }
        return minVol to maxVol
    }

    private fun isStreamMuted(am: AudioManager): Boolean =
        runCatching { am.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)

    private fun isHardwareFixed(am: AudioManager): Boolean =
        runCatching { am.isVolumeFixed }.getOrDefault(false)

    private fun toPercent(index: Int, minVol: Int, span: Int): Int =
        (((index - minVol).toFloat() / span.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
}
