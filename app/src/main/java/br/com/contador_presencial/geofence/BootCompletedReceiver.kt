package br.com.contador_presencial.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import br.com.contador_presencial.ContadorPresencialApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Re-sincroniza a cerca virtual salva após reinicialização do dispositivo ou atualização do app.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context?,
        intent: Intent?,
    ) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val app = context?.applicationContext as? ContadorPresencialApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.appContainer.syncGeofenceFromPersistedConfig()
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                Log.e(TAG, "Falha ao re-sincronizar geofence no boot", ex)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
