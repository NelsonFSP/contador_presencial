package br.com.contador_presencial.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Stable
class GeofencePermissionActions(
    val requestForegroundPermission: () -> Unit,
    val requestBackgroundPermission: () -> Unit,
    val openAppSettings: () -> Unit,
)

@Composable
fun rememberGeofencePermissionActions(
    onPermissionsUpdated: () -> Unit,
): GeofencePermissionActions {
    val context = LocalContext.current
    var askedForegroundOnce by rememberSaveable { mutableStateOf(false) }
    var askedBackgroundOnce by rememberSaveable { mutableStateOf(false) }

    val backgroundPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) {
            onPermissionsUpdated()
        }

    val foregroundPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            onPermissionsUpdated()
        }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onPermissionsUpdated()
    }

    return remember(context) {
        val openSettings: () -> Unit = {
            val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(intent)
        }

        GeofencePermissionActions(
            requestForegroundPermission = {
                val activity = context.findActivity()
                val canAskSystem =
                    !askedForegroundOnce ||
                        (
                            activity != null &&
                                ActivityCompat.shouldShowRequestPermissionRationale(
                                    activity,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                )
                        )
                if (canAskSystem) {
                    askedForegroundOnce = true
                    foregroundPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                } else {
                    openSettings()
                }
            },
            requestBackgroundPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val activity = context.findActivity()
                    val canAskSystem =
                        !askedBackgroundOnce ||
                            (
                                activity != null &&
                                    ActivityCompat.shouldShowRequestPermissionRationale(
                                        activity,
                                        Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                                    )
                            )
                    if (canAskSystem) {
                        askedBackgroundOnce = true
                        backgroundPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    } else {
                        openSettings()
                    }
                } else {
                    onPermissionsUpdated()
                }
            },
            openAppSettings = openSettings,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
