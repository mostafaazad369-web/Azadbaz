package com.looti.player.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.looti.player.data.PersonalMediaDao
import com.looti.player.data.PersonalMediaEntity
import kotlinx.coroutines.launch

@Composable
fun PersonalLibraryScreen(
    profileId: String,
    profileName: String,
    dao: PersonalMediaDao,
    onPlay: (String, String, Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val media by dao.observeForProfile(profileId).collectAsState(initial = emptyList())
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        scope.launch {
            uris.forEach { uri ->
                val title = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
                    }
                }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "رسانه شخصی"
                dao.insert(
                    PersonalMediaEntity(
                        profileId = profileId,
                        title = title,
                        uri = uri.toString(),
                        mimeType = context.contentResolver.getType(uri)
                    )
                )
            }
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("کتابخانه شخصی $profileName", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "این بخش فقط برای رسانه‌های شخصی همین پروفایل است. فایل‌ها به برنامه کپی نمی‌شوند؛ فقط نشانی دسترسی آن‌ها ذخیره می‌شود.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Button(onClick = { picker.launch(arrayOf("video/*")) }, modifier = Modifier.fillMaxWidth()) {
            androidx.compose.material3.Icon(Icons.Default.Add, contentDescription = null)
            Text(" افزودن ویدئوی شخصی")
        }
        if (media.isEmpty()) {
            Text("هنوز رسانه‌ای برای این پروفایل انتخاب نشده است.", color = MaterialTheme.colorScheme.onBackground)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(media, key = { it.id }) { item ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, color = MaterialTheme.colorScheme.onSurface)
                                Text(item.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onPlay(item.uri, item.title, item.id) }) { Text("پخش") }
                            TextButton(onClick = {
                                scope.launch {
                                    dao.delete(profileId, item.id)
                                    runCatching {
                                        context.contentResolver.releasePersistableUriPermission(
                                            Uri.parse(item.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION
                                        )
                                    }
                                }
                            }) { Text("حذف") }
                        }
                    }
                }
            }
        }
    }
}
