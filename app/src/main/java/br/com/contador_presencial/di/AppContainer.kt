package br.com.contador_presencial.di

import android.content.Context
import br.com.contador_presencial.data.local.database.AppDatabase
import br.com.contador_presencial.data.remote.NominatimClientFactory
import br.com.contador_presencial.data.remote.api.NominatimApi
import br.com.contador_presencial.data.repository.ConfiguracaoRepositoryImpl
import br.com.contador_presencial.data.repository.GeocodificacaoRepositoryImpl
import br.com.contador_presencial.data.repository.GeofenceRepositoryImpl
import br.com.contador_presencial.data.repository.HistoricoVisitasRepositoryImpl
import br.com.contador_presencial.domain.repository.ConfiguracaoRepository
import br.com.contador_presencial.domain.repository.GeocodificacaoRepository
import br.com.contador_presencial.domain.repository.GeofenceRepository
import br.com.contador_presencial.domain.repository.HistoricoVisitasRepository
import br.com.contador_presencial.geofence.AndroidGeofenceClientGateway
import br.com.contador_presencial.geofence.AndroidLocationPermissionChecker
import br.com.contador_presencial.geofence.GeofenceClientGateway
import br.com.contador_presencial.geofence.GeofenceTransitionHandler
import br.com.contador_presencial.geofence.LocationPermissionChecker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Contêiner manual de dependências compartilhadas pela aplicação.
 */
interface AppContainer {
    val configuracaoRepository: ConfiguracaoRepository
    val historicoVisitasRepository: HistoricoVisitasRepository
    val geocodificacaoRepository: GeocodificacaoRepository
    val geofenceRepository: GeofenceRepository
    val geofenceTransitionHandler: GeofenceTransitionHandler

    fun startGeofenceSynchronization()

    suspend fun syncGeofenceFromPersistedConfig()
}

class DefaultAppContainer(
    context: Context,
) : AppContainer {
    private val appContext = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncObserverJob: Job? = null

    private val database: AppDatabase by lazy {
        AppDatabase.getInstance(appContext)
    }

    private val nominatimApi: NominatimApi by lazy {
        NominatimClientFactory.createApi()
    }

    private val permissionChecker: LocationPermissionChecker by lazy {
        AndroidLocationPermissionChecker(appContext)
    }

    private val geofenceClientGateway: GeofenceClientGateway by lazy {
        AndroidGeofenceClientGateway(appContext)
    }

    override val configuracaoRepository: ConfiguracaoRepository by lazy {
        ConfiguracaoRepositoryImpl(database = database)
    }

    override val historicoVisitasRepository: HistoricoVisitasRepository by lazy {
        HistoricoVisitasRepositoryImpl(database = database)
    }

    override val geocodificacaoRepository: GeocodificacaoRepository by lazy {
        GeocodificacaoRepositoryImpl(nominatimApi = nominatimApi)
    }

    override val geofenceRepository: GeofenceRepository by lazy {
        GeofenceRepositoryImpl(
            geofenceClientGateway = geofenceClientGateway,
            permissionChecker = permissionChecker,
        )
    }

    override val geofenceTransitionHandler: GeofenceTransitionHandler by lazy {
        GeofenceTransitionHandler(
            configuracaoRepository = configuracaoRepository,
            historicoVisitasRepository = historicoVisitasRepository,
        )
    }

    override fun startGeofenceSynchronization() {
        if (syncObserverJob?.isActive == true) return
        syncObserverJob =
            applicationScope.launch {
                configuracaoRepository
                    .observeConfiguracao()
                    .distinctUntilChangedBy { config ->
                        config.endereco?.let { endereco ->
                            Triple(endereco.latitude, endereco.longitude, endereco.raioMetros)
                        }
                    }.collect { config ->
                        try {
                            geofenceRepository.syncGeofence(config.endereco)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            // O estado de erro já é publicado no GeofenceRepository.
                        }
                    }
            }
    }

    override suspend fun syncGeofenceFromPersistedConfig() {
        val endereco = configuracaoRepository.getConfiguracao().endereco
        geofenceRepository.syncGeofence(endereco)
    }
}
