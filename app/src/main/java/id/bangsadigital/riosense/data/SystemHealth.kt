package id.bangsadigital.riosense.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Debug
import android.os.Environment
import android.os.StatFs
import android.provider.Settings

/** Snapshot of head-unit health shown in Settings -> Diagnostics and used for the low-storage notice. */
data class SystemHealthSnapshot(
    /** RAM used by RioSense itself (PSS), MB. */
    val rioSenseRamMb: Int,
    /** RAM currently available on the head unit, MB. */
    val availableRamMb: Int,
    val totalRamMb: Int,
    val lowRam: Boolean,
    val freeStorageBytes: Long,
    val totalStorageBytes: Long
) {
    val freeStoragePercent: Int
        get() = if (totalStorageBytes > 0) ((freeStorageBytes * 100) / totalStorageBytes).toInt() else 100
    val isStorageLow: Boolean
        get() = freeStoragePercent < SystemHealth.STORAGE_LOW_PERCENT
}

object SystemHealth {
    /** Below this much free internal storage the head unit typically starts to slow down. */
    const val STORAGE_LOW_PERCENT = 10
    /** The low-storage notice re-arms only after storage recovers above this level. */
    const val STORAGE_RECOVERED_PERCENT = 15

    fun snapshot(context: Context): SystemHealthSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val ownPssKb = runCatching { Debug.getPss() }.getOrDefault(0L)
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        return SystemHealthSnapshot(
            rioSenseRamMb = (ownPssKb / 1024).toInt(),
            availableRamMb = (mem.availMem / (1024 * 1024)).toInt(),
            totalRamMb = (mem.totalMem / (1024 * 1024)).toInt(),
            lowRam = mem.lowMemory,
            freeStorageBytes = stat?.availableBytes ?: 0L,
            totalStorageBytes = stat?.totalBytes ?: 0L
        )
    }

    fun openStorageSettings(context: Context) {
        val candidates = listOf(
            Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
    }

    fun formatBytes(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) String.format("%.1f GB", gb) else "${bytes / (1024 * 1024)} MB"
    }
}
