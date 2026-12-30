package com.photomax.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PhotoFilesTest {

    @Test
    fun theOrientationIsWrittenOnlyInAJpegThatLacksIt() {
        val folder = ApplicationProvider.getApplicationContext<Context>().cacheDir
        val photo = File.createTempFile("foto", ".jpg", folder)
        try {
            photo.outputStream().use { bitmap().compress(Bitmap.CompressFormat.JPEG, 90, it) }

            ensureOrientation(photo, rotationDegrees = 90)
            assertEquals(ExifInterface.ORIENTATION_ROTATE_90, orientationOf(photo))

            ensureOrientation(photo, rotationDegrees = 180)
            assertEquals(ExifInterface.ORIENTATION_ROTATE_90, orientationOf(photo))
        } finally {
            photo.delete()
        }
    }

    private fun bitmap() = Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888)

    private fun ensureOrientation(photo: File, rotationDegrees: Int) =
        ParcelFileDescriptor.open(photo, ParcelFileDescriptor.MODE_READ_WRITE).use {
            ensureOrientation(it.fileDescriptor, rotationDegrees)
        }

    private fun orientationOf(photo: File) = ExifInterface(photo).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)
}
