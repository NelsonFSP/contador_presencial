package br.com.contador_presencial.domain.model

/**
 * Motivos possíveis de falha ao configurar ou sincronizar a cerca virtual.
 */
enum class GeofenceErrorReason {
    GEOFENCE_NOT_AVAILABLE,
    PERMISSION_DENIED,
    PLAY_SERVICES_ERROR,
    UNKNOWN,
}

/**
 * Estado atual da cerca virtual (geofencing) associada ao endereço configurado.
 */
sealed interface GeofenceStatus {
    data object NoCoordinates : GeofenceStatus

    data object MissingForegroundPermission : GeofenceStatus

    data object MissingBackgroundPermission : GeofenceStatus

    data class Active(
        val latitude: Double,
        val longitude: Double,
        val radiusMeters: Float,
    ) : GeofenceStatus

    data class Error(
        val reason: GeofenceErrorReason,
    ) : GeofenceStatus
}

/**
 * Resultado do processamento de um evento de entrada na cerca virtual.
 */
sealed interface GeofenceEnterResult {
    data class Recorded(
        val dataVisita: String,
    ) : GeofenceEnterResult

    data class AlreadyRecordedToday(
        val dataVisita: String,
    ) : GeofenceEnterResult

    data object NoConfiguredLocation : GeofenceEnterResult

    data object Ignored : GeofenceEnterResult
}
