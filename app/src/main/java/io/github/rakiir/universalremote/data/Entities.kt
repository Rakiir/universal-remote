package io.github.rakiir.universalremote.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ---- User configuration -------------------------------------------------
// Ids are random UUID strings so backups from several phones can be merged.
// Foreign keys are chosen so that deleting a device only removes what belongs
// to it (its own commands and credential). Remotes and activities that merely
// reference the device keep existing; the reference becomes null and the UI
// shows the button or step as "device missing".

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String,
    val protocolId: String,
    val manufacturerId: String? = null,
    val modelId: String? = null,
    val host: String? = null,
    val port: Int? = null,
    val useTls: Boolean = false,
    val favorite: Boolean = false,
    /** Locally cached metadata from discovery; never sent anywhere. */
    val discoveredName: String? = null,
    val discoveredModel: String? = null,
    val lastSeenAtEpochMillis: Long? = null,
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "device_commands",
    foreignKeys = [ForeignKey(DeviceEntity::class, ["id"], ["deviceId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("deviceId")],
)
data class DeviceCommandEntity(
    @PrimaryKey val id: String,
    val deviceId: String,
    val label: String,
    val payload: String,
)

@Entity(
    tableName = "remote_layouts",
    foreignKeys = [ForeignKey(DeviceEntity::class, ["id"], ["deviceId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("deviceId")],
)
data class RemoteLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val deviceId: String? = null,
    val columns: Int = 3,
    val favorite: Boolean = false,
)

@Entity(
    tableName = "remote_buttons",
    foreignKeys = [
        ForeignKey(RemoteLayoutEntity::class, ["id"], ["layoutId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(DeviceEntity::class, ["id"], ["deviceId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("layoutId"), Index("deviceId")],
)
data class RemoteButtonEntity(
    @PrimaryKey val id: String,
    val layoutId: String,
    val position: Int,
    val label: String,
    val deviceId: String?,
    val commandPayload: String,
)

@Entity(tableName = "activities")
data class ActivityEntity(
    @PrimaryKey val id: String,
    val name: String,
    val favorite: Boolean = false,
)

@Entity(
    tableName = "activity_steps",
    foreignKeys = [
        ForeignKey(ActivityEntity::class, ["id"], ["activityId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(DeviceEntity::class, ["id"], ["deviceId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("activityId"), Index("deviceId")],
)
data class ActivityStepEntity(
    @PrimaryKey val id: String,
    val activityId: String,
    val position: Int,
    val deviceId: String?,
    val label: String,
    val commandPayload: String,
    val delayMillis: Long = 0,
)

/** A device secret encrypted with a non-exportable Android Keystore key. */
@Entity(
    tableName = "credentials",
    foreignKeys = [ForeignKey(DeviceEntity::class, ["id"], ["deviceId"], onDelete = ForeignKey.CASCADE)],
)
data class CredentialEntity(
    @PrimaryKey val deviceId: String,
    val iv: ByteArray,
    val ciphertext: ByteArray,
) {
    override fun equals(other: Any?) = other is CredentialEntity && other.deviceId == deviceId &&
        other.iv.contentEquals(iv) && other.ciphertext.contentEquals(ciphertext)
    override fun hashCode() = deviceId.hashCode()
}

// ---- Bundled catalog (rebuilt from assets/catalog/catalog.json) ----------
// No foreign keys point from user tables into these, so replacing the catalog
// on an app update can never delete user configuration.

@Entity(tableName = "catalog_protocols")
data class CatalogProtocolEntity(
    @PrimaryKey val id: String,
    val name: String,
    val transport: String,
    val defaultPort: Int?,
    val requiresCredentials: Boolean,
    val allowsCustomCommands: Boolean,
    val description: String,
)

@Entity(tableName = "catalog_categories")
data class CatalogCategoryEntity(@PrimaryKey val id: String, val name: String)

@Entity(tableName = "catalog_manufacturers")
data class CatalogManufacturerEntity(@PrimaryKey val id: String, val name: String)

@Entity(tableName = "catalog_models", primaryKeys = ["manufacturerId", "id"])
data class CatalogModelEntity(
    val manufacturerId: String,
    val id: String,
    val name: String,
    val categoryId: String,
    /** Comma-separated protocol ids. */
    val protocolIds: String,
    val commandSetId: String?,
    val capabilities: String,
    val notes: String?,
)

@Entity(tableName = "catalog_commands", primaryKeys = ["commandSetId", "id"])
data class CatalogCommandEntity(
    val commandSetId: String,
    val id: String,
    val position: Int,
    val label: String,
    val payload: String,
    val commandGroup: String?,
)
