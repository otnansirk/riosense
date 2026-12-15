package id.bangsadigital.riosense.launcher

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import id.bangsadigital.riosense.model.InstalledAppInfo
import id.bangsadigital.riosense.model.LauncherSettings

/**
 * Fast, memory-bounded PackageManager repository and icon cache for the App Drawer and Global Dock.
 */
object InstalledAppsRepository {

    private val iconCache = object : LruCache<String, Bitmap>(64) {}

    private val priorityAutomotivePackages = listOf(
        "com.google.android.apps.maps",
        "com.waze",
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.google.android.youtube",
        "com.android.chrome"
    )

    private val automotiveKeywords = listOf(
        "radio", "dsp", "eq", "equalizer", "music", "aux", "dvr", "car",
        "zlink", "carlink", "bt", "bluetooth", "phone", "settings"
    )

    fun clearIconCache() {
        synchronized(iconCache) {
            iconCache.evictAll()
        }
    }

    fun loadInstalledApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = runCatching {
            pm.queryIntentActivities(intent, 0)
        }.getOrDefault(emptyList())

        // Head Units often bundle EQ, DSP, Radio, BT, and Car Settings as separate launcher activities inside one package.
        val countsByPkg = resolved
            .mapNotNull { it.activityInfo?.packageName }
            .groupingBy { it }
            .eachCount()

        val byKey = LinkedHashMap<String, InstalledAppInfo>()
        for (info in resolved) {
            val actInfo = info.activityInfo ?: continue
            val pkg = actInfo.packageName ?: continue
            val actName = actInfo.name ?: continue
            if (pkg == selfPkg) continue

            val key = if ((countsByPkg[pkg] ?: 1) > 1) "$pkg/$actName" else pkg
            if (byKey.containsKey(key)) continue

            val label = runCatching {
                info.loadLabel(pm).toString().trim()
            }.getOrDefault("").ifEmpty {
                actName.substringAfterLast('.')
            }

            val isSys = (actInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            byKey[key] = InstalledAppInfo(
                packageName = key,
                label = label,
                isSystemApp = isSys
            )
        }

        return byKey.values.sortedWith(
            compareBy<InstalledAppInfo> { it.label.lowercase() }.thenBy { it.packageName }
        )
    }

    fun loadDefaultPinnedPackages(context: Context): List<String> {
        val installed = loadInstalledApps(context)
        if (installed.isEmpty()) return emptyList()

        val installedByPkg = installed.associateBy { it.packageName }
        val result = LinkedHashSet<String>()

        for (pkg in priorityAutomotivePackages) {
            if (installedByPkg.containsKey(pkg)) {
                result.add(pkg)
                if (result.size >= 5) return result.toList()
            }
        }

        for (app in installed) {
            val lowerPkg = app.packageName.lowercase()
            val lowerLabel = app.label.lowercase()
            if (automotiveKeywords.any { kw -> lowerPkg.contains(kw) || lowerLabel.contains(kw) }) {
                result.add(app.packageName)
                if (result.size >= 5) return result.toList()
            }
        }

        for (app in installed) {
            result.add(app.packageName)
            if (result.size >= 5) break
        }
        return result.take(LauncherSettings.MAX_PINNED_APPS)
    }

    /** Cache lookup only (never decodes or renders) — safe on the main thread. */
    fun peekAppIconBitmap(context: Context, packageName: String, sizePx: Int = 128): Bitmap? {
        IconStyler.init(context)
        val cacheKey = "${packageName}_${sizePx}_${IconStyler.cacheTag()}"
        return synchronized(iconCache) { iconCache.get(cacheKey)?.takeIf { !it.isRecycled } }
    }

    fun getAppIconBitmap(context: Context, packageName: String, sizePx: Int = 128): Bitmap? {
        IconStyler.init(context)
        val style = IconStyler.style.value
        val cacheKey = "${packageName}_${sizePx}_${IconStyler.cacheTag()}"
        synchronized(iconCache) {
            iconCache.get(cacheKey)?.let { if (!it.isRecycled) return it }
        }
        val bmp = runCatching {
            val pm = context.packageManager
            val drawable = if (packageName.contains('/')) {
                val sepIdx = packageName.indexOf('/')
                val pkg = packageName.substring(0, sepIdx)
                val cls = packageName.substring(sepIdx + 1)
                runCatching { pm.getActivityIcon(ComponentName(pkg, cls)) }.getOrNull()
                    ?: pm.getApplicationIcon(pkg)
            } else {
                pm.getLaunchIntentForPackage(packageName)?.component?.let { comp ->
                    runCatching { pm.getActivityIcon(comp) }.getOrNull()
                } ?: pm.getApplicationIcon(packageName)
            }
            IconStyler.renderApp(context, packageName, drawable, sizePx, style)
        }.getOrNull() ?: return null

        synchronized(iconCache) {
            iconCache.put(cacheKey, bmp)
        }
        return bmp
    }

    fun isAppInstalled(context: Context, appKey: String): Boolean = runCatching {
        val pm = context.packageManager
        if (appKey.contains('/')) {
            val sepIdx = appKey.indexOf('/')
            val pkg = appKey.substring(0, sepIdx)
            val cls = appKey.substring(sepIdx + 1)
            pm.getActivityInfo(ComponentName(pkg, cls), 0)
            true
        } else {
            pm.getLaunchIntentForPackage(appKey) != null
        }
    }.getOrDefault(false)

    fun launchApp(context: Context, packageName: String): Boolean {
        ExternalProjectionGuard.onAppLaunched(packageName)
        return runCatching {
            val pm = context.packageManager
            if (packageName.contains('/')) {
                val sepIdx = packageName.indexOf('/')
                val pkg = packageName.substring(0, sepIdx)
                val cls = packageName.substring(sepIdx + 1)
                val comp = ComponentName(pkg, cls)
                val mainIntent = Intent.makeMainActivity(comp).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                val launchedMain = runCatching {
                    context.startActivity(mainIntent)
                    true
                }.getOrDefault(false)
                if (launchedMain) return true

                val directIntent = Intent().apply {
                    component = comp
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launchedDirect = runCatching {
                    context.startActivity(directIntent)
                    true
                }.getOrDefault(false)
                if (launchedDirect) return true

                val fallbackIntent = pm.getLaunchIntentForPackage(pkg) ?: return false
                fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallbackIntent)
                return true
            }

            val launchIntent = pm.getLaunchIntentForPackage(packageName)
                ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun isRioSenseDefaultLauncher(context: Context): Boolean {
        // Android 10+: ROLE_HOME is the source of truth for the user's chosen default launcher.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleHeld = runCatching {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    roleManager.isRoleHeld(RoleManager.ROLE_HOME)
                } else {
                    null
                }
            }.getOrNull()
            if (roleHeld != null) return roleHeld
        }

        // Fallback: resolve HOME. Needs the HOME <queries> entry in the manifest, otherwise
        // other launchers are invisible on Android 11+ and RioSense is wrongly reported as default.
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        // With no default chosen, the system returns its chooser (package "android"), not us.
        val resolved = runCatching {
            context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull()?.activityInfo?.packageName
        return resolved == context.packageName
    }

    fun openHomeLauncherSettings(context: Context) {
        val candidates = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return
        }
    }

    fun openHeadUnitSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun canUninstallApp(context: Context, appKey: String): Boolean {
        val pkg = appKey.substringBefore('/')
        if (pkg == context.packageName) return false
        return runCatching {
            val ai = context.packageManager.getApplicationInfo(pkg, 0)
            (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0 ||
                (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }.getOrDefault(false)
    }

    fun openAppInfo(context: Context, appKey: String): Boolean {
        val pkg = appKey.substringBefore('/')
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", pkg, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun uninstallApp(context: Context, appKey: String): Boolean {
        val pkg = appKey.substringBefore('/')
        val intent = Intent(
            Intent.ACTION_DELETE,
            Uri.fromParts("package", pkg, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
