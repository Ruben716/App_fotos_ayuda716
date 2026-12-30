package com.photomax.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photomax.app.R
import com.photomax.app.ui.dial.ControlState
import com.photomax.app.ui.theme.Chalk

internal val AutoChipHeight = 24.dp

/** El valor vigente en grande y, debajo, quién lo decide. Tocarlo pasa de Auto a manual y de vuelta. */
@Composable
internal fun Readout(
    dial: ControlState,
    enabled: Boolean,
    width: Dp,
    valueHeight: Dp,
    onToggleAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color by animateColorAsState(dial.color, label = "valor")
    // Llena el hueco, sin importar el tamaño de letra del sistema.
    val largest = with(LocalDensity.current) { (valueHeight * 0.86f).coerceAtMost(42.dp).toSp() }
    val description = stringResource(R.string.auto_of, stringResource(dial.control.fullName))
    Column(
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(20.dp))
            .toggleable(value = !dial.isManual, enabled = enabled, role = Role.Switch) { onToggleAuto() }
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(valueHeight).clearAndSetSemantics {}, Alignment.Center) {
            BasicText(
                text = dial.mark.readout(),
                style = MaterialTheme.typography.displaySmall,
                color = ColorProducer { color },
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = largest, stepSize = 0.5.sp),
            )
        }
        AutoChip(isOn = !dial.isManual, Modifier.clearAndSetSemantics {})
    }
}

@Composable
private fun AutoChip(isOn: Boolean, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (isOn) Chalk else Color.Transparent, label = "fondo")
    val text by animateColorAsState(if (isOn) Color.Black else Chalk, label = "texto")
    Box(
        modifier = modifier
            .width(58.dp)
            .height(AutoChipHeight)
            .background(fill, CircleShape)
            .border(1.5.dp, if (isOn) Color.Transparent else Chalk.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.auto_chip), color = text, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
