package ir.imana.messenger.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [OutboxMessage::class, OutboxPart::class, ThreadFlag::class, BlockedNumber::class],
    version = 1,
    exportSchema = false,
)
abstract class ImanaDatabase : RoomDatabase() {
    abstract fun outboxDao(): OutboxDao
    abstract fun threadFlagDao(): ThreadFlagDao
    abstract fun blockedDao(): BlockedDao

    companion object {
        @Volatile
        private var instance: ImanaDatabase? = null

        fun get(context: Context): ImanaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ImanaDatabase::class.java,
                    "imana.db",
                ).build().also { instance = it }
            }
    }
}
