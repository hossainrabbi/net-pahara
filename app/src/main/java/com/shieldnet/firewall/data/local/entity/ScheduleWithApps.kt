package com.shieldnet.firewall.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

data class ScheduleWithApps(
    @Embedded
    val schedule: ScheduleEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "scheduleId",
        entity = ScheduleAppCrossRef::class,
        projection = ["packageName"]
    )
    val packageNames: List<String>
)
