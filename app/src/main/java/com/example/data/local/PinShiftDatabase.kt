package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SavedLocationEntity::class,
        HistoryEntity::class,
        RouteEntity::class,
        RouteWaypointEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PinShiftDatabase : RoomDatabase() {
    abstract fun pinShiftDao(): PinShiftDao

    companion object {
        @Volatile
        private var INSTANCE: PinShiftDatabase? = null

        fun getInstance(context: Context): PinShiftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PinShiftDatabase::class.java,
                    "pinshift_local.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
