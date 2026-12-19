package br.com.contador_presencial.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import br.com.contador_presencial.ContadorPresencialApplication
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * [BroadcastReceiver] que recebe transições do `GeofencingClient` e delega o registro
 * diário fora da thread principal usando `goAsync()` + [Dispatchers.IO].
 */
class GeofenceBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context?,
        intent: Intent?,
    ) {
        if (context == null || intent == null) return

        val geofencingEvent = GeofencingEvent.fromIntent(intent) ?: return
        if (geofencingEvent.hasError()) {
            val errorMessage = GeofenceStatusCodes.getStatusCodeString(geofencingEvent.errorCode)
            Log.e(TAG, "Erro no evento de geofence: $errorMessage")
            return
        }

        if (geofencingEvent.geofenceTransition != Geofence.GEOFENCE_TRANSITION_ENTER) {
            return
        }

        val app = context.applicationContext as? ContadorPresencialApplication ?: return
        val triggeringIds = geofencingEvent.triggeringGeofences?.map { it.requestId }.orEmpty()
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.appContainer.geofenceTransitionHandler.handleEnterTransition(
                    triggeringRequestIds = triggeringIds,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                Log.e(TAG, "Falha ao processar entrada na geofence", ex)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "GeofenceReceiver"
    }
}
