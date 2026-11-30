package com.looti.player.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.looti.player.data.OnlineSourceDao
import com.looti.player.data.OnlineSourceEntity
import com.looti.player.data.OnlineVideoEntity
import com.looti.player.data.OnlineFeedReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OnlineSourcesScreen(dao: OnlineSourceDao, canManage: Boolean = false, onPlay: (String, String) -> Unit) {
    val sources by dao.observeSources().collectAsState(initial = emptyList())
    val onlineVideos by dao.observeOnlineVideos().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<OnlineSourceEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("همه") }
    var message by remember { mutableStateOf("منابع رسمی و مجاز را انتخاب کن.") }
    val categories = listOf("همه", "فیلم و سریال ایرانی", "فیلم و سریال خارجی", "مستند و مستقل", "برنامه و آرشیو تلویزیون", "بزرگسال", "سایر")

    LaunchedEffect(sources.map { it.id to it.url }) {
        val feeds = sources.filter { it.enabled && (it.type == "RSS" || it.type == "JSON_API") }
        if (feeds.isNotEmpty()) while (true) {
            feeds.forEach { source ->
                runCatching { withContext(Dispatchers.IO) { OnlineFeedReader.read(source.url, source.type) } }
                    .onSuccess { entries ->
                        dao.upsertOnlineVideos(entries.map { OnlineVideoEntity(url = it.url, title = it.title, sourceId = source.id) })
                        dao.updateLastChecked(source.id, System.currentTimeMillis())
                    }.onFailure { message = "به‌روزرسانی ${source.name} ناموفق بود." }
            }
            kotlinx.coroutines.delay(6 * 60 * 60 * 1000L)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("منابع فیلم و سریال", style = MaterialTheme.typography.titleLarge)
            if (canManage) Button(onClick = { editing = null; adding = true }) { Icon(Icons.Default.Add, null); Text("افزودن") }
        }
        Text("منابع پیش‌فرض همراه برنامه هستند. پخش مستقیم فقط برای منابع دارای روش رسمی پشتیبانی می‌شود.", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { category -> FilterChip(selected = selectedCategory == category, onClick = { selectedCategory = category }, label = { Text(category) }) }
        }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val visible = sources.filter { selectedCategory == "همه" || it.category == selectedCategory }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f, fill = false)) {
            items(visible, key = { it.id }) { source ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) { Text(source.name, style = MaterialTheme.typography.titleMedium); Text(source.category, style = MaterialTheme.typography.bodySmall) }
                            if (!source.enabled) AssistChip(onClick = {}, label = { Text("غیرفعال") })
                            if (source.isBuiltIn) AssistChip(onClick = {}, label = { Text("پیش‌فرض") })
                        }
                        Text(source.url, style = MaterialTheme.typography.bodySmall)
                        Text("روش: " + when (source.playbackMode) {
                            "OFFICIAL_EMBED" -> "پخش رسمی داخل برنامه"
                            "DIRECT" -> "لینک مستقیم"
                            "RSS" -> "فید RSS"
                            "JSON_API" -> "API رسمی JSON"
                            else -> "بازکردن وب‌سایت"
                        }, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (source.enabled) TextButton(onClick = { onPlay(source.url, source.name) }) { Icon(Icons.Default.PlayArrow, null); Text("بازکردن") }
                            if (canManage) {
                                TextButton(onClick = { editing = source }) { Text("ویرایش") }
                                TextButton(onClick = { scope.launch { dao.upsertSource(source.copy(enabled = !source.enabled)) } }) { Text(if (source.enabled) "غیرفعال‌کردن" else "فعال‌کردن") }
                                TextButton(onClick = { scope.launch { dao.deleteSource(source.id) } }) { Text("حذف") }
                            }
                        }
                    }
                }
            }
        }
        if (onlineVideos.isNotEmpty()) {
            Text("موارد دریافتی از فیدهای فعال", style = MaterialTheme.typography.titleMedium)
            onlineVideos.forEach { video ->
                ListItem(headlineContent = { Text(video.title) }, supportingContent = { Text(video.category) },
                    trailingContent = { IconButton(onClick = { onPlay(video.url, video.title) }) { Icon(Icons.Default.PlayArrow, "بازکردن") } })
            }
        }
    }
    if (adding || editing != null) SourceEditorDialog(editing, { adding = false; editing = null }, { source ->
        scope.launch { dao.upsertSource(source); message = "منبع ذخیره شد." }
        adding = false; editing = null
    })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceEditorDialog(initial: OnlineSourceEntity?, onDismiss: () -> Unit, onSave: (OnlineSourceEntity) -> Unit) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var url by remember(initial?.id) { mutableStateOf(initial?.url ?: "") }
    var category by remember(initial?.id) { mutableStateOf(initial?.category ?: "فیلم و سریال ایرانی") }
    var mode by remember(initial?.id) { mutableStateOf(initial?.playbackMode ?: "WEBSITE") }
    var categoryExpanded by remember { mutableStateOf(false) }
    var modeExpanded by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && url.startsWith("https://", true)
    val categoryOptions = listOf("فیلم و سریال ایرانی", "فیلم و سریال خارجی", "مستند و مستقل", "برنامه و آرشیو تلویزیون", "بزرگسال", "سایر")
    val modeOptions = listOf("WEBSITE" to "وب‌سایت", "OFFICIAL_EMBED" to "Embed رسمی", "RSS" to "RSS رسمی", "JSON_API" to "API رسمی JSON", "DIRECT" to "لینک مستقیم مجاز")
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (initial == null) "افزودن منبع" else "ویرایش منبع") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("نام منبع") }, singleLine = true)
            OutlinedTextField(url, { url = it.trim() }, label = { Text("آدرس HTTPS") }, singleLine = true)
            ExposedDropdownMenuBox(categoryExpanded, { categoryExpanded = it }) {
                OutlinedTextField(category, {}, readOnly = true, label = { Text("دسته‌بندی") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryExpanded) }, modifier = Modifier.menuAnchor())
                ExposedDropdownMenu(categoryExpanded, { categoryExpanded = false }) { categoryOptions.forEach { item -> DropdownMenuItem(text = { Text(item) }, onClick = { category = item; categoryExpanded = false }) } }
            }
            ExposedDropdownMenuBox(modeExpanded, { modeExpanded = it }) {
                OutlinedTextField(modeOptions.first { it.first == mode }.second, {}, readOnly = true, label = { Text("روش پخش") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(modeExpanded) }, modifier = Modifier.menuAnchor())
                ExposedDropdownMenu(modeExpanded, { modeExpanded = false }) { modeOptions.forEach { item -> DropdownMenuItem(text = { Text(item.second) }, onClick = { mode = item.first; modeExpanded = false }) } }
            }
            Text("Embed، RSS و API فقط وقتی انتخاب شوند که ارائه‌دهنده رسماً آن روش را پشتیبانی کند.", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = {
        TextButton(enabled = valid, onClick = {
            val type = when (mode) { "RSS" -> "RSS"; "JSON_API" -> "JSON_API"; "DIRECT" -> "DIRECT"; else -> "WEBSITE" }
            onSave(OnlineSourceEntity(id = initial?.id ?: 0, name = name.trim(), url = url.trim(), type = type,
                enabled = initial?.enabled ?: true, addedAt = initial?.addedAt ?: System.currentTimeMillis(),
                lastCheckedAt = initial?.lastCheckedAt ?: 0L, category = category, playbackMode = mode, isBuiltIn = initial?.isBuiltIn ?: false))
        }) { Text("ذخیره") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } })
}
