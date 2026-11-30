package id.bangsadigital.riosense.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class IconPackInfo(val packageName: String, val label: String)

/**
 * Third-party icon pack support (the Nova / ADW / Apex "appfilter.xml" standard used by thousands of packs).
 *
 * Lightweight by design:
 * - Nothing is bundled in RioSense; packs are separate apps the user installs.
 * - The pack's mapping is parsed only while the Icon Pack style is active, on a background thread,
 *   and released as soon as another style is chosen.
 * - Rendered icons go through the normal (bounded, pressure-trimmed) icon cache.
 */
object IconPackManager {

    /** Intent actions icon packs register so launchers can discover them. */
    private val PACK_ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME",
        "com.anddoes.launcher.THEME",
        "com.gau.go.launcherex.theme"
    )

    private class LoadedPack(
        val packageName: String,
        val resources: Resources,
        /** "pkg/fully.qualified.Activity" -> drawable name */
        val byComponent: Map<String, String>,
        /** "pkg" -> drawable name (first entry for that package) */
        val byPackage: Map<String, String>,
        /** Background plate for apps the pack doesn't cover (optional). */
        val iconBack: String?,
        val scale: Float
    )

    @Volatile
    private var loaded: LoadedPack? = null

    fun installedPacks(context: Context): List<IconPackInfo> {
        val pm = context.packageManager
        return PACK_ACTIONS.flatMap { action ->
            runCatching { pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
        }
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .map { IconPackInfo(it.packageName, pm.getApplicationLabel(it).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    /** Frees the parsed mapping (called when the user leaves the Icon Pack style). */
    fun release() {
        loaded = null
    }

    /**
     * Icon for [appKey] ("pkg" or "pkg/cls") from [packPackage], or null when the pack doesn't cover it.
     * Must be called off the main thread (first call parses the pack).
     */
    fun drawableFor(context: Context, packPackage: String, appKey: String): Drawable? {
        val pack = ensureLoaded(context, packPackage) ?: return null
        val component = resolveComponent(context, appKey)
        val name = component?.let { pack.byComponent["${it.packageName}/${it.className}"] }
            ?: pack.byPackage[appKey.substringBefore('/')]
            ?: return null
        return loadDrawable(pack, name)
    }

    /** The pack's generic background plate + scale for apps it doesn't cover (null when the pack has none). */
    fun fallbackPlate(context: Context, packPackage: String): Pair<Drawable, Float>? {
        val pack = ensureLoaded(context, packPackage) ?: return null
        val back = pack.iconBack?.let { loadDrawable(pack, it) } ?: return null
        return back to pack.scale
    }

    private fun loadDrawable(pack: LoadedPack, name: String): Drawable? = runCatching {
        val id = pack.resources.getIdentifier(name, "drawable", pack.packageName)
        if (id == 0) null else pack.resources.getDrawable(id, null)
    }.getOrNull()

    private fun resolveComponent(context: Context, appKey: String): ComponentName? {
        if (appKey.contains('/')) {
            val pkg = appKey.substringBefore('/')
            val cls = appKey.substringAfter('/')
            return ComponentName(pkg, if (cls.startsWith(".")) pkg + cls else cls)
        }
        return runCatching { context.packageManager.getLaunchIntentForPackage(appKey)?.component }.getOrNull()
    }

    @Synchronized
    private fun ensureLoaded(context: Context, packPackage: String): LoadedPack? {
        loaded?.let { if (it.packageName == packPackage) return it }
        val res = runCatching { context.packageManager.getResourcesForApplication(packPackage) }.getOrNull() ?: return null
        val parser = openAppFilter(res, packPackage) ?: return null

        val byComponent = HashMap<String, String>(512)
        val byPackage = HashMap<String, String>(512)
        var iconBack: String? = null
        var scale = 1f
        runCatching {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "item" -> {
                            val comp = parser.getAttributeValue(null, "component")
                            val drawable = parser.getAttributeValue(null, "drawable")
                            if (comp != null && drawable != null) {
                                // ComponentInfo{pkg/cls}
                                val inner = comp.substringAfter('{', "").substringBefore('}')
                                if (inner.contains('/')) {
                                    val pkg = inner.substringBefore('/')
                                    val rawCls = inner.substringAfter('/')
                                    val cls = if (rawCls.startsWith(".")) pkg + rawCls else rawCls
                                    byComponent["$pkg/$cls"] = drawable
                                    byPackage.putIfAbsent(pkg, drawable)
                                }
                            }
                        }
                        "iconback" -> if (iconBack == null) {
                            iconBack = parser.getAttributeValue(null, "img1") ?: parser.getAttributeValue(null, "img")
                        }
                        "scale" -> parser.getAttributeValue(null, "factor")?.toFloatOrNull()?.let { scale = it.coerceIn(0.4f, 1f) }
                    }
                }
                event = parser.next()
            }
        }
        if (byComponent.isEmpty()) return null
        return LoadedPack(packPackage, res, byComponent, byPackage, iconBack, scale).also { loaded = it }
    }

    private fun openAppFilter(res: Resources, packPackage: String): XmlPullParser? {
        val xmlId = res.getIdentifier("appfilter", "xml", packPackage)
        if (xmlId != 0) return runCatching { res.getXml(xmlId) }.getOrNull()
        return runCatching {
            val stream = res.assets.open("appfilter.xml")
            XmlPullParserFactory.newInstance().newPullParser().apply { setInput(stream, "UTF-8") }
        }.getOrNull()
    }
}
