package id.bangsadigital.riosense.model

const val LAUNCHER_PAGE_WIDGETS = 0
const val LAUNCHER_PAGE_HOME = 1
const val LAUNCHER_PAGE_APPS = 2

/**
 * Display behavior for the Obsidian macOS-style quick-access Dock.
 */
enum class DockDisplayMode {
    ALWAYS_VISIBLE,
    AUTO_HIDE_SWIPE
}

/**
 * Anchored screen edge when [DockDisplayMode.ALWAYS_VISIBLE] is active.
 */
enum class DockPosition {
    BOTTOM,
    TOP,
    LEFT,
    RIGHT
}

/**
 * User-configurable App Drawer grid icon sizing for comfortable touch targets while driving.
 */
enum class AppIconSize(
    val iconDp: Int,
    val cellWidthDp: Int,
    val cellHeightDp: Int,
    val labelSp: Float
) {
    SMALL(iconDp = 40, cellWidthDp = 86, cellHeightDp = 80, labelSp = 10f),
    MEDIUM(iconDp = 52, cellWidthDp = 104, cellHeightDp = 96, labelSp = 11f),
    LARGE(iconDp = 64, cellWidthDp = 124, cellHeightDp = 114, labelSp = 12f)
}

/**
 * Procedural monochrome and soft-tinted luxury background presets for the App Drawer.
 */
enum class AppDrawerBackground {
    OBSIDIAN_PURE,
    CARBON_WEAVE,
    BRUSHED_TITANIUM,
    TOPO_CONTOUR,
    MONOLITH_GRID,
    CHAMPAGNE_GOLD,
    ESPRESSO_BRONZE,
    VELVET_MAROON,
    MIDNIGHT_SAPPHIRE,
    EMERALD_NOIR
}

/**
 * Scope for applying a selected background preset from the bottom picker (Widgets, Apps, or Both).
 */
enum class BackgroundTarget {
    WIDGETS,
    APPS,
    BOTH
}

/**
 * Persistent settings for RioSense Launcher Mode and the Global Obsidian Dock.
 */
data class LauncherSettings(
    val dockEnabled: Boolean = true,
    val dockDisplayMode: DockDisplayMode = DockDisplayMode.ALWAYS_VISIBLE,
    val dockPosition: DockPosition = DockPosition.BOTTOM,
    val pinnedPackages: List<String> = emptyList(),
    val appIconSize: AppIconSize = AppIconSize.MEDIUM,
    val widgetsBackground: AppDrawerBackground = AppDrawerBackground.OBSIDIAN_PURE,
    val appDrawerBackground: AppDrawerBackground = AppDrawerBackground.OBSIDIAN_PURE
) {
    companion object {
        const val MAX_PINNED_APPS = 16
    }
}

/**
 * Lightweight descriptor of a launchable application installed on the Android Head Unit.
 */
data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean = false
)

/**
 * Persistent App Drawer grid entry: either a single installed app or a named folder group.
 */
sealed class AppDrawerSlot {
    abstract val id: String

    data class SingleApp(val packageName: String) : AppDrawerSlot() {
        override val id: String get() = "app:$packageName"
    }

    data class Folder(
        override val id: String,
        val name: String,
        val packages: List<String>
    ) : AppDrawerSlot()
}

/**
 * UI-resolved App Drawer grid item paired with live [InstalledAppInfo] metadata.
 */
sealed class ResolvedAppDrawerItem {
    abstract val id: String

    data class SingleApp(val app: InstalledAppInfo) : ResolvedAppDrawerItem() {
        override val id: String get() = "app:${app.packageName}"
    }

    data class Folder(
        override val id: String,
        val name: String,
        val apps: List<InstalledAppInfo>
    ) : ResolvedAppDrawerItem()
}

/**
 * Keeps each page's existing items on that page (never pulling items backward across pages),
 * spills trailing items forward whenever a page exceeds [maxPerPage], and drops empty pages.
 */
fun overflowAndCompactAppDrawerPages(
    pages: List<List<AppDrawerSlot>>,
    maxPerPage: Int
): List<List<AppDrawerSlot>> {
    val limit = maxPerPage.coerceAtLeast(1)
    val working = pages.map { it.toMutableList() }.toMutableList()
    var i = 0
    while (i < working.size) {
        if (working[i].size > limit) {
            val overflow = working[i].subList(limit, working[i].size).toList()
            working[i] = working[i].subList(0, limit).toMutableList()
            if (i + 1 < working.size) {
                working[i + 1].addAll(0, overflow)
            } else {
                working.add(overflow.toMutableList())
            }
        }
        i++
    }
    return working.filter { it.isNotEmpty() }
}

/**
 * Reconciles persisted per-page App Drawer slots with currently installed applications:
 * preserves each page's layout without pulling across pages, prunes uninstalled apps,
 * auto-dissolves 1-item folders into single apps, and appends newly installed apps at the end.
 */
fun reconcileAppDrawerPages(
    savedPages: List<List<AppDrawerSlot>>,
    installedApps: List<InstalledAppInfo>,
    maxPerPage: Int,
    defaultFolderName: String = "Folder"
): List<List<AppDrawerSlot>> {
    if (installedApps.isEmpty()) return emptyList()
    val limit = maxPerPage.coerceAtLeast(1)
    val installedSet = installedApps.mapTo(HashSet(installedApps.size)) { it.packageName }
    val seen = HashSet<String>(installedApps.size)
    val cleanedPages = ArrayList<MutableList<AppDrawerSlot>>(savedPages.size.coerceAtLeast(1))

    for (page in savedPages) {
        val cleaned = mutableListOf<AppDrawerSlot>()
        for (slot in page) {
            when (slot) {
                is AppDrawerSlot.SingleApp -> {
                    if (slot.packageName in installedSet && seen.add(slot.packageName)) {
                        cleaned.add(slot)
                    }
                }
                is AppDrawerSlot.Folder -> {
                    val validPkgs = slot.packages.filter { pkg ->
                        pkg in installedSet && seen.add(pkg)
                    }
                    when {
                        validPkgs.size >= 2 -> {
                            cleaned.add(
                                slot.copy(
                                    name = slot.name.ifBlank { defaultFolderName },
                                    packages = validPkgs
                                )
                            )
                        }
                        validPkgs.size == 1 -> {
                            cleaned.add(AppDrawerSlot.SingleApp(validPkgs.first()))
                        }
                    }
                }
            }
        }
        if (cleaned.isNotEmpty()) {
            cleanedPages.add(cleaned)
        }
    }

    val compacted = overflowAndCompactAppDrawerPages(cleanedPages, limit)
        .map { it.toMutableList() }
        .toMutableList()

    for (app in installedApps) {
        if (seen.add(app.packageName)) {
            val slot = AppDrawerSlot.SingleApp(app.packageName)
            if (compacted.isEmpty() || compacted.last().size >= limit) {
                compacted.add(mutableListOf(slot))
            } else {
                compacted.last().add(slot)
            }
        }
    }
    return compacted
}

/**
 * Resolves persisted per-page [AppDrawerSlot] entries against live [InstalledAppInfo] metadata.
 */
fun resolveAppDrawerPages(
    savedPages: List<List<AppDrawerSlot>>,
    installedApps: List<InstalledAppInfo>,
    maxPerPage: Int,
    defaultFolderName: String = "Folder"
): List<List<ResolvedAppDrawerItem>> {
    if (installedApps.isEmpty()) return emptyList()
    val installedMap = installedApps.associateBy { it.packageName }
    val reconciled = reconcileAppDrawerPages(savedPages, installedApps, maxPerPage, defaultFolderName)
    return reconciled.mapNotNull { page ->
        val resolvedPage = page.mapNotNull { slot ->
            when (slot) {
                is AppDrawerSlot.SingleApp -> {
                    installedMap[slot.packageName]?.let { ResolvedAppDrawerItem.SingleApp(it) }
                }
                is AppDrawerSlot.Folder -> {
                    val apps = slot.packages.mapNotNull { installedMap[it] }
                    when {
                        apps.size >= 2 -> ResolvedAppDrawerItem.Folder(slot.id, slot.name, apps)
                        apps.size == 1 -> ResolvedAppDrawerItem.SingleApp(apps.first())
                        else -> null
                    }
                }
            }
        }
        resolvedPage.takeIf { it.isNotEmpty() }
    }
}
