package com.photomax.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.photomax.app.ui.theme.PhotomaxTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** El ajuste de la letra, medido por Android con la letra de la app. No necesita cámara. */
@RunWith(AndroidJUnit4::class)
class FitInOneLineTest {

    @get:Rule
    val compose = createComposeRule()

    private fun layout(text: String, height: Dp = 60.dp): TextLayoutResult {
        lateinit var layout: TextLayoutResult
        compose.setContent {
            Box(Modifier.size(120.dp, height)) {
                BasicText(
                    text = text,
                    style = PhotomaxTypography.displaySmall,
                    maxLines = 1,
                    autoSize = FitInOneLine(40.sp),
                    onTextLayout = { layout = it },
                )
            }
        }
        compose.waitForIdle()
        return layout
    }

    @Test
    fun aValueThatFitsKeepsTheLargestSize() {
        assertEquals(40.sp, layout("1/60").layoutInput.style.fontSize)
    }

    @Test
    fun aLongValueShrinksJustEnough() {
        val layout = layout("Incandescente")

        assertFalse(layout.hasVisualOverflow)
        assertEquals(1, layout.lineCount)
        // Aprovecha el ancho: no se achica de más.
        assertTrue(layout.size.width > 0.93f * layout.layoutInput.constraints.maxWidth)
    }

    @Test
    fun aLowSpaceShrinksItToo() {
        val layout = layout("1/60", height = 30.dp)

        assertFalse(layout.hasVisualOverflow)
        assertTrue(layout.size.height > 0.93f * layout.layoutInput.constraints.maxHeight)
    }
}
