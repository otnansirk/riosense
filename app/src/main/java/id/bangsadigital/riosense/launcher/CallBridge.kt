package id.bangsadigital.riosense.launcher

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CallPhase { NONE, INCOMING, ONGOING }

/**
 * Live phone call (Bluetooth hands-free on the head unit, or a phone dialer) read from the call app's
 * notification — the only approach that works across head-unit brands, using the same Notification
 * Access as music & navigation. Answer / decline / hang up fire the notification's own actions.
 */
data class CallState(
    val phase: CallPhase = CallPhase.NONE,
    val packageName: String? = null,
    val callerName: String = "",
    val detail: String = "",
    val avatar: Bitmap? = null,
    /** Epoch ms the call was connected (for the running timer), 0 if unknown. */
    val connectedAtMs: Long = 0L
)

object CallBridge {

    /** Known head-unit Bluetooth phone apps that may not tag their notification as CATEGORY_CALL. */
    private val KNOWN_CALL_PACKAGES = setOf(
        "com.syu.bt", "com.ts.bt", "com.fyt.bt", "com.android.bluetooth", "com.microntek.bluetooth",
        "com.android.car.dialer", "com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer"
    )

    private val ANSWER_WORDS = listOf("answer", "accept", "jawab", "terima", "angkat")
    private val DECLINE_WORDS = listOf("decline", "reject", "tolak", "abaikan", "dismiss")
    private val HANGUP_WORDS = listOf("hang up", "hangup", "end", "akhiri", "tutup", "putus")

    private val _state = MutableStateFlow(CallState())
    val state: StateFlow<CallState> = _state.asStateFlow()

    private var activeKey: String? = null
    private var answerIntent: PendingIntent? = null
    private var declineIntent: PendingIntent? = null
    private var hangUpIntent: PendingIntent? = null

    internal fun onPosted(context: Context, sbn: StatusBarNotification?) {
        if (sbn == null) return
        val n = sbn.notification ?: return
        val isCallCategory = n.category == Notification.CATEGORY_CALL
        if (!isCallCategory && sbn.packageName !in KNOWN_CALL_PACKAGES) return
        val ongoingFlag = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!isCallCategory && !ongoingFlag) return // e.g. a "missed call" notification from a known package

        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        // Android 12+ CallStyle carries explicit intents and the call type
        val callType = extras.getInt("android.callType", 0) // 1 incoming, 2 ongoing, 3 screening
        var answer: PendingIntent? = parcelableIntent(extras, "android.answerIntent")
        var decline: PendingIntent? = parcelableIntent(extras, "android.declineIntent")
        var hangUp: PendingIntent? = parcelableIntent(extras, "android.hangUpIntent")

        // Otherwise match the notification's action buttons by their label
        n.actions?.forEach { action ->
            val label = action.title?.toString()?.lowercase().orEmpty()
            when {
                answer == null && ANSWER_WORDS.any { label.contains(it) } -> answer = action.actionIntent
                decline == null && DECLINE_WORDS.any { label.contains(it) } -> decline = action.actionIntent
                hangUp == null && HANGUP_WORDS.any { label.contains(it) } -> hangUp = action.actionIntent
            }
        }

        val phase = when {
            callType == 1 || callType == 3 -> CallPhase.INCOMING
            callType == 2 -> CallPhase.ONGOING
            answer != null -> CallPhase.INCOMING
            else -> CallPhase.ONGOING
        }

        val prev = _state.value
        val showsChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val connectedAt = when {
            phase != CallPhase.ONGOING -> 0L
            showsChronometer && n.`when` > 0L -> n.`when`
            prev.phase == CallPhase.ONGOING && prev.connectedAtMs > 0L && activeKey == sbn.key -> prev.connectedAtMs
            else -> System.currentTimeMillis()
        }

        activeKey = sbn.key
        answerIntent = answer
        declineIntent = decline
        hangUpIntent = hangUp ?: decline
        _state.value = CallState(
            phase = phase,
            packageName = sbn.packageName,
            callerName = title.ifBlank { text },
            detail = if (title.isBlank()) "" else text,
            avatar = loadLargeIcon(context, n),
            connectedAtMs = connectedAt
        )
    }

    internal fun onRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.key != activeKey) return
        clear()
    }

    internal fun clear() {
        activeKey = null
        answerIntent = null
        declineIntent = null
        hangUpIntent = null
        _state.value = CallState()
    }

    val canAnswer: Boolean get() = answerIntent != null
    val canDecline: Boolean get() = declineIntent != null
    val canHangUp: Boolean get() = hangUpIntent != null

    fun answer() = fire(answerIntent)
    fun decline() = fire(declineIntent)
    fun hangUp() = fire(hangUpIntent)

    fun openCallApp(context: Context) {
        val pkg = _state.value.packageName ?: return
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return
        runCatching { context.startActivity(intent) }
    }

    private fun fire(intent: PendingIntent?) {
        runCatching { intent?.send() }
    }

    @Suppress("DEPRECATION")
    private fun parcelableIntent(extras: android.os.Bundle, key: String): PendingIntent? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(key, PendingIntent::class.java)
        } else {
            extras.getParcelable(key) as? PendingIntent
        }
    }.getOrNull()

    private fun loadLargeIcon(context: Context, n: Notification): Bitmap? = runCatching {
        val drawable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) n.getLargeIcon()?.loadDrawable(context) else null
        when {
            drawable is BitmapDrawable -> drawable.bitmap
            drawable != null -> Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { bmp ->
                drawable.setBounds(0, 0, 96, 96)
                drawable.draw(Canvas(bmp))
            }
            else -> null
        }
    }.getOrNull()
}
