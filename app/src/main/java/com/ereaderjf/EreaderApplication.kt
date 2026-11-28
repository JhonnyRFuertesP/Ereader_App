package com.ereaderjf

import android.app.Application

/**
 * Application propia para construir el [AppContainer] una sola vez.
 *
 * Así la base de datos y los servicios de Readium viven lo que vive el proceso,
 * en lugar de recrearse en cada Activity o composable.
 */
class EreaderApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
