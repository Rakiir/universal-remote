package io.github.rakiir.universalremote.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The single on-device database. It is created automatically on first launch;
 * no setup, account or server is involved. Schema history is exported to
 * app/schemas so future migrations can be tested.
 */
@Database(
    entities = [
        DeviceEntity::class, DeviceCommandEntity::class,
        RemoteLayoutEntity::class, RemoteButtonEntity::class,
        ActivityEntity::class, ActivityStepEntity::class,
        CredentialEntity::class,
        CatalogProtocolEntity::class, CatalogCategoryEntity::class, CatalogManufacturerEntity::class,
        CatalogModelEntity::class, CatalogCommandEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun devices(): DeviceDao
    abstract fun remotes(): RemoteDao
    abstract fun activities(): ActivityDao
    abstract fun credentials(): CredentialDao
    abstract fun catalog(): CatalogDao

    companion object {
        const val NAME = "universal-remote.db"

        fun create(context: Context, inMemory: Boolean = false): AppDatabase {
            val builder = if (inMemory) {
                Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            } else {
                Room.databaseBuilder(context, AppDatabase::class.java, NAME)
            }
            // Room enables SQLite foreign keys because the entities declare them,
            // so the ON DELETE rules in Entities.kt are enforced.
            return builder.build()
        }
    }
}
