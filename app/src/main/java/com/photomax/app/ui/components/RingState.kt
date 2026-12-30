package com.photomax.app.ui.components

import androidx.compose.animation.core.FloatExponentialDecaySpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.photomax.app.ui.dial.DialMark
import com.photomax.app.ui.dial.nearestIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * El giro del anillo. Mientras decide la cámara, la sigue; cuando la persona lo gira, va con el dedo, se desliza
 * al soltarlo y termina siempre en una marca.
 */
@Stable
internal class RingState(private val scope: CoroutineScope, private val marks: List<DialMark>, angle: Float) {
    /** Grados de la escala que están bajo el índice. */
    var angle by mutableFloatStateOf(angle)
        private set

    /** Lo está moviendo la persona, o todavía se desliza por su impulso. */
    var isTurning by mutableStateOf(false)
        private set

    private var velocity = 0f
    private var motion: Job? = null
    private var lastIndex = marks.nearestIndex(angle)
    private val angles = marks.first().angle..marks.last().angle

    /** Va hacia [target] sin que cuente como giro. */
    fun follow(target: Float) {
        if (isTurning) return
        motion?.cancel()
        motion = scope.launch { glideTo(target, stiffness = Spring.StiffnessLow) {} }
    }

    fun grab() {
        motion?.cancel()
        velocity = 0f
        lastIndex = marks.nearestIndex(angle)
        isTurning = true
    }

    /** Avisa con [onMark] cada marca que pasa bajo el índice. */
    fun turnBy(degrees: Float, onMark: (index: Int) -> Unit) {
        // Más allá de los extremos cede cada vez menos, para que se sienta el tope.
        val isPastTheEnd = (angle < angles.start && degrees < 0) || (angle > angles.endInclusive && degrees > 0)
        moveTo(angle + if (isPastTheEnd) degrees * 0.2f else degrees, onMark)
    }

    /** Suelta el anillo a [velocity] grados por segundo. */
    fun release(velocity: Float, onMark: (index: Int) -> Unit) {
        this.velocity = velocity
        val natural = FloatExponentialDecaySpec(frictionMultiplier = 2.5f).getTargetValue(angle, velocity)
        turnTo(marks.nearestIndex(natural), onMark)
    }

    private fun turnTo(index: Int, onMark: (index: Int) -> Unit) {
        motion?.cancel()
        isTurning = true
        motion = scope.launch {
            glideTo(marks[index].angle, stiffness = Spring.StiffnessMediumLow, onMark)
            // Solo si llega. Cuando algo lo interrumpe, quien lo hizo ya decidió si el anillo sigue girando.
            isTurning = false
        }
    }

    fun stop() {
        motion?.cancel()
    }

    private suspend fun glideTo(target: Float, stiffness: Float, onMark: (index: Int) -> Unit) =
        animate(angle, target, velocity, spring(stiffness = stiffness, visibilityThreshold = 0.02f)) { value, speed ->
            velocity = speed
            moveTo(value, onMark)
        }

    private fun moveTo(value: Float, onMark: (index: Int) -> Unit) {
        angle = value.coerceIn(angles.start - MAX_OVERTURN, angles.endInclusive + MAX_OVERTURN)
        val index = marks.nearestIndex(angle)
        if (index != lastIndex) {
            lastIndex = index
            onMark(index)
        }
    }

    private companion object {
        const val MAX_OVERTURN = 6f
    }
}
