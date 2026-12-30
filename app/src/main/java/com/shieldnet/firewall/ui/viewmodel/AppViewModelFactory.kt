package com.shieldnet.firewall.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.shieldnet.firewall.di.AppContainer

class AppViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(AuthViewModel::class.java) -> {
                AuthViewModel(
                    preferencesRepository = container.preferencesRepository
                ) as T
            }
            modelClass.isAssignableFrom(DashboardViewModel::class.java) -> {
                DashboardViewModel(
                    firewallRepository = container.firewallRepository,
                    installedAppsRepository = container.installedAppsRepository,
                    preferencesRepository = container.preferencesRepository,
                    firewallServiceController = container.firewallServiceController
                ) as T
            }
            modelClass.isAssignableFrom(SchedulesViewModel::class.java) -> {
                SchedulesViewModel(
                    firewallRepository = container.firewallRepository,
                    installedAppsRepository = container.installedAppsRepository,
                    preferencesRepository = container.preferencesRepository,
                    scheduleAlarmScheduler = container.scheduleAlarmScheduler
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
