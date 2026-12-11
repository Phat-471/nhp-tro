package com.roomcare.app.core.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        OrganizationEntity::class,
        UserEntity::class,
        PropertyEntity::class,
        RoomEntity::class,
        ContractEntity::class,
        MeterReadingEntity::class,
        InvoiceEntity::class,
        PaymentEntity::class,
        ServiceEntity::class,
        RoomServiceEntity::class,
        RoomMemberEntity::class,
        ExpenseEntity::class,
        MaintenanceRequestEntity::class,
        NotificationEntity::class,
        PendingSyncOpEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class RoomCareDatabase : RoomDatabase() {
    abstract fun dao(): RoomCareDao

    companion object {
        @Volatile
        private var INSTANCE: RoomCareDatabase? = null

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `services` (
                        `id` TEXT NOT NULL,
                        `organizationId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `pricingMode` TEXT NOT NULL,
                        `unitPrice` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL DEFAULT 1,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_services_organizationId_name` ON `services` (`organizationId`, `name`)"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `invoices` ADD COLUMN `serviceBreakdown` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `room_services` (
                        `id` TEXT NOT NULL,
                        `organizationId` TEXT NOT NULL,
                        `roomId` TEXT NOT NULL,
                        `serviceId` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL DEFAULT 1,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_room_services_roomId_serviceId` ON `room_services` (`roomId`, `serviceId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `room_members` (
                        `id` TEXT NOT NULL,
                        `organizationId` TEXT NOT NULL,
                        `roomId` TEXT NOT NULL,
                        `fullName` TEXT NOT NULL,
                        `phone` TEXT NOT NULL DEFAULT '',
                        `idNumber` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `expenses` (
                        `id` TEXT NOT NULL,
                        `organizationId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `billingPeriod` TEXT NOT NULL,
                        `note` TEXT NOT NULL DEFAULT '',
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `users` ADD COLUMN `permissions` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `users` ADD COLUMN `isActive` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `payments` ADD COLUMN `proofImageUri` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `maintenance_requests` (
                        `id` TEXT NOT NULL,
                        `organizationId` TEXT NOT NULL,
                        `roomId` TEXT NOT NULL,
                        `roomCode` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL DEFAULT '',
                        `status` TEXT NOT NULL DEFAULT 'pending',
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_outbox` (
                        `id` TEXT NOT NULL,
                        `organizationId` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `operation` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL,
                        `attemptCount` INTEGER NOT NULL DEFAULT 0,
                        `lastError` TEXT NOT NULL DEFAULT '',
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `organizations` ADD COLUMN `prorateMode` TEXT NOT NULL DEFAULT 'full_month'")
                db.execSQL("ALTER TABLE `maintenance_requests` ADD COLUMN `photoUrl` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): RoomCareDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RoomCareDatabase::class.java,
                    "roomcare_local.db"
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
