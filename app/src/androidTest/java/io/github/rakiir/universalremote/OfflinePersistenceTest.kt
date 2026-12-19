package io.github.rakiir.universalremote

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rakiir.universalremote.backup.BackupManager
import io.github.rakiir.universalremote.core.backup.BackupCodec
import io.github.rakiir.universalremote.data.ActivityEntity
import io.github.rakiir.universalremote.data.ActivityStepEntity
import io.github.rakiir.universalremote.data.AppDatabase
import io.github.rakiir.universalremote.data.AppPreferences
import io.github.rakiir.universalremote.data.CatalogRepository
import io.github.rakiir.universalremote.data.DeviceCommandEntity
import io.github.rakiir.universalremote.data.DeviceEntity
import io.github.rakiir.universalremote.data.RemoteButtonEntity
import io.github.rakiir.universalremote.data.RemoteLayoutEntity
import io.github.rakiir.universalremote.security.CredentialStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Offline-first scenarios from the architecture spec, run on a device or
 * emulator. CI runs these with Wi-Fi and mobile data switched off.
 */
@RunWith(AndroidJUnit4::class)
class OfflinePersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "offline-test.db"
    private lateinit var db: AppDatabase

    private fun open() = Room.databaseBuilder(context, AppDatabase::class.java, dbName).build()

    @Before fun setUp() {
        context.deleteDatabase(dbName)
        db = open()
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private val tv = DeviceEntity("tv", "TV", "tv", "roku-ecp", "roku", "roku-tv", "192.168.1.20", 8060)
    private val amp = DeviceEntity("amp", "Amp", "audio", "generic-http", "generic", "custom-http", "192.168.1.30", 80)

    private suspend fun seedUserData() {
        db.devices().upsertAll(listOf(tv, amp))
        db.devices().upsertCommand(DeviceCommandEntity("c1", "amp", "Power", "POST /power"))
        db.remotes().upsertLayout(RemoteLayoutEntity("r1", "Movie night", deviceId = "tv"))
        db.remotes().upsertButtons(listOf(
            RemoteButtonEntity("b1", "r1", 0, "Home", "tv", "Home"),
            RemoteButtonEntity("b2", "r1", 1, "Amp power", "amp", "POST /power"),
        ))
        db.activities().upsertActivity(ActivityEntity("a1", "Watch TV"))
        db.activities().upsertSteps(listOf(
            ActivityStepEntity("s1", "a1", 0, "amp", "Power", "POST /power", 500),
            ActivityStepEntity("s2", "a1", 1, "tv", "Home", "Home"),
        ))
    }

    @Test fun configurationSurvivesRestart() = runTest {
        seedUserData()
        db.close()
        db = open() // simulates the app process being restarted
        assertEquals(2, db.devices().all().size)
        assertEquals(2, db.remotes().allButtons().size)
        assertEquals(2, db.activities().steps("a1").size)
    }

    @Test fun deletingADeviceKeepsUnrelatedConfiguration() = runTest {
        seedUserData()
        CredentialStore(db.credentials()).put("tv", "secret-token")
        db.devices().delete("tv")

        assertNull(db.devices().get("tv"))
        assertNull(db.credentials().get("tv"))
        // The other device and its own commands are untouched.
        assertNotNull(db.devices().get("amp"))
        assertEquals(1, db.devices().allCommands().size)
        // Remote and activity still exist; only the reference to the deleted device is cleared.
        assertEquals(listOf("r1"), db.remotes().allLayouts().map { it.id })
        assertEquals(null, db.remotes().allLayouts().single().deviceId)
        assertEquals(listOf(null, "amp"), db.remotes().allButtons().sortedBy { it.position }.map { it.deviceId })
        assertEquals(listOf("amp", null), db.activities().steps("a1").map { it.deviceId })
    }

    @Test fun upsertDoesNotCascade() = runTest {
        seedUserData()
        db.devices().upsert(amp.copy(name = "Receiver"))
        assertEquals("Receiver", db.devices().get("amp")!!.name)
        assertEquals(1, db.devices().allCommands().size)
        assertEquals("amp", db.activities().steps("a1").first().deviceId)
    }

    @Test fun bundledCatalogLoadsWithoutNetwork() = runTest {
        val prefs = AppPreferences(context)
        prefs.setInstalledCatalogVersion(-1)
        val catalog = CatalogRepository(context, db, prefs)
        catalog.ensureSeeded()
        assertTrue(catalog.manufacturers.first().any { it.id == "roku" })
        assertTrue(catalog.discoveryTargets().any { it.value == "roku:ecp" })
    }

    @Test fun credentialsAreEncryptedAtRest() = runTest {
        db.devices().upsert(amp)
        val store = CredentialStore(db.credentials())
        store.put("amp", "Bearer abc123")
        val raw = db.credentials().get("amp")!!
        assertFalse(String(raw.ciphertext, Charsets.ISO_8859_1).contains("abc123"))
        assertEquals("Bearer abc123", store.get("amp"))
    }

    @Test fun exportAndImportRoundTrip() = runTest {
        seedUserData()
        val credentials = CredentialStore(db.credentials())
        credentials.put("amp", "Bearer abc123")
        val manager = BackupManager(db, AppPreferences(context), credentials, context.contentResolver)
        val plain = BackupCodec.encode(manager.buildDocument())
        assertFalse(plain.contains("abc123"))

        val document = BackupCodec.decode(BackupCodec.encode(manager.buildDocument("backup-password".toCharArray())))
        db.clearAllTables()
        val summary = manager.import(document, "backup-password".toCharArray())
        assertEquals(2, summary.devices)
        assertEquals(1, summary.credentials)
        assertEquals("Bearer abc123", credentials.get("amp"))
        assertEquals(2, db.activities().steps("a1").size)
    }
}
