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
import androidx.core.app.NotificationCompat
import com.justnpcx.starveil.feature.ssh.R
import dagger.hilt.android.EntryPointAccessors
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
        startInForeground(0, 0)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT_ALL) {
            scope.launch {
                runCatching { manager.disconnectAll() }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        startInForeground(0, 0)
        if (collector == null) {
            collector = scope.launch {
                combine(manager.sessions, SshAppForeground.foreground) { list, fg ->
                    val active = list.count { it.phase == SessionPhase.CONNECTED || it.phase == SessionPhase.RECONNECTING || it.phase == SessionPhase.CONNECTING || it.phase == SessionPhase.SUSPENDED }
                    val suspended = list.count { it.phase == SessionPhase.SUSPENDED }
                    Triple(active, suspended, fg)
                }.collect { (active, suspended, fg) ->
                    if (active <= 0) {
                        stopSelf()
                        return@collect
                    }
                    updateNotification(active, suspended)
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

    private fun startInForeground(active: Int, suspended: Int) {
        val notification = buildNotification(active, suspended)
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

    private fun updateNotification(active: Int, suspended: Int) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(active, suspended)) }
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

    private fun buildNotification(active: Int, suspended: Int): Notification {
        val open = openAppIntent()
        val disconnectAll = PendingIntent.getService(
            this,
            REQUEST_DISCONNECT_ALL,
            Intent(this, SshForegroundService::class.java).setAction(ACTION_DISCONNECT_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val count = active.coerceAtLeast(1)
        val text = if (suspended > 0) {
            getString(R.string.ssh_notification_text_suspended)
        } else {
            getString(R.string.ssh_notification_text)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ssh_notification)
            .setContentTitle(getString(R.string.ssh_notification_title, count))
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
            .build()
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
        private const val REQUEST_OPEN = 1
        private const val REQUEST_DISCONNECT_ALL = 2
    }
}
