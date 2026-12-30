package com.photomax.app

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.photomax.app.camera.CameraXEngine
import com.photomax.app.ui.CameraViewModel
import com.photomax.app.ui.PhotomaxApp
import com.photomax.app.ui.PreferencesChoiceStore
import com.photomax.app.ui.hasCameraPermission
import com.photomax.app.ui.theme.PhotomaxTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CameraViewModel by viewModels {
        viewModelFactory {
            initializer { CameraViewModel(CameraXEngine(applicationContext), PreferencesChoiceStore(applicationContext)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { PhotomaxTheme { PhotomaxApp(viewModel) } }
    }

    // Las teclas de volumen disparan mientras la cámara está en pantalla. Se consumen también al
    // soltarlas para que el sistema no muestre su panel de volumen.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!isShutterKey(keyCode)) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) viewModel.onShutter()
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        isShutterKey(keyCode) || super.onKeyUp(keyCode, event)

    private fun isShutterKey(keyCode: Int): Boolean =
        (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && hasCameraPermission()
}
