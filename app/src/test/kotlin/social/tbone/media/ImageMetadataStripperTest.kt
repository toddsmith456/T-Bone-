package social.tbone.media

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageMetadataStripperTest {
    @Test
    fun jpegDropsAllApplicationSegmentsCommentsAndTrailingPayloadButKeepsScanBytes() {
        val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte()) +
            segment(0xe1, "Exif\u0000GPS-PRIVATE".toByteArray()) +
            segment(0xed, "Photoshop-PRIVATE".toByteArray()) +
            segment(0xfe, "COMMENT-PRIVATE".toByteArray()) +
            segment(0xdb, byteArrayOf(1, 2, 3)) +
            segment(0xda, byteArrayOf(0, 1, 0)) +
            byteArrayOf(10, 0xff.toByte(), 0, 11, 0xff.toByte(), 0xd0.toByte(), 12, 0xff.toByte(), 0xd9.toByte()) +
            "TRAILING-GPS".toByteArray()
        val clean = ImageMetadataStripper.strip(jpeg, ImageMetadataStripper.Format.JPEG)
        assertNotNull(clean)
        val text = clean!!.toString(Charsets.ISO_8859_1)
        assertFalse(text.contains("Exif"))
        assertFalse(text.contains("Photoshop"))
        assertFalse(text.contains("COMMENT"))
        assertFalse(text.contains("TRAILING"))
        assertTrue(text.contains("Exif").not())
        assertTrue(text.contains("\u000a\u00ff\u0000\u000b"))
        assertEquals(0xff, clean[clean.size - 2].toInt() and 0xff)
        assertEquals(0xd9, clean.last().toInt() and 0xff)
    }

    @Test
    fun pngDropsAncillaryMetadataAndTrailingBytesButKeepsAlphaAndApngChunks() {
        val png = pngFixture(apng = true) + "TRAILING".toByteArray()
        val clean = ImageMetadataStripper.strip(png, ImageMetadataStripper.Format.PNG)
        assertNotNull(clean)
        val chunks = pngChunkTypes(clean!!)
        assertTrue(chunks.containsAll(listOf("IHDR", "tRNS", "acTL", "fcTL", "IDAT", "fdAT", "IEND")))
        assertFalse(chunks.contains("eXIf"))
        assertFalse(chunks.contains("tEXt"))
        assertFalse(chunks.contains("iTXt"))
        assertFalse(chunks.contains("iCCP"))
        assertFalse(clean.toString(Charsets.ISO_8859_1).contains("PRIVATE"))
        assertFalse(String(clean.takeLast(8).toByteArray()).contains("TRAILING"))
        assertTrue(ImageMetadataStripper.isAnimated(clean, ImageMetadataStripper.Format.PNG))
    }

    @Test
    fun webpDropsExifXmpAndIccAndClearsVp8xFlags() {
        val vp8x = byteArrayOf(0x2c, 0, 0, 0, 0, 0, 0, 0, 0x3c, 0, 0, 0)
        val input = webpChunk("VP8X", vp8x) + webpChunk("EXIF", "GPS-PRIVATE".toByteArray()) +
            webpChunk("XMP ", "XMP-PRIVATE".toByteArray()) + webpChunk("ICCP", "ICC-PRIVATE".toByteArray()) +
            webpChunk("VP8 ", byteArrayOf(1, 2, 3))
        val clean = ImageMetadataStripper.strip(webp(input), ImageMetadataStripper.Format.WEBP)
        assertNotNull(clean)
        val types = webpChunkTypes(clean!!)
        assertEquals(listOf("VP8X", "VP8 "), types)
        assertEquals(0, clean[20].toInt() and (0x20 or 0x08 or 0x04))
        assertFalse(clean.toString(Charsets.ISO_8859_1).contains("PRIVATE"))
        assertFalse(ImageMetadataStripper.isAnimated(clean, ImageMetadataStripper.Format.WEBP))
    }

    @Test
    fun animatedWebpKeepsAnimationFramesAlphaAndLoopWhileDroppingMetadata() {
        val vp8x = byteArrayOf(0x12, 0, 0, 0, 0, 0, 0, 0, 0x3c, 0, 0, 0)
        val chunks = webpChunk("VP8X", vp8x) +
            webpChunk("ICCP", "ICC-PRIVATE".toByteArray()) +
            webpChunk("ANIM", byteArrayOf(0, 0, 0, 0, 0, 0)) +
            webpChunk("ANMF", ByteArray(16) + webpChunk("VP8 ", byteArrayOf(1, 2, 3))) +
            webpChunk("EXIF", "GPS-PRIVATE".toByteArray()) +
            webpChunk("XMP ", "XMP-PRIVATE".toByteArray())
        val clean = ImageMetadataStripper.strip(webp(chunks), ImageMetadataStripper.Format.WEBP)
        assertNotNull(clean)
        val types = webpChunkTypes(clean!!)
        assertEquals(listOf("VP8X", "ANIM", "ANMF"), types)
        assertEquals(0x02, clean[20].toInt() and 0x02)
        assertEquals(0x10, clean[20].toInt() and 0x10)
        assertTrue(ImageMetadataStripper.isAnimated(clean, ImageMetadataStripper.Format.WEBP))
        assertFalse(clean.toString(Charsets.ISO_8859_1).contains("PRIVATE"))
    }

    @Test
    fun animatedGifDropsCommentsAndUnknownApplicationsWhileKeepingFramesTimingAndLoop() {
        val gif = gifFixture() + "TRAILING".toByteArray()
        assertEquals(2, gifFrameCount(gif))
        val clean = ImageMetadataStripper.strip(gif, ImageMetadataStripper.Format.GIF)
        assertNotNull(clean)
        assertEquals(2, gifFrameCount(clean!!))
        val text = clean.toString(Charsets.ISO_8859_1)
        assertFalse(text.contains("PRIVATE-COMMENT"))
        assertFalse(text.contains("XMP-DATA"))
        assertTrue(text.contains("NETSCAPE2.0"))
        assertTrue(ImageMetadataStripper.isAnimated(clean, ImageMetadataStripper.Format.GIF))
        assertEquals(0x3b, clean.last().toInt() and 0xff)
    }

    @Test
    fun malformedAndUnsupportedContainersFailClosed() {
        assertNull(ImageMetadataStripper.strip(byteArrayOf(1, 2, 3), ImageMetadataStripper.Format.JPEG))
        val bad = pngFixture(apng = false).copyOf().also { it[20] = (it[20].toInt() xor 1).toByte() }
        assertNull(ImageMetadataStripper.strip(bad, ImageMetadataStripper.Format.PNG))
    }

    private fun segment(marker: Int, payload: ByteArray): ByteArray {
        val length = payload.size + 2
        return byteArrayOf(0xff.toByte(), marker.toByte(), (length ushr 8).toByte(), length.toByte()) + payload
    }

    private fun pngFixture(apng: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a))
        out.write(pngChunk("IHDR", ByteArray(13)))
        out.write(pngChunk("eXIf", "GPS-PRIVATE".toByteArray()))
        out.write(pngChunk("tEXt", "Comment\u0000PRIVATE".toByteArray()))
        out.write(pngChunk("iTXt", "XMP-PRIVATE".toByteArray()))
        out.write(pngChunk("iCCP", "ICC-PRIVATE".toByteArray()))
        out.write(pngChunk("tRNS", byteArrayOf(0)))
        if (apng) {
            out.write(pngChunk("acTL", byteArrayOf(0, 0, 0, 2, 0, 0, 0, 0)))
            out.write(pngChunk("fcTL", ByteArray(26)))
        }
        out.write(pngChunk("IDAT", byteArrayOf(0)))
        if (apng) out.write(pngChunk("fdAT", byteArrayOf(0, 0, 0, 2)))
        out.write(pngChunk("IEND", byteArrayOf()))
        return out.toByteArray()
    }

    private fun pngChunk(type: String, data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        writeU32be(out, data.size.toLong()); out.write(type.toByteArray()); out.write(data)
        val crc = CRC32(); crc.update(type.toByteArray()); crc.update(data)
        writeU32be(out, crc.value)
        return out.toByteArray()
    }

    private fun pngChunkTypes(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>(); var i = 8
        while (i + 12 <= bytes.size) {
            val len = readU32be(bytes, i).toInt(); val type = String(bytes, i + 4, 4, Charsets.US_ASCII)
            result += type; i += len + 12
            if (type == "IEND") break
        }
        return result
    }

    private fun webpChunk(type: String, data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(); out.write(type.toByteArray()); writeU32le(out, data.size.toLong()); out.write(data)
        if (data.size and 1 == 1) out.write(0)
        return out.toByteArray()
    }

    private fun webp(chunks: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(); out.write("RIFF".toByteArray()); writeU32le(out, 4L + chunks.size); out.write("WEBP".toByteArray()); out.write(chunks)
        return out.toByteArray()
    }

    private fun webpChunkTypes(bytes: ByteArray): List<String> {
        val types = mutableListOf<String>(); var i = 12
        while (i + 8 <= bytes.size) {
            val type = String(bytes, i, 4, Charsets.US_ASCII); val len = readU32le(bytes, i + 4).toInt()
            types += type; i += 8 + len + (len and 1)
        }
        return types
    }

    private fun gifFixture(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray()); out.write(byteArrayOf(2, 0, 2, 0, 0, 0, 0))
        fun blocks(label: Int, data: ByteArray) {
            out.write(0x21); out.write(label); out.write(data.size); out.write(data); out.write(0)
        }
        blocks(0xfe, "PRIVATE-COMMENT".toByteArray())
        out.write(byteArrayOf(0x21, 0xff.toByte(), 11)); out.write("NETSCAPE2.0".toByteArray()); out.write(byteArrayOf(3, 1, 0, 0, 0))
        out.write(byteArrayOf(0x21, 0xff.toByte(), 11)); out.write("XMP-DATA---".toByteArray()); out.write(byteArrayOf(1, 1, 0))
        repeat(2) {
            out.write(byteArrayOf(0x21, 0xf9.toByte(), 4, 1, 0, 0, 0, 0))
            out.write(byteArrayOf(0x2c, 0, 0, 0, 0, 2, 0, 2, 0, 0))
            out.write(byteArrayOf(2, 2, 0x44, 1, 0))
        }
        out.write(0x3b)
        return out.toByteArray()
    }

    private fun gifFrameCount(b: ByteArray): Int {
        var i = 13; var frames = 0
        while (i < b.size) {
            when (b[i].toInt() and 0xff) {
                0x21 -> { i += 2; while (i < b.size) { val n = b[i++].toInt() and 0xff; if (n == 0) break; i += n } }
                0x2c -> { frames++; i += 10; val p = b[i - 1].toInt() and 0xff; if (p and 0x80 != 0) i += 3 * (1 shl ((p and 7) + 1)); i++
                    while (i < b.size) { val n = b[i++].toInt() and 0xff; if (n == 0) break; i += n }
                }
                0x3b -> return frames
                else -> return 0
            }
        }
        return 0
    }

    @Test
    fun streamingIsAnimatedMatchesByteBasedDetection() {
        fun check(bytes: ByteArray, expected: Boolean, format: ImageMetadataStripper.Format) {
            val file = java.io.File.createTempFile("image-strip", ".bin")
            try {
                file.writeBytes(bytes)
                assertEquals(expected, ImageMetadataStripper.isAnimated(bytes, format))
                assertEquals(expected, ImageMetadataStripper.isAnimated(file))
            } finally {
                file.delete()
            }
        }
        check(gifFixture(), true, ImageMetadataStripper.Format.GIF)
        check(pngFixture(apng = true), true, ImageMetadataStripper.Format.PNG)
        check(pngFixture(apng = false), false, ImageMetadataStripper.Format.PNG)
        val animatedWebp = webp(webpChunk("VP8X", byteArrayOf(0x02, 0, 0, 0, 0, 0, 0, 0, 0, 0)) + webpChunk("ANIM", ByteArray(6)) + webpChunk("ANMF", ByteArray(4)))
        check(animatedWebp, true, ImageMetadataStripper.Format.WEBP)
        val staticWebp = webp(webpChunk("VP8X", byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)) + webpChunk("VP8 ", byteArrayOf(1, 2, 3)))
        check(staticWebp, false, ImageMetadataStripper.Format.WEBP)
        check(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte()), false, ImageMetadataStripper.Format.JPEG)
        check("not an image".toByteArray(), false, ImageMetadataStripper.Format.JPEG)
    }

    private fun writeU32be(out: ByteArrayOutputStream, value: Long) { repeat(4) { out.write((value ushr (24 - 8 * it)).toInt() and 0xff) } }
    private fun writeU32le(out: ByteArrayOutputStream, value: Long) { repeat(4) { out.write((value ushr (8 * it)).toInt() and 0xff) } }
    private fun readU32be(b: ByteArray, i: Int): Long = ((b[i].toLong() and 0xffL) shl 24) or ((b[i + 1].toLong() and 0xffL) shl 16) or ((b[i + 2].toLong() and 0xffL) shl 8) or (b[i + 3].toLong() and 0xffL)
    private fun readU32le(b: ByteArray, i: Int): Long = (b[i].toLong() and 0xffL) or ((b[i + 1].toLong() and 0xffL) shl 8) or ((b[i + 2].toLong() and 0xffL) shl 16) or ((b[i + 3].toLong() and 0xffL) shl 24)
}
