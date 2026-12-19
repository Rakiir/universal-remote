package io.github.rakiir.universalremote.core

import io.github.rakiir.universalremote.core.catalog.CatalogParser
import io.github.rakiir.universalremote.core.catalog.CatalogValidationException
import io.github.rakiir.universalremote.core.protocol.Protocols
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CatalogTest {
    /** The real catalog bundled in the APK must always parse and only use implemented protocols. */
    @Test fun bundledCatalogIsValid() {
        val file = listOf("../app/src/main/assets/catalog/catalog.json", "app/src/main/assets/catalog/catalog.json")
            .map(::File).first { it.exists() }
        val catalog = CatalogParser.parse(file.readText())
        assertTrue(catalog.manufacturers.isNotEmpty())
        catalog.protocols.forEach { assertTrue("${it.id} has no implementation", it.id in Protocols.IMPLEMENTED) }
    }

    @Test(expected = CatalogValidationException::class)
    fun brokenReferencesAreRejected() {
        CatalogParser.parse(
            """
            {"schemaVersion":1,"catalogVersion":1,
             "protocols":[{"id":"demo","name":"Demo","transport":"MOCK","description":"d"}],
             "categories":[{"id":"tv","name":"TV"}],
             "manufacturers":[{"id":"m","name":"M","models":[{"id":"x","name":"X","categoryId":"nope","protocolIds":["missing"]}]}],
             "commandSets":[]}
            """.trimIndent(),
        )
    }
}
