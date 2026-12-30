package com.photomax.app

import android.Manifest
import android.content.ContentUris
import android.media.ExifInterface
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.photomax.app.ui.PreferencesChoiceStore
import com.photomax.app.ui.UserChoices
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/** La app entera, con cámara: lo que una persona ve, toca y encuentra después en la galería. */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // Va antes que la pantalla: si no, al abrir aparecería el diálogo del sistema.
    @get:Rule(order = 0)
    val cameraPermission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    /** Como recién instalada: con el formato que alguien dejó elegido en este equipo, saldrían otros archivos. */
    @get:Rule(order = 1)
    val firstUse = object : ExternalResource() {
        private val store = PreferencesChoiceStore(context)
        private val previous = store.load()

        override fun before() = store.save(UserChoices())

        override fun after() = store.save(previous)
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    private val shutter = button(R.string.shutter)

    private val photosBefore = savedPhotos()
    private val newPhotos get() = savedPhotos() - photosBefore

    @After
    fun deleteNewPhotos() = newPhotos.forEach { context.contentResolver.delete(it, null, null) }

    @Test
    fun opensReadyToShoot() {
        waitUntilReady()
    }

    @Test
    fun shutterButtonSavesOnePhoto() {
        waitUntilReady()

        compose.onNode(shutter).performClick()
        waitUntilSaved()

        assertEquals(1, newPhotos.size)
    }

    @Test
    fun holdingAVolumeKeySavesOnePhoto() {
        waitUntilReady()

        sendVolumeKey(KeyEvent.ACTION_DOWN)
        waitUntilSaved()
        waitUntilReady()
        // Mientras siga apretada, Android repite el evento; aquí llega con la cámara libre otra vez.
        for (repeat in 1..5) sendVolumeKey(KeyEvent.ACTION_DOWN, repeat)
        sendVolumeKey(KeyEvent.ACTION_UP)

        compose.onNode(shutter).assertIsEnabled()
        assertEquals(1, newPhotos.size)
    }

    @Test
    fun switchedCameraAlsoSavesPhotos() {
        waitUntilReady()

        compose.onNode(button(R.string.switch_to_front)).performClick()
        compose.waitUntilExactlyOneExists(button(R.string.switch_to_back), TIMEOUT_MILLIS)
        waitUntilReady()
        compose.onNode(shutter).performClick()
        waitUntilSaved()

        assertEquals(1, newPhotos.size)
    }

    @Test
    fun aPhotoUsesTheValueOnTheDial() {
        waitUntilReady()
        compose.onNode(isSelectable() and hasContentDescription(context.getString(R.string.iso), substring = true))
            .performClick()
        val dial = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))

        dial.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0f)) }
        compose.waitForIdle()
        val iso = dial.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        compose.onNode(shutter).performClick()
        waitUntilSaved()

        assertEquals(iso, newPhotos.single().readExif(ExifInterface.TAG_ISO_SPEED_RATINGS))
    }

    private fun Uri.readExif(tag: String): String? =
        context.contentResolver.openInputStream(this)!!.use { ExifInterface(it).getAttribute(tag) }

    private fun button(@StringRes description: Int): SemanticsMatcher =
        hasContentDescription(context.getString(description))

    private fun waitUntilReady() = compose.waitUntilExactlyOneExists(shutter and isEnabled(), TIMEOUT_MILLIS)

    private fun waitUntilSaved() =
        compose.waitUntil("hay una foto nueva en $FOLDER", TIMEOUT_MILLIS) { newPhotos.isNotEmpty() }

    /** La app debe consumir la tecla, también al soltarla: si no, asoma el panel de volumen. */
    private fun sendVolumeKey(action: Int, repeat: Int = 0) {
        val now = SystemClock.uptimeMillis()
        val event = KeyEvent(now, now, action, KeyEvent.KEYCODE_VOLUME_DOWN, repeat)
        compose.activityRule.scenario.onActivity { assertTrue(it.dispatchKeyEvent(event)) }
    }

    private fun savedPhotos(): Set<Uri> {
        val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return context.contentResolver.query(
            images,
            arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media.RELATIVE_PATH} = ?",
            arrayOf(FOLDER),
            null,
        )!!.use { cursor ->
            buildSet { while (cursor.moveToNext()) add(ContentUris.withAppendedId(images, cursor.getLong(0))) }
        }
    }

    private companion object {
        const val FOLDER = "Pictures/Photomax/"

        // Tan amplio por el emulador sin aceleración; en un celular cada espera dura un instante.
        const val TIMEOUT_MILLIS = 60_000L
    }
}
