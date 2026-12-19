package io.github.rakiir.universalremote.backup

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import io.github.rakiir.universalremote.BuildConfig
import io.github.rakiir.universalremote.core.backup.ActivityBackup
import io.github.rakiir.universalremote.core.backup.ActivityStepBackup
import io.github.rakiir.universalremote.core.backup.BackupCodec
import io.github.rakiir.universalremote.core.backup.BackupDocument
import io.github.rakiir.universalremote.core.backup.CommandBackup
import io.github.rakiir.universalremote.core.backup.DeviceBackup
import io.github.rakiir.universalremote.core.backup.RemoteButtonBackup
import io.github.rakiir.universalremote.core.backup.RemoteLayoutBackup
import io.github.rakiir.universalremote.data.ActivityEntity
import io.github.rakiir.universalremote.data.ActivityStepEntity
import io.github.rakiir.universalremote.data.AppDatabase
import io.github.rakiir.universalremote.data.AppPreferences
import io.github.rakiir.universalremote.data.DeviceCommandEntity
import io.github.rakiir.universalremote.data.DeviceEntity
import io.github.rakiir.universalremote.data.RemoteButtonEntity
import io.github.rakiir.universalremote.data.RemoteLayoutEntity
import io.github.rakiir.universalremote.security.CredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ImportSummary(
    val devices: Int,
    val remotes: Int,
    val activities: Int,
    val credentials: Int,
    val credentialsSkipped: Boolean,
)

/**
 * Export and import through the Storage Access Framework: the user picks
 * the file location, the app never chooses a destination and never uploads.
 * Credentials are left out unless the user opts in and sets a password.
 */
class BackupManager(
    private val db: AppDatabase,
    private val preferences: AppPreferences,
    private val credentials: CredentialStore,
    private val resolver: ContentResolver,
) {
    suspend fun buildDocument(includeCredentialsWithPassword: CharArray? = null): BackupDocument {
        val commands = db.devices().allCommands().groupBy { it.deviceId }
        val buttons = db.remotes().allButtons().groupBy { it.layoutId }
        val steps = db.activities().allSteps().groupBy { it.activityId }
        return BackupDocument(
            createdAtEpochMillis = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            devices = db.devices().all().map { d ->
                DeviceBackup(
                    d.id, d.name, d.categoryId, d.protocolId, d.manufacturerId, d.modelId, d.host, d.port,
                    d.useTls, d.favorite, commands[d.id].orEmpty().map { CommandBackup(it.id, it.label, it.payload) },
                )
            },
            remotes = db.remotes().allLayouts().map { l ->
                RemoteLayoutBackup(l.id, l.name, l.deviceId, l.columns, l.favorite,
                    buttons[l.id].orEmpty().map { RemoteButtonBackup(it.id, it.position, it.label, it.deviceId, it.commandPayload) })
            },
            activities = db.activities().allActivities().map { a ->
                ActivityBackup(a.id, a.name, a.favorite,
                    steps[a.id].orEmpty().map {
                        ActivityStepBackup(it.id, it.position, it.deviceId, it.label, it.commandPayload, it.delayMillis)
                    })
            },
            preferences = preferences.exportForBackup(),
            encryptedCredentials = includeCredentialsWithPassword?.let { password ->
                credentials.all().takeIf { it.isNotEmpty() }?.let { BackupCodec.encryptCredentials(it, password) }
            },
        )
    }

    suspend fun export(uri: Uri, includeCredentialsWithPassword: CharArray? = null) = withContext(Dispatchers.IO) {
        val text = BackupCodec.encode(buildDocument(includeCredentialsWithPassword))
        resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
            ?: error("Could not open the chosen file")
    }

    suspend fun readDocument(uri: Uri): BackupDocument = withContext(Dispatchers.IO) {
        val text = resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("Could not open the chosen file")
        BackupCodec.decode(text)
    }

    /**
     * Merges a backup into the current configuration. Items are matched by id
     * and updated in place; nothing that is not in the backup is deleted.
     */
    suspend fun import(document: BackupDocument, password: CharArray?): ImportSummary = withContext(Dispatchers.IO) {
        val secrets = document.encryptedCredentials?.let { payload ->
            password?.let { BackupCodec.decryptCredentials(payload, it) }
        }
        db.withTransaction {
            db.devices().upsertAll(document.devices.map {
                DeviceEntity(it.id, it.name, it.categoryId, it.protocolId, it.manufacturerId, it.modelId,
                    it.host, it.port, it.useTls, it.favorite)
            })
            db.devices().upsertCommands(document.devices.flatMap { d ->
                d.commands.map { DeviceCommandEntity(it.id, d.id, it.label, it.payload) }
            })
            val knownDevices = db.devices().all().map { it.id }.toSet()
            fun ref(id: String?) = id?.takeIf { it in knownDevices }
            db.remotes().upsertLayouts(document.remotes.map {
                RemoteLayoutEntity(it.id, it.name, ref(it.deviceId), it.columns.coerceIn(1, 6), it.favorite)
            })
            db.remotes().upsertButtons(document.remotes.flatMap { l ->
                l.buttons.map { RemoteButtonEntity(it.id, l.id, it.position, it.label, ref(it.deviceId), it.commandPayload) }
            })
            db.activities().upsertActivities(document.activities.map { ActivityEntity(it.id, it.name, it.favorite) })
            db.activities().upsertSteps(document.activities.flatMap { a ->
                a.steps.map {
                    ActivityStepEntity(it.id, a.id, it.position, ref(it.deviceId), it.label, it.commandPayload,
                        it.delayMillis.coerceIn(0, 60_000))
                }
            })
        }
        secrets?.forEach { (deviceId, secret) -> if (db.devices().get(deviceId) != null) credentials.put(deviceId, secret) }
        preferences.importFromBackup(document.preferences)
        ImportSummary(
            devices = document.devices.size,
            remotes = document.remotes.size,
            activities = document.activities.size,
            credentials = secrets?.size ?: 0,
            credentialsSkipped = document.encryptedCredentials != null && secrets == null,
        )
    }
}
