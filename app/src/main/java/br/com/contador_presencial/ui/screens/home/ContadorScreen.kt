package br.com.contador_presencial.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.contador_presencial.ContadorPresencialApplication
import br.com.contador_presencial.R
import br.com.contador_presencial.domain.model.GeofenceStatus
import br.com.contador_presencial.ui.components.GeofenceStatusCard
import br.com.contador_presencial.ui.components.rememberGeofencePermissionActions
import br.com.contador_presencial.ui.theme.Contador_presencialTheme

@Composable
fun ContadorScreen(
    onNavigateToConfiguration: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as ContadorPresencialApplication
    val viewModel: ContadorViewModel =
        viewModel(
            factory =
                ContadorViewModel.provideFactory(
                    historicoVisitasRepository = application.appContainer.historicoVisitasRepository,
                    configuracaoRepository = application.appContainer.configuracaoRepository,
                    geofenceRepository = application.appContainer.geofenceRepository,
                ),
        )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionActions =
        rememberGeofencePermissionActions(
            onPermissionsUpdated = viewModel::refreshGeofence,
        )

    ContadorContent(
        uiState = uiState,
        onNavigateToConfiguration = onNavigateToConfiguration,
        onRequestForegroundPermission = permissionActions.requestForegroundPermission,
        onRequestBackgroundPermission = permissionActions.requestBackgroundPermission,
        onOpenAppSettings = permissionActions.openAppSettings,
        onRetryGeofenceSync = viewModel::refreshGeofence,
        modifier = modifier,
    )
}

@Composable
fun ContadorContent(
    uiState: ContadorUiState,
    onNavigateToConfiguration: () -> Unit,
    modifier: Modifier = Modifier,
    onRequestForegroundPermission: () -> Unit = {},
    onRequestBackgroundPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onRetryGeofenceSync: () -> Unit = {},
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.presencial_realizado),
                style = MaterialTheme.typography.titleMedium,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = uiState.visitCount.toString(),
                style = MaterialTheme.typography.displayLarge,
            )

            Spacer(modifier = Modifier.height(24.dp))

            GeofenceStatusCard(
                geofenceStatus = uiState.geofenceStatus,
                lastVisitDateFormatted = uiState.lastVisitDateFormatted,
                showLastVisitInfo = true,
                onConfigureAddress = onNavigateToConfiguration,
                onRequestForegroundPermission = onRequestForegroundPermission,
                onRequestBackgroundPermission = onRequestBackgroundPermission,
                onOpenAppSettings = onOpenAppSettings,
                onRetrySync = onRetryGeofenceSync,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onNavigateToConfiguration,
                ) {
                    Text(text = stringResource(R.string.configurations))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun ContadorScreenPreview() {
    Contador_presencialTheme {
        ContadorContent(
            uiState =
                ContadorUiState(
                    visitCount = 5,
                    lastVisitDateFormatted = "11/12/2026",
                    geofenceStatus =
                        GeofenceStatus.Active(
                            latitude = -22.915432,
                            longitude = -43.230123,
                            radiusMeters = 100f,
                        ),
                ),
            onNavigateToConfiguration = {},
        )
    }
}
