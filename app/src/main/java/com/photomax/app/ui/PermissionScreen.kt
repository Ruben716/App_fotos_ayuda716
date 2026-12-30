package com.photomax.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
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
import com.photomax.app.ui.components.LensLayout
import com.photomax.app.ui.components.LensRing

/** Explica por qué hace falta la cámara cuando el permiso está negado. */
@Composable
fun PermissionScreen(
    permission: CameraPermission,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    systemBars: PaddingValues = WindowInsets.systemBars.asPaddingValues(),
) {
    // Cuando el sistema ya no pregunta, pedir el permiso no haría nada: solo queda Ajustes.
    val onlySettings = permission == CameraPermission.DENIED_FOREVER
    LensLayout(
        systemBars = systemBars,
        modifier = modifier,
        image = {
            Explanation(
                title = stringResource(R.string.permission_title),
                body = stringResource(if (onlySettings) R.string.permission_steps else R.string.permission_reason),
            )
        },
        deck = {
            LensRing(dial = null, plan.ring, enabled = false, onTurn = { _, _ -> }, onBackToAuto = {}, ringSlot)
            Button(
                onClick = if (onlySettings) onOpenSettings else onRequest,
                shape = CircleShape,
                modifier = Modifier
                    .fromLensCenter(y = -plan.ring.glass / 4)
                    .widthIn(max = plan.ring.glass * 1.75f)
                    .heightIn(min = 60.dp),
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
