package com.photomax.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import com.photomax.app.R
import com.photomax.app.ui.HistogramAvailability
import com.photomax.app.ui.theme.Chalk
import com.photomax.app.ui.theme.Fog
import com.photomax.app.ui.theme.Pewter

/** Enciende y apaga lo que se dibuja encima de la imagen. */
@Composable
internal fun AidsMenu(
    grid: Boolean,
    onGrid: (Boolean) -> Unit,
    histogram: Boolean,
    histogramAvailability: HistogramAvailability,
    onHistogram: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        RoundButton(onClick = { isOpen = true }, description = stringResource(R.string.aids_button)) {
            Icon(painterResource(R.drawable.ic_aids), contentDescription = null, tint = Chalk)
        }
        FloatingMenu(isOpen, onDismiss = { isOpen = false }, alignment = Alignment.End) {
            SwitchRow(
                icon = painterResource(R.drawable.ic_grid),
                title = stringResource(R.string.grid),
                isOn = grid,
                onChange = onGrid,
            )
            SwitchRow(
                icon = painterResource(R.drawable.ic_histogram),
                title = stringResource(R.string.histogram),
                isOn = histogram && histogramAvailability == HistogramAvailability.AVAILABLE,
                onChange = onHistogram,
                unavailable = when (histogramAvailability) {
                    HistogramAvailability.AVAILABLE -> null
                    HistogramAvailability.NOT_WITH_THIS_FORMAT -> stringResource(R.string.histogram_not_with_format)
                    HistogramAvailability.NEVER -> stringResource(R.string.histogram_never)
                },
            )
        }
    }
}

@Composable
private fun SwitchRow(
    icon: Painter,
    title: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    unavailable: String? = null,
) = MenuRow(
    title = title,
    detail = unavailable,
    modifier = Modifier.toggleable(isOn, enabled = unavailable == null, role = Role.Switch, onValueChange = onChange),
    leading = { Icon(icon, contentDescription = null, tint = if (unavailable == null) Chalk else Pewter) },
    // Un interruptor que no se puede mover solo confunde: la explicación ya dice por qué.
    trailing = {
        if (unavailable == null) {
            Switch(
                checked = isOn,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = Chalk,
                    uncheckedThumbColor = Fog,
                    uncheckedTrackColor = Color.Transparent,
                    uncheckedBorderColor = Pewter,
                ),
            )
        }
    },
)
