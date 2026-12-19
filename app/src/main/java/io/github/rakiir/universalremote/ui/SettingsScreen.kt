package io.github.rakiir.universalremote.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rakiir.universalremote.BuildConfig
import io.github.rakiir.universalremote.data.ThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(vm: AppViewModel, modifier: Modifier) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val pendingImport by vm.pendingImport.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var includeCredentials by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<String?>(null) }
    var askExportPassword by remember { mutableStateOf(false) }

    // Storage Access Framework: the user chooses where files go. No storage permission is needed.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export(uri, exportPassword)
        exportPassword = null
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readImport(uri)
    }
    val diagnosticsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.exportDiagnostics(uri, context.contentResolver)
    }
    val stamp = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    Column(modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Appearance", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(selected = settings.themeMode == mode, onClick = { vm.setTheme(mode) },
                    label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Vibrate on button press", Modifier.weight(1f))
            Switch(settings.hapticFeedback, { vm.setHaptics(it) })
        }
        HorizontalDivider()

        Text("Backup and restore", style = MaterialTheme.typography.titleMedium)
        Text(
            "There is no cloud sync. Export your devices, remotes, activities and settings to a file you choose, " +
                "and import it on this or another phone.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Include saved credentials (encrypted with a password)", Modifier.weight(1f))
            Switch(includeCredentials, { includeCredentials = it })
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            if (includeCredentials) askExportPassword = true
            else exportLauncher.launch("universal-remote-backup-$stamp.json")
        }) { Text("Export configuration") }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
            Text("Import configuration")
        }
        HorizontalDivider()

        Text("Privacy", style = MaterialTheme.typography.titleMedium)
        Text(
            "No account, no ads, no analytics, no tracking and no cloud. The app only talks directly to devices on " +
                "your local network, and refuses any internet address. Diagnostics stay on this phone unless you save them.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { diagnosticsLauncher.launch("universal-remote-diagnostics-$stamp.txt") }) {
            Text("Save diagnostics log")
        }
        HorizontalDivider()
        Text(
            "Universal Remote ${BuildConfig.VERSION_NAME} · Free software under GPL-3.0-or-later. " +
                "Source code: github.com/Rakiir/universal-remote",
            style = MaterialTheme.typography.bodySmall,
        )
    }

    if (askExportPassword) {
        TextInputDialog(
            title = "Backup password",
            label = "Password (at least 8 characters)",
            password = true,
            confirm = "Continue",
            message = "Credentials are encrypted with this password. You will need it to import them. It is not stored.",
            onConfirm = {
                askExportPassword = false
                exportPassword = it
                exportLauncher.launch("universal-remote-backup-$stamp.json")
            },
            onDismiss = { askExportPassword = false },
        )
    }
    pendingImport?.let { doc ->
        val summary = "${doc.devices.size} devices, ${doc.remotes.size} remotes, ${doc.activities.size} activities."
        if (doc.encryptedCredentials != null) {
            TextInputDialog(
                title = "Import backup",
                label = "Backup password",
                password = true,
                confirm = "Import",
                message = "$summary This backup contains encrypted credentials. Enter its password, or leave it empty to import without them.",
                onConfirm = { vm.confirmImport(it.ifEmpty { null }) },
                onDismiss = { vm.cancelImport() },
            )
        } else {
            ConfirmDialog(
                title = "Import backup",
                text = "$summary Matching items are updated; nothing else is deleted.",
                confirm = "Import",
                onConfirm = { vm.confirmImport(null) },
                onDismiss = { vm.cancelImport() },
            )
        }
    }
}
