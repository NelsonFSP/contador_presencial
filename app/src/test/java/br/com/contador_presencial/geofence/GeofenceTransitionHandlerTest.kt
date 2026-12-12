package br.com.contador_presencial.geofence

import br.com.contador_presencial.domain.model.Autor
import br.com.contador_presencial.domain.model.ConfiguracaoUsuario
import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.GeofenceEnterResult
import br.com.contador_presencial.domain.model.HistoricoVisitas
import br.com.contador_presencial.domain.model.Periodicidade
import br.com.contador_presencial.domain.repository.ConfiguracaoRepository
import br.com.contador_presencial.domain.repository.HistoricoVisitasRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID
import kotlin.time.Duration

class GeofenceTransitionHandlerTest {
    @Test
    fun multipleEnterEventsOnSameDayCountAtMostOnePresence() =
        runTest {
            var currentDate = "2026-12-11"
            var currentTime = 1_000L
            val endereco =
                Endereco(
                    id = UUID.randomUUID(),
                    rua = "Rua Maracá",
                    numero = 123,
                    bairro = "Tijuca",
                    cidade = "Rio de Janeiro",
                    uf = "RJ",
                    latitude = -22.9154,
                    longitude = -43.2301,
                    raioMetros = 100f,
                )
            val configRepo =
                InMemoryConfiguracaoRepository(
                    ConfiguracaoUsuario(
                        autor = Autor(id = UUID.randomUUID(), periodicidade = Periodicidade.SEMANAL),
                        endereco = endereco,
                    ),
                )
            val visitsRepo = InMemoryHistoricoVisitasRepository()
            val handler =
                GeofenceTransitionHandler(
                    configuracaoRepository = configRepo,
                    historicoVisitasRepository = visitsRepo,
                    currentDateProvider = { currentDate },
                    currentTimeMillisProvider = { currentTime },
                )

            val firstEnter = handler.handleEnterTransition(listOf(GeofenceConstants.WORKPLACE_GEOFENCE_ID))
            currentTime = 2_000L
            val secondEnterSameDay = handler.handleEnterTransition(listOf(GeofenceConstants.WORKPLACE_GEOFENCE_ID))

            assertEquals(GeofenceEnterResult.Recorded("2026-12-11"), firstEnter)
            assertEquals(GeofenceEnterResult.AlreadyRecordedToday("2026-12-11"), secondEnterSameDay)
            assertEquals(1, visitsRepo.getAll().size)

            // No dia seguinte, uma nova entrada deve contabilizar mais 1 presença
            currentDate = "2026-12-12"
            currentTime = 86_400_000L
            val nextDayEnter = handler.handleEnterTransition(listOf(GeofenceConstants.WORKPLACE_GEOFENCE_ID))

            assertEquals(GeofenceEnterResult.Recorded("2026-12-12"), nextDayEnter)
            assertEquals(2, visitsRepo.getAll().size)
        }

    @Test
    fun enterWithoutConfiguredCoordinatesDoesNotRecordVisit() =
        runTest {
            val configRepo =
                InMemoryConfiguracaoRepository(
                    ConfiguracaoUsuario(
                        autor = Autor(id = UUID.randomUUID(), periodicidade = Periodicidade.SEMANAL),
                        endereco =
                            Endereco(
                                id = UUID.randomUUID(),
                                rua = "Rua Maracá",
                                numero = 123,
                                bairro = "Tijuca",
                                cidade = "Rio de Janeiro",
                                uf = "RJ",
                                latitude = null,
                                longitude = null,
                            ),
                    ),
                )
            val visitsRepo = InMemoryHistoricoVisitasRepository()
            val handler =
                GeofenceTransitionHandler(
                    configuracaoRepository = configRepo,
                    historicoVisitasRepository = visitsRepo,
                    currentDateProvider = { "2026-12-11" },
                )

            val result = handler.handleEnterTransition(listOf(GeofenceConstants.WORKPLACE_GEOFENCE_ID))

            assertEquals(GeofenceEnterResult.NoConfiguredLocation, result)
            assertEquals(0, visitsRepo.getAll().size)
        }

    @Test
    fun enterForUnrelatedRequestIdIsIgnored() =
        runTest {
            val configRepo = InMemoryConfiguracaoRepository(ConfiguracaoUsuario(null, null))
            val visitsRepo = InMemoryHistoricoVisitasRepository()
            val handler =
                GeofenceTransitionHandler(
                    configuracaoRepository = configRepo,
                    historicoVisitasRepository = visitsRepo,
                )

            val result = handler.handleEnterTransition(listOf("other_geofence_id"))

            assertEquals(GeofenceEnterResult.Ignored, result)
            assertEquals(0, visitsRepo.getAll().size)
        }
}

private class InMemoryConfiguracaoRepository(
    private var config: ConfiguracaoUsuario,
) : ConfiguracaoRepository {
    private val flow = MutableStateFlow(config)

    override fun observeConfiguracao(): Flow<ConfiguracaoUsuario> = flow

    override suspend fun getConfiguracao(): ConfiguracaoUsuario = config

    override suspend fun getAutorById(id: UUID): Autor? = config.autor?.takeIf { it.id == id }

    override suspend fun getEnderecoById(id: UUID): Endereco? = config.endereco?.takeIf { it.id == id }

    override suspend fun saveConfiguracao(
        autor: Autor,
        endereco: Endereco,
    ): ConfiguracaoUsuario {
        config = ConfiguracaoUsuario(autor, endereco)
        flow.value = config
        return config
    }

    override suspend fun deleteAutor(autor: Autor) = Unit

    override suspend fun deleteEndereco(endereco: Endereco) = Unit
}

private class InMemoryHistoricoVisitasRepository : HistoricoVisitasRepository {
    private val items = mutableListOf<HistoricoVisitas>()
    private val flow = MutableStateFlow<List<HistoricoVisitas>>(emptyList())

    override fun observeAll(): Flow<List<HistoricoVisitas>> = flow

    override suspend fun getAll(): List<HistoricoVisitas> = items.toList()

    override suspend fun getById(id: UUID): HistoricoVisitas? = items.firstOrNull { it.id == id }

    override suspend fun insert(registro: HistoricoVisitas) {
        items.add(registro)
        flow.value = items.toList()
    }

    override suspend fun insertAll(registros: List<HistoricoVisitas>) {
        items.addAll(registros)
        flow.value = items.toList()
    }

    override suspend fun update(registro: HistoricoVisitas) = Unit

    override suspend fun delete(registro: HistoricoVisitas) = Unit

    override suspend fun deleteById(id: UUID) = Unit

    override suspend fun registrarPresencaDiaria(
        enderecoId: UUID?,
        dataVisita: String,
        registradoEmMillis: Long,
    ): Boolean {
        if (items.any { it.dataVisita == dataVisita }) return false
        items.add(
            HistoricoVisitas(
                id = UUID.randomUUID(),
                enderecoId = enderecoId,
                dataVisita = dataVisita,
                horas = Duration.ZERO,
                registradoEmMillis = registradoEmMillis,
            ),
        )
        flow.value = items.toList()
        return true
    }
}
