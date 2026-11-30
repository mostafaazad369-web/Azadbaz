package com.looti.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.looti.player.data.TaktubeRepository
import com.looti.player.data.TaktubeVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TaktubeCatalogScreen(
    onBack: () -> Unit,
    onOpenVideo: (String, String) -> Unit
) {
    var page by remember { mutableStateOf(1) }
    var videos by remember { mutableStateOf<List<TaktubeVideo>>(emptyList()) }
    var hasNextPage by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun loadPage(targetPage: Int) {
        if (loading) return
        scope.launch {
            loading = true
            error = null
            runCatching {
                withContext(Dispatchers.IO) { TaktubeRepository.fetchPage(targetPage) }
            }.onSuccess { result ->
                page = result.page
                videos = result.videos
                hasNextPage = result.hasNextPage
            }.onFailure { failure ->
                error = failure.message ?: "دریافت فهرست Taktube ناموفق بود."
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadPage(1) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت")
            }
            Text("کاتالوگ Taktube", style = MaterialTheme.typography.titleLarge)
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            singleLine = true,
            label = { Text("جست‌وجو در همین صفحه") }
        )

        if (loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
            }
        }

        error?.let { problem ->
            Text(
                problem,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            TextButton(onClick = { loadPage(page) }, enabled = !loading) {
                Text("تلاش دوباره")
            }
        }

        Text(
            "صفحه $page · ${videos.size} مورد",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Text(
            "فقط فهرست عمومی و پوسترها نمایش داده می‌شوند؛ برای پخش، صفحه اصلی ویدئو در WebView باز می‌شود.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        val filtered = videos.filter { it.title.contains(search, ignoreCase = true) }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.pageUrl }) { video ->
                TaktubeVideoCard(
                    video = video,
                    onClick = { onOpenVideo(video.title, video.pageUrl) }
                )
            }
            if (!loading && filtered.isEmpty() && error == null) {
                item {
                    Text("موردی برای نمایش پیدا نشد.", modifier = Modifier.padding(16.dp))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                enabled = page > 1 && !loading,
                onClick = { loadPage(page - 1) }
            ) { Text("صفحه قبل") }
            TextButton(
                enabled = hasNextPage && !loading,
                onClick = { loadPage(page + 1) }
            ) { Text("صفحه بعد") }
        }
    }
}

@Composable
private fun TaktubeVideoCard(video: TaktubeVideo, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (video.thumbnailUrl != null) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = "پوستر ${video.title}",
                    modifier = Modifier.size(width = 112.dp, height = 76.dp),
                    contentScale = ContentScale.Crop
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(video.title, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onClick) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                    Text("بازکردن صفحه داخل برنامه")
                }
            }
        }
    }
}
