package com.shieldnet.firewall.data.repository

import android.content.Context
import com.shieldnet.firewall.data.local.dao.BlockedAppDao
import com.shieldnet.firewall.data.local.dao.ScheduleDao
import com.shieldnet.firewall.data.local.entity.BlockedAppEntity
import com.shieldnet.firewall.data.local.entity.ScheduleEntity
import com.shieldnet.firewall.data.local.entity.ScheduleWithApps
import com.shieldnet.firewall.data.model.EffectiveFirewallSnapshot
import com.shieldnet.firewall.data.preferences.ParentalPreferencesRepository
import com.shieldnet.firewall.domain.ScheduleTimeEvaluator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

class FirewallRepository(
    context: Context,
    private val blockedAppDao: BlockedAppDao,
    private val scheduleDao: ScheduleDao,
    private val preferencesRepository: ParentalPreferencesRepository,
    private val installedAppsRepository: InstalledAppsRepository,
    private val onRulesOrScheduleChanged: suspend () -> Unit
) {

    private val selfPackageName: String = context.applicationContext.packageName

    val fixedBlockedPackagesFlow: Flow<Set<String>> =
        blockedAppDao.observeFixedBlockedPackages().map { list ->
            list.asSequence().filter { it != selfPackageName }.toSet()
        }

    val schedulesWithAppsFlow: Flow<List<ScheduleWithApps>> =
        scheduleDao.observeSchedulesWithApps()

    suspend fun setAppFixedBlocked(packageName: String, isBlocked: Boolean) {
        if (packageName == selfPackageName) return
        withContext(Dispatchers.IO) {
            blockedAppDao.upsertBlockedApp(
                BlockedAppEntity(
                    packageName = packageName,
                    isFixedBlocked = isBlocked,
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
            onRulesOrScheduleChanged()
        }
    }

    suspend fun resumeFirewall() {
        withContext(Dispatchers.IO) {
            preferencesRepository.resumeFirewall()
            onRulesOrScheduleChanged()
        }
    }

    /** Pauses all blocking for [durationMillis], or until it is resumed by hand when null. */
    suspend fun pauseFirewall(durationMillis: Long?) {
        withContext(Dispatchers.IO) {
            preferencesRepository.pauseFirewall(durationMillis)
            onRulesOrScheduleChanged()
        }
    }

    suspend fun setAutoBlockNewApps(enabled: Boolean) {
        withContext(Dispatchers.IO) {
            preferencesRepository.setAutoBlockNewApps(enabled)
        }
    }

    /**
     * Blocks apps installed since auto-block was turned on. An app the parent has already
     * decided on is left alone, so unblocking a new app is permanent.
     */
    suspend fun blockNewlyInstalledApps() = withContext(Dispatchers.IO) {
        val since = preferencesRepository.autoBlockNewAppsSince.value ?: return@withContext
        val decided = blockedAppDao.getDecidedPackagesSnapshot().toSet()
        installedAppsRepository.queryUserAppsInstalledSince(since)
            .filter { it != selfPackageName && it !in decided }
            .forEach { blockedAppDao.upsertBlockedApp(BlockedAppEntity(it, isFixedBlocked = true)) }
    }

    suspend fun saveSchedule(
        schedule: ScheduleEntity,
        selectedPackages: Set<String>
    ): Long = withContext(Dispatchers.IO) {
        val sanitizedPackages = selectedPackages - selfPackageName
        val id = scheduleDao.saveScheduleWithApps(schedule, sanitizedPackages)
        onRulesOrScheduleChanged()
        id
    }

    suspend fun setScheduleEnabled(scheduleId: Long, isEnabled: Boolean) {
        withContext(Dispatchers.IO) {
            scheduleDao.setScheduleEnabled(scheduleId, isEnabled)
            onRulesOrScheduleChanged()
        }
    }

    suspend fun deleteSchedule(scheduleId: Long) {
        withContext(Dispatchers.IO) {
            scheduleDao.deleteScheduleById(scheduleId)
            onRulesOrScheduleChanged()
        }
    }

    suspend fun getEnabledSchedulesSnapshot(): List<ScheduleEntity> = withContext(Dispatchers.IO) {
        scheduleDao.getEnabledSchedulesSnapshot()
    }

    /**
     * Computes the authoritative effective blocked package snapshot at [now]
     * for [com.shieldnet.firewall.vpn.AppFirewallVpnService].
     */
    suspend fun computeEffectiveSnapshot(
        now: LocalDateTime = LocalDateTime.now()
    ): EffectiveFirewallSnapshot = withContext(Dispatchers.IO) {
        preferencesRepository.resumeIfPauseExpired()
        val isMasterEnabled = preferencesRepository.isMasterFirewallEnabledSnapshot()
        val installedPackages = installedAppsRepository.queryInstalledPackageNamesSnapshot()

        val fixedPackages = blockedAppDao.getFixedBlockedPackagesSnapshot()
            .asSequence()
            .filter { it != selfPackageName && it in installedPackages }
            .toSet()

        val enabledSchedulesWithApps = scheduleDao.getEnabledSchedulesWithAppsSnapshot()
        val activeSchedules = enabledSchedulesWithApps.filter { item ->
            ScheduleTimeEvaluator.isScheduleActiveAt(item.schedule, now)
        }

        val activeScheduledPackages = activeSchedules
            .asSequence()
            .flatMap { it.packageNames.asSequence() }
            .filter { it != selfPackageName && it in installedPackages }
            .toSet()

        val effectiveBlocked = if (isMasterEnabled) {
            fixedPackages + activeScheduledPackages
        } else {
            emptySet()
        }

        EffectiveFirewallSnapshot(
            isMasterEnabled = isMasterEnabled,
            fixedBlockedPackages = fixedPackages,
            activeSchedules = activeSchedules,
            activeScheduledPackages = activeScheduledPackages,
            effectiveBlockedPackages = effectiveBlocked
        )
    }
}
