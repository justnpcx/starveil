package com.justnpcx.starveil.feature.ssh.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.sftp.SftpPaths
import dagger.hilt.android.EntryPointAccessors
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface SshServiceEntryPoint {
    fun sshConnectionManager(): SshConnectionManager
}

/**
 * App keep-alive layer (task book §保活三层 ①):
 * a specialUse FGS (`ssh-terminal` subtype) started only after the user taps
 * connect, never on boot, never auto-restarted (START_NOT_STICKY). Its
 * notification is independent of the VPN notification (own id 1004 + own
 * channel `starveil.ssh`, same low importance) and shows "N 个会话保持中"
 * with "打开终端 / 全部断开". No WakeLock is held.
 */
class SshForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collector: Job? = null
    private var lastNotifyAt = 0L
    private var lastNotifiedActive = false
    private val manager: SshConnectionManager by lazy {
        EntryPointAccessors.fromApplication(
            applicationContext,
            SshServiceEntryPoint::class.java,
        ).sshConnectionManager()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        // C-6: claim foreground in onCreate as well. startForegroundService()
        // followed by a fast failure + stopService can otherwise bring the
        // service down before onStartCommand calls startForeground(), which
        // Android 11 turns into a RemoteServiceException crash.
        startInForeground(0, 0, SftpTransferStatus())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT_ALL) {
            scope.launch {
                runCatching { manager.disconnectAll() }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        startInForeground(0, 0, SftpTransferStatus())
        if (collector == null) {
            collector = scope.launch {
                combine(
                    manager.sessions,
                    SshAppForeground.foreground,
                    SshSftpProgress.state,
                ) { list, fg, progress ->
                    val active = list.count { it.phase == SessionPhase.CONNECTED || it.phase == SessionPhase.RECONNECTING || it.phase == SessionPhase.CONNECTING || it.phase == SessionPhase.SUSPENDED }
                    val suspended = list.count { it.phase == SessionPhase.SUSPENDED }
                    Triple(active, suspended, fg to progress)
                }.collect { (active, suspended, pair) ->
                    val (fg, progress) = pair
                    if (active <= 0 && !progress.active) {
                        stopSelf()
                        return@collect
                    }
                    // Fire OS sheds notifications when a package enqueues more
                    // than ~5/s; progress arrives every 80ms. Throttle progress
                    // to 2/s and delay the final state change so it is never
                    // dropped right behind the last progress frame.
                    val now = SystemClock.uptimeMillis()
                    val activeChanged = progress.active != lastNotifiedActive
                    val wait = NOTIFY_MIN_INTERVAL_MS - (now - lastNotifyAt)
                    if (!progress.active && wait > 0L) {
                        delay(wait)
                    }
                    if (activeChanged || !progress.active || wait <= 0L) {
                        updateNotification(active, suspended, progress)
                        lastNotifyAt = SystemClock.uptimeMillis()
                        lastNotifiedActive = progress.active
                    }
                    updateSuspendedNotification(active, suspended, fg)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        collector?.cancel()
        scope.cancel()
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancel(SUSPENDED_NOTIFICATION_ID)
        }
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.ssh_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.ssh_notification_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun startInForeground(active: Int, suspended: Int, progress: SftpTransferStatus) {
        val notification = buildNotification(active, suspended, progress)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(active: Int, suspended: Int, progress: SftpTransferStatus) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(active, suspended, progress)) }
    }

    private fun updateSuspendedNotification(active: Int, suspended: Int, foreground: Boolean) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (suspended <= 0 || foreground) {
            runCatching { manager.cancel(SUSPENDED_NOTIFICATION_ID) }
            return
        }
        val open = openAppIntent()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ssh_notification)
            .setContentTitle(getString(R.string.ssh_notification_suspended_title))
            .setContentText(getString(R.string.ssh_notification_suspended_text))
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
        runCatching { manager.notify(SUSPENDED_NOTIFICATION_ID, notification) }
    }

    private fun buildNotification(
        active: Int,
        suspended: Int,
        progress: SftpTransferStatus,
    ): Notification {
        val open = openAppIntent()
        val disconnectAll = PendingIntent.getService(
            this,
            REQUEST_DISCONNECT_ALL,
            Intent(this, SshForegroundService::class.java).setAction(ACTION_DISCONNECT_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val count = active.coerceAtLeast(1)
        val title: String
        val text: String
        if (progress.active) {
            title = getString(
                if (progress.upload) R.string.ssh_notification_transfer_upload
                else R.string.ssh_notification_transfer_download,
                progress.fileName,
            )
            val doneText = SftpPaths.formatBytes(progress.done)
            text = if (progress.total != null && progress.percent != null) {
                getString(
                    R.string.ssh_notification_transfer_text,
                    doneText,
                    SftpPaths.formatBytes(progress.total),
                    progress.percent,
                )
            } else {
                doneText
            }
        } else {
            title = getString(R.string.ssh_notification_title, count)
            text = if (suspended > 0) {
                getString(R.string.ssh_notification_text_suspended)
            } else {
                getString(R.string.ssh_notification_text)
            }
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ssh_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(
                0,
                getString(R.string.ssh_notification_open),
                open,
            )
            .addAction(
                0,
                getString(R.string.ssh_notification_disconnect_all),
                disconnectAll,
            )
        if (progress.active && progress.total != null && progress.percent != null) {
            builder.setProgress(100, progress.percent, false)
        } else if (progress.active) {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun openAppIntent(): PendingIntent {
        val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: Intent()
        return PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "starveil.ssh"
        const val NOTIFICATION_ID = 1004
        const val SUSPENDED_NOTIFICATION_ID = 1005
        const val ACTION_DISCONNECT_ALL = "com.justnpcx.starveil.ssh.action.DISCONNECT_ALL"
        private const val NOTIFY_MIN_INTERVAL_MS = 500L
        private const val REQUEST_OPEN = 1
        private const val REQUEST_DISCONNECT_ALL = 2
    }
}
