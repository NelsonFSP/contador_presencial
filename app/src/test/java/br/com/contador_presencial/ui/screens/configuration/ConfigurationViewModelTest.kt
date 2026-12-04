package br.com.contador_presencial.ui.screens.configuration

import br.com.contador_presencial.domain.model.Autor
import br.com.contador_presencial.domain.model.ConfiguracaoUsuario
import br.com.contador_presencial.domain.model.Coordenadas
import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.GeocodificacaoException
import br.com.contador_presencial.domain.model.Periodicidade
import br.com.contador_presencial.domain.repository.ConfiguracaoRepository
import br.com.contador_presencial.domain.repository.GeocodificacaoRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class ConfigurationViewModelTest {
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
    fun initLoadsPersistedValuesWithoutOverwritingWithDefaults() =
        runTest(testDispatcher) {
            val autorId = UUID.randomUUID()
            val enderecoId = UUID.randomUUID()
            val repository =
                FakeConfiguracaoRepository(
                    initialConfig =
                        ConfiguracaoUsuario(
                            autor = Autor(id = autorId, periodicidade = Periodicidade.MENSAL),
                            endereco =
                                Endereco(
                                    id = enderecoId,
                                    autorId = autorId,
                                    rua = "Rua Maracá",
                                    numero = 123,
                                    complemento = "Bloco B",
                                    bairro = "Tijuca",
                                    cidade = "Rio de Janeiro",
                                    uf = "RJ",
                                    latitude = -22.9,
                                    longitude = -43.2,
                                ),
                        ),
                )
            val geocodingRepository = FakeGeocodificacaoRepository()

            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals("Rua Maracá", state.street)
            assertEquals("123", state.number)
            assertEquals("Tijuca", state.neighbor)
            assertEquals("Rio de Janeiro", state.city)
            assertEquals("RJ", state.state)
            assertEquals(Periodicidade.MENSAL, state.periodicidade)
            assertEquals(-22.9, state.latitude)
            assertEquals(-43.2, state.longitude)
            assertEquals(0, geocodingRepository.calls)
        }

    @Test
    fun typingAddressFieldsDoesNotTriggerGeocoding() =
        runTest(testDispatcher) {
            val repository = FakeConfiguracaoRepository()
            val geocodingRepository = FakeGeocodificacaoRepository()
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Maracá")
            viewModel.onNumberChange("123")
            viewModel.onNeighborChange("Tijuca")
            viewModel.onCityChange("Rio de Janeiro")
            viewModel.onStateChange("RJ")
            advanceUntilIdle()

            assertEquals(0, geocodingRepository.calls)
            assertEquals(GeocodingStatus.Idle, viewModel.uiState.value.geocodingStatus)
        }

    @Test
    fun saveWithInvalidFieldsReportsValidationErrorsAndDoesNotPersist() =
        runTest(testDispatcher) {
            val repository = FakeConfiguracaoRepository()
            val geocodingRepository = FakeGeocodificacaoRepository()
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("")
            viewModel.onNumberChange("0")
            viewModel.onStateChange("R")
            viewModel.save()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(ConfigurationStatus.ValidationError, state.status)
            assertEquals(ConfigurationValidationError.Required, state.fieldErrors[ConfigurationField.STREET])
            assertEquals(ConfigurationValidationError.InvalidNumber, state.fieldErrors[ConfigurationField.NUMBER])
            assertEquals(ConfigurationValidationError.Required, state.fieldErrors[ConfigurationField.NEIGHBOR])
            assertEquals(ConfigurationValidationError.Required, state.fieldErrors[ConfigurationField.CITY])
            assertEquals(ConfigurationValidationError.InvalidStateCode, state.fieldErrors[ConfigurationField.STATE])
            assertEquals(0, repository.saveCalls)
            assertEquals(0, geocodingRepository.calls)
        }

    @Test
    fun saveInsertsNewConfigurationThenUpdatesExistingPreservingHiddenFields() =
        runTest(testDispatcher) {
            val autorId = UUID.randomUUID()
            val enderecoId = UUID.randomUUID()
            val repository =
                FakeConfiguracaoRepository(
                    initialConfig =
                        ConfiguracaoUsuario(
                            autor = Autor(id = autorId, periodicidade = Periodicidade.MENSAL),
                            endereco =
                                Endereco(
                                    id = enderecoId,
                                    autorId = autorId,
                                    rua = "Rua Antiga",
                                    numero = 10,
                                    complemento = "Sala 302",
                                    bairro = "Centro",
                                    cidade = "Niterói",
                                    uf = "RJ",
                                    latitude = -22.88,
                                    longitude = -43.10,
                                ),
                        ),
                )
            val geocodingRepository = FakeGeocodificacaoRepository(result = null)

            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Nova")
            viewModel.onNumberChange("450")
            viewModel.onStateChange("sp")
            viewModel.save()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(ConfigurationStatus.Saved, state.status)
            assertEquals(GeocodingStatus.NoResults, state.geocodingStatus)
            assertTrue(state.fieldErrors.isEmpty())
            assertEquals(-22.88, state.latitude)
            assertEquals(-43.10, state.longitude)
            assertEquals(1, geocodingRepository.calls)
            assertEquals(1, repository.saveCalls)

            val saved = repository.currentConfig
            assertEquals(autorId, saved.autor?.id)
            assertEquals(enderecoId, saved.endereco?.id)
            assertEquals("Rua Nova", saved.endereco?.rua)
            assertEquals(450, saved.endereco?.numero)
            assertEquals("SP", saved.endereco?.uf)
            assertEquals("Sala 302", saved.endereco?.complemento)
            assertEquals(-22.88, saved.endereco?.latitude)
            assertEquals(-43.10, saved.endereco?.longitude)
        }

    @Test
    fun fetchCoordinatesExposesLoadingAndSuccessStatesAndPersistsUpdatedCoordinates() =
        runTest(testDispatcher) {
            val autorId = UUID.randomUUID()
            val enderecoId = UUID.randomUUID()
            val repository =
                FakeConfiguracaoRepository(
                    initialConfig =
                        ConfiguracaoUsuario(
                            autor = Autor(id = autorId, periodicidade = Periodicidade.MENSAL),
                            endereco =
                                Endereco(
                                    id = enderecoId,
                                    autorId = autorId,
                                    rua = "Rua Maracá",
                                    numero = 123,
                                    complemento = "Bloco B",
                                    bairro = "Tijuca",
                                    cidade = "Rio de Janeiro",
                                    uf = "RJ",
                                ),
                        ),
                )
            val gate = CompletableDeferred<Coordenadas?>()
            val geocodingRepository = FakeGeocodificacaoRepository(deferred = gate)

            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.fetchCoordinates()
            runCurrent()

            assertEquals(GeocodingStatus.Loading, viewModel.uiState.value.geocodingStatus)

            // Chamada duplicada enquanto a busca está em andamento deve ser ignorada
            viewModel.fetchCoordinates()
            runCurrent()
            assertEquals(1, geocodingRepository.calls)

            gate.complete(Coordenadas(latitude = -22.921234, longitude = -43.234567))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(GeocodingStatus.Success, state.geocodingStatus)
            assertEquals(-22.921234, state.latitude)
            assertEquals(-43.234567, state.longitude)
            assertEquals(1, repository.saveCalls)

            val savedEndereco = repository.currentConfig.endereco
            assertEquals(enderecoId, savedEndereco?.id)
            assertEquals("Bloco B", savedEndereco?.complemento)
            assertEquals("Rua Maracá", savedEndereco?.rua)
            assertEquals(-22.921234, savedEndereco?.latitude)
            assertEquals(-43.234567, savedEndereco?.longitude)

            // Nova ação para o mesmo endereço já resolvido não dispara requisição duplicada
            viewModel.fetchCoordinates()
            advanceUntilIdle()
            assertEquals(1, geocodingRepository.calls)
        }

    @Test
    fun fetchCoordinatesWithEmptyResultExposesNoResultsAndPreservesPreviousData() =
        runTest(testDispatcher) {
            val autorId = UUID.randomUUID()
            val enderecoId = UUID.randomUUID()
            val repository =
                FakeConfiguracaoRepository(
                    initialConfig =
                        ConfiguracaoUsuario(
                            autor = Autor(id = autorId, periodicidade = Periodicidade.SEMANAL),
                            endereco =
                                Endereco(
                                    id = enderecoId,
                                    autorId = autorId,
                                    rua = "Rua Existente",
                                    numero = 50,
                                    bairro = "Centro",
                                    cidade = "Rio de Janeiro",
                                    uf = "RJ",
                                    latitude = -22.90,
                                    longitude = -43.17,
                                ),
                        ),
                )
            val geocodingRepository = FakeGeocodificacaoRepository(result = null)

            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Inexistente")
            viewModel.fetchCoordinates()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(GeocodingStatus.NoResults, state.geocodingStatus)
            assertEquals("Rua Inexistente", state.street)
            assertEquals(-22.90, state.latitude)
            assertEquals(-43.17, state.longitude)
            assertEquals(0, repository.saveCalls)
            assertEquals(-22.90, repository.currentConfig.endereco?.latitude)
            assertEquals(-43.17, repository.currentConfig.endereco?.longitude)
        }

    @Test
    fun fetchCoordinatesFailureExposesErrorAndPreservesPreviousCoordinates() =
        runTest(testDispatcher) {
            val autorId = UUID.randomUUID()
            val enderecoId = UUID.randomUUID()
            val repository =
                FakeConfiguracaoRepository(
                    initialConfig =
                        ConfiguracaoUsuario(
                            autor = Autor(id = autorId, periodicidade = Periodicidade.SEMANAL),
                            endereco =
                                Endereco(
                                    id = enderecoId,
                                    autorId = autorId,
                                    rua = "Rua Existente",
                                    numero = 50,
                                    bairro = "Centro",
                                    cidade = "Rio de Janeiro",
                                    uf = "RJ",
                                    latitude = -22.90,
                                    longitude = -43.17,
                                ),
                        ),
                )
            val geocodingRepository =
                FakeGeocodificacaoRepository(
                    exception = GeocodificacaoException("Falha de rede"),
                )

            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Sem Rede")
            viewModel.fetchCoordinates()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(GeocodingStatus.Error, state.geocodingStatus)
            assertEquals("Rua Sem Rede", state.street)
            assertEquals(-22.90, state.latitude)
            assertEquals(-43.17, state.longitude)
            assertEquals(0, repository.saveCalls)
        }

    @Test
    fun saveStillPersistsConfigurationWhenGeocodingFails() =
        runTest(testDispatcher) {
            val repository = FakeConfiguracaoRepository()
            val geocodingRepository =
                FakeGeocodificacaoRepository(
                    exception = GeocodificacaoException("Serviço indisponível"),
                )
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Maracá")
            viewModel.onNumberChange("123")
            viewModel.onNeighborChange("Tijuca")
            viewModel.onCityChange("Rio de Janeiro")
            viewModel.onStateChange("RJ")
            viewModel.save()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(ConfigurationStatus.Saved, state.status)
            assertEquals(GeocodingStatus.Error, state.geocodingStatus)
            assertEquals(1, geocodingRepository.calls)
            assertEquals(1, repository.saveCalls)
            assertEquals(null, state.latitude)
            assertEquals(null, state.longitude)
            assertEquals("Rua Maracá", repository.currentConfig.endereco?.rua)
            assertEquals(null, repository.currentConfig.endereco?.latitude)
            assertEquals(null, repository.currentConfig.endereco?.longitude)
        }

    @Test
    fun saveWhenGeocodingFailsPreservesPreviousCoordinatesAndPersistsAddress() =
        runTest(testDispatcher) {
            val autorId = UUID.randomUUID()
            val enderecoId = UUID.randomUUID()
            val repository =
                FakeConfiguracaoRepository(
                    initialConfig =
                        ConfiguracaoUsuario(
                            autor = Autor(id = autorId, periodicidade = Periodicidade.SEMANAL),
                            endereco =
                                Endereco(
                                    id = enderecoId,
                                    autorId = autorId,
                                    rua = "Rua Antiga",
                                    numero = 10,
                                    bairro = "Centro",
                                    cidade = "Niterói",
                                    uf = "RJ",
                                    latitude = -22.88,
                                    longitude = -43.10,
                                ),
                        ),
                )
            val geocodingRepository =
                FakeGeocodificacaoRepository(
                    exception = GeocodificacaoException("Serviço indisponível"),
                )
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Nova")
            viewModel.save()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(ConfigurationStatus.Saved, state.status)
            assertEquals(GeocodingStatus.Error, state.geocodingStatus)
            assertEquals(1, geocodingRepository.calls)
            assertEquals(1, repository.saveCalls)
            assertEquals(-22.88, state.latitude)
            assertEquals(-43.10, state.longitude)
            assertEquals("Rua Nova", repository.currentConfig.endereco?.rua)
            assertEquals(-22.88, repository.currentConfig.endereco?.latitude)
            assertEquals(-43.10, repository.currentConfig.endereco?.longitude)
        }

    @Test
    fun saveFetchesCoordinatesAutomaticallyAndPersistsInSingleOperation() =
        runTest(testDispatcher) {
            val repository = FakeConfiguracaoRepository()
            val gate = CompletableDeferred<Coordenadas?>()
            val geocodingRepository = FakeGeocodificacaoRepository(deferred = gate)
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Maracá")
            viewModel.onNumberChange("123")
            viewModel.onNeighborChange("Tijuca")
            viewModel.onCityChange("Rio de Janeiro")
            viewModel.onStateChange("RJ")
            viewModel.save()

            // Chamadas concorrentes antes da conclusão devem ser ignoradas
            viewModel.save()
            viewModel.fetchCoordinates()
            runCurrent()

            assertTrue(viewModel.uiState.value.isSaving)
            assertEquals(GeocodingStatus.Loading, viewModel.uiState.value.geocodingStatus)
            assertEquals(1, geocodingRepository.calls)
            assertEquals(0, repository.saveCalls)

            gate.complete(Coordenadas(latitude = -22.921234, longitude = -43.234567))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isSaving)
            assertEquals(ConfigurationStatus.Saved, state.status)
            assertEquals(GeocodingStatus.Success, state.geocodingStatus)
            assertEquals(-22.921234, state.latitude)
            assertEquals(-43.234567, state.longitude)
            assertEquals(1, geocodingRepository.calls)
            assertEquals(1, repository.saveCalls)
            assertEquals(-22.921234, repository.currentConfig.endereco?.latitude)
            assertEquals(-43.234567, repository.currentConfig.endereco?.longitude)

            // Alterar apenas periodicidade e salvar novamente não dispara nova consulta
            viewModel.onPeriodicidadeChange(Periodicidade.MENSAL)
            viewModel.save()
            advanceUntilIdle()

            assertEquals(1, geocodingRepository.calls)
            assertEquals(2, repository.saveCalls)
            assertEquals(ConfigurationStatus.Saved, viewModel.uiState.value.status)
            assertEquals(Periodicidade.MENSAL, repository.currentConfig.autor?.periodicidade)
        }

    @Test
    fun saveWithEmptyGeocodingResultWithoutPreviousCoordinatesPersistsWithoutCoordinates() =
        runTest(testDispatcher) {
            val repository = FakeConfiguracaoRepository()
            val geocodingRepository = FakeGeocodificacaoRepository(result = null)
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Sem Cadastro")
            viewModel.onNumberChange("999")
            viewModel.onNeighborChange("Centro")
            viewModel.onCityChange("Rio de Janeiro")
            viewModel.onStateChange("RJ")
            viewModel.save()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isSaving)
            assertEquals(ConfigurationStatus.Saved, state.status)
            assertEquals(GeocodingStatus.NoResults, state.geocodingStatus)
            assertEquals(null, state.latitude)
            assertEquals(null, state.longitude)
            assertEquals(1, geocodingRepository.calls)
            assertEquals(1, repository.saveCalls)
            assertEquals("Rua Sem Cadastro", repository.currentConfig.endereco?.rua)
            assertEquals(null, repository.currentConfig.endereco?.latitude)
            assertEquals(null, repository.currentConfig.endereco?.longitude)
        }

    @Test
    fun changingStateCodeTriggersNewGeocodingQueryOnFetchAndSave() =
        runTest(testDispatcher) {
            val autorId = UUID.randomUUID()
            val enderecoId = UUID.randomUUID()
            val repository =
                FakeConfiguracaoRepository(
                    initialConfig =
                        ConfiguracaoUsuario(
                            autor = Autor(id = autorId, periodicidade = Periodicidade.SEMANAL),
                            endereco =
                                Endereco(
                                    id = enderecoId,
                                    autorId = autorId,
                                    rua = "Avenida Central",
                                    numero = 100,
                                    bairro = "Centro",
                                    cidade = "Cidade Exemplo",
                                    uf = "RJ",
                                    latitude = -22.90,
                                    longitude = -43.17,
                                ),
                        ),
                )
            val geocodingRepository =
                FakeGeocodificacaoRepository(
                    onLookup = { endereco ->
                        when (endereco.uf) {
                            "SP" -> Coordenadas(latitude = -23.550520, longitude = -46.633308)
                            "MG" -> Coordenadas(latitude = -19.916681, longitude = -43.934493)
                            else -> Coordenadas(latitude = -22.90, longitude = -43.17)
                        }
                    },
                )
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            // Mesmo endereço incluindo UF não dispara nova consulta
            viewModel.fetchCoordinates()
            advanceUntilIdle()
            assertEquals(0, geocodingRepository.calls)
            assertEquals(GeocodingStatus.Success, viewModel.uiState.value.geocodingStatus)

            // Alterar apenas a UF deve provocar nova consulta em fetchCoordinates()
            viewModel.onStateChange("SP")
            assertEquals(GeocodingStatus.Idle, viewModel.uiState.value.geocodingStatus)
            viewModel.fetchCoordinates()
            advanceUntilIdle()

            assertEquals(1, geocodingRepository.calls)
            assertEquals(1, repository.saveCalls)
            assertEquals(-23.550520, viewModel.uiState.value.latitude)
            assertEquals(-46.633308, viewModel.uiState.value.longitude)
            assertEquals("SP", repository.currentConfig.endereco?.uf)

            // Alterar apenas a UF novamente deve provocar nova consulta ao salvar
            viewModel.onStateChange("MG")
            viewModel.save()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(2, geocodingRepository.calls)
            assertEquals(2, repository.saveCalls)
            assertEquals(ConfigurationStatus.Saved, state.status)
            assertEquals(GeocodingStatus.Success, state.geocodingStatus)
            assertEquals(-19.916681, state.latitude)
            assertEquals(-43.934493, state.longitude)
            assertEquals("MG", repository.currentConfig.endereco?.uf)
            assertEquals(-19.916681, repository.currentConfig.endereco?.latitude)
            assertEquals(-43.934493, repository.currentConfig.endereco?.longitude)
        }

    @Test
    fun saveAfterFetchCoordinatesForSameAddressDoesNotRepeatGeocoding() =
        runTest(testDispatcher) {
            val repository = FakeConfiguracaoRepository()
            val geocodingRepository =
                FakeGeocodificacaoRepository(
                    result = Coordenadas(latitude = -22.921234, longitude = -43.234567),
                )
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Maracá")
            viewModel.onNumberChange("123")
            viewModel.onNeighborChange("Tijuca")
            viewModel.onCityChange("Rio de Janeiro")
            viewModel.onStateChange("RJ")
            viewModel.fetchCoordinates()
            advanceUntilIdle()

            assertEquals(1, geocodingRepository.calls)
            assertEquals(1, repository.saveCalls)

            viewModel.onPeriodicidadeChange(Periodicidade.MENSAL)
            viewModel.save()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1, geocodingRepository.calls)
            assertEquals(2, repository.saveCalls)
            assertEquals(ConfigurationStatus.Saved, state.status)
            assertEquals(GeocodingStatus.Success, state.geocodingStatus)
            assertEquals(-22.921234, state.latitude)
            assertEquals(-43.234567, state.longitude)
            assertEquals(Periodicidade.MENSAL, repository.currentConfig.autor?.periodicidade)
        }

    @Test
    fun saveFailureExposesSaveErrorStatus() =
        runTest(testDispatcher) {
            val repository = FakeConfiguracaoRepository(failOnSave = true)
            val geocodingRepository =
                FakeGeocodificacaoRepository(
                    result = Coordenadas(latitude = -22.92, longitude = -43.23),
                )
            val viewModel = ConfigurationViewModel(repository, geocodingRepository)
            advanceUntilIdle()

            viewModel.onStreetChange("Rua Maracá")
            viewModel.onNumberChange("123")
            viewModel.onNeighborChange("Tijuca")
            viewModel.onCityChange("Rio de Janeiro")
            viewModel.onStateChange("RJ")
            viewModel.save()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isSaving)
            assertEquals(ConfigurationStatus.SaveError, state.status)
        }
}

private class FakeGeocodificacaoRepository(
    private val result: Coordenadas? = null,
    private val exception: Throwable? = null,
    private val deferred: CompletableDeferred<Coordenadas?>? = null,
    private val onLookup: (suspend (Endereco) -> Coordenadas?)? = null,
) : GeocodificacaoRepository {
    var calls: Int = 0
        private set

    override suspend fun obterCoordenadas(endereco: Endereco): Coordenadas? {
        calls++
        if (onLookup != null) {
            return onLookup.invoke(endereco)
        }
        if (deferred != null) {
            return deferred.await()
        }
        if (exception != null) {
            throw exception
        }
        return result
    }
}

private class FakeConfiguracaoRepository(
    initialConfig: ConfiguracaoUsuario = ConfiguracaoUsuario(autor = null, endereco = null),
    private val failOnLoad: Boolean = false,
    private val failOnSave: Boolean = false,
) : ConfiguracaoRepository {
    private val stateFlow = MutableStateFlow(initialConfig)
    var currentConfig: ConfiguracaoUsuario = initialConfig
        private set
    var saveCalls: Int = 0
        private set

    override fun observeConfiguracao(): Flow<ConfiguracaoUsuario> = stateFlow

    override suspend fun getConfiguracao(): ConfiguracaoUsuario {
        if (failOnLoad) throw IllegalStateException("Erro ao carregar")
        return currentConfig
    }

    override suspend fun getAutorById(id: UUID): Autor? = currentConfig.autor?.takeIf { it.id == id }

    override suspend fun getEnderecoById(id: UUID): Endereco? = currentConfig.endereco?.takeIf { it.id == id }

    override suspend fun saveConfiguracao(
        autor: Autor,
        endereco: Endereco,
    ): ConfiguracaoUsuario {
        if (failOnSave) throw IllegalStateException("Erro ao salvar")
        saveCalls++
        val saved = ConfiguracaoUsuario(autor = autor, endereco = endereco.copy(autorId = autor.id))
        currentConfig = saved
        stateFlow.value = saved
        return saved
    }

    override suspend fun deleteAutor(autor: Autor) {
        if (currentConfig.autor?.id == autor.id) {
            currentConfig = ConfiguracaoUsuario(autor = null, endereco = null)
            stateFlow.value = currentConfig
        }
    }

    override suspend fun deleteEndereco(endereco: Endereco) {
        if (currentConfig.endereco?.id == endereco.id) {
            currentConfig = currentConfig.copy(endereco = null)
            stateFlow.value = currentConfig
        }
    }
}
