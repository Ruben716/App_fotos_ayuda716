package com.photomax.app.camera

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.graphics.ImageFormat
import android.media.ExifInterface
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.camera.core.SurfaceRequest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import kotlin.time.Duration.Companion.seconds

/** Usa el motor de verdad con las cámaras del equipo, sea celular o emulador. */
abstract class EngineTest {

    @get:Rule
    val cameraPermission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    protected val context: Context = ApplicationProvider.getApplicationContext()
    protected val gallery: ContentResolver = context.contentResolver
    protected val owner: LifecycleOwner get() = testOwner
    private val testOwner = TestOwner()
    private val sessions = Job()
    protected val screen = CoroutineScope(sessions + Dispatchers.Main.immediate)
    protected val photos = mutableListOf<Uri>()

    @Before
    fun showOwner() = moveOwnerTo(Lifecycle.State.RESUMED)

    @After
    fun closeCameraAndDeletePhotos() {
        runBlocking { sessions.cancelAndJoin() }
        moveOwnerTo(Lifecycle.State.DESTROYED)
        // Por selección: con la dirección de una foto que ya no existe, Android lanza SecurityException.
        photos.forEach { gallery.delete(IMAGES, "${MediaColumns._ID} = ?", arrayOf(it.lastPathSegment)) }
    }

    protected fun engineWithViewfinder(context: Context = this.context): CameraXEngine {
        val engine = CameraXEngine(context)
        screen.launch { engine.surfaceRequest.filterNotNull().collect(::provideSurface) }
        return engine
    }

    /** Hace de visor: CameraX no termina de abrir la cámara hasta que alguien le da una superficie. */
    private fun provideSurface(request: SurfaceRequest) {
        val size = request.resolution
        val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.PRIVATE, 2)
        reader.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(Looper.getMainLooper()))
        request.provideSurface(reader.surface, context.mainExecutor) { reader.close() }
    }

    protected fun openCamera(engine: CameraXEngine, lens: Lens): Job =
        screen.launch { engine.runSession(owner, lens) }

    protected suspend fun shoot(engine: CameraXEngine, onShutter: () -> Unit = {}): Uri {
        val result = withTimeout(LIMIT) { engine.takePhoto(onShutter) }
        assertTrue("$result", result is PhotoResult.Saved)
        return Uri.parse((result as PhotoResult.Saved).uri).also { photos += it }
    }

    protected fun exifOf(photo: Uri): ExifInterface = gallery.openInputStream(photo)!!.use { ExifInterface(it) }

    protected suspend fun CameraXEngine.awaitReady() = status.await { it == CameraStatus.Ready }

    protected suspend fun <T> StateFlow<T>.await(condition: (T) -> Boolean): T =
        withTimeoutOrNull(LIMIT) { first(condition) } ?: throw AssertionError("Pasaron $LIMIT y sigue en $value")

    protected fun moveOwnerTo(state: Lifecycle.State) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { testOwner.lifecycle.currentState = state }

    private class TestOwner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    protected companion object {
        // El emulador sin aceleración tarda muchos segundos en abrir la cámara.
        val LIMIT = 180.seconds
        val IMAGES: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }
}
