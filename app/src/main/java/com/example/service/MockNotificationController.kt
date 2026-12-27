package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.util.GeoMath
import com.example.util.PinShiftIdentity
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class MockNotificationController(
    private val context: Context,
    private val isStopping: AtomicBoolean
) {
    private val manager: NotificationManager?
        get() = context.getSystemService(NotificationManager::class.java)

    @Volatile
    private var lastUpdateMs = 0L

    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = manager ?: return
            // Retire older IMPORTANCE_LOW channel if present so user gets clean panel-only behavior
            runCatching { mgr.deleteNotificationChannel(LEGACY_CHANNEL_ID) }

            val channel = NotificationChannel(
                PinShiftIdentity.NOTIFICATION_CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    fun build(
        title: String,
        content: String,
        paused: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeIntent = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, MockNotificationActionReceiver::class.java).apply {
                action = MockLocationService.ACTION_PAUSE_RESUME
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getBroadcast(
            context,
            2,
            Intent(context, MockNotificationActionReceiver::class.java).apply {
                action = MockLocationService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // IMPORTANCE_MIN + PRIORITY_MIN + setSilent(true) keeps the live card quietly inside
        // the pull-down notification panel without placing an icon across the top status bar.
        return NotificationCompat.Builder(context, PinShiftIdentity.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_pin)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                if (paused) R.drawable.ic_notif_play else R.drawable.ic_notif_pause,
                context.getString(if (paused) R.string.action_resume else R.string.action_pause),
                pauseResumeIntent
            )
            .addAction(
                R.drawable.ic_notif_stop,
                context.getString(R.string.action_turn_off),
                stopIntent
            )
            .build()
    }

    fun maybeRefresh(paused: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUpdateMs < MIN_UPDATE_INTERVAL_MS) return
        lastUpdateMs = now
        updateNow(paused)
    }

    fun updateNow(paused: Boolean) {
        if (isStopping.get()) return
        val state = MockSessionController.sessionState.value
        val title = if (paused) {
            context.getString(R.string.notif_title_paused, state.mode.label)
        } else {
            context.getString(R.string.notif_title_active, state.mode.label)
        }
        val coords = GeoMath.formatCoord(state.currentLat, state.currentLng, 4)
        val speedPart = if (state.speedKmh > 0.2f) {
            String.format(Locale.US, " • %.1f km/h", state.speedKmh)
        } else ""
        val content = "$coords$speedPart • ${GeoMath.formatDuration(state.elapsedSeconds)}"
        if (isStopping.get()) return
        manager?.notify(NOTIFICATION_ID, build(title, content, paused))
    }

    fun cancel() {
        manager?.cancel(NOTIFICATION_ID)
    }

    companion object {
        const val NOTIFICATION_ID = 4109
        private const val LEGACY_CHANNEL_ID = "pinshift_live_mock"
        private const val MIN_UPDATE_INTERVAL_MS = 2000L
    }
}
