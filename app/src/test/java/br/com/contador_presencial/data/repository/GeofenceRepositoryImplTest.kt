package br.com.contador_presencial.data.repository

import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.GeofenceErrorReason
import br.com.contador_presencial.domain.model.GeofenceStatus
import br.com.contador_presencial.geofence.GeofenceClientGateway
import br.com.contador_presencial.geofence.GeofenceConstants
import br.com.contador_presencial.geofence.LocationPermissionChecker
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Status
import com.google.android.gms.location.GeofenceStatusCodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class GeofenceRepositoryImplTest {
    @Test
    fun syncWithoutCoordinatesRemovesActiveGeofencesAndPublishesNoCoordinates() =
        runTest {
            val gateway = FakeGeofenceClientGateway()
            val permissions = FakeLocationPermissionChecker(fine = true, background = true)
            val repository =
                GeofenceRepositoryImpl(
                    geofenceClientGateway = gateway,
                    permissionChecker = permissions,
                    ioDispatcher = Dispatchers.Unconfined,
                )

            val status = repository.syncGeofence(null)

            assertEquals(GeofenceStatus.NoCoordinates, status)
            assertEquals(GeofenceStatus.NoCoordinates, repository.status.value)
            assertEquals(1, gateway.removeCalls)
            assertEquals(0, gateway.addCalls.size)
        }

    @Test
    fun syncWithoutForegroundPermissionPublishesMissingForegroundPermission() =
        runTest {
            val gateway = FakeGeofenceClientGateway()
            val permissions = FakeLocationPermissionChecker(fine = false, background = false)
            val repository =
                GeofenceRepositoryImpl(
                    geofenceClientGateway = gateway,
                    permissionChecker = permissions,
                    ioDispatcher = Dispatchers.Unconfined,
                )

            val status = repository.syncGeofence(sampleEndereco())

            assertEquals(GeofenceStatus.MissingForegroundPermission, status)
            assertEquals(1, gateway.removeCalls)
            assertEquals(0, gateway.addCalls.size)
        }

    @Test
    fun syncWithoutBackgroundPermissionPublishesMissingBackgroundPermission() =
        runTest {
            val gateway = FakeGeofenceClientGateway()
            val permissions = FakeLocationPermissionChecker(fine = true, background = false)
            val repository =
                GeofenceRepositoryImpl(
                    geofenceClientGateway = gateway,
                    permissionChecker = permissions,
                    ioDispatcher = Dispatchers.Unconfined,
                )

            val status = repository.syncGeofence(sampleEndereco())

            assertEquals(GeofenceStatus.MissingBackgroundPermission, status)
            assertEquals(1, gateway.removeCalls)
            assertEquals(0, gateway.addCalls.size)
        }

    @Test
    fun syncWithValidCoordinatesAndPermissionsRegistersGeofenceAndPublishesActive() =
        runTest {
            val gateway = FakeGeofenceClientGateway()
            val permissions = FakeLocationPermissionChecker(fine = true, background = true)
            val repository =
                GeofenceRepositoryImpl(
                    geofenceClientGateway = gateway,
                    permissionChecker = permissions,
                    ioDispatcher = Dispatchers.Unconfined,
                )
            val endereco = sampleEndereco(latitude = -22.9154, longitude = -43.2301, raioMetros = 150f)

            val status = repository.syncGeofence(endereco)

            assertEquals(
                GeofenceStatus.Active(
                    latitude = -22.9154,
                    longitude = -43.2301,
                    radiusMeters = 150f,
                ),
                status,
            )
            assertEquals(1, gateway.addCalls.size)
            val registered = gateway.addCalls.single()
            assertEquals(GeofenceConstants.WORKPLACE_GEOFENCE_ID, registered.requestId)
            assertEquals(-22.9154, registered.latitude, 0.0001)
            assertEquals(-43.2301, registered.longitude, 0.0001)
            assertEquals(150f, registered.radiusMeters)
        }

    @Test
    fun syncMapsGeofenceNotAvailableApiExceptionToErrorStatus() =
        runTest {
            val gateway =
                FakeGeofenceClientGateway(
                    addException = ApiException(Status(GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE)),
                )
            val permissions = FakeLocationPermissionChecker(fine = true, background = true)
            val repository =
                GeofenceRepositoryImpl(
                    geofenceClientGateway = gateway,
                    permissionChecker = permissions,
                    ioDispatcher = Dispatchers.Unconfined,
                )

            val status = repository.syncGeofence(sampleEndereco())

            assertEquals(GeofenceStatus.Error(GeofenceErrorReason.GEOFENCE_NOT_AVAILABLE), status)
        }

    private fun sampleEndereco(
        latitude: Double? = -22.9,
        longitude: Double? = -43.2,
        raioMetros: Float = 100f,
    ): Endereco =
        Endereco(
            id = UUID.randomUUID(),
            rua = "Rua Maracá",
            numero = 123,
            bairro = "Tijuca",
            cidade = "Rio de Janeiro",
            uf = "RJ",
            latitude = latitude,
            longitude = longitude,
            raioMetros = raioMetros,
        )
}

private class FakeLocationPermissionChecker(
    var fine: Boolean,
    var background: Boolean,
) : LocationPermissionChecker {
    override fun hasFineLocationPermission(): Boolean = fine

    override fun hasBackgroundLocationPermission(): Boolean = background
}

private data class AddedGeofenceCall(
    val requestId: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float,
)

private class FakeGeofenceClientGateway(
    private val addException: Throwable? = null,
) : GeofenceClientGateway {
    val addCalls = mutableListOf<AddedGeofenceCall>()
    var removeCalls = 0

    override suspend fun addGeofence(
        requestId: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float,
    ) {
        if (addException != null) throw addException
        addCalls.add(AddedGeofenceCall(requestId, latitude, longitude, radiusMeters))
    }

    override suspend fun removeGeofences() {
        removeCalls++
    }
}
