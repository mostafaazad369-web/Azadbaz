package com.looti.player.ui

import android.content.Intent
import android.net.Uri
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import androidx.compose.ui.viewinterop.AndroidView
import android.os.Build
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.looti.player.data.AdultApiRepository
import com.looti.player.data.AdultApiVideo
import com.looti.player.data.AdultLibraryDao
import com.looti.player.data.AdultLibraryEntity
import com.looti.player.data.OnlineFeedReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executor

@Composable
fun AdultLibraryScreen(
    dao: AdultLibraryDao,
    onPlay: (String, String) -> Unit,
    isUnlocked: Boolean,
    onUnlockedChanged: (Boolean) -> Unit,
    apiVideos: List<AdultApiVideo>,
    onApiVideosChanged: (List<AdultApiVideo>) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val prefs = remember(context) { context.getSharedPreferences("adult_library_privacy", 0) }
    val sources by dao.observeSources().collectAsState(initial = emptyList())
    val videos by dao.observeVideos().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var pinConfigured by remember { mutableStateOf(!prefs.getString("pin_hash", null).isNullOrBlank()) }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var showPinDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("فقط منابعی را اضافه کن که دسترسی قانونی و مجاز به آن‌ها داری.") }
    var apiLoading by remember { mutableStateOf(false) }
    var selectedApiVideo by remember { mutableStateOf<AdultApiVideo?>(null) }
    var selectedSite by remember { mutableStateOf<AdultSite?>(null) }
    var showTaktubeCatalog by remember { mutableStateOf(false) }
    LaunchedEffect(isUnlocked) {
        if (!isUnlocked) {
            selectedApiVideo = null
            selectedSite = null
            showTaktubeCatalog = false
        }
        if (isUnlocked && apiVideos.isEmpty() && !apiLoading) {
            apiLoading = true
            runCatching { AdultApiRepository.fetchLatest() }
                .onSuccess { onApiVideosChanged(it); message = "${it.size} ویدئوی تازه از API دریافت شد." }
                .onFailure { message = "دریافت خودکار ناموفق بود: ${it.message ?: "خطای شبکه"}" }
            apiLoading = false
        }
    }

    if (!isUnlocked) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("کتابخانه مستقل بزرگسالان", style = MaterialTheme.typography.headlineSmall)
            Text("این بخش جدا از کتابخانه و تاریخچه معمولی نگهداری می‌شود.")
            if (!pinConfigured) {
                Text("برای شروع، یک PIN چهار تا هشت رقمی بساز.")
                Button(onClick = { showPinDialog = true }) { Text("ساخت PIN") }
            } else {
                OutlinedTextField(value = pinInput, onValueChange = { pinInput = it.filter(Char::isDigit).take(8) }, label = { Text("PIN") }, singleLine = true)
                Button(onClick = {
                    val salt = prefs.getString("pin_salt", "").orEmpty()
                    if (pinInput.length in 4..8 && pinDigest(pinInput, salt) == prefs.getString("pin_hash", "")) {
                        onUnlockedChanged(true)
                        pinInput = ""
                    } else message = "PIN درست نیست."
                }) { Text("باز کردن قفل") }
                if (activity != null && BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS) {
                    OutlinedButton(onClick = {
                        val executor: Executor = context.mainExecutor
                        val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onUnlockedChanged(true) }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { message = "احراز هویت انجام نشد: " + errString }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("باز کردن کتابخانه خصوصی").setSubtitle("تأیید هویت برای دسترسی").setNegativeButtonText("استفاده از PIN").build())
                    }) { Text("باز کردن با اثر انگشت") }
                }
            }
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
    } else if (selectedSite != null) {
        AdultSiteBrowser(site = selectedSite!!, onBack = { selectedSite = null })
    } else if (showTaktubeCatalog) {
        TaktubeCatalogScreen(
            onBack = { showTaktubeCatalog = false },
            onOpenVideo = { title, url -> selectedSite = AdultSite("Taktube", url) }
        )
    } else if (selectedApiVideo != null) {
        val video = selectedApiVideo!!
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { selectedApiVideo = null }) { Text("بازگشت به فهرست") }
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.safeBrowsingEnabled = true
                        webViewClient = WebViewClient()
                        loadUrl(video.playerUrl)
                    }
                },
                update = { webView -> if (webView.url != video.playerUrl) webView.loadUrl(video.playerUrl) }
            )
        }
    } else {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("کتابخانه بزرگسالان", style = MaterialTheme.typography.titleLarge)
                Row {
                    IconButton(onClick = { onUnlockedChanged(false) }) { Icon(Icons.Default.Lock, contentDescription = "قفل کردن") }
                    IconButton(onClick = { showAddDialog = true }) { Icon(Icons.Default.Add, contentDescription = "افزودن منبع") }
                }
            }
            Text("پوسترهای این بخش در صفحه اصلی سیاه و قفل‌شده نمایش داده می‌شوند؛ عنوان و پخش فقط پس از بازکردن قفل در دسترس است.", style = MaterialTheme.typography.bodySmall)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("مرور ویدئوهای سه وب‌سایت", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    showTaktubeCatalog = true
                }) { Text("Taktube", maxLines = 1) }
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    selectedSite = AdultSite("Pornhub", "https://www.pornhub.com/")
                }) { Text("Pornhub", maxLines = 1) }
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    selectedSite = AdultSite("Looti.net", "https://www.looti.net/")
                }) { Text("Looti.net", maxLines = 1) }
            }
            Text(
                "صفحه اصلی و فهرست هر سایت داخل برنامه باز می‌شود؛ پخش به پلیر رسمی همان سایت وابسته است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ویدئوهای تازه از کاتالوگ آنلاین", style = MaterialTheme.typography.titleMedium)
                TextButton(enabled = !apiLoading, onClick = {
                    scope.launch {
                        apiLoading = true
                        runCatching { AdultApiRepository.fetchLatest() }
                            .onSuccess { onApiVideosChanged(it); message = "${it.size} ویدئو دریافت شد." }
                            .onFailure { message = "خطای API: ${it.message ?: "نامشخص"}" }
                        apiLoading = false
                    }
                }) { Text(if (apiLoading) "در حال دریافت…" else "تازه‌سازی") }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sources.isEmpty()) item { Text("هنوز منبعی اضافه نشده است.") }
                items(sources, key = { it.id }) { source ->
                    Card {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(source.name, style = MaterialTheme.typography.titleMedium)
                            Text(source.url, style = MaterialTheme.typography.bodySmall)
                            val syncText = if (source.lastSyncAt == 0L) "هنوز انجام نشده" else DateFormat.getDateTimeInstance().format(Date(source.lastSyncAt))
                            Text("آخرین همگام‌سازی: " + syncText, style = MaterialTheme.typography.labelSmall)
                            Row {
                                if (source.entryType == "SOURCE_WEBSITE") {
                                    TextButton(onClick = {
                                        runCatching {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(source.url))
                                            context.startActivity(Intent.createChooser(intent, "بازکردن وب‌سایت"))
                                        }.onFailure { message = "مرورگر مناسبی برای بازکردن سایت پیدا نشد." }
                                    }) { Text("بازکردن سایت") }
                                } else if (source.entryType == "SOURCE_DIRECT") {
                                    TextButton(onClick = { onPlay(source.url, source.name) }) { Icon(Icons.Default.PlayArrow, null); Text("پخش") }
                                } else {
                                    TextButton(onClick = {
                                        scope.launch {
                                            message = "در حال همگام‌سازی " + source.name
                                            runCatching {
                                                val type = if (source.entryType == "SOURCE_RSS") "RSS" else "JSON_API"
                                                withContext(Dispatchers.IO) { OnlineFeedReader.read(source.url, type) }
                                            }.onSuccess { entries ->
                                                dao.upsertAll(entries.map {
                                                    AdultLibraryEntity(name = it.title, url = it.url, entryType = "VIDEO", category = adultCategory(it.title), sourceUrl = source.url)
                                                })
                                                dao.updateLastSync(source.id, System.currentTimeMillis())
                                                message = entries.size.toString() + " مورد همگام‌سازی شد."
                                            }.onFailure { message = "خطای همگام‌سازی: " + (it.message ?: "نامشخص") }
                                        }
                                    }) { Icon(Icons.Default.Refresh, null); Text("همگام‌سازی") }
                                }
                                TextButton(onClick = { scope.launch { dao.deleteVideosForSource(source.url); dao.delete(source.id) } }) { Text("حذف منبع") }
                            }
                        }
                    }
                }
                if (videos.isNotEmpty()) item { Text("ویدئوهای دریافت‌شده", style = MaterialTheme.typography.titleMedium) }
                items(videos, key = { it.id }) { video ->
                    Card {
                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                            Text(video.name, style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                var expanded by remember(video.id) { mutableStateOf(false) }
                                Box {
                                    TextButton(onClick = { expanded = true }) { Text("دسته: " + video.category) }
                                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                        listOf("بدون دسته", "فیلم", "سریال", "کلیپ", "مستند", "سایر").forEach { category ->
                                            DropdownMenuItem(text = { Text(category) }, onClick = {
                                                scope.launch { dao.updateCategory(video.id, category) }
                                                expanded = false
                                            })
                                        }
                                    }
                                }
                                IconButton(onClick = { onPlay(video.url, video.name) }) { Icon(Icons.Default.PlayArrow, contentDescription = "پخش") }
                                TextButton(onClick = { scope.launch { dao.delete(video.id) } }) { Text("حذف") }
                            }
                        }
                    }
                }
                if (apiVideos.isNotEmpty()) item { Text("فهرست خودکار API", style = MaterialTheme.typography.titleMedium) }
                items(apiVideos, key = { "api-${it.id}" }) { item ->
                    Card {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                                if (item.duration.isNotBlank()) Text(item.duration, style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = { selectedApiVideo = item }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Text("پخش داخل برنامه")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("تنظیم PIN خصوصی") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = pinInput, onValueChange = { pinInput = it.filter(Char::isDigit).take(8) }, label = { Text("PIN چهار تا هشت رقمی") })
                    OutlinedTextField(value = pinConfirm, onValueChange = { pinConfirm = it.filter(Char::isDigit).take(8) }, label = { Text("تکرار PIN") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
                    prefs.edit().putString("pin_salt", salt).putString("pin_hash", pinDigest(pinInput, salt)).apply()
                    pinConfigured = true
                    onUnlockedChanged(true)
                    pinInput = ""; pinConfirm = ""; showPinDialog = false
                }, enabled = pinInput.length in 4..8 && pinInput == pinConfirm) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("انصراف") } }
        )
    }

    if (showAddDialog) {
        AddAdultSourceDialog(onDismiss = { showAddDialog = false }, onAdd = { name, url, type ->
            scope.launch {
                val kind = when (type) {
                    "WEBSITE" -> "SOURCE_WEBSITE"
                    "RSS" -> "SOURCE_RSS"
                    "JSON_API" -> "SOURCE_JSON"
                    else -> "SOURCE_DIRECT"
                }
                dao.upsert(AdultLibraryEntity(name = name, url = url, entryType = kind))
                message = "منبع به کتابخانه مستقل اضافه شد."
            }
            showAddDialog = false
        })
    }
}

@Composable
private fun AddAdultSourceDialog(onDismiss: () -> Unit, onAdd: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("WEBSITE") }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن منبع مجاز") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("نام منبع") })
                OutlinedTextField(value = url, onValueChange = { url = it.trim() }, label = { Text("آدرس HTTPS") })
                Box {
                    OutlinedButton(onClick = { expanded = true }) { Text(when(type) { "WEBSITE" -> "وب‌سایت"; "RSS" -> "RSS"; "JSON_API" -> "JSON API"; else -> "لینک مستقیم ویدئو" }) }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        listOf("WEBSITE" to "وب‌سایت (بازکردن در مرورگر)", "DIRECT" to "لینک مستقیم ویدئو", "RSS" to "RSS رسمی", "JSON_API" to "API رسمی JSON").forEach { pair ->
                            DropdownMenuItem(text = { Text(pair.second) }, onClick = { type = pair.first; expanded = false })
                        }
                    }
                }
                Text("آدرس صفحه اصلی وب‌سایت فقط در مرورگر باز می‌شود و لینک پخش ویدئو محسوب نمی‌شود. همگام‌سازی فقط با RSS یا API رسمی و مجاز انجام می‌شود.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(name.trim(), url.trim(), type) }, enabled = name.isNotBlank() && url.startsWith("https://", true)) { Text("ذخیره") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

private fun pinDigest(pin: String, salt: String): String =
    MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

private fun adultCategory(title: String): String {
    val value = title.lowercase()
    return when {
        listOf("series", "episode", "سریال", "قسمت").any { value.contains(it) } -> "سریال"
        listOf("movie", "film", "فیلم").any { value.contains(it) } -> "فیلم"
        listOf("clip", "short", "کلیپ").any { value.contains(it) } -> "کلیپ"
        else -> "بدون دسته"
    }
}


private data class AdultSite(val name: String, val url: String)

@Composable
private fun AdultSiteBrowser(site: AdultSite, onBack: () -> Unit) {
    val context = LocalContext.current
    val webView = remember(site.url) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.loadsImagesAutomatically = true
            settings.blockNetworkImage = false
            settings.setGeolocationEnabled(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                settings.safeBrowsingEnabled = true
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: android.webkit.WebResourceRequest?
                ): Boolean {
                    val target = request?.url ?: return true
                    return target.scheme != "https"
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl(site.url)
        }
    }

    BackHandler {
        if (webView.canGoBack()) webView.goBack() else onBack()
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.destroy()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                if (webView.canGoBack()) webView.goBack() else onBack()
            }) { Text("بازگشت") }
            Text(site.name, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { webView.reload() }) { Text("تازه‌سازی") }
        }
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}
