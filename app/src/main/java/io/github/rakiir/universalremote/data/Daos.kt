package io.github.rakiir.universalremote.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// @Upsert updates rows in place. OnConflictStrategy.REPLACE is never used,
// because it deletes and re-inserts the row, which would fire ON DELETE
// actions and silently clear unrelated references.

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY favorite DESC, name COLLATE NOCASE")
    fun observeAll(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE id = :id")
    fun observe(id: String): Flow<DeviceEntity?>

    @Query("SELECT * FROM devices WHERE id = :id")
    suspend fun get(id: String): DeviceEntity?

    @Query("SELECT * FROM devices")
    suspend fun all(): List<DeviceEntity>

    @Upsert suspend fun upsert(device: DeviceEntity)
    @Upsert suspend fun upsertAll(devices: List<DeviceEntity>)

    @Query("DELETE FROM devices WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM device_commands WHERE deviceId = :deviceId ORDER BY label COLLATE NOCASE")
    fun observeCommands(deviceId: String): Flow<List<DeviceCommandEntity>>

    @Query("SELECT * FROM device_commands")
    suspend fun allCommands(): List<DeviceCommandEntity>

    @Upsert suspend fun upsertCommand(command: DeviceCommandEntity)
    @Upsert suspend fun upsertCommands(commands: List<DeviceCommandEntity>)

    @Query("DELETE FROM device_commands WHERE id = :id")
    suspend fun deleteCommand(id: String)
}

@Dao
interface RemoteDao {
    @Query("SELECT * FROM remote_layouts ORDER BY favorite DESC, name COLLATE NOCASE")
    fun observeLayouts(): Flow<List<RemoteLayoutEntity>>

    @Query("SELECT * FROM remote_layouts WHERE id = :id")
    fun observeLayout(id: String): Flow<RemoteLayoutEntity?>

    @Query("SELECT * FROM remote_buttons WHERE layoutId = :layoutId ORDER BY position")
    fun observeButtons(layoutId: String): Flow<List<RemoteButtonEntity>>

    @Query("SELECT * FROM remote_layouts") suspend fun allLayouts(): List<RemoteLayoutEntity>
    @Query("SELECT * FROM remote_buttons") suspend fun allButtons(): List<RemoteButtonEntity>

    @Upsert suspend fun upsertLayout(layout: RemoteLayoutEntity)
    @Upsert suspend fun upsertLayouts(layouts: List<RemoteLayoutEntity>)
    @Upsert suspend fun upsertButton(button: RemoteButtonEntity)
    @Upsert suspend fun upsertButtons(buttons: List<RemoteButtonEntity>)

    @Query("DELETE FROM remote_layouts WHERE id = :id") suspend fun deleteLayout(id: String)
    @Query("DELETE FROM remote_buttons WHERE id = :id") suspend fun deleteButton(id: String)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activities ORDER BY favorite DESC, name COLLATE NOCASE")
    fun observeActivities(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE id = :id")
    fun observeActivity(id: String): Flow<ActivityEntity?>

    @Query("SELECT * FROM activity_steps WHERE activityId = :activityId ORDER BY position")
    fun observeSteps(activityId: String): Flow<List<ActivityStepEntity>>

    @Query("SELECT * FROM activity_steps WHERE activityId = :activityId ORDER BY position")
    suspend fun steps(activityId: String): List<ActivityStepEntity>

    @Query("SELECT * FROM activities") suspend fun allActivities(): List<ActivityEntity>
    @Query("SELECT * FROM activity_steps") suspend fun allSteps(): List<ActivityStepEntity>

    @Upsert suspend fun upsertActivity(activity: ActivityEntity)
    @Upsert suspend fun upsertActivities(activities: List<ActivityEntity>)
    @Upsert suspend fun upsertStep(step: ActivityStepEntity)
    @Upsert suspend fun upsertSteps(steps: List<ActivityStepEntity>)

    @Query("DELETE FROM activities WHERE id = :id") suspend fun deleteActivity(id: String)
    @Query("DELETE FROM activity_steps WHERE id = :id") suspend fun deleteStep(id: String)
}

@Dao
interface CredentialDao {
    @Query("SELECT * FROM credentials WHERE deviceId = :deviceId")
    suspend fun get(deviceId: String): CredentialEntity?

    @Query("SELECT * FROM credentials") suspend fun all(): List<CredentialEntity>

    @Upsert suspend fun upsert(credential: CredentialEntity)

    @Query("DELETE FROM credentials WHERE deviceId = :deviceId")
    suspend fun delete(deviceId: String)
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM catalog_manufacturers ORDER BY name COLLATE NOCASE")
    fun observeManufacturers(): Flow<List<CatalogManufacturerEntity>>

    @Query("SELECT * FROM catalog_models ORDER BY name COLLATE NOCASE")
    fun observeModels(): Flow<List<CatalogModelEntity>>

    @Query("SELECT * FROM catalog_protocols")
    fun observeProtocols(): Flow<List<CatalogProtocolEntity>>

    @Query("SELECT * FROM catalog_categories ORDER BY name COLLATE NOCASE")
    fun observeCategories(): Flow<List<CatalogCategoryEntity>>

    @Query("SELECT * FROM catalog_models WHERE manufacturerId = :manufacturerId AND id = :modelId")
    suspend fun model(manufacturerId: String, modelId: String): CatalogModelEntity?

    @Query("SELECT * FROM catalog_commands WHERE commandSetId = :commandSetId ORDER BY position")
    fun observeCommands(commandSetId: String): Flow<List<CatalogCommandEntity>>

    @Query("SELECT * FROM catalog_protocols WHERE id = :id")
    suspend fun protocol(id: String): CatalogProtocolEntity?

    @Query("DELETE FROM catalog_protocols") suspend fun clearProtocols()
    @Query("DELETE FROM catalog_categories") suspend fun clearCategories()
    @Query("DELETE FROM catalog_manufacturers") suspend fun clearManufacturers()
    @Query("DELETE FROM catalog_models") suspend fun clearModels()
    @Query("DELETE FROM catalog_commands") suspend fun clearCommands()

    @Insert suspend fun insertProtocols(items: List<CatalogProtocolEntity>)
    @Insert suspend fun insertCategories(items: List<CatalogCategoryEntity>)
    @Insert suspend fun insertManufacturers(items: List<CatalogManufacturerEntity>)
    @Insert suspend fun insertModels(items: List<CatalogModelEntity>)
    @Insert suspend fun insertCommands(items: List<CatalogCommandEntity>)

    @Transaction
    suspend fun replaceCatalog(
        protocols: List<CatalogProtocolEntity>,
        categories: List<CatalogCategoryEntity>,
        manufacturers: List<CatalogManufacturerEntity>,
        models: List<CatalogModelEntity>,
        commands: List<CatalogCommandEntity>,
    ) {
        clearCommands(); clearModels(); clearManufacturers(); clearCategories(); clearProtocols()
        insertProtocols(protocols); insertCategories(categories); insertManufacturers(manufacturers)
        insertModels(models); insertCommands(commands)
    }
}
