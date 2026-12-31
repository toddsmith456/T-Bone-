package social.tbone.media

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.CRC32

/**
 * Container-level cleanup for image bytes created by Android's bitmap encoders and for animated
 * GIF/WebP/APNG inputs. Static user images are decoded and re-encoded before this class is used;
 * this class then drops ancillary chunks from that new output. Animated formats are kept in their
 * original visual encoding while known non-visual extension/chunk payloads are removed.
 *
 * This is not a general-purpose decoder. Malformed or unsupported containers return null so the
 * upload path can fail closed instead of copying an unverified source file.
 */
internal object ImageMetadataStripper {
    enum class Format { JPEG, PNG, WEBP, GIF }

    fun detect(bytes: ByteArray): Format? = when {
        bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte() -> Format.JPEG
        bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(PNG_SIGNATURE) -> Format.PNG
        bytes.size >= 12 && ascii(bytes, 0, 4) == "RIFF" && ascii(bytes, 8, 4) == "WEBP" -> Format.WEBP
        bytes.size >= 6 && (ascii(bytes, 0, 6) == "GIF87a" || ascii(bytes, 0, 6) == "GIF89a") -> Format.GIF
        else -> null
    }

    fun isAnimated(bytes: ByteArray, format: Format): Boolean = when (format) {
        Format.GIF -> gifFrameCount(bytes) > 1
        Format.PNG -> pngHasChunk(bytes, "acTL")
        Format.WEBP -> webpHasAnimation(bytes)
        Format.JPEG -> false
    }

    /**
     * Streaming animation check for a source file. Avoids loading whole camera
     * photos into a ByteArray just to decide between the static and animated
     * preparation paths, which was a memory spike on large images.
     */
    fun isAnimated(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val size = raf.length()
            if (size < 12L) return@use false
            val header = ByteArray(12)
            raf.readFully(header)
            when (detect(header) ?: return@use false) {
                Format.JPEG -> false
                Format.GIF -> gifFrameCount(raf, size) > 1
                Format.PNG -> pngHasChunk(raf, size, "acTL")
                Format.WEBP -> webpHasAnimation(raf, size)
            }
        }
    }.getOrDefault(false)

    private fun gifFrameCount(raf: RandomAccessFile, size: Long): Int {
        if (size < 13L) return 0
        raf.seek(10L)
        val packed = raf.readUnsignedByte()
        var pos = 13L
        if (packed and 0x80 != 0) pos += 3L * (1L shl ((packed and 0x07) + 1))
        if (pos > size) return 0
        var frames = 0
        while (pos < size) {
            raf.seek(pos)
            when (raf.readUnsignedByte()) {
                0x3b -> return frames
                0x21 -> {
                    // Skip the 0x21 introducer and the extension label byte.
                    pos = gifSubBlocksEnd(raf, size, pos + 2L) ?: return 0
                }
                0x2c -> {
                    if (pos + 10L > size) return 0
                    raf.seek(pos + 9L)
                    val localPacked = raf.readUnsignedByte()
                    var start = pos + 10L
                    if (localPacked and 0x80 != 0) start += 3L * (1L shl ((localPacked and 0x07) + 1))
                    pos = gifSubBlocksEnd(raf, size, start + 1L) ?: return 0
                    frames++
                    if (frames > 1) return frames
                }
                else -> return 0
            }
        }
        return 0
    }

    private fun gifSubBlocksEnd(raf: RandomAccessFile, size: Long, start: Long): Long? {
        var pos = start
        while (pos < size) {
            raf.seek(pos)
            val n = raf.readUnsignedByte()
            pos++
            if (n == 0) return pos
            pos += n.toLong()
            if (pos > size) return null
        }
        return null
    }

    private fun pngHasChunk(raf: RandomAccessFile, size: Long, wanted: String): Boolean {
        if (size < 8L) return false
        var pos = 8L
        while (pos + 12L <= size) {
            raf.seek(pos)
            val len = raf.readInt().toLong() and 0xffff_ffffL
            if (len > Int.MAX_VALUE || pos + 12L + len > size) return false
            val typeBytes = ByteArray(4)
            raf.readFully(typeBytes)
            val type = String(typeBytes, Charsets.US_ASCII)
            if (type == wanted) return true
            pos += 12L + len
            if (type == "IEND") return false
        }
        return false
    }

    private fun webpHasAnimation(raf: RandomAccessFile, size: Long): Boolean {
        if (size < 12L) return false
        val end = (8L + u32leAt(raf, 4L)).coerceAtMost(size)
        if (end < 12L) return false
        var pos = 12L
        while (pos + 8L <= end) {
            val type = ascii(readAt(raf, pos, 4), 0, 4)
            val chunkSize = u32leAt(raf, pos + 4L)
            if (chunkSize > Int.MAX_VALUE || pos + 8L + chunkSize + (chunkSize.toInt() and 1) > end) return false
            if (type == "ANIM" || type == "ANMF") return true
            if (type == "VP8X" && chunkSize >= 10L) {
                if (readAt(raf, pos + 8L, 1)[0].toInt() and 0x02 != 0) return true
            }
            pos += 8L + chunkSize + (chunkSize.toInt() and 1)
        }
        return false
    }

    private fun readAt(raf: RandomAccessFile, offset: Long, length: Int): ByteArray {
        raf.seek(offset)
        val bytes = ByteArray(length)
        raf.readFully(bytes)
        return bytes
    }

    private fun u32leAt(raf: RandomAccessFile, offset: Long): Long = u32le(readAt(raf, offset, 4), 0)

    fun strip(bytes: ByteArray, format: Format): ByteArray? = runCatching {
        when (format) {
            Format.JPEG -> stripJpeg(bytes)
            Format.PNG -> stripPng(bytes)
            Format.WEBP -> stripWebp(bytes)
            Format.GIF -> stripGif(bytes)
        }
    }.getOrNull()

    private fun stripJpeg(b: ByteArray): ByteArray? {
        if (b.size < 4 || b[0] != 0xff.toByte() || b[1] != 0xd8.toByte()) return null
        val out = ByteArrayOutputStream(b.size)
        out.write(b, 0, 2)
        var i = 2
        var ended = false
        while (i < b.size) {
            if (u8(b, i) != 0xff) return null
            val markerStart = i
            while (i < b.size && u8(b, i) == 0xff) i++
            if (i >= b.size) return null
            val marker = u8(b, i++)
            if (marker == 0x00) return null // stuffed bytes are legal only inside entropy data
            if (marker == 0xd9) {
                out.write(0xff); out.write(0xd9)
                ended = true
                break // discard trailing bytes, including motion-photo payloads
            }
            val standalone = marker == 0x01 || marker in 0xd0..0xd7
            if (standalone) {
                out.write(b, markerStart, i - markerStart)
                continue
            }
            if (i + 2 > b.size) return null
            val segmentLength = u16be(b, i)
            if (segmentLength < 2) return null
            val segmentEnd = i + segmentLength
            if (segmentEnd > b.size) return null
            val isApp = marker in 0xe0..0xef
            val isComment = marker == 0xfe
            if (!isApp && !isComment) out.write(b, markerStart, segmentEnd - markerStart)
            i = segmentEnd
            if (marker == 0xda) { // SOS: entropy-coded bytes until the next real marker
                val scanStart = i
                while (i < b.size) {
                    if (u8(b, i) != 0xff) { i++; continue }
                    if (i + 1 >= b.size) return null
                    when (u8(b, i + 1)) {
                        0x00, in 0xd0..0xd7 -> i += 2 // stuffed FF or restart marker
                        0xff -> i++ // marker fill byte
                        else -> break
                    }
                }
                out.write(b, scanStart, i - scanStart)
            }
        }
        return out.toByteArray().takeIf { ended && it.size >= 4 }
    }

    private fun stripPng(b: ByteArray): ByteArray? {
        if (b.size < 8 || !b.copyOfRange(0, 8).contentEquals(PNG_SIGNATURE)) return null
        val out = ByteArrayOutputStream(b.size)
        out.write(PNG_SIGNATURE)
        var i = 8
        var sawHeader = false
        var sawData = false
        var ended = false
        while (i + 12 <= b.size) {
            val lenLong = u32be(b, i)
            if (lenLong > Int.MAX_VALUE) return null
            val len = lenLong.toInt()
            val endLong = i.toLong() + 12L + len
            if (endLong > b.size) return null
            val type = ascii(b, i + 4, 4)
            val dataStart = i + 8
            val end = endLong.toInt()
            // Reject corrupt kept chunks; removed ancillary chunks need not be trusted or decoded.
            if (isRequiredPngChunk(type) && !validPngCrc(b, i, end)) return null
            if (type == "IHDR") {
                if (sawHeader || i != 8 || len != 13) return null
                sawHeader = true
            }
            if (type == "IDAT") sawData = true
            if (type.firstOrNull()?.isUpperCase() == true && type !in PNG_REQUIRED_VISUAL_CHUNKS) return null
            if (type == "IEND") {
                if (len != 0 || !sawHeader || !sawData) return null
                if (!validPngCrc(b, i, end)) return null
                out.write(b, i, end - i)
                ended = true
                break // discard data appended after IEND
            }
            val keep = type in PNG_REQUIRED_VISUAL_CHUNKS || type in PNG_ALPHA_AND_ANIMATION_CHUNKS
            if (keep && type != "IEND") out.write(b, i, end - i)
            i = end
            // Touch dataStart to keep arithmetic auditable; the CRC covers it above.
            check(dataStart <= end)
        }
        return out.toByteArray().takeIf { ended }
    }

    private fun stripWebp(b: ByteArray): ByteArray? {
        if (b.size < 12 || ascii(b, 0, 4) != "RIFF" || ascii(b, 8, 4) != "WEBP") return null
        val declaredEndLong = 8L + u32le(b, 4)
        if (declaredEndLong < 12 || declaredEndLong > b.size) return null
        val declaredEnd = declaredEndLong.toInt()
        val chunks = ArrayList<Pair<String, ByteArray>>()
        var i = 12
        var hasImageData = false
        while (i < declaredEnd) {
            if (i + 8 > declaredEnd) return null
            val type = ascii(b, i, 4)
            val sizeLong = u32le(b, i + 4)
            if (sizeLong > Int.MAX_VALUE) return null
            val size = sizeLong.toInt()
            val endLong = i.toLong() + 8L + size + (size and 1)
            if (endLong > declaredEnd) return null
            val end = endLong.toInt()
            if (type == "VP8 " || type == "VP8L" || type == "ANMF") hasImageData = true
            if (type in WEBP_VISUAL_CHUNKS) {
                val chunk = b.copyOfRange(i, end)
                if (type == "VP8X") {
                    if (size < 10) return null
                    // VP8X feature flags: clear ICC, EXIF, and XMP; preserve alpha/animation.
                    chunk[8] = (u8(chunk, 8) and (0x20 or 0x08 or 0x04).inv()).toByte()
                }
                chunks += type to chunk
            }
            i = end
        }
        if (i != declaredEnd || !hasImageData) return null
        val out = ByteArrayOutputStream(b.size)
        out.write(asciiBytes("RIFF")); writeU32le(out, 0); out.write(asciiBytes("WEBP"))
        chunks.forEach { (_, chunk) -> out.write(chunk) }
        val result = out.toByteArray()
        putU32le(result, 4, (result.size - 8).toLong())
        return result
    }

    private fun stripGif(b: ByteArray): ByteArray? {
        if (b.size < 13 || (ascii(b, 0, 6) != "GIF87a" && ascii(b, 0, 6) != "GIF89a")) return null
        val out = ByteArrayOutputStream(b.size)
        out.write(b, 0, 13)
        var i = 13
        val packed = u8(b, 10)
        if (packed and 0x80 != 0) {
            val tableBytes = 3 * (1 shl ((packed and 0x07) + 1))
            if (i + tableBytes > b.size) return null
            out.write(b, i, tableBytes); i += tableBytes
        }
        var sawImage = false
        var sawTrailer = false
        while (i < b.size) {
            when (u8(b, i)) {
                0x3b -> { out.write(0x3b); sawTrailer = true; break }
                0x21 -> {
                    if (i + 2 >= b.size) return null
                    val label = u8(b, i + 1)
                    val end = gifSubBlocksEnd(b, i + 2) ?: return null
                    val isGraphicControl = label == 0xf9
                    val isLoopExtension = label == 0xff && isGifLoopExtension(b, i + 3, end)
                    if (isGraphicControl || isLoopExtension) out.write(b, i, end - i)
                    i = end
                }
                0x2c -> {
                    val descriptorEnd = i + 10
                    if (descriptorEnd > b.size) return null
                    val localPacked = u8(b, i + 9)
                    var dataStart = descriptorEnd
                    if (localPacked and 0x80 != 0) {
                        val tableBytes = 3 * (1 shl ((localPacked and 0x07) + 1))
                        if (dataStart + tableBytes > b.size) return null
                        dataStart += tableBytes
                    }
                    if (dataStart >= b.size) return null
                    val imageDataEnd = gifSubBlocksEnd(b, dataStart + 1) ?: return null
                    out.write(b, i, imageDataEnd - i)
                    i = imageDataEnd
                    sawImage = true
                }
                else -> return null
            }
        }
        return out.toByteArray().takeIf { sawImage && sawTrailer }
    }

    private fun gifFrameCount(b: ByteArray): Int {
        if (b.size < 13 || (ascii(b, 0, 6) != "GIF87a" && ascii(b, 0, 6) != "GIF89a")) return 0
        var i = 13
        val packed = u8(b, 10)
        if (packed and 0x80 != 0) i += 3 * (1 shl ((packed and 7) + 1))
        if (i > b.size) return 0
        var frames = 0
        while (i < b.size) {
            when (u8(b, i)) {
                0x3b -> return frames
                0x21 -> { i = gifSubBlocksEnd(b, i + 2) ?: return 0 }
                0x2c -> {
                    if (i + 10 > b.size) return 0
                    val p = u8(b, i + 9)
                    var start = i + 10
                    if (p and 0x80 != 0) start += 3 * (1 shl ((p and 7) + 1))
                    i = gifSubBlocksEnd(b, start + 1) ?: return 0
                    frames++
                }
                else -> return 0
            }
        }
        return 0
    }

    private fun gifSubBlocksEnd(b: ByteArray, start: Int): Int? {
        var i = start
        while (i < b.size) {
            val n = u8(b, i++)
            if (n == 0) return i
            if (i.toLong() + n > b.size) return null
            i += n
        }
        return null
    }

    private fun isGifLoopExtension(b: ByteArray, idStart: Int, end: Int): Boolean =
        idStart + 11 <= end && (ascii(b, idStart, 11) == "NETSCAPE2.0" || ascii(b, idStart, 11) == "ANIMEXTS1.0")

    private fun pngHasChunk(b: ByteArray, wanted: String): Boolean {
        if (b.size < 8 || !b.copyOfRange(0, 8).contentEquals(PNG_SIGNATURE)) return false
        var i = 8
        while (i + 12 <= b.size) {
            val n = u32be(b, i)
            if (n > Int.MAX_VALUE || i.toLong() + 12 + n > b.size) return false
            val type = ascii(b, i + 4, 4)
            if (type == wanted) return true
            i += 12 + n.toInt()
            if (type == "IEND") return false
        }
        return false
    }

    private fun webpHasAnimation(b: ByteArray): Boolean {
        if (b.size < 12 || ascii(b, 8, 4) != "WEBP") return false
        var i = 12
        val end = (8L + u32le(b, 4)).coerceAtMost(b.size.toLong()).toInt()
        while (i + 8 <= end) {
            val type = ascii(b, i, 4)
            val size = u32le(b, i + 4)
            if (size > Int.MAX_VALUE || i.toLong() + 8 + size + (size.toInt() and 1) > end) return false
            if (type == "ANIM" || type == "ANMF") return true
            if (type == "VP8X" && size > 0 && u8(b, i + 8) and 0x02 != 0) return true
            i += 8 + size.toInt() + (size.toInt() and 1)
        }
        return false
    }

    private fun validPngCrc(b: ByteArray, start: Int, end: Int): Boolean {
        val crc = CRC32()
        crc.update(b, start + 4, end - start - 8) // chunk type and data
        return crc.value == u32be(b, end - 4)
    }

    private fun isRequiredPngChunk(type: String): Boolean = type in PNG_REQUIRED_VISUAL_CHUNKS || type in PNG_ALPHA_AND_ANIMATION_CHUNKS

    private fun u8(b: ByteArray, i: Int): Int = b[i].toInt() and 0xff
    private fun u16be(b: ByteArray, i: Int): Int = (u8(b, i) shl 8) or u8(b, i + 1)
    private fun u32be(b: ByteArray, i: Int): Long = (u8(b, i).toLong() shl 24) or (u8(b, i + 1).toLong() shl 16) or (u8(b, i + 2).toLong() shl 8) or u8(b, i + 3).toLong()
    private fun u32le(b: ByteArray, i: Int): Long = u8(b, i).toLong() or (u8(b, i + 1).toLong() shl 8) or (u8(b, i + 2).toLong() shl 16) or (u8(b, i + 3).toLong() shl 24)
    private fun putU32le(b: ByteArray, i: Int, value: Long) { for (n in 0..3) b[i + n] = (value ushr (8 * n)).toByte() }
    private fun writeU32le(out: ByteArrayOutputStream, value: Long) { repeat(4) { out.write((value ushr (8 * it)).toInt() and 0xff) } }
    private fun ascii(b: ByteArray, start: Int, length: Int): String = String(b, start, length, Charsets.US_ASCII)
    private fun asciiBytes(s: String): ByteArray = s.toByteArray(Charsets.US_ASCII)

    private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
    private val PNG_REQUIRED_VISUAL_CHUNKS = setOf("IHDR", "PLTE", "IDAT", "IEND")
    private val PNG_ALPHA_AND_ANIMATION_CHUNKS = setOf("tRNS", "acTL", "fcTL", "fdAT")
    private val WEBP_VISUAL_CHUNKS = setOf("VP8X", "ALPH", "VP8 ", "VP8L", "ANIM", "ANMF")
}
