package br.com.contador_presencial

import android.app.Application
import br.com.contador_presencial.di.AppContainer
import br.com.contador_presencial.di.DefaultAppContainer

/**
 * Classe [Application] responsável por fornecer o contêiner de dependências do app
 * e iniciar a sincronização automática da cerca virtual com as coordenadas salvas.
 */
class ContadorPresencialApplication : Application() {
    val appContainer: AppContainer by lazy {
        DefaultAppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        appContainer.startGeofenceSynchronization()
    }
}
