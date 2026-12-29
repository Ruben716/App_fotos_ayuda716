package com.photomax.app.camera

import android.Manifest
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/** Usa el motor de verdad con las cámaras del equipo, sea celular o emulador. */
class CameraXEngineTest {

    @get:Rule
    val cameraPermission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val gallery = context.contentResolver
    private val owner = TestOwner()
    private val sessions = Job()
    private val screen = CoroutineScope(sessions + Dispatchers.Main.immediate)
    private val photos = mutableListOf<Uri>()

    @Before
    fun showOwner() = moveOwnerTo(Lifecycle.State.RESUMED)

    @After
    fun closeCameraAndDeletePhotos() {
        runBlocking { sessions.cancelAndJoin() }
        moveOwnerTo(Lifecycle.State.DESTROYED)
        // Por selección: con la dirección de una foto que ya no existe, Android lanza SecurityException.
        photos.forEach { gallery.delete(IMAGES, "${MediaColumns._ID} = ?", arrayOf(it.lastPathSegment)) }
    }

    @Test
    fun savesAFourThreeJpegInTheGallery() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        openCamera(engine, Lens.BACK)
        engine.awaitReady()

        var shutterOnMainThread: Boolean? = null
        val photo = shoot(engine) { shutterOnMainThread = Looper.getMainLooper().isCurrentThread }

        assertEquals(true, shutterOnMainThread)
        val columns = arrayOf(MediaColumns.RELATIVE_PATH, MediaColumns.MIME_TYPE, MediaColumns.IS_PENDING)
        gallery.query(photo, columns, null, null, null)!!.use { row ->
            assertTrue(row.moveToFirst())
            assertEquals("Pictures/Photomax/", row.getString(0))
            assertEquals("image/jpeg", row.getString(1))
            assertEquals(0, row.getInt(2))
        }
        val image = gallery.openInputStream(photo).use { BitmapFactory.decodeStream(it) }
        assertNotNull(image)
        assertEquals(maxOf(image.width, image.height) * 3, minOf(image.width, image.height) * 4)
    }

    @Test
    fun switchesFromBackToFrontAndShootsAgain() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        assertEquals(setOf(Lens.BACK, Lens.FRONT), engine.availableLenses())
        val lens = MutableStateFlow(Lens.BACK)
        screen.launch { lens.collectLatest { engine.runSession(owner, it) } }
        engine.awaitReady()
        shoot(engine)

        val backRequest = engine.surfaceRequest.value
        lens.value = Lens.FRONT
        engine.surfaceRequest.await { it != null && it !== backRequest }
        engine.awaitReady()
        shoot(engine)
    }

    @Test
    fun reopensTheSameCameraWithoutWaitingForTheOldSession() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        val oldSession = openCamera(engine, Lens.BACK)
        engine.awaitReady()

        withContext(Dispatchers.Main.immediate) {
            val oldRequest = engine.surfaceRequest.value
            oldSession.cancel()
            openCamera(engine, Lens.BACK)
            assertNotNull(engine.surfaceRequest.value)
            assertNotSame(oldRequest, engine.surfaceRequest.value)
            // CameraX todavía no se ha enterado del cierre y sigue diciendo que está abierta.
            assertEquals(CameraStatus.Starting, engine.status.value)
        }
        engine.awaitReady()
        shoot(engine)
    }

    @Test
    fun goesBackToStartingInTheBackgroundAndRecovers() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        openCamera(engine, Lens.BACK)
        engine.awaitReady()

        moveOwnerTo(Lifecycle.State.CREATED)
        engine.status.await { it == CameraStatus.Starting }
        // CameraX guardaría el pedido hasta volver al primer plano y la llamada no terminaría.
        assertEquals(PhotoResult.Failed(PhotoFailure.CAMERA), withTimeout(LIMIT) { engine.takePhoto {} })

        moveOwnerTo(Lifecycle.State.RESUMED)
        engine.awaitReady()
        shoot(engine)
    }

    @Test
    fun leavesACleanStateWhenTheSessionIsCancelled() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        val session = openCamera(engine, Lens.BACK)
        engine.awaitReady()

        session.cancelAndJoin()

        assertNull(engine.surfaceRequest.value)
        assertEquals(CameraStatus.Starting, engine.status.value)
        assertEquals(1f, engine.zoomRatio.value)
        assertEquals(PhotoResult.Failed(PhotoFailure.CAMERA), engine.takePhoto {})
    }

    @Test
    fun aFullDiskIsAStorageFailureAndLeavesNoBrokenPhoto() = runBlocking<Unit> {
        val fullDisk = FullDisk(gallery)
        val engine = engineWithViewfinder(
            object : ContextWrapper(context) {
                override fun getApplicationContext() = this
                override fun getContentResolver() = ContentResolver.wrap(fullDisk)
            },
        )
        openCamera(engine, Lens.BACK)
        engine.awaitReady()

        val result = withTimeout(LIMIT) { engine.takePhoto {} }

        assertEquals(PhotoResult.Failed(PhotoFailure.STORAGE), result)
        val brokenPhoto = fullDisk.inserted!!.also { photos += it }
        gallery.query(brokenPhoto, null, null, null, null)!!.use { assertEquals(0, it.count) }
    }

    @Test
    fun aFailedStartIsPublishedAndRetriedWhenTheAppComesBack() = runBlocking<Unit> {
        shutDownCameraX()
        val phone = PhoneWithBrokenCamera(context)
        val engine = engineWithViewfinder(phone)

        assertEquals(emptySet<Lens>(), withTimeout(LIMIT) { engine.availableLenses() })
        openCamera(engine, Lens.BACK)
        engine.status.await { it == CameraStatus.Unavailable(CameraProblem.UNKNOWN) }

        phone.repaired = true
        moveOwnerTo(Lifecycle.State.CREATED)
        moveOwnerTo(Lifecycle.State.RESUMED)
        engine.awaitReady()
    }

    @Test
    fun cancellingASessionWhileCameraXStartsDoesNotAffectOtherCallers() = runBlocking<Unit> {
        shutDownCameraX()
        val engine = CameraXEngine(context)

        val lenses = withContext(Dispatchers.Main.immediate) {
            val lenses = screen.async { engine.availableLenses() }
            openCamera(engine, Lens.BACK).cancel()
            lenses
        }

        assertEquals(setOf(Lens.BACK, Lens.FRONT), withTimeout(LIMIT) { lenses.await() })
    }

    /** Obliga a CameraX a arrancar de nuevo, como al abrir la app por primera vez. */
    private suspend fun shutDownCameraX() {
        ProcessCameraProvider.awaitInstance(context).shutdownAsync().get(LIMIT.inWholeSeconds, TimeUnit.SECONDS)
    }

    private fun engineWithViewfinder(context: Context = this.context): CameraXEngine {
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

    private fun openCamera(engine: CameraXEngine, lens: Lens): Job = screen.launch { engine.runSession(owner, lens) }

    private suspend fun shoot(engine: CameraXEngine, onShutter: () -> Unit = {}): Uri {
        val result = withTimeout(LIMIT) { engine.takePhoto(onShutter) }
        assertTrue("$result", result is PhotoResult.Saved)
        return Uri.parse((result as PhotoResult.Saved).uri).also { photos += it }
    }

    private suspend fun CameraXEngine.awaitReady() = status.await { it == CameraStatus.Ready }

    private suspend fun <T> StateFlow<T>.await(condition: (T) -> Boolean) {
        withTimeoutOrNull(LIMIT) { first(condition) } ?: throw AssertionError("Pasaron $LIMIT y sigue en $value")
    }

    private fun moveOwnerTo(state: Lifecycle.State) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { owner.lifecycle.currentState = state }

    private class TestOwner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    /** El servicio de cámara del sistema no responde hasta que se repara. */
    private class PhoneWithBrokenCamera(context: Context) : ContextWrapper(context) {
        @Volatile
        var repaired = false

        override fun getApplicationContext() = this

        // Desde Android 14, CameraX se queda con el contexto que sale de aquí.
        override fun createDeviceContext(deviceId: Int) = this

        override fun getSystemService(name: String): Any? {
            check(repaired || name != CAMERA_SERVICE) { "El servicio de cámara no responde" }
            return super.getSystemService(name)
        }
    }

    /** La galería de verdad, pero cada archivo se queda a medio escribir, como cuando se llena el disco. */
    private class FullDisk(private val gallery: ContentResolver) : ContentProvider() {
        var inserted: Uri? = null

        override fun onCreate() = true

        override fun getType(uri: Uri) = gallery.getType(uri)

        override fun insert(uri: Uri, values: ContentValues?) = gallery.insert(uri, values).also { inserted = it }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            gallery.openOutputStream(uri)!!.use { it.write(0xFF) }
            return gallery.openFileDescriptor(uri, "r")
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) =
            gallery.update(uri, values, selection, args)

        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) =
            gallery.delete(uri, selection, args)

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            args: Array<out String>?,
            order: String?,
        ) = gallery.query(uri, projection, selection, args, order)
    }

    private companion object {
        // El emulador sin aceleración tarda muchos segundos en abrir la cámara.
        val LIMIT = 60.seconds
        val IMAGES: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }
}
