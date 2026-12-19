package io.github.rakiir.universalremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rakiir.universalremote.data.DeviceEntity

/** Two-step picker: a device, then one of its commands. Used by custom remotes and activities. */
@Composable
private fun DeviceCommandPicker(vm: AppViewModel, onPick: (DeviceEntity, DeviceCommand) -> Unit, onDismiss: () -> Unit) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    var device by remember { mutableStateOf<DeviceEntity?>(null) }
    val d = device
    if (d == null) {
        PickerDialog("Choose a device", devices, { it.name }, { device = it }, onDismiss)
    } else {
        val commands by remember(d.id) { vm.commandsFor(d) }.collectAsStateWithLifecycle(emptyList())
        PickerDialog("Choose a command", commands, { it.label }, { onPick(d, it) }, onDismiss)
    }
}

@Composable
fun RemotesScreen(vm: AppViewModel, nav: Navigator, modifier: Modifier) {
    val remotes by vm.remotes.collectAsStateWithLifecycle()
    var create by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        Button(onClick = { create = true }, modifier = Modifier.padding(12.dp)) { Text("+ New custom remote") }
        if (remotes.isEmpty()) Text("Build a remote with buttons from any of your devices.", Modifier.padding(16.dp))
        LazyColumn {
            items(remotes, key = { it.id }) { r ->
                ListItem(
                    headlineContent = { Text(r.name) },
                    trailingContent = {
                        TextButton(onClick = { vm.updateRemote(r.copy(favorite = !r.favorite)) }) { Text(if (r.favorite) "★" else "☆") }
                    },
                    modifier = Modifier.clickableRow { nav.go(Screen.EditRemote(r.id)) },
                )
            }
        }
    }
    if (create) {
        TextInputDialog("New remote", "Name", confirm = "Create",
            onConfirm = { name -> create = false; vm.createRemote(name) { nav.go(Screen.EditRemote(it)) } },
            onDismiss = { create = false })
    }
}

@Composable
fun RemoteLayoutScreen(vm: AppViewModel, nav: Navigator, layoutId: String, modifier: Modifier) {
    val layout by remember(layoutId) { vm.layout(layoutId) }.collectAsStateWithLifecycle(null)
    val buttons by remember(layoutId) { vm.buttons(layoutId) }.collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val l = layout ?: return

    Column(modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(l.name, style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { editing = !editing }) { Text(if (editing) "Done" else "Edit") }
            if (editing) {
                TextButton(onClick = { adding = true }) { Text("+ Button") }
                TextButton(onClick = { rename = true }) { Text("Rename") }
                TextButton(onClick = { vm.updateRemote(l.copy(columns = if (l.columns >= 5) 2 else l.columns + 1)) }) {
                    Text("Columns: ${l.columns}")
                }
                TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
            }
        }
        if (buttons.isEmpty()) Text("No buttons yet. Tap Edit, then + Button.")
        LazyVerticalGrid(
            columns = GridCells.Fixed(l.columns),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(buttons, key = { it.id }) { b ->
                if (editing) {
                    OutlinedButton(onClick = { vm.deleteButton(b.id) }) { Text("✕ ${b.label}", maxLines = 2) }
                } else {
                    FilledTonalButton(enabled = b.deviceId != null, onClick = { vm.send(b.deviceId, b.commandPayload) }) {
                        Text(if (b.deviceId == null) "${b.label} (device missing)" else b.label, maxLines = 2)
                    }
                }
            }
        }
    }
    if (adding) {
        DeviceCommandPicker(vm, onPick = { d, c ->
            vm.addButton(l.id, (buttons.maxOfOrNull { it.position } ?: -1) + 1, d, c); adding = false
        }, onDismiss = { adding = false })
    }
    if (rename) {
        TextInputDialog("Rename remote", "Name", initial = l.name,
            onConfirm = { vm.updateRemote(l.copy(name = it.ifBlank { l.name })); rename = false }, onDismiss = { rename = false })
    }
    if (confirmDelete) {
        ConfirmDialog("Delete ${l.name}?", "Only this remote layout is deleted. Your devices are not affected.", "Delete",
            onConfirm = { confirmDelete = false; vm.deleteRemote(l.id); nav.back() }, onDismiss = { confirmDelete = false })
    }
}

@Composable
fun ActivitiesScreen(vm: AppViewModel, nav: Navigator, modifier: Modifier) {
    val activities by vm.activities.collectAsStateWithLifecycle()
    var create by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        Button(onClick = { create = true }, modifier = Modifier.padding(12.dp)) { Text("+ New activity") }
        if (activities.isEmpty()) {
            Text("An activity runs several commands in order, like \"TV on, receiver on, switch to HDMI 1\".", Modifier.padding(16.dp))
        }
        LazyColumn {
            items(activities, key = { it.id }) { a ->
                ListItem(
                    headlineContent = { Text(a.name) },
                    trailingContent = {
                        Row {
                            TextButton(onClick = { vm.runActivity(a.id) }) { Text("Run") }
                            TextButton(onClick = { vm.updateActivity(a.copy(favorite = !a.favorite)) }) { Text(if (a.favorite) "★" else "☆") }
                        }
                    },
                    modifier = Modifier.clickableRow { nav.go(Screen.EditActivity(a.id)) },
                )
            }
        }
    }
    if (create) {
        TextInputDialog("New activity", "Name", confirm = "Create",
            onConfirm = { name -> create = false; vm.createActivity(name) { nav.go(Screen.EditActivity(it)) } },
            onDismiss = { create = false })
    }
}

@Composable
fun ActivityScreen(vm: AppViewModel, nav: Navigator, activityId: String, modifier: Modifier) {
    val activity by remember(activityId) { vm.activity(activityId) }.collectAsStateWithLifecycle(null)
    val steps by remember(activityId) { vm.steps(activityId) }.collectAsStateWithLifecycle(emptyList())
    val devices by vm.devices.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var pendingStep by remember { mutableStateOf<Pair<DeviceEntity, DeviceCommand>?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    val a = activity ?: return

    Column(modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(a.name, style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = { vm.runActivity(a.id) }, enabled = steps.isNotEmpty()) { Text("Run") }
            TextButton(onClick = { adding = true }) { Text("+ Step") }
            TextButton(onClick = { rename = true }) { Text("Rename") }
            TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(steps, key = { it.id }) { s ->
                val deviceName = devices.firstOrNull { it.id == s.deviceId }?.name ?: "device missing"
                ListItem(
                    headlineContent = { Text("${s.position + 1}. ${s.label}") },
                    supportingContent = { Text(deviceName + if (s.delayMillis > 0) " · then wait ${s.delayMillis} ms" else "") },
                    trailingContent = { TextButton(onClick = { vm.deleteStep(s.id) }) { Text("✕") } },
                )
            }
        }
    }
    if (adding) {
        DeviceCommandPicker(vm, onPick = { d, c -> pendingStep = d to c; adding = false }, onDismiss = { adding = false })
    }
    pendingStep?.let { (d, c) ->
        TextInputDialog("Wait after this step", "Milliseconds (0–60000)", initial = "500", confirm = "Add",
            onConfirm = {
                vm.addStep(a.id, (steps.maxOfOrNull { it.position } ?: -1) + 1, d, c, it.toLongOrNull() ?: 0)
                pendingStep = null
            },
            onDismiss = { pendingStep = null })
    }
    if (rename) {
        TextInputDialog("Rename activity", "Name", initial = a.name,
            onConfirm = { vm.updateActivity(a.copy(name = it.ifBlank { a.name })); rename = false }, onDismiss = { rename = false })
    }
    if (confirmDelete) {
        ConfirmDialog("Delete ${a.name}?", "Only this activity is deleted. Your devices are not affected.", "Delete",
            onConfirm = { confirmDelete = false; vm.deleteActivity(a.id); nav.back() }, onDismiss = { confirmDelete = false })
    }
}
