package social.tbone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Codec
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import timber.log.Timber
import social.tbone.util.copyBounded
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * A file that has been prepared for upload, together with the MIME type and
 * extension that **describe the bytes on disk**.
 *
 * The MIME type is not cosmetic: Blossom servers validate it against the body
 * (`Content-Type header does not match the file content`) and store it as the
 * blob's `Content-Type`, which is what every client uses to render the media
 * afterwards. Reporting the *original* picker MIME while sending re-encoded
 * JPEG bytes — as the previous implementation did — is what made some servers
 * refuse uploads outright.
 */
data class PreparedMedia(
    val file: File,
    val mime: String,
    val extension: String,
    /** Pixel dimensions of the prepared file when known (images/videos). */
    val width: Int? = null,
    val height: Int? = null,
    /** True when the selected format's cleanup pass completed; not a promise against proprietary fields or steganography. */
    val metadataSanitized: Boolean = false,
) {
    val sizeBytes: Long get() = file.length()
}

/**
 * Prepares media before upload:
 *  - IMAGES: static images are decoded upright, encoded within optional size
 *    limits, and stripped of non-visual container metadata; alpha is retained.
 *    Supported GIF/APNG/WebP animations keep their frames while metadata
 *    extensions/chunks are removed. Unsupported or malformed images fail closed.
 *  - VIDEOS: transcoded to the selected H.264/MP4 profile when beneficial;
 *    supported MP4 metadata is scrubbed before upload. Unsupported containers
 *    are rejected rather than sent with unverified embedded metadata.
 *  - AUDIO: supported MP3/FLAC/WAV/MP4-family container tags are removed
 *    losslessly; unsupported or malformed formats fail closed. Optional AAC/M4A
 *    re-encoding remains available.
 *  - FILES: any other file is copied unchanged and uploaded with its detected
 *    MIME type and extension (application/octet-stream when unknown).
 *
 * Every entry point returns a [PreparedMedia] so callers always know the true
 * MIME type and extension of the prepared file.
 */
object MediaProcessor {

    /** The profile-picture / banner cap: 800 KB. */
    const val AVATAR_MAX_BYTES = 800L * 1024L

    private const val MAX_IMAGE_DIMENSION = 2048
    private const val MAX_IMAGE_SOURCE_BYTES = 64L * 1024L * 1024L
    private const val MAX_IMAGE_SOURCE_PIXELS = 100_000_000L

    /** MIME + extension of the re-encoded image pipeline (always JPEG). */
    private const val IMAGE_MIME = "image/jpeg"
    private const val IMAGE_EXT = "jpg"

    /** MIME + extension of the Media3 transcode output (always MP4). */
    private const val VIDEO_MIME = "video/mp4"
    private const val VIDEO_EXT = "mp4"
    /**
     * Safety ceiling for a video picked for upload — **not** a product limit.
     *
     * v0.4.1 introduced a 10 MB ceiling and rejected anything larger before the
     * transcoder ran, which is smaller than a 20-second phone clip: virtually
     * every video failed with "video is too big". The server already enforces
     * its own size limit (Blossom answers 413 `file too large`), so the client
     * only guards against absurd files, and everything under this ceiling is
     * uploaded (transcoded when that genuinely makes it smaller).
     */
    const val VIDEO_MAX_BYTES = VideoUploadPolicy.MAX_BYTES


    private val VIDEO_TOO_BIG_MESSAGE: String
        get() = "video is larger than ${VIDEO_MAX_BYTES / (1024L * 1024L)} MB"
    /** Same safety ceiling as video; servers may impose smaller limits. */
    const val AUDIO_MAX_BYTES = 500L * 1024L * 1024L
    private val AUDIO_TOO_BIG_MESSAGE: String get() = "audio is larger than ${AUDIO_MAX_BYTES / (1024L * 1024L)} MB"
    private const val AUDIO_COMPRESSED_MIME = "audio/mp4"
    private const val AUDIO_COMPRESSED_EXT = "m4a"

    /** Safety ceiling for GIFs and arbitrary files: 500 MB. */
    const val FILE_MAX_BYTES = VideoUploadPolicy.MAX_BYTES
    private val FILE_TOO_BIG_MESSAGE: String get() = "file is larger than ${FILE_MAX_BYTES / (1024L * 1024L)} MB"

    /**
     * Prepares any file for upload. The bytes are copied unchanged — no
     * re-encoding, no size cap beyond the 500 MB safety ceiling — and the
     * MIME type is the provider's declaration, the extension-based guess, or
     * `application/octet-stream` when both are unknown. Servers validate the
     * declared type against the body, so both are reported honestly.
     */
    suspend fun prepareFileMedia(
        context: Context,
        uri: Uri,
    ): PreparedMedia? {
        val (declaredMime, nameExtension) = withContext(Dispatchers.IO) {
            sourceMimeOf(context, uri) to MimeTypes.extensionFromFileName(sourceNameOf(context, uri))
        }
        val mime = declaredMime
            ?: MimeTypes.mimeForExtension(nameExtension)
            ?: "application/octet-stream"
        // Some pickers route a selected image through the generic-file branch.
        // Never let that be a metadata-sanitization bypass.
        if (mime.startsWith("image/", ignoreCase = true) || MimeTypes.mimeForExtension(nameExtension)?.startsWith("image/") == true) {
            return prepareImageMedia(context, uri)
        }
        val extension = nameExtension.ifBlank {
            MimeTypes.extensionFor(mime).ifBlank { "bin" }
        }
        val sourceCopy = copyToCache(context, uri, extension, "tbone_file", FILE_MAX_BYTES, FILE_TOO_BIG_MESSAGE)
            ?: return null
        val imageSignature = try {
            withContext(Dispatchers.IO) {
                sourceCopy.inputStream().use { input ->
                    val header = ByteArray(12)
                    var count = 0
                    while (count < header.size) {
                        val read = input.read(header, count, header.size - count)
                        if (read <= 0) break
                        count += read
                    }
                    if (count == 0) null else ImageMetadataStripper.detect(header.copyOf(count))
                }
            }
        } catch (failure: Throwable) {
            sourceCopy.delete()
            throw failure
        }
        if (imageSignature != null) {
            sourceCopy.delete()
            return prepareImageMedia(context, uri)
        }
        return PreparedMedia(sourceCopy, mime, extension)
    }

    /**
     * Prepares an image through one metadata-cleaning boundary. Static images are decoded upright,
     * encoded afresh, then stripped of ancillary container chunks. Animated formats use a
     * format-aware chunk scrubber; malformed or unsupported animations fail closed.
     */
    suspend fun prepareImageMedia(
        context: Context,
        uri: Uri,
        maxBytes: Long? = null,
        compress: Boolean = true,
        preservePng: Boolean = false,
        outputFormat: String = "jpeg",
        /** Optional decode/encode ceiling for local avatars; upload callers keep 2048 px. */
        maximumDimension: Int = MAX_IMAGE_DIMENSION,
    ): PreparedMedia? {
        val sourceExtension = withContext(Dispatchers.IO) { MimeTypes.extensionFromFileName(sourceNameOf(context, uri)) }
        val source = copyToCache(
            context, uri, sourceExtension, "tbone_image_source", MAX_IMAGE_SOURCE_BYTES,
            "image is larger than ${MAX_IMAGE_SOURCE_BYTES / (1024L * 1024L)} MB",
        ) ?: return null
        try {
            // Classify from a small header instead of loading the whole source
            // into a ByteArray: on camera-sized photos that extra full-file copy
            // (alongside the decoded bitmap and re-encoded output) could exhaust
            // the heap and crash the app while picking a photo to upload.
            val header = withContext(Dispatchers.IO) {
                val buffer = ByteArray(16)
                var total = 0
                source.inputStream().use { input ->
                    while (total < buffer.size) {
                        val read = input.read(buffer, total, buffer.size - total)
                        if (read < 0) break
                        total += read
                    }
                }
                buffer.copyOf(total)
            }
            val format = ImageMetadataStripper.detect(header)
                ?: throw IllegalArgumentException("This image format cannot be safely cleaned before upload")
            if (ImageMetadataStripper.isAnimated(source)) {
                val animationOrientation = readExifOrientation(context, Uri.fromFile(source))
                    ?: throw IllegalArgumentException("Animation orientation could not be verified; it was not uploaded")
                if (animationOrientation != ExifInterface.ORIENTATION_NORMAL) {
                    throw IllegalArgumentException("Animated images with EXIF orientation are not supported safely; the image was not uploaded")
                }
                val sourceBytes = withContext(Dispatchers.IO) { source.readBytes() }
                val cleaned = ImageMetadataStripper.strip(sourceBytes, format)
                    ?: throw IllegalArgumentException("This animation could not be safely cleaned; it was not uploaded")
                val (animationWidth, animationHeight) = withContext(Dispatchers.IO) { imageSizeOf(source) }
                if (animationWidth == null || animationHeight == null || animationWidth > maximumDimension ||
                    animationHeight > maximumDimension || animationWidth.toLong() * animationHeight > MAX_IMAGE_SOURCE_PIXELS
                ) throw IllegalArgumentException("Animation dimensions cannot be safely processed; maximum side is $maximumDimension px")
                if (maxBytes != null && cleaned.size > maxBytes) {
                    throw IllegalArgumentException("Animated image is larger than the ${maxBytes / 1024} KB limit after metadata removal")
                }
                val extension = when (format) {
                    ImageMetadataStripper.Format.GIF -> "gif"
                    ImageMetadataStripper.Format.WEBP -> "webp"
                    ImageMetadataStripper.Format.PNG -> "png"
                    ImageMetadataStripper.Format.JPEG -> "jpg"
                }
                val mime = MimeTypes.mimeForExtension(extension) ?: "application/octet-stream"
                val output = File.createTempFile("tbone_image_clean_", ".$extension", context.cacheDir)
                try {
                    withContext(Dispatchers.IO) { output.writeBytes(cleaned) }
                    val (w, h) = withContext(Dispatchers.IO) { imageSizeOf(output) }
                    return PreparedMedia(output, mime, extension, w, h, metadataSanitized = true)
                } catch (failure: Throwable) {
                    output.delete()
                    throw failure
                }
            }
            val output = prepareImageFile(
                context = context,
                uri = Uri.fromFile(source),
                maxBytes = maxBytes,
                compress = compress,
                outputFormat = if (preservePng) "png" else outputFormat,
                maximumDimension = maximumDimension,
            ) ?: throw IllegalArgumentException("Image could not be decoded and safely cleaned")
            val ext = output.extension.substringAfterLast('.', "jpg").lowercase()
            val mime = MimeTypes.mimeForExtension(ext) ?: "application/octet-stream"
            val (w, h) = withContext(Dispatchers.IO) { imageSizeOf(output) }
            return PreparedMedia(output, mime, ext, w, h, metadataSanitized = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (oom: OutOfMemoryError) {
            // Convert a fatal allocation failure into a normal upload error so
            // the composer shows a message instead of white-screening/crashing.
            Timber.w(oom, "image preparation ran out of memory")
            throw IllegalStateException("Image is too large to prepare safely; try a smaller photo")
        } finally {
            source.delete()
        }
    }

    /**
     * Prepares a video for upload. Media3 Transformer runs whenever
     * compression is enabled — tall sources are downscaled to the upload
     * profile, bitrate is capped, everything is standardized to H.264/MP4,
     * and a successful transcode is normally used as the upload. Metadata
     * handling is not assumed to be clean: the benchmark confirms that
     * Media3 can preserve synthetic GPS tags, so both transcodes and source
     * fallbacks pass through the supported MP4 atom scrubber. Unsupported
     * containers fail closed rather than being sent without that check.
     */
    suspend fun prepareVideoMedia(
        context: Context,
        uri: Uri,
        compress: Boolean = true,
        profile: VideoUploadProfile = VideoUploadProfile.SMALLEST,
    ): PreparedMedia? {
        val (sourceMime, sourceExtension, sourceSize) = withContext(Dispatchers.IO) {
            val (mime, extension) = videoSourceType(context, uri)
            Triple(mime, extension, sourceSizeOf(context, uri))
        }
        if (!VideoUploadPolicy.isWithinCeiling(sourceSize)) throw IllegalArgumentException(VIDEO_TOO_BIG_MESSAGE)

        // Snapshot and enforce the real byte ceiling before giving a provider's
        // stream to a codec. A provider's reported SIZE can be absent or false.
        val sourceCopy = copyVideoToCache(context, uri, sourceExtension) ?: return null
        try {
            if (!compress) {
                val sanitized = withContext(Dispatchers.IO) { IsoBmffMetadataSanitizer.sanitize(sourceCopy) }
                if (!sanitized) throw IllegalArgumentException("Video metadata could not be safely removed; it was not uploaded")
                val (w, h) = withContext(Dispatchers.IO) { videoSizeOf(context, Uri.fromFile(sourceCopy)) }
                return PreparedMedia(sourceCopy, sourceMime, sourceExtension, w, h, metadataSanitized = true)
            }
            val sourceHeight = withContext(Dispatchers.IO) { videoHeightOf(context, Uri.fromFile(sourceCopy)) }
            val transcoded = try {
                transcodeVideo(
                    context, Uri.fromFile(sourceCopy), sourceHeight,
                    maximumDisplayHeight = profile.maxDisplayHeight,
                    targetBitrateOverride = profile.targetVideoBitrateBps,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Timber.w(error, "video transcode unavailable; uploading original file")
                null
            }
            // Keep a transcode only when it passes the container sanitizer and
            // is genuinely smaller. Otherwise sanitize the original container;
            // never silently fall back to unverified source bytes.
            val sanitizedTranscode = transcoded?.takeIf {
                withContext(Dispatchers.IO) { it.exists() && it.length() > 0L && IsoBmffMetadataSanitizer.sanitize(it) }
            }
            if (sanitizedTranscode != null &&
                VideoUploadPolicy.preferTranscoded(sanitizedTranscode.length(), sourceCopy.length()) &&
                VideoUploadPolicy.isWithinCeiling(sanitizedTranscode.length())) {
                val (w, h) = withContext(Dispatchers.IO) { videoSizeOf(context, Uri.fromFile(sanitizedTranscode)) }
                sourceCopy.delete()
                return PreparedMedia(sanitizedTranscode, VIDEO_MIME, VIDEO_EXT, w, h, metadataSanitized = true)
            }
            transcoded?.delete()
            if (!withContext(Dispatchers.IO) { IsoBmffMetadataSanitizer.sanitize(sourceCopy) }) {
                throw IllegalArgumentException("Video metadata could not be safely removed; it was not uploaded")
            }
            val (dispW, dispH) = withContext(Dispatchers.IO) {
                videoSizeOf(context, Uri.fromFile(sourceCopy))
            }
            return PreparedMedia(sourceCopy, sourceMime, sourceExtension, dispW, dispH, metadataSanitized = true)
        } catch (failure: Throwable) {
            sourceCopy.delete()
            throw failure
        }
    }

    /**
     * Prepares audio for upload. Known tags are removed losslessly from MP3,
     * FLAC, WAV, and MP4-family containers. Compression is opt-in; when enabled,
     * Media3 creates an AAC/M4A rendition. Unsupported input is rejected unless
     * the caller explicitly selects preserveOriginal.
     */
    suspend fun prepareAudioMedia(
        context: Context,
        uri: Uri,
        compress: Boolean = false,
        preserveOriginal: Boolean = false,
    ): PreparedMedia? {
        val (declaredMime, nameExtension, sourceSize) = withContext(Dispatchers.IO) {
            Triple(
                sourceMimeOf(context, uri)?.takeIf { MimeTypes.isAudio(it) },
                MimeTypes.extensionFromFileName(sourceNameOf(context, uri)),
                sourceSizeOf(context, uri),
            )
        }
        val inferredMime = MimeTypes.mimeForExtension(nameExtension)?.takeIf { MimeTypes.isAudio(it) }
        val sourceMime = inferredMime ?: declaredMime ?: return null
        val sourceExtension = nameExtension.takeIf { inferredMime != null }
            ?: MimeTypes.extensionFor(sourceMime).ifBlank { return null }

        if (sourceSize > AUDIO_MAX_BYTES) throw IllegalArgumentException(AUDIO_TOO_BIG_MESSAGE)
        // Always use an app-owned staging file. Returning a file:// source here
        // lets the upload caller's cleanup delete the user's original recording.
        // The streaming cap also covers providers that omit or misreport SIZE.
        val sourceCopy = copyToCache(context, uri, sourceExtension, "tbone_audio", AUDIO_MAX_BYTES, AUDIO_TOO_BIG_MESSAGE)
            ?: return null
        try {
            if (preserveOriginal) return PreparedMedia(sourceCopy, sourceMime, sourceExtension)
            if (compress) {
                val transcoded = try {
                    transcodeAudio(context, Uri.fromFile(sourceCopy))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Timber.w(error, "audio transcode unavailable; uploading original file")
                    null
                }
                // As with video: a successful re-encode is the compressed,
                // metadata-stripped upload and is always used when
                // compression is on; the old smaller-only rule discarded it
                // and sent the original (with its tags) instead.
                if (transcoded != null && transcoded.exists() && transcoded.length() > 0L) {
                    val sanitized = withContext(Dispatchers.IO) { AudioMetadataSanitizer.sanitize(transcoded) }
                    transcoded.delete()
                    if (sanitized != null) {
                        sourceCopy.delete()
                        return PreparedMedia(sanitized, AUDIO_COMPRESSED_MIME, AUDIO_COMPRESSED_EXT, metadataSanitized = true)
                    }
                } else {
                    transcoded?.delete()
                }
            }
            val sanitizedSource = withContext(Dispatchers.IO) { AudioMetadataSanitizer.sanitize(sourceCopy) }
                ?: throw IllegalArgumentException("Audio metadata could not be safely removed; it was not uploaded")
            sourceCopy.delete()
            return PreparedMedia(sanitizedSource, sourceMime, sourceExtension, metadataSanitized = true)
        } catch (failure: Throwable) {
            sourceCopy.delete()
            throw failure
        }
    }

    /** The MIME type the content resolver reports for [uri] (may be null). */
    private fun sourceMimeOf(context: Context, uri: Uri): String? =
        runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?.substringBefore(';')
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true) }

    private fun sourceNameOf(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment?.substringAfterLast('/')
        val name = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return name ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun sourceSizeOf(context: Context, uri: Uri): Long = runCatching {
        if (uri.scheme == "file") {
            uri.path?.let(::File)?.takeIf { it.exists() }?.length() ?: -1L
        } else {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
            } ?: -1L
        }
    }.getOrDefault(-1L)

    private fun videoSourceType(context: Context, uri: Uri): Pair<String, String> {
        val declaredMime = sourceMimeOf(context, uri)
        val nameExtension = MimeTypes.extensionFromFileName(sourceNameOf(context, uri))
        val inferredMime = MimeTypes.mimeForExtension(nameExtension)?.takeIf { MimeTypes.isVideo(it) }
        // Prefer a known file extension over a generic provider MIME; several
        // document providers mislabel Matroska/AVI files as video/mp4.
        val mime = inferredMime
            ?: declaredMime?.takeIf { MimeTypes.isVideo(it) }
            ?: declaredMime
            ?: VIDEO_MIME
        val extension = nameExtension.ifBlank {
            MimeTypes.extensionFor(mime).ifBlank { VIDEO_EXT }
        }
        return mime to extension
    }

    private suspend fun copyToCache(
        context: Context, uri: Uri, extension: String, prefix: String,
        maxBytes: Long, tooLarge: String,
    ): File? = withContext(Dispatchers.IO) {
        val suffix = extension.takeIf { it.isNotBlank() && it.all(Char::isLetterOrDigit) } ?: "bin"
        val input = if (uri.scheme == "file") {
            uri.path?.let(::File)?.takeIf { it.exists() }?.inputStream()
        } else context.contentResolver.openInputStream(uri)
        if (input == null) return@withContext null
        val out = try { File.createTempFile("${prefix}_", ".$suffix", context.cacheDir) }
            catch (error: Throwable) { input.close(); throw error }
        try {
            val count = input.use { source -> out.outputStream().use { output -> source.copyBounded(output, maxBytes, tooLarge) } }
            if (count == 0L) { out.delete(); null } else out
        } catch (error: Throwable) {
            out.delete()
            throw error
        }
    }

    private suspend fun copyVideoToCache(context: Context, uri: Uri, extension: String): File? =
        copyToCache(context, uri, extension, "tbone_video", VIDEO_MAX_BYTES, VIDEO_TOO_BIG_MESSAGE)

    private suspend fun prepareImageFile(
        context: Context,
        uri: Uri,
        maxBytes: Long?,
        compress: Boolean,
        outputFormat: String = "jpeg",
        maximumDimension: Int = MAX_IMAGE_DIMENSION,
    ): File? = withContext(Dispatchers.IO) {
        var output: File? = null
        var keepOutput = false
        var bitmap: Bitmap? = null
        try {
            val orientation = readExifOrientation(context, uri) ?: return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // With inJustDecodeBounds=true, BitmapFactory intentionally returns
            // null even when it successfully reads the image and fills outWidth/
            // outHeight. Treating that expected null as a decode failure rejected
            // every static image before it could be sanitized or uploaded.
            val boundsInput = context.contentResolver.openInputStream(uri)
                ?: return@withContext null
            boundsInput.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                bounds.outWidth.toLong() * bounds.outHeight.toLong() > MAX_IMAGE_SOURCE_PIXELS
            ) return@withContext null

            var sample = 1
            while (bounds.outWidth / sample > maximumDimension || bounds.outHeight / sample > maximumDimension) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
            bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@withContext null
            bitmap = applyOrientation(bitmap!!, orientation)

            // JPEG is the compatibility default for opaque photos. Never flatten transparency.
            val chosen = when {
                outputFormat == "png" -> ImageMetadataStripper.Format.PNG
                bitmap!!.hasAlpha() && outputFormat != "webp" -> ImageMetadataStripper.Format.PNG
                outputFormat == "webp" -> ImageMetadataStripper.Format.WEBP
                else -> ImageMetadataStripper.Format.JPEG
            }
            val (suffix, encoder) = when (chosen) {
                ImageMetadataStripper.Format.PNG -> "png" to Bitmap.CompressFormat.PNG
                ImageMetadataStripper.Format.WEBP -> "webp" to Bitmap.CompressFormat.WEBP
                else -> "jpg" to Bitmap.CompressFormat.JPEG
            }
            val file = File.createTempFile("tbone_media_clean_", ".$suffix", context.cacheDir)
            output = file
            var quality = if (compress) 88 else 100
            var maxDimension = minOf(maxOf(bitmap!!.width, bitmap!!.height), maximumDimension)
            while (true) {
                val encoded = FileOutputStream(file).use { stream -> bitmap!!.compress(encoder, quality, stream) }
                if (!encoded) return@withContext null
                if (maxBytes == null || file.length() <= maxBytes) break
                if (encoder != Bitmap.CompressFormat.PNG && quality > 48) {
                    quality = (quality - 8).coerceAtLeast(48)
                    continue
                }
                if (maxDimension <= 256) break
                maxDimension = (maxDimension * 3 / 4).coerceAtLeast(256)
                val scale = (maxDimension.toFloat() / maxOf(bitmap!!.width, bitmap!!.height)).coerceAtMost(1f)
                val scaled = Bitmap.createScaledBitmap(
                    bitmap!!,
                    (bitmap!!.width * scale).toInt().coerceAtLeast(1),
                    (bitmap!!.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                if (scaled !== bitmap) {
                    bitmap!!.recycle()
                    bitmap = scaled
                }
            }
            if (file.length() <= 0L) return@withContext null

            // The encoder starts from pixels, then the container pass removes every ancillary
            // metadata/profile chunk and trailing payload while retaining essential image data.
            val encoded = file.readBytes()
            val cleaned = ImageMetadataStripper.strip(encoded, chosen) ?: return@withContext null
            if (maxBytes != null && cleaned.size.toLong() > maxBytes) return@withContext null
            FileOutputStream(file, false).use { it.write(cleaned) }
            if (!file.exists() || file.length() <= 0L || (maxBytes != null && file.length() > maxBytes)) return@withContext null
            keepOutput = true
            file
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            Timber.w(failure, "image normalization or metadata stripping failed closed")
            null
        } finally {
            if (!keepOutput) output?.delete()
            bitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    @OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun transcodeAudio(context: Context, uri: Uri): File? {
        val out = File(context.cacheDir, "tbone_audio_comp_${java.util.UUID.randomUUID()}.m4a")
        val edited = EditedMediaItem.Builder(MediaItem.fromUri(uri))
            .setRemoveVideo(true)
            .setRemoveAudio(false)
            .build()
        val composition = Composition.Builder(EditedMediaItemSequence(edited)).build()
        val defaultEncoderFactory = DefaultEncoderFactory.Builder(context).build()
        // Media3 1.4 exposes bitrate on the requested audio Format, while the
        // newer AudioEncoderSettings convenience API is not in this version.
        // Wrap its factory so AAC is encoded at a modest voice-note bitrate.
        val encoderFactory = object : Codec.EncoderFactory {
            override fun createForAudioEncoding(inputFormat: Format): Codec =
                defaultEncoderFactory.createForAudioEncoding(
                    inputFormat.buildUpon().setAverageBitrate(64_000).build(),
                )

            override fun createForVideoEncoding(inputFormat: Format): Codec =
                defaultEncoderFactory.createForVideoEncoding(inputFormat)

            override fun audioNeedsEncoding(): Boolean = true

            override fun videoNeedsEncoding(): Boolean = defaultEncoderFactory.videoNeedsEncoding()
        }

        return suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(out) else out.delete()
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        Timber.w(exportException, "audio transcode failed")
                        out.delete()
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()
            runCatching {
                transformer.start(composition, out.absolutePath)
            }.onFailure {
                out.delete()
                if (cont.isActive) cont.resumeWithException(it)
            }
            cont.invokeOnCancellation {
                transformer.cancel()
                out.delete()
            }
        }
    }

    /** Pixel size of an image file from its header, without a full decode. */
    private fun imageSizeOf(file: File): Pair<Int?, Int?> = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val w = bounds.outWidth.takeIf { it > 0 }
        val h = bounds.outHeight.takeIf { it > 0 }
        w to h
    }.getOrDefault(null to null)

    /** Displayed (post-rotation) pixel size of a video, or nulls if unknown. */
    private fun videoSizeOf(context: Context, uri: Uri): Pair<Int?, Int?> = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "file") {
                uri.path?.let { path -> retriever.setDataSource(path) }
            } else {
                retriever.setDataSource(context, uri)
            }
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            if (width <= 0 || height <= 0) null to null
            else if (rotation == 90 || rotation == 270) height to width
            else width to height
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(null to null)

    /** Height (as displayed, i.e. after rotation) of the source video, or 0 if unknown. */
    private fun videoHeightOf(context: Context, uri: Uri): Int = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "file") {
                uri.path?.let { path -> retriever.setDataSource(path) }
            } else {
                retriever.setDataSource(context, uri)
            }
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            // A portrait clip is stored landscape plus a 90° rotation flag; the
            // height that decides whether to downscale is the displayed one.
            if (rotation == 90 || rotation == 270) width else height
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(0)

    /** Benchmark-only entry point for controlled candidate profiles; production policy is unchanged. */
    internal suspend fun transcodeVideoForBenchmark(
        context: Context,
        uri: Uri,
        sourceDisplayHeight: Int,
        maximumDisplayHeight: Int,
        targetBitrateBps: Int,
    ): File? = transcodeVideo(
        context = context,
        uri = uri,
        sourceHeight = sourceDisplayHeight,
        maximumDisplayHeight = maximumDisplayHeight,
        targetBitrateOverride = targetBitrateBps,
    )

    private suspend fun transcodeVideo(
        context: Context,
        uri: Uri,
        sourceHeight: Int,
        maximumDisplayHeight: Int = VideoUploadProfile.SMALLEST.maxDisplayHeight,
        targetBitrateOverride: Int? = null,
        compactVideo: Boolean = false,
    ): File? {
        val out = File(context.cacheDir, "tbone_video_comp_${java.util.UUID.randomUUID()}.mp4")
        // Downscale only — never upscale. Sources at or below the upload
        // profile are re-encoded at their original resolution with a capped
        // bitrate; the caller always keeps a successful result.
        val shouldDownscale = sourceHeight > maximumDisplayHeight
        val edited = if (shouldDownscale) {
            val presentation = Presentation.createForHeight(maximumDisplayHeight)
            val effects = Effects(emptyList(), listOf(presentation))
            EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setEffects(effects)
                .setRemoveAudio(false)
                .build()
        } else {
            EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setRemoveAudio(false)
                .build()
        }
        val sequence = EditedMediaItemSequence(edited)
        val composition = Composition.Builder(sequence).build()

        // Cap the video bitrate for the output height. Without this the
        // encoder defaults to a camera-like bitrate and the "compressed"
        // file comes out the same size as the source (or larger).
        val outputHeight = if (shouldDownscale) {
            maximumDisplayHeight
        } else if (sourceHeight > 0) {
            sourceHeight
        } else {
            maximumDisplayHeight
        }
        val targetVideoBitrate = targetBitrateOverride ?: VideoUploadProfile.SMALLEST.targetVideoBitrateBps
        val defaultEncoderFactory = DefaultEncoderFactory.Builder(context).build()
        val encoderFactory = object : Codec.EncoderFactory {
            override fun createForAudioEncoding(inputFormat: Format): Codec =
                defaultEncoderFactory.createForAudioEncoding(inputFormat)

            override fun createForVideoEncoding(inputFormat: Format): Codec =
                defaultEncoderFactory.createForVideoEncoding(
                    inputFormat.buildUpon().setAverageBitrate(targetVideoBitrate).build(),
                )

            override fun audioNeedsEncoding(): Boolean = defaultEncoderFactory.audioNeedsEncoding()

            override fun videoNeedsEncoding(): Boolean = true
        }

        return suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(androidx.media3.common.MimeTypes.VIDEO_H264)
                .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (cont.isActive) cont.resume(out) else out.delete()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    Timber.w(exportException, "video transcode failed")
                    out.delete()
                    if (cont.isActive) cont.resumeWithException(exportException)
                }
            })
                .build()
            runCatching {
                transformer.start(composition, out.absolutePath)
            }.onFailure {
                out.delete()
                if (cont.isActive) cont.resumeWithException(it)
            }
            cont.invokeOnCancellation { transformer.cancel(); out.delete() }
        }
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull()
    }

    private fun applyOrientation(bmp: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(-90f); matrix.postScale(-1f, 1f) }
            else -> return bmp
        }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        if (rotated != bmp) bmp.recycle()
        return rotated
    }
}
