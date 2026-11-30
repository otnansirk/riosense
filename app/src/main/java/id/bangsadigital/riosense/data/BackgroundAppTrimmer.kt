package id.bangsadigital.riosense.data

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import id.bangsadigital.riosense.launcher.CallBridge
import id.bangsadigital.riosense.launcher.ForegroundAppTracker
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.NavigationBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Automatic RAM optimizer: when the head unit FIRST shows memory pressure (not when it is already
 * critical), closes the background processes of apps that haven't been used for a while.
 *
 * Safe by design:
 * - Uses ActivityManager.killBackgroundProcesses: only CACHED background processes die. Anything on
 *   screen or running a foreground service (navigation, music playback, calls) is untouched by Android.
 * - Never touches system / head-unit apps (Bluetooth, radio, CAN bus, keyboard, ...), RioSense itself,
 *   the active music / navigation / call app, or apps used in the last [RECENT_USE_MS].
 * - At most once every [MIN_INTERVAL_MS], so apps are not killed and restarted in a loop.
 */
object BackgroundAppTrimmer {

    data class LastRun(val timeMs: Long, val closedCount: Int)

    private const val PREFS = "riosense_persistent_state"
    private const val KEY_ENABLED = "auto_ram_optimize_enabled"
    private const val RECENT_USE_MS = 30 * 60_000L
    private const val MIN_INTERVAL_MS = 10 * 60_000L
    /** Early pressure threshold: act when free RAM drops below this share of total RAM. */
    private const val LOW_FREE_RAM_FRACTION = 0.15

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _lastRun = MutableStateFlow<LastRun?>(null)
    val lastRun: StateFlow<LastRun?> = _lastRun.asStateFlow()

    /** Head units with at most ~3 GB RAM benefit; on bigger RAM Android manages fine and warm apps open faster. */
    private const val LOW_RAM_DEVICE_BYTES = 3_500L * 1024 * 1024

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _enabled.value = if (prefs.contains(KEY_ENABLED)) {
            prefs.getBoolean(KEY_ENABLED, true) // the user's own choice always wins
        } else {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            mem.totalMem in 1..LOW_RAM_DEVICE_BYTES
        }
    }

    fun setEnabled(context: Context, value: Boolean) {
        _enabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    /** True when the head unit shows early memory pressure (Android low-memory flag or < 15 % free). */
    fun isUnderPressure(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return mem.lowMemory || (mem.totalMem > 0 && mem.availMem < mem.totalMem * LOW_FREE_RAM_FRACTION)
    }

    /** Runs one optimization pass if enabled and not done recently. Call off the main thread. */
    fun trimIfNeeded(context: Context, force: Boolean = false): Int {
        if (!_enabled.value) return 0
        val now = System.currentTimeMillis()
        val last = _lastRun.value
        if (!force && last != null && now - last.timeMs < MIN_INTERVAL_MS) return 0

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val protected = protectedPackages(context)
        val recentlyUsed = recentlyUsedPackages(context, now)

        var closed = 0
        candidatePackages(context).forEach { pkg ->
            if (pkg in protected || pkg in recentlyUsed) return@forEach
            if (runCatching { am.killBackgroundProcesses(pkg) }.isSuccess) closed++
        }
        _lastRun.value = LastRun(now, closed)
        return closed
    }

    /** Launchable, user-installed apps (system / head-unit apps are never candidates). */
    private fun candidatePackages(context: Context): List<String> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching { pm.queryIntentActivities(launcherIntent, 0) }.getOrDefault(emptyList())
            .mapNotNull { it.activityInfo?.applicationInfo }
            .filter { info ->
                (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0 &&
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            }
            .map { it.packageName }
            .distinct()
    }

    private fun protectedPackages(context: Context): Set<String> = buildSet {
        add(context.packageName)
        MediaSessionBridge.nowPlaying.value.packageName?.let { add(it) }
        NavigationBridge.state.value.packageName?.let { add(it) }
        CallBridge.state.value.packageName?.let { add(it) }
        ForegroundAppTracker.currentForegroundPackage(context)?.let { add(it) }
        // Current keyboard
        Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')?.let { add(it) }
    }

    /** Apps used in the last 30 min (needs Usage access; without it, only the protections above apply). */
    private fun recentlyUsedPackages(context: Context, now: Long): Set<String> {
        if (!ForegroundAppTracker.hasUsageAccess(context)) return emptySet()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptySet()
        return runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 24 * 60 * 60_000L, now)
                .filter { now - it.lastTimeUsed < RECENT_USE_MS }
                .map { it.packageName }
                .toSet()
        }.getOrDefault(emptySet())
    }
}
