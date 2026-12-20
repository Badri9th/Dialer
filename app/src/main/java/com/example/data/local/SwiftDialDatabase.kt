package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ContactRecordingRuleEntity::class,
        CallRecordingEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class SwiftDialDatabase : RoomDatabase() {
    abstract fun contactRecordingRuleDao(): ContactRecordingRuleDao
    abstract fun callRecordingDao(): CallRecordingDao

    companion object {
        @Volatile
        private var INSTANCE: SwiftDialDatabase? = null

        fun getInstance(context: Context): SwiftDialDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SwiftDialDatabase::class.java,
                    "swiftdial.db",
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
