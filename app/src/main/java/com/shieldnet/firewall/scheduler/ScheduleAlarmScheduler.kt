package com.shieldnet.firewall.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.shieldnet.firewall.data.local.dao.ScheduleDao
import com.shieldnet.firewall.data.preferences.ParentalPreferencesRepository
import com.shieldnet.firewall.domain.ScheduleTimeEvaluator
import com.shieldnet.firewall.receiver.ScheduleAlarmReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

class ScheduleAlarmScheduler(
    context: Context,
    private val scheduleDao: ScheduleDao,
    private val preferencesRepository: ParentalPreferencesRepository
) {

    private val appContext: Context = context.applicationContext

    private val _nextTransitionEpochMillis = MutableStateFlow<Long?>(null)
    val nextTransitionEpochMillis: StateFlow<Long?> = _nextTransitionEpochMillis.asStateFlow()

    /**
     * Finds the exact next start or end time across all enabled schedules and registers
     * an exact alarm using [AlarmManager.setExactAndAllowWhileIdle], gracefully falling back
     * to [AlarmManager.setAndAllowWhileIdle] if exact alarm permission is not granted.
     */
    suspend fun scheduleNextTransition() = withContext(Dispatchers.IO) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return@withContext
        val pendingIntent = buildAlarmPendingIntent()

        val enabledSchedules = scheduleDao.getEnabledSchedulesSnapshot()
        val nextTransition = ScheduleTimeEvaluator.computeNextTransitionInstant(
            schedules = enabledSchedules,
            now = ZonedDateTime.now()
        )

        val nextTransitionMillis = nextTransition?.toInstant()?.toEpochMilli()
        _nextTransitionEpochMillis.value = nextTransitionMillis

        // The same alarm also ends a timed pause.
        val triggerAtMillis = listOfNotNull(
            nextTransitionMillis,
            preferencesRepository.pausedUntilEpochMillis.value
        ).minOrNull()
        if (triggerAtMillis == null) {
            alarmManager.cancel(pendingIntent)
            return@withContext
        }
        val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canUseExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } catch (se: SecurityException) {
                Log.w(TAG, "Exact alarm rejected; falling back to setAndAllowWhileIdle", se)
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun buildAlarmPendingIntent(): PendingIntent {
        val intent = Intent(appContext, ScheduleAlarmReceiver::class.java).apply {
            action = ScheduleAlarmReceiver.ACTION_SCHEDULE_ALARM_TRIGGER
        }
        return PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_SCHEDULE_TRANSITION,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "ScheduleAlarmScheduler"
        private const val REQUEST_CODE_SCHEDULE_TRANSITION = 4001
    }
}
