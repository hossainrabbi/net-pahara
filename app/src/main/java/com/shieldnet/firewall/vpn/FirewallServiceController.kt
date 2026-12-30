package com.shieldnet.firewall.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import androidx.core.content.ContextCompat
import com.shieldnet.firewall.data.repository.FirewallRepository

class FirewallServiceController(
    context: Context,
    private val firewallRepository: FirewallRepository
) {

    private val appContext: Context = context.applicationContext

    /**
     * Starts or updates [AppFirewallVpnService] when something must be blocked, and asks a running
     * service to re-read the rules (and stop itself) when nothing is left to block.
     */
    suspend fun syncFirewall() {
        val isVpnAuthorized = runCatching { VpnService.prepare(appContext) == null }.getOrDefault(false)
        val shouldBlock = isVpnAuthorized &&
            firewallRepository.computeEffectiveSnapshot().effectiveBlockedPackages.isNotEmpty()
        val syncIntent = Intent(appContext, AppFirewallVpnService::class.java).apply {
            action = AppFirewallVpnService.ACTION_SYNC_FIREWALL
        }

        if (shouldBlock) {
            try {
                ContextCompat.startForegroundService(appContext, syncIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to start AppFirewallVpnService from current context", e)
            }
        } else if (AppFirewallVpnService.runtimeState.value.isTunnelActive) {
            // The service is already in the foreground, so a plain start is always permitted.
            runCatching { appContext.startService(syncIntent) }
                .onFailure { appContext.stopService(syncIntent) }
        }
    }

    companion object {
        private const val TAG = "FirewallServiceCtrl"
    }
}
