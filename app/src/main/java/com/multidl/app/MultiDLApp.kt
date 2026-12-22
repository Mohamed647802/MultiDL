package com.multidl.app

import android.app.Application
import com.multidl.app.data.AppPreferencesRepository
import com.multidl.app.data.StorageManager
import com.multidl.app.engine.YtDlpEngine
import com.multidl.app.service.DownloadQueueManager

class AppContainer(app: Application) {
    val preferences = AppPreferencesRepository(app)
    val storageManager = StorageManager(app)
    val engine = YtDlpEngine(app)
    val queueManager = DownloadQueueManager(
        context = app,
        engine = engine,
        storageManager = storageManager,
        preferences = preferences
    )
}

class MultiDLApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
