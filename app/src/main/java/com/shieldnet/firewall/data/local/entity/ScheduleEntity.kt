package com.shieldnet.firewall.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    /**
     * 7-bit day-of-week bitmask:
     * Sunday = 1 shl 0 (1), Monday = 1 shl 1 (2), Tuesday = 1 shl 2 (4),
     * Wednesday = 1 shl 3 (8), Thursday = 1 shl 4 (16), Friday = 1 shl 5 (32),
     * Saturday = 1 shl 6 (64). Everyday = 0x7F (127).
     */
    val daysOfWeek: Int,
    val isEnabled: Boolean = true
)
