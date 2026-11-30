package com.looti.player.ui

import android.content.Intent
import android.net.Uri
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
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
import org.json.JSONObject
import org.json.JSONArray
import org.json.JSONTokener

@Composable
fun AdultLibraryScreen(
    dao: AdultLibraryDao,
    onImportToMainLibrary: suspend (List<AdultLibraryEntity>) -> Unit,
    onPlay: (String, String, String?) -> Unit,
    isUnlocked: Boolean,
    onUnlockedChanged: (Boolean) -> Unit,
    canAdminImport: Boolean,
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
    var selectedSite by remember { mutableStateOf<AdultSite?>(null) }
    var showTaktubeCatalog by remember { mutableStateOf(false) }
    var showManualPageDialog by remember { mutableStateOf(false) }
    var manualPageUrl by remember { mutableStateOf("") }
    LaunchedEffect(isUnlocked) {
        if (!isUnlocked) {
            selectedSite = null
            showTaktubeCatalog = false
            showManualPageDialog = false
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
    } else if (showTaktubeCatalog) {
        TaktubeCatalogScreen(
            onBack = { showTaktubeCatalog = false },
            onOpenVideo = { _, url -> selectedSite = AdultSite("Taktube", url) }
        )
    } else if (selectedSite != null) {
        val site = selectedSite!!
        AdultSiteBrowser(
            site = site,
            canAdminExtract = canAdminImport,
            onBack = { selectedSite = null },
            onMessage = { message = it },
            onExtract = { entries, pageUrl ->
                if (!canAdminImport) {
                    message = "فقط مدیر تأییدشده می‌تواند ویدئوها را به کتابخانه اصلی منتقل کند."
                } else {
                    scope.launch {
                        val publicEntries = entries.distinctBy { it.url }.filter { entry ->
                            val mediaUri = runCatching { Uri.parse(entry.url) }.getOrNull()
                            val pageUri = entry.sourceUrl?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            val pageHost = pageUri?.host?.lowercase()
                            mediaUri != null &&
                                mediaUri.host?.isNotBlank() == true &&
                                mediaUri.userInfo == null &&
                                (mediaUri.scheme.equals("https", true) || mediaUri.scheme.equals("http", true)) &&
                                pageUri?.scheme.equals("https", true) &&
                                pageHost in setOf("www.taktube.net", "taktube.net")
                        }
                        if (publicEntries.isEmpty()) {
                            message = "هیچ لینک رسانه عمومی و مجازی برای انتقال تأیید نشد."
                        } else {
                            try {
                                onImportToMainLibrary(publicEntries)
                                sources.firstOrNull { it.url == site.url }?.let { dao.updateLastSync(it.id, System.currentTimeMillis()) }
                                message = if (publicEntries.any { it.mimeType.equals("text/html", true) }) "صفحه ویدئو به‌عنوان پخش آنلاین به کتابخانه اصلی اضافه شد." else "${publicEntries.size} ویدئو به کتابخانه اصلی اضافه یا با نسخه موجود ادغام شد."
                            } catch (error: Exception) {
                                message = "انتقال به کتابخانه اصلی ناموفق بود: ${error.message ?: "خطای نامشخص"}"
                            }
                        }
                    }
                }
            }
        )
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
            Text("مرور وب‌سایت‌ها داخل برنامه", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    showTaktubeCatalog = true
                }) { Text("Taktube", maxLines = 1) }
            OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = canAdminImport, onClick = { manualPageUrl = ""; showManualPageDialog = true }) { Text("افزودن ویدئو با لینک صفحه پخش") }
            if (!canAdminImport) Text("ورود لینک و انتقال به کتابخانه اصلی فقط برای مدیر تأییدشده فعال است.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    selectedSite = AdultSite("Pornhub", "https://www.pornhub.com/")
                }) { Text("Pornhub", maxLines = 1) }
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    selectedSite = AdultSite("Looti.net", "https://www.looti.net/")
                }) { Text("Looti.net", maxLines = 1) }
            }
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = { selectedSite = AdultSite("Luticlip", "https://luticlip.com/") }
            ) { Text("بازکردن Luticlip داخل Looti Player") }
            Text(
                "وب‌سایت Luticlip در محیط داخلی و قفل‌شده برنامه باز می‌شود. افزودن فایل یا پخش مستقل در کتابخانه فقط با مجوز صاحب محتوا و لینک رسانه‌ای که بدون محدودیت قابل پخش باشد فعال خواهد شد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                                    TextButton(onClick = { selectedSite = AdultSite(source.name, source.url) }) { Text("بازکردن داخل برنامه") }
                                } else if (source.entryType == "SOURCE_DIRECT") {
                                    TextButton(onClick = { onPlay(source.url, source.name, null) }) { Icon(Icons.Default.PlayArrow, null); Text("پخش") }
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
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!video.posterUrl.isNullOrBlank()) {
                                    AsyncImage(model = video.posterUrl, contentDescription = "پوستر ویدئو", modifier = Modifier.width(104.dp).height(66.dp), contentScale = ContentScale.Crop)
                                }
                                Text(video.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            }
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
                                IconButton(onClick = { onPlay(video.url, video.name, video.mimeType) }) { Icon(Icons.Default.PlayArrow, contentDescription = "پخش") }
                                TextButton(onClick = { scope.launch { dao.delete(video.id) } }) { Text("حذف") }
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

    if (showManualPageDialog) {
        AlertDialog(
            onDismissRequest = { showManualPageDialog = false },
            title = { Text("افزودن ویدئو از لینک صفحه پخش") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = manualPageUrl, onValueChange = { manualPageUrl = it.trim() }, modifier = Modifier.fillMaxWidth(), label = { Text("آدرس صفحه ویدئو در Taktube") }, placeholder = { Text("https://www.taktube.net/…") }, singleLine = true)
                    Text("پس از وارد کردن لینک، صفحه باز می‌شود و Looti Player فقط لینک رسانه عمومی و قابل دسترس را بررسی می‌کند. محتوای DRM، لینک نیازمند ورود یا iframe غیرقابل‌دسترسی استخراج نمی‌شود.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (isAllowedTaktubePageUrl(manualPageUrl)) {
                        selectedSite = AdultSite("Taktube", manualPageUrl, autoExtract = true)
                        showManualPageDialog = false
                    } else message = "لطفاً لینک صفحه ویدئوی HTTPS از دامنه taktube.net وارد کن."
                }, enabled = manualPageUrl.isNotBlank() && canAdminImport) { Text("بازکردن و انتقال خودکار") }
            },
            dismissButton = { TextButton(onClick = { showManualPageDialog = false }) { Text("انصراف") } }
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


private data class AdultSite(val name: String, val url: String, val autoExtract: Boolean = false)

@Composable
private fun AdultSiteBrowser(
    site: AdultSite,
    canAdminExtract: Boolean,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    onExtract: (List<AdultLibraryEntity>, String) -> Unit
) {
    val context = LocalContext.current
    var autoExtractAttempted by remember(site.url) { mutableStateOf(false) }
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
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val loadedView = view
                    if (site.autoExtract && canAdminExtract && !autoExtractAttempted && loadedView != null && !url.isNullOrBlank() && isAllowedTaktubePageUrl(url)) {
                        autoExtractAttempted = true
                        loadedView.postDelayed({ if (loadedView.url == url) scanTaktubePage(loadedView, site, onMessage, onExtract) }, 1200L)
                    }
                }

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
            if (site.name.equals("Taktube", ignoreCase = true) && canAdminExtract) {
                TextButton(onClick = { scanTaktubePage(webView, site, onMessage, onExtract) }) { Text("استخراج ویدئوهای صفحه") }
            }
            if (site.name.equals("Taktube", ignoreCase = true) && !canAdminExtract) {
                Text("استخراج و انتقال فقط برای مدیر تأییدشده فعال است.", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = { webView.reload() }) { Text("تازه‌سازی") }
        }
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}


private fun isAllowedTaktubePageUrl(value: String): Boolean {
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false
    return uri.scheme.equals("https", true) && uri.host?.lowercase() in setOf("www.taktube.net", "taktube.net") && uri.userInfo.isNullOrBlank() && uri.path.orEmpty().let { it.isNotBlank() && it != "/" }
}

private fun scanTaktubePage(
    webView: WebView,
    site: AdultSite,
    onMessage: (String) -> Unit,
    onExtract: (List<AdultLibraryEntity>, String) -> Unit
) {
    val script = """
        (function() {
          const found = [];
          const seen = new Set();
          const isHttp = value => /^https?:/i.test(value || '');
          const resolveHttp = (value, base) => { try { const url = new URL(value, base); return isHttp(url.href) ? url.href : ''; } catch (_) { return ''; } };
          function add(raw, title, poster, mime) {
            if (!raw) return;
            try {
              const url = new URL(raw, document.baseURI);
              if (!isHttp(url.href)) return;
              const path = url.pathname.toLowerCase();
              const extensionMatch = /\.(mp4|m4v|webm|mov|m3u8|mpd)$/.test(path);
              const mimeMatch = /^(video\/|application\/(vnd\.apple\.mpegurl|x-mpegurl|dash\+xml))/i.test(mime || '');
              if (!extensionMatch && !mimeMatch) return;
              const inferredMime = mime || (path.endsWith('.m3u8') ? 'application/vnd.apple.mpegurl' : path.endsWith('.mpd') ? 'application/dash+xml' : path.endsWith('.webm') ? 'video/webm' : /\.(mp4|m4v|mov)$/.test(path) ? 'video/mp4' : '');
              if (seen.has(url.href)) {
                const existing = found.find(item => item.url === url.href);
                if (existing && !existing.mime && inferredMime) existing.mime = inferredMime;
                if (existing && !existing.poster && poster) existing.poster = poster;
                return;
              }
              seen.add(url.href);
              found.push({url:url.href, title:title || document.title || 'Taktube video', poster:poster || '', mime:inferredMime});
            } catch (_) {}
          }
          function scan(doc, depth) {
            if (!doc || depth > 2) return;
            const title = doc.querySelector('meta[property="og:title"]')?.content || doc.title || 'Taktube video';
            const pagePoster = resolveHttp(doc.querySelector('meta[property="og:image"]')?.content || '', doc.baseURI);
            doc.querySelectorAll('video').forEach(video => {
              const poster = video.poster || pagePoster;
              add(video.currentSrc, title, poster, video.getAttribute('type'));
              add(video.src, title, poster, video.getAttribute('type'));
              video.querySelectorAll('source').forEach(source => add(source.src, title, poster, source.type));
            });
            doc.querySelectorAll('source').forEach(source => add(source.src, title, pagePoster, source.type));
            doc.querySelectorAll('meta[property="og:video"], meta[property="og:video:url"], meta[name="twitter:player:stream"]').forEach(meta => add(meta.content, title, pagePoster, meta.getAttribute('type')));
            doc.querySelectorAll('script[type="application/ld+json"]').forEach(jsonScript => {
              try {
                const data = JSON.parse(jsonScript.textContent || 'null');
                const visit = value => {
                  if (!value || typeof value !== 'object') return;
                  if (Array.isArray(value)) return value.forEach(visit);
                  if (typeof value.contentUrl === 'string') add(value.contentUrl, value.name || title, resolveHttp(value.thumbnailUrl || '', doc.baseURI) || pagePoster, value.encodingFormat || '');
                  Object.values(value).forEach(visit);
                };
                visit(data);
              } catch (_) {}
            });
            doc.querySelectorAll('iframe').forEach(frame => {
              try { if (frame.contentDocument) scan(frame.contentDocument, depth + 1); } catch (_) {}
            });
          }
          scan(document, 0);
          const pageTitle = document.querySelector('meta[property="og:title"]')?.content || document.title || 'Taktube video';
          const pagePoster = resolveHttp(document.querySelector('meta[property="og:image"]')?.content || '', document.baseURI);
          return JSON.stringify({items:found,title:pageTitle,poster:pagePoster});
        })();
    """.trimIndent()
    webView.evaluateJavascript(script) { raw ->
        runCatching {
            val decoded = JSONTokener(raw ?: "\"{}\"").nextValue() as String
            val result = JSONObject(decoded)
            val items = result.optJSONArray("items") ?: JSONArray()
            val pageTitle = result.optString("title").ifBlank { site.name }
            val pagePoster = result.optString("poster").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            val pageUrl = webView.url ?: site.url
            val entries = (0 until items.length()).mapNotNull { index ->
                val item = items.optJSONObject(index) ?: return@mapNotNull null
                val mediaUrl = item.optString("url")
                if (!mediaUrl.startsWith("https://") && !mediaUrl.startsWith("http://")) return@mapNotNull null
                AdultLibraryEntity(name = item.optString("title").ifBlank { site.name }, url = mediaUrl, entryType = "VIDEO", category = adultCategory(item.optString("title")), sourceUrl = pageUrl, posterUrl = item.optString("poster").takeIf { it.startsWith("https://") || it.startsWith("http://") }, mimeType = item.optString("mime").takeIf { it.isNotBlank() })
            }
            if (entries.isEmpty()) {
                val pageUri = runCatching { Uri.parse(pageUrl) }.getOrNull()
                if (pageUri != null && pageUri.scheme.equals("https", true) && pageUri.host?.lowercase() in setOf("www.taktube.net", "taktube.net")) {
                    val onlinePage = AdultLibraryEntity(
                        name = pageTitle,
                        url = pageUrl,
                        entryType = "VIDEO",
                        category = adultCategory(pageTitle),
                        sourceUrl = pageUrl,
                        posterUrl = pagePoster,
                        mimeType = "text/html"
                    )
                    onMessage("لینک رسانه مستقیم پیدا نشد؛ صفحه عمومی برای پخش آنلاین ذخیره می‌شود.")
                    onExtract(listOf(onlinePage), pageUrl)
                } else {
                    onMessage("رسانه مستقیم پیدا نشد و آدرس صفحه برای پخش آنلاین معتبر نیست.")
                }
            } else {
                onExtract(entries, pageUrl)
            }
        }.onFailure { onMessage("استخراج ناموفق بود: ${it.message ?: "خطای نامشخص"}") }
    }
}
