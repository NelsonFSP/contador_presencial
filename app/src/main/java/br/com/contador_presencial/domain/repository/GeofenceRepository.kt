package br.com.contador_presencial.domain.repository

import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.GeofenceStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * Contrato de sincronização e monitoramento da cerca virtual (geofencing).
 */
interface GeofenceRepository {
    val status: StateFlow<GeofenceStatus>

    fun hasFineLocationPermission(): Boolean

    fun hasBackgroundLocationPermission(): Boolean

    suspend fun syncGeofence(endereco: Endereco?): GeofenceStatus
}
