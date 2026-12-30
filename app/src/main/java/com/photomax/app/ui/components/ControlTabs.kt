package com.photomax.app.ui.components

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photomax.app.R
import com.photomax.app.ui.dial.Control
import com.photomax.app.ui.dial.ControlState
import com.photomax.app.ui.theme.Barrel
import com.photomax.app.ui.theme.Chalk
import com.photomax.app.ui.theme.Fog

private val TabShape = RoundedCornerShape(16.dp)

/** Los ajustes con su valor vigente. El elegido es el que mueve el anillo. */
@Composable
internal fun ControlTabs(
    controls: List<ControlState>,
    active: Control?,
    onSelect: (Control) -> Unit,
    onBackToAuto: (Control) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (controls.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val tabWidth = (maxWidth / controls.size).coerceAtMost(120.dp)
        Box(Modifier.width(tabWidth * controls.size).fillMaxHeight()) {
            val selected = controls.indexOfFirst { it.control == active }.coerceAtLeast(0)
            val position by animateDpAsState(tabWidth * selected, label = "pestaña")
            Box(
                Modifier
                    .offset { IntOffset(position.roundToPx(), 0) }
                    .width(tabWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 2.dp)
                    .background(Barrel, TabShape),
            )
            Row(Modifier.selectableGroup()) {
                for ((index, state) in controls.withIndex()) {
                    ControlTab(
                        state = state,
                        isSelected = index == selected,
                        onSelect = { onSelect(state.control) },
                        onBackToAuto = { onBackToAuto(state.control) },
                        modifier = Modifier.width(tabWidth).fillMaxHeight().padding(horizontal = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlTab(
    state: ControlState,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onBackToAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Con combinedClickable, cada toque simple esperaría por si viene el segundo.
    val doubleTapMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis
    var lastTap by remember { mutableLongStateOf(0L) }
    val name = stringResource(state.control.shortName)
    val value = state.mark.readout()
    val description = stringResource(
        if (state.isManual) R.string.control_manual else R.string.control_auto,
        stringResource(state.control.fullName),
        value,
    )
    val nameColor by animateColorAsState(if (isSelected) Chalk else Fog, label = "nombre")
    val valueColor by animateColorAsState(state.color, label = "valor")
    Column(
        modifier = modifier
            .clip(TabShape)
            .selectable(
                selected = isSelected,
                role = Role.Tab,
                onClick = {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastTap < doubleTapMillis) onBackToAuto() else onSelect()
                    lastTap = now
                },
            )
            .semantics { contentDescription = description }
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = name,
            color = nameColor,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
        val style = MaterialTheme.typography.titleLarge
        // De alto fijo: un valor largo se achica sin mover el nombre de su sitio.
        Box(Modifier.height(with(LocalDensity.current) { style.lineHeight.toDp() }), Alignment.Center) {
            BasicText(
                text = value,
                style = style,
                color = ColorProducer { valueColor },
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}
