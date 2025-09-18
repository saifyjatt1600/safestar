package com.example.safestarr.utils

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.safestarr.dataModel.Notification

@Database(entities = [Notification::class], version = 4, exportSchema = true)
abstract class NotificationDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationDao

    companion object {
        @Volatile
        private var INSTANCE: NotificationDatabase? = null

        fun getDatabase(context: Context): NotificationDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    NotificationDatabase::class.java,
                    "notification_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration() // Add this as backup
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE notification ADD COLUMN receiverUid TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Create new table with correct schema
                database.execSQL("""
                    CREATE TABLE notification_new (
                        id TEXT PRIMARY KEY NOT NULL,
                        title TEXT NOT NULL,
                        message TEXT NOT NULL,
                        isRead INTEGER NOT NULL,
                        timestamp INTEGER NOT NULL,
                        senderUid TEXT NOT NULL,
                        receiverUid TEXT NOT NULL DEFAULT '',
                        latitude REAL,
                        longitude REAL
                    )
                """)

                // Copy data from old table, providing default value for receiverUid
                database.execSQL("""
                    INSERT INTO notification_new (id, title, message, isRead, timestamp, senderUid, receiverUid, latitude, longitude)
                    SELECT id, title, message, isRead, timestamp, senderUid, 
                           COALESCE(receiverUid, '') as receiverUid, latitude, longitude
                    FROM notification
                """)

                // Drop old table
                database.execSQL("DROP TABLE notification")

                // Rename new table
                database.execSQL("ALTER TABLE notification_new RENAME TO notification")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Future migrations if needed
            }
        }
    }
}
