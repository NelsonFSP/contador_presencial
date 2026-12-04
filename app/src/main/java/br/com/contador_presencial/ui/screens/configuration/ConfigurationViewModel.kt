package br.com.contador_presencial.ui.screens.configuration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.contador_presencial.domain.model.Autor
import br.com.contador_presencial.domain.model.Coordenadas
import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.Periodicidade
import br.com.contador_presencial.domain.repository.ConfiguracaoRepository
import br.com.contador_presencial.domain.repository.GeocodificacaoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * ViewModel responsável por carregar, geocodificar, validar e persistir as configurações do usuário.
 */
class ConfigurationViewModel(
    private val configuracaoRepository: ConfiguracaoRepository,
    private val geocodificacaoRepository: GeocodificacaoRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ConfigurationUiState())
    val uiState: StateFlow<ConfigurationUiState> = _uiState.asStateFlow()

    private var persistedAutorId: UUID? = null
    private var persistedEnderecoId: UUID? = null
    private var persistedComplemento: String? = null
    private var persistedLatitude: Double? = null
    private var persistedLongitude: Double? = null
    private var hasUserEdited: Boolean = false
    private var lastResolvedAddressKey: String? = null

    init {
        loadConfiguration()
    }

    private fun loadConfiguration() {
        viewModelScope.launch {
            try {
                val (autor, endereco) = configuracaoRepository.getConfiguracao()
                persistedAutorId = autor?.id
                persistedEnderecoId = endereco?.id
                persistedComplemento = endereco?.complemento
                persistedLatitude = endereco?.latitude
                persistedLongitude = endereco?.longitude

                if (endereco != null && endereco.latitude != null && endereco.longitude != null) {
                    lastResolvedAddressKey =
                        buildAddressKey(
                            street = endereco.rua,
                            number = endereco.numero.toString(),
                            neighbor = endereco.bairro,
                            city = endereco.cidade,
                            state = endereco.uf,
                        )
                }

                _uiState.update { current ->
                    if (hasUserEdited) {
                        current.copy(
                            latitude = current.latitude ?: endereco?.latitude,
                            longitude = current.longitude ?: endereco?.longitude,
                            isLoading = false,
                        )
                    } else {
                        current.copy(
                            street = endereco?.rua ?: current.street,
                            number = endereco?.numero?.toString() ?: current.number,
                            neighbor = endereco?.bairro ?: current.neighbor,
                            city = endereco?.cidade ?: current.city,
                            state = endereco?.uf ?: current.state,
                            periodicidade = autor?.periodicidade ?: current.periodicidade,
                            latitude = endereco?.latitude,
                            longitude = endereco?.longitude,
                            isLoading = false,
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        status = ConfigurationStatus.LoadError,
                    )
                }
            }
        }
    }

    fun onStreetChange(value: String) {
        hasUserEdited = true
        _uiState.update { current ->
            current.copy(
                street = value,
                fieldErrors = current.fieldErrors - ConfigurationField.STREET,
                status = ConfigurationStatus.Idle,
                geocodingStatus = resetGeocodingStatusIfNotLoading(current.geocodingStatus),
            )
        }
    }

    fun onNumberChange(value: String) {
        if (!value.all { it.isDigit() }) return
        hasUserEdited = true
        _uiState.update { current ->
            current.copy(
                number = value,
                fieldErrors = current.fieldErrors - ConfigurationField.NUMBER,
                status = ConfigurationStatus.Idle,
                geocodingStatus = resetGeocodingStatusIfNotLoading(current.geocodingStatus),
            )
        }
    }

    fun onNeighborChange(value: String) {
        hasUserEdited = true
        _uiState.update { current ->
            current.copy(
                neighbor = value,
                fieldErrors = current.fieldErrors - ConfigurationField.NEIGHBOR,
                status = ConfigurationStatus.Idle,
                geocodingStatus = resetGeocodingStatusIfNotLoading(current.geocodingStatus),
            )
        }
    }

    fun onCityChange(value: String) {
        hasUserEdited = true
        _uiState.update { current ->
            current.copy(
                city = value,
                fieldErrors = current.fieldErrors - ConfigurationField.CITY,
                status = ConfigurationStatus.Idle,
                geocodingStatus = resetGeocodingStatusIfNotLoading(current.geocodingStatus),
            )
        }
    }

    fun onStateChange(value: String) {
        hasUserEdited = true
        val normalized = value.take(2).uppercase()
        _uiState.update { current ->
            current.copy(
                state = normalized,
                fieldErrors = current.fieldErrors - ConfigurationField.STATE,
                status = ConfigurationStatus.Idle,
                geocodingStatus = resetGeocodingStatusIfNotLoading(current.geocodingStatus),
            )
        }
    }

    fun onPeriodicidadeChange(periodicidade: Periodicidade) {
        hasUserEdited = true
        _uiState.update { current ->
            current.copy(
                periodicidade = periodicidade,
                status = ConfigurationStatus.Idle,
            )
        }
    }

    fun consumeStatus() {
        _uiState.update { current ->
            if (current.status == ConfigurationStatus.Idle) {
                current
            } else {
                current.copy(status = ConfigurationStatus.Idle)
            }
        }
    }

    fun fetchCoordinates() {
        val current = _uiState.value
        if (current.isLoading || current.isSaving || current.geocodingStatus == GeocodingStatus.Loading) {
            return
        }

        val addressErrors = validateAddressForGeocoding(current)
        if (addressErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    fieldErrors = (it.fieldErrors - GEOCODING_FIELDS) + addressErrors,
                    status = ConfigurationStatus.ValidationError,
                )
            }
            return
        }

        val normalizedStreet = current.street.trim()
        val parsedNumber = current.number.trim().toInt()
        val normalizedNeighbor = current.neighbor.trim()
        val normalizedCity = current.city.trim()
        val normalizedState = current.state.trim().uppercase()
        val addressKey =
            buildAddressKey(
                street = normalizedStreet,
                number = parsedNumber.toString(),
                neighbor = normalizedNeighbor,
                city = normalizedCity,
                state = normalizedState,
            )

        if (addressKey == lastResolvedAddressKey && persistedLatitude != null && persistedLongitude != null) {
            _uiState.update {
                it.copy(
                    latitude = persistedLatitude,
                    longitude = persistedLongitude,
                    geocodingStatus = GeocodingStatus.Success,
                )
            }
            return
        }

        val queryEndereco =
            Endereco(
                id = persistedEnderecoId ?: UUID.randomUUID(),
                autorId = persistedAutorId,
                rua = normalizedStreet,
                numero = parsedNumber,
                complemento = persistedComplemento,
                bairro = normalizedNeighbor,
                cidade = normalizedCity,
                uf = normalizedState,
                latitude = persistedLatitude,
                longitude = persistedLongitude,
            )

        _uiState.update {
            it.copy(
                geocodingStatus = GeocodingStatus.Loading,
                fieldErrors = it.fieldErrors - GEOCODING_FIELDS,
            )
        }

        viewModelScope.launch {
            when (val result = lookupCoordinates(queryEndereco)) {
                is GeocodingLookupResult.Success -> {
                    val coordenadas = result.coordenadas
                    persistedLatitude = coordenadas.latitude
                    persistedLongitude = coordenadas.longitude
                    lastResolvedAddressKey = addressKey

                    persistUpdatedCoordinatesIfValid(
                        street = normalizedStreet,
                        number = parsedNumber,
                        neighbor = normalizedNeighbor,
                        city = normalizedCity,
                        state = normalizedState,
                        periodicidade = _uiState.value.periodicidade,
                        latitude = coordenadas.latitude,
                        longitude = coordenadas.longitude,
                    )

                    _uiState.update { state ->
                        state.copy(
                            latitude = coordenadas.latitude,
                            longitude = coordenadas.longitude,
                            geocodingStatus = GeocodingStatus.Success,
                        )
                    }
                }

                GeocodingLookupResult.NoResults -> {
                    _uiState.update { state ->
                        state.copy(
                            latitude = persistedLatitude,
                            longitude = persistedLongitude,
                            geocodingStatus = GeocodingStatus.NoResults,
                        )
                    }
                }

                GeocodingLookupResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            latitude = persistedLatitude,
                            longitude = persistedLongitude,
                            geocodingStatus = GeocodingStatus.Error,
                        )
                    }
                }
            }
        }
    }

    fun save() {
        val current = _uiState.value
        if (current.isSaving || current.isLoading || current.geocodingStatus == GeocodingStatus.Loading) return

        val validationErrors = validate(current)
        if (validationErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    fieldErrors = validationErrors,
                    status = ConfigurationStatus.ValidationError,
                )
            }
            return
        }

        val parsedNumber = current.number.trim().toInt()
        val normalizedStreet = current.street.trim()
        val normalizedNeighbor = current.neighbor.trim()
        val normalizedCity = current.city.trim()
        val normalizedState = current.state.trim().uppercase()
        val addressKey =
            buildAddressKey(
                street = normalizedStreet,
                number = parsedNumber.toString(),
                neighbor = normalizedNeighbor,
                city = normalizedCity,
                state = normalizedState,
            )

        val shouldGeocode =
            addressKey != lastResolvedAddressKey ||
                    persistedLatitude == null ||
                    persistedLongitude == null

        val autorId = persistedAutorId ?: UUID.randomUUID()
        val enderecoId = persistedEnderecoId ?: UUID.randomUUID()

        val autor =
            Autor(
                id = autorId,
                periodicidade = current.periodicidade,
            )
        val baseEndereco =
            Endereco(
                id = enderecoId,
                autorId = autorId,
                rua = normalizedStreet,
                numero = parsedNumber,
                complemento = persistedComplemento,
                bairro = normalizedNeighbor,
                cidade = normalizedCity,
                uf = normalizedState,
                latitude = persistedLatitude,
                longitude = persistedLongitude,
            )

        _uiState.update {
            it.copy(
                isSaving = true,
                fieldErrors = emptyMap(),
                status = ConfigurationStatus.Idle,
                geocodingStatus = if (shouldGeocode) GeocodingStatus.Loading else it.geocodingStatus,
            )
        }

        viewModelScope.launch {
            var resolvedLatitude = persistedLatitude
            var resolvedLongitude = persistedLongitude
            var nextGeocodingStatus = _uiState.value.geocodingStatus
            var resolvedAddressKey: String? = null

            if (shouldGeocode) {
                when (val result = lookupCoordinates(baseEndereco)) {
                    is GeocodingLookupResult.Success -> {
                        resolvedLatitude = result.coordenadas.latitude
                        resolvedLongitude = result.coordenadas.longitude
                        resolvedAddressKey = addressKey
                        nextGeocodingStatus = GeocodingStatus.Success
                    }

                    GeocodingLookupResult.NoResults -> {
                        nextGeocodingStatus = GeocodingStatus.NoResults
                    }

                    GeocodingLookupResult.Error -> {
                        nextGeocodingStatus = GeocodingStatus.Error
                    }
                }
            }

            val enderecoToSave =
                baseEndereco.copy(
                    latitude = resolvedLatitude,
                    longitude = resolvedLongitude,
                )

            try {
                val saved = configuracaoRepository.saveConfiguracao(
                    autor = autor,
                    endereco = enderecoToSave
                )
                persistedAutorId = saved.autor?.id ?: autorId
                persistedEnderecoId = saved.endereco?.id ?: enderecoId
                persistedComplemento = saved.endereco?.complemento
                persistedLatitude = saved.endereco?.latitude
                persistedLongitude = saved.endereco?.longitude
                if (resolvedAddressKey != null && persistedLatitude != null && persistedLongitude != null) {
                    lastResolvedAddressKey = resolvedAddressKey
                }

                _uiState.update { state ->
                    state.copy(
                        street = normalizedStreet,
                        number = parsedNumber.toString(),
                        neighbor = normalizedNeighbor,
                        city = normalizedCity,
                        state = normalizedState,
                        latitude = persistedLatitude,
                        longitude = persistedLongitude,
                        geocodingStatus = nextGeocodingStatus,
                        isSaving = false,
                        status = ConfigurationStatus.Saved,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update { state ->
                    state.copy(
                        latitude = persistedLatitude,
                        longitude = persistedLongitude,
                        geocodingStatus = nextGeocodingStatus,
                        isSaving = false,
                        status = ConfigurationStatus.SaveError,
                    )
                }
            }
        }
    }

    private suspend fun lookupCoordinates(endereco: Endereco): GeocodingLookupResult =
        try {
            val coordenadas = geocodificacaoRepository.obterCoordenadas(endereco)
            if (coordenadas != null) {
                GeocodingLookupResult.Success(coordenadas)
            } else {
                GeocodingLookupResult.NoResults
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            GeocodingLookupResult.Error
        }

    private suspend fun persistUpdatedCoordinatesIfValid(
        street: String,
        number: Int,
        neighbor: String,
        city: String,
        state: String,
        periodicidade: Periodicidade,
        latitude: Double,
        longitude: Double,
    ) {
        if (state.length != 2 || !state.all(Char::isLetter)) return

        val autorId = persistedAutorId ?: UUID.randomUUID()
        val enderecoId = persistedEnderecoId ?: UUID.randomUUID()
        val autor = Autor(id = autorId, periodicidade = periodicidade)
        val endereco =
            Endereco(
                id = enderecoId,
                autorId = autorId,
                rua = street,
                numero = number,
                complemento = persistedComplemento,
                bairro = neighbor,
                cidade = city,
                uf = state,
                latitude = latitude,
                longitude = longitude,
            )

        try {
            val saved = configuracaoRepository.saveConfiguracao(autor = autor, endereco = endereco)
            persistedAutorId = saved.autor?.id ?: autorId
            persistedEnderecoId = saved.endereco?.id ?: enderecoId
            persistedComplemento = saved.endereco?.complemento
            persistedLatitude = saved.endereco?.latitude ?: latitude
            persistedLongitude = saved.endereco?.longitude ?: longitude
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Mantém as coordenadas em memória para persistência na tentativa de salvamento.
        }
    }

    private fun resetGeocodingStatusIfNotLoading(status: GeocodingStatus): GeocodingStatus =
        if (status == GeocodingStatus.Loading) {
            status
        } else {
            GeocodingStatus.Idle
        }

    private fun buildAddressKey(
        street: String,
        number: String,
        neighbor: String,
        city: String,
        state: String,
    ): String =
        listOf(street, number, neighbor, city, state)
            .joinToString(separator = "|") { part ->
                part.trim().replace(WHITESPACE_REGEX, " ").lowercase()
            }

    private fun validateAddressForGeocoding(
        state: ConfigurationUiState,
    ): Map<ConfigurationField, ConfigurationValidationError> {
        val errors = mutableMapOf<ConfigurationField, ConfigurationValidationError>()

        if (state.street.isBlank()) {
            errors[ConfigurationField.STREET] = ConfigurationValidationError.Required
        }

        val trimmedNumber = state.number.trim()
        if (trimmedNumber.isEmpty()) {
            errors[ConfigurationField.NUMBER] = ConfigurationValidationError.Required
        } else {
            val numericValue = trimmedNumber.toIntOrNull()
            if (numericValue == null || numericValue <= 0) {
                errors[ConfigurationField.NUMBER] = ConfigurationValidationError.InvalidNumber
            }
        }

        if (state.neighbor.isBlank()) {
            errors[ConfigurationField.NEIGHBOR] = ConfigurationValidationError.Required
        }

        if (state.city.isBlank()) {
            errors[ConfigurationField.CITY] = ConfigurationValidationError.Required
        }

        return errors
    }

    private fun validate(state: ConfigurationUiState): Map<ConfigurationField, ConfigurationValidationError> {
        val errors = validateAddressForGeocoding(state).toMutableMap()

        val trimmedState = state.state.trim()
        if (trimmedState.isEmpty()) {
            errors[ConfigurationField.STATE] = ConfigurationValidationError.Required
        } else if (trimmedState.length != 2 || !trimmedState.all(Char::isLetter)) {
            errors[ConfigurationField.STATE] = ConfigurationValidationError.InvalidStateCode
        }

        return errors
    }

    private sealed interface GeocodingLookupResult {
        data class Success(val coordenadas: Coordenadas) : GeocodingLookupResult

        data object NoResults : GeocodingLookupResult

        data object Error : GeocodingLookupResult
    }

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val GEOCODING_FIELDS =
            setOf(
                ConfigurationField.STREET,
                ConfigurationField.NUMBER,
                ConfigurationField.NEIGHBOR,
                ConfigurationField.CITY,
            )

        fun provideFactory(
            configuracaoRepository: ConfiguracaoRepository,
            geocodificacaoRepository: GeocodificacaoRepository,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ConfigurationViewModel(
                        configuracaoRepository = configuracaoRepository,
                        geocodificacaoRepository = geocodificacaoRepository,
                    )
                }
            }
    }
}
