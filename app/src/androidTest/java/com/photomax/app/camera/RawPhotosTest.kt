package com.photomax.app.camera

import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore.MediaColumns
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** Los archivos de RAW y RAW+JPEG. Se saltan en los equipos que no los tienen. */
class RawPhotosTest : EngineTest() {

    /** Con el guardado de CameraX 1.7.0, el segundo DNG repetiría los datos del primero. */
    @Test
    fun twoRawPhotosInARowKeepTheirOwnExposure() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        openRawCamera(engine, PhotoFormat.RAW)
        val exposures = listOf(Exposure(200, SECOND / 100), Exposure(400, SECOND / 30))
        val preview = engine.surfaceRequest.value

        val files = exposures.map {
            onMain { engine.applySettings(CaptureSettings(iso = it.iso, exposureNanos = it.nanos)) }
            filesOf(shoot(engine))
        }

        // Las dos salieron del mismo ImageCapture, que es cuando CameraX se equivoca.
        assertSame(preview, engine.surfaceRequest.value)
        files.forEach { assertEquals(setOf(DNG), it.keys) }
        exposures.zip(files).forEach { (expected, saved) -> assertExposure(expected, saved.getValue(DNG)) }
    }

    @Test
    fun rawPlusJpegLeavesTwoFilesOfTheSameShot() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        openRawCamera(engine, PhotoFormat.RAW_JPEG)
        onMain { engine.applySettings(CaptureSettings(iso = 100, exposureNanos = SECOND / 4)) }

        val photo = shoot(engine)

        val files = filesOf(photo)
        assertEquals(setOf(JPEG, DNG), files.keys)
        assertEquals(photo, files[JPEG])
        assertExposure(Exposure(100, SECOND / 4), files.getValue(DNG))
        val jpeg = exifOf(photo)
        assertEquals(100, jpeg.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, 0))
        assertEquals(0.25, jpeg.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0), 0.01)
        assertEquals(orientationOf(photo), orientationOf(files.getValue(DNG)))
    }

    @Test
    fun aFileThatCannotBeSavedDoesNotTakeTheOtherWithIt() = runBlocking<Unit> {
        val fullDisk = FullDisk(brokenType = DNG)
        val engine = engineWithViewfinder(fullDisk.phone)
        openRawCamera(engine, PhotoFormat.RAW_JPEG)

        val result = withTimeout(LIMIT) { engine.takePhoto {} }

        photos += fullDisk.inserted
        assertEquals(PhotoResult.Failed(PhotoFailure.STORAGE), result)
        assertEquals(2, fullDisk.inserted.size)
        val survivor = fullDisk.inserted.single { exists(it) }
        assertEquals(setOf(JPEG), filesOf(survivor).keys)
        assertNotNull(gallery.openInputStream(survivor).use { BitmapFactory.decodeStream(it) })
    }

    /** Abre la cámara en JPEG y cambia a [format] sin cerrarla. */
    private suspend fun openRawCamera(engine: CameraXEngine, format: PhotoFormat) {
        val lens = engine.lenses().getValue(Lens.BACK)
        assumeTrue("La cámara no tiene $format", format in lens.formats && lens.exposureNanos != null)
        openCamera(engine, Lens.BACK)
        engine.awaitReady()
        onMain { engine.applyOutputs(CameraOutputs(format)) }
    }

    private fun orientationOf(photo: Uri) = exifOf(photo).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)

    private fun exists(photo: Uri): Boolean =
        gallery.query(photo, arrayOf(MediaColumns._ID), null, null, null)!!.use { it.count > 0 }

    /** Un sensor de verdad redondea el tiempo que se le pide. */
    private fun assertExposure(expected: Exposure, dng: Uri) {
        val saved = exposureOf(dng)
        assertEquals(expected.iso, saved.iso)
        assertEquals(expected.nanos.toDouble(), saved.nanos.toDouble(), expected.nanos * 0.05)
    }

    /** La ISO y el tiempo de un DNG: Android los escribe en el primer directorio, y ahí ExifInterface no los busca. */
    private fun exposureOf(dng: Uri): Exposure = gallery.openFileDescriptor(dng, "r")!!.use { descriptor ->
        val channel = FileInputStream(descriptor.fileDescriptor).channel
        val file = channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size()).withTiffOrder()
        val directory = file.getInt(4)
        // Cada entrada: etiqueta (2 bytes), tipo (2), cantidad (4) y el valor, o dónde está si no cabe en 4.
        val values = (0 until file.getShort(directory)).associate {
            val entry = directory + 2 + it * 12
            file.getShort(entry).toUShort().toInt() to entry + 8
        }
        val time = file.getInt(values.getValue(TAG_EXPOSURE_TIME))
        Exposure(
            iso = file.getShort(values.getValue(TAG_ISO)).toUShort().toInt(),
            nanos = SECOND * file.getInt(time).toUInt().toLong() / file.getInt(time + 4).toUInt().toLong(),
        )
    }

    private fun ByteBuffer.withTiffOrder(): ByteBuffer =
        order(if (get(0) == 'I'.code.toByte()) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)

    private companion object {
        const val JPEG = "image/jpeg"
        const val DNG = "image/x-adobe-dng"
        const val TAG_ISO = 0x8827
        const val TAG_EXPOSURE_TIME = 0x829A
    }
}
