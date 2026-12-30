package com.shieldnet.firewall.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.shieldnet.firewall.FirewallApplication
import com.shieldnet.firewall.MainActivity
import com.shieldnet.firewall.R
import com.shieldnet.firewall.util.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AppFirewallVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reconfigureMutex = Mutex()

    private var packetSink: PacketSink? = null
    private var appliedUids: Set<Int>? = null

    @Volatile
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val currentState = _runtimeState.value
        promoteToForeground(
            blockedCount = currentState.blockedAppCount,
            activeSchedules = currentState.activeScheduleNames
        )
        serviceScope.launch { syncTunnelConfiguration() }
        return START_STICKY
    }

    /**
     * Makes the tunnel match the current rules. Every start command runs this, so the stored
     * rules always win no matter in which order overlapping commands are handled.
     */
    private suspend fun syncTunnelConfiguration() = reconfigureMutex.withLock {
        // Read before the rules: a start that arrives later makes stopSelfResult() a no-op.
        val startId = lastStartId
        val snapshot = (application as FirewallApplication).container
            .firewallRepository.computeEffectiveSnapshot()
        val blockedUids = resolveUids(snapshot.effectiveBlockedPackages)

        if (blockedUids.isEmpty() || prepare(this) != null) {
            tearDownTunnel()
            stopSelfResult(startId)
            return@withLock
        }

        if (packetSink == null || appliedUids != blockedUids) {
            val tun = establishTun(snapshot.effectiveBlockedPackages)
            if (tun == null) {
                Log.w(TAG, "VPN interface could not be established; stopping service.")
                tearDownTunnel()
                stopSelfResult(startId)
                return@withLock
            }
            if (!currentCoroutineContext().isActive) {
                tun.close()
                return@withLock
            }
            val previous = packetSink
            packetSink = PacketSink(tun)
            appliedUids = blockedUids
            previous?.close()
        }

        val scheduleNames = snapshot.activeSchedules.map { it.schedule.name }
        val blockedCount = snapshot.effectiveBlockedPackages.size
        _runtimeState.value = VpnRuntimeState(
            isTunnelActive = true,
            blockedAppCount = blockedCount,
            activeScheduleNames = scheduleNames
        )
        updateForegroundNotification(blockedCount, scheduleNames)
    }

    private fun resolveUids(packages: Set<String>): Set<Int> = packages.mapNotNull { pkg ->
        runCatching { packageManager.getPackageUid(pkg, 0) }.getOrNull()
    }.toSet()

    /** Routes only the blocked apps into the tunnel; every other app keeps the normal network. */
    private fun establishTun(blockedPackages: Set<String>): ParcelFileDescriptor? {
        return try {
            val builder = Builder()
                .setSession(getString(R.string.app_name))
                .setMtu(VPN_MTU)
                .addAddress(VPN_IPV4_ADDRESS, VPN_IPV4_PREFIX)
                .addAddress(VPN_IPV6_ADDRESS, VPN_IPV6_PREFIX)
                .addRoute(VPN_IPV4_ROUTE, 0)
                .addRoute(VPN_IPV6_ROUTE, 0)
                .setConfigureIntent(openAppPendingIntent(REQUEST_CODE_CONFIGURE))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            var routedApps = 0
            for (pkg in blockedPackages) {
                try {
                    builder.addAllowedApplication(pkg)
                    routedApps++
                } catch (_: PackageManager.NameNotFoundException) {
                    // Uninstalled in the meantime
                }
            }
            // With an empty list Android would route the whole phone into the tunnel.
            if (routedApps == 0) null else builder.establish()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to establish firewall TUN interface", e)
            null
        }
    }

    override fun onRevoke() {
        Log.w(TAG, "VPN permission or tunnel revoked by system/user")
        if (_runtimeState.value.blockedAppCount > 0) {
            postRevokedWarningNotification()
        }
        tearDownTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        tearDownTunnel()
        super.onDestroy()
    }

    private fun tearDownTunnel() {
        packetSink?.close()
        packetSink = null
        appliedUids = null
        _runtimeState.value = VpnRuntimeState()
    }

    private fun openAppPendingIntent(requestCode: Int): PendingIntent = PendingIntent.getActivity(
        this,
        requestCode,
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun promoteToForeground(blockedCount: Int, activeSchedules: List<String>) {
        val notification = buildStatusNotification(blockedCount, activeSchedules)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID_STATUS, notification, fgsType)
    }

    private fun updateForegroundNotification(blockedCount: Int, activeSchedules: List<String>) {
        ensureNotificationChannels()
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID_STATUS, buildStatusNotification(blockedCount, activeSchedules))
    }

    private fun buildStatusNotification(
        blockedCount: Int,
        activeSchedules: List<String>
    ): Notification {
        val localizedCtx = AppLanguage.wrap(this)
        val contentIntent = openAppPendingIntent(REQUEST_CODE_OPEN_APP)

        val title = if (blockedCount > 0) {
            localizedCtx.resources.getQuantityString(R.plurals.notif_title, blockedCount, blockedCount)
        } else {
            localizedCtx.getString(R.string.notif_syncing)
        }

        val subtitle = if (activeSchedules.isNotEmpty()) {
            localizedCtx.getString(R.string.notif_sub_schedule, activeSchedules.joinToString(", "))
        } else {
            localizedCtx.getString(R.string.notif_sub_fixed)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID_STATUS)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun postRevokedWarningNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val localizedCtx = AppLanguage.wrap(this)
        val contentIntent = openAppPendingIntent(REQUEST_CODE_OPEN_APP)

        val alert = NotificationCompat.Builder(this, CHANNEL_ID_ALERTS)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle(localizedCtx.getString(R.string.notif_revoked_title))
            .setContentText(localizedCtx.getString(R.string.notif_revoked_text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        runCatching {
            manager.notify(NOTIFICATION_ID_REVOKED_ALERT, alert)
        }
    }

    private fun ensureNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val localizedCtx = AppLanguage.wrap(this)

        val statusChannel = NotificationChannel(
            CHANNEL_ID_STATUS,
            localizedCtx.getString(R.string.vpn_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = localizedCtx.getString(R.string.vpn_notification_channel_description)
            setShowBadge(false)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ID_ALERTS,
            localizedCtx.getString(R.string.vpn_alert_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = localizedCtx.getString(R.string.vpn_alert_channel_description)
        }

        manager.createNotificationChannel(statusChannel)
        manager.createNotificationChannel(alertChannel)
    }

    companion object {
        private const val TAG = "AppFirewallVpnService"

        const val ACTION_SYNC_FIREWALL = "com.shieldnet.firewall.action.SYNC_FIREWALL"

        private const val VPN_MTU = 1500
        private const val VPN_IPV4_ADDRESS = "10.1.10.1"
        private const val VPN_IPV4_PREFIX = 32
        private const val VPN_IPV6_ADDRESS = "fd00:1:fd00:1:fd00:1:fd00:1"
        private const val VPN_IPV6_PREFIX = 128
        private const val VPN_IPV4_ROUTE = "0.0.0.0"
        private const val VPN_IPV6_ROUTE = "::"

        private const val CHANNEL_ID_STATUS = "shieldnet_vpn_status"
        private const val CHANNEL_ID_ALERTS = "shieldnet_vpn_alerts"
        private const val NOTIFICATION_ID_STATUS = 2101
        private const val NOTIFICATION_ID_REVOKED_ALERT = 2102
        private const val REQUEST_CODE_OPEN_APP = 3101
        private const val REQUEST_CODE_CONFIGURE = 3102

        private val _runtimeState = MutableStateFlow(VpnRuntimeState())
        val runtimeState: StateFlow<VpnRuntimeState> = _runtimeState.asStateFlow()
    }
}
