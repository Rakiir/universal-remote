package io.github.rakiir.universalremote.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.rakiir.universalremote.AppContainer
import io.github.rakiir.universalremote.UniversalRemoteApp
import io.github.rakiir.universalremote.core.backup.BackupDocument
import io.github.rakiir.universalremote.core.backup.PasswordCrypto
import io.github.rakiir.universalremote.core.discovery.DiscoveredDevice
import io.github.rakiir.universalremote.core.net.LocalNetworkPolicy
import io.github.rakiir.universalremote.core.protocol.CommandResult
import io.github.rakiir.universalremote.core.protocol.Protocols
import io.github.rakiir.universalremote.data.ActivityEntity
import io.github.rakiir.universalremote.data.ActivityStepEntity
import io.github.rakiir.universalremote.data.DeviceCommandEntity
import io.github.rakiir.universalremote.data.DeviceEntity
import io.github.rakiir.universalremote.data.RemoteButtonEntity
import io.github.rakiir.universalremote.data.RemoteLayoutEntity
import io.github.rakiir.universalremote.data.ThemeMode
import io.github.rakiir.universalremote.data.UserSettings
import io.github.rakiir.universalremote.diagnostics.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** One command a device can receive, from the bundled catalog or added by the user. */
data class DeviceCommand(val id: String, val label: String, val payload: String, val custom: Boolean)

class AppViewModel(private val c: AppContainer) : ViewModel() {

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val settings = c.preferences.settings.state(UserSettings())
    val devices = c.database.devices().observeAll().state(emptyList())
    val remotes = c.database.remotes().observeLayouts().state(emptyList())
    val activities = c.database.activities().observeActivities().state(emptyList())
    val manufacturers = c.catalog.manufacturers.state(emptyList())
    val models = c.catalog.models.state(emptyList())
    val protocols = c.catalog.protocols.state(emptyList())
    val categories = c.catalog.categories.state(emptyList())

    private val _messages = MutableStateFlow<String?>(null)
    val messages: StateFlow<String?> = _messages.asStateFlow()
    fun messageShown() { _messages.value = null }
    private fun say(text: String) { _messages.value = text }

    init {
        viewModelScope.launch {
            runCatching { c.catalog.ensureSeeded() }.onFailure { AppLog.w("Catalog could not be loaded", it) }
            if (!c.preferences.settings.first().demoDeviceCreated && c.database.devices().all().isEmpty()) {
                c.database.devices().upsert(
                    DeviceEntity(UUID.randomUUID().toString(), "Demo TV", "tv", Protocols.DEMO, "demo", "demo-tv"),
                )
            }
            c.preferences.setDemoDeviceCreated()
        }
    }

    // ---- Devices --------------------------------------------------------

    fun device(id: String) = c.database.devices().observe(id)

    /** Catalog commands for the device's model followed by the user's own commands. */
    fun commandsFor(device: DeviceEntity): Flow<List<DeviceCommand>> = kotlinx.coroutines.flow.flow {
        val setId = device.manufacturerId?.let { m -> device.modelId?.let { c.catalog.model(m, it) } }?.commandSetId
        val catalogFlow = setId?.let { c.catalog.commands(it) } ?: flowOf(emptyList())
        kotlinx.coroutines.flow.combine(catalogFlow, c.database.devices().observeCommands(device.id)) { cat, custom ->
            cat.map { DeviceCommand(it.id, it.label, it.payload, custom = false) } +
                custom.map { DeviceCommand(it.id, it.label, it.payload, custom = true) }
        }.collect { emit(it) }
    }

    fun saveDevice(device: DeviceEntity, credential: String?, onSaved: (String) -> Unit) = viewModelScope.launch {
        val problem = validate(device)
        if (problem != null) { say(problem); return@launch }
        c.database.devices().upsert(device)
        when {
            credential == null -> Unit
            credential.isEmpty() -> c.credentials.remove(device.id)
            else -> c.credentials.put(device.id, credential)
        }
        onSaved(device.id)
    }

    private suspend fun validate(device: DeviceEntity): String? {
        if (device.name.isBlank()) return "Give the device a name"
        if (device.protocolId == Protocols.DEMO) return null
        val host = device.host?.trim().orEmpty()
        if (host.isEmpty()) return "Enter the device's IP address or local host name"
        if (!LocalNetworkPolicy.isIpLiteral(host) && !LocalNetworkPolicy.isLocalHostname(host)) {
            return "Only local addresses are allowed (for example 192.168.1.20 or tv.local)"
        }
        if (LocalNetworkPolicy.isIpLiteral(host) &&
            runCatching { LocalNetworkPolicy.requireLocal(host) }.isFailure
        ) return "$host is not a local-network address"
        if (device.port == null || device.port !in 1..65535) return "Enter a port between 1 and 65535"
        if (c.catalog.protocol(device.protocolId) == null) return "Unknown protocol"
        return null
    }

    fun hasCredential(deviceId: String, onResult: (Boolean) -> Unit) =
        viewModelScope.launch { onResult(c.credentials.has(deviceId)) }

    fun toggleFavorite(device: DeviceEntity) = viewModelScope.launch {
        c.database.devices().upsert(device.copy(favorite = !device.favorite))
    }

    fun deleteDevice(id: String) = viewModelScope.launch {
        c.database.devices().delete(id)
        say("Device deleted. Remotes and activities that used it were kept.")
    }

    fun addCustomCommand(deviceId: String, label: String, payload: String) = viewModelScope.launch {
        if (label.isBlank() || payload.isBlank()) { say("Enter a name and a command"); return@launch }
        c.database.devices().upsertCommand(DeviceCommandEntity(UUID.randomUUID().toString(), deviceId, label.trim(), payload.trim()))
    }

    fun deleteCustomCommand(id: String) = viewModelScope.launch { c.database.devices().deleteCommand(id) }

    fun send(device: DeviceEntity, payload: String) = viewModelScope.launch {
        report(c.commandSender.send(device, payload))
    }

    fun send(deviceId: String?, payload: String) = viewModelScope.launch {
        report(c.commandSender.send(deviceId, payload))
    }

    private fun report(result: CommandResult) {
        if (result is CommandResult.Failure) say(result.reason)
    }

    // ---- Discovery ------------------------------------------------------

    private val _discovered = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discovered: StateFlow<List<DiscoveredDevice>> = _discovered.asStateFlow()
    private val _discovering = MutableStateFlow(false)
    val discovering: StateFlow<Boolean> = _discovering.asStateFlow()
    private var discoveryJob: Job? = null

    fun isOnLocalNetwork() = c.discovery.isOnLocalNetwork()

    fun startDiscovery() {
        discoveryJob?.cancel()
        _discovered.value = emptyList()
        discoveryJob = viewModelScope.launch {
            _discovering.value = true
            try {
                c.discovery.discover(c.catalog.discoveryTargets()).collect { found ->
                    if (_discovered.value.none { it.key == found.key }) _discovered.value = _discovered.value + found
                }
            } catch (e: Exception) {
                AppLog.w("Discovery stopped", e)
            } finally {
                _discovering.value = false
            }
        }
    }

    fun stopDiscovery() { discoveryJob?.cancel() }

    // ---- Custom remotes ---------------------------------------------------

    fun layout(id: String) = c.database.remotes().observeLayout(id)
    fun buttons(layoutId: String) = c.database.remotes().observeButtons(layoutId)

    fun createRemote(name: String, onCreated: (String) -> Unit) = viewModelScope.launch {
        val id = UUID.randomUUID().toString()
        c.database.remotes().upsertLayout(RemoteLayoutEntity(id, name.ifBlank { "My remote" }))
        onCreated(id)
    }

    fun updateRemote(layout: RemoteLayoutEntity) = viewModelScope.launch { c.database.remotes().upsertLayout(layout) }
    fun deleteRemote(id: String) = viewModelScope.launch { c.database.remotes().deleteLayout(id) }

    fun addButton(layoutId: String, position: Int, device: DeviceEntity, command: DeviceCommand) = viewModelScope.launch {
        c.database.remotes().upsertButton(
            RemoteButtonEntity(UUID.randomUUID().toString(), layoutId, position, command.label, device.id, command.payload),
        )
    }

    fun deleteButton(id: String) = viewModelScope.launch { c.database.remotes().deleteButton(id) }

    // ---- Activities -------------------------------------------------------

    fun activity(id: String) = c.database.activities().observeActivity(id)
    fun steps(activityId: String) = c.database.activities().observeSteps(activityId)

    fun createActivity(name: String, onCreated: (String) -> Unit) = viewModelScope.launch {
        val id = UUID.randomUUID().toString()
        c.database.activities().upsertActivity(ActivityEntity(id, name.ifBlank { "My activity" }))
        onCreated(id)
    }

    fun updateActivity(activity: ActivityEntity) = viewModelScope.launch { c.database.activities().upsertActivity(activity) }
    fun deleteActivity(id: String) = viewModelScope.launch { c.database.activities().deleteActivity(id) }

    fun addStep(activityId: String, position: Int, device: DeviceEntity, command: DeviceCommand, delayMillis: Long) =
        viewModelScope.launch {
            c.database.activities().upsertStep(
                ActivityStepEntity(UUID.randomUUID().toString(), activityId, position, device.id, command.label,
                    command.payload, delayMillis.coerceIn(0, 60_000)),
            )
        }

    fun deleteStep(id: String) = viewModelScope.launch { c.database.activities().deleteStep(id) }

    fun runActivity(activityId: String) = viewModelScope.launch {
        val results = c.commandSender.run(c.database.activities().steps(activityId))
        val failed = results.count { it.second is CommandResult.Failure }
        say(if (failed == 0) "Activity finished" else "$failed of ${results.size} steps failed")
    }

    // ---- Settings, backup and restore -----------------------------------

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { c.preferences.setThemeMode(mode) }
    fun setHaptics(on: Boolean) = viewModelScope.launch { c.preferences.setHapticFeedback(on) }

    fun export(uri: Uri, password: String?) = viewModelScope.launch {
        if (password != null && password.length < PasswordCrypto.MIN_PASSWORD_LENGTH) {
            say("The backup password needs at least ${PasswordCrypto.MIN_PASSWORD_LENGTH} characters"); return@launch
        }
        runCatching { c.backup.export(uri, password?.toCharArray()) }
            .onSuccess { say(if (password != null) "Exported with encrypted credentials" else "Exported (credentials not included)") }
            .onFailure { AppLog.w("Export failed", it); say("Export failed: ${it.message}") }
    }

    private val _pendingImport = MutableStateFlow<BackupDocument?>(null)
    val pendingImport: StateFlow<BackupDocument?> = _pendingImport.asStateFlow()

    fun readImport(uri: Uri) = viewModelScope.launch {
        runCatching { c.backup.readDocument(uri) }
            .onSuccess { _pendingImport.value = it }
            .onFailure { say(it.message ?: "Could not read the backup") }
    }

    fun cancelImport() { _pendingImport.value = null }

    fun confirmImport(password: String?) = viewModelScope.launch {
        val document = _pendingImport.value ?: return@launch
        runCatching { c.backup.import(document, password?.toCharArray()) }
            .onSuccess {
                _pendingImport.value = null
                say(buildString {
                    append("Imported ${it.devices} devices, ${it.remotes} remotes, ${it.activities} activities")
                    if (it.credentials > 0) append(" and ${it.credentials} credentials")
                    if (it.credentialsSkipped) append(". Credentials were skipped (no password)")
                })
            }
            .onFailure { say(it.message ?: "Import failed") }
    }

    fun exportDiagnostics(uri: Uri, resolver: android.content.ContentResolver) = viewModelScope.launch {
        runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                resolver.openOutputStream(uri, "wt")?.use { it.write(AppLog.snapshot().toByteArray()) }
            }
        }.onSuccess { say("Diagnostics saved") }.onFailure { say("Could not save diagnostics") }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as UniversalRemoteApp
                AppViewModel(app.container)
            }
        }
    }
}
