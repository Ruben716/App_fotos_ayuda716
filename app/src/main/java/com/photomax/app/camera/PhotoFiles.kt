@file:SuppressLint("ExifInterface") // La versión de androidx sería otra dependencia, para tocar una sola etiqueta.

package com.photomax.app.camera

import android.annotation.SuppressLint
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.media.ExifInterface
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import java.io.FileDescriptor
import java.io.FileOutputStream

/** El DNG se escribe de a trozos muy chicos, y cada uno pasaría por el servicio de la galería. */
private const val BUFFER_BYTES = 1 shl 18

/** Escribe la imagen RAW como DNG. [result] tiene que ser el de esa misma captura: de ahí salen todos sus datos. */
@OptIn(ExperimentalGetImage::class)
internal fun ImageProxy.writeDng(file: FileDescriptor, camera: CameraCharacteristics, result: CaptureResult) {
    DngCreator(camera, result).use { dng ->
        dng.setOrientation(exifOrientation(imageInfo.rotationDegrees))
        FileOutputStream(file).buffered(BUFFER_BYTES).use { dng.writeImage(it, checkNotNull(image)) }
    }
}

/** Escribe el JPEG tal como salió de la cámara. */
internal fun ImageProxy.writeJpeg(file: FileDescriptor) {
    val buffer = planes[0].buffer
    val bytes = ByteArray(buffer.remaining()).also(buffer::get)
    val output = FileOutputStream(file)
    // Algunos Samsung rellenan el final con megas de ceros.
    output.write(bytes, 0, bytes.indexOfLast { it != 0.toByte() } + 1)
    output.channel.position(0)
    ensureOrientation(file, imageInfo.rotationDegrees)
}

/** En unos pocos teléfonos el JPEG no dice hacia dónde hay que girarlo: solo lo sabe CameraX ([rotationDegrees]). */
internal fun ensureOrientation(jpeg: FileDescriptor, rotationDegrees: Int) {
    if (rotationDegrees == 0) return
    val exif = ExifInterface(jpeg)
    if (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) > ExifInterface.ORIENTATION_NORMAL) return
    exif.setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation(rotationDegrees).toString())
    exif.saveAttributes()
}

private fun exifOrientation(rotationDegrees: Int): Int = when (rotationDegrees) {
    90 -> ExifInterface.ORIENTATION_ROTATE_90
    180 -> ExifInterface.ORIENTATION_ROTATE_180
    270 -> ExifInterface.ORIENTATION_ROTATE_270
    else -> ExifInterface.ORIENTATION_NORMAL
}
