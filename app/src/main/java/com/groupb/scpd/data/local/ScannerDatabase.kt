package com.groupb.scpd.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CachedEventEntity::class,
        CachedBookingEntity::class,
        PendingAttendanceEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class ScannerDatabase : RoomDatabase() {

    abstract fun scannerDao(): ScannerDao

    companion object {
        @Volatile
        private var INSTANCE: ScannerDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_events` (
                        `eventId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `startTimeMillis` INTEGER NOT NULL,
                        `endTimeMillis` INTEGER NOT NULL,
                        `points` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`eventId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `pending_attendance` ADD COLUMN `eventStartMillis` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        fun getInstance(context: Context): ScannerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScannerDatabase::class.java,
                    "scpd_scanner.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}