package io.github.rakiir.universalremote.data

import android.content.Context
import io.github.rakiir.universalremote.core.catalog.CatalogParser
import io.github.rakiir.universalremote.core.catalog.DeviceCatalog
import io.github.rakiir.universalremote.discovery.DiscoveryTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads the device catalog bundled in the APK (assets/catalog/catalog.json)
 * into Room on first launch and after an app update that ships a newer
 * catalog. Nothing is ever downloaded.
 */
class CatalogRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val preferences: AppPreferences,
) {
    val manufacturers = db.catalog().observeManufacturers()
    val models = db.catalog().observeModels()
    val protocols = db.catalog().observeProtocols()
    val categories = db.catalog().observeCategories()

    fun commands(commandSetId: String) = db.catalog().observeCommands(commandSetId)
    suspend fun model(manufacturerId: String, modelId: String) = db.catalog().model(manufacturerId, modelId)
    suspend fun protocol(id: String) = db.catalog().protocol(id)

    @Volatile private var bundled: DeviceCatalog? = null

    private fun bundledCatalog(): DeviceCatalog = bundled ?: CatalogParser.parse(
        context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() },
    ).also { bundled = it }

    /** SSDP search targets and mDNS service types declared by the bundled protocols. */
    suspend fun discoveryTargets(): List<DiscoveryTarget> = withContext(Dispatchers.IO) {
        bundledCatalog().protocols.flatMap { p -> p.discovery.map { DiscoveryTarget(p.id, it.method, it.value) } }
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val catalog = bundledCatalog()
        if (preferences.installedCatalogVersion() == catalog.catalogVersion) return@withContext
        replace(catalog)
        preferences.setInstalledCatalogVersion(catalog.catalogVersion)
    }

    private suspend fun replace(catalog: DeviceCatalog) {
        db.catalog().replaceCatalog(
            protocols = catalog.protocols.map {
                CatalogProtocolEntity(it.id, it.name, it.transport.name, it.defaultPort, it.requiresCredentials,
                    it.allowsCustomCommands, it.description)
            },
            categories = catalog.categories.map { CatalogCategoryEntity(it.id, it.name) },
            manufacturers = catalog.manufacturers.map { CatalogManufacturerEntity(it.id, it.name) },
            models = catalog.manufacturers.flatMap { m ->
                m.models.map {
                    CatalogModelEntity(m.id, it.id, it.name, it.categoryId, it.protocolIds.joinToString(","),
                        it.commandSetId, it.capabilities.joinToString(","), it.notes)
                }
            },
            commands = catalog.commandSets.flatMap { set ->
                set.commands.mapIndexed { index, c ->
                    CatalogCommandEntity(set.id, c.id, index, c.label, c.payload, c.group)
                }
            },
        )
    }

    companion object {
        const val ASSET_PATH = "catalog/catalog.json"
    }
}
