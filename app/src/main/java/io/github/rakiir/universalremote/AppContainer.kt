package io.github.rakiir.universalremote

import android.content.Context
import io.github.rakiir.universalremote.backup.BackupManager
import io.github.rakiir.universalremote.control.CommandSender
import io.github.rakiir.universalremote.core.net.LocalHttpClient
import io.github.rakiir.universalremote.core.protocol.ControllerFactory
import io.github.rakiir.universalremote.core.protocol.DemoController
import io.github.rakiir.universalremote.data.AppDatabase
import io.github.rakiir.universalremote.data.AppPreferences
import io.github.rakiir.universalremote.data.CatalogRepository
import io.github.rakiir.universalremote.discovery.LocalDiscovery
import io.github.rakiir.universalremote.security.CredentialStore

/** Manual dependency wiring: no DI framework, no reflection, nothing hidden. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database = AppDatabase.create(appContext)
    val preferences = AppPreferences(appContext)
    val catalog = CatalogRepository(appContext, database, preferences)
    val credentials = CredentialStore(database.credentials())
    val httpClient = LocalHttpClient()
    val demoController = DemoController()
    val commandSender = CommandSender(database, credentials, ControllerFactory(httpClient, demoController))
    val discovery = LocalDiscovery(appContext, httpClient)
    val backup = BackupManager(database, preferences, credentials, appContext.contentResolver)
}
