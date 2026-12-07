package ir.imana.messenger.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [OutboxMessage::class, OutboxPart::class, ThreadFlag::class, BlockedNumber::class],
    version = 2,
    exportSchema = false,
)
abstract class ImanaDatabase : RoomDatabase() {
    abstract fun outboxDao(): OutboxDao
    abstract fun threadFlagDao(): ThreadFlagDao
    abstract fun blockedDao(): BlockedDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE outbox ADD COLUMN scheduled INTEGER NOT NULL DEFAULT 0")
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
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
