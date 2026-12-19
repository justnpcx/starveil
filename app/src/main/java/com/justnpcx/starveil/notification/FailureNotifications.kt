package com.justnpcx.starveil.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.justnpcx.starveil.MainActivity
import com.justnpcx.starveil.R

/**
 * Persistent connection-failure notices.
 *
 * Low importance and auto-cancel, like the scene notification: the full reason
 * also lives on the diagnostics page and in the logs. The same notification id
 * and `onlyAlertOnce` keep one lasting condition from buzzing repeatedly; a
 * new reason replaces the text of the existing notice.
 *
 * Notification permission is not required to call this — without it the system
 * drops the notice, and diagnostics/logs still carry the reason.
 */
internal object FailureNotifications {

    const val ACTION_OPEN_DIAGNOSTICS = "com.justnpcx.starveil.action.OPEN_DIAGNOSTICS"

    private const val CHANNEL_ID = "starveil.failures"
    private const val NOTIFICATION_ID = 1003

    fun post(context: Context, text: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.failure_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.failure_channel_desc)
                setShowBadge(false)
            },
        )
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_DIAGNOSTICS
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.justnpcx.starveil.core.kernel.R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.failure_notice_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }
}
