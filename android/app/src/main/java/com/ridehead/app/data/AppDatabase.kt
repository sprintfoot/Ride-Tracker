package com.ridehead.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RideEntity::class, RidePointEntity::class, BestMileEntity::class, SegmentEntity::class, SegmentEffortEntity::class, RideZoneEntity::class, BestZoneEntity::class],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun rideDao(): RideDao
    abstract fun bestMileDao(): BestMileDao
    abstract fun segmentDao(): SegmentDao
    abstract fun zoneDao(): ZoneDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        const val DB_FILE_NAME = "ridehead.db"

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_FILE_NAME
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }

        /** Closes the current connection and drops the cached instance — required
         *  before swapping the underlying database file during a restore, so the
         *  next call to get() opens the freshly-restored file instead of reusing
         *  a stale connection to the old one. */
        fun closeAndReset() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}
