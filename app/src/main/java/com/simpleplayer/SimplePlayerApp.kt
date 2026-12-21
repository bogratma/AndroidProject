package com.simpleplayer

import android.app.Application
import androidx.work.Configuration
import com.simpleplayer.data.sync.CatalogWorkerFactory
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SimplePlayerApp : Application(), Configuration.Provider {
    @Inject internal lateinit var workerFactory: CatalogWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
