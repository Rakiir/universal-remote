package io.github.rakiir.universalremote

import android.app.Application
import io.github.rakiir.universalremote.diagnostics.AppLog

class UniversalRemoteApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        AppLog.i("App started (version ${BuildConfig.VERSION_NAME})")
    }
}
