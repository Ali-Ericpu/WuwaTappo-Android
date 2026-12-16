package com.rainccup.wuwatappo.core.update

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat

/** 后台下载期间保持进程存活，并显示进度通知。 */
class UpdateDownloadService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val version = intent?.getStringExtra(EXTRA_VERSION).orEmpty()
        UpdateNotifications.ensureChannels(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            UpdateNotifications.PROGRESS_ID,
            UpdateNotifications.progressNotification(this, version, 0),
            type,
        )
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_VERSION = "version"
        fun intent(context: Context, version: String): Intent =
            Intent(context, UpdateDownloadService::class.java)
                .putExtra(EXTRA_VERSION, version)
    }
}
