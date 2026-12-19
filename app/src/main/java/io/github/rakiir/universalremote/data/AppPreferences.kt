package io.github.rakiir.universalremote.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val hapticFeedback: Boolean = true,
    /** Off by default: the app does no network activity until the user asks for it. */
    val discoverOnOpen: Boolean = false,
    val demoDeviceCreated: Boolean = false,
)

/** User preferences in Jetpack DataStore. Stored only on this device. */
class AppPreferences(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val haptics = booleanPreferencesKey("haptic_feedback")
        val discoverOnOpen = booleanPreferencesKey("discover_on_open")
        val demoCreated = booleanPreferencesKey("demo_device_created")
        val catalogVersion = intPreferencesKey("installed_catalog_version")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            hapticFeedback = p[Keys.haptics] ?: true,
            discoverOnOpen = p[Keys.discoverOnOpen] ?: false,
            demoDeviceCreated = p[Keys.demoCreated] ?: false,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.theme] = mode.name }
    suspend fun setHapticFeedback(on: Boolean) = context.dataStore.edit { it[Keys.haptics] = on }
    suspend fun setDiscoverOnOpen(on: Boolean) = context.dataStore.edit { it[Keys.discoverOnOpen] = on }
    suspend fun setDemoDeviceCreated() = context.dataStore.edit { it[Keys.demoCreated] = true }

    suspend fun installedCatalogVersion(): Int? = context.dataStore.data.first()[Keys.catalogVersion]
    suspend fun setInstalledCatalogVersion(v: Int) = context.dataStore.edit { it[Keys.catalogVersion] = v }

    /** User-facing preferences only, as strings, for the portable backup file. */
    suspend fun exportForBackup(): Map<String, String> {
        val s = settings.first()
        return mapOf(
            "theme_mode" to s.themeMode.name,
            "haptic_feedback" to s.hapticFeedback.toString(),
            "discover_on_open" to s.discoverOnOpen.toString(),
        )
    }

    suspend fun importFromBackup(values: Map<String, String>) {
        values["theme_mode"]?.let { v -> runCatching { ThemeMode.valueOf(v) }.getOrNull()?.let { setThemeMode(it) } }
        values["haptic_feedback"]?.toBooleanStrictOrNull()?.let { setHapticFeedback(it) }
        values["discover_on_open"]?.toBooleanStrictOrNull()?.let { setDiscoverOnOpen(it) }
    }
}
