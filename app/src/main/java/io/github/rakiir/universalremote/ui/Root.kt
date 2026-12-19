package io.github.rakiir.universalremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rakiir.universalremote.core.discovery.DiscoveredDevice

enum class Tab(val title: String, val symbol: String) {
    DEVICES("Devices", "📺"), REMOTES("Remotes", "🎛"), ACTIVITIES("Activities", "▶"), SETTINGS("Settings", "⚙")
}

sealed interface Screen {
    data class Home(val tab: Tab) : Screen
    data class DeviceRemote(val deviceId: String) : Screen
    data class EditDevice(val deviceId: String? = null, val discovered: DiscoveredDevice? = null) : Screen
    data object Discover : Screen
    data class EditRemote(val layoutId: String) : Screen
    data class EditActivity(val activityId: String) : Screen
}

/** Minimal back stack; the app has few screens, so no navigation library is needed. */
class Navigator {
    val stack = mutableStateListOf<Screen>(Screen.Home(Tab.DEVICES))
    val current: Screen get() = stack.last()
    fun go(screen: Screen) { stack.add(screen) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun replace(screen: Screen) { stack[stack.lastIndex] = screen }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalRemoteRoot(vm: AppViewModel) {
    val nav = remember { Navigator() }
    val snackbar = remember { SnackbarHostState() }
    val message by vm.messages.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }
    BackHandler(enabled = nav.stack.size > 1) { nav.back() }

    val screen = nav.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titleOf(screen)) },
                navigationIcon = {
                    if (nav.stack.size > 1) TextButton(onClick = { nav.back() }) { Text("← Back") }
                },
            )
        },
        bottomBar = {
            if (screen is Screen.Home) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = screen.tab == tab,
                            onClick = { nav.replace(Screen.Home(tab)) },
                            icon = { Text(tab.symbol) },
                            label = { Text(tab.title) },
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (screen) {
            is Screen.Home -> when (screen.tab) {
                Tab.DEVICES -> DevicesScreen(vm, nav, modifier)
                Tab.REMOTES -> RemotesScreen(vm, nav, modifier)
                Tab.ACTIVITIES -> ActivitiesScreen(vm, nav, modifier)
                Tab.SETTINGS -> SettingsScreen(vm, modifier)
            }
            is Screen.DeviceRemote -> DeviceRemoteScreen(vm, nav, screen.deviceId, modifier)
            is Screen.EditDevice -> EditDeviceScreen(vm, nav, screen.deviceId, screen.discovered, modifier)
            is Screen.Discover -> DiscoverScreen(vm, nav, modifier)
            is Screen.EditRemote -> RemoteLayoutScreen(vm, nav, screen.layoutId, modifier)
            is Screen.EditActivity -> ActivityScreen(vm, nav, screen.activityId, modifier)
        }
    }
}

private fun titleOf(screen: Screen) = when (screen) {
    is Screen.Home -> screen.tab.title
    is Screen.DeviceRemote -> "Remote"
    is Screen.EditDevice -> if (screen.deviceId == null) "Add device" else "Edit device"
    Screen.Discover -> "Find devices"
    is Screen.EditRemote -> "Custom remote"
    is Screen.EditActivity -> "Activity"
}
