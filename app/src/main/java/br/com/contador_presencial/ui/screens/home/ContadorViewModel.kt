package br.com.contador_presencial.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.contador_presencial.domain.model.GeofenceStatus
import br.com.contador_presencial.domain.model.HistoricoVisitas
import br.com.contador_presencial.domain.repository.ConfiguracaoRepository
import br.com.contador_presencial.domain.repository.GeofenceRepository
import br.com.contador_presencial.domain.repository.HistoricoVisitasRepository
import br.com.contador_presencial.domain.util.DateFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContadorUiState(
    val visitCount: Int = 0,
    val lastVisitDateFormatted: String? = null,
    val geofenceStatus: GeofenceStatus = GeofenceStatus.NoCoordinates,
)

class ContadorViewModel(
    historicoVisitasRepository: HistoricoVisitasRepository,
    private val configuracaoRepository: ConfiguracaoRepository,
    private val geofenceRepository: GeofenceRepository,
) : ViewModel() {
    val uiState: StateFlow<ContadorUiState> =
        combine(
            historicoVisitasRepository.observeAll(),
            geofenceRepository.status,
        ) { visitas, geofenceStatus ->
            val uniqueVisits = visitas.distinctBy { it.dataVisita }
            val latestVisit =
                uniqueVisits.maxWithOrNull(
                    compareBy<HistoricoVisitas> { it.dataVisita }
                        .thenBy { it.registradoEmMillis },
                )
            val formattedLastVisit =
                latestVisit?.dataVisita
                    ?.takeIf { it.isNotBlank() }
                    ?.let { DateFormatters.formatIsoDateForDisplay(it) }

            ContadorUiState(
                visitCount = uniqueVisits.size,
                lastVisitDateFormatted = formattedLastVisit,
                geofenceStatus = geofenceStatus,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ContadorUiState(geofenceStatus = geofenceRepository.status.value),
        )

    fun refreshGeofence() {
        viewModelScope.launch {
            try {
                val endereco = configuracaoRepository.getConfiguracao().endereco
                geofenceRepository.syncGeofence(endereco)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // O estado de erro já é tratado e exposto pelo GeofenceRepository.
            }
        }
    }

    companion object {
        fun provideFactory(
            historicoVisitasRepository: HistoricoVisitasRepository,
            configuracaoRepository: ConfiguracaoRepository,
            geofenceRepository: GeofenceRepository,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ContadorViewModel(
                        historicoVisitasRepository = historicoVisitasRepository,
                        configuracaoRepository = configuracaoRepository,
                        geofenceRepository = geofenceRepository,
                    )
                }
            }
    }
}
