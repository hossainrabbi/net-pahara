package com.shieldnet.firewall.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_apps")
data class BlockedAppEntity(
    @PrimaryKey
    val packageName: String,
    val isFixedBlocked: Boolean,
    val updatedAtEpochMillis: Long = System.currentTimeMillis()
)
