package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AutomationRule::class,
        ExecutionLogEntity::class,
        NotificationRuleEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(RoomTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun automationRuleDao(): AutomationRuleDao
    abstract fun executionLogDao(): ExecutionLogDao
    abstract fun notificationRuleDao(): NotificationRuleDao

    companion object {
        // Version 1 shipped with just automation_rules. Version 3 added scheduling and two tables.
        internal val MIGRATION_1_3 = object : Migration(1, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN triggerType TEXT NOT NULL DEFAULT 'APP_OPEN_CLOSE'")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN scheduledHour INTEGER NOT NULL DEFAULT 22")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN scheduledMinute INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN autoRestoreState INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN targetBrightnessPercent INTEGER")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN enableDndOnOpen INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN targetMediaVolumePercent INTEGER")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN toggleFlashlightOnOpen INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN showFloatingBubble INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN floatingQuickReplyText TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS execution_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestamp INTEGER NOT NULL,
                        workflowName TEXT NOT NULL, actionType TEXT NOT NULL, status TEXT NOT NULL,
                        detailMessage TEXT NOT NULL, failedReasonCode TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notification_rules (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, ruleName TEXT NOT NULL,
                        sourceAppPackage TEXT NOT NULL, keywordOrRegex TEXT NOT NULL,
                        extractOtpToClipboard INTEGER NOT NULL, autoReplyEnabled INTEGER NOT NULL,
                        useGeminiSmartReply INTEGER NOT NULL, staticReplyTemplate TEXT NOT NULL,
                        isEnabled INTEGER NOT NULL, createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vpnflow_automation.db"
                )
                    .addMigrations(MIGRATION_1_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
