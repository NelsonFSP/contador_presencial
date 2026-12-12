package br.com.contador_presencial.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.contador_presencial.R
import br.com.contador_presencial.domain.model.GeofenceErrorReason
import br.com.contador_presencial.domain.model.GeofenceStatus
import kotlin.math.roundToInt

/**
 * Cartão reutilizável para exibir o estado da cerca virtual (Geofencing) e oferecer
 * ações de permissão ou sincronização sem bloquear o fluxo da tela.
 */
@Composable
fun GeofenceStatusCard(
    geofenceStatus: GeofenceStatus,
    modifier: Modifier = Modifier,
    lastVisitDateFormatted: String? = null,
    showLastVisitInfo: Boolean = false,
    onConfigureAddress: (() -> Unit)? = null,
    onRequestForegroundPermission: () -> Unit = {},
    onRequestBackgroundPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onRetrySync: () -> Unit = {},
) {
    val containerColor =
        when (geofenceStatus) {
            is GeofenceStatus.Active -> MaterialTheme.colorScheme.secondaryContainer
            is GeofenceStatus.Error -> MaterialTheme.colorScheme.errorContainer
            GeofenceStatus.MissingForegroundPermission,
            GeofenceStatus.MissingBackgroundPermission,
            -> MaterialTheme.colorScheme.tertiaryContainer
            GeofenceStatus.NoCoordinates -> MaterialTheme.colorScheme.surfaceVariant
        }

    val contentColor =
        when (geofenceStatus) {
            is GeofenceStatus.Active -> MaterialTheme.colorScheme.onSecondaryContainer
            is GeofenceStatus.Error -> MaterialTheme.colorScheme.onErrorContainer
            GeofenceStatus.MissingForegroundPermission,
            GeofenceStatus.MissingBackgroundPermission,
            -> MaterialTheme.colorScheme.onTertiaryContainer
            GeofenceStatus.NoCoordinates -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    val titleText =
        when (geofenceStatus) {
            GeofenceStatus.NoCoordinates -> stringResource(R.string.geofence_status_no_coordinates_title)
            GeofenceStatus.MissingForegroundPermission ->
                stringResource(R.string.geofence_status_missing_foreground_title)
            GeofenceStatus.MissingBackgroundPermission ->
                stringResource(R.string.geofence_status_missing_background_title)
            is GeofenceStatus.Active -> stringResource(R.string.geofence_status_active_title)
            is GeofenceStatus.Error -> stringResource(R.string.geofence_status_error_title)
        }

    val descriptionText =
        when (geofenceStatus) {
            GeofenceStatus.NoCoordinates ->
                stringResource(R.string.geofence_status_no_coordinates_description)
            GeofenceStatus.MissingForegroundPermission ->
                stringResource(R.string.geofence_status_missing_foreground_description)
            GeofenceStatus.MissingBackgroundPermission ->
                stringResource(R.string.geofence_status_missing_background_description)
            is GeofenceStatus.Active ->
                stringResource(
                    R.string.geofence_status_active_radius,
                    geofenceStatus.radiusMeters.roundToInt(),
                )
            is GeofenceStatus.Error ->
                when (geofenceStatus.reason) {
                    GeofenceErrorReason.GEOFENCE_NOT_AVAILABLE ->
                        stringResource(R.string.geofence_error_not_available)
                    GeofenceErrorReason.PERMISSION_DENIED ->
                        stringResource(R.string.geofence_error_permission_denied)
                    GeofenceErrorReason.PLAY_SERVICES_ERROR ->
                        stringResource(R.string.geofence_error_play_services)
                    GeofenceErrorReason.UNKNOWN ->
                        stringResource(R.string.geofence_error_unknown)
                }
        }

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleSmall,
                color = contentColor,
            )

            Text(
                text = descriptionText,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
            )

            if (showLastVisitInfo) {
                val visitInfoText =
                    if (lastVisitDateFormatted != null) {
                        stringResource(R.string.last_auto_visit_label, lastVisitDateFormatted)
                    } else {
                        stringResource(R.string.no_visits_recorded_yet)
                    }
                Text(
                    text = visitInfoText,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor,
                )
            }

            when (geofenceStatus) {
                GeofenceStatus.NoCoordinates -> {
                    if (onConfigureAddress != null) {
                        TextButton(onClick = onConfigureAddress) {
                            Text(text = stringResource(R.string.geofence_configure_address_action))
                        }
                    }
                }

                GeofenceStatus.MissingForegroundPermission -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRequestForegroundPermission) {
                            Text(text = stringResource(R.string.geofence_grant_location_action))
                        }
                        TextButton(onClick = onOpenAppSettings) {
                            Text(text = stringResource(R.string.geofence_open_settings_action))
                        }
                    }
                }

                GeofenceStatus.MissingBackgroundPermission -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRequestBackgroundPermission) {
                            Text(text = stringResource(R.string.geofence_grant_background_action))
                        }
                        TextButton(onClick = onOpenAppSettings) {
                            Text(text = stringResource(R.string.geofence_open_settings_action))
                        }
                    }
                }

                is GeofenceStatus.Error -> {
                    TextButton(onClick = onRetrySync) {
                        Text(text = stringResource(R.string.geofence_retry_action))
                    }
                }

                is GeofenceStatus.Active -> Unit
            }
        }
    }
}
