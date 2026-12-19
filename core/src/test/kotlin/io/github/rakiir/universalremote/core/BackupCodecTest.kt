package io.github.rakiir.universalremote.core

import io.github.rakiir.universalremote.core.backup.ActivityBackup
import io.github.rakiir.universalremote.core.backup.ActivityStepBackup
import io.github.rakiir.universalremote.core.backup.BackupCodec
import io.github.rakiir.universalremote.core.backup.BackupDocument
import io.github.rakiir.universalremote.core.backup.BackupFormatException
import io.github.rakiir.universalremote.core.backup.CommandBackup
import io.github.rakiir.universalremote.core.backup.DeviceBackup
import io.github.rakiir.universalremote.core.backup.PasswordCrypto
import io.github.rakiir.universalremote.core.backup.RemoteButtonBackup
import io.github.rakiir.universalremote.core.backup.RemoteLayoutBackup
import io.github.rakiir.universalremote.core.backup.WrongPasswordException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private val document = BackupDocument(
        createdAtEpochMillis = 1_700_000_000_000,
        appVersion = "1.0.0",
        devices = listOf(
            DeviceBackup("d1", "Living room", "streaming", "roku-ecp", "roku", "roku-player", "192.168.1.20", 8060,
                favorite = true),
            DeviceBackup("d2", "Amp", "audio", "generic-http", host = "amp.local", port = 80,
                commands = listOf(CommandBackup("c1", "Power", "POST /power"))),
        ),
        remotes = listOf(RemoteLayoutBackup("r1", "Movie night", null, 3, false,
            listOf(RemoteButtonBackup("b1", 0, "Home", "d1", "Home")))),
        activities = listOf(ActivityBackup("a1", "Watch TV", true,
            listOf(ActivityStepBackup("s1", 0, "d2", "Power", "POST /power", 500)))),
        preferences = mapOf("theme" to "dark"),
    )

    @Test fun roundTripPreservesEverything() {
        val text = BackupCodec.encode(document)
        assertTrue(text.contains("\"formatVersion\": 1"))
        assertEquals(document, BackupCodec.decode(text))
    }

    @Test fun credentialsAreNeverPlaintext() {
        val secret = "hunter2-very-secret"
        val withCreds = document.copy(
            encryptedCredentials = BackupCodec.encryptCredentials(mapOf("d2" to secret), "correct horse".toCharArray()),
        )
        val text = BackupCodec.encode(withCreds)
        assertFalse(text.contains(secret))
        val decoded = BackupCodec.decode(text)
        assertEquals(mapOf("d2" to secret),
            BackupCodec.decryptCredentials(decoded.encryptedCredentials!!, "correct horse".toCharArray()))
    }

    @Test(expected = WrongPasswordException::class)
    fun wrongPasswordIsDetected() {
        val payload = PasswordCrypto.encrypt("x".toByteArray(), "password-one".toCharArray(), iterations = 10_000)
        PasswordCrypto.decrypt(payload, "password-two".toCharArray())
    }

    @Test(expected = BackupFormatException::class)
    fun newerFormatIsRejectedClearly() {
        BackupCodec.decode("""{"format":"universal-remote-backup","formatVersion":99,"createdAtEpochMillis":0,"appVersion":"9"}""")
    }

    @Test(expected = BackupFormatException::class)
    fun unrelatedJsonIsRejected() {
        BackupCodec.decode("""{"hello":"world"}""")
    }
}
