package br.com.contador_presencial.geofence

import br.com.contador_presencial.domain.model.GeofenceEnterResult
import br.com.contador_presencial.domain.repository.ConfiguracaoRepository
import br.com.contador_presencial.domain.repository.HistoricoVisitasRepository
import br.com.contador_presencial.domain.util.DateFormatters

/**
 * Processador de transições de entrada em cerca virtual, isolado de dependências Android para
 * facilitar testes unitários e garantir no máximo 1 presença contabilizada por dia.
 */
class GeofenceTransitionHandler(
    private val configuracaoRepository: ConfiguracaoRepository,
    private val historicoVisitasRepository: HistoricoVisitasRepository,
    private val currentDateProvider: () -> String = { DateFormatters.currentIsoDate() },
    private val currentTimeMillisProvider: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun handleEnterTransition(triggeringRequestIds: List<String> = emptyList()): GeofenceEnterResult {
        if (triggeringRequestIds.isNotEmpty() &&
            GeofenceConstants.WORKPLACE_GEOFENCE_ID !in triggeringRequestIds
        ) {
            return GeofenceEnterResult.Ignored
        }

        val endereco = configuracaoRepository.getConfiguracao().endereco
        if (endereco == null || endereco.latitude == null || endereco.longitude == null) {
            return GeofenceEnterResult.NoConfiguredLocation
        }

        val today = currentDateProvider()
        val nowMillis = currentTimeMillisProvider()
        val recorded =
            historicoVisitasRepository.registrarPresencaDiaria(
                enderecoId = endereco.id,
                dataVisita = today,
                registradoEmMillis = nowMillis,
            )

        return if (recorded) {
            GeofenceEnterResult.Recorded(dataVisita = today)
        } else {
            GeofenceEnterResult.AlreadyRecordedToday(dataVisita = today)
        }
    }
}
