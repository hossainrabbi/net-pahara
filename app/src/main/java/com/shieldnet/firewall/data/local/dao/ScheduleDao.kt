package com.shieldnet.firewall.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.shieldnet.firewall.data.local.entity.ScheduleAppCrossRef
import com.shieldnet.firewall.data.local.entity.ScheduleEntity
import com.shieldnet.firewall.data.local.entity.ScheduleWithApps
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {

    @Transaction
    @Query("SELECT * FROM schedules ORDER BY startHour ASC, startMinute ASC, id ASC")
    fun observeSchedulesWithApps(): Flow<List<ScheduleWithApps>>

    @Transaction
    @Query("SELECT * FROM schedules WHERE isEnabled = 1")
    suspend fun getEnabledSchedulesWithAppsSnapshot(): List<ScheduleWithApps>

    @Query("SELECT * FROM schedules WHERE isEnabled = 1")
    suspend fun getEnabledSchedulesSnapshot(): List<ScheduleEntity>

    @Transaction
    @Query("SELECT * FROM schedules WHERE id = :scheduleId")
    suspend fun getScheduleWithAppsById(scheduleId: Long): ScheduleWithApps?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: ScheduleEntity): Long

    @Update
    suspend fun updateSchedule(schedule: ScheduleEntity)

    @Query("UPDATE schedules SET isEnabled = :isEnabled WHERE id = :scheduleId")
    suspend fun setScheduleEnabled(scheduleId: Long, isEnabled: Boolean)

    @Query("DELETE FROM schedules WHERE id = :scheduleId")
    suspend fun deleteScheduleById(scheduleId: Long)

    @Query("DELETE FROM schedule_app_cross_ref WHERE scheduleId = :scheduleId")
    suspend fun clearAppsForSchedule(scheduleId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduleAppCrossRefs(refs: List<ScheduleAppCrossRef>)

    @Transaction
    suspend fun saveScheduleWithApps(
        schedule: ScheduleEntity,
        packageNames: Set<String>
    ): Long {
        val savedId = if (schedule.id == 0L) {
            insertSchedule(schedule)
        } else {
            updateSchedule(schedule)
            clearAppsForSchedule(schedule.id)
            schedule.id
        }
        if (packageNames.isNotEmpty()) {
            val crossRefs = packageNames.map { pkg ->
                ScheduleAppCrossRef(scheduleId = savedId, packageName = pkg)
            }
            insertScheduleAppCrossRefs(crossRefs)
        }
        return savedId
    }
}
