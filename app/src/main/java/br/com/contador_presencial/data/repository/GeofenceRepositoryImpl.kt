package br.com.contador_presencial.data.repository

import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.GeofenceErrorReason
import br.com.contador_presencial.domain.model.GeofenceStatus
import br.com.contador_presencial.domain.repository.GeofenceRepository
import br.com.contador_presencial.geofence.GeofenceClientGateway
import br.com.contador_presencial.geofence.GeofenceConstants
import br.com.contador_presencial.geofence.LocationPermissionChecker
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.GeofenceStatusCodes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Implementação de [GeofenceRepository] responsável por sincronizar a cerca virtual
 * com as coordenadas salvas e refletir o estado de permissões/execução.
 */
class GeofenceRepositoryImpl(
    private val geofenceClientGateway: GeofenceClientGateway,
    private val permissionChecker: LocationPermissionChecker,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : GeofenceRepository {
    private val syncMutex = Mutex()

    private val _status = MutableStateFlow<GeofenceStatus>(GeofenceStatus.NoCoordinates)
    override val status: StateFlow<GeofenceStatus> = _status.asStateFlow()

    override fun hasFineLocationPermission(): Boolean = permissionChecker.hasFineLocationPermission()

    override fun hasBackgroundLocationPermission(): Boolean = permissionChecker.hasBackgroundLocationPermission()

    override suspend fun syncGeofence(endereco: Endereco?): GeofenceStatus =
        withContext(ioDispatcher) {
            syncMutex.withLock {
                val latitude = endereco?.latitude
                val longitude = endereco?.longitude

                if (latitude == null || longitude == null || !hasValidCoordinates(latitude, longitude)) {
                    removeActiveGeofencesSafely()
                    return@withLock updateStatus(GeofenceStatus.NoCoordinates)
                }

                if (!permissionChecker.hasFineLocationPermission()) {
                    removeActiveGeofencesSafely()
                    return@withLock updateStatus(GeofenceStatus.MissingForegroundPermission)
                }

                if (!permissionChecker.hasBackgroundLocationPermission()) {
                    removeActiveGeofencesSafely()
                    return@withLock updateStatus(GeofenceStatus.MissingBackgroundPermission)
                }

                val sanitizedRadius =
                    endereco.raioMetros
                        .takeIf { it.isFinite() }
                        ?.coerceIn(
                            Endereco.MIN_GEOFENCE_RADIUS_METERS,
                            Endereco.MAX_GEOFENCE_RADIUS_METERS,
                        ) ?: Endereco.DEFAULT_GEOFENCE_RADIUS_METERS

                return@withLock try {
                    removeActiveGeofencesSafely()
                    geofenceClientGateway.addGeofence(
                        requestId = GeofenceConstants.WORKPLACE_GEOFENCE_ID,
                        latitude = latitude,
                        longitude = longitude,
                        radiusMeters = sanitizedRadius,
                    )
                    updateStatus(
                        GeofenceStatus.Active(
                            latitude = latitude,
                            longitude = longitude,
                            radiusMeters = sanitizedRadius,
                        ),
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: SecurityException) {
                    updateStatus(GeofenceStatus.MissingForegroundPermission)
                } catch (apiException: ApiException) {
                    updateStatus(mapApiException(apiException))
                } catch (_: Exception) {
                    updateStatus(GeofenceStatus.Error(GeofenceErrorReason.UNKNOWN))
                }
            }
        }

    private suspend fun removeActiveGeofencesSafely() {
        try {
            geofenceClientGateway.removeGeofences()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Remoção é best-effort para evitar falhas quando não há cerca registrada.
        }
    }

    private fun updateStatus(nextStatus: GeofenceStatus): GeofenceStatus {
        _status.value = nextStatus
        return nextStatus
    }

    private fun hasValidCoordinates(
        latitude: Double,
        longitude: Double,
    ): Boolean =
        latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0

    private fun mapApiException(exception: ApiException): GeofenceStatus =
        when (exception.statusCode) {
            GeofenceStatusCodes.GEOFENCE_INSUFFICIENT_LOCATION_PERMISSION -> {
                if (!permissionChecker.hasFineLocationPermission()) {
                    GeofenceStatus.MissingForegroundPermission
                } else {
                    GeofenceStatus.MissingBackgroundPermission
                }
            }

            GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE -> {
                GeofenceStatus.Error(GeofenceErrorReason.GEOFENCE_NOT_AVAILABLE)
            }

            else -> {
                GeofenceStatus.Error(GeofenceErrorReason.PLAY_SERVICES_ERROR)
            }
        }
}
