package com.looti.player.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.looti.player.data.LootiDatabase
import com.looti.player.data.VideoEntity
import kotlinx.coroutines.launch

@Composable
fun LootiApp() {
    val context = LocalContext.current
    val dao = remember(context) { LootiDatabase.getInstance(context).videoDao() }
    val videos by dao.observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<VideoEntity?>(null) }
    var tab by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf("recent") }

    val visibleVideos = remember(videos, searchQuery, sortMode) {
        val filtered = videos.filter { it.title.contains(searchQuery.trim(), ignoreCase = true) }
        when (sortMode) {
            "progress" -> filtered.sortedByDescending {
                if (it.durationMs > 0L) it.lastPositionMs.toFloat() / it.durationMs else 0f
            }
            "name" -> filtered.sortedBy { it.title.lowercase() }
            "oldest" -> filtered.sortedBy { it.addedAt }
            else -> filtered.sortedByDescending { it.addedAt }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        scope.launch {
            dao.upsertAll(uris.map { uri ->
                VideoEntity(
                    uri = uri.toString(),
                    title = uri.lastPathSegment?.substringAfterLast('/') ?: "ویدئوی جدید"
                )
            })
        }
    }

    selected?.let { video ->
        PlayerScreen(
            uri = Uri.parse(video.uri),
            title = video.title,
            startPositionMs = video.lastPositionMs,
            onProgress = { position, duration ->
                scope.launch { dao.updateProgress(video.uri, position, duration) }
            },
            onBack = { selected = null }
        )
        return
    }

    Scaffold(
        containerColor = Color(0xFF101114),
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(
                    onClick = { picker.launch(arrayOf("video/*")) },
                    containerColor = Color(0xFFFF6B35),
                    contentColor = Color.White
                ) { Icon(Icons.Default.Add, contentDescription = "افزودن ویدئو") }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF1A1C20)) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Folder, null) }, label = { Text("کتابخانه") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Settings, null) }, label = { Text("تنظیمات") }
                )
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(24.dp))
            Text("LOOTI", color = Color(0xFFFF6B35), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                if (tab == 0) "کتابخانه ویدئو" else "تنظیمات",
                color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (tab == 0) "ویدئوهای خودت را از حافظه انتخاب کن." else "نسخه اولیه پلیر",
                color = Color.LightGray
            )
            Spacer(Modifier.height(20.dp))
            if (tab == 0) {
                if (videos.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("جست‌وجوی ویدئو") },
                        placeholder = { Text("نام فایل را وارد کن") },
                        leadingIcon = { Text("⌕", fontSize = 22.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFFF6B35),
                            unfocusedBorderColor = Color.DarkGray,
                            focusedLabelColor = Color(0xFFFF6B35),
                            unfocusedLabelColor = Color.LightGray
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Box {
                        OutlinedButton(onClick = { sortMenuExpanded = true }) {
                            Text(
                                when (sortMode) {
                                    "progress" -> "بیشترین پیشرفت"
                                    "name" -> "نام فایل"
                                    "oldest" -> "قدیمی‌ترین"
                                    else -> "جدیدترین"
                                },
                                color = Color.White
                            )
                        }
                        DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                            listOf("recent" to "جدیدترین", "oldest" to "قدیمی‌ترین", "name" to "نام فایل", "progress" to "بیشترین پیشرفت").forEach { (mode, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                    sortMode = mode
                                    sortMenuExpanded = false
                                })
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (videos.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().weight(1f)
                            .background(Color(0xFF1A1C20), RoundedCornerShape(20.dp))
                            .clickable { picker.launch(arrayOf("video/*")) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Folder, null, tint = Color(0xFFFF6B35), modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(12.dp))
                            Text("هنوز ویدئویی اضافه نشده", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("برای انتخاب ویدئو لمس کن", color = Color.LightGray, fontSize = 13.sp)
                        }
                    }
                } else {
                    if (visibleVideos.isEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("نتیجه‌ای برای جست‌وجوی شما پیدا نشد.", color = Color.LightGray)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(visibleVideos, key = { it.uri }) { video ->
                                Column(
                                    Modifier.fillMaxWidth().background(Color(0xFF1A1C20), RoundedCornerShape(16.dp))
                                        .clickable { selected = video }.padding(16.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Folder, null, tint = Color(0xFFFF6B35))
                                        Spacer(Modifier.width(12.dp))
                                        Text(video.title, color = Color.White, modifier = Modifier.weight(1f), maxLines = 2)
                                    }
                                    if (video.durationMs > 0L) {
                                        Spacer(Modifier.height(10.dp))
                                        val progress = (video.lastPositionMs.toFloat() / video.durationMs).coerceIn(0f, 1f)
                                        LinearProgressIndicator(
                                            progress = { progress }, modifier = Modifier.fillMaxWidth(),
                                            color = Color(0xFFFF6B35), trackColor = Color(0xFF383A40)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(formatTime(video.lastPositionMs) + " / " + formatTime(video.durationMs),
                                            color = Color.LightGray, fontSize = 11.sp)
                                    } else {
                                        Spacer(Modifier.height(4.dp))
                                        Text("برای ادامه پخش لمس کن", color = Color.LightGray, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                SettingsScreen()
            }
        }
    }
}


private fun formatTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}
