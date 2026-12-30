package com.shieldnet.firewall.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.shieldnet.firewall.data.local.dao.BlockedAppDao
import com.shieldnet.firewall.data.local.dao.ScheduleDao
import com.shieldnet.firewall.data.local.entity.BlockedAppEntity
import com.shieldnet.firewall.data.local.entity.ScheduleAppCrossRef
import com.shieldnet.firewall.data.local.entity.ScheduleEntity

@Database(
    entities = [
        BlockedAppEntity::class,
        ScheduleEntity::class,
        ScheduleAppCrossRef::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FirewallDatabase : RoomDatabase() {

    abstract fun blockedAppDao(): BlockedAppDao
    abstract fun scheduleDao(): ScheduleDao

    companion object {
        private const val DATABASE_NAME = "shieldnet_firewall.db"

        @Volatile
        private var INSTANCE: FirewallDatabase? = null

        fun getInstance(context: Context): FirewallDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): FirewallDatabase {
            // Use Device Protected Storage so BootReceiver can enforce firewall rules
            // immediately upon LOCKED_BOOT_COMPLETED (Direct Boot) as well as BOOT_COMPLETED.
            val appContext = context.applicationContext
            val deviceProtectedContext = appContext.createDeviceProtectedStorageContext()
            return Room.databaseBuilder(
                deviceProtectedContext,
                FirewallDatabase::class.java,
                DATABASE_NAME
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
