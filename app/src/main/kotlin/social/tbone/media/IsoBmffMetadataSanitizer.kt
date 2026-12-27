package social.tbone.media

import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/**
 * In-place, size-preserving removal of user metadata atoms from ISO-BMFF/QuickTime files.
 * Metadata atoms become same-size `free` atoms so chunk offsets and media payloads do not move.
 * Unknown/corrupt box layouts fail closed. Video/audio samples are not decoded or rewritten here.
 */
internal object IsoBmffMetadataSanitizer {
    private const val MAX_DEPTH = 24
    private val CONTAINERS = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex", "moof", "traf", "mfra")
    private val DROP_ATOMS = setOf(
        "udta", "meta", "uuid", "ilst", "keys", "loci", "ID32", "XMP_", "prft", "emsg", "free", "skip", "wide",
        "titl", "auth", "dscp", "cprt", "perf", "gnre", "yrrc", "rtng", "clsf", "kywd",
        "name", "©xyz", "©day", "©nam", "©ART", "©too", "©cmt", "©gen", "©alb", "©grp",
        "©wrt", "©enc", "©dir", "©lyr", "©des", "©cpy", "©inf", "©com", "©src", "©fmt", "©prd",
    )

    /** Returns true only after the entire atom tree parses and all supported tags are scrubbed. */
    fun sanitize(file: java.io.File): Boolean {
        return runCatching {
            RandomAccessFile(file, "rw").use { raf ->
            if (raf.length() < 8) return false
            var offset = 0L
            var sawFtyp = false
            var sawMedia = false
            while (offset < raf.length()) {
                val atom = readAtom(raf, offset, raf.length()) ?: return false
                if (atom.type == "ftyp") sawFtyp = true
                if (atom.type == "mdat") sawMedia = true
                if (!scrubAtomTree(raf, atom, 0)) return false
                offset = atom.end
            }
                sawFtyp && sawMedia && offset == raf.length()
            }
        }.getOrDefault(false)
    }

    private data class Atom(val start: Long, val end: Long, val header: Int, val type: String, val sizeField: Long)

    private fun readAtom(raf: RandomAccessFile, start: Long, parentEnd: Long): Atom? {
        if (start < 0 || start + 8 > parentEnd) return null
        raf.seek(start)
        val size32 = raf.readInt().toLong() and 0xffff_ffffL
        val typeBytes = ByteArray(4)
        raf.readFully(typeBytes)
        val type = String(typeBytes, StandardCharsets.ISO_8859_1)
        val header: Int
        val size: Long
        when (size32) {
            0L -> { header = 8; size = parentEnd - start }
            1L -> {
                if (start + 16 > parentEnd) return null
                val extended = raf.readLong()
                if (extended < 16) return null
                header = 16; size = extended
            }
            else -> { if (size32 < 8) return null; header = 8; size = size32 }
        }
        val end = start + size
        if (end < start || end > parentEnd) return null
        return Atom(start, end, header, type, size32)
    }

    private fun scrubAtomTree(raf: RandomAccessFile, atom: Atom, depth: Int): Boolean {
        if (depth > MAX_DEPTH) return false
        if (atom.type in DROP_ATOMS || atom.type.startsWith('©')) {
            replaceWithFree(raf, atom)
            return true
        }
        if (atom.type in setOf("mvhd", "tkhd", "mdhd")) {
            return zeroMediaTimes(raf, atom)
        }
        if (atom.type in CONTAINERS) {
            var child = atom.start + atom.header
            while (child < atom.end) {
                val nested = readAtom(raf, child, atom.end) ?: return false
                if (!scrubAtomTree(raf, nested, depth + 1)) return false
                child = nested.end
            }
            return child == atom.end
        }
        // Media sample payloads are opaque; do not search/alter compressed video or audio data.
        return true
    }

    private fun replaceWithFree(raf: RandomAccessFile, atom: Atom) {
        require(atom.end - atom.start >= atom.header.toLong())
        raf.seek(atom.start + 4)
        raf.write(byteArrayOf('f'.code.toByte(), 'r'.code.toByte(), 'e'.code.toByte(), 'e'.code.toByte()))
        val zeros = ByteArray(8192)
        var at = atom.start + atom.header
        while (at < atom.end) {
            val n = minOf(zeros.size.toLong(), atom.end - at).toInt()
            raf.seek(at)
            raf.write(zeros, 0, n)
            at += n
        }
    }

    private fun zeroMediaTimes(raf: RandomAccessFile, atom: Atom): Boolean {
        val versionOffset = atom.start + atom.header
        if (versionOffset + 4 > atom.end) return false
        raf.seek(versionOffset)
        val version = raf.readUnsignedByte()
        if (version !in 0..1) return false
        val (creationOffset, modificationOffset, width) = if (version == 1) Triple(4L, 12L, 8) else Triple(4L, 8L, 4)
        val payloadBase = atom.start + atom.header
        if (payloadBase + modificationOffset + width > atom.end) return false
        zeroRange(raf, payloadBase + creationOffset, width, atom.end)
        zeroRange(raf, payloadBase + modificationOffset, width, atom.end)
        return true
    }

    private fun zeroRange(raf: RandomAccessFile, start: Long, width: Int, end: Long) {
        if (start < 0 || start + width > end) return
        raf.seek(start)
        repeat(width) { raf.writeByte(0) }
    }
}
