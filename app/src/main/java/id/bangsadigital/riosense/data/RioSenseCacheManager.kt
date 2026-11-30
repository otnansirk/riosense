package id.bangsadigital.riosense.data

import android.content.ComponentCallbacks2
import android.content.Context
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Automatic, zero-maintenance disk and memory cache manager tailored for Android Head Units.
 * Prevents silent eMMC/storage bloat and RAM pressure over long-term daily driving without
 * ever requiring the user to manually clear app cache.
 */
object RioSenseCacheManager {

    private const val PREFS_NAME = "riosense_cache_meta"
    private const val KEY_LAST_SWEEP_MS = "last_sweep_ms"

    private const val MAX_MAP_TILE_CACHE_BYTES = 24L * 1024L * 1024L
    private const val TARGET_MAP_TILE_CACHE_BYTES = 18L * 1024L * 1024L
    private const val MAX_MAP_TILE_AGE_MS = 14L * 24L * 60L * 60L * 1000L
    private const val STRAY_CACHE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L
    private const val ORPHAN_TMP_AGE_MS = 10L * 60L * 1000L
    private const val SWEEP_INTERVAL_MS = 12L * 60L * 60L * 1000L

    private val TILE_CACHE_DIRS = listOf("map_tiles_v2", "map_tiles_sat_v1")

    suspend fun runScheduledAutoCleanup(context: Context, force: Boolean = false) =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val metaPrefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                val lastSweepMs = metaPrefs.getLong(KEY_LAST_SWEEP_MS, 0L)
                if (!force && now - lastSweepMs in 0L until SWEEP_INTERVAL_MS) {
                    return@runCatching
                }

                val rootCache = appCtx.cacheDir

                // 1. Delete orphaned .tmp files left over from interrupted downloads or model extraction
                for (dirName in TILE_CACHE_DIRS) {
                    pruneOrphanTmpFiles(File(rootCache, dirName), now)
                }
                pruneOrphanTmpFiles(File(appCtx.filesDir, "nlu"), now)

                // 2. Collect all map tile PNGs; drop corrupt or expired (>14d) entries first
                val survivingTiles = mutableListOf<File>()
                var totalTileBytes = 0L

                for (dirName in TILE_CACHE_DIRS) {
                    val dir = File(rootCache, dirName)
                    if (!dir.isDirectory) continue
                    val files = dir.listFiles() ?: continue
                    for (file in files) {
                        if (!file.isFile) continue
                        if (!file.name.endsWith(".png", ignoreCase = true)) continue
                        val len = file.length()
                        val ageMs = now - file.lastModified()
                        if (len <= 100L || ageMs > MAX_MAP_TILE_AGE_MS) {
                            file.delete()
                        } else {
                            survivingTiles.add(file)
                            totalTileBytes += len
                        }
                    }
                }

                // 3. Enforce strict 24 MB hard cap via LRU (oldest lastModified deleted first down to 18 MB)
                if (totalTileBytes > MAX_MAP_TILE_CACHE_BYTES) {
                    survivingTiles.sortBy { it.lastModified() }
                    for (file in survivingTiles) {
                        if (totalTileBytes <= TARGET_MAP_TILE_CACHE_BYTES) break
                        val len = file.length()
                        if (file.delete()) {
                            totalTileBytes = (totalTileBytes - len).coerceAtLeast(0L)
                        }
                    }
                }

                // 4. Prune stray non-tile temporary files directly in cacheDir older than 7 days
                val topEntries = rootCache.listFiles()
                if (topEntries != null) {
                    for (entry in topEntries) {
                        if (entry.isFile && (now - entry.lastModified()) > STRAY_CACHE_MAX_AGE_MS) {
                            entry.delete()
                        }
                    }
                }

                metaPrefs.edit().putLong(KEY_LAST_SWEEP_MS, now).apply()
            }
        }

    private fun pruneOrphanTmpFiles(dir: File, nowMs: Long) {
        if (!dir.isDirectory) return
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (file.isFile &&
                file.name.endsWith(".tmp", ignoreCase = true) &&
                (nowMs - file.lastModified()) > ORPHAN_TMP_AGE_MS
            ) {
                file.delete()
            }
        }
    }

    fun trimInMemoryCaches(level: Int) {
        // Only on REAL memory pressure. Clearing on UI_HIDDEN (every time the user opens Maps) freed ~2-3 MB
        // but made the app list reload every icon on return, which stuttered the Dock -> All Apps transition.
        @Suppress("DEPRECATION")
        val shouldClearIcons = level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (shouldClearIcons) {
            InstalledAppsRepository.clearIconCache()
        }
    }
}
