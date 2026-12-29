package com.photomax.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.photomax.app.R

/** Raíz de la interfaz: pide el permiso de cámara y, cuando lo hay, muestra la cámara. */
@Composable
fun PhotomaxApp(viewModel: CameraViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var asked by rememberSaveable { mutableStateOf(false) }

    fun readPermission() = cameraPermission(
        granted = context.hasCameraPermission(),
        asked = asked,
        canAskAgain = activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true,
    )

    var permission by remember { mutableStateOf(readPermission()) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        // Solo cuenta si dijo que no: «Solo esta vez» caduca, y al volver hay que preguntar de nuevo.
        asked = !granted
        permission = readPermission()
    }

    // Al volver de Ajustes el permiso puede haber cambiado.
    LifecycleResumeEffect(Unit) {
        permission = readPermission()
        onPauseOrDispose {}
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (permission) {
            CameraPermission.GRANTED -> CameraRoute(viewModel)
            CameraPermission.NOT_ASKED -> LaunchedEffect(Unit) { request.launch(Manifest.permission.CAMERA) }
            CameraPermission.DENIED, CameraPermission.DENIED_FOREVER -> PermissionScreen(
                permission = permission,
                onRequest = { request.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    // Ajustes también ofrece «Preguntar siempre»: al volver, el sistema puede mostrar el diálogo.
                    asked = false
                    context.openAppSettings()
                },
            )
        }
    }
}

fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    try {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
    } catch (_: ActivityNotFoundException) {
        // Android avisa que un equipo puede no traer esta pantalla.
        Toast.makeText(this, R.string.open_settings_failed, Toast.LENGTH_LONG).show()
    }
}
