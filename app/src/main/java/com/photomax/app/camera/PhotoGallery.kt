package com.photomax.app.camera

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import java.io.FileDescriptor
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

/** La carpeta de la app en la galería del teléfono. */
internal class PhotoGallery(private val resolver: ContentResolver) {

    /** Crea un archivo y lo llena con [write]. Nadie más lo ve hasta que está completo; si algo falla, se borra. */
    fun save(file: PhotoFile, takenAt: Instant, write: (FileDescriptor) -> Unit): Uri {
        val details = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, photoFileName(takenAt, ZoneId.systemDefault(), file))
            put(MediaColumns.MIME_TYPE, file.mimeType)
            put(MediaColumns.RELATIVE_PATH, FOLDER)
            put(MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(PHOTOS, details) ?: throw IOException("La galería no aceptó el archivo")
        try {
            val descriptor = resolver.openFileDescriptor(uri, "rw") ?: throw IOException("La galería no abrió $uri")
            descriptor.use { write(it.fileDescriptor) }
            resolver.update(uri, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    private companion object {
        val PHOTOS: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val FOLDER = "${Environment.DIRECTORY_PICTURES}/Photomax/"
    }
}
