package dev.anxkhn.localscale

import android.app.Application
import dev.anxkhn.localscale.ble.ScaleClient
import dev.anxkhn.localscale.ble.ScaleScanner
import dev.anxkhn.localscale.data.SettingsStore
import dev.anxkhn.localscale.data.db.AppDatabase

class LocalScaleApp : Application() {
    lateinit var db: AppDatabase
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var scanner: ScaleScanner
        private set
    lateinit var scale: ScaleClient
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = AppDatabase.create(this)
        settings = SettingsStore(this)
        scanner = ScaleScanner(this)
        scale = ScaleClient(this)
    }

    companion object {
        lateinit var instance: LocalScaleApp
            private set
    }
}
