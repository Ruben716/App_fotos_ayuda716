package com.photomax.app.camera

import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.util.Log
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.onFailure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/**
 * Toma fotos y guarda sus archivos.
 *
 * CameraX solo entrega las imágenes. El DNG no se le puede dejar a él: la versión 1.7.0 repite en todos los de un mismo
 * `ImageCapture` los datos de la primera foto (corregido en 1.8.0-alpha01).
 *
 * @param longExposure la exposición de la foto, si la vista previa no puede llevar la misma
 */
internal class PhotoCapture(
    private val format: PhotoFormat,
    longExposure: Exposure?,
    private val camera: CameraCharacteristics,
    private val gallery: PhotoGallery,
) {
    private val lastResult = MutableStateFlow<TotalCaptureResult?>(null)
    private val imageLimitMillis = IMAGE_LIMIT_MILLIS + 2 * (longExposure?.nanos ?: 0) / 1_000_000

    val useCase: ImageCapture = newImageCapture(longExposure)

    /** Una imagen se perdió. CameraX no avisa y la sigue esperando: para otra foto hace falta un [useCase] nuevo. */
    var isStuck = false
        private set

    /** Termina cuando están guardados todos los archivos de la foto. Si uno falla, el otro se queda. */
    suspend fun take(onShutter: () -> Unit): PhotoResult {
        val takenAt = Instant.now()
        lastResult.value = null
        val images = useCase.takeImages(onShutter)
        try {
            val files = mutableMapOf<PhotoFile, PhotoResult>()
            repeat(if (format == PhotoFormat.RAW_JPEG) 2 else 1) {
                val image = withTimeoutOrNull(imageLimitMillis) { images.receive() }
                if (image == null) {
                    Log.e(TAG, "La cámara no entregó la imagen")
                    isStuck = true
                    return PhotoResult.Failed(PhotoFailure.CAMERA)
                }
                image.use { files[it.file] = save(it, takenAt) }
            }
            return files.values.firstOrNull { it is PhotoResult.Failed }
                ?: files[PhotoFile.JPEG]
                ?: files.getValue(PhotoFile.DNG)
        } catch (e: ImageCaptureException) {
            Log.e(TAG, "No se pudo tomar la foto: código ${e.imageCaptureError}", e)
            return PhotoResult.Failed(PhotoFailure.CAMERA)
        } finally {
            images.cancel()
        }
    }

    private suspend fun save(image: ImageProxy, takenAt: Instant): PhotoResult {
        val result = if (image.file == PhotoFile.DNG) resultOf(image) else null
        if (image.file == PhotoFile.DNG && result == null) return PhotoResult.Failed(PhotoFailure.CAMERA)
        return withContext(Dispatchers.IO) {
            try {
                val uri = gallery.save(image.file, takenAt) { file ->
                    if (result == null) image.writeJpeg(file) else image.writeDng(file, camera, result)
                }
                PhotoResult.Saved(uri.toString())
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo guardar el archivo ${image.file}", e)
                PhotoResult.Failed(PhotoFailure.STORAGE)
            }
        }
    }

    /** Lo que informó la cámara sobre la captura de [image]. Puede llegar después que ella, pero no mucho. */
    private suspend fun resultOf(image: ImageProxy): CaptureResult? {
        val ownResult = withTimeoutOrNull(RESULT_LIMIT_MILLIS) {
            lastResult.filterNotNull().first { it.get(CaptureResult.SENSOR_TIMESTAMP) == image.imageInfo.timestamp }
        }
        return ownResult ?: lastResult.value
    }

    private fun newImageCapture(longExposure: Exposure?): ImageCapture {
        val largestFourThree = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()
        return ImageCapture.Builder()
            .setOutputFormat(format.outputFormat)
            // CAPTURE_MODE_MAXIMIZE_QUALITY solo añade una espera que con una luz fija dura siempre un segundo entero:
            // aguarda a que la cámara mida el blanco, y así no lo mide. El motor ya espera lo que haga falta.
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setJpegQuality(100)
            .setResolutionSelector(largestFourThree)
            .camera2Interop {
                // Todo lo demás, incluida la exposición automática apagada, lo copia CameraX de la vista previa.
                if (longExposure != null) {
                    stillCaptureRequest[CaptureRequest.SENSOR_SENSITIVITY] = longExposure.iso
                    stillCaptureRequest[CaptureRequest.SENSOR_EXPOSURE_TIME] = longExposure.nanos
                    // Para responder antes, algunos teléfonos entregan un cuadro anterior al disparo: sería uno corto.
                    stillCaptureRequest[CaptureRequest.CONTROL_ENABLE_ZSL] = false
                }
                if (format != PhotoFormat.JPEG) {
                    // Con este mapa el DNG lleva la corrección de las esquinas oscuras; CameraX no lo pide.
                    stillCaptureRequest[CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE] =
                        CameraMetadata.STATISTICS_LENS_SHADING_MAP_MODE_ON
                }
                stillCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult,
                    ) {
                        lastResult.value = result
                    }
                }
            }
            .build()
    }

    private companion object {
        const val TAG = "PhotoCapture"
        const val RESULT_LIMIT_MILLIS = 3_000L

        /** Muy por encima de lo que tarda el teléfono más lento, sin contar una exposición larga. */
        const val IMAGE_LIMIT_MILLIS = 30_000L
    }
}

internal val PhotoFormat.outputFormat: Int
    get() = when (this) {
        PhotoFormat.JPEG -> ImageCapture.OUTPUT_FORMAT_JPEG
        PhotoFormat.RAW -> ImageCapture.OUTPUT_FORMAT_RAW
        PhotoFormat.RAW_JPEG -> ImageCapture.OUTPUT_FORMAT_RAW_JPEG
    }

/** Las imágenes de una foto según llegan: una, o dos en RAW+JPEG y en cualquier orden. Al terminar, se cancela. */
private fun ImageCapture.takeImages(onShutter: () -> Unit): ReceiveChannel<ImageProxy> {
    // CameraX solo tiene lugar para unas pocas imágenes: la que nadie llegue a recibir hay que cerrarla igual.
    val images = Channel<ImageProxy>(Channel.UNLIMITED, onUndeliveredElement = ImageProxy::close)
    takePicture(
        Dispatchers.Main.immediate.asExecutor(),
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureStarted() = onShutter()

            override fun onCaptureSuccess(image: ImageProxy) {
                images.trySend(image).onFailure { image.close() }
            }

            override fun onError(exception: ImageCaptureException) {
                images.close(exception)
            }
        },
    )
    return images
}

private val ImageProxy.file: PhotoFile
    get() = if (format == ImageFormat.RAW_SENSOR) PhotoFile.DNG else PhotoFile.JPEG
