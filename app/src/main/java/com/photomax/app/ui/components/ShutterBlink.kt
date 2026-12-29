package com.photomax.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color

/** Oscurece la vista previa un instante cada vez que [ticks] sube, como el parpadeo de un obturador. */
@Composable
internal fun ShutterBlink(ticks: Int, modifier: Modifier = Modifier) {
    val darkness = remember { Animatable(0f) }
    // Parte del valor con que se entró a la pantalla: solo parpadea con los disparos siguientes.
    var seen by remember { mutableIntStateOf(ticks) }
    LaunchedEffect(ticks) {
        val isNewShot = ticks > seen
        seen = ticks
        if (isNewShot) {
            darkness.snapTo(1f)
            darkness.animateTo(0f, tween(durationMillis = 180, delayMillis = 40))
        }
    }
    Spacer(modifier.drawBehind { drawRect(Color.Black, alpha = darkness.value) })
}
