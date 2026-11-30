package id.bangsadigital.riosense.launcher

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live turn-by-turn guidance read from the navigation app's ongoing notification
 * (same Notification Access that powers the music controls; no extra permission).
 *
 * Google Maps typically posts: title = distance to the next maneuver ("300 m"),
 * text = maneuver / street ("Belok kanan ke Jl. Sudirman"), subText = ETA summary,
 * large icon = the maneuver arrow.
 */
data class NavigationState(
    val active: Boolean = false,
    val packageName: String? = null,
    val distance: String = "",
    val instruction: String = "",
    val eta: String = "",
    val maneuverIcon: Bitmap? = null
)

object NavigationBridge {

    /** Navigation apps whose ongoing guidance notification we understand. */
    private val NAV_PACKAGES = setOf(
        "com.google.android.apps.maps",
        "com.waze"
    )

    private val _state = MutableStateFlow(NavigationState())
    val state: StateFlow<NavigationState> = _state.asStateFlow()

    private var activeKey: String? = null

    internal fun onPosted(context: Context, sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName !in NAV_PACKAGES) return
        val n = sbn.notification ?: return
        // Guidance is an ongoing notification; ignore one-off Maps notifications (reviews, traffic, ...)
        val ongoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!ongoing || n.category == Notification.CATEGORY_MESSAGE) return

        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        val sub = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        // Some versions put the instruction in the title and the distance in the text; keep the short one as distance
        val titleLooksLikeDistance = DISTANCE_REGEX.containsMatchIn(title) && title.length <= 14
        val distance = if (titleLooksLikeDistance) title else text.takeIf { DISTANCE_REGEX.containsMatchIn(it) && it.length <= 14 }.orEmpty()
        val instruction = when {
            titleLooksLikeDistance -> text
            distance.isNotEmpty() -> title
            else -> listOf(title, text).filter { it.isNotBlank() }.joinToString(" · ")
        }

        activeKey = sbn.key
        _state.value = NavigationState(
            active = true,
            packageName = sbn.packageName,
            distance = distance,
            instruction = instruction,
            eta = sub,
            maneuverIcon = loadLargeIcon(context, n)
        )
    }

    internal fun onRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.key != activeKey) return
        activeKey = null
        _state.value = NavigationState()
    }

    internal fun clear() {
        activeKey = null
        _state.value = NavigationState()
    }

    fun openNavigationApp(context: Context) {
        val pkg = _state.value.packageName ?: return
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return
        runCatching { context.startActivity(intent) }
    }

    private fun loadLargeIcon(context: Context, n: Notification): Bitmap? = runCatching {
        val icon: Icon? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) n.getLargeIcon() else null
        val drawable: Drawable? = icon?.loadDrawable(context)
        when {
            drawable is BitmapDrawable -> drawable.bitmap
            drawable != null -> {
                val size = 96
                Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bmp ->
                    val c = Canvas(bmp)
                    drawable.setBounds(0, 0, size, size)
                    drawable.draw(c)
                }
            }
            else -> {
                @Suppress("DEPRECATION")
                n.largeIcon
            }
        }
    }.getOrNull()

    private val DISTANCE_REGEX = Regex("""\d+([.,]\d+)?\s?(m|km|ft|mi|yd)\b""", RegexOption.IGNORE_CASE)
}
