package com.photomax.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.photomax.app.R
import com.photomax.app.ui.components.Explanation
import com.photomax.app.ui.components.PreviewScreen
import com.photomax.app.ui.components.ScreenFrame
import com.photomax.app.ui.components.ScreenPreviews

/** Explica por qué hace falta la cámara cuando el permiso está negado. */
@Composable
fun PermissionScreen(
    permission: CameraPermission,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Cuando el sistema ya no pregunta, pedir el permiso no haría nada: solo queda Ajustes.
    val onlySettings = permission == CameraPermission.DENIED_FOREVER
    ScreenFrame(
        modifier = modifier,
        image = {
            Explanation(
                title = stringResource(R.string.permission_title),
                body = stringResource(R.string.permission_reason),
                steps = if (onlySettings) stringResource(R.string.permission_steps) else null,
            )
        },
        controls = {
            Button(
                onClick = if (onlySettings) onOpenSettings else onRequest,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).heightIn(min = 72.dp),
            ) {
                Text(
                    text = stringResource(
                        if (onlySettings) R.string.permission_open_settings else R.string.permission_allow,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}

@ScreenPreviews
@Composable
private fun DeniedPreview() = PreviewScreen {
    PermissionScreen(CameraPermission.DENIED, onRequest = {}, onOpenSettings = {})
}

@ScreenPreviews
@Composable
private fun DeniedForeverPreview() = PreviewScreen {
    PermissionScreen(CameraPermission.DENIED_FOREVER, onRequest = {}, onOpenSettings = {})
}
