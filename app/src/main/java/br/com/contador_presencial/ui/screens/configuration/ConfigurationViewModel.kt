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
import br.com.contador_presencial.domain.repository.GeofenceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * ViewModel responsável por carregar, geocodificar, validar, persistir as configurações
 * do usuário e sincronizar a cerca virtual com as coordenadas salvas.
 */
class ConfigurationViewModel(
    private val configuracaoRepository: ConfiguracaoRepository,
    private val geocodificacaoRepository: GeocodificacaoRepository,
    private val geofenceRepository: GeofenceRepository,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            ConfigurationUiState(
                geofenceStatus = geofenceRepository.status.value,
            ),
        )
    val uiState: StateFlow<ConfigurationUiState> = _uiState.asStateFlow()

    private var persistedAutorId: UUID? = null
    private var persistedEnderecoId: UUID? = null
    private var persistedComplemento: String? = null
    private var persistedLatitude: Double? = null
    private var persistedLongitude: Double? = null
    private var persistedEndereco: Endereco? = null
    private var hasUserEdited: Boolean = false
    private var lastResolvedAddressKey: String? = null

    init {
        observeGeofenceStatus()
        loadConfiguration()
    }

    private fun observeGeofenceStatus() {
        viewModelScope.launch {
            geofenceRepository.status.collect { geofenceStatus ->
                _uiState.update { current ->
                    if (current.geofenceStatus == geofenceStatus) {
                        current
                    } else {
                        current.copy(geofenceStatus = geofenceStatus)
                    }
                }
            }
        }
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
                persistedEndereco = endereco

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

                geofenceRepository.syncGeofence(endereco)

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
                            geofenceRadiusMeters =
                                endereco?.raioMetros?.toInt()?.toString()
                                    ?: current.geofenceRadiusMeters,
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

    fun onGeofenceRadiusChange(value: String) {
        if (!value.all { it.isDigit() }) return
        hasUserEdited = true
        _uiState.update { current ->
            current.copy(
                geofenceRadiusMeters = value,
                fieldErrors = current.fieldErrors - ConfigurationField.GEOFENCE_RADIUS,
                status = ConfigurationStatus.Idle,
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

    fun refreshGeofence() {
        viewModelScope.launch {
            try {
                geofenceRepository.syncGeofence(persistedEndereco)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // O estado de erro já é exposto pelo GeofenceRepository.
            }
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
        val parsedRadius = current.geofenceRadiusMeters.trim().toFloat()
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
                raioMetros = parsedRadius,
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
                val saved =
                    configuracaoRepository.saveConfiguracao(
                        autor = autor,
                        endereco = enderecoToSave,
                    )
                persistedAutorId = saved.autor?.id ?: autorId
                persistedEnderecoId = saved.endereco?.id ?: enderecoId
                persistedComplemento = saved.endereco?.complemento
                persistedLatitude = saved.endereco?.latitude
                persistedLongitude = saved.endereco?.longitude
                persistedEndereco = saved.endereco ?: enderecoToSave
                if (resolvedAddressKey != null && persistedLatitude != null && persistedLongitude != null) {
                    lastResolvedAddressKey = resolvedAddressKey
                }

                val nextGeofenceStatus = geofenceRepository.syncGeofence(persistedEndereco)

                _uiState.update { state ->
                    state.copy(
                        street = normalizedStreet,
                        number = parsedNumber.toString(),
                        neighbor = normalizedNeighbor,
                        city = normalizedCity,
                        state = normalizedState,
                        geofenceRadiusMeters = parsedRadius.toInt().toString(),
                        latitude = persistedLatitude,
                        longitude = persistedLongitude,
                        geocodingStatus = nextGeocodingStatus,
                        geofenceStatus = nextGeofenceStatus,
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

    private fun validate(state: ConfigurationUiState): Map<ConfigurationField, ConfigurationValidationError> {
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

        val trimmedState = state.state.trim()
        if (trimmedState.isEmpty()) {
            errors[ConfigurationField.STATE] = ConfigurationValidationError.Required
        } else if (trimmedState.length != 2 || !trimmedState.all(Char::isLetter)) {
            errors[ConfigurationField.STATE] = ConfigurationValidationError.InvalidStateCode
        }

        val trimmedRadius = state.geofenceRadiusMeters.trim()
        if (trimmedRadius.isEmpty()) {
            errors[ConfigurationField.GEOFENCE_RADIUS] = ConfigurationValidationError.Required
        } else {
            val radiusValue = trimmedRadius.toFloatOrNull()
            if (radiusValue == null ||
                radiusValue < Endereco.MIN_GEOFENCE_RADIUS_METERS ||
                radiusValue > Endereco.MAX_GEOFENCE_RADIUS_METERS
            ) {
                errors[ConfigurationField.GEOFENCE_RADIUS] = ConfigurationValidationError.InvalidGeofenceRadius
            }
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

        fun provideFactory(
            configuracaoRepository: ConfiguracaoRepository,
            geocodificacaoRepository: GeocodificacaoRepository,
            geofenceRepository: GeofenceRepository,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ConfigurationViewModel(
                        configuracaoRepository = configuracaoRepository,
                        geocodificacaoRepository = geocodificacaoRepository,
                        geofenceRepository = geofenceRepository,
                    )
                }
            }
    }
}
