package com.example.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.model.SessionStatus

/**
 * Handles notification shade actions via broadcast so Stop / stale Pause actions
 * always dismiss the notification card cleanly even after OS process death on Android 8+.
 */
class MockNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        val notificationManager = appContext.getSystemService(NotificationManager::class.java)

        when (action) {
            MockLocationService.ACTION_STOP -> {
                MockSessionController.resetJoystickVector()
                MockSessionController.updateState {
                    it.copy(
                        status = SessionStatus.IDLE,
                        speedKmh = 0f,
                        joystickIntensity = 0f,
                        cruiseLocked = false,
                        errorMessage = null
                    )
                }
                notificationManager?.cancel(MockNotificationController.NOTIFICATION_ID)
                runCatching {
                    appContext.stopService(Intent(appContext, MockLocationService::class.java))
                }
            }

            MockLocationService.ACTION_PAUSE_RESUME -> {
                val status = MockSessionController.sessionState.value.status
                if (status != SessionStatus.ACTIVE && status != SessionStatus.PAUSED) {
                    // Process was killed leaving a stale card — dismiss instead of calling startService()
                    notificationManager?.cancel(MockNotificationController.NOTIFICATION_ID)
                    return
                }
                runCatching {
                    appContext.startService(
                        Intent(appContext, MockLocationService::class.java).apply {
                            this.action = MockLocationService.ACTION_PAUSE_RESUME
                        }
                    )
                }.onFailure {
                    notificationManager?.cancel(MockNotificationController.NOTIFICATION_ID)
                }
            }
        }
    }
}
