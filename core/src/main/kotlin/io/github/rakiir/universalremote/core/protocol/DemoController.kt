package io.github.rakiir.universalremote.core.protocol

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * An in-app mock device. It performs no I/O at all, which makes it useful for
 * trying the app, for tests, and for checking that the UI works offline.
 */
class DemoController : DeviceController {
    private val _received = MutableStateFlow<List<String>>(emptyList())
    val received: StateFlow<List<String>> = _received.asStateFlow()

    override suspend fun send(payload: String): CommandResult {
        _received.value = (_received.value + payload).takeLast(50)
        return CommandResult.Success
    }
}
