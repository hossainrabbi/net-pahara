package com.shieldnet.firewall.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.shieldnet.firewall.data.local.entity.BlockedAppEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedAppDao {

    @Query("SELECT * FROM blocked_apps")
    fun observeAllBlockedApps(): Flow<List<BlockedAppEntity>>

    @Query("SELECT packageName FROM blocked_apps WHERE isFixedBlocked = 1")
    fun observeFixedBlockedPackages(): Flow<List<String>>

    @Query("SELECT packageName FROM blocked_apps WHERE isFixedBlocked = 1")
    suspend fun getFixedBlockedPackagesSnapshot(): List<String>

    /** Every package the parent has ever decided on, blocked or not. */
    @Query("SELECT packageName FROM blocked_apps")
    suspend fun getDecidedPackagesSnapshot(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedApp(entity: BlockedAppEntity)

    @Query("DELETE FROM blocked_apps WHERE packageName = :packageName")
    suspend fun deleteBlockedApp(packageName: String)
}
