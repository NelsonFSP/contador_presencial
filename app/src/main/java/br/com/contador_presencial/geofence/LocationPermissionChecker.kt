package br.com.contador_presencial.geofence

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Abstração para verificação de permissões de localização exigidas para geofencing.
 */
interface LocationPermissionChecker {
    fun hasFineLocationPermission(): Boolean

    fun hasBackgroundLocationPermission(): Boolean
}

class AndroidLocationPermissionChecker(
    context: Context,
) : LocationPermissionChecker {
    private val appContext = context.applicationContext

    override fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    override fun hasBackgroundLocationPermission(): Boolean =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            true
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        }
}
