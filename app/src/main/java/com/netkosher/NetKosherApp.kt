package com.netkosher

import android.app.Application
import com.netkosher.data.AppRepository
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager

/**
 * Application entry point. Initializes shared state.
 */
class NetKosherApp : Application() {

    val prefs: PrefsManager by lazy { PrefsManager(this) }

    val repository: AppRepository by lazy {
        AppRepository(this)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: NetKosherApp
            private set
    }
}
