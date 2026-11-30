package com.looti.player.ui

import android.net.Uri
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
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
import com.looti.player.data.CategoryEntity
import com.looti.player.data.ProfileEntity
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LootiApp() {
    val context = LocalContext.current
    val database = remember(context) { LootiDatabase.getInstance(context) }
    val dao = remember(database) { database.videoDao() }
    val categoryDao = remember(database) { database.categoryDao() }
    val onlineSourceDao = remember(database) { database.onlineSourceDao() }
    val profileDao = remember(database) { database.profileDao() }
    val personalMediaDao = remember(database) { database.personalMediaDao() }
    val adultLibraryDao = remember(database) { database.adultLibraryDao() }
    val profiles by profileDao.observeProfiles().collectAsState(initial = emptyList())
    var activeProfileId by remember { mutableStateOf("local-admin") }
    var profileMenuExpanded by remember { mutableStateOf(false) }
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
    LaunchedEffect(profiles) {
        if (profiles.isNotEmpty() && profiles.none { it.id == activeProfileId }) {
            activeProfileId = profiles.first().id
        }
    }
    val categories by categoryDao.observeAll().collectAsState(initial = emptyList())
    val videos by dao.observeAll().collectAsState(initial = emptyList())
    val history by dao.observeHistory().collectAsState(initial = emptyList())
    val favorites by dao.observeFavorites().collectAsState(initial = emptyList())
    val adultVideos by adultLibraryDao.observeVideos().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<VideoEntity?>(null) }
    var tab by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf("recent") }
    var adminTapCount by remember { mutableStateOf(0) }
    var showAdminPanel by remember { mutableStateOf(false) }
    var adminUnlocked by remember { mutableStateOf(false) }
    var adultUnlocked by remember { mutableStateOf(false) }
    val canManageSources = adminUnlocked && activeProfile?.role == ProfileEntity.ROLE_ADMIN
    LaunchedEffect(activeProfileId) {
        if (activeProfile?.role != ProfileEntity.ROLE_ADMIN) adminUnlocked = false
        adultUnlocked = false
    }
    var selectedCategory by remember { mutableStateOf("همه") }
    var showAddCategory by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (categories.isEmpty()) {
            listOf("فیلم", "سریال", "مستند", "آموزشی", "موسیقی", "آنلاین", "بدون دسته")
                .forEach { categoryDao.insert(CategoryEntity(name = it, isBuiltIn = true)) }
        }
    }

    val visibleVideos = remember(videos, searchQuery, sortMode, selectedCategory, adultUnlocked) {
        val filtered = videos.filter {
            (!it.isPrivate || adultUnlocked) &&
                it.title.contains(searchQuery.trim(), ignoreCase = true) &&
                (selectedCategory == "همه" || it.category == selectedCategory)
        }
        when (sortMode) {
            "progress" -> filtered.sortedByDescending {
                if (it.durationMs > 0L) it.lastPositionMs.toFloat() / it.durationMs else 0f
            }
            "name" -> filtered.sortedBy { it.title.lowercase() }
            "oldest" -> filtered.sortedBy { it.addedAt }
            else -> filtered.sortedByDescending { it.addedAt }
        }
    }
    val visibleHistory = remember(history, adultUnlocked) {
        history.filter { !it.isPrivate || adultUnlocked }
    }

    val continueWatching = remember(videos) {
        videos.filter {
            !it.isPrivate && it.lastPositionMs > 0L &&
                (it.durationMs <= 0L || it.lastPositionMs < it.durationMs)
        }.sortedByDescending { it.lastWatchedAt }.take(12)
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
                    title = queryDisplayName(uri, context) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "ویدئوی جدید",
                    category = guessCategory(queryDisplayName(uri, context) ?: uri.lastPathSegment ?: "")
                )
            })
        }
    }

    selected?.let { video ->
        if (video.mimeType.equals("text/html", ignoreCase = true)) {
            TaktubePagePlayerScreen(
                url = video.uri,
                title = video.title,
                onOpened = {
                    scope.launch {
                        dao.updateProgress(
                            video.uri,
                            video.lastPositionMs,
                            video.durationMs,
                            System.currentTimeMillis()
                        )
                    }
                },
                onBack = { selected = null }
            )
        } else {
            PlayerScreen(
                uri = Uri.parse(video.uri),
                title = video.title,
                mimeType = video.mimeType,
                startPositionMs = video.lastPositionMs,
                onProgress = { position, duration ->
                    scope.launch { dao.updateProgress(video.uri, position, duration, System.currentTimeMillis()) }
                },
                onBack = { selected = null }
            )
        }
        return
    }

    Scaffold(
        containerColor = Color(0xFF09060F),
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(
                    onClick = { picker.launch(arrayOf("video/*")) },
                    containerColor = Color(0xFFB56CFF),
                    contentColor = Color.White
                ) { Icon(Icons.Default.Add, contentDescription = "افزودن ویدئو") }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF171020)) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Folder, null) }, label = { Text("کتابخانه") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Settings, null) }, label = { Text("تنظیمات") }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.History, null) }, label = { Text("تاریخچه") }
                )
                NavigationBarItem(
                    selected = tab == 3, onClick = { tab = 3 },
                    icon = { Text("↗") }, label = { Text("آنلاین") }
                )
                NavigationBarItem(
                    selected = tab == 4, onClick = { tab = 4 },
                    icon = { Text("🔒") }, label = { Text("خصوصی") }
                )
                NavigationBarItem(
                    selected = tab == 5, onClick = { tab = 5 },
                    icon = { Icon(Icons.Default.Folder, null) }, label = { Text("شخصی") }
                )
                NavigationBarItem(
                    selected = tab == 6, onClick = { tab = 6 },
                    icon = { Text("★") }, label = { Text("علاقه‌مندی") }
                )
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(24.dp))
            Text("LOOTI", color = Color(0xFFB56CFF), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                adminTapCount += 1
                if (adminTapCount >= 7) {
                    adminTapCount = 0
                    tab = 1
                    showAdminPanel = true
                }
            })
            Text(
                when (tab) { 0 -> "کتابخانه ویدئو"; 1 -> "تنظیمات"; 2 -> "تاریخچه تماشا"; 3 -> "منابع آنلاین"; 4 -> "کتابخانه بزرگسالان"; 5 -> "رسانه‌های شخصی"; else -> "علاقه‌مندی‌ها" },
                color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when (tab) { 0 -> "ویدئوها را خودکار یا دستی دسته‌بندی کن."; 1 -> "تنظیمات برنامه"; 2 -> "ویدئوهایی که اخیراً تماشا کرده‌ای."; 3 -> "لینک مستقیم، RSS و APIهای مجاز"; 4 -> "بخش مستقل و قفل‌شده"; 5 -> "فهرست رسانه‌های متعلق به پروفایل فعال"; else -> "ویدئوهای ذخیره‌شده شما" },
                color = Color(0xFFC8BDD8)
            )
            Spacer(Modifier.height(20.dp))
            if (profiles.isNotEmpty()) {
                Box {
                    TextButton(onClick = { profileMenuExpanded = true }) {
                        Text("پروفایل فعال: ${activeProfile?.name ?: "..."}  ▾", color = Color(0xFFB56CFF))
                    }
                    DropdownMenu(expanded = profileMenuExpanded, onDismissRequest = { profileMenuExpanded = false }) {
                        profiles.forEach { profile ->
                            DropdownMenuItem(text = { Text(profile.name) }, onClick = {
                                activeProfileId = profile.id
                                profileMenuExpanded = false
                                selectedCategory = "همه"
                            })
                        }
                    }
                }
            }
            if (tab == 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("دسته‌بندی‌ها", color = Color.White, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { showAddCategory = true }) { Text("+ دسته جدید", color = Color(0xFFB56CFF)) }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = selectedCategory == "همه", onClick = { selectedCategory = "همه" }, label = { Text("همه") }) }
                    items(categories, key = { it.id }) { category ->
                        FilterChip(selected = selectedCategory == category.name, onClick = { selectedCategory = category.name }, label = { Text(category.name) })
                    }
                }
                if (continueWatching.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text("ادامه تماشا", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(continueWatching, key = { "continue-${it.uri}" }) { video ->
                            val progress = if (video.durationMs > 0L) {
                                (video.lastPositionMs.toFloat() / video.durationMs).coerceIn(0f, 1f)
                            } else 0f
                            Column(
                                Modifier.width(148.dp)
                                    .background(Color(0xFF171020), RoundedCornerShape(12.dp))
                                    .clickable { selected = video }
                                    .padding(8.dp)
                            ) {
                                Box(
                                    Modifier.fillMaxWidth().height(82.dp)
                                        .background(Color(0xFF281A35), RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!video.posterUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = video.posterUrl,
                                            contentDescription = video.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Text("▶", color = Color(0xFFD9A5FF), fontSize = 26.sp)
                                    }
                                }
                                Spacer(Modifier.height(7.dp))
                                Text(video.title, color = Color.White, fontSize = 12.sp, maxLines = 2)
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color(0xFFB56CFF),
                                    trackColor = Color(0xFF554366)
                                )
                                Text(
                                    if (video.durationMs > 0L) "${(progress * 100).toInt()}٪ تکمیل‌شده" else "ادامه از آخرین نقطه",
                                    color = Color(0xFFC8BDD8),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
                if (adultVideos.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("محتوای خصوصی", color = Color.White, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { tab = 4 }) {
                            Text(if (adultUnlocked) "کتابخانه خصوصی" else "بازکردن قفل", color = Color(0xFFB56CFF))
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(adultVideos, key = { "adult-${it.id}" }) { adultVideo ->
                            Column(
                                Modifier.width(116.dp)
                                    .clickable {
                                        if (adultUnlocked) {
                                            selected = VideoEntity(uri = adultVideo.url, title = adultVideo.name, category = "خصوصی", mimeType = adultVideo.mimeType)
                                        } else {
                                            tab = 4
                                        }
                                    }
                                    .background(Color.Black, RoundedCornerShape(12.dp))
                                    .padding(8.dp)
                            ) {
                                Box(
                                    Modifier.fillMaxWidth().height(104.dp)
                                        .background(Color.Black, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (adultUnlocked && !adultVideo.posterUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = adultVideo.posterUrl,
                                            contentDescription = adultVideo.name,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(Icons.Default.Lock, contentDescription = "پوستر خصوصی", tint = Color(0xFFB56CFF), modifier = Modifier.size(28.dp))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(if (adultUnlocked) adultVideo.name else "محتوای قفل‌شده", color = Color.White, fontSize = 12.sp, maxLines = 2)
                            }
                        }

                    }
                }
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
                            focusedBorderColor = Color(0xFFB56CFF),
                            unfocusedBorderColor = Color(0xFF554366),
                            focusedLabelColor = Color(0xFFB56CFF),
                            unfocusedLabelColor = Color(0xFFC8BDD8)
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
                            .background(Color(0xFF171020), RoundedCornerShape(20.dp))
                            .clickable { picker.launch(arrayOf("video/*")) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Folder, null, tint = Color(0xFFB56CFF), modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(12.dp))
                            Text("هنوز ویدئویی اضافه نشده", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("برای انتخاب ویدئو لمس کن", color = Color(0xFFC8BDD8), fontSize = 13.sp)
                        }
                    }
                } else {
                    if (visibleVideos.isEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("نتیجه‌ای برای جست‌وجوی شما پیدا نشد.", color = Color(0xFFC8BDD8))
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(visibleVideos, key = { it.uri }) { video ->
                                VideoLibraryItem(
                                    video = video,
                                    categories = categories,
                                    onCategoryChange = { name -> scope.launch { dao.updateCategory(video.uri, name) } },
                                    onOpen = { selected = video },
                                    onFavoriteToggle = { favorite -> scope.launch { dao.setFavorite(video.uri, favorite) } },
                                    onDuration = { duration ->
                                        if (duration > 0L && duration != video.durationMs) {
                                            scope.launch { dao.updateDuration(video.uri, duration) }
                                        }
                                    },
                                    onDelete = {
                                        scope.launch {
                                            runCatching {
                                                context.contentResolver.releasePersistableUriPermission(
                                                    Uri.parse(video.uri),
                                                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                )
                                            }
                                            dao.delete(video.uri)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            } else if (tab == 1) {
                SettingsScreen(
                    showAdminPanel = showAdminPanel,
                    onCloseAdminPanel = { showAdminPanel = false },
                    profileDao = profileDao,
                    onAdminUnlockedChanged = { adminUnlocked = it }
                )
            } else if (tab == 2) {
                if (visibleHistory.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("هنوز ویدئویی تماشا نکرده‌ای.", color = Color(0xFFC8BDD8))
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(visibleHistory, key = { it.uri }) { video ->
                            VideoLibraryItem(
                                video = video,
                                categories = categories,
                                onCategoryChange = { name -> scope.launch { dao.updateCategory(video.uri, name) } },
                                onOpen = { selected = video },
                                onFavoriteToggle = { favorite -> scope.launch { dao.setFavorite(video.uri, favorite) } },
                                onDuration = { duration ->
                                    if (duration > 0L && duration != video.durationMs) {
                                        scope.launch { dao.updateDuration(video.uri, duration) }
                                    }
                                },
                                onDelete = {
                                    scope.launch {
                                        runCatching {
                                            context.contentResolver.releasePersistableUriPermission(
                                                Uri.parse(video.uri),
                                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                            )
                                        }
                                        dao.delete(video.uri)
                                    }
                                }
                            )
                        }
                    }
                }
            } else if (tab == 3) {
                OnlineSourcesScreen(
                    dao = onlineSourceDao,
                    canManage = canManageSources,
                    onPlay = { url, _ ->
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }
                )
            } else if (tab == 4) {
                AdultLibraryScreen(
                    dao = adultLibraryDao,
                    onImportToMainLibrary = { entries ->
                        dao.importAdultVideos(entries.map { entry ->
                            VideoEntity(
                                uri = entry.url,
                                title = entry.name,
                                category = "آنلاین",
                                posterUrl = entry.posterUrl,
                                mimeType = entry.mimeType,
                                isPrivate = true
                            )
                        })
                    },
                    isUnlocked = adultUnlocked,
                    onUnlockedChanged = { adultUnlocked = it },
                    canAdminImport = canManageSources,
                    onPlay = { url, title, mimeType ->
                        selected = VideoEntity(uri = url, title = title, category = "خصوصی", mimeType = mimeType)
                    }
                )
            } else if (tab == 5) {
                activeProfile?.let { profile ->
                    PersonalLibraryScreen(
                        profileId = profile.id,
                        profileName = profile.name,
                        dao = personalMediaDao,
                        onPlay = { uri, title, mediaId ->
                            scope.launch { personalMediaDao.updateLastWatched(profile.id, mediaId, System.currentTimeMillis()) }
                            selected = VideoEntity(uri = uri, title = title, category = "شخصی")
                        }
                    )
                }
            } else {
                if (favorites.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("هنوز محتوایی به علاقه‌مندی‌ها اضافه نکرده‌ای.", color = Color(0xFFC8BDD8))
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(favorites, key = { it.uri }) { video ->
                            VideoLibraryItem(
                                video = video,
                                categories = categories,
                                onCategoryChange = { name -> scope.launch { dao.updateCategory(video.uri, name) } },
                                onOpen = { selected = video },
                                onFavoriteToggle = { favorite -> scope.launch { dao.setFavorite(video.uri, favorite) } },
                                onDuration = { duration -> if (duration > 0L && duration != video.durationMs) scope.launch { dao.updateDuration(video.uri, duration) } },
                                onDelete = { scope.launch { dao.delete(video.uri) } }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddCategory) {
        AlertDialog(
            onDismissRequest = { showAddCategory = false },
            title = { Text("دسته‌بندی جدید") },
            text = { OutlinedTextField(value = newCategoryName, onValueChange = { newCategoryName = it }, label = { Text("نام دسته") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val name = newCategoryName.trim()
                    if (name.isNotEmpty()) {
                        scope.launch { categoryDao.insert(CategoryEntity(name = name)) }
                        newCategoryName = ""
                        showAddCategory = false
                    }
                }, enabled = newCategoryName.isNotBlank()) { Text("ایجاد") }
            },
            dismissButton = { TextButton(onClick = { showAddCategory = false }) { Text("انصراف") } }
        )
    }
}


private fun guessCategory(filename: String): String {
    val value = filename.lowercase()
    return when {
        listOf("series", "season", "episode", "سریال", "قسمت").any { value.contains(it) } -> "سریال"
        listOf("documentary", "nature", "مستند").any { value.contains(it) } -> "مستند"
        listOf("tutorial", "lesson", "course", "آموزش").any { value.contains(it) } -> "آموزشی"
        listOf("music", "song", "concert", "موزیک", "آهنگ").any { value.contains(it) } -> "موسیقی"
        else -> "فیلم"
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


private data class VideoPreview(val bitmap: Bitmap?, val durationMs: Long)

@Composable
private fun VideoLibraryItem(
    video: VideoEntity,
    categories: List<CategoryEntity>,
    onCategoryChange: (String) -> Unit,
    onOpen: () -> Unit,
    onFavoriteToggle: (Boolean) -> Unit,
    onDuration: (Long) -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember(video.uri) { mutableStateOf(false) }
    var confirmDelete by remember(video.uri) { mutableStateOf(false) }
    var categoryMenuExpanded by remember(video.uri) { mutableStateOf(false) }
    val context = LocalContext.current
    val preview by produceState<VideoPreview?>(initialValue = null, key1 = video.uri) {
        value = withContext(Dispatchers.IO) {
            if (video.uri.startsWith("http://", true) || video.uri.startsWith("https://", true)) {
                VideoPreview(null, 0L)
            } else {
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, Uri.parse(video.uri))
                        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                        val frame = retriever.getFrameAtTime(
                            1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )
                        VideoPreview(frame, duration)
                    } finally {
                        retriever.release()
                    }
                }.getOrNull()
            }
        }
    }
    LaunchedEffect(preview?.durationMs) {
        preview?.durationMs?.let(onDuration)
    }
    val thumbnail = preview?.bitmap

    Column(
        Modifier.fillMaxWidth()
            .background(Color(0xFF171020), RoundedCornerShape(22.dp))
            .clickable(onClick = onOpen)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!video.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.posterUrl,
                    contentDescription = "پوستر ${video.title}",
                    modifier = Modifier.size(width = 104.dp, height = 68.dp),
                    contentScale = ContentScale.Crop
                )
            } else if (thumbnail != null) {
                Image(
                    bitmap = thumbnail!!.asImageBitmap(),
                    contentDescription = "تصویر بندانگشتی ${video.title}",
                    modifier = Modifier.size(width = 104.dp, height = 68.dp),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    Modifier.size(width = 104.dp, height = 68.dp)
                        .background(Color(0xFF25334D), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Folder, null, tint = Color(0xFFB56CFF))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(video.title, color = Color.White, maxLines = 2)
                Box {
                    TextButton(onClick = { categoryMenuExpanded = true }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                        Text("دسته: ${video.category}  ▾", color = Color(0xFFB56CFF), fontSize = 11.sp)
                    }
                    DropdownMenu(expanded = categoryMenuExpanded, onDismissRequest = { categoryMenuExpanded = false }) {
                        categories.forEach { category ->
                            DropdownMenuItem(text = { Text(category.name) }, onClick = {
                                onCategoryChange(category.name)
                                categoryMenuExpanded = false
                            })
                        }
                    }
                }
                Text(
                    if (video.durationMs > 0L) formatTime(video.durationMs)
                    else if (video.uri.startsWith("http://", true) || video.uri.startsWith("https://", true)) "ویدئوی آنلاین"
                    else "ویدئوی محلی",
                    color = Color(0xFFC8BDD8),
                    fontSize = 11.sp
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "گزینه‌های ویدئو", tint = Color.White)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(if (video.isFavorite) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها") },
                        onClick = {
                            menuExpanded = false
                            onFavoriteToggle(!video.isFavorite)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("حذف از کتابخانه") },
                        onClick = {
                            menuExpanded = false
                            confirmDelete = true
                        }
                    )
                }
            }
        }
        if (video.durationMs > 0L) {
            Spacer(Modifier.height(10.dp))
            val progress = (video.lastPositionMs.toFloat() / video.durationMs).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFB56CFF),
                trackColor = Color(0xFF33415C)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                formatTime(video.lastPositionMs) + " / " + formatTime(video.durationMs),
                color = Color(0xFFC8BDD8),
                fontSize = 11.sp
            )
        } else {
            Spacer(Modifier.height(4.dp))
            Text("برای ادامه پخش لمس کن", color = Color(0xFFC8BDD8), fontSize = 11.sp)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف از کتابخانه؟") },
            text = { Text("«${video.title}» فقط از فهرست Looti حذف می‌شود و فایل اصلی دستگاه پاک نخواهد شد.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("انصراف") }
            }
        )
    }
}


private fun queryDisplayName(uri: Uri, context: android.content.Context): String? {
    return runCatching {
        context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
            } else null
        }
    }.getOrNull()
}
