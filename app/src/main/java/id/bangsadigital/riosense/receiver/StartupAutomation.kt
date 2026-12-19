package id.bangsadigital.riosense.receiver

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import id.bangsadigital.riosense.MainActivity
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What happens when the head unit powers on (boot or ACC-on wake), like plugging in Android Auto:
 * bring RioSense to the front once the HU's own startup settles, then resume the last music app.
 */
object StartupAutomation {
    private const val TAG = "RioSenseStartup"
    private const val PREFS = "riosense_persistent_state"
    private const val KEY_OPEN_HOME = "startup_open_home"
    private const val KEY_AUTO_PLAY = "startup_auto_play"

    /** Wait for the HU's launcher, MCU and radio apps to finish starting so they don't steal the front. */
    const val OPEN_HOME_DELAY_MS = 6_000L
    /** Media apps need a moment after boot before a play key reaches their resumable session. */
    const val AUTO_PLAY_DELAY_MS = 4_000L
    private const val AUTO_PLAY_RETRY_MS = 4_000L
    /** Ignore repeated power-on broadcasts (BOOT_COMPLETED + vendor ACC_ON arrive together). */
    private const val DEBOUNCE_MS = 30_000L

    private val _openHome = MutableStateFlow(true)
    val openHome: StateFlow<Boolean> = _openHome
    private val _autoPlay = MutableStateFlow(true)
    val autoPlay: StateFlow<Boolean> = _autoPlay

    @Volatile private var lastRunMs = -DEBOUNCE_MS
    private val main = Handler(Looper.getMainLooper())

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _openHome.value = p.getBoolean(KEY_OPEN_HOME, true)
        _autoPlay.value = p.getBoolean(KEY_AUTO_PLAY, true)
    }

    fun setOpenHome(context: Context, value: Boolean) {
        _openHome.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_OPEN_HOME, value).apply()
    }

    fun setAutoPlay(context: Context, value: Boolean) {
        _autoPlay.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_PLAY, value).apply()
    }

    /** Runs the power-on sequence; [onDone] fires when nothing more is pending (for BroadcastReceiver.goAsync). */
    fun onPowerOn(context: Context, reason: String, onDone: () -> Unit = {}) {
        val app = context.applicationContext
        init(app)
        val now = SystemClock.elapsedRealtime()
        if (now - lastRunMs < DEBOUNCE_MS || (!_openHome.value && !_autoPlay.value)) {
            onDone()
            return
        }
        lastRunMs = now
        Log.i(TAG, "power on ($reason): openHome=${_openHome.value} autoPlay=${_autoPlay.value}")

        val homeDelay = if (_openHome.value) OPEN_HOME_DELAY_MS else 0L
        if (_openHome.value) main.postDelayed({ openHome(app) }, homeDelay)
        if (_autoPlay.value) {
            main.postDelayed({ autoPlay(app) }, homeDelay + AUTO_PLAY_DELAY_MS)
            // A music app that cold-starts from the key often misses the first PLAY: try once more.
            main.postDelayed({
                autoPlay(app)
                onDone()
            }, homeDelay + AUTO_PLAY_DELAY_MS + AUTO_PLAY_RETRY_MS)
        } else {
            main.postDelayed(onDone, homeDelay + 500)
        }
    }

    private fun openHome(context: Context) {
        // Android 10+ only lets a background app start an activity when it may draw overlays.
        if (android.os.Build.VERSION.SDK_INT >= 29 && !Settings.canDrawOverlays(context)) {
            Log.w(TAG, "open home skipped: overlay permission missing")
            return
        }
        runCatching {
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        }.onFailure { Log.w(TAG, "open home failed", it) }
    }

    private fun autoPlay(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am?.isMusicActive == true) {
            Log.i(TAG, "auto play skipped: something is already playing")
            return
        }
        // Without a live session this sends a media PLAY key, which Android routes to the last music app
        // (Spotify, YouTube Music...) and resumes it, the same way a Bluetooth/Android Auto connection does.
        runCatching { MediaSessionBridge.play(context) }.onFailure { Log.w(TAG, "auto play failed", it) }
    }
}
