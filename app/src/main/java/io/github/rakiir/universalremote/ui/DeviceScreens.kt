package io.github.rakiir.universalremote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rakiir.universalremote.core.discovery.DiscoveredDevice
import io.github.rakiir.universalremote.core.protocol.Protocols
import io.github.rakiir.universalremote.data.CatalogModelEntity
import io.github.rakiir.universalremote.data.DeviceEntity
import java.util.UUID

@Composable
fun DevicesScreen(vm: AppViewModel, nav: Navigator, modifier: Modifier) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { nav.go(Screen.EditDevice()) }) { Text("+ Add device") }
            OutlinedButton(onClick = { nav.go(Screen.Discover) }) { Text("Find on network") }
        }
        if (devices.isEmpty()) {
            Text(
                "No devices yet. Add one by its IP address, or find devices on your Wi-Fi. " +
                    "Everything is stored on this phone only.",
                Modifier.padding(16.dp),
            )
        }
        LazyColumn {
            items(devices, key = { it.id }) { device ->
                ListItem(
                    headlineContent = { Text(device.name) },
                    supportingContent = { Text(device.host?.let { "$it:${device.port}" } ?: "No network needed") },
                    trailingContent = {
                        TextButton(onClick = { vm.toggleFavorite(device) }) { Text(if (device.favorite) "★" else "☆") }
                    },
                    modifier = Modifier.clickableRow { nav.go(Screen.DeviceRemote(device.id)) },
                )
            }
        }
    }
}

@Composable
fun DeviceRemoteScreen(vm: AppViewModel, nav: Navigator, deviceId: String, modifier: Modifier) {
    val device by remember(deviceId) { vm.device(deviceId) }.collectAsStateWithLifecycle(null)
    val settings by vm.settings.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val d = device ?: return
    val commands by remember(d.id, d.modelId) { vm.commandsFor(d) }.collectAsStateWithLifecycle(emptyList())
    var addCommand by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().padding(12.dp)) {
        Text(d.name, style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { nav.go(Screen.EditDevice(d.id)) }) { Text("Edit") }
            TextButton(onClick = { addCommand = true }) { Text("+ Command") }
            TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
        }
        if (commands.isEmpty()) {
            Text("This device has no commands yet. Add your own with \"+ Command\".", Modifier.padding(vertical = 16.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(commands, key = { (if (it.custom) "c:" else "k:") + it.id }) { command ->
                FilledTonalButton(onClick = {
                    if (settings.hapticFeedback) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.send(d, command.payload)
                }) { Text(command.label, maxLines = 2) }
            }
        }
    }

    if (addCommand) {
        CustomCommandDialog(
            protocolId = d.protocolId,
            onSave = { label, payload -> vm.addCustomCommand(d.id, label, payload); addCommand = false },
            onDismiss = { addCommand = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete ${d.name}?",
            text = "Its own commands and saved credential are removed. Custom remotes and activities that use it are kept.",
            confirm = "Delete",
            onConfirm = { confirmDelete = false; vm.deleteDevice(d.id); nav.back() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun CustomCommandDialog(protocolId: String, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var label by remember { mutableStateOf("") }
    var payload by remember { mutableStateOf("") }
    val hint = when (protocolId) {
        Protocols.GENERIC_HTTP -> "HTTP request, e.g. POST /api/power"
        Protocols.ROKU_ECP -> "Roku key name, e.g. Home or Lit_a"
        else -> "Command"
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New command") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(label, { label = it }, label = { Text("Button label") }, singleLine = true)
                OutlinedTextField(payload, { payload = it }, label = { Text(hint) })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(label, payload) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun EditDeviceScreen(vm: AppViewModel, nav: Navigator, deviceId: String?, discovered: DiscoveredDevice?, modifier: Modifier) {
    val existing by remember(deviceId) { deviceId?.let { vm.device(it) } ?: kotlinx.coroutines.flow.flowOf(null) }
        .collectAsStateWithLifecycle(null)
    val models by vm.models.collectAsStateWithLifecycle()
    val manufacturers by vm.manufacturers.collectAsStateWithLifecycle()
    val protocols by vm.protocols.collectAsStateWithLifecycle()

    var loaded by remember { mutableStateOf(deviceId == null) }
    var name by remember { mutableStateOf(discovered?.name ?: "") }
    var model by remember { mutableStateOf<CatalogModelEntity?>(null) }
    var host by remember { mutableStateOf(discovered?.address?.hostAddress ?: "") }
    var port by remember { mutableStateOf(discovered?.port?.toString() ?: "") }
    var useTls by remember { mutableStateOf(false) }
    var credential by remember { mutableStateOf("") }
    var hadCredential by remember { mutableStateOf(false) }
    var pickModel by remember { mutableStateOf(false) }

    LaunchedEffect(existing, models) {
        val e = existing
        if (!loaded && e != null && models.isNotEmpty()) {
            name = e.name; host = e.host.orEmpty(); port = e.port?.toString().orEmpty(); useTls = e.useTls
            model = models.firstOrNull { it.manufacturerId == e.manufacturerId && it.id == e.modelId }
            vm.hasCredential(e.id) { hadCredential = it }
            loaded = true
        }
        if (model == null && discovered != null) {
            model = models.firstOrNull { discovered.protocolId in it.protocolIds.split(",") }
        }
    }

    val protocolId = model?.protocolIds?.split(",")?.firstOrNull()
    val protocol = protocols.firstOrNull { it.id == protocolId }
    val needsNetwork = protocolId != null && protocolId != Protocols.DEMO

    Column(modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { pickModel = true }, modifier = Modifier.fillMaxWidth()) {
            Text(model?.let { m -> "${manufacturers.firstOrNull { it.id == m.manufacturerId }?.name ?: ""} · ${m.name}" } ?: "Choose device type")
        }
        protocol?.let { Text(it.description, style = MaterialTheme.typography.bodySmall) }
        model?.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (needsNetwork) {
            OutlinedTextField(host, { host = it.trim() }, label = { Text("IP address or local name (e.g. 192.168.1.20)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                port, { port = it.filter(Char::isDigit).take(5) },
                label = { Text("Port" + (protocol?.defaultPort?.let { " (usually $it)" } ?: "")) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(useTls, { useTls = it }); Spacer(Modifier.padding(4.dp)); Text("Use HTTPS")
            }
            if (protocolId == Protocols.GENERIC_HTTP) {
                OutlinedTextField(
                    credential, { credential = it },
                    label = { Text(if (hadCredential) "Authorization (saved; type to replace)" else "Authorization header (optional)") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Stored encrypted with a key that never leaves this phone's keystore.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            enabled = model != null,
            onClick = {
                val m = model ?: return@Button
                val device = DeviceEntity(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    name = name.trim(),
                    categoryId = m.categoryId,
                    protocolId = protocolId!!,
                    manufacturerId = m.manufacturerId,
                    modelId = m.id,
                    host = host.takeIf { needsNetwork && it.isNotBlank() },
                    port = if (needsNetwork) (port.toIntOrNull() ?: protocol?.defaultPort) else null,
                    useTls = needsNetwork && useTls,
                    favorite = existing?.favorite ?: false,
                    discoveredName = discovered?.name ?: existing?.discoveredName,
                    discoveredModel = discovered?.model ?: existing?.discoveredModel,
                    lastSeenAtEpochMillis = if (discovered != null) System.currentTimeMillis() else existing?.lastSeenAtEpochMillis,
                    createdAtEpochMillis = existing?.createdAtEpochMillis ?: System.currentTimeMillis(),
                )
                vm.saveDevice(device, credential.takeIf { it.isNotEmpty() }) { id ->
                    nav.back()
                    if (deviceId == null) nav.go(Screen.DeviceRemote(id))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save") }
    }

    if (pickModel) {
        PickerDialog(
            title = "Device type",
            items = models,
            label = { m -> m.name },
            subtitle = { m -> manufacturers.firstOrNull { it.id == m.manufacturerId }?.name },
            onPick = { m ->
                model = m
                if (port.isBlank()) protocols.firstOrNull { it.id == m.protocolIds.split(",").first() }?.defaultPort?.let { port = it.toString() }
                pickModel = false
            },
            onDismiss = { pickModel = false },
        )
    }
}

@Composable
fun DiscoverScreen(vm: AppViewModel, nav: Navigator, modifier: Modifier) {
    val found by vm.discovered.collectAsStateWithLifecycle()
    val running by vm.discovering.collectAsStateWithLifecycle()
    val onLocal = remember { vm.isOnLocalNetwork() }
    DisposableEffect(Unit) {
        if (onLocal) vm.startDiscovery()
        onDispose { vm.stopDiscovery() }
    }
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Searching only on your local network (SSDP and mDNS). Nothing is looked up online.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (!onLocal) {
            Card { Text("Connect to Wi-Fi or Ethernet to find devices. You can still add a device by its address.", Modifier.padding(16.dp)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(enabled = !running, onClick = { vm.startDiscovery() }) { Text("Search again") }
            if (running) CircularProgressIndicator(Modifier.padding(4.dp))
        }
        if (!running && found.isEmpty()) Text("No devices answered. Check that remote control over the network is enabled on the device.")
        LazyColumn {
            items(found, key = { it.key }) { d ->
                ListItem(
                    headlineContent = { Text(d.name) },
                    supportingContent = {
                        Text(listOfNotNull(d.manufacturer, d.model, "${d.address.hostAddress}:${d.port}").joinToString(" · "))
                    },
                    modifier = Modifier.clickableRow { nav.go(Screen.EditDevice(discovered = d)) },
                )
            }
        }
    }
}

fun Modifier.clickableRow(onClick: () -> Unit): Modifier = clickable(onClick = onClick)
