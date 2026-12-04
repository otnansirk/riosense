package id.bangsadigital.riosense.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import id.bangsadigital.riosense.MainActivity
import id.bangsadigital.riosense.R

/**
 * Lightweight location foreground service keeping GPS trip distance tracking active
 * while another app (e.g., WhatsApp or Google Maps) is in the foreground.
 */
class TripTrackingService : Service() {

    companion object {
        private const val CHANNEL_ID = "riosense_trip_tracking_v2"
        private const val NOTIF_ID = 4053

        @Volatile
        var isRunning = false
            private set

        @Volatile
        var onTaskRemovedCallback: (() -> Unit)? = null

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val hasFine = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) return
            runCatching {
                ContextCompat.startForegroundService(appCtx, Intent(appCtx, TripTrackingService::class.java))
            }
        }

        fun updateProgress(context: Context, distanceKm: Float) {
            if (!isRunning) return
            val appCtx = context.applicationContext
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            runCatching {
                nm.notify(NOTIF_ID, buildNotification(appCtx, distanceKm))
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            isRunning = false
            runCatching {
                appCtx.stopService(Intent(appCtx, TripTrackingService::class.java))
            }
        }

        private fun buildNotification(context: Context, distanceKm: Float): Notification {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "RioSense Trip Tracking",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setShowBadge(false)
                        setSound(null, null)
                        enableVibration(false)
                    }
                )
            }
            val pi = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val body = if (distanceKm > 0f) {
                "Merekam perjalanan · ${String.format("%.1f", distanceKm)} km (GPS aktif)"
            } else {
                "Siap merekam perjalanan via GPS"
            }
            return (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION") Notification.Builder(context)
            })
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle("Trip Tracking aktif")
                .setContentText(body)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        startAsForeground()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching { onTaskRemovedCallback?.invoke() }
        isRunning = false
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun startAsForeground() {
        val notification = buildNotification(this, 0f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }
}
