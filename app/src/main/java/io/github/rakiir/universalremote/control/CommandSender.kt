package io.github.rakiir.universalremote.control

import io.github.rakiir.universalremote.core.net.LocalEndpoint
import io.github.rakiir.universalremote.core.net.LocalNetworkPolicy
import io.github.rakiir.universalremote.core.net.NonLocalDestinationException
import io.github.rakiir.universalremote.core.protocol.CommandResult
import io.github.rakiir.universalremote.core.protocol.ControllerConfig
import io.github.rakiir.universalremote.core.protocol.ControllerFactory
import io.github.rakiir.universalremote.data.ActivityStepEntity
import io.github.rakiir.universalremote.data.AppDatabase
import io.github.rakiir.universalremote.data.DeviceEntity
import io.github.rakiir.universalremote.diagnostics.AppLog
import io.github.rakiir.universalremote.security.CredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Turns a stored device plus a command payload into a direct local-network request. */
class CommandSender(
    private val db: AppDatabase,
    private val credentials: CredentialStore,
    private val factory: ControllerFactory,
) {
    suspend fun send(deviceId: String?, payload: String): CommandResult {
        val device = deviceId?.let { db.devices().get(it) } ?: return CommandResult.Failure("This device no longer exists")
        return send(device, payload)
    }

    suspend fun send(device: DeviceEntity, payload: String): CommandResult = withContext(Dispatchers.IO) {
        val result = try {
            val endpoint = device.host?.let { host ->
                val port = device.port ?: return@withContext CommandResult.Failure("No port configured")
                LocalEndpoint(LocalNetworkPolicy.requireLocal(host), port, device.useTls)
            }
            factory.create(ControllerConfig(device.protocolId, endpoint, credentials.get(device.id))).send(payload)
        } catch (e: NonLocalDestinationException) {
            CommandResult.Failure("Blocked: ${device.host} is not on your local network")
        } catch (e: java.net.UnknownHostException) {
            CommandResult.Failure("Could not find ${device.host} on the local network")
        } catch (e: IllegalArgumentException) {
            CommandResult.Failure(e.message ?: "Invalid device settings")
        }
        if (result is CommandResult.Failure) AppLog.w("Command to device ${device.id} failed: ${result.reason}")
        result
    }

    /** Runs an activity's steps in order. Steps whose device was deleted are skipped and reported. */
    suspend fun run(steps: List<ActivityStepEntity>): List<Pair<ActivityStepEntity, CommandResult>> =
        steps.sortedBy { it.position }.map { step ->
            val result = send(step.deviceId, step.commandPayload)
            if (step.delayMillis > 0) delay(step.delayMillis)
            step to result
        }
}
