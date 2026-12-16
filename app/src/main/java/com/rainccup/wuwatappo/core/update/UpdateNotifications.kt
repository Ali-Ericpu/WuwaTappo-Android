package com.rainccup.wuwatappo.core.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.rainccup.wuwatappo.MainActivity
import com.rainccup.wuwatappo.R

internal object UpdateNotifications {
    const val ACTION_OPEN_UPDATE = "com.rainccup.wuwatappo.action.OPEN_UPDATE"
    const val PROGRESS_ID = 42101
    private const val DONE_ID = 42102
    private const val FAILED_ID = 42103
    private const val PROGRESS_CHANNEL = "update_progress"
    private const val DONE_CHANNEL = "update_done"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                PROGRESS_CHANNEL,
                context.getString(R.string.update_channel_progress),
                NotificationManager.IMPORTANCE_LOW,
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                DONE_CHANNEL,
                context.getString(R.string.update_channel_done),
                NotificationManager.IMPORTANCE_DEFAULT,
            )
        )
    }

    fun progressNotification(context: Context, version: String, percent: Int): android.app.Notification {
        ensureChannels(context)
        return NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.update_notification_title))
            .setContentText(context.getString(R.string.update_notification_text, version, percent))
            .setContentIntent(openApp(context))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, percent, false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    fun progress(context: Context, version: String, percent: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(PROGRESS_ID, progressNotification(context, version, percent))
    }

    fun complete(context: Context, version: String) {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(PROGRESS_ID)
        val notification = NotificationCompat.Builder(context, DONE_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.update_notification_done_title))
            .setContentText(context.getString(R.string.update_notification_done_text, version))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        manager.notify(DONE_ID, notification)
    }

    fun failed(context: Context, version: String) {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(PROGRESS_ID)
        val notification = NotificationCompat.Builder(context, DONE_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.update_notification_failed_title))
            .setContentText(context.getString(R.string.update_notification_failed_text, version))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .build()
        manager.notify(FAILED_ID, notification)
    }

    fun cancelProgress(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(PROGRESS_ID)
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_UPDATE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}