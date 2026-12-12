package br.com.contador_presencial.geofence

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.tasks.await

/**
 * Gateway isolando chamadas ao [GeofencingClient] do Google Play Services.
 */
interface GeofenceClientGateway {
    suspend fun addGeofence(
        requestId: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float,
    )

    suspend fun removeGeofences()
}

class AndroidGeofenceClientGateway(
    context: Context,
    private val geofencingClient: GeofencingClient = LocationServices.getGeofencingClient(context.applicationContext),
) : GeofenceClientGateway {
    private val appContext = context.applicationContext

    private val geofencePendingIntent: PendingIntent by lazy {
        val intent =
            Intent(appContext, GeofenceBroadcastReceiver::class.java).apply {
                action = GeofenceConstants.ACTION_GEOFENCE_EVENT
            }
        val flags =
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE
                } else {
                    0
                }
        PendingIntent.getBroadcast(appContext, 0, intent, flags)
    }

    @SuppressLint("MissingPermission")
    override suspend fun addGeofence(
        requestId: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float,
    ) {
        val geofence =
            Geofence.Builder()
                .setRequestId(requestId)
                .setCircularRegion(latitude, longitude, radiusMeters)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
                .setNotificationResponsiveness(GeofenceConstants.NOTIFICATION_RESPONSIVENESS_MS)
                .build()

        val request =
            GeofencingRequest.Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                .addGeofence(geofence)
                .build()

        geofencingClient.addGeofences(request, geofencePendingIntent).await()
    }

    override suspend fun removeGeofences() {
        geofencingClient.removeGeofences(geofencePendingIntent).await()
    }
}
