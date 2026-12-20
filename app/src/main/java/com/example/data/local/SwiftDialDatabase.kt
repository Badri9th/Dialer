package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ContactRecordingRuleEntity::class,
        CallRecordingEntity::class,
        BlockedNumberEntity::class,
        SpeedDialEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class SwiftDialDatabase : RoomDatabase() {
    abstract fun contactRecordingRuleDao(): ContactRecordingRuleDao
    abstract fun callRecordingDao(): CallRecordingDao
    abstract fun blockedNumberDao(): BlockedNumberDao
    abstract fun speedDialDao(): SpeedDialDao

    companion object {
        @Volatile
        private var INSTANCE: SwiftDialDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `blocked_numbers` (
                        `normalizedNumber` TEXT NOT NULL,
                        `phoneNumber` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `blockedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`normalizedNumber`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `speed_dials` (
                        `digit` INTEGER NOT NULL,
                        `normalizedNumber` TEXT NOT NULL,
                        `phoneNumber` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`digit`)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun getInstance(context: Context): SwiftDialDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SwiftDialDatabase::class.java,
                    "swiftdial.db",
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
