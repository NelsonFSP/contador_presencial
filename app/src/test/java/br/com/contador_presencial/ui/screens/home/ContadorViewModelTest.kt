package br.com.contador_presencial.ui.screens.home

import br.com.contador_presencial.domain.model.Autor
import br.com.contador_presencial.domain.model.ConfiguracaoUsuario
import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.GeofenceStatus
import br.com.contador_presencial.domain.model.HistoricoVisitas
import br.com.contador_presencial.domain.model.Periodicidade
import br.com.contador_presencial.domain.repository.ConfiguracaoRepository
import br.com.contador_presencial.domain.repository.GeofenceRepository
import br.com.contador_presencial.domain.repository.HistoricoVisitasRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.UUID
import kotlin.time.Duration

@OptIn(ExperimentalCoroutinesApi::class)
class ContadorViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiStateCountsAtMostOneVisitPerDayAndReflectsGeofenceUpdates() =
        runTest(testDispatcher) {
            val visitsRepo = FakeHomeHistoricoVisitasRepository()
            val configRepo = FakeHomeConfiguracaoRepository(ConfiguracaoUsuario(null, null))
            val geofenceRepo = FakeHomeGeofenceRepository()
            val viewModel = ContadorViewModel(visitsRepo, configRepo, geofenceRepo)

            val collectJob = launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            assertEquals(0, viewModel.uiState.value.visitCount)
            assertEquals(GeofenceStatus.NoCoordinates, viewModel.uiState.value.geofenceStatus)

            // Simula duas entradas duplicadas no mesmo dia e 1 no dia seguinte
            visitsRepo.emitVisits(
                listOf(
                    HistoricoVisitas(
                        id = UUID.randomUUID(),
                        dataVisita = "2026-12-10",
                        horas = Duration.ZERO,
                        registradoEmMillis = 1_000L,
                    ),
                    HistoricoVisitas(
                        id = UUID.randomUUID(),
                        dataVisita = "2026-12-10",
                        horas = Duration.ZERO,
                        registradoEmMillis = 2_000L,
                    ),
                    HistoricoVisitas(
                        id = UUID.randomUUID(),
                        dataVisita = "2026-12-11",
                        horas = Duration.ZERO,
                        registradoEmMillis = 3_000L,
                    ),
                ),
            )
            geofenceRepo.emitStatus(GeofenceStatus.Active(-22.9, -43.2, 100f))
            advanceUntilIdle()

            assertEquals(2, viewModel.uiState.value.visitCount)
            assertEquals("11/12/2026", viewModel.uiState.value.lastVisitDateFormatted)
            assertEquals(
                GeofenceStatus.Active(-22.9, -43.2, 100f),
                viewModel.uiState.value.geofenceStatus,
            )

            collectJob.cancel()
        }

    @Test
    fun refreshGeofenceSyncsWithPersistedEndereco() =
        runTest(testDispatcher) {
            val endereco =
                Endereco(
                    id = UUID.randomUUID(),
                    rua = "Rua Maracá",
                    numero = 123,
                    bairro = "Tijuca",
                    cidade = "Rio de Janeiro",
                    uf = "RJ",
                    latitude = -22.9,
                    longitude = -43.2,
                )
            val visitsRepo = FakeHomeHistoricoVisitasRepository()
            val configRepo =
                FakeHomeConfiguracaoRepository(
                    ConfiguracaoUsuario(
                        autor = Autor(UUID.randomUUID(), Periodicidade.SEMANAL),
                        endereco = endereco,
                    ),
                )
            val geofenceRepo = FakeHomeGeofenceRepository()
            val viewModel = ContadorViewModel(visitsRepo, configRepo, geofenceRepo)

            viewModel.refreshGeofence()
            advanceUntilIdle()

            assertEquals(1, geofenceRepo.syncCalls.size)
            assertEquals(endereco, geofenceRepo.syncCalls.single())
        }
}

private class FakeHomeHistoricoVisitasRepository : HistoricoVisitasRepository {
    private val flow = MutableStateFlow<List<HistoricoVisitas>>(emptyList())

    fun emitVisits(visits: List<HistoricoVisitas>) {
        flow.value = visits
    }

    override fun observeAll(): Flow<List<HistoricoVisitas>> = flow

    override suspend fun getAll(): List<HistoricoVisitas> = flow.value

    override suspend fun getById(id: UUID): HistoricoVisitas? = flow.value.firstOrNull { it.id == id }

    override suspend fun insert(registro: HistoricoVisitas) = Unit

    override suspend fun insertAll(registros: List<HistoricoVisitas>) = Unit

    override suspend fun update(registro: HistoricoVisitas) = Unit

    override suspend fun delete(registro: HistoricoVisitas) = Unit

    override suspend fun deleteById(id: UUID) = Unit

    override suspend fun registrarPresencaDiaria(
        enderecoId: UUID?,
        dataVisita: String,
        registradoEmMillis: Long,
    ): Boolean = true
}

private class FakeHomeConfiguracaoRepository(
    private val config: ConfiguracaoUsuario,
) : ConfiguracaoRepository {
    private val flow = MutableStateFlow(config)

    override fun observeConfiguracao(): Flow<ConfiguracaoUsuario> = flow

    override suspend fun getConfiguracao(): ConfiguracaoUsuario = config

    override suspend fun getAutorById(id: UUID): Autor? = config.autor

    override suspend fun getEnderecoById(id: UUID): Endereco? = config.endereco

    override suspend fun saveConfiguracao(
        autor: Autor,
        endereco: Endereco,
    ): ConfiguracaoUsuario = config

    override suspend fun deleteAutor(autor: Autor) = Unit

    override suspend fun deleteEndereco(endereco: Endereco) = Unit
}

private class FakeHomeGeofenceRepository : GeofenceRepository {
    private val _status = MutableStateFlow<GeofenceStatus>(GeofenceStatus.NoCoordinates)
    override val status: StateFlow<GeofenceStatus> = _status
    val syncCalls = mutableListOf<Endereco?>()

    fun emitStatus(status: GeofenceStatus) {
        _status.value = status
    }

    override fun hasFineLocationPermission(): Boolean = true

    override fun hasBackgroundLocationPermission(): Boolean = true

    override suspend fun syncGeofence(endereco: Endereco?): GeofenceStatus {
        syncCalls.add(endereco)
        val next =
            if (endereco?.latitude != null && endereco.longitude != null) {
                GeofenceStatus.Active(endereco.latitude, endereco.longitude, endereco.raioMetros)
            } else {
                GeofenceStatus.NoCoordinates
            }
        _status.value = next
        return next
    }
}
