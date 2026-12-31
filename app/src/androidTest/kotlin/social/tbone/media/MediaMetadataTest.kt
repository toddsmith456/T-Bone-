package social.tbone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaMetadataTest {
    @Test fun ordinaryStaticPngPassesPreparationAndIsUploadable() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File.createTempFile("ordinary-image", ".png", context.cacheDir)
        var output: File? = null
        try {
            val bitmap = Bitmap.createBitmap(12, 9, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLUE)
            source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()

            val prepared = checkNotNull(MediaProcessor.prepareImageMedia(context, Uri.fromFile(source)))
            output = prepared.file
            assertTrue(prepared.file.exists() && prepared.file.length() > 0L)
            assertTrue(prepared.mime.startsWith("image/"))
            assertTrue(prepared.metadataSanitized)
        } finally { source.delete(); output?.delete() }
    }

    @Test fun contentUriCameraJpegIsPreparedUprightAndClean() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val shareDir = File(context.cacheDir, "share_cards").apply { mkdirs() }
        val source = File.createTempFile("picked-photo", ".jpg", shareDir)
        var output: File? = null
        try {
            val bitmap = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.GREEN)
            source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
            ExifInterface(source.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "41/1,48/1,0/1")
                saveAttributes()
            }
            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", source)
            assertEquals("content", contentUri.scheme)

            val prepared = checkNotNull(MediaProcessor.prepareImageMedia(context, contentUri))
            output = prepared.file
            assertTrue(prepared.file.exists() && prepared.file.length() > 0L)
            assertEquals("image/jpeg", prepared.mime)
            assertTrue(prepared.metadataSanitized)
            assertEquals(40, checkNotNull(prepared.width))
            assertEquals(60, checkNotNull(prepared.height))
            assertNull(ExifInterface(prepared.file.absolutePath).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertEquals(
                ExifInterface.ORIENTATION_NORMAL,
                ExifInterface(prepared.file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
                ),
            )
        } finally { source.delete(); output?.delete() }
    }

    @Test fun corruptImageFailsClosedWithAnErrorInsteadOfCrashing() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File.createTempFile("corrupt-photo", ".jpg", context.cacheDir)
        try {
            source.writeBytes(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte()) + "junk".toByteArray())
            val failure = runCatching { MediaProcessor.prepareImageMedia(context, Uri.fromFile(source)) }
            assertTrue("corrupt image must fail closed", failure.isFailure)
            assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
        } finally { source.delete() }
    }

    @Test fun sourceGpsExifIsAbsentFromReencodedImage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File.createTempFile("metadata-image", ".jpg", context.cacheDir)
        var output: File? = null
        try {
            val bitmap = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
            ExifInterface(source.absolutePath).apply {
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "41/1,48/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "87/1,36/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "W")
                saveAttributes()
            }
            assertNotNull(ExifInterface(source.absolutePath).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            val prepared = checkNotNull(MediaProcessor.prepareImageMedia(context, Uri.fromFile(source)))
            output = prepared.file
            assertNull(ExifInterface(prepared.file.absolutePath).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull(ExifInterface(prepared.file.absolutePath).getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        } finally { source.delete(); output?.delete() }
    }

    @Test fun preserveOriginalAudioIsAnExplicitByteForByteOverrideAndMalformedVideoFailsClosed() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = File.createTempFile("metadata-audio", ".mp3", context.cacheDir)
        val video = File.createTempFile("metadata-video", ".mp4", context.cacheDir)
        val metadata = "ID3 or container location metadata: private".toByteArray()
        audio.writeBytes(metadata); video.writeBytes(metadata)
        var audioCopy: File? = null
        try {
            val audioOutput = checkNotNull(MediaProcessor.prepareAudioMedia(
                context, Uri.fromFile(audio), compress = false, preserveOriginal = true,
            ))
            audioCopy = audioOutput.file
            assertNotEquals(audio.canonicalPath, audioOutput.file.canonicalPath)
            assertArrayEquals(metadata, audioOutput.file.readBytes())
            assertTrue(audioOutput.file.delete())
            assertArrayEquals(metadata, audio.readBytes())

            var videoRejected = false
            try {
                MediaProcessor.prepareVideoMedia(context, Uri.fromFile(video), compress = false)
            } catch (_: IllegalArgumentException) {
                videoRejected = true
            }
            assertTrue("malformed MP4 must not fall back to original bytes", videoRejected)
        } finally { audio.delete(); video.delete(); audioCopy?.delete() }
    }
}
