package social.tbone.ui.media

import social.tbone.ui.theme.appBorder
import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import social.tbone.media.playback.rememberPlaybackController
import social.tbone.media.playback.setVideoQuality
import social.tbone.media.playback.setVideoTrackEnabled
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.InputStream
import social.tbone.di.ImageClientProvider
import social.tbone.settings.VideoQuality
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import dev.meadowmark.theme.Meadowmark

/**
 * The in-app video player. It deliberately mirrors ImageViewer: a dark,
 * edge-to-edge themed surface, a close control, and a download control. The
 * player is released with the dialog and repeat mode is always OFF.
 */
@Composable
fun VideoViewer(
    url: String,
    quality: VideoQuality,
    backgroundPlayback: Boolean,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var confirmText by remember { mutableStateOf<String?>(null) }
    val localPlayerState = rememberVideoPlayer(
        url = url,
        quality = quality,
        playWhenReady = true,
        enabled = !backgroundPlayback,
    )
    val backgroundController = rememberPlaybackController(enabled = backgroundPlayback)
    val player: Player? = if (backgroundPlayback) backgroundController else localPlayerState.player
    val initialError = if (backgroundPlayback) null else localPlayerState.errorMessage
    var playerError by remember(url, player, initialError) {
        mutableStateOf(initialError)
    }

    LaunchedEffect(backgroundPlayback, backgroundController, url, quality) {
        val controller = backgroundController ?: return@LaunchedEffect
        val currentUrl = controller.currentMediaItem?.localConfiguration?.uri?.toString()
        controller.setVideoTrackEnabled(true)
        controller.setVideoQuality(quality)
        if (currentUrl != url) {
            controller.setMediaItem(MediaItem.fromUri(url))
            controller.prepare()
            controller.play()
        } else if (!controller.isPlaying) {
            controller.play()
        }
    }

    DisposableEffect(player, backgroundPlayback) {
        onDispose {
            if (backgroundPlayback && player != null) {
                // Leaving the full-screen viewer intentionally keeps only its
                // audio renderer alive in the MediaSessionService.
                player.setVideoTrackEnabled(false)
            }
        }
    }

    LaunchedEffect(confirmText) {
        if (confirmText != null) {
            kotlinx.coroutines.delay(1_800)
            confirmText = null
        }
    }

    // Keep only the attached video view awake, and only during active playback.
    var isPlaying by remember(player) { mutableStateOf(player?.isPlaying == true) }

    DisposableEffect(lifecycleOwner, player, backgroundPlayback) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (backgroundPlayback) player?.setVideoTrackEnabled(false) else player?.pause()
                }
                Lifecycle.Event.ON_START -> if (backgroundPlayback) player?.setVideoTrackEnabled(true)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(player) {
        val listener = if (player == null) null else object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlayerError(error: PlaybackException) {
                playerError = "couldn't play this video; check the link or try another format"
            }
        }
        listener?.let { player?.addListener(it) }
        isPlaying = player?.isPlaying == true
        onDispose { if (listener != null) player?.removeListener(listener) }
    }

    val saveToDevice: () -> Unit = {
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val request = Request.Builder().url(url).build()
                    ImageClientProvider.client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use false
                        val body = response.body ?: return@use false
                        body.byteStream().use { input -> writeVideoToGallery(context, input, url) }
                    }
                }.getOrDefault(false)
            }
            confirmText = if (saved) "saved to videos" else "download failed"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) saveToDevice() else confirmText = "storage permission needed"
    }
    val download = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            saveToDevice()
        } else {
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        if (player != null) {
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        this.player = player
                        useController = true
                        controllerShowTimeoutMs = 3_000
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        keepScreenOn = player.isPlaying
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                update = { it.player = player; it.keepScreenOn = isPlaying },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (player == null || playerError != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = playerError ?: "loading video…",
                    style = BonyType.body.copy(color = Color.White),
                    modifier = Modifier
                        .appBorder(1.dp, if (Meadowmark.active) Meadowmark.colors.ruleStrong else BonyColors.RuleStrong)
                        .background(if (Meadowmark.active) Meadowmark.colors.surface.copy(alpha = 0.94f) else BonyColors.Surface.copy(alpha = 0.92f))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            VideoViewerButton("✕", "Close", onClose)
            Spacer(Modifier.width(10.dp))
            VideoViewerButton("↓", "Download", download)
        }

        confirmText?.let { text ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .appBorder(1.dp, if (Meadowmark.active) Meadowmark.colors.rule else BonyColors.AccentDim)
                    .background(if (Meadowmark.active) Meadowmark.colors.surface.copy(alpha = 0.96f) else BonyColors.Surface)
                    .clickable { confirmText = null }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(text, style = BonyType.body.copy(color = BonyColors.Text))
            }
        }
    }
}

/** Opens the same full-screen player as a composable dialog. */
@Composable
fun VideoViewerDialog(
    url: String,
    quality: VideoQuality,
    onClose: () -> Unit,
) {
    val backgroundPlayback = LocalMediaBackgroundPlayback.current
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        VideoViewer(
            url = url,
            quality = quality,
            backgroundPlayback = backgroundPlayback,
            onClose = onClose,
        )
    }
}

/** A nullable player plus a user-facing message if initialization failed. */
data class VideoPlayerState(
    val player: ExoPlayer?,
    val errorMessage: String? = null,
)

/**
 * Build a player through the Tor-aware OkHttp client. All player construction
 * and media-item setup is guarded so malformed URLs/codecs become a visible
 * player error instead of a crash in the Compose tree.
 */
@Composable
fun rememberVideoPlayer(
    url: String,
    quality: VideoQuality,
    playWhenReady: Boolean,
    enabled: Boolean = true,
): VideoPlayerState {
    val context = LocalContext.current
    // Resource creation belongs to a committed effect, never in remember's
    // composition calculation (which can be abandoned before disposal).
    var state by remember(url, quality, enabled) { mutableStateOf(VideoPlayerState(null)) }
    DisposableEffect(url, quality, enabled) {
        var created: ExoPlayer? = null
        var leaseHeld = false
        if (enabled) {
            try {
                val dataSourceFactory = social.tbone.cache.MediaCacheManager.acquireFactory()
                leaseHeld = true
                val instance = ExoPlayer.Builder(context)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .build()
                created = instance
                instance.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    /* handleAudioFocus = */ true,
                )
                instance.repeatMode = Player.REPEAT_MODE_OFF
                if (quality == VideoQuality.LOW) {
                    instance.trackSelectionParameters = instance.trackSelectionParameters
                        .buildUpon().setMaxVideoSize(640, 360).build()
                }
                instance.setMediaItem(MediaItem.fromUri(url))
                instance.prepare()
                state = VideoPlayerState(instance)
            } catch (error: Exception) {
                runCatching { created?.release() }
                created = null
                if (leaseHeld) {
                    social.tbone.cache.MediaCacheManager.releaseLease()
                    leaseHeld = false
                }
                state = VideoPlayerState(null, "couldn't open this video; check the link or try another format")
            }
        } else {
            state = VideoPlayerState(null)
        }
        onDispose {
            created?.release()
            if (leaseHeld) social.tbone.cache.MediaCacheManager.releaseLease()
        }
    }
    val player = state.player
    LaunchedEffect(player, playWhenReady) {
        player?.let {
            it.repeatMode = Player.REPEAT_MODE_OFF
            it.playWhenReady = playWhenReady
        }
    }
    return state
}

@Composable
private fun VideoViewerButton(label: String, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .appBorder(1.dp, if (Meadowmark.active) Meadowmark.colors.ruleStrong else BonyColors.RuleStrong)
            .background(if (Meadowmark.active) Meadowmark.colors.surface.copy(alpha = 0.92f) else BonyColors.Surface.copy(alpha = 0.9f))
            .semantics { contentDescription = description }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, style = BonyType.body.copy(color = BonyColors.Text))
    }
}

private fun writeVideoToGallery(
    context: android.content.Context,
    input: InputStream,
    sourceUrl: String,
): Boolean {
    val resolver = context.contentResolver
    val (name, mime) = videoFileNameFor(sourceUrl)
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, name)
        put(MediaStore.Video.Media.MIME_TYPE, mime)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/T-bone")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    val ok = runCatching {
        resolver.openOutputStream(uri)?.use { output ->
            input.copyTo(output, bufferSize = 16 * 1024)
            true
        } ?: false
    }.getOrDefault(false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
        runCatching { resolver.update(uri, ready, null, null) }
    }
    if (!ok) resolver.delete(uri, null, null)
    return ok
}

private fun videoFileNameFor(sourceUrl: String): Pair<String, String> {
    val raw = sourceUrl.substringAfterLast('/').substringBefore('?').substringBefore('#')
    val extension = raw.substringAfterLast('.', "").lowercase()
        .takeIf { it.length in 2..5 } ?: "mp4"
    val mime = when (extension) {
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "m4v" -> "video/x-m4v"
        "mkv" -> "video/x-matroska"
        else -> "video/mp4"
    }
    val base = raw.removeSuffix(".$extension")
        .filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        .take(40)
        .ifBlank { "video" }
    return "$base-${System.currentTimeMillis()}.$extension" to mime
}
