package com.shieldnet.firewall.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shieldnet.firewall.data.local.entity.ScheduleWithApps
import com.shieldnet.firewall.data.model.InstalledAppInfo
import com.shieldnet.firewall.data.preferences.ParentalPreferencesRepository
import com.shieldnet.firewall.data.repository.FirewallRepository
import com.shieldnet.firewall.data.repository.InstalledAppsRepository
import com.shieldnet.firewall.domain.ScheduleTimeEvaluator
import com.shieldnet.firewall.vpn.AppFirewallVpnService
import com.shieldnet.firewall.vpn.FirewallServiceController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDateTime

enum class AppFilterMode {
    ALL,
    BLOCKED_ONLY,
    ALLOWED_ONLY
}

enum class ProtectionBannerStatus {
    ACTIVE_BLOCKING,
    STARTING,
    ARMED_IDLE,
    PAUSED,
    VPN_PERMISSION_REQUIRED
}

/** 0 = name starts with [query], 1 = name contains it, 2 = only the package name matches. */
fun searchRank(appName: String, query: String): Int = when {
    appName.startsWith(query, ignoreCase = true) -> 0
    appName.contains(query, ignoreCase = true) -> 1
    else -> 2
}

data class DashboardAppItem(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val isPreinstalledRomApp: Boolean,
    val isFixedBlocked: Boolean,
    val activeScheduleNames: List<String>,
    val assignedScheduleNames: List<String>,
    val isEffectivelyBlockedNow: Boolean
)

data class DashboardUiState(
    val isLoadingApps: Boolean = true,
    val isMasterEnabled: Boolean = true,
    val protectionStatus: ProtectionBannerStatus = ProtectionBannerStatus.ARMED_IDLE,
    val pausedUntilEpochMillis: Long? = null,
    val effectiveBlockedCount: Int = 0,
    val fixedBlockedCount: Int = 0,
    val scheduledActiveAppCount: Int = 0,
    val activeScheduleNames: List<String> = emptyList(),
    /** The query that [apps] was filtered with; may lag behind the text field for a moment. */
    val appliedQuery: String = "",
    val filterMode: AppFilterMode = AppFilterMode.ALL,
    val showSystemApps: Boolean = false,
    val totalMatchingSystemFilterCount: Int = 0,
    val blockedMatchingCount: Int = 0,
    val allowedMatchingCount: Int = 0,
    val apps: List<DashboardAppItem> = emptyList()
)

class DashboardViewModel(
    private val firewallRepository: FirewallRepository,
    private val installedAppsRepository: InstalledAppsRepository,
    private val preferencesRepository: ParentalPreferencesRepository,
    private val firewallServiceController: FirewallServiceController
) : ViewModel() {

    /** Compose state, so the text field sees each keystroke at once and never drops letters. */
    var searchQuery by mutableStateOf("")
        private set

    val isRefreshing: StateFlow<Boolean> = installedAppsRepository.isRefreshing
    val autoBlockNewAppsSince: StateFlow<Long?> = preferencesRepository.autoBlockNewAppsSince

    private val searchQueryFlow = MutableStateFlow("")
    private val filterModeFlow = MutableStateFlow(AppFilterMode.ALL)
    private val showSystemAppsFlow = MutableStateFlow(false)
    private val isVpnPermissionGrantedFlow = MutableStateFlow(true)

    private val clockTickFlow: Flow<Long> = flow {
        while (currentCoroutineContext().isActive) {
            emit(System.currentTimeMillis())
            delay(15_000L)
        }
    }

    private data class FilterInputs(
        val searchQuery: String,
        val filterMode: AppFilterMode,
        val showSystemApps: Boolean,
        val isVpnGranted: Boolean
    )

    private data class DomainInputs(
        val installedApps: List<InstalledAppInfo>,
        val isLoading: Boolean,
        val fixedBlockedPackages: Set<String>,
        val schedules: List<ScheduleWithApps>,
        val isMasterEnabled: Boolean
    )

    private val filterInputsFlow = combine(
        searchQueryFlow,
        filterModeFlow,
        showSystemAppsFlow,
        isVpnPermissionGrantedFlow
    ) { query, mode, showSystem, vpnGranted ->
        FilterInputs(query, mode, showSystem, vpnGranted)
    }

    private val domainInputsFlow = combine(
        installedAppsRepository.installedApps,
        installedAppsRepository.isLoading,
        firewallRepository.fixedBlockedPackagesFlow,
        firewallRepository.schedulesWithAppsFlow,
        preferencesRepository.isMasterFirewallEnabled
    ) { apps, loading, fixedSet, schedules, masterEnabled ->
        DomainInputs(apps, loading, fixedSet, schedules, masterEnabled)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        domainInputsFlow,
        filterInputsFlow,
        AppFirewallVpnService.runtimeState.map { it.isTunnelActive }.distinctUntilChanged(),
        preferencesRepository.pausedUntilEpochMillis,
        clockTickFlow
    ) { domain, filters, isTunnelActive, pausedUntil, _ ->
        buildDashboardState(domain, filters, isTunnelActive, pausedUntil)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState()
    )

    private fun buildDashboardState(
        domain: DomainInputs,
        filters: FilterInputs,
        isTunnelActive: Boolean,
        pausedUntil: Long?
    ): DashboardUiState {
        val now = LocalDateTime.now()
        val enabledSchedules = domain.schedules.filter { it.schedule.isEnabled }
        val activeSchedules = enabledSchedules.filter {
            ScheduleTimeEvaluator.isScheduleActiveAt(it.schedule, now)
        }
        val activeScheduleNames = activeSchedules.map { it.schedule.name }

        // Map packageName -> active schedule names & assigned schedule names
        val activeSchedulesByPkg = mutableMapOf<String, MutableList<String>>()
        for (sched in activeSchedules) {
            for (pkg in sched.packageNames) {
                activeSchedulesByPkg.getOrPut(pkg) { mutableListOf() }.add(sched.schedule.name)
            }
        }

        val assignedSchedulesByPkg = mutableMapOf<String, MutableList<String>>()
        for (sched in enabledSchedules) {
            for (pkg in sched.packageNames) {
                assignedSchedulesByPkg.getOrPut(pkg) { mutableListOf() }.add(sched.schedule.name)
            }
        }

        val installedPkgSet = domain.installedApps.asSequence().map { it.packageName }.toSet()
        val installedFixedSet = domain.fixedBlockedPackages.intersect(installedPkgSet)
        val installedActiveScheduledSet = activeSchedulesByPkg.keys.intersect(installedPkgSet)
        val effectiveSet = if (domain.isMasterEnabled) {
            installedFixedSet + installedActiveScheduledSet
        } else {
            emptySet()
        }

        val allMappedItems = domain.installedApps.map { app ->
            val isFixed = app.packageName in domain.fixedBlockedPackages
            val activeForApp = activeSchedulesByPkg[app.packageName].orEmpty()
            val assignedForApp = assignedSchedulesByPkg[app.packageName].orEmpty()
            val isBlockedNow = domain.isMasterEnabled && (isFixed || activeForApp.isNotEmpty())

            DashboardAppItem(
                packageName = app.packageName,
                appName = app.appName,
                isSystemApp = app.isSystemApp,
                isPreinstalledRomApp = app.isPreinstalledRomApp,
                isFixedBlocked = isFixed,
                activeScheduleNames = activeForApp,
                assignedScheduleNames = assignedForApp,
                isEffectivelyBlockedNow = isBlockedNow
            )
        }

        // Keep any blocked system app visible or respect showSystemApps toggle
        val systemFiltered = if (filters.showSystemApps) {
            allMappedItems
        } else {
            allMappedItems.filter { !it.isSystemApp || it.isFixedBlocked || it.assignedScheduleNames.isNotEmpty() }
        }

        val normalizedQuery = filters.searchQuery.trim().lowercase()
        val searchFiltered = if (normalizedQuery.isEmpty()) {
            systemFiltered
        } else {
            // Searching looks through system apps too. Best matches first: names that start with the
            // query, then names that contain it, then package names.
            allMappedItems
                .filter { item ->
                    item.appName.contains(normalizedQuery, ignoreCase = true) ||
                        item.packageName.contains(normalizedQuery, ignoreCase = true)
                }
                .sortedBy { searchRank(it.appName, normalizedQuery) }
        }

        val blockedCountInScope = searchFiltered.count {
            it.isFixedBlocked || it.activeScheduleNames.isNotEmpty()
        }
        val allowedCountInScope = searchFiltered.size - blockedCountInScope

        val finalFilteredApps = when (filters.filterMode) {
            AppFilterMode.ALL -> searchFiltered
            AppFilterMode.BLOCKED_ONLY -> searchFiltered.filter {
                it.isFixedBlocked || it.activeScheduleNames.isNotEmpty()
            }
            AppFilterMode.ALLOWED_ONLY -> searchFiltered.filter {
                !it.isFixedBlocked && it.activeScheduleNames.isEmpty()
            }
        }

        val protectionStatus = when {
            !domain.isMasterEnabled -> ProtectionBannerStatus.PAUSED
            effectiveSet.isNotEmpty() && !filters.isVpnGranted -> ProtectionBannerStatus.VPN_PERMISSION_REQUIRED
            effectiveSet.isNotEmpty() && !isTunnelActive -> ProtectionBannerStatus.STARTING
            effectiveSet.isNotEmpty() -> ProtectionBannerStatus.ACTIVE_BLOCKING
            else -> ProtectionBannerStatus.ARMED_IDLE
        }

        return DashboardUiState(
            isLoadingApps = domain.isLoading,
            isMasterEnabled = domain.isMasterEnabled,
            protectionStatus = protectionStatus,
            pausedUntilEpochMillis = pausedUntil,
            effectiveBlockedCount = effectiveSet.size,
            fixedBlockedCount = installedFixedSet.size,
            scheduledActiveAppCount = installedActiveScheduledSet.size,
            activeScheduleNames = activeScheduleNames,
            appliedQuery = filters.searchQuery,
            filterMode = filters.filterMode,
            showSystemApps = filters.showSystemApps,
            totalMatchingSystemFilterCount = searchFiltered.size,
            blockedMatchingCount = blockedCountInScope,
            allowedMatchingCount = allowedCountInScope,
            apps = finalFilteredApps
        )
    }

    fun onSearchQueryChange(query: String) {
        searchQuery = query
        searchQueryFlow.value = query
    }

    fun onFilterModeChange(mode: AppFilterMode) {
        filterModeFlow.value = mode
    }

    fun onToggleShowSystemApps(show: Boolean) {
        showSystemAppsFlow.value = show
    }

    fun updateVpnPermissionStatus(isGranted: Boolean) {
        isVpnPermissionGrantedFlow.value = isGranted
    }

    fun onToggleFixedBlock(packageName: String, isBlocked: Boolean) {
        viewModelScope.launch {
            firewallRepository.setAppFixedBlocked(packageName, isBlocked)
        }
    }

    fun resumeProtection() {
        viewModelScope.launch { firewallRepository.resumeFirewall() }
    }

    fun pauseProtection(durationMillis: Long?) {
        viewModelScope.launch { firewallRepository.pauseFirewall(durationMillis) }
    }

    fun setAutoBlockNewApps(enabled: Boolean) {
        viewModelScope.launch { firewallRepository.setAutoBlockNewApps(enabled) }
    }

    fun refreshFirewallAndApps() {
        viewModelScope.launch {
            installedAppsRepository.refreshInstalledApps()
            firewallServiceController.syncFirewall()
        }
    }

    fun cachedAppIcon(packageName: String): ImageBitmap? =
        installedAppsRepository.cachedAppIcon(packageName)

    suspend fun loadAppIcon(packageName: String): ImageBitmap? {
        return installedAppsRepository.loadAppIcon(packageName)
    }
}
