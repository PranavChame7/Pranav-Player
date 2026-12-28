package com.pranavplayer.app.core.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.pranavplayer.app.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class VaultTransferService : Service() {

    @Inject
    lateinit var stealthVaultManager: StealthVaultManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            stealthVaultManager.cancelActiveTransfer()
            stopSelf()
            return START_NOT_STICKY
        }

        val initial = stealthVaultManager.transferProgress.value
        runCatching {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(initial), fgType)
        }

        scope.launch {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            stealthVaultManager.transferProgress.collect { progress ->
                if (!progress.isTransferring) {
                    stopSelf()
                } else {
                    runCatching { nm.notify(NOTIFICATION_ID, buildNotification(progress)) }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(progress: VaultTransferProgress): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Vault Transfers", NotificationManager.IMPORTANCE_LOW).apply {
                        setShowBadge(false)
                    }
                )
            }
        }
        val cancelPi = PendingIntent.getService(
            this,
            511,
            Intent(this, VaultTransferService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val pct = (progress.progressFraction * 100f).toInt().coerceIn(0, 100)
        val title = if (progress.totalItems > 1) {
            "Moving to Vault (${progress.completedItems + 1}/${progress.totalItems})"
        } else {
            "Moving to Vault"
        }
        val detail = progress.currentFileName.ifBlank { "Encrypting file…" }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText("$detail · $pct%")
            .setProgress(100, pct, progress.totalBytes <= 0L)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(R.drawable.ic_popup_close, "Cancel", cancelPi)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "pranav_vault_transfer_channel"
        private const val NOTIFICATION_ID = 4209
        const val ACTION_START = "com.pranavplayer.action.VAULT_TRANSFER_START"
        const val ACTION_CANCEL = "com.pranavplayer.action.VAULT_TRANSFER_CANCEL"
    }
}
