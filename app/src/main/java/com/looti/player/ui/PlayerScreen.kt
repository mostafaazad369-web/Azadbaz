package com.looti.player.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    uri: Uri,
    title: String,
    startPositionMs: Long = 0L,
    onProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var subtitleUri by remember(uri) { mutableStateOf<Uri?>(null) }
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
            setMediaItem(MediaItem.fromUri(uri), startPositionMs.coerceAtLeast(0L))
            prepare()
            playWhenReady = true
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
                val item = MediaItem.Builder()
                    .setUri(uri)
                    .setSubtitleConfigurations(listOf(subtitle))
                    .build()
                exoPlayer.setMediaItem(item, position.coerceAtLeast(0L))
                exoPlayer.prepare()
                exoPlayer.playWhenReady = wasPlaying
            }
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            delay(5_000)
            val duration = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            onProgress(exoPlayer.currentPosition.coerceAtLeast(0L), duration)
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            val duration = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            onProgress(exoPlayer.currentPosition.coerceAtLeast(0L), duration)
            exoPlayer.release()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF101114))) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Start
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت", tint = Color.White)
            }
            Text(title, color = Color.White, modifier = Modifier.padding(top = 12.dp).weight(1f))
            TextButton(onClick = { subtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain")) }) {
                Text("زیرنویس", color = Color(0xFFFFB36B))
            }
        }
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    player = exoPlayer
                    useController = true
                }
            },
            update = { it.player = exoPlayer },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}
