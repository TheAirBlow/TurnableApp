package ru.theairblow.turnable

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import ru.theairblow.turnable.lib.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Keeps the app process alive while local Turnable services run, and shows how many are running. */
class LocalServiceForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val host get() = AndroidAppGraph.get(this).localHost

    /** Set once onStartCommand ran, so a stop can never precede the foreground promotion it came with. */
    @Volatile private var started = false
    private var stopJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val graph = AndroidAppGraph.get(this)
        // Every path in must promote itself, also the ones that stop right away; a service started with
        // startForegroundService that never calls startForeground is killed by the system
        promote(graph.notifier.clientStatus.value)
        scope.launch {
            combine(host.running, graph.notifier.clientStatus) { ids, status -> ids to status }.collect { (ids, status) ->
                if (ids.isEmpty()) stopSoon()
                else {
                    stopJob?.cancel()
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(status))
                }
            }
        }
        // A swiped notification must come back while a tunnel is up, so it is posted again from time to time
        scope.launch {
            while (true) {
                delay(REPOST_INTERVAL_MS)
                val status = graph.notifier.clientStatus.value
                if (status.connected > 0 && host.running.value.isNotEmpty()) {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(status))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        started = true
        if (intent?.action == ACTION_STOP_ALL) {
            host.stopAll()
            stopSoon()
            return START_NOT_STICKY
        }
        promote(AndroidAppGraph.get(this).notifier.clientStatus.value)
        if (host.running.value.isEmpty()) stopSoon()
        return START_NOT_STICKY
    }

    /** Leaves the foreground shortly after the last service stops, unless one comes back first. */
    private fun stopSoon() {
        if (!started) return // onStartCommand promotes first, then may ask to stop
        stopJob?.cancel()
        stopJob = scope.launch {
            delay(STOP_GRACE_MS)
            if (host.running.value.isEmpty()) {
                ServiceCompat.stopForeground(this@LocalServiceForegroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    /** Moves the service into the foreground with the current counts; safe to call more than once. */
    private fun promote(status: ClientStatus) = ServiceCompat.startForeground(
        this, NOTIFICATION_ID, buildNotification(status),
        if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
    )

    private fun buildNotification(status: ClientStatus) = NotificationCompat.Builder(this, AndroidNotifier.STATUS_CHANNEL)
        .setSmallIcon(R.drawable.ic_turnable_notification)
        .setContentTitle(getString(R.string.notification_status_title))
        .setContentText(
            when {
                status.total == 0 -> getString(R.string.notification_status_running)
                else -> resources.getQuantityString(
                    R.plurals.notification_status_count, status.total, status.connected, status.total,
                )
            },
        )
        .setContentIntent(
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
            }
        )
        .addAction(
            0, getString(R.string.notification_action_disconnect_all),
            PendingIntent.getService(
                this, 1,
                Intent(this, LocalServiceForegroundService::class.java).setAction(ACTION_STOP_ALL),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .build()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP_ALL = "ru.theairblow.turnable.STOP_ALL_LOCAL_SERVICES"
        private const val REPOST_INTERVAL_MS = 15_000L
        private const val STOP_GRACE_MS = 1_500L
    }
}
