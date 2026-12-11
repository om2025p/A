package ir.imana.messenger.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        OutboxMessage::class,
        OutboxPart::class,
        ThreadFlag::class,
        BlockedNumber::class,
        ContactNameEntity::class,
        StoredMessage::class,
        TabGroup::class,
        TabMember::class,
        TrashEntry::class,
    ],
    version = 11,
    exportSchema = true,
)
abstract class ImanaDatabase : RoomDatabase() {
    abstract fun outboxDao(): OutboxDao
    abstract fun threadFlagDao(): ThreadFlagDao
    abstract fun blockedDao(): BlockedDao
    abstract fun contactNameDao(): ContactNameDao
    abstract fun messageDao(): MessageDao
    abstract fun tabDao(): TabDao

    abstract fun trashDao(): TrashDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE outbox ADD COLUMN scheduled INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE outbox_part ADD COLUMN sentAt INTEGER")
                db.execSQL("ALTER TABLE outbox_part ADD COLUMN deliveredAt INTEGER")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `conversation_cache` (" +
                        "`threadId` INTEGER NOT NULL, " +
                        "`address` TEXT NOT NULL, " +
                        "`displayName` TEXT, " +
                        "`snippet` TEXT NOT NULL, " +
                        "`date` INTEGER NOT NULL, " +
                        "`unreadCount` INTEGER NOT NULL, " +
                        "`pinned` INTEGER NOT NULL, " +
                        "`archived` INTEGER NOT NULL, " +
                        "`blocked` INTEGER NOT NULL, " +
                        "`messageCount` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`threadId`))"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `contact_name` (" +
                        "`key` TEXT NOT NULL, `name` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`key`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cached_message` (" +
                        "`id` INTEGER NOT NULL, `threadId` INTEGER NOT NULL, `address` TEXT NOT NULL, " +
                        "`body` TEXT NOT NULL, `date` INTEGER NOT NULL, `isIncoming` INTEGER NOT NULL, " +
                        "`read` INTEGER NOT NULL, `failed` INTEGER NOT NULL, " +
                        "`subscriptionId` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `messages` (" +
                        "`id` INTEGER NOT NULL, `threadId` INTEGER NOT NULL, `address` TEXT NOT NULL, " +
                        "`body` TEXT NOT NULL, `bodyNorm` TEXT NOT NULL, `date` INTEGER NOT NULL, " +
                        "`isIncoming` INTEGER NOT NULL, `read` INTEGER NOT NULL, " +
                        "`failed` INTEGER NOT NULL, `subscriptionId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_threadId` ON `messages` (`threadId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_date` ON `messages` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_address` ON `messages` (`address`)")
                db.execSQL("DROP TABLE IF EXISTS `conversation_cache`")
                db.execSQL("DROP TABLE IF EXISTS `cached_message`")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `thread_flag` ADD COLUMN `popup` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `blocked_number` ADD COLUMN `auto` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `blocked_number` ADD COLUMN `reason` TEXT")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tab_group` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tab_member` (" +
                        "`tabId` INTEGER NOT NULL, `address` TEXT NOT NULL, PRIMARY KEY(`tabId`, `address`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tab_member_address` ON `tab_member` (`address`)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tab_member` ADD COLUMN `threadId` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `trash` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`messageId` INTEGER NOT NULL, `threadId` INTEGER NOT NULL, " +
                        "`address` TEXT NOT NULL, `body` TEXT NOT NULL, `bodyNorm` TEXT NOT NULL, " +
                        "`date` INTEGER NOT NULL, `isIncoming` INTEGER NOT NULL, " +
                        "`read` INTEGER NOT NULL, `failed` INTEGER NOT NULL, " +
                        "`subscriptionId` INTEGER NOT NULL, `deletedAt` INTEGER NOT NULL)"
                )
            }
        }

        @Volatile
        private var instance: ImanaDatabase? = null

        fun get(context: Context): ImanaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ImanaDatabase::class.java,
                    "imana.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11).build().also { instance = it }
            }
    }
}
