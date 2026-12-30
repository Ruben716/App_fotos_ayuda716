package com.photomax.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.photomax.app.R
import com.photomax.app.camera.Light
import com.photomax.app.ui.dial.Control
import com.photomax.app.ui.dial.ControlState
import com.photomax.app.ui.dial.DialMark
import com.photomax.app.ui.dial.Engraving
import com.photomax.app.ui.theme.Chalk
import com.photomax.app.ui.theme.EngravedAmber
import com.photomax.app.ui.theme.EngravedBlue
import com.photomax.app.ui.theme.EngravedGreen
import com.photomax.app.ui.theme.EngravedPink

@get:StringRes
internal val Control.shortName: Int
    get() = when (this) {
        Control.ISO -> R.string.iso
        Control.SHUTTER -> R.string.shutter_speed
        Control.FOCUS -> R.string.focus
        Control.WHITE_BALANCE -> R.string.white_balance_short
    }

/** Para el lector de pantalla, que no ve que «Blancos» está junto a los demás ajustes. */
@get:StringRes
internal val Control.fullName: Int
    get() = if (this == Control.WHITE_BALANCE) R.string.white_balance else shortName

/** Blanco mientras decide la cámara; el color del control cuando decide la persona. */
internal val ControlState.color: Color
    get() = if (!isManual) Chalk else when (control) {
        Control.ISO -> EngravedAmber
        Control.SHUTTER -> EngravedBlue
        Control.FOCUS -> EngravedGreen
        Control.WHITE_BALANCE -> EngravedPink
    }

/** El valor como se lee en la tira y dentro del lente. */
@Composable
internal fun DialMark?.readout(): String = when (val engraving = this?.engraving) {
    is Engraving.Symbol -> stringResource(engraving.light.label)
    Engraving.Automatic -> stringResource(R.string.auto)
    // Sin marca, la cámara decide y todavía no informa qué usó.
    else -> this?.text ?: stringResource(R.string.auto)
}

@get:StringRes
internal val Light.label: Int
    get() = when (this) {
        Light.INCANDESCENT -> R.string.light_incandescent
        Light.WARM_FLUORESCENT -> R.string.light_warm_fluorescent
        Light.FLUORESCENT -> R.string.light_fluorescent
        Light.DAYLIGHT -> R.string.light_daylight
        Light.CLOUDY -> R.string.light_cloudy
        Light.SHADE -> R.string.light_shade
        Light.TWILIGHT -> R.string.light_twilight
    }

@get:DrawableRes
internal val Light.icon: Int
    get() = when (this) {
        Light.INCANDESCENT -> R.drawable.ic_light_incandescent
        Light.WARM_FLUORESCENT -> R.drawable.ic_light_warm_fluorescent
        Light.FLUORESCENT -> R.drawable.ic_light_fluorescent
        Light.DAYLIGHT -> R.drawable.ic_light_daylight
        Light.CLOUDY -> R.drawable.ic_light_cloudy
        Light.SHADE -> R.drawable.ic_light_shade
        Light.TWILIGHT -> R.drawable.ic_light_twilight
    }
