package com.shieldnet.firewall.di

import android.content.Context
import com.shieldnet.firewall.data.local.FirewallDatabase
import com.shieldnet.firewall.data.preferences.ParentalPreferencesRepository
import com.shieldnet.firewall.data.repository.FirewallRepository
import com.shieldnet.firewall.data.repository.InstalledAppsRepository
import com.shieldnet.firewall.scheduler.ScheduleAlarmScheduler
import com.shieldnet.firewall.vpn.FirewallServiceController

class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: FirewallDatabase by lazy {
        FirewallDatabase.getInstance(appContext)
    }

    val preferencesRepository: ParentalPreferencesRepository by lazy {
        ParentalPreferencesRepository(appContext)
    }

    val scheduleAlarmScheduler: ScheduleAlarmScheduler by lazy {
        ScheduleAlarmScheduler(
            context = appContext,
            scheduleDao = database.scheduleDao(),
            preferencesRepository = preferencesRepository
        )
    }

    val installedAppsRepository: InstalledAppsRepository by lazy {
        InstalledAppsRepository(
            context = appContext,
            onPackagesChanged = {
                syncAllFirewallState()
            }
        )
    }

    val firewallRepository: FirewallRepository by lazy {
        FirewallRepository(
            context = appContext,
            blockedAppDao = database.blockedAppDao(),
            scheduleDao = database.scheduleDao(),
            preferencesRepository = preferencesRepository,
            installedAppsRepository = installedAppsRepository,
            onRulesOrScheduleChanged = {
                syncAllFirewallState()
            }
        )
    }

    val firewallServiceController: FirewallServiceController by lazy {
        FirewallServiceController(
            context = appContext,
            firewallRepository = firewallRepository
        )
    }

    suspend fun syncAllFirewallState() {
        preferencesRepository.resumeIfPauseExpired()
        firewallRepository.blockNewlyInstalledApps()
        scheduleAlarmScheduler.scheduleNextTransition()
        firewallServiceController.syncFirewall()
    }
}
