package id.bangsadigital.riosense.launcher

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import id.bangsadigital.riosense.model.AppDrawerSlot
import id.bangsadigital.riosense.model.InstalledAppInfo

/**
 * Smart Auto-Organize for the app drawer (offline, runs once on demand — no background cost).
 *
 * Rules agreed for RioSense:
 * - Only LOOSE apps are grouped; folders the user made are never touched.
 * - "Primary" apps stay loose (navigation, main music players, phone, dock-pinned, most used).
 * - A group is created only when it has MORE than [MIN_GROUP_EXCLUSIVE] apps; otherwise its apps stay loose.
 * - A new group folder takes the place of its first member, so the rest of the layout doesn't move.
 *
 * Category signal, most reliable first: curated package list -> head-unit keywords -> Android's
 * ApplicationInfo.category (Android 8+) -> system-app fallback (Utilities).
 */
object AppAutoOrganizer {

    /** Create a group only when it would hold more than this many apps (i.e. 5+). */
    private const val MIN_GROUP_EXCLUSIVE = 4

    enum class Group(val idName: String, val enName: String) {
        HEAD_UNIT("Head Unit", "Head Unit"),
        VEHICLE("Kendaraan", "Vehicle"),
        NAVIGATION("Navigasi", "Navigation"),
        MUSIC("Musik & Audio", "Music & Audio"),
        VIDEO("Video", "Video"),
        COMMUNICATION("Komunikasi", "Communication"),
        GAMES("Game", "Games"),
        UTILITIES("Utilitas", "Utilities")
    }

    // ---- Primary apps: always left loose (one tap while driving) ----
    private val PRIMARY_PACKAGES = setOf(
        "com.google.android.apps.maps", "com.waze", "com.huawei.maps.app", "com.sygic.aura", "com.here.app.maps",
        "com.spotify.music", "com.google.android.apps.youtube.music", "com.joox.music", "com.moonvideo.android.resso",
        "com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer", "com.android.car.dialer",
        "com.syu.bt", "com.ts.bt", "com.fyt.bt"
    )

    // ---- Curated popular apps ----
    private val KNOWN: Map<String, Group> = buildMap {
        listOf("com.google.android.apps.maps", "com.waze", "com.huawei.maps.app", "com.sygic.aura", "com.here.app.maps",
            "com.mapswithme.maps.pro", "app.organicmaps", "com.tomtom.gplay.navapp").forEach { put(it, Group.NAVIGATION) }
        listOf("com.spotify.music", "com.google.android.apps.youtube.music", "com.joox.music", "com.moonvideo.android.resso",
            "com.apple.android.music", "com.soundcloud.android", "deezer.android.app", "com.google.android.apps.podcasts",
            "com.audible.application", "tunein.player", "com.langit.musik", "com.noice.android").forEach { put(it, Group.MUSIC) }
        listOf("com.google.android.youtube", "com.netflix.mediaclient", "com.vidio.android", "com.disney.disneyplus",
            "com.amazon.avod.thirdpartyclient", "com.viu.phone", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
            "com.mxtech.videoplayer.ad", "org.videolan.vlc", "com.wetv.app").forEach { put(it, Group.VIDEO) }
        listOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "jp.naver.line.android", "org.thoughtcrime.securesms",
            "com.facebook.orca", "com.google.android.apps.messaging", "com.android.mms", "com.google.android.contacts",
            "com.android.contacts", "com.discord", "com.instagram.android", "com.facebook.katana", "com.twitter.android").forEach { put(it, Group.COMMUNICATION) }
        listOf("org.prowl.torque", "com.ovz.carscanner", "com.carly.app", "com.infocar.app", "com.obdautodoctor",
            "com.dashcommand", "com.android.tpms", "com.tpms").forEach { put(it, Group.VEHICLE) }
        listOf("com.android.vending", "com.android.chrome", "org.mozilla.firefox", "com.google.android.apps.nbu.files",
            "com.android.settings", "com.google.android.deskclock", "com.android.deskclock", "com.google.android.calculator",
            "com.android.calculator2", "com.google.android.calendar", "com.google.android.apps.photos",
            "com.android.gallery3d", "com.google.android.googlequicksearchbox").forEach { put(it, Group.UTILITIES) }
    }

    // ---- Head-unit vendor apps (FYT / TS / MTCD / Allwinner / Android Automotive builds) ----
    private val HU_VENDOR_PREFIXES = listOf(
        "com.syu.", "com.ts.", "com.fyt.", "com.microntek.", "com.tw.", "com.android.car.", "com.hct.", "com.ksw.",
        "com.mxtech.carsetting", "com.android.fmradio", "com.qti.fmradio", "com.yc.", "com.zjinnova.", "com.carletter.",
        "com.autochips.", "com.allwinner."
    )
    private val HU_KEYWORDS = listOf(
        "radio", "fm", "bluetooth", "bt music", "btmusic", "equalizer", "eq", "dsp", "aux", "avin", "dvr", "dashcam",
        "reverse", "backcar", "camera360", "360", "carsetting", "car setting", "factory", "canbus", "steering",
        "wheel key", "amplifier", "sound effect", "dtv", "carplay", "android auto", "zlink", "tpms", "mcu"
    )
    private val VEHICLE_KEYWORDS = listOf("obd", "elm327", "torque", "car scanner", "tpms")

    fun groupName(group: Group, isId: Boolean): String = if (isId) group.idName else group.enName

    fun categorize(context: Context, appKey: String, label: String): Group? {
        val pkg = appKey.substringBefore('/')
        KNOWN[pkg]?.let { return it }
        val lowerPkg = pkg.lowercase()
        val lowerLabel = label.lowercase()
        val info = runCatching { context.packageManager.getApplicationInfo(pkg, 0) }.getOrNull()
        val isSystem = info != null && (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0

        if (VEHICLE_KEYWORDS.any { lowerLabel.contains(it) || lowerPkg.contains(it.replace(" ", "")) }) return Group.VEHICLE
        if (HU_VENDOR_PREFIXES.any { lowerPkg.startsWith(it) }) return Group.HEAD_UNIT
        if (isSystem && HU_KEYWORDS.any { kw -> containsWord(lowerLabel, kw) || lowerPkg.contains(kw.replace(" ", "")) }) {
            return Group.HEAD_UNIT
        }

        if (info != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (info.category) {
                ApplicationInfo.CATEGORY_GAME -> return Group.GAMES
                ApplicationInfo.CATEGORY_AUDIO -> return Group.MUSIC
                ApplicationInfo.CATEGORY_VIDEO -> return Group.VIDEO
                ApplicationInfo.CATEGORY_MAPS -> return Group.NAVIGATION
                ApplicationInfo.CATEGORY_SOCIAL -> return Group.COMMUNICATION
                ApplicationInfo.CATEGORY_IMAGE, ApplicationInfo.CATEGORY_NEWS,
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return Group.UTILITIES
            }
        }
        // Remaining built-in system apps (file manager, clock, browser, ...) are utilities
        return if (isSystem) Group.UTILITIES else null
    }

    /** Short keywords like "eq" / "fm" must match a whole word, not part of another word. */
    private fun containsWord(text: String, keyword: String): Boolean =
        if (keyword.length <= 3) Regex("(^|[^a-z])${Regex.escape(keyword)}([^a-z]|$)").containsMatchIn(text)
        else text.contains(keyword)

    /** Apps kept loose: primary list + dock-pinned + the 4 most used (when Usage access is granted). */
    fun primaryApps(context: Context, pinnedPackages: List<String>): Set<String> = buildSet {
        addAll(PRIMARY_PACKAGES)
        addAll(pinnedPackages.map { it.substringBefore('/') })
        if (ForegroundAppTracker.hasUsageAccess(context)) {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            val now = System.currentTimeMillis()
            runCatching {
                usm?.queryUsageStats(UsageStatsManager.INTERVAL_BEST, now - 14L * 24 * 60 * 60_000L, now)
                    ?.filter { it.totalTimeInForeground > 0 && it.packageName != context.packageName }
                    ?.sortedByDescending { it.totalTimeInForeground }
                    ?.take(4)
                    ?.forEach { add(it.packageName) }
            }
        }
    }

    /**
     * Returns the organized pages: loose, non-primary apps that fall into a group with 5+ members become
     * one folder per group (placed where the group's first member was). Everything else stays put.
     */
    fun organize(
        context: Context,
        pages: List<List<AppDrawerSlot>>,
        installedApps: List<InstalledAppInfo>,
        pinnedPackages: List<String>,
        isId: Boolean
    ): List<List<AppDrawerSlot>> {
        val labels = installedApps.associate { it.packageName to it.label }
        val primary = primaryApps(context, pinnedPackages)

        val loose = pages.flatten().filterIsInstance<AppDrawerSlot.SingleApp>().map { it.packageName }
        val grouped = loose
            .filter { key -> key.substringBefore('/') !in primary }
            .mapNotNull { key -> categorize(context, key, labels[key].orEmpty())?.let { it to key } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size > MIN_GROUP_EXCLUSIVE }
        if (grouped.isEmpty()) return pages

        val memberToGroup = grouped.flatMap { (g, keys) -> keys.map { it to g } }.toMap()
        val placed = HashSet<Group>()
        val stamp = System.currentTimeMillis()
        return pages.map { page ->
            page.mapNotNull { slot ->
                val group = (slot as? AppDrawerSlot.SingleApp)?.let { memberToGroup[it.packageName] }
                when {
                    group == null -> slot
                    placed.add(group) -> AppDrawerSlot.Folder(
                        id = "auto_${group.name.lowercase()}_$stamp",
                        name = groupName(group, isId),
                        packages = grouped.getValue(group)
                    )
                    else -> null // already inside its group's folder
                }
            }
        }.filter { it.isNotEmpty() }
    }
}
