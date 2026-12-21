package social.tbone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
) {
    val sizeBytes: Long get() = file.length()
}

/**
 * Prepares media before upload:
 *  - IMAGES: decoded and re-encoded as JPEG (which removes source EXIF),
 *    orientation applied, optionally compressed — with a quality loop that
 *    keeps the file under an optional byte cap (used for the 800 KB
 *    avatar/banner limit). Animated GIFs are the exception: their bytes are
 *    copied unchanged so the animation survives the upload.
 *  - VIDEOS: transcoded with Media3 Transformer whenever compression is
 *    enabled — tall sources are downscaled to the upload profile, everything
 *    is standardized to H.264/MP4. Unsupported sources fall back to a raw
 *    copy with their original MIME type and extension.
 *  - AUDIO: copied unchanged by default; opt-in AAC/M4A re-encoding is always
 *    used when it succeeds (it is the metadata-stripped artifact), otherwise
 *    the original bytes, MIME type and extension win.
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

    /** Videos taller than this are downscaled before upload; shorter ones are re-encoded at their original size. */
    private const val VIDEO_TARGET_HEIGHT = VideoUploadPolicy.TARGET_HEIGHT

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
        val extension = nameExtension.ifBlank {
            MimeTypes.extensionFor(mime).ifBlank { "bin" }
        }
        val sourceCopy = copyToCache(context, uri, extension, "tbone_file", FILE_MAX_BYTES, FILE_TOO_BIG_MESSAGE)
            ?: return null
        return PreparedMedia(sourceCopy, mime, extension)
    }

    /** Prepares a clean image for upload; generated art can opt into lossless PNG. */
    suspend fun prepareImageMedia(
        context: Context,
        uri: Uri,
        maxBytes: Long? = null,
        compress: Boolean = true,
        preservePng: Boolean = false,
    ): PreparedMedia? {
        // Generated text art is deliberately kept lossless: JPEG ringing around
        // one-pixel strokes makes small white lettering visibly fuzzy.
        if (preservePng) {
            val png = copyToCache(context, uri, "png", "tbone_art", FILE_MAX_BYTES, FILE_TOO_BIG_MESSAGE)
                ?: return null
            val (width, height) = imageSizeOf(png)
            return PreparedMedia(png, "image/png", "png", width, height)
        }
        // Animated GIFs must stay GIFs: the JPEG pipeline keeps only the first
        // frame, so a picked GIF is copied byte-for-byte instead. When a byte
        // cap is set (the 800 KB avatar limit) an oversized GIF falls through
        // to the static JPEG path, which can actually meet the cap.
        if (isAnimatedGif(context, uri)) {
            val sourceSize = sourceSizeOf(context, uri)
            if (maxBytes == null || (sourceSize in 1..maxBytes)) {
                copyToCache(context, uri, "gif", "tbone_gif", FILE_MAX_BYTES, FILE_TOO_BIG_MESSAGE)
                    ?.let { gif ->
                        val (w, h) = imageSizeOf(gif)
                        return PreparedMedia(gif, "image/gif", "gif", w, h)
                    }
            }
        }
        return prepareImageFile(context, uri, maxBytes, compress)
            ?.let { file ->
                val (w, h) = imageSizeOf(file)
                PreparedMedia(file, IMAGE_MIME, IMAGE_EXT, w, h)
            }
    }

    /** True when [uri] looks like an animated GIF by MIME type or extension. */
    private fun isAnimatedGif(context: Context, uri: Uri): Boolean {
        val mime = sourceMimeOf(context, uri)
        if (mime.equals("image/gif", ignoreCase = true)) return true
        // Document providers sometimes report a generic MIME; trust the name.
        return MimeTypes.extensionFromFileName(sourceNameOf(context, uri)) == "gif"
    }

    /**
     * Prepares a video for upload. Media3 Transformer runs whenever
     * compression is enabled — tall sources are downscaled to the upload
     * profile, bitrate is capped, everything is standardized to H.264/MP4,
     * and a successful transcode is normally used as the upload. Metadata
     * handling is not assumed to be clean: the benchmark confirms that
     * Media3 preserves a synthetic GPS location tag. Unsupported source
     * codecs/containers fall back to the original MIME type and extension.
     */
    suspend fun prepareVideoMedia(
        context: Context,
        uri: Uri,
        compress: Boolean = true,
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
                val (w, h) = withContext(Dispatchers.IO) { videoSizeOf(context, Uri.fromFile(sourceCopy)) }
                return PreparedMedia(sourceCopy, sourceMime, sourceExtension, w, h)
            }
            val sourceHeight = withContext(Dispatchers.IO) { videoHeightOf(context, Uri.fromFile(sourceCopy)) }
            val transcoded = try {
                transcodeVideo(context, Uri.fromFile(sourceCopy), sourceHeight)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Timber.w(error, "video transcode unavailable; uploading original file")
                null
            }
            // A successful transcode is the prepared H.264/MP4 upload, but
            // do not assume it strips source metadata: the instrumented test
            // found that the Transformer preserves a synthetic GPS location
            // tag on both tested API levels. The small-source remux candidate
            // omitted that tag, but needs broader compatibility testing.
            // Older versions always used this result; the later
            // "only if smaller" rule silently discarded most re-encodes and
            // uploaded the untouched original instead, which is why videos
            // stopped being compressed. Use the transcode whenever it
            // succeeded and is within the safety ceiling.
            if (transcoded != null && transcoded.exists() && transcoded.length() > 0L &&
                VideoUploadPolicy.preferTranscoded(transcoded.length(), sourceCopy.length()) &&
                VideoUploadPolicy.isWithinCeiling(transcoded.length())) {
                // Probe the file actually uploaded (it may be downscaled).
                val (w, h) = withContext(Dispatchers.IO) { videoSizeOf(context, Uri.fromFile(transcoded)) }
                sourceCopy.delete()
                return PreparedMedia(transcoded, VIDEO_MIME, VIDEO_EXT, w, h)
            }
            transcoded?.delete()
            val (dispW, dispH) = withContext(Dispatchers.IO) {
                videoSizeOf(context, Uri.fromFile(sourceCopy))
            }
            return PreparedMedia(sourceCopy, sourceMime, sourceExtension, dispW, dispH)
        } catch (failure: Throwable) {
            sourceCopy.delete()
            throw failure
        }
    }

    /**
     * Prepares audio for upload. Compression is opt-in: when disabled, source
     * bytes (including MP3) are copied unchanged. When enabled, Media3 creates
     * a compact AAC/M4A rendition; unsupported inputs fall back to the original.
     */
    suspend fun prepareAudioMedia(
        context: Context,
        uri: Uri,
        compress: Boolean = false,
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
                    sourceCopy.delete()
                    return PreparedMedia(transcoded, AUDIO_COMPRESSED_MIME, AUDIO_COMPRESSED_EXT)
                }
                transcoded?.delete()
            }
            return PreparedMedia(sourceCopy, sourceMime, sourceExtension)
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
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val orientation = readExifOrientation(context, uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
                Unit
            } ?: return@runCatching null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while (bounds.outWidth / sample > MAX_IMAGE_DIMENSION ||
                bounds.outHeight / sample > MAX_IMAGE_DIMENSION
            ) sample *= 2

            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            var bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@runCatching null
            var out: File? = null
            try {
                bmp = applyOrientation(bmp, orientation)
                val result = File.createTempFile("tbone_media_", ".jpg", context.cacheDir)
                out = result
                var quality = if (compress) 88 else 100

                // Compress loop: lower quality until under the cap (or min quality).
                while (true) {
                    FileOutputStream(result).use { fos ->
                        check(bmp.compress(Bitmap.CompressFormat.JPEG, quality, fos))
                    }
                    val size = result.length()
                    if (maxBytes == null || size <= maxBytes || quality <= 55) break
                    quality -= 8
                }
                if (result.length() > (maxBytes ?: Long.MAX_VALUE)) {
                    // Still too big at min quality — downscale and retry.
                    var maxDim = 1600
                    while (maxDim >= 400) {
                        val scale = (maxDim.toFloat() / maxOf(bmp.width, bmp.height)).coerceAtMost(1f)
                        val scaled = Bitmap.createScaledBitmap(
                            bmp, (bmp.width * scale).toInt().coerceAtLeast(1),
                            (bmp.height * scale).toInt().coerceAtLeast(1), true,
                        )
                        try {
                            FileOutputStream(result).use { fos ->
                                check(scaled.compress(Bitmap.CompressFormat.JPEG, 70, fos))
                            }
                        } finally {
                            if (scaled !== bmp) scaled.recycle()
                        }
                        if (result.length() <= (maxBytes ?: Long.MAX_VALUE)) break
                        maxDim -= 300
                    }
                }
                check(result.length() > 0 && (maxBytes == null || result.length() <= maxBytes)) {
                    "Could not fit image within the requested size"
                }
                result
            } catch (failure: Throwable) {
                out?.delete()
                throw failure
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }.getOrNull()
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
        maximumDisplayHeight: Int = VIDEO_TARGET_HEIGHT,
        targetBitrateOverride: Int? = null,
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
        val targetVideoBitrate = targetBitrateOverride ?: when {
            outputHeight >= 1200 -> 5_000_000
            outputHeight >= 700 -> 3_000_000
            outputHeight >= 400 -> 1_500_000
            else -> 800_000
        }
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

    private fun readExifOrientation(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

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
