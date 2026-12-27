package social.tbone.media

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * Lossless tag removal for common audio containers. It copies coded audio frames unchanged and
 * removes only container-level metadata. Unsupported/malformed containers return null; callers
 * must not fall back to the source bytes without an explicit original-audio override.
 */
internal object AudioMetadataSanitizer {
    fun sanitize(source: File): File? {
        val out = File.createTempFile("tbone_audio_clean_", ".${source.extension.ifBlank { "bin" }}", source.parentFile)
        val ok = runCatching {
            when (source.extension.lowercase()) {
                "mp3" -> stripMp3(source, out)
                "flac" -> stripFlac(source, out)
                "wav", "wave" -> stripWav(source, out)
                "m4a", "mp4", "mov" -> source.copyTo(out, overwrite = true).let { IsoBmffMetadataSanitizer.sanitize(out) }
                else -> false
            }
        }.getOrDefault(false)
        if (!ok || out.length() == 0L) { out.delete(); return null }
        return out
    }

    private fun stripMp3(source: File, out: File): Boolean {
        return RandomAccessFile(source, "r").use { input ->
        val total = input.length()
        var start = 0L
        if (total >= 10 && has(input, 0, "ID3")) {
            input.seek(6)
            val a = input.readUnsignedByte(); val b = input.readUnsignedByte(); val c = input.readUnsignedByte(); val d = input.readUnsignedByte()
            if (listOf(a, b, c, d).any { it and 0x80 != 0 }) return false
            val payload = (a.toLong() shl 21) or (b.toLong() shl 14) or (c.toLong() shl 7) or d.toLong()
            input.seek(5); val flags = input.readUnsignedByte()
            start = 10L + payload + if (flags and 0x10 != 0) 10L else 0L
            if (start > total) return false
        }
        var end = total
        var changed: Boolean
        do {
            changed = false
            if (end - start >= 128 && has(input, end - 128, "TAG")) { end -= 128; changed = true; continue }
            if (end - start >= 32 && has(input, end - 32, "APETAGEX")) {
                input.seek(end - 20)
                val tagSize = readU32le(input)
                input.seek(end - 12)
                val flags = readU32le(input)
                val hasHeader = flags and 0x2000_0000L != 0L
                val totalTagBytes = tagSize + if (hasHeader) 32L else 0L
                if (tagSize < 32 || totalTagBytes > end - start) return false
                end -= totalTagBytes
                changed = true
            }
            if (end - start >= 15 && has(input, end - 9, "LYRICS200")) {
                val digits = ByteArray(6); input.seek(end - 15); input.readFully(digits)
                if (digits.all { it.toInt().toChar().isDigit() }) {
                    val body = String(digits, Charsets.US_ASCII).toLong()
                    val tagBytes = body + 26L // LyricsBEGIN + body + six digits + LYRICS200
                    if (tagBytes > end - start) return false
                    end -= tagBytes
                    changed = true
                }
            }
        } while (changed)
        if (end <= start) return false
        FileOutputStream(out, false).use { output -> copyRange(input, output, start, end - start) }
        true
        }
    }

    private fun stripFlac(source: File, out: File): Boolean {
        return RandomAccessFile(source, "r").use { input ->
        if (input.length() < 42 || !has(input, 0, "fLaC")) return false
        input.seek(4)
        val firstHeader = input.readUnsignedByte()
        val firstType = firstHeader and 0x7f
        val firstLen = readU24be(input)
        if (firstType != 0 || firstLen != 34 || 8L + firstLen > input.length()) return false
        FileOutputStream(out, false).use { output ->
            output.write("fLaC".toByteArray(Charsets.US_ASCII))
            // STREAMINFO is the only metadata block retained; mark it final.
            output.write(0x80)
            output.write((firstLen ushr 16) and 0xff); output.write((firstLen ushr 8) and 0xff); output.write(firstLen and 0xff)
            input.seek(8); copyRange(input, output, 8, firstLen.toLong())
            var cursor = 8L + firstLen
            var last = firstHeader and 0x80 != 0
            while (!last) {
                if (cursor + 4 > input.length()) return false
                input.seek(cursor)
                val h = input.readUnsignedByte()
                val type = h and 0x7f
                val len = readU24be(input)
                val next = cursor + 4L + len
                if (next > input.length() || type == 0) return false
                last = h and 0x80 != 0
                cursor = next
            }
            if (cursor >= input.length()) return false
            copyRange(input, output, cursor, input.length() - cursor)
        }
        true
        }
    }

    private fun stripWav(source: File, out: File): Boolean {
        return RandomAccessFile(source, "r").use { input ->
        if (input.length() < 44 || !has(input, 0, "RIFF") || !has(input, 8, "WAVE")) return false
        input.seek(4); val riffSize = readU32le(input)
        val logicalEnd = 8L + riffSize
        if (logicalEnd > input.length() || logicalEnd < 12) return false
        val temp = FileOutputStream(out, false)
        var outputCount = 12L
        temp.use { output ->
            output.write("RIFF".toByteArray(Charsets.US_ASCII)); output.write(ByteArray(4)); output.write("WAVE".toByteArray(Charsets.US_ASCII))
            var cursor = 12L
            var fmt = false
            var data = false
            while (cursor < logicalEnd) {
                if (cursor + 8 > logicalEnd) return false
                input.seek(cursor)
                val idBytes = ByteArray(4); input.readFully(idBytes)
                val id = String(idBytes, Charsets.US_ASCII)
                val len = readU32le(input)
                val payload = cursor + 8L
                val paddedEnd = payload + len + (len and 1L)
                if (paddedEnd > logicalEnd) return false
                if (id == "fmt " || id == "data" || id == "fact") {
                    output.write(idBytes); writeU32le(output, len)
                    copyRange(input, output, payload, len)
                    if (len and 1L != 0L) { input.seek(payload + len); output.write(input.readUnsignedByte()) }
                    outputCount += 8L + len + (len and 1L)
                    if (id == "fmt ") fmt = true
                    if (id == "data") data = true
                }
                cursor = paddedEnd
            }
            if (!fmt || !data) return false
            output.flush()
            out.seekAndWriteRiffLength(outputCount - 8L)
        }
        out.length() > 44
        }
    }

    private fun File.seekAndWriteRiffLength(length: Long) = RandomAccessFile(this, "rw").use { it.seek(4); writeU32le(it, length) }

    private fun has(file: RandomAccessFile, offset: Long, marker: String): Boolean {
        if (offset < 0 || offset + marker.length > file.length()) return false
        val bytes = ByteArray(marker.length); file.seek(offset); file.readFully(bytes)
        return bytes.contentEquals(marker.toByteArray(Charsets.ISO_8859_1))
    }

    private fun copyRange(input: RandomAccessFile, output: java.io.OutputStream, start: Long, length: Long) {
        input.seek(start)
        val buffer = ByteArray(64 * 1024)
        var remaining = length
        while (remaining > 0) {
            val n = minOf(buffer.size.toLong(), remaining).toInt()
            input.readFully(buffer, 0, n)
            output.write(buffer, 0, n)
            remaining -= n
        }
    }

    private fun readU24be(input: RandomAccessFile): Int =
        (input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 8) or input.readUnsignedByte()

    private fun readU32le(input: RandomAccessFile): Long =
        input.readUnsignedByte().toLong() or (input.readUnsignedByte().toLong() shl 8) or
            (input.readUnsignedByte().toLong() shl 16) or (input.readUnsignedByte().toLong() shl 24)

    private fun writeU32le(output: java.io.OutputStream, value: Long) {
        repeat(4) { output.write((value ushr (8 * it)).toInt() and 0xff) }
    }

    private fun writeU32le(output: RandomAccessFile, value: Long) {
        repeat(4) { output.writeByte((value ushr (8 * it)).toInt() and 0xff) }
    }
}
