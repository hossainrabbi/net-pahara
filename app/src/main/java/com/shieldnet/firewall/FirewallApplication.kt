package com.shieldnet.firewall

import android.app.Application
import android.os.UserManager
import com.shieldnet.firewall.di.AppContainer
import com.shieldnet.firewall.receiver.FirewallDeviceAdminReceiver
import com.shieldnet.firewall.util.AppLanguage
import com.shieldnet.firewall.util.AppThemeMode
import com.shieldnet.firewall.worker.FirewallWatchdogWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FirewallApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppLanguage.init(this)
        AppThemeMode.init(this)
        container = AppContainer(this)

        FirewallDeviceAdminReceiver.refreshAdminStatus(this)

        val userManager = getSystemService(UserManager::class.java)
        if (userManager?.isUserUnlocked != false) {
            FirewallWatchdogWorker.enqueuePeriodic(this)
        }

        applicationScope.launch {
            container.syncAllFirewallState()
        }
    }
}
