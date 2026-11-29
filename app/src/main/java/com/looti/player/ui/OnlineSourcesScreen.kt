package com.looti.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.looti.player.data.OnlineSourceDao
import com.looti.player.data.OnlineSourceEntity
import com.looti.player.data.OnlineVideoEntity
import com.looti.player.data.OnlineFeedReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun OnlineSourcesScreen(
    dao: OnlineSourceDao,
    onPlay: (String, String) -> Unit
) {
    val sources by dao.observeSources().collectAsState(initial = emptyList())
    val onlineVideos by dao.observeOnlineVideos().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("منابع رسمی و مجاز یا لینک مستقیم HTTPS اضافه کن.") }

    LaunchedEffect(sources.map { it.id to it.url }) {
        val feeds = sources.filter { it.type == "RSS" || it.type == "JSON_API" }
        suspend fun refreshFeeds() {
            feeds.forEach { source ->
                runCatching {
                    withContext(Dispatchers.IO) {
                        OnlineFeedReader.read(source.url, source.type)
                    }
                }.onSuccess { entries ->
                    dao.upsertOnlineVideos(entries.map {
                        OnlineVideoEntity(url = it.url, title = it.title, sourceId = source.id)
                    })
                    dao.updateLastChecked(source.id, System.currentTimeMillis())
                }.onFailure {
                    message = "به‌روزرسانی ${source.name} ناموفق بود: ${it.message ?: "خطای شبکه"}"
                }
            }
        }
        if (feeds.isNotEmpty()) {
            refreshFeeds()
            while (true) {
                delay(6 * 60 * 60 * 1000L)
                refreshFeeds()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("منابع آنلاین", style = MaterialTheme.typography.titleLarge)
            Button(onClick = { showAdd = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("افزودن منبع")
            }
        }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (sources.isEmpty()) {
            Text("هنوز منبعی ثبت نشده است.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sources, key = { it.id }) { source ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(source.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                when (source.type) {
                                    "DIRECT" -> "لینک مستقیم ویدئو"
                                    "RSS" -> "فید RSS"
                                    else -> "API با پاسخ JSON"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(source.url, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (source.type == "DIRECT") {
                                    TextButton(onClick = { onPlay(source.url, source.name) }) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                                        Text("پخش")
                                    }
                                } else {
                                    TextButton(onClick = {
                                        scope.launch {
                                            message = "در حال بررسی ${source.name} ..."
                                            val result = runCatching {
                                                withContext(Dispatchers.IO) {
                                                    OnlineFeedReader.read(source.url, source.type)
                                                }
                                            }
                                            result.onSuccess { entries ->
                                                dao.upsertOnlineVideos(entries.map {
                                                    OnlineVideoEntity(
                                                        url = it.url,
                                                        title = it.title,
                                                        sourceId = source.id
                                                    )
                                                })
                                                dao.updateLastChecked(source.id, System.currentTimeMillis())
                                                message = "${entries.size} مورد از ${source.name} دریافت شد."
                                            }.onFailure {
                                                message = "خطا در دریافت منبع: ${it.message ?: "نامشخص"}"
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Default.Refresh, contentDescription = null)
                                        Text("به‌روزرسانی")
                                    }
                                }
                                TextButton(onClick = {
                                    scope.launch { dao.deleteSource(source.id) }
                                }) { Text("حذف منبع") }
                            }
                        }
                    }
                }
            }
        }
        if (onlineVideos.isNotEmpty()) {
            Text("ویدئوهای دریافت‌شده", style = MaterialTheme.typography.titleMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(onlineVideos, key = { it.url }) { video ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(
                            Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(video.title, style = MaterialTheme.typography.bodyMedium)
                                Text(video.category, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { onPlay(video.url, video.title) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "پخش")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddOnlineSourceDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, url, type ->
                scope.launch {
                    dao.upsertSource(OnlineSourceEntity(name = name, url = url, type = type))
                    message = "منبع اضافه شد."
                }
                showAdd = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddOnlineSourceDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("DIRECT") }
    var expanded by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && url.startsWith("https://", true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن منبع آنلاین") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("نام منبع") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it.trim() }, label = { Text("آدرس HTTPS") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = when (type) {
                            "RSS" -> "فید RSS"
                            "JSON_API" -> "API با JSON"
                            else -> "لینک مستقیم ویدئو"
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("نوع منبع") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        listOf("DIRECT" to "لینک مستقیم ویدئو", "RSS" to "فید RSS", "JSON_API" to "API با JSON").forEach { (value, label) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                type = value
                                expanded = false
                            })
                        }
                    }
                }
                Text("برای API، پاسخ باید آرایه‌ای از موارد دارای title و url یا شیء دارای items باشد.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name.trim(), url.trim(), type) }, enabled = valid) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
