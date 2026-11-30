package com.looti.player.ui

import android.net.Uri
import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import android.util.Log
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    uri: Uri,
    title: String,
    mimeType: String? = null,
    startPositionMs: Long = 0L,
    onProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var subtitleUri by remember(uri) { mutableStateOf<Uri?>(null) }
    var subtitleEnabled by remember(uri) { mutableStateOf(true) }
    var speedMenuExpanded by remember(uri) { mutableStateOf(false) }
    var playbackSpeed by remember(uri) { mutableFloatStateOf(1f) }
    var screenLocked by remember(uri) { mutableStateOf(false) }
    var isFullscreen by remember(uri) { mutableStateOf(false) }
    var fullscreenControlsVisible by remember(uri) { mutableStateOf(true) }
    var playbackError by remember(uri) { mutableStateOf<String?>(null) }

    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { picked ->
        if (picked != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    picked, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            subtitleUri = picked
        }
    }

    val exoPlayer = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(createMediaItem(uri, mimeType), startPositionMs.coerceAtLeast(0L))
            prepare()
            playWhenReady = true
        }
    }

    LaunchedEffect(isFullscreen, activity) {
        fullscreenControlsVisible = true
        activity?.requestedOrientation =
            if (isFullscreen) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        val controller = activity?.let {
            WindowCompat.getInsetsController(it.window, it.window.decorView)
        }
        if (isFullscreen && controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(isFullscreen, fullscreenControlsVisible) {
        if (isFullscreen && fullscreenControlsVisible) {
            delay(2_500)
            fullscreenControlsVisible = false
        }
    }

    LaunchedEffect(exoPlayer, subtitleUri) {
        val selectedSubtitle = subtitleUri
        if (selectedSubtitle != null) {
            val position = exoPlayer.currentPosition
            val wasPlaying = exoPlayer.playWhenReady
            val extension = selectedSubtitle.lastPathSegment
                ?.substringAfterLast('.', "")
                ?.lowercase()
            val mimeType = when (extension) {
                "srt" -> MimeTypes.APPLICATION_SUBRIP
                "vtt", "webvtt" -> MimeTypes.TEXT_VTT
                else -> null
            }
            if (mimeType != null) {
                val subtitle = MediaItem.SubtitleConfiguration.Builder(selectedSubtitle)
                    .setMimeType(mimeType)
                    .setLanguage("fa")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                val item = createMediaItem(uri, mimeType).buildUpon()
                    .setSubtitleConfigurations(listOf(subtitle))
                    .build()
                exoPlayer.setMediaItem(item, position.coerceAtLeast(0L))
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitleEnabled).build()
                exoPlayer.prepare()
                exoPlayer.playWhenReady = wasPlaying
            }
        }
    }

    LaunchedEffect(exoPlayer, subtitleEnabled) {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitleEnabled).build()
    }

    LaunchedEffect(exoPlayer, playbackSpeed) {
        exoPlayer.setPlaybackParameters(PlaybackParameters(playbackSpeed, 1f))
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            delay(5_000)
            val duration = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            onProgress(exoPlayer.currentPosition.coerceAtLeast(0L), duration)
        }
    }

    DisposableEffect(exoPlayer) {
        val playbackListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val code = error.errorCodeName
                playbackError = "پخش ناموفق بود ($code). لینک باید فایل ویدئویی یا جریان مستقیم HLS/DASH باشد."
                Log.e(
                    "LootiPlayer",
                    "Playback error: scheme=${uri.scheme}, host=${uri.host}, code=$code, cause=${error.cause?.javaClass?.simpleName}"
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) playbackError = null
            }
        }
        exoPlayer.addListener(playbackListener)
        onDispose {
            exoPlayer.removeListener(playbackListener)
            val duration = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            onProgress(exoPlayer.currentPosition.coerceAtLeast(0L), duration)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.let {
                WindowCompat.getInsetsController(it.window, it.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
            exoPlayer.release()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF09060F))) {
        if (!isFullscreen && !screenLocked) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Start
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت", tint = Color.White)
                }
                Text(title, color = Color.White, modifier = Modifier.padding(top = 12.dp).weight(1f))
                TextButton(onClick = { subtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain")) }) {
                    Text("افزودن زیرنویس", color = Color(0xFFD9A5FF))
                }
            }
        }
        if (!isFullscreen && !screenLocked) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box {
                    OutlinedButton(onClick = { speedMenuExpanded = true }) {
                        Icon(Icons.Default.Speed, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("سرعت ${playbackSpeed}x")
                    }
                    DropdownMenu(
                        expanded = speedMenuExpanded,
                        onDismissRequest = { speedMenuExpanded = false }
                    ) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}x") },
                                onClick = {
                                    playbackSpeed = speed
                                    speedMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedButton(onClick = {
                    TrackSelectionDialogBuilder(context, "انتخاب ترک صوتی", exoPlayer, C.TRACK_TYPE_AUDIO)
                        .build().show()
                }) {
                    Text("ترک صوتی")
                }
                OutlinedButton(onClick = {
                    TrackSelectionDialogBuilder(context, "انتخاب زیرنویس", exoPlayer, C.TRACK_TYPE_TEXT)
                        .build().show()
                }) {
                    Text("ترک زیرنویس")
                }
                OutlinedButton(onClick = { subtitleEnabled = !subtitleEnabled }) {
                    Icon(
                        if (subtitleEnabled) Icons.Default.Subtitles else Icons.Default.SubtitlesOff,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (subtitleEnabled) "زیرنویس روشن" else "زیرنویس خاموش")
                }
            }
        }

        Box(
            modifier = if (isFullscreen) Modifier.fillMaxSize()
            else Modifier.fillMaxWidth().weight(1f)
        ) {
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        player = exoPlayer
                        useController = !screenLocked
                        controllerShowTimeoutMs = 2_500
                        controllerAutoShow = true
                        controllerHideOnTouch = true
                        setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility: Int ->
                            fullscreenControlsVisible = visibility == android.view.View.VISIBLE
                        })
                    }
                },
                update = {
                    it.player = exoPlayer
                    it.useController = !screenLocked
                    it.controllerShowTimeoutMs = 2_500
                    if (isFullscreen && fullscreenControlsVisible) it.showController()
                    else if (isFullscreen) it.hideController()
                },
                modifier = Modifier.fillMaxSize()
            )

            if (!isFullscreen || fullscreenControlsVisible) Row(
                modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = { isFullscreen = !isFullscreen }) {
                    Icon(
                        if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = if (isFullscreen) "خروج از تمام‌صفحه" else "تمام‌صفحه",
                        tint = Color.White
                    )
                }
                IconButton(onClick = { screenLocked = !screenLocked }) {
                    Icon(
                        if (screenLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = if (screenLocked) "بازکردن قفل کنترل‌ها" else "قفل کنترل‌ها",
                        tint = Color.White
                    )
                }
            }

            playbackError?.let { errorText ->
                Surface(
                    modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                    color = Color(0xEE202D46),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(errorText, color = Color.White, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                playbackError = null
                                exoPlayer.seekTo(0L)
                                exoPlayer.prepare()
                                exoPlayer.playWhenReady = true
                            }) { Text("تلاش دوباره") }
                            TextButton(onClick = onBack) { Text("بازگشت") }
                        }
                    }
                }
            }
            if (screenLocked) {
                Surface(
                    modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(12.dp),
                    color = Color(0xE6202D46),
                    shape = MaterialTheme.shapes.large
                ) {
                    TextButton(onClick = { screenLocked = false }) {
                        Icon(Icons.Default.LockOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("بازکردن قفل")
                    }
                }
            }
        }
    }
}


private fun createMediaItem(uri: Uri, declaredMimeType: String? = null): MediaItem {
    val path = uri.encodedPath.orEmpty().lowercase()
    val extensionMimeType = when {
        path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
        path.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
        path.endsWith(".mp4") || path.endsWith(".m4v") || path.endsWith(".mov") -> MimeTypes.VIDEO_MP4
        else -> null
    }
    val normalizedMimeType = declaredMimeType?.substringBefore(';')?.trim()?.lowercase()
    val resolvedMimeType = when {
        normalizedMimeType in setOf("application/vnd.apple.mpegurl", "application/x-mpegurl", "application/mpegurl") ->
            MimeTypes.APPLICATION_M3U8
        normalizedMimeType == "application/dash+xml" -> MimeTypes.APPLICATION_MPD
        normalizedMimeType?.startsWith("video/") == true -> normalizedMimeType
        else -> extensionMimeType
    }
    return MediaItem.Builder()
        .setUri(uri)
        .apply { resolvedMimeType?.let(::setMimeType) }
        .build()
}
