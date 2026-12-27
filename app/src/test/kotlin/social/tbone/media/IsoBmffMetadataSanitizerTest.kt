package social.tbone.media

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsoBmffMetadataSanitizerTest {
    @Test
    fun replacesUserMetadataWithSameSizeFreeAtomAndZerosMediaTimes() {
        val mvhdPayload = byteArrayOf(0, 0, 0, 0) +
            byteArrayOf(0, 0, 0, 9, 0, 0, 0, 10) + ByteArray(24)
        val gps = atom("©xyz", "GPS-PRIVATE".toByteArray())
        val userData = atom("udta", atom("loci", "GPS-PRIVATE".toByteArray()) + gps)
        val moov = atom("moov", atom("mvhd", mvhdPayload) + userData)
        val source = atom("ftyp", "isom\u0000\u0000\u0000\u0000isom".toByteArray()) + moov + atom("mdat", byteArrayOf(1, 2, 3, 4))
        val file = File.createTempFile("iso_meta_test_", ".mp4")
        try {
            file.writeBytes(source)
            val originalSize = file.length()
            assertTrue(IsoBmffMetadataSanitizer.sanitize(file))
            val clean = file.readBytes()
            assertEquals(originalSize, file.length())
            assertFalse(clean.toString(Charsets.ISO_8859_1).contains("GPS-PRIVATE"))
            assertTrue(clean.toString(Charsets.ISO_8859_1).contains("free"))
            assertTrue(clean.takeLast(12).toByteArray().contentEquals(atom("mdat", byteArrayOf(1, 2, 3, 4))))
            val mvhdAt = clean.indexOfFourcc("mvhd") + 4
            assertEquals(0, clean[mvhdAt + 4].toInt())
            assertEquals(0, clean[mvhdAt + 8].toInt())
        } finally { file.delete() }
    }

    @Test
    fun malformedBoxesFailClosed() {
        val file = File.createTempFile("iso_bad_test_", ".mp4")
        try {
            file.writeBytes("\u0000\u0000\u0000\u0001ftyp".toByteArray())
            assertFalse(IsoBmffMetadataSanitizer.sanitize(file))
        } finally { file.delete() }
    }

    private fun atom(type: String, payload: ByteArray): ByteArray {
        val out = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.BIG_ENDIAN)
        out.putInt(8 + payload.size).put(type.toByteArray(Charsets.ISO_8859_1)).put(payload)
        return out.array()
    }

    private fun ByteArray.indexOfFourcc(fourcc: String): Int =
        indexOfSubsequence(fourcc.toByteArray(Charsets.ISO_8859_1))

    private fun ByteArray.indexOfSubsequence(needle: ByteArray): Int {
        for (i in 0..size - needle.size) if (copyOfRange(i, i + needle.size).contentEquals(needle)) return i
        return -1
    }
}
