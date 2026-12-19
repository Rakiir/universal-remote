package io.github.rakiir.universalremote.core.catalog

import kotlinx.serialization.json.Json

class CatalogValidationException(val problems: List<String>) :
    IllegalArgumentException("Invalid device catalog:\n" + problems.joinToString("\n") { "  - $it" })

object CatalogParser {
    const val SUPPORTED_SCHEMA_VERSION = 1

    private val json = Json { ignoreUnknownKeys = false }

    fun parse(text: String): DeviceCatalog {
        val catalog = json.decodeFromString(DeviceCatalog.serializer(), text)
        validate(catalog)
        return catalog
    }

    fun validate(catalog: DeviceCatalog) {
        val problems = mutableListOf<String>()
        if (catalog.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            problems += "schemaVersion ${catalog.schemaVersion} is not supported (expected $SUPPORTED_SCHEMA_VERSION)"
        }
        fun duplicates(kind: String, ids: List<String>) {
            ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
                .forEach { problems += "duplicate $kind id '$it'" }
        }
        duplicates("protocol", catalog.protocols.map { it.id })
        duplicates("category", catalog.categories.map { it.id })
        duplicates("manufacturer", catalog.manufacturers.map { it.id })
        duplicates("commandSet", catalog.commandSets.map { it.id })

        val protocolIds = catalog.protocols.map { it.id }.toSet()
        val categoryIds = catalog.categories.map { it.id }.toSet()
        val commandSetIds = catalog.commandSets.map { it.id }.toSet()

        catalog.protocols.forEach { p ->
            p.defaultPort?.let { if (it !in 1..65535) problems += "protocol '${p.id}' has invalid port $it" }
        }
        catalog.commandSets.forEach { set ->
            if (set.protocolId !in protocolIds) problems += "commandSet '${set.id}' references unknown protocol '${set.protocolId}'"
            duplicates("command in '${set.id}'", set.commands.map { it.id })
        }
        catalog.manufacturers.forEach { m ->
            duplicates("model in '${m.id}'", m.models.map { it.id })
            m.models.forEach { model ->
                val where = "model '${m.id}/${model.id}'"
                if (model.categoryId !in categoryIds) problems += "$where references unknown category '${model.categoryId}'"
                if (model.protocolIds.isEmpty()) problems += "$where lists no protocols"
                model.protocolIds.filter { it !in protocolIds }
                    .forEach { problems += "$where references unknown protocol '$it'" }
                model.commandSetId?.let { if (it !in commandSetIds) problems += "$where references unknown commandSet '$it'" }
            }
        }
        if (problems.isNotEmpty()) throw CatalogValidationException(problems)
    }
}
