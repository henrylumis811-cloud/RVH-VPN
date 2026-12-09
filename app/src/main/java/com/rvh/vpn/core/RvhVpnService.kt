package com.rvh.vpn.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.rvh.vpn.MainActivity
import com.rvh.vpn.R
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Foreground owner of the Android TUN and the single managed libXray instance. */
class RvhVpnService : VpnService() {
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    @Volatile private var destroyed = false
    private var coordinator: XrayTunnelCoordinator? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForeground(NOTIFICATION_ID, notification("Preparing RVH connection"))
                worker.execute { startTunnel() }
            }
            ACTION_STOP -> worker.execute { stopTunnel("Disconnected") }
            else -> {
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startTunnel() {
        if (destroyed) return
        if (coordinator?.hasPendingResources() == true) {
            updateStatus(
                TunnelPhase.FAILED,
                "A previous native tunnel may still be active. Disconnect and retry cleanup before reconnecting."
            )
            return
        }
        updateStatus(TunnelPhase.CONNECTING, "Preparing secure tunnel")
        try {
            val profile = ProfileVault(this).load()
                ?: throw IllegalStateException("Save a valid server profile before connecting.")
            val socketProtector = AndroidSocketProtector(this)
            val runtime = OfficialLibXrayRuntime()
            val tunnel = XrayTunnelCoordinator(
                runtime = runtime,
                tunProvider = AndroidTunProvider(this),
                protectSocket = socketProtector::protect,
                dnsServer = "1.1.1.1:53"
            )
            coordinator = tunnel
            tunnel.start(profile)
            updateStatus(TunnelPhase.VERIFYING, "Checking encrypted traffic")
            val result = TunnelTrafficVerifier.verify()
            updateStatus(TunnelPhase.CONNECTED, result)
            updateNotification("RVH VPN connected")
        } catch (error: Exception) {
            val cleanupFailure = runCatching { coordinator?.stop() }.exceptionOrNull()
            if (cleanupFailure == null) coordinator = null
            val reason = error.message?.take(140)?.ifBlank { null }
                ?: "Could not establish the VPN tunnel."
            val cleanupNote = cleanupFailure?.message?.take(100)
            val message = if (cleanupNote == null) reason
                else "$reason Cleanup needs another attempt: $cleanupNote"
            updateStatus(TunnelPhase.FAILED, message)
            updateNotification("Connection failed: $message")
            if (cleanupFailure == null) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            // If native shutdown is uncertain, retain this foreground service
            // and coordinator so a user-initiated disconnect can retry safely.
        }
    }

    private fun stopTunnel(message: String) {
        updateStatus(TunnelPhase.DISCONNECTING, "Disconnecting securely")
        val failure = runCatching { coordinator?.stop() }.exceptionOrNull()
        if (failure == null) {
            coordinator = null
            updateStatus(TunnelPhase.IDLE, message)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            val reason = failure.message ?: "Tunnel shutdown could not be confirmed"
            updateStatus(TunnelPhase.FAILED, reason)
            updateNotification("Disconnect needs retry: $reason")
            // Keep the foreground service alive; coordinator owns resources
            // that must not be discarded while native shutdown is uncertain.
        }
    }

    override fun onRevoke() {
        // Let the serialized cleanup finish before stopping the service.
        worker.execute { stopTunnel("VPN permission revoked") }
    }

    override fun onDestroy() {
        // Never close the TUN from the main thread while a worker may still be
        // inside libXray. Queue cleanup behind any in-flight start/stop task.
        destroyed = true
        val old = status.value
        if (old.phase != TunnelPhase.IDLE && old.phase != TunnelPhase.FAILED) {
            status.value = TunnelStatus(
                TunnelPhase.FAILED,
                "VPN service stopped unexpectedly",
                old.generation + 1
            )
        }
        runCatching {
            worker.execute {
                runCatching { coordinator?.stop() }
                coordinator = null
            }
        }
        // shutdown() drains the queued cleanup; shutdownNow() could interrupt
        // a native call and leave its TUN descriptor in an unsafe state.
        worker.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = super.onBind(intent)

    private fun updateStatus(phase: TunnelPhase, message: String) {
        if (destroyed) return
        val old = status.value
        status.value = TunnelStatus(phase, message, old.generation + 1)
        updateNotification(message)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RVH VPN connection",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Shows the current RVH VPN tunnel state" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_notification)
            .setContentTitle("RVH VPN")
            .setContentText(message.take(120))
            .setContentIntent(openApp)
            .setOngoing(status.value.phase in setOf(
                TunnelPhase.CONNECTING,
                TunnelPhase.VERIFYING,
                TunnelPhase.CONNECTED,
                TunnelPhase.DISCONNECTING,
                TunnelPhase.FAILED
            ))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(message: String) {
        if (destroyed) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification(message))
    }

    companion object {
        const val ACTION_START = "com.rvh.vpn.action.START"
        const val ACTION_STOP = "com.rvh.vpn.action.STOP"
        private const val CHANNEL_ID = "rvh_vpn_connection"
        private const val NOTIFICATION_ID = 7401
        val status = MutableStateFlow(TunnelStatus())
    }
}
