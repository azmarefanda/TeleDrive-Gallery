package com.drdisagree.teledrive.presentation

import android.Manifest
import com.drdisagree.teledrive.presentation.drive.DriveModeSwitcherButton
import com.drdisagree.teledrive.presentation.drive.DriveScreen
import android.content.ClipData
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.format.DateUtils
import android.util.LruCache
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.drdisagree.teledrive.presentation.drive.DriveHaptics
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SyncRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.android.inject

private data class Media(
    val uri: Uri, val video: Boolean, val time: Long, val duration: Long, val album: String,
    val name: String = "", val size: Long = 0, val cloud: DriveFile? = null, val backedUp: Boolean = false,
    val w: Int = 0, val h: Int = 0, val path: String = "", val dateAdded: Long = time,
    val albumSubtitle: String? = null
)

internal data class RecentlyDeletedItem(
    val key: String,
    val cloudId: String?,
    val localUri: String?,
    val name: String,
    val sizeBytes: Long,
    val isVideo: Boolean,
    val deletedAt: Long
) {
    fun daysRemaining(now: Long = System.currentTimeMillis()): Int {
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        val leftMs = (deletedAt + thirtyDaysMs - now).coerceAtLeast(0L)
        return ((leftMs + 86_400_000L - 1L) / 86_400_000L).toInt().coerceIn(0, 30)
    }
}

private var recentlyDeletedItems by mutableStateOf<List<RecentlyDeletedItem>>(emptyList())
private var permanentlyDeletedKeys by mutableStateOf<Set<String>>(emptySet())

private fun loadPermanentlyDeleted(context: Context): Set<String> {
    val prefs = context.getSharedPreferences("miui_gallery_trash", Context.MODE_PRIVATE)
    return prefs.getString("permanently_deleted_keys", "").orEmpty()
        .split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

private fun savePermanentlyDeleted(context: Context, keys: Set<String>) {
    val prefs = context.getSharedPreferences("miui_gallery_trash", Context.MODE_PRIVATE)
    prefs.edit().putString("permanently_deleted_keys", keys.joinToString("\n")).apply()
}

internal enum class GalleryDeleteScope {
    LOCAL_ONLY,
    CLOUD_ONLY,
    BOTH
}

private const val SHARED_TEMP_DIR_NAME = "shared_temp"
private const val PICKER_QUEUE_FALLBACK_TIMEOUT_MS = 45_000L
private const val SHARED_TEMP_MAX_AGE_MS = 24L * 60L * 60L * 1000L
private const val PREF_SKIP_BACKUP_KEYS = "skip_backup_local_keys"

internal fun sharedTempDir(context: Context): File {
    val dir = File(context.cacheDir, SHARED_TEMP_DIR_NAME)
    if (!dir.exists()) dir.mkdirs()
    runCatching {
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) nomedia.createNewFile()
    }
    return dir
}

internal fun cleanupSharedTempOlderThan(
    context: Context,
    maxAgeMs: Long = SHARED_TEMP_MAX_AGE_MS
): Int {
    val dir = File(context.cacheDir, SHARED_TEMP_DIR_NAME)
    if (!dir.exists()) return 0
    val now = System.currentTimeMillis()
    var removed = 0
    dir.listFiles()?.forEach { f ->
        if (f.name == ".nomedia") return@forEach
        if (f.isFile && (now - f.lastModified()) > maxAgeMs) {
            if (runCatching { f.delete() }.getOrDefault(false)) removed++
        }
    }
    return removed
}

internal fun clearAllSharedTemp(context: Context): Int {
    val dir = File(context.cacheDir, SHARED_TEMP_DIR_NAME)
    if (!dir.exists()) return 0
    var removed = 0
    dir.listFiles()?.forEach { f ->
        if (f.name == ".nomedia") return@forEach
        if (f.isFile && runCatching { f.delete() }.getOrDefault(false)) removed++
    }
    return removed
}

internal fun sharedTempSizeBytes(context: Context): Long {
    val dir = File(context.cacheDir, SHARED_TEMP_DIR_NAME)
    if (!dir.exists()) return 0L
    return dir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }?.sumOf { it.length() } ?: 0L
}

private fun loadSkipBackupKeys(context: Context): Set<String> {
    val prefs = context.getSharedPreferences("teledrive_gallery_prefs", Context.MODE_PRIVATE)
    return prefs.getStringSet(PREF_SKIP_BACKUP_KEYS, emptySet())?.toSet().orEmpty()
}

private fun saveSkipBackupKeys(context: Context, keys: Set<String>) {
    val prefs = context.getSharedPreferences("teledrive_gallery_prefs", Context.MODE_PRIVATE)
    prefs.edit().putStringSet(PREF_SKIP_BACKUP_KEYS, keys).apply()
}

private fun pruneMissingSkipBackupKeys(context: Context) {
    val current = loadSkipBackupKeys(context)
    if (current.isEmpty()) return
    val kept = current.filter { key ->
        runCatching {
            when {
                key.startsWith("content://") -> {
                    context.contentResolver.openAssetFileDescriptor(Uri.parse(key), "r")?.use { true } ?: false
                }
                key.startsWith("/") -> File(key).exists()
                else -> true
            }
        }.getOrDefault(false)
    }.toSet()
    if (kept.size != current.size) {
        saveSkipBackupKeys(context, kept)
    }
}

private var showAddToAlbumDialog by mutableStateOf(false)
private var onFreeUpSpace: () -> Unit = {}

private fun loadRecentlyDeleted(context: Context): List<RecentlyDeletedItem> {
    val prefs = context.getSharedPreferences("miui_gallery_trash", Context.MODE_PRIVATE)
    val raw = prefs.getString("items", "").orEmpty()
    if (raw.isBlank()) return emptyList()
    val now = System.currentTimeMillis()
    val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
    val parsed = raw.split("\n").mapNotNull { line ->
        val parts = line.split("\t")
        if (parts.size < 7) return@mapNotNull null
        val deletedAt = parts[6].toLongOrNull() ?: return@mapNotNull null
        if (now - deletedAt >= thirtyDaysMs) return@mapNotNull null
        RecentlyDeletedItem(
            key = parts[0],
            cloudId = parts[1].takeIf { it.isNotEmpty() },
            localUri = parts[2].takeIf { it.isNotEmpty() },
            name = parts[3],
            sizeBytes = parts[4].toLongOrNull() ?: 0L,
            isVideo = parts[5] == "1",
            deletedAt = deletedAt
        )
    }
    if (parsed.size != raw.split("\n").count { it.isNotBlank() }) {
        saveRecentlyDeleted(context, parsed)
    }
    return parsed
}

private fun saveRecentlyDeleted(context: Context, list: List<RecentlyDeletedItem>) {
    val prefs = context.getSharedPreferences("miui_gallery_trash", Context.MODE_PRIVATE)
    val serialized = list.joinToString("\n") { item ->
        listOf(
            item.key,
            item.cloudId.orEmpty(),
            item.localUri.orEmpty(),
            item.name.replace("\t", " ").replace("\n", " "),
            item.sizeBytes.toString(),
            if (item.isVideo) "1" else "0",
            item.deletedAt.toString()
        ).joinToString("\t")
    }
    prefs.edit().putString("items", serialized).apply()
}

internal fun addToRecentlyDeleted(
    context: Context,
    cloudId: String?,
    name: String,
    sizeBytes: Long,
    isVideo: Boolean,
    localUri: String?
) {
    val key = cloudId?.let { "c:$it" } ?: "l:${localUri.orEmpty()}"
    val current = loadRecentlyDeleted(context).filter { it.key != key }
    val updated = listOf(
        RecentlyDeletedItem(
            key = key,
            cloudId = cloudId,
            localUri = localUri,
            name = name.ifBlank { "Untitled" },
            sizeBytes = sizeBytes,
            isVideo = isVideo,
            deletedAt = System.currentTimeMillis()
        )
    ) + current
    saveRecentlyDeleted(context, updated)
    recentlyDeletedItems = updated
}

private val MiuiBlue = Color(0xFF0D84FF)
private var appTheme: String
    get() = AppThemeState.mode
    set(value) { AppThemeState.setTheme(value) }
private val isLightTheme get() = AppThemeState.isLight
private val fg get() = if (isLightTheme) Color(0xFF111114) else Color.White
private val subFg get() = if (isLightTheme) Color(0xFF6E6E73) else Color(0xFF9A9AA3)
private val ScreenBg get() = if (isLightTheme) Color(0xFFF5F5F7) else Color.Black
private val SurfaceCard: Color get() = if (isLightTheme) Color.White else Color(0xFF1A1A1A)
private val DialogBg: Color get() = if (isLightTheme) Color.White else Color(0xFF1C1C1C)
private val SubtleBorder get() = if (isLightTheme) Color(0xFFE2E2E8) else Color.White.copy(alpha = 0.08f)
private val Card get() = when (appTheme) {
    "Light" -> Color(0xFFFFFFFF)
    "Glass" -> Color.White.copy(alpha = .16f)
    else -> Color(0xFF1F1F1F)
}
private val Background get() = Brush.verticalGradient(
    when (appTheme) {
        "Light" -> listOf(Color(0xFFF5F5F7), Color(0xFFF5F5F7))
        "Glass" -> listOf(Color(0xFF0E1630), Color(0xFF231236), Color(0xFF062624))
        else -> listOf(Color.Black, Color.Black)
    }
)
private val Full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

// State MIUI Gallery Features
private var sortByCapture by mutableStateOf(true)
private var mediaFilter by mutableStateOf("All") // All, Photos, Videos
private var showCustomSheet by mutableStateOf(false)
private var showSettingsScreen by mutableStateOf(false)
private var showRecentlyDeleted by mutableStateOf(false)
private var showDriveMode by mutableStateOf(false)
private var activeCreativity by mutableStateOf<String?>(null) // "Collage", "Video editor", "Clip" 
private var showSearchDialog by mutableStateOf(false)
private var searchQuery by mutableStateOf("")
private var showPinned by mutableStateOf(true)
private var showAlbumsSection by mutableStateOf(true)
private var showMemories by mutableStateOf(true)
private var showCreativity by mutableStateOf(true)
private var showMore by mutableStateOf(true)
private var pickerMimeFilter by mutableStateOf<String?>(null)
private var showAllAlbumsScreen by mutableStateOf(false)
private var albumsPreviewCount by mutableIntStateOf(3) // 0 = tampilkan semua
private var albumsSortMode by mutableStateOf("Date modified")
private var customCreatedAlbums by mutableStateOf<List<String>>(emptyList())
private var customAlbumOrder by mutableStateOf<List<String>>(emptyList())
private var showMoreAlbumsScreen by mutableStateOf(false)
private var moreAlbumsAdded by mutableStateOf<Set<String>>(emptySet())
private var moreAlbumsExcluded by mutableStateOf<Set<String>>(emptySet())
private var pinnedAlbumKeys by mutableStateOf<List<String>>(listOf("All photos", "Camera", "Screenshots", "Videos"))
private var featuredMainAlbumKeys by mutableStateOf<List<String>>(emptyList())
private var renamedAlbums by mutableStateOf<Map<String, String>>(emptyMap())
private var customAlbumCovers by mutableStateOf<Map<String, String>>(emptyMap())
private var albumActionTarget by mutableStateOf<String?>(null)
private var albumRenameTarget by mutableStateOf<String?>(null)
private var albumCoverPickerTarget by mutableStateOf<String?>(null)
private var confirmDeleteAlbumTarget by mutableStateOf<String?>(null)
private var skipBackupKeys by mutableStateOf<Set<String>>(emptySet())
private var pendingDeletePicks by mutableStateOf<List<Pick>?>(null)
private var confirmDeleteScope by mutableStateOf<Pair<List<Pick>, GalleryDeleteScope>?>(null)
private var deletedAlbumKeys by mutableStateOf<Set<String>>(emptySet())
private var smartSearchFilter by mutableStateOf("All")
private var albumInnerSortMode by mutableStateOf("Capture date")
private var albumInnerSortAsc by mutableStateOf(false)
private var hideDatesInAlbums by mutableStateOf<Set<String>>(emptySet())
private var settingBestPhoto by mutableStateOf(true)
private var settingOnThisDay by mutableStateOf(true)
private var settingConvertHeif by mutableStateOf(false)

class GalleryActivity : ComponentActivity() {
    private val files: FileRepository by inject()
    private val transfers: TransferRepository by inject()
    private val telegram: TelegramClient by inject()
    private val sync: SyncRepository by inject()

    private var refresh by mutableIntStateOf(0)
    private var isPickerActivity by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        pickerMode = isPickerActivity
        pickerMimeFilter = if (isPickerActivity) intent.type else null
        refresh++
    }

    override fun onDestroy() {
        if (isPickerActivity) {
            pickerMode = false
            pickerMimeFilter = null
            picks.clear()
        }
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            showDriveMode = false
            showSettingsScreen = false
            showRecentlyDeleted = false
            showCustomSheet = false
            showSearchDialog = false
            showAddToAlbumDialog = false
            showAllAlbumsScreen = false
            showMoreAlbumsScreen = false
            activeCreativity = null
            smartSearchFilter = "All"
        }
        AppI18n.init(this)
        val prefs = getPreferences(MODE_PRIVATE)
        appTheme = (prefs.getString("appTheme", "Dark") ?: "Dark").let { if (it == "Light") it else "Dark" }
        columns = prefs.getInt("columns", 4)
        showPinned = prefs.getBoolean("showPinned", true)
        showAlbumsSection = prefs.getBoolean("showAlbumsSection", true)
        showMemories = prefs.getBoolean("showMemories", true)
        showCreativity = prefs.getBoolean("showCreativity", true)
        showMore = prefs.getBoolean("showMore", true)
        albumsPreviewCount = prefs.getInt("albumsPreviewCount", 3)
        albumsSortMode = prefs.getString("albumsSortMode", "Date modified") ?: "Date modified"
        customCreatedAlbums = prefs.getString("customCreatedAlbums", "")
            .orEmpty().split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        customAlbumOrder = prefs.getString("customAlbumOrder", "")
            .orEmpty().split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        moreAlbumsAdded = prefs.getString("moreAlbumsAdded", "")
            .orEmpty().split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        moreAlbumsExcluded = prefs.getString("moreAlbumsExcluded", "")
            .orEmpty().split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val savedPinned = prefs.getString("pinnedAlbumKeys", null)
        pinnedAlbumKeys = if (savedPinned == null) {
            listOf("All photos", "Camera", "Screenshots", "Videos")
        } else {
            savedPinned.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.take(4)
        }
        deletedAlbumKeys = prefs.getString("deletedAlbumKeys", "")
            ?.split("\n")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        featuredMainAlbumKeys = prefs.getString("featuredMainAlbumKeys", "")
            .orEmpty().split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        renamedAlbums = prefs.getString("renamedAlbums", "")
            .orEmpty().split("\n").mapNotNull { line ->
                val idx = line.indexOf('\t')
                if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
            }.toMap()
        customAlbumCovers = prefs.getString("customAlbumCovers", "")
            .orEmpty().split("\n").mapNotNull { line ->
                val idx = line.indexOf('\t')
                if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
            }.toMap()
        settingBestPhoto = prefs.getBoolean("settingBestPhoto", true)
        settingOnThisDay = prefs.getBoolean("settingOnThisDay", true)
        settingConvertHeif = prefs.getBoolean("settingConvertHeif", false)
        recentlyDeletedItems = loadRecentlyDeleted(this)
        permanentlyDeletedKeys = loadPermanentlyDeleted(this)
        skipBackupKeys = loadSkipBackupKeys(this)
        lifecycleScope.launch(Dispatchers.IO) {
            cleanupSharedTempOlderThan(this@GalleryActivity)
            pruneMissingSkipBackupKeys(this@GalleryActivity)
        }
        onFreeUpSpace = {
            window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            android.app.AlertDialog.Builder(this@GalleryActivity)
                .setTitle("Free up space?")
                .setMessage("This will remove local copies of photos and videos that are already safely backed up to TeleDrive cloud.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Free up") { _, _ ->
                    window.decorView.performHapticFeedback(
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R)
                            android.view.HapticFeedbackConstants.CONFIRM
                        else android.view.HapticFeedbackConstants.LONG_PRESS
                    )
                    Toast.makeText(this@GalleryActivity, "Cleaning up backed-up files...", Toast.LENGTH_SHORT).show()
                    lifecycleScope.launch {
                        val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching { files.freeUpSpace() }.getOrNull()
                        }
                        if (res != null) {
                            Toast.makeText(this@GalleryActivity, "Local backed-up copies cleaned up", Toast.LENGTH_SHORT).show()
                            refresh++
                        } else {
                            Toast.makeText(this@GalleryActivity, "Couldn't free up space right now", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .show()
        }

        enableEdgeToEdge()
        val firstOpen = savedInstanceState == null
        lifecycleScope.launch(Dispatchers.IO) { runCatching { cleanShared(this@GalleryActivity) } }
        isPickerActivity = intent.action == Intent.ACTION_GET_CONTENT ||
            intent.action == Intent.ACTION_PICK ||
            intent.action == "android.provider.action.PICK_IMAGES"
        pickerMode = isPickerActivity
        pickerMultiple = isPickerActivity && (
            intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) ||
                intent.getIntExtra("android.provider.extra.PICK_IMAGES_MAX", 1) > 1
            )
        pickerMimeFilter = if (isPickerActivity) intent.type else null
        picks.clear()
        onPick = { chosen -> deliver(chosen) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                telegram.authState.collectLatest { state ->
                    signedIn = state == TelegramAuthState.Ready
                    if (signedIn) {
                        onResync = { lifecycleScope.launch { runSync() } }
                        runSync()
                        withContext(Dispatchers.IO) { sync.followRemoteChanges() }
                    }
                }
            }
        }
        setContent {
            val allCloud by remember {
                files.observeFiles(FileQuerySpec(categories = listOf(FileCategory.IMAGE, FileCategory.VIDEO)))
                    .conflate().transform { emit(it); delay(1500) }
            }.collectAsState(emptyList())
            // Keep Gallery mode completely separate from files uploaded inside Drive mode
            val cloud = remember(allCloud) {
                allCloud.filter { it.localPath?.contains("drive_uploads") != true }
            }
            LaunchedEffect(appTheme) {
                prefs.edit().putString("appTheme", appTheme).apply()
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = appTheme == "Light"
                controller.isAppearanceLightNavigationBars = appTheme == "Light"
            }
            val appLayoutDir = if (AppI18n.langCode == "ar") {
                androidx.compose.ui.unit.LayoutDirection.Rtl
            } else {
                androidx.compose.ui.unit.LayoutDirection.Ltr
            }
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides appLayoutDir,
                LocalCloudThumb provides { f ->
                    val chat = f.chatId; val message = f.messageId
                    if (chat == null || message == null) null else telegram.fetchThumbnail(chat, message)
                },
                LocalCloudOpen provides { f, send -> openCloud(f, send) },
                LocalCloudFolderPath provides { folderId ->
                    val segments = mutableListOf<String>()
                    val visited = HashSet<String>()
                    var curId: String? = folderId
                    while (curId != null && visited.add(curId)) {
                        val folder = runCatching { files.getFolder(curId) }.getOrNull() ?: break
                        val fName = folder.name.trim()
                        if (fName.isNotEmpty()) segments.add(0, fName)
                        curId = folder.parentId
                    }
                    segments
                }
            ) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Gallery(refresh, cloud) { refresh++ }

                    AnimatedVisibility(
                        visible = !isPickerActivity && showSettingsScreen,
                        enter = slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it } +
                            fadeIn(tween(320, easing = FastOutSlowInEasing)),
                        exit = slideOutHorizontally(tween(350, easing = FastOutSlowInEasing)) { it } +
                            fadeOut(tween(280, easing = FastOutSlowInEasing))
                    ) {
                        BackHandler { showSettingsScreen = false }
                        MiuiSettingsScreen(
                            onBack = { showSettingsScreen = false },
                            onOpenTeleDrive = { runCatching { startActivity(Intent(this@GalleryActivity, MainActivity::class.java)) } }
                        )
                    }

                    AnimatedVisibility(
                        visible = !isPickerActivity && showRecentlyDeleted,
                        enter = slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it } +
                            fadeIn(tween(320, easing = FastOutSlowInEasing)),
                        exit = slideOutHorizontally(tween(350, easing = FastOutSlowInEasing)) { it } +
                            fadeOut(tween(280, easing = FastOutSlowInEasing))
                    ) {
                        BackHandler { showRecentlyDeleted = false }
                        MiuiRecentlyDeletedScreen(
                            onBack = { showRecentlyDeleted = false }
                        )
                    }

                    AnimatedVisibility(
                        visible = !isPickerActivity && showDriveMode,
                        enter = slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it } +
                            fadeIn(tween(320, easing = FastOutSlowInEasing)),
                        exit = slideOutHorizontally(tween(350, easing = FastOutSlowInEasing)) { it } +
                            fadeOut(tween(280, easing = FastOutSlowInEasing))
                    ) {
                        BackHandler { showDriveMode = false }
                        DriveScreen(
                            onBackToGallery = { showDriveMode = false }
                        )
                    }

                    AnimatedVisibility(
                        visible = !isPickerActivity && activeCreativity != null,
                        enter = slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it } +
                            fadeIn(tween(320, easing = FastOutSlowInEasing)),
                        exit = slideOutHorizontally(tween(350, easing = FastOutSlowInEasing)) { it } +
                            fadeOut(tween(280, easing = FastOutSlowInEasing))
                    ) {
                        val mode = activeCreativity ?: "Collage"
                        BackHandler { activeCreativity = null }
                        MiuiCreativityScreen(
                            mode = mode,
                            cloudFiles = cloud,
                            onBack = { activeCreativity = null }
                        )
                    }
                }
                if (firstOpen && !isPickerActivity) ModernWelcomeDialog()
            }
            LaunchedEffect(columns) {
                prefs.edit().putInt("columns", columns).apply()
            }
            LaunchedEffect(albumsPreviewCount) {
                prefs.edit().putInt("albumsPreviewCount", albumsPreviewCount).apply()
            }
            LaunchedEffect(albumsSortMode) {
                prefs.edit().putString("albumsSortMode", albumsSortMode).apply()
            }
            LaunchedEffect(customCreatedAlbums) {
                prefs.edit().putString("customCreatedAlbums", customCreatedAlbums.joinToString("\n")).apply()
            }
            LaunchedEffect(customAlbumOrder) {
                prefs.edit().putString("customAlbumOrder", customAlbumOrder.joinToString("\n")).apply()
            }
            LaunchedEffect(moreAlbumsAdded) {
                prefs.edit().putString("moreAlbumsAdded", moreAlbumsAdded.joinToString("\n")).apply()
            }
            LaunchedEffect(moreAlbumsExcluded) {
                prefs.edit().putString("moreAlbumsExcluded", moreAlbumsExcluded.joinToString("\n")).apply()
            }
            LaunchedEffect(pinnedAlbumKeys) {
                prefs.edit().putString("pinnedAlbumKeys", pinnedAlbumKeys.take(4).joinToString("\n")).apply()
            }
            LaunchedEffect(featuredMainAlbumKeys) {
                prefs.edit().putString("featuredMainAlbumKeys", featuredMainAlbumKeys.joinToString("\n")).apply()
            }
            LaunchedEffect(deletedAlbumKeys) {
                prefs.edit().putString("deletedAlbumKeys", deletedAlbumKeys.joinToString("\n")).apply()
            }
            LaunchedEffect(renamedAlbums) {
                prefs.edit().putString("renamedAlbums", renamedAlbums.entries.joinToString("\n") { "${it.key}\t${it.value}" }).apply()
            }
            LaunchedEffect(customAlbumCovers) {
                prefs.edit().putString("customAlbumCovers", customAlbumCovers.entries.joinToString("\n") { "${it.key}\t${it.value}" }).apply()
            }
            LaunchedEffect(settingBestPhoto) { prefs.edit().putBoolean("settingBestPhoto", settingBestPhoto).apply() }
            LaunchedEffect(settingOnThisDay) { prefs.edit().putBoolean("settingOnThisDay", settingOnThisDay).apply() }
            LaunchedEffect(settingConvertHeif) { prefs.edit().putBoolean("settingConvertHeif", settingConvertHeif).apply() }
        }
    }

    private fun deliver(chosen: List<Pick>) {
        if (chosen.isEmpty()) return
        val needDownload = chosen.any { p ->
            val f = p.cloud
            f != null && f.localPath?.let { File(it).isFile } != true
        }
        if (!needDownload) {
            finishDeliver(chosen)
            return
        }
        // Warn early if the Telegram session is not ready: cloud files cannot be fetched
        lifecycleScope.launch {
            if (runCatching { telegram.getCurrentUser() }.getOrNull() == null) {
                Toast.makeText(this@GalleryActivity, "Telegram is not connected yet. Open TeleDrive Gallery, wait for sync, then try again.", Toast.LENGTH_LONG).show()
            }
        }
        var cancelled = false
        var activeJob: kotlinx.coroutines.Job? = null
        var currentRemoteId: String? = null
        val rootLayout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val pad = (22 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(android.graphics.Color.parseColor("#141418"))
        }
        val titleView = android.widget.TextView(this).apply {
            text = "Preparing media..."
            setTextColor(android.graphics.Color.WHITE)
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        val subView = android.widget.TextView(this).apply {
            text = "0 / ${chosen.size}"
            setTextColor(android.graphics.Color.parseColor("#9A9AA3"))
            textSize = 13f
            setPadding(0, (6 * resources.displayMetrics.density).toInt(), 0, (14 * resources.displayMetrics.density).toInt())
        }
        val progressBar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = chosen.size.coerceAtLeast(1)
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#2C2C34"))
        }
        val cancelBtn = android.widget.TextView(this).apply {
            text = "Cancel"
            setTextColor(android.graphics.Color.parseColor("#FF453A"))
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.END
            setPadding(0, (18 * resources.displayMetrics.density).toInt(), 0, 0)
        }
        rootLayout.addView(titleView)
        rootLayout.addView(subView)
        rootLayout.addView(progressBar)
        rootLayout.addView(cancelBtn)

        val dlg = android.app.AlertDialog.Builder(this)
            .setView(rootLayout)
            .setCancelable(false)
            .create()

        cancelBtn.setOnClickListener {
            android.app.AlertDialog.Builder(this)
                .setTitle("Cancel preparing media?")
                .setMessage("Are you sure you want to stop preparing the selected files?")
                .setNegativeButton("Continue", null)
                .setPositiveButton("Yes, cancel") { _, _ ->
                    cancelled = true
                    // Cancel the active download job and the underlying TDLib download
                    runCatching { activeJob?.cancel() }
                    currentRemoteId?.let { rid ->
                        lifecycleScope.launch(Dispatchers.IO) {
                            runCatching {
                                val info = telegram.resolveFile(rid)
                                telegram.cancelFileDownload(info.fileId)
                            }
                        }
                    }
                    runCatching { dlg.dismiss() }
                }
                .show()
        }
        dlg.show()

        activeJob = lifecycleScope.launch {
            var done = 0
            for (p in chosen) {
                if (cancelled) return@launch
                val f = p.cloud
                if (f != null && f.localPath?.let { File(it).isFile } != true) {
                    val remoteId = f.remoteFileId
                    currentRemoteId = remoteId
                    if (!remoteId.isNullOrEmpty()) {
                        // Download straight into TDLib's internal cache (never into Download/TeleDrive
                        // so MediaStore never re-indexes picked cloud files as new "Today / On device" photos).
                        runCatching {
                            telegram.downloadDocument(remoteId).collect { ev ->
                                when (ev) {
                                    is TelegramDownloadEvent.Progress -> {
                                        val pct = if (ev.totalBytes > 0) {
                                            (ev.transferredBytes * 100 / ev.totalBytes).toInt().coerceIn(0, 100)
                                        } else 0
                                        progressBar.max = chosen.size * 100
                                        progressBar.progress = (done * 100) + pct
                                        subView.text = "$done / ${chosen.size}  ·  ${p.cloud?.name ?: ""}  $pct%"
                                    }
                                    is TelegramDownloadEvent.Completed -> {
                                        progressBar.max = chosen.size.coerceAtLeast(1)
                                        progressBar.progress = done + 1
                                    }
                                }
                            }
                        }
                        // Note: we deliberately do NOT call transfers.enqueueDownload(f.id) here.
                        // If the TDLib direct download didn't produce a local file, finishDeliver()
                        // safely falls back to the cloudocs streaming URI without saving to Downloads.
                    }
                }
                done++
                progressBar.max = chosen.size.coerceAtLeast(1)
                progressBar.progress = done
                subView.text = "$done / ${chosen.size}"
                currentRemoteId = null
            }
            if (!cancelled) {
                runCatching { dlg.dismiss() }
                finishDeliver(chosen)
            }
        }
    }

    private fun finishDeliver(chosen: List<Pick>) {
        if (chosen.isEmpty()) return
        lifecycleScope.launch(Dispatchers.IO) {
            val tempDir = sharedTempDir(this@GalleryActivity)
            val uris = chosen.mapNotNull { pick ->
                val cloud = pick.cloud?.let { c ->
                    runCatching { files.getFiles(listOf(c.id)).firstOrNull() }.getOrNull() ?: c
                }
                // A direct TDLib download may have finished after the DB row was last read:
                // resolve the remote file again so the ready local path is used.
                val cloudWithDownload = cloud?.let { c ->
                    if (c.localPath?.let { File(it).isFile } == true) c
                    else c.remoteFileId?.let { rid ->
                        runCatching { telegram.resolveFile(rid).localPath?.takeIf { File(it).isFile }?.let { c.copy(localPath = it) } }.getOrNull()
                    } ?: c
                }
                val localPath = cloudWithDownload?.localPath?.takeIf { File(it).isFile }
                if (cloud != null && localPath != null) {
                    val src = File(localPath)
                    val safeName = cloudWithDownload.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media_${cloudWithDownload.id}" }
                    val dst = File(tempDir, "${cloudWithDownload.id}_$safeName")
                    runCatching {
                        if (!dst.exists() || dst.length() != src.length()) {
                            src.copyTo(dst, overwrite = true)
                        }
                        dst.setLastModified(System.currentTimeMillis())
                        FileProvider.getUriForFile(this@GalleryActivity, "$packageName.fileprovider", dst)
                    }.getOrElse {
                        DocumentsContract.buildDocumentUri("$packageName.cloudocs", "f:${cloudWithDownload.id}")
                    }
                } else if (cloud != null) {
                    DocumentsContract.buildDocumentUri("$packageName.cloudocs", "f:${cloud.id}")
                } else {
                    pick.uri
                }
            }
            if (uris.isEmpty()) return@launch
            withContext(Dispatchers.Main) {
                val result = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                result.data = uris[0]
                result.clipData = ClipData.newRawUri("Gallery", uris[0]).apply {
                    uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                }
                setResult(RESULT_OK, result)
                pickerMode = false
                pickerMimeFilter = null
                picks.clear()
                finish()
            }
        }
    }

    private suspend fun runSync() {
        cloudStatus = "syncing…"
        cloudStatus = withContext(Dispatchers.IO) {
            runCatching { sync.syncOnStart() }
        }.fold({ "" }, { "sync error: ${it.message ?: it::class.simpleName}" })
    }

    private fun openCloud(file: DriveFile, send: Boolean) {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val net = cm?.activeNetwork
        val caps = net?.let { cm.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (!online && file.localPath == null) {
            Toast.makeText(this@GalleryActivity, "No internet connection", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            Toast.makeText(this@GalleryActivity, "Downloading…", Toast.LENGTH_SHORT).show()
            var path = file.localPath?.takeIf { File(it).isFile }
            if (path == null) {
                transfers.enqueueDownload(file.id)
                path = withTimeoutOrNull(300_000) {
                    files.observeFile(file.id)
                        .mapNotNull { f -> f?.localPath?.takeIf { File(it).isFile } }.first()
                }
            }
            if (path == null) {
                Toast.makeText(this@GalleryActivity, "Download didn't finish", Toast.LENGTH_LONG).show()
                return@launch
            }
            runCatching {
                val safePath = path ?: return@runCatching
                val uri = FileProvider.getUriForFile(
                    this@GalleryActivity, "$packageName.fileprovider", File(safePath)
                )
                val video = file.category == FileCategory.VIDEO
                if (send) share(this@GalleryActivity, uri, video) else startActivity(
                    Intent(this@GalleryActivity, ViewerActivity::class.java)
                        .setDataAndType(uri, if (video) "video/*" else "image/*")
                )
            }.onFailure {
                Toast.makeText(this@GalleryActivity, "Couldn't open this file", Toast.LENGTH_LONG).show()
            }
        }
    }
}

private val LocalCloudThumb = staticCompositionLocalOf<suspend (DriveFile) -> ByteArray?> { { null } }
private val LocalCloudOpen = staticCompositionLocalOf<(DriveFile, Boolean) -> Unit> { { _, _ -> } }
private val LocalCloudFolderPath = staticCompositionLocalOf<suspend (String) -> List<String>> { { emptyList() } }
private var columns by mutableIntStateOf(4)
private var cloudStatus by mutableStateOf("")
private var cloudCount by mutableIntStateOf(0)
private var onResync: () -> Unit = {}
private var signedIn by mutableStateOf(false)
private val decoding = Semaphore(4)
private val thumbs = object : LruCache<Uri, ImageBitmap>((Runtime.getRuntime().maxMemory() / 8).coerceIn(4L * 1024L * 1024L, 64L * 1024L * 1024L).toInt()) {
    override fun sizeOf(key: Uri, value: ImageBitmap) = value.width * value.height * 4
}

private fun load(context: Context): List<Media> {
    val files = MediaStore.Files.getContentUri("external")
    val columns = arrayOf(
        "_id", "media_type", "date_modified", "duration", "bucket_display_name",
        "_display_name", "_size", "width", "height", "_data", "date_added"
    )
    val list = mutableListOf<Media>()
    context.contentResolver.query(
        files, columns, "media_type IN (1,3) AND _data NOT LIKE '%/.%'" +
            if (Build.VERSION.SDK_INT >= 30) " AND is_trashed = 0 AND is_pending = 0" else "", null, "date_modified DESC"
    )?.use { c ->
        while (c.moveToNext()) {
            val video = c.getInt(1) == 3
            val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val modTime = c.getLong(2) * 1000L
            val addedTime = (c.getLong(10) * 1000L).takeIf { it > 0L } ?: modTime
            list += Media(
                ContentUris.withAppendedId(base, c.getLong(0)), video,
                modTime, c.getLong(3), c.getString(4) ?: "Other",
                c.getString(5).orEmpty(), c.getLong(6),
                w = c.getInt(7), h = c.getInt(8), path = c.getString(9).orEmpty(),
                dateAdded = addedTime
            )
        }
    }
    return list
}

private fun isAutoSpamAlbum(key: String, list: List<Media>): Boolean {
    val leaf = albumDisplayTitle(key).trim().lowercase()
    val parent = albumDisplaySubtitle(key, list)?.trim()?.lowercase().orEmpty()
    val exactSpam = setOf(
        "res", "assets", "src", "main", "drawable", "mipmap",
        "composerresources", "composeResources".lowercase(),
        "screens", "readme", "values", "layout", "xml", "raw",
        "color", "anim", "font", "menu", "navigation"
    )
    if (leaf in exactSpam) return true
    if (leaf.startsWith("mipmap-") || leaf.startsWith("drawable-") ||
        leaf.startsWith("values-") || leaf.startsWith("layout-") ||
        leaf.startsWith("res-")) return true
    if (parent in setOf("res", "assets", "src", "composerresources", "main")) return true
    return false
}

private fun isInMoreAlbums(key: String, list: List<Media>): Boolean {
    if (key in moreAlbumsExcluded) return false
    if (key in moreAlbumsAdded) return true
    return isAutoSpamAlbum(key, list)
}

private fun albumDisplayTitle(key: String): String = renamedAlbums[key] ?: key.substringBefore("\u0000")
private fun albumDisplaySubtitle(key: String, list: List<Media>): String? =
    key.substringAfter("\u0000", "").takeIf { it.isNotEmpty() }
        ?: list.firstNotNullOfOrNull { it.albumSubtitle }

private fun sortAlbumsList(
    albums: List<Pair<String, List<Media>>>,
    sortMode: String,
    customOrder: List<String>
): List<Pair<String, List<Media>>> = when (sortMode) {
    "Date created" -> albums.sortedByDescending { album ->
        val minDate: Long = album.second.map { it.dateAdded }.minOrNull() ?: 0L
        minDate
    }
    "Date modified" -> albums.sortedByDescending { album ->
        val maxDate: Long = album.second.map { it.time }.maxOrNull() ?: 0L
        maxDate
    }
    "Name" -> albums.sortedBy { "${albumDisplayTitle(it.first)} ${albumDisplaySubtitle(it.first, it.second).orEmpty()}".lowercase() }
    else -> {
        val indexMap = customOrder.withIndex().associate { it.value to it.index }
        albums.sortedBy { indexMap[it.first] ?: Int.MAX_VALUE }
    }
}

@Composable
private fun MiuiRoundedMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colorScheme = if (isLightTheme) {
        lightColorScheme(
            primary = MiuiBlue,
            background = Color(0xFFF5F5F7),
            surface = Color.White,
            surfaceVariant = Color(0xFFECECF0),
            onPrimary = Color.White,
            onBackground = Color(0xFF111114),
            onSurface = Color(0xFF111114),
            onSurfaceVariant = Color(0xFF6E6E73)
        )
    } else {
        darkColorScheme(
            primary = MiuiBlue,
            background = Color.Black,
            surface = Color(0xFF1C1C1E),
            surfaceVariant = Color(0xFF2C2C2E),
            onPrimary = Color.White,
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFF9A9AA3)
        )
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(22.dp))
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF202020), RoundedCornerShape(22.dp))
                .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Gallery(refresh: Int, cloud: List<DriveFile>, reload: () -> Unit) {
    val context = LocalContext.current
    val resolveFolderPath = LocalCloudFolderPath.current
    var local by remember { mutableStateOf(emptyList<Media>()) }
    var cloudFolderPaths by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    LaunchedEffect(cloud) {
        val ids = cloud.mapNotNull { it.folderId }.distinct()
        if (ids.isEmpty()) {
            cloudFolderPaths = emptyMap()
            return@LaunchedEffect
        }
        val missing = ids.filter { it !in cloudFolderPaths }
        if (missing.isNotEmpty()) {
            val resolved = withContext(Dispatchers.IO) {
                missing.associateWith { id ->
                    runCatching { resolveFolderPath(id) }.getOrDefault(emptyList())
                }
            }
            cloudFolderPaths = cloudFolderPaths + resolved
        }
    }
    SideEffect { cloudCount = cloud.size }
    val media by produceState(emptyList<Media>(), local, cloud, cloudFolderPaths, mediaFilter, sortByCapture, pickerMimeFilter, searchQuery, smartSearchFilter) {
        value = withContext(Dispatchers.Default) {
            val stored = cloud.filter { it.messageId != null && !it.isHidden && it.trashedAt == null }
            val localSizes = local.map { it.size }.toHashSet()
            val localPaths = local.map { it.path }.filter { it.isNotEmpty() }.toHashSet()
            val localNames = local.map { it.name.trim().lowercase() }.filter { it.isNotEmpty() }.toHashSet()
            val localNameSizes = local.map { it.name.trim().lowercase() to it.size }.toHashSet()
            val localShapes = local.filter { it.w > 0 }.groupBy({ it.w to it.h }, { it.time })
            val cloudSizes = stored.map { it.sizeBytes }.toHashSet()
            val cloudPaths = stored.mapNotNull { it.localPath }.toHashSet()
            val cloudNameSizes = stored.map { it.name.trim().lowercase() to it.sizeBytes }.toHashSet()
            val cloudShapes = stored.filter { (it.width ?: 0) > 0 && (it.height ?: 0) > 0 }
                .groupBy({ (it.width ?: 0) to (it.height ?: 0) }, { it.modifiedAt })
            fun onPhone(c: DriveFile): Boolean {
                val lowerName = c.name.trim().lowercase()
                return c.sizeBytes in localSizes ||
                    c.localPath in localPaths ||
                    (c.sizeBytes > 0 && (lowerName to c.sizeBytes) in localNameSizes) ||
                    (lowerName.isNotEmpty() && c.localPath?.contains("drive_uploads") == true && lowerName in localNames) ||
                    localShapes[(c.width ?: 0) to (c.height ?: 0)]?.any { kotlin.math.abs(it - c.modifiedAt) < 3000 } == true
            }
            val cloudByPath = stored.mapNotNull { f -> f.localPath?.let { it to f } }.toMap()
            val cloudByNameSize = stored
                .filter { it.sizeBytes > 0L }
                .groupBy { it.name.trim().lowercase() to it.sizeBytes }
            val cloudBySize = stored
                .filter { it.sizeBytes > 0L }
                .groupBy { it.sizeBytes }

            fun findMatchingCloud(m: Media): DriveFile? {
                cloudByPath[m.path]?.let { return it }
                val lowerName = m.name.trim().lowercase()
                if (m.size > 0L) {
                    cloudByNameSize[lowerName to m.size]?.firstOrNull()?.let { return it }
                    cloudBySize[m.size]?.firstOrNull()?.let { return it }
                }
                if (m.w > 0 && m.h > 0) {
                    stored.firstOrNull {
                        it.width == m.w && it.height == m.h &&
                            kotlin.math.abs(it.modifiedAt - m.time) < 3000
                    }?.let { return it }
                }
                return null
            }

            fun backedUp(m: Media): Boolean = findMatchingCloud(m) != null

            val distinctLocal = local.groupBy { Triple(it.size, it.w, it.h) }.flatMap { (key, copies) ->
                if (key.first > 0 && key.second > 0) copies.sortedBy { if (it.album == "Camera") 0 else 1 }.take(1)
                else copies
            }
            val phone = distinctLocal.map { m ->
                val matchedCloud = findMatchingCloud(m)
                val isDownloadedCopy = m.path.replace('\\', '/').lowercase().let { p ->
                    p.contains("/download/teledrive/") || p.contains("/downloads/teledrive/")
                }
                if (matchedCloud != null && isDownloadedCopy) {
                    val originalCreated = if (matchedCloud.createdAt > 0L) matchedCloud.createdAt else matchedCloud.modifiedAt
                    val originalModified = if (matchedCloud.modifiedAt > 0L) matchedCloud.modifiedAt else originalCreated
                    m.copy(
                        backedUp = true,
                        time = if (originalModified > 0L) originalModified else m.time,
                        dateAdded = if (originalCreated > 0L) originalCreated else m.dateAdded
                    )
                } else {
                    m.copy(backedUp = matchedCloud != null)
                }
            }
            val uuidRegex = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
            val cloudOnly = stored
                .filter { !onPhone(it) }
                .distinctBy { it.contentHash?.takeIf(String::isNotBlank) ?: "${it.name.trim().lowercase()}_${it.sizeBytes}" }

            // Canonical album name map from local phone albums so e.g. "camera" merges into "Camera"
            val canonicalAlbumNames = HashMap<String, String>()
            phone.forEach { m ->
                val key = m.album.trim().lowercase()
                if (key.isNotEmpty() && key !in canonicalAlbumNames) {
                    canonicalAlbumNames[key] = m.album.trim()
                }
            }

            // Build normalized path segments for each cloud item
            val cloudSegmentsById = HashMap<String, List<String>>(cloudOnly.size)
            val fullPathsByLeafLower = HashMap<String, MutableSet<String>>()
            cloudOnly.forEach { f ->
                val fromFolder = f.folderId?.let { cloudFolderPaths[it] }.orEmpty()
                val segs = if (fromFolder.isNotEmpty()) {
                    fromFolder.flatMap { it.replace('\\', '/').split('/') }
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && !uuidRegex.matches(it) }
                } else {
                    val rawPath = f.localPath.orEmpty().trim().replace('\\', '/').trim('/')
                    val lastSeg = rawPath.substringAfterLast('/').trim()
                    val isFileName = lastSeg.contains('.') && lastSeg.equals(f.name, ignoreCase = true)
                    val dirPath = if (isFileName) rawPath.substringBeforeLast('/', "").trim('/') else rawPath
                    dirPath.split('/').map { it.trim() }.filter { it.isNotEmpty() && !uuidRegex.matches(it) }
                }
                if (segs.isNotEmpty()) {
                    cloudSegmentsById[f.id] = segs
                    val leafLower = segs.last().lowercase()
                    val fullLower = segs.joinToString("/").lowercase()
                    fullPathsByLeafLower.getOrPut(leafLower) { HashSet() }.add(fullLower)
                }
            }

            val cloudMedia = cloudOnly.map { f ->
                val segs = cloudSegmentsById[f.id].orEmpty()
                val pair: Pair<String, String?> = if (segs.isNotEmpty()) {
                    val leaf = segs.last()
                    val leafLower = leaf.lowercase()
                    val distinctPathsForLeaf = fullPathsByLeafLower[leafLower]?.size ?: 1
                    val parent = if (segs.size >= 2) segs[segs.size - 2] else null
                    val mergedLeaf = canonicalAlbumNames[leafLower] ?: leaf
                    if (distinctPathsForLeaf > 1 && parent != null) {
                        // Separate by full path with simple 2-line parent subtitle
                        "$mergedLeaf\u0000$parent" to parent
                    } else {
                        mergedLeaf to null
                    }
                } else {
                    // Opsi A fallback when no path / folderId exists
                    val fallback = when {
                        f.name.startsWith("Screenshot_", ignoreCase = true) -> canonicalAlbumNames["screenshots"] ?: "Screenshots"
                        f.name.startsWith("IMG_", ignoreCase = true) ||
                            f.name.startsWith("VID_", ignoreCase = true) -> canonicalAlbumNames["camera"] ?: "Camera"
                        else -> "Cloud"
                    }
                    fallback to null
                }
                val created = if (f.createdAt > 0L) f.createdAt else f.modifiedAt
                val modified = if (f.modifiedAt > 0L) f.modifiedAt else created
                Media(
                    Uri.parse("cloud:${f.id}"), f.category == FileCategory.VIDEO, modified,
                    f.durationMs ?: 0, pair.first, f.name, f.sizeBytes, f,
                    dateAdded = created, albumSubtitle = pair.second
                )
            }
            (phone + cloudMedia).filter { item ->
                val mime = pickerMimeFilter
                val passMime = when {
                    mime == null || mime == "*/*" -> true
                    mime.startsWith("image/") || mime == "vnd.android.cursor.dir/image" -> !item.video
                    mime.startsWith("video/") || mime == "vnd.android.cursor.dir/video" -> item.video
                    else -> true
                }
                val passUserFilter = when (mediaFilter) {
                    "Photos" -> !item.video
                    "Videos" -> item.video
                    else -> true
                }
                val q = searchQuery.trim()
                val passSearch = q.isEmpty() || item.name.contains(q, ignoreCase = true) || albumDisplayTitle(item.album).contains(q, ignoreCase = true) || item.albumSubtitle?.contains(q, ignoreCase = true) == true
                val passSmart = when (smartSearchFilter) {
                    "Photos" -> !item.video
                    "Videos" -> item.video
                    "Favorites" -> item.cloud?.isFavorite == true
                    "Cloud" -> item.cloud != null
                    "On device" -> item.cloud == null
                    else -> true
                }
                passMime && passUserFilter && passSearch && passSmart
            }.let { list ->
                if (sortByCapture) list.sortedByDescending { it.time }
                else list.sortedByDescending { it.name }
            }
        }
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val photosGridState = rememberLazyGridState()
    LaunchedEffect(pagerState.currentPage) {
        if (showSearchDialog || searchQuery.isNotEmpty() || smartSearchFilter != "All") {
            showSearchDialog = false
            searchQuery = ""
            smartSearchFilter = "All"
        }
    }
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { reload() }
    LaunchedEffect(Unit) {
        permission.launch(
            if (Build.VERSION.SDK_INT >= 33) arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO
            ) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        )
    }
    LaunchedEffect(refresh) {
        local = withContext(Dispatchers.IO) {
            runCatching { load(context) }.getOrDefault(emptyList())
        }
    }
    BackHandler(
        enabled = showCustomSheet || showSearchDialog || picks.isNotEmpty() ||
            open != null || showMoreAlbumsScreen || showAllAlbumsScreen || pagerState.currentPage != 0
    ) {
        when {
            showCustomSheet -> showCustomSheet = false
            showSearchDialog -> { showSearchDialog = false; searchQuery = ""; smartSearchFilter = "All" }
            picks.isNotEmpty() -> picks.clear()
            open != null -> open = null
            showMoreAlbumsScreen -> showMoreAlbumsScreen = false
            showAllAlbumsScreen -> showAllAlbumsScreen = false
            pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
        }
    }

    val albums = remember(media, customCreatedAlbums, deletedAlbumKeys, permanentlyDeletedKeys) {
        val grouped = media.filter { m ->
            val k = m.cloud?.id?.let { "c:$it" } ?: "l:${m.uri}"
            m.album !in deletedAlbumKeys && k !in permanentlyDeletedKeys
        }.groupBy { it.album }.toMutableMap()
        customCreatedAlbums.forEach { name ->
            if (name !in deletedAlbumKeys && name !in grouped) grouped[name] = emptyList()
        }
        grouped
    }
    val moreAlbumEntries = remember(albums, albumsSortMode, customAlbumOrder, moreAlbumsAdded, moreAlbumsExcluded) {
        sortAlbumsList(
            albums.entries.filter { isInMoreAlbums(it.key, it.value) }.map { it.key to it.value },
            albumsSortMode,
            customAlbumOrder
        )
    }
    val moreAlbumKeys = remember(moreAlbumEntries) { moreAlbumEntries.map { it.first }.toHashSet() }
    val sortedAlbumEntries = remember(albums, albumsSortMode, customAlbumOrder, moreAlbumKeys) {
        sortAlbumsList(
            albums.entries.filter { it.key !in moreAlbumKeys }.map { it.key to it.value },
            albumsSortMode,
            customAlbumOrder
        )
    }
    val trashedKeys = remember(recentlyDeletedItems, permanentlyDeletedKeys) {
        (recentlyDeletedItems.map { it.key } + permanentlyDeletedKeys).toHashSet()
    }
    val visibleMedia = remember(media, moreAlbumKeys, trashedKeys, deletedAlbumKeys, searchQuery, smartSearchFilter) {
        media.filter { m ->
            val k = m.cloud?.id?.let { "c:$it" } ?: "l:${m.uri}"
            m.album !in moreAlbumKeys && m.album !in deletedAlbumKeys && k !in trashedKeys
        }
    }
    Box(
        Modifier.fillMaxSize().background(Background).systemBarsPadding()
    ) {
        val album = open
        if (album != null) Photos(
            when (album) {
                "All photos" -> visibleMedia
                "Videos" -> visibleMedia.filter { it.video }
                else -> albums[album].orEmpty()
            },
            album,
            onBack = { open = null }
        ) else {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = picks.isEmpty() && !pickerMode && !showAllAlbumsScreen && !showMoreAlbumsScreen,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                if (page == 0) Photos(visibleMedia, null, gridState = photosGridState)
                else Albums(
                    media = visibleMedia,
                    albums = albums,
                    sortedAlbums = sortedAlbumEntries,
                    open = { open = it },
                    onOpenAllAlbums = { showAllAlbumsScreen = true }
                )
            }

            AnimatedVisibility(
                visible = showAllAlbumsScreen,
                enter = slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it } +
                    fadeIn(tween(280, easing = FastOutSlowInEasing)),
                exit = slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { it } +
                    fadeOut(tween(240, easing = FastOutSlowInEasing))
            ) {
                MiuiAllAlbumsScreen(
                    albums = sortedAlbumEntries,
                    moreAlbumsCount = moreAlbumEntries.size,
                    sortMode = albumsSortMode,
                    onSortModeChange = { albumsSortMode = it },
                    onReorder = { newOrder -> customAlbumOrder = newOrder },
                    onBack = { showAllAlbumsScreen = false },
                    onOpenAlbum = { open = it },
                    onOpenMoreAlbums = { showMoreAlbumsScreen = true },
                    onMoveToMoreAlbums = { keys ->
                        moreAlbumsAdded = moreAlbumsAdded + keys
                        moreAlbumsExcluded = moreAlbumsExcluded - keys.toSet()
                        Toast.makeText(context, "Moved ${keys.size} album(s) to More albums", Toast.LENGTH_SHORT).show()
                    },
                    onCreateAlbum = { rawName ->
                        val cleaned = rawName.replace("\n", " ").trim()
                        if (cleaned.isNotEmpty()) {
                            val exists = albums.keys.any { it.equals(cleaned, ignoreCase = true) }
                            if (!exists) {
                                deletedAlbumKeys = deletedAlbumKeys - cleaned
                                customCreatedAlbums = customCreatedAlbums + cleaned
                                if (cleaned !in customAlbumOrder) {
                                    customAlbumOrder = customAlbumOrder + cleaned
                                }
                                Toast.makeText(context, "Created album \"$cleaned\"", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Album \"$cleaned\" already exists", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }

            AnimatedVisibility(
                visible = showMoreAlbumsScreen,
                enter = slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it } +
                    fadeIn(tween(280, easing = FastOutSlowInEasing)),
                exit = slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { it } +
                    fadeOut(tween(240, easing = FastOutSlowInEasing))
            ) {
                MiuiMoreAlbumsScreen(
                    albums = moreAlbumEntries,
                    onBack = { showMoreAlbumsScreen = false },
                    onOpenAlbum = { open = it },
                    onRestoreFromMoreAlbums = { keys ->
                        moreAlbumsExcluded = moreAlbumsExcluded + keys
                        moreAlbumsAdded = moreAlbumsAdded - keys.toSet()
                        Toast.makeText(context, "Removed ${keys.size} album(s) from More albums", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        // Bottom Floating Pill Tabs ala MIUI Gallery
        if (album == null && !showAllAlbumsScreen && picks.isEmpty()) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Card.compositeOver(if (appTheme == "Light") Color.White else Color(0xFF1A1A1A)))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(AppI18n.tr("photos") to 0, AppI18n.tr("albums") to 1).forEach { (name, page) ->
                    val selected = pagerState.currentPage == page
                    Row(
                        Modifier.clip(RoundedCornerShape(28.dp))
                            .background(if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { scope.launch { pagerState.animateScrollToPage(page) } }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (page == 0) Icons.Rounded.Photo else Icons.Rounded.PhotoLibrary,
                            contentDescription = name,
                            tint = if (selected) fg else Color.Gray,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            name,
                            color = if (selected) fg else Color.Gray,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        // Selection Mode Bottom Bar ala MIUI Gallery
        if (picks.isNotEmpty() && !pickerMode) {
            Surface(
                color = Color(0xFF161616),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MiuiBottomAction(Icons.Rounded.Share, AppI18n.tr("send")) {
                        picks.values.firstOrNull()?.let { share(context, it.uri, it.video) }
                    }
                    MiuiBottomAction(Icons.Rounded.AutoAwesome, AppI18n.tr("creativity")) {
                        activeCreativity = "Collage"
                    }
                    MiuiBottomAction(Icons.Rounded.AddCircleOutline, AppI18n.tr("add_to_album")) {
                        showAddToAlbumDialog = true
                    }
                    MiuiBottomAction(Icons.Rounded.DeleteOutline, AppI18n.tr("delete")) {
                        val toDelete = picks.values.toList()
                        if (toDelete.isNotEmpty()) {
                            pendingDeletePicks = toDelete
                        }
                    }
                }
            }
        } else {
            ShareBar(Modifier.align(Alignment.BottomCenter))
        }
    }

    if (showCustomSheet) {
        MiuiCustomAlbumsSheet(
            onDismiss = { showCustomSheet = false }
        )
    }

    albumActionTarget?.let { targetKey ->
        val isPinned = targetKey in pinnedAlbumKeys
        val isFeatured = targetKey in featuredMainAlbumKeys
        val displayTitle = albumDisplayTitle(targetKey)
        val isHidden = targetKey in moreAlbumKeys
        val targetItems = when (targetKey) {
            "All photos" -> visibleMedia
            "Videos" -> visibleMedia.filter { it.video }
            "Favorites" -> visibleMedia.filter { it.cloud?.isFavorite == true }
            else -> albums[targetKey].orEmpty()
        }
        AlertDialog(
            onDismissRequest = { albumActionTarget = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1C1C1E),
            title = { Text(displayTitle, color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable
                    fun actionRow(label: String, tint: Color = Color.White, onClick: () -> Unit) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A2A2D))
                                .clickable(onClick = onClick)
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = tint, fontSize = 14.sp)
                        }
                    }
                    actionRow(if (isPinned) "Unpin from Pinned" else "Pin to Pinned (max 4)") {
                        if (isPinned) {
                            pinnedAlbumKeys = pinnedAlbumKeys - targetKey
                            Toast.makeText(context, "Unpinned", Toast.LENGTH_SHORT).show()
                        } else if (pinnedAlbumKeys.size >= 4) {
                            Toast.makeText(context, "Pinned is full (max 4). Unpin one first.", Toast.LENGTH_SHORT).show()
                        } else {
                            pinnedAlbumKeys = pinnedAlbumKeys + targetKey
                            Toast.makeText(context, "Pinned", Toast.LENGTH_SHORT).show()
                        }
                        albumActionTarget = null
                    }
                    actionRow(if (isFeatured) "Remove from main Albums" else "Feature in main Albums") {
                        featuredMainAlbumKeys = if (isFeatured) featuredMainAlbumKeys - targetKey
                        else (listOf(targetKey) + featuredMainAlbumKeys).distinct()
                        Toast.makeText(context, if (isFeatured) "Removed from main tab" else "Featured on main tab", Toast.LENGTH_SHORT).show()
                        albumActionTarget = null
                    }
                    actionRow("Edit album name") {
                        albumActionTarget = null
                        albumRenameTarget = targetKey
                    }
                    actionRow("Change album cover") {
                        albumActionTarget = null
                        albumCoverPickerTarget = targetKey
                    }
                    actionRow(if (isHidden) "Unhide (move to All Albums)" else "Hide (move to More albums)") {
                        if (isHidden) {
                            moreAlbumsExcluded = moreAlbumsExcluded + targetKey
                            moreAlbumsAdded = moreAlbumsAdded - targetKey
                            Toast.makeText(context, "Moved back to All Albums", Toast.LENGTH_SHORT).show()
                        } else {
                            moreAlbumsAdded = moreAlbumsAdded + targetKey
                            moreAlbumsExcluded = moreAlbumsExcluded - targetKey
                            Toast.makeText(context, "Hidden in More albums", Toast.LENGTH_SHORT).show()
                        }
                        albumActionTarget = null
                    }
                    actionRow("Delete album (${targetItems.size})", tint = Color(0xFFFF453A)) {
                        confirmDeleteAlbumTarget = targetKey
                        albumActionTarget = null
                    }
                }
            },
            confirmButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { albumActionTarget = null }) {
                    Text("Close", color = Color.Gray)
                }
            }
        )
    }


    confirmDeleteAlbumTarget?.let { targetKey ->
        val itemsToDelete = when (targetKey) {
            "All photos" -> visibleMedia
            "Videos" -> visibleMedia.filter { it.video }
            "Favorites" -> visibleMedia.filter { it.cloud?.isFavorite == true }
            else -> visibleMedia.filter { it.album == targetKey }
        }
        AlertDialog(
            onDismissRequest = { confirmDeleteAlbumTarget = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1C1C1E),
            title = { Text(AppI18n.tr("delete_album_q"), color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                Text(
                    "Delete \"${albumDisplayTitle(targetKey)}\" and move its ${itemsToDelete.size} item(s) to Recently deleted? Items will be kept for 30 days before permanent deletion.",
                    color = Color(0xFFB0B0B8),
                    fontSize = 14.sp
                )
            },
            dismissButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { confirmDeleteAlbumTarget = null }) {
                    Text(AppI18n.tr("cancel"), color = Color.White)
                }
            },
            confirmButton = {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        itemsToDelete.forEach { m ->
                            addToRecentlyDeleted(
                                context = context,
                                cloudId = m.cloud?.id,
                                name = m.name,
                                sizeBytes = m.size,
                                isVideo = m.video,
                                localUri = if (m.cloud == null) m.uri.toString() else null
                            )
                        }
                        deletedAlbumKeys = deletedAlbumKeys + targetKey
                        customCreatedAlbums = customCreatedAlbums.filterNot { it.equals(targetKey, ignoreCase = true) }
                        customAlbumOrder = customAlbumOrder.filterNot { it.equals(targetKey, ignoreCase = true) }
                        pinnedAlbumKeys = pinnedAlbumKeys - targetKey
                        featuredMainAlbumKeys = featuredMainAlbumKeys - targetKey
                        moreAlbumsAdded = moreAlbumsAdded - targetKey
                        moreAlbumsExcluded = moreAlbumsExcluded + targetKey
                        if (open == targetKey) open = null
                        Toast.makeText(context, "Deleted album \"${albumDisplayTitle(targetKey)}\" (${itemsToDelete.size} item(s) moved to Recently deleted)", Toast.LENGTH_SHORT).show()
                        confirmDeleteAlbumTarget = null
                    }
                ) {
                    Text(AppI18n.tr("delete"), color = Color(0xFFFF453A), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    pendingDeletePicks?.let { targetList ->
        val viewLocal = androidx.compose.ui.platform.LocalView.current
        val hasLocal = targetList.any { it.cloud == null || it.cloud.localPath?.let { p -> File(p).isFile } == true }
        val hasCloud = targetList.any { it.cloud != null }
        AlertDialog(
            onDismissRequest = { pendingDeletePicks = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = Color(0xFF1C1C1E),
            title = {
                Text(
                    text = if (targetList.size == 1) "Delete item" else "Delete ${targetList.size} items",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose where to delete the selected media:",
                        color = Color(0xFFB0B0B8),
                        fontSize = 13.sp
                    )
                    if (hasLocal) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF28282E))
                                .clickable {
                                    DriveHaptics.tap(viewLocal)
                                    pendingDeletePicks = null
                                    confirmDeleteScope = targetList to GalleryDeleteScope.LOCAL_ONLY
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text("Delete from device only", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    if (hasCloud) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF28282E))
                                .clickable {
                                    DriveHaptics.tap(viewLocal)
                                    pendingDeletePicks = null
                                    confirmDeleteScope = targetList to GalleryDeleteScope.CLOUD_ONLY
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Column {
                                Text("Delete from cloud only", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "Local copy stays on device and won't auto-backup again",
                                    color = Color(0xFF8E8E98),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    if (hasLocal && hasCloud) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF332022))
                                .clickable {
                                    DriveHaptics.tap(viewLocal)
                                    pendingDeletePicks = null
                                    confirmDeleteScope = targetList to GalleryDeleteScope.BOTH
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text("Delete from both (device & cloud)", color = Color(0xFFFF453A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingDeletePicks = null }) {
                    Text(AppI18n.tr("cancel"), color = Color.White)
                }
            }
        )
    }

    confirmDeleteScope?.let { (targetList, scope) ->
        val scopeLabel = when (scope) {
            GalleryDeleteScope.LOCAL_ONLY -> "from device only"
            GalleryDeleteScope.CLOUD_ONLY -> "from cloud only"
            GalleryDeleteScope.BOTH -> "from both device and cloud"
        }
        AlertDialog(
            onDismissRequest = { confirmDeleteScope = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = Color(0xFF1C1C1E),
            title = {
                Text(
                    text = "Confirm delete",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "Delete ${targetList.size} item(s) $scopeLabel?" +
                        if (scope == GalleryDeleteScope.CLOUD_ONLY) " Local copies will be skipped by auto-backup." else "",
                    color = Color(0xFFB0B0B8),
                    fontSize = 14.sp
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteScope = null }) {
                    Text(AppI18n.tr("cancel"), color = Color.White)
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF453A),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        DriveHaptics.deleteWarning(context)
                        val newSkip = skipBackupKeys.toMutableSet()
                        targetList.forEach { pick ->
                            val c = pick.cloud
                            when (scope) {
                                GalleryDeleteScope.LOCAL_ONLY -> {
                                    if (c == null) {
                                        addToRecentlyDeleted(
                                            context = context,
                                            cloudId = null,
                                            name = pick.uri.lastPathSegment.orEmpty(),
                                            sizeBytes = 0L,
                                            isVideo = pick.video,
                                            localUri = pick.uri.toString()
                                        )
                                    } else {
                                        c.localPath?.let { p ->
                                            runCatching { File(p).delete() }
                                        }
                                    }
                                }
                                GalleryDeleteScope.CLOUD_ONLY -> {
                                    if (c != null) {
                                        c.localPath?.let { p -> newSkip.add(p) }
                                        newSkip.add(pick.uri.toString())
                                        addToRecentlyDeleted(
                                            context = context,
                                            cloudId = c.id,
                                            name = c.name,
                                            sizeBytes = c.sizeBytes,
                                            isVideo = pick.video,
                                            localUri = null
                                        )
                                    }
                                }
                                GalleryDeleteScope.BOTH -> {
                                    c?.localPath?.let { p -> runCatching { File(p).delete() } }
                                    addToRecentlyDeleted(
                                        context = context,
                                        cloudId = c?.id,
                                        name = c?.name ?: pick.uri.lastPathSegment.orEmpty(),
                                        sizeBytes = c?.sizeBytes ?: 0L,
                                        isVideo = pick.video,
                                        localUri = if (c == null) pick.uri.toString() else null
                                    )
                                }
                            }
                        }
                        if (newSkip != skipBackupKeys) {
                            skipBackupKeys = newSkip
                            saveSkipBackupKeys(context, newSkip)
                        }
                        picks.clear()
                        confirmDeleteScope = null
                        Toast.makeText(context, "Deleted ${targetList.size} item(s) $scopeLabel", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Delete", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    albumRenameTarget?.let { targetKey ->
        var text by remember(targetKey) { mutableStateOf(albumDisplayTitle(targetKey)) }
        AlertDialog(
            onDismissRequest = { albumRenameTarget = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1C1C1E),
            title = { Text("Edit album name", color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color.White,
                        focusedBorderColor = Color.White.copy(alpha = 0.85f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        focusedContainerColor = Color(0xFF28282B),
                        unfocusedContainerColor = Color(0xFF28282B)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        val cleaned = text.trim()
                        if (cleaned.isNotEmpty()) {
                            renamedAlbums = renamedAlbums + (targetKey to cleaned)
                            Toast.makeText(context, "Album renamed", Toast.LENGTH_SHORT).show()
                        }
                        albumRenameTarget = null
                    }
                ) { Text(AppI18n.tr("save"), color = MiuiBlue, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { albumRenameTarget = null }) {
                    Text(AppI18n.tr("cancel"), color = Color.Gray)
                }
            }
        )
    }

    albumCoverPickerTarget?.let { targetKey ->
        val list = when (targetKey) {
            "All photos" -> visibleMedia
            "Videos" -> visibleMedia.filter { it.video }
            "Favorites" -> visibleMedia.filter { it.cloud?.isFavorite == true }
            else -> albums[targetKey].orEmpty()
        }.take(60)
        AlertDialog(
            onDismissRequest = { albumCoverPickerTarget = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1C1C1E),
            title = { Text("Choose album cover", color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                if (list.isEmpty()) {
                    Text("No photos in this album yet.", color = Color.Gray, fontSize = 14.sp)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(max = 320.dp)
                    ) {
                        items(list, key = { it.uri.toString() }) { m ->
                            Tile(
                                m,
                                Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                    customAlbumCovers = customAlbumCovers + (targetKey to m.uri.toString())
                                    Toast.makeText(context, "Album cover updated", Toast.LENGTH_SHORT).show()
                                    albumCoverPickerTarget = null
                                },
                                clickable = false
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { albumCoverPickerTarget = null }) {
                    Text("Close", color = Color.Gray)
                }
            }
        )
    }

    if (showAddToAlbumDialog) {
        val availableNames = sortedAlbumEntries.map { it.first }
        AlertDialog(
            onDismissRequest = { showAddToAlbumDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1C1C1E),
            title = { Text("Add to album", color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableNames.take(12).forEach { albumKey ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A2A2D))
                                .clickable {
                                    picks.clear()
                                    showAddToAlbumDialog = false
                                    Toast.makeText(context, "Added to ${albumDisplayTitle(albumKey)}", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(albumDisplayTitle(albumKey), color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { showAddToAlbumDialog = false }) {
                    Text(AppI18n.tr("cancel"), color = Color.Gray)
                }
            }
        )
    }
}

@Composable
private fun MiuiBottomAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
    }
}

@Composable
private fun Photos(media: List<Media>, title: String?, onBack: (() -> Unit)? = null, gridState: LazyGridState? = null) {
    val context = LocalContext.current
    var showSortMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val sortedMedia = remember(media, title, albumInnerSortMode, albumInnerSortAsc) {
        if (title == null) media
        else {
            val base = when (albumInnerSortMode) {
                "Date added" -> if (albumInnerSortAsc) media.sortedBy { it.dateAdded } else media.sortedByDescending { it.dateAdded }
                "Filename" -> if (albumInnerSortAsc) media.sortedBy { it.name.lowercase() } else media.sortedByDescending { it.name.lowercase() }
                "File size" -> if (albumInnerSortAsc) media.sortedBy { it.size } else media.sortedByDescending { it.size }
                else -> if (albumInnerSortAsc) media.sortedBy { it.time } else media.sortedByDescending { it.time }
            }
            base
        }
    }
    SideEffect { viewerQueue = sortedMedia.map { Pick(it.uri, it.video, it.cloud, it.backedUp) } }

    val datesHidden = title != null && title in hideDatesInAlbums
    val currentLangKey = AppI18n.langCode
    val days by produceState(emptyMap<String, List<Media>>(), sortedMedia, datesHidden, albumInnerSortMode, albumInnerSortAsc, currentLangKey) {
        value = withContext(Dispatchers.Default) {
            if (datesHidden || (title != null && (albumInnerSortMode == "Filename" || albumInnerSortMode == "File size"))) {
                mapOf("" to sortedMedia)
            } else {
                sortedMedia.groupBy {
                    val t = if (albumInnerSortMode == "Date added") it.dateAdded else it.time
                    when {
                        DateUtils.isToday(t) -> AppI18n.tr("today")
                        DateUtils.isToday(t + DateUtils.DAY_IN_MILLIS) -> AppI18n.tr("yesterday")
                        else -> DateUtils.formatDateTime(context, t, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR)
                    }
                }
            }
        }
    }
    val effectiveGridState = gridState ?: rememberLazyGridState()
    LazyVerticalGrid(
        GridCells.Fixed(columns),
        state = effectiveGridState,
        modifier = Modifier.fillMaxSize().pinchColumns(),
        contentPadding = PaddingValues(bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalArrangement = Arrangement.spacedBy(1.5.dp)
    ) {
        item(span = Full) {
            if (picks.isNotEmpty() && !pickerMode) {
                // Header Selection Mode ala MIUI
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { picks.clear() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = fg)
                    }
                    Text(
                        String.format(java.util.Locale.getDefault(), AppI18n.tr("items_selected"), picks.size),
                        color = fg,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                    IconButton(onClick = {
                        if (picks.size == media.size) picks.clear()
                        else media.forEach { if (it.uri !in picks) togglePick(Pick(it.uri, it.video, it.cloud)) }
                    }) {
                        Icon(Icons.Rounded.Checklist, contentDescription = "Pilih Semua", tint = MiuiBlue)
                    }
                }
            } else if (title != null) {
                var showInnerAlbumMenu by remember(title) { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = fg)
                        }
                    }
                    Text(
                        albumDisplayTitle(title),
                        color = fg,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                    Box {
                        IconButton(onClick = { showInnerAlbumMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Album options", tint = fg)
                        }
                        MiuiRoundedMenu(
                            expanded = showInnerAlbumMenu,
                            onDismissRequest = { showInnerAlbumMenu = false }
                        ) {
                            val isPinnedHere = title in pinnedAlbumKeys
                            val datesHiddenHere = title in hideDatesInAlbums
                            DropdownMenuItem(
                                text = { Text(if (isPinnedHere) "Unpin" else "Pin", color = Color.White) },
                                onClick = {
                                    showInnerAlbumMenu = false
                                    albumActionTarget = title
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit album name", color = Color.White) },
                                onClick = {
                                    showInnerAlbumMenu = false
                                    albumRenameTarget = title
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Change album cover", color = Color.White) },
                                onClick = {
                                    showInnerAlbumMenu = false
                                    albumCoverPickerTarget = title
                                }
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                            listOf("Date added", "Capture date", "Filename", "File size").forEach { sMode ->
                                val active = albumInnerSortMode == sMode
                                val arrow = if (active) (if (albumInnerSortAsc) " ↑" else " ↓") else ""
                                DropdownMenuItem(
                                    text = { Text("Sort: $sMode$arrow", color = if (active) MiuiBlue else Color.White) },
                                    onClick = {
                                        if (albumInnerSortMode == sMode) albumInnerSortAsc = !albumInnerSortAsc
                                        else { albumInnerSortMode = sMode; albumInnerSortAsc = false }
                                        showInnerAlbumMenu = false
                                    }
                                )
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                            DropdownMenuItem(
                                text = { Text("Move to \"Other albums\"", color = Color.White) },
                                onClick = {
                                    moreAlbumsAdded = moreAlbumsAdded + title
                                    moreAlbumsExcluded = moreAlbumsExcluded - title
                                    showInnerAlbumMenu = false
                                    Toast.makeText(context, "Moved to Other albums", Toast.LENGTH_SHORT).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (datesHiddenHere) "Show dates" else "Hide dates", color = Color.White) },
                                onClick = {
                                    hideDatesInAlbums = if (datesHiddenHere) hideDatesInAlbums - title else hideDatesInAlbums + title
                                    showInnerAlbumMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Hide", color = Color.White) },
                                onClick = {
                                    showInnerAlbumMenu = false
                                    albumActionTarget = title
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete album", color = Color(0xFFFF453A)) },
                                onClick = {
                                    showInnerAlbumMenu = false
                                    confirmDeleteAlbumTarget = title
                                }
                            )
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth()) {
                    // Top action bar (Drive switcher on left, Search/Sort/More on right)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DriveModeSwitcherButton(
                            onOpenDrive = { showDriveMode = true },
                            containerColor = fg.copy(alpha = 0.12f),
                            contentColor = fg
                        )
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { if (showSearchDialog) { searchQuery = ""; smartSearchFilter = "All" }; showSearchDialog = !showSearchDialog }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = fg)
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Sort & Filter", tint = fg)
                            }
                            MiuiRoundedMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("sort_by_capture"), color = if (sortByCapture) MiuiBlue else Color.White) },
                                    trailingIcon = { if (sortByCapture) Icon(Icons.Rounded.Check, null, tint = MiuiBlue) },
                                    onClick = { sortByCapture = true; showSortMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("sort_by_added"), color = if (!sortByCapture) MiuiBlue else Color.White) },
                                    trailingIcon = { if (!sortByCapture) Icon(Icons.Rounded.Check, null, tint = MiuiBlue) },
                                    onClick = { sortByCapture = false; showSortMenu = false }
                                )
                                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                                DropdownMenuItem(
                                    text = { Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("view_mode_cols"), columns), color = Color.White) },
                                    onClick = { columns = if (columns == 4) 3 else if (columns == 3) 5 else 4; showSortMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("filter_prefix"), when (mediaFilter) { "All" -> AppI18n.tr("filter_all"); "Photos" -> AppI18n.tr("photos"); "Videos" -> AppI18n.tr("videos"); else -> mediaFilter }), color = Color.White) },
                                    onClick = {
                                        mediaFilter = when (mediaFilter) {
                                            "All" -> "Photos"
                                            "Photos" -> "Videos"
                                            else -> "All"
                                        }
                                        showSortMenu = false
                                    }
                                )
                            }
                        }

                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = fg)
                            }
                            MiuiRoundedMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("free_up_space"), color = Color.White) },
                                    onClick = {
                                        showMoreMenu = false
                                        onFreeUpSpace()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("recently_deleted_items"), color = Color.White) },
                                    onClick = {
                                        showMoreMenu = false
                                        showRecentlyDeleted = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("settings"), color = Color.White) },
                                    onClick = {
                                        showMoreMenu = false
                                        showSettingsScreen = true
                                    }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showSearchDialog,
                        enter = expandVertically(tween(300, easing = FastOutSlowInEasing)) + fadeIn(tween(250)),
                        exit = shrinkVertically(tween(250, easing = FastOutSlowInEasing)) + fadeOut(tween(200))
                    ) {
                      Column(Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(AppI18n.tr("search_photos_albums"), color = Color.White.copy(alpha = 0.55f)) },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.White)
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Color.White,
                                focusedBorderColor = Color.White.copy(alpha = 0.85f),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                                focusedContainerColor = Color(0xFF1A1A1C),
                                unfocusedContainerColor = Color(0xFF1A1A1C)
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("All", "Photos", "Videos", "Favorites", "Cloud", "On device").forEach { chip ->
                                val active = smartSearchFilter == chip
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (active) MiuiBlue else Color(0xFF242426))
                                        .clickable { smartSearchFilter = chip }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        when (chip) {
                                            "All" -> AppI18n.tr("filter_all")
                                            "Photos" -> AppI18n.tr("filter_photos")
                                            "Videos" -> AppI18n.tr("filter_videos")
                                            "Favorites" -> AppI18n.tr("filter_favorites")
                                            "Cloud" -> AppI18n.tr("filter_cloud")
                                            "On device" -> AppI18n.tr("filter_on_device")
                                            else -> chip
                                        },
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (smartSearchFilter != "All" || searchQuery.isNotBlank()) {
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF3A1F21))
                                        .clickable {
                                            smartSearchFilter = "All"
                                            searchQuery = ""
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(AppI18n.tr("reset"), color = Color(0xFFFF6961), fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                }
                            }
                        }
                      }
                    }
                    Text(
                        AppI18n.tr("photos"),
                        color = fg,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Light,
                        modifier = Modifier.padding(start = 24.dp, top = 4.dp, bottom = 20.dp)
                    )
                    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val videos = media.count { it.video }
                        Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("photos_and_videos"), media.size - videos, videos), color = fg, fontSize = 14.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (signedIn) "TeleDrive Cloud: $cloudCount ${AppI18n.tr("files_word")}" else AppI18n.tr("keep_safe"),
                                color = fg.copy(alpha = 0.6f),
                                fontSize = 13.sp
                            )
                            Text(
                                if (signedIn) (if (cloudStatus.isNotEmpty()) " · $cloudStatus" else " · ${AppI18n.tr("sync_now")} ›") else "${AppI18n.tr("turn_on")} ›",
                                color = MiuiBlue,
                                fontSize = 13.sp,
                                modifier = Modifier.clickable {
                                    if (signedIn) onResync()
                                    else runCatching { context.startActivity(Intent(context, MainActivity::class.java)) }
                                }.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        days.forEach { (day, items) ->
            item(span = Full) {
                Text(
                    day,
                    color = fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 10.dp)
                )
            }
            items(items, key = { it.uri.toString() }) { Tile(it, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun Tile(item: Media, modifier: Modifier = Modifier, clickable: Boolean = true) {
    val context = LocalContext.current
    val cloudThumb = LocalCloudThumb.current
    val bitmap by produceState<ImageBitmap?>(thumbs.get(item.uri), item.uri) {
        if (value == null) value = withContext(Dispatchers.IO) { decoding.withPermit {
            runCatching {
                val file = item.cloud
                if (file != null) cloudThumb(file)?.let { bytes ->
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                } else if (Build.VERSION.SDK_INT < 29) null else context.contentResolver.loadThumbnail(item.uri, Size(200, 200), null).asImageBitmap()
            }.getOrNull()?.also { thumbs.put(item.uri, it) }
        } }
    }
    Box(modifier.aspectRatio(1f).background(Card).then(if (!clickable) Modifier else Modifier.combinedClickable(onLongClick = { togglePick(Pick(item.uri, item.video, item.cloud)) }) {
        if (pickerMode && !pickerMultiple && picks.isEmpty()) onPick(listOf(Pick(item.uri, item.video, item.cloud)))
        else if (pickerMode || picks.isNotEmpty()) togglePick(Pick(item.uri, item.video, item.cloud))
        else if (item.cloud != null) runCatching {
            context.startActivity(
                Intent(context, ViewerActivity::class.java)
                    .putExtra("cloudId", item.cloud.id)
                    .setType(if (item.video) "video/*" else "image/*")
            )
        } else runCatching {
            context.startActivity(
                Intent(context, ViewerActivity::class.java)
                    .setDataAndType(item.uri, if (item.video) "video/*" else "image/*")
            )
        }
    })) {
        bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (clickable && item.uri in picks) Box(
            Modifier.fillMaxSize().background(Color(0x400D84FF))
        ) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp)
                    .clip(CircleShape)
                    .background(MiuiBlue),
                contentAlignment = Alignment.Center
            ) {
                Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        } else if (clickable && (pickerMode && pickerMultiple || picks.isNotEmpty())) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .background(Color.Black.copy(alpha = 0.25f))
            )
        }
        if (item.cloud != null || item.backedUp) Text("☁", color = Color.White, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp))
        if (item.video && clickable) Text(
            "▷ " + DateUtils.formatElapsedTime(item.duration / 1000),
            color = Color.White, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, color = fg, fontSize = 20.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 12.dp))
}

@Composable
private fun Albums(
    media: List<Media>,
    albums: Map<String, List<Media>>,
    sortedAlbums: List<Pair<String, List<Media>>>,
    open: (String) -> Unit,
    onOpenAllAlbums: () -> Unit
) {
    val context = LocalContext.current
    var showMoreMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val favoritesList = remember(media) {
        media.filter { it.cloud?.isFavorite == true }
    }
    fun resolveAlbumItems(key: String): List<Media> = when (key) {
        "All photos" -> media
        "Videos" -> media.filter { it.video }
        "Favorites" -> favoritesList
        else -> albums[key].orEmpty()
    }
    val pinned = remember(pinnedAlbumKeys, media, albums, favoritesList) {
        pinnedAlbumKeys.take(4).map { key -> key to resolveAlbumItems(key) }
    }
    LazyVerticalGrid(
        GridCells.Fixed(6),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = Full) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DriveModeSwitcherButton(
                        onOpenDrive = { showDriveMode = true },
                        containerColor = fg.copy(alpha = 0.12f),
                        contentColor = fg
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { if (showSearchDialog) { searchQuery = ""; smartSearchFilter = "All" }; showSearchDialog = !showSearchDialog }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = fg)
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = fg)
                        }
                        MiuiRoundedMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(AppI18n.tr("free_up_space"), color = Color.White) },
                                onClick = {
                                    showMoreMenu = false
                                    onFreeUpSpace()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(AppI18n.tr("recently_deleted_items"), color = Color.White) },
                                onClick = {
                                    showMoreMenu = false
                                    showRecentlyDeleted = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(AppI18n.tr("settings"), color = Color.White) },
                                onClick = {
                                    showMoreMenu = false
                                    showSettingsScreen = true
                                }
                            )
                        }
                    }
                }
                if (showSearchDialog) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search albums…", color = Color.White.copy(alpha = 0.55f)) },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.White)
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            focusedBorderColor = Color.White.copy(alpha = 0.85f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                            focusedContainerColor = Color(0xFF1A1A1C),
                            unfocusedContainerColor = Color(0xFF1A1A1C)
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                }
            }
        }
        if (showPinned) {
            item(span = Full) { Heading(AppI18n.tr("pinned")) }
            items(pinned, span = { GridItemSpan(3) }) { (name, list) ->
                val customCoverUri = customAlbumCovers[name]
                val coverItem = if (customCoverUri != null) list.firstOrNull { it.uri.toString() == customCoverUri } ?: list.firstOrNull() else list.firstOrNull()
                Row(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(Card)
                        .combinedClickable(
                            onClick = { open(name) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                albumActionTarget = name
                            }
                        )
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val thumb = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp))
                    coverItem?.let { Tile(it, thumb, false) } ?: Box(thumb.background(Color.White.copy(alpha = 0.05f)))
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(albumDisplayTitle(name), color = fg, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1)
                        Text("${list.size}", color = Color.Gray, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
                    }
                }
            }
        }
        if (showAlbumsSection) {
            item(span = Full) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenAllAlbums() }
                        .padding(start = 20.dp, end = 12.dp, top = 24.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        AppI18n.tr("albums"),
                        color = fg,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "View all albums",
                        tint = Color.Gray,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            val orderedForMain = if (featuredMainAlbumKeys.isNotEmpty()) {
                val chosen = featuredMainAlbumKeys.mapNotNull { k ->
                    if (k == "Favorites") k to favoritesList else albums[k]?.let { k to it }
                }
                val rest = sortedAlbums.filter { it.first !in featuredMainAlbumKeys }
                chosen + rest
            } else sortedAlbums
            val visibleAlbums = if (albumsPreviewCount <= 0) orderedForMain else orderedForMain.take(albumsPreviewCount)
            items(visibleAlbums, key = { it.first }, span = { GridItemSpan(2) }) { (name, list) ->
                val customCoverUri = customAlbumCovers[name]
                val first = if (customCoverUri != null) list.firstOrNull { it.uri.toString() == customCoverUri } ?: list.firstOrNull() else list.firstOrNull()
                Column(
                    Modifier.combinedClickable(
                        onClick = { open(name) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            albumActionTarget = name
                        }
                    )
                ) {
                    val coverMod = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Card)
                    if (first != null) {
                        Tile(first, coverMod, false)
                    } else {
                        Box(coverMod, contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = Color.Gray.copy(alpha = 0.6f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    val titleText = albumDisplayTitle(name)
                    val subtitleText = albumDisplaySubtitle(name, list)
                    Text(titleText, color = fg, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
                    if (subtitleText != null) {
                        Text(subtitleText, color = Color.Gray.copy(alpha = 0.85f), fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                    }
                    Text("${list.size}", color = Color.Gray, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
                }
            }
        }
        if (showMemories) {
            item(span = Full) { Heading(AppI18n.tr("memories")) }
            item(span = Full) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(AppI18n.tr("no_memories"), color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(AppI18n.tr("no_memories_sub"), color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
        if (showCreativity) {
            item(span = Full) { Heading(AppI18n.tr("creativity")) }
            item(span = Full) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card)) {
                    MiuiListRow(Icons.Rounded.GridView, AppI18n.tr("collage"), Color(0xFF90CAF9)) {
                        activeCreativity = "Collage"
                    }
                    MiuiListRow(Icons.Rounded.Movie, AppI18n.tr("video_editor"), Color(0xFFFFB74D)) {
                        activeCreativity = "Video editor"
                    }
                    MiuiListRow(Icons.Rounded.Videocam, AppI18n.tr("clip"), Color(0xFF9575CD)) {
                        activeCreativity = "Clip"
                    }
                }
            }
        }
        if (showMore) {
            item(span = Full) { Heading(AppI18n.tr("more")) }
            item(span = Full) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card)) {
                    MiuiListRow(Icons.Rounded.DeleteOutline, AppI18n.tr("recently_deleted"), Color.White.copy(alpha = 0.85f)) {
                        showRecentlyDeleted = true
                    }
                }
            }
        }
        item(span = Full) {
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Card)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(AppI18n.tr("temp_share_files"), color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                CleanButton()
                Spacer(Modifier.height(6.dp))
                val tempContext = LocalContext.current
                var tempBytes by remember { mutableStateOf(sharedTempSizeBytes(tempContext)) }
                val tempMb = remember(tempBytes) { String.format(java.util.Locale.US, "%.2f MB", tempBytes / (1024.0 * 1024.0)) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF23232A))
                        .clickable {
                            val removed = clearAllSharedTemp(tempContext)
                            tempBytes = sharedTempSizeBytes(tempContext)
                            Toast.makeText(tempContext, "Cleared $removed temp picker file(s)", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(AppI18n.tr("clear_picker_temp"), color = fg, fontSize = 12.sp)
                    Text(tempMb, color = Color(0xFF9A9AA3), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        item(span = Full) {
            Box(
                Modifier.fillMaxWidth().padding(top = 12.dp)
                    .clip(RoundedCornerShape(24.dp)).background(Card)
                    .clickable { showCustomSheet = true }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(AppI18n.tr("customize"), color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
        item(span = Full) {
            Text("© 2026 Azma Refanda TD Gallery", color = Color.Gray, fontSize = 12.sp,
                modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
private fun MiuiListRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = fg, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MiuiCustomAlbumsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { (context as ComponentActivity).getPreferences(Context.MODE_PRIVATE) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, null, tint = Color.White) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(AppI18n.tr("custom"), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(AppI18n.tr("custom_sub"), color = Color.Gray, fontSize = 12.sp)
                }
                IconButton(onClick = {
                    prefs.edit()
                        .putBoolean("showPinned", showPinned)
                        .putBoolean("showAlbumsSection", showAlbumsSection)
                        .putBoolean("showMemories", showMemories)
                        .putBoolean("showCreativity", showCreativity)
                        .putBoolean("showMore", showMore)
                        .apply()
                    onDismiss()
                }) { Icon(Icons.Rounded.Check, null, tint = Color.White) }
            }
            listOf(
                AppI18n.tr("pinned") to (showPinned to { v: Boolean -> showPinned = v }),
                AppI18n.tr("albums") to (showAlbumsSection to { v: Boolean -> showAlbumsSection = v }),
                AppI18n.tr("memories") to (showMemories to { v: Boolean -> showMemories = v }),
                AppI18n.tr("creativity") to (showCreativity to { v: Boolean -> showCreativity = v }),
                AppI18n.tr("more") to (showMore to { v: Boolean -> showMore = v })
            ).forEach { (title, pair) ->
                val (checked, setChecked) = pair
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF282828))
                        .clickable { setChecked(!checked) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DragHandle, null, tint = Color.Gray)
                    Spacer(Modifier.width(12.dp))
                    Text(title, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(22.dp).clip(CircleShape)
                            .background(if (checked) MiuiBlue else Color.Transparent)
                            .border(1.5.dp, if (checked) MiuiBlue else Color.Gray, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (checked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF282828))
                    .clickable {
                        showPinned = true; showAlbumsSection = true; showMemories = true; showCreativity = true; showMore = true
                    }.padding(14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text("Reset", color = MiuiBlue, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun MiuiSettingsScreen(onBack: () -> Unit, onOpenTeleDrive: () -> Unit) {
    // Only real, wired settings are shown below
    var showAlbumsCountDialog by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(ScreenBg)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp)
    ) {
        IconButton(onClick = onBack, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = fg)
        }
        Text(AppI18n.tr("gallery"), color = fg, fontSize = 32.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(start = 8.dp, bottom = 20.dp))

        // Header Backup TeleDrive (pengganti Google Photos)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SurfaceCard)
                .clickable(onClick = onOpenTeleDrive).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Cloud, contentDescription = null, tint = MiuiBlue, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (signedIn) AppI18n.tr("backup_on") else AppI18n.tr("backup_off"), color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(AppI18n.tr("backup_sub"), color = subFg, fontSize = 13.sp)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = subFg)
        }

        // Modern Theme Switcher Card (Dark / Light)
        Spacer(Modifier.height(20.dp))
        Text("Appearance", color = subFg, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(SurfaceCard)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isDarkSelected = !isLightTheme
            val isLightSelected = isLightTheme
            val activePillBg = if (isLightTheme) Color(0xFF111114) else Color.White
            val activePillFg = if (isLightTheme) Color.White else Color(0xFF111114)
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDarkSelected) activePillBg else Color.Transparent)
                    .clickable {
                        appTheme = "Dark"
                    }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DarkMode,
                    contentDescription = "Dark",
                    tint = if (isDarkSelected) activePillFg else subFg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Dark",
                    color = if (isDarkSelected) activePillFg else subFg,
                    fontSize = 14.sp,
                    fontWeight = if (isDarkSelected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isLightSelected) activePillBg else Color.Transparent)
                    .clickable {
                        appTheme = "Light"
                    }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LightMode,
                    contentDescription = "Light",
                    tint = if (isLightSelected) activePillFg else subFg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Light",
                    color = if (isLightSelected) activePillFg else subFg,
                    fontSize = 14.sp,
                    fontWeight = if (isLightSelected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(AppI18n.tr("gallery_picks"), color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        MiuiSwitchRow(AppI18n.tr("best_photo"), AppI18n.tr("best_photo_sub"), settingBestPhoto) { settingBestPhoto = it }
        MiuiSwitchRow(AppI18n.tr("on_this_day"), AppI18n.tr("on_this_day_sub"), settingOnThisDay) { settingOnThisDay = it }

        Spacer(Modifier.height(16.dp))
        Text(AppI18n.tr("send"), color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        MiuiSwitchRow(AppI18n.tr("convert_heif"), AppI18n.tr("convert_heif_sub"), settingConvertHeif) { settingConvertHeif = it }

        Spacer(Modifier.height(16.dp))
        Text(AppI18n.tr("browse"), color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .clickable { showAlbumsCountDialog = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(AppI18n.tr("albums_main_tab"), color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (albumsPreviewCount <= 0) AppI18n.tr("show_all_albums") else String.format(java.util.Locale.getDefault(), AppI18n.tr("show_n_albums"), albumsPreviewCount),
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            }
            Text(
                if (albumsPreviewCount <= 0) AppI18n.tr("filter_all") else "$albumsPreviewCount",
                color = MiuiBlue,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(end = 4.dp)
            )
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
        }


        val settingsContext = LocalContext.current
        remember { AppI18n.init(settingsContext); true }
        val langPrefs = remember { settingsContext.getSharedPreferences("teledrive_app_prefs", Context.MODE_PRIVATE) }
        var selectedLangCode by remember { mutableStateOf(langPrefs.getString("app_language_code", "en") ?: "en") }
        var showLanguageDialog by remember { mutableStateOf(false) }
        val languageOptions = listOf(
            "en" to "English",
            "id" to "Bahasa Indonesia",
            "ms" to "Bahasa Melayu",
            "es" to "Español",
            "pt" to "Português",
            "fr" to "Français",
            "de" to "Deutsch",
            "ru" to "Русский",
            "ar" to "العربية",
            "hi" to "हिन्दी",
            "ja" to "日本語",
            "ko" to "한국어",
            "zh" to "中文 (简体)",
            "tr" to "Türkçe"
        )
        val currentLangLabel = languageOptions.firstOrNull { it.first == selectedLangCode }?.second ?: "English"

        Spacer(Modifier.height(16.dp))
        Text(AppI18n.tr("general"), color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .clickable { showLanguageDialog = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Language, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(AppI18n.tr("language"), color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(currentLangLabel, color = Color.Gray, fontSize = 12.sp)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
        }
        if (showLanguageDialog) {
            AlertDialog(
                onDismissRequest = { showLanguageDialog = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = DialogBg,
                title = { Text(AppI18n.tr("language"), color = fg, fontWeight = FontWeight.Medium) },
                text = {
                    Column(
                        Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        languageOptions.forEach { (code, label) ->
                            val isSelected = code == selectedLangCode
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) (if (isLightTheme) Color(0xFFEAF3FF) else Color(0xFF2B2B34)) else Color.Transparent)
                                    .clickable {
                                        selectedLangCode = code
                                        AppI18n.setLanguage(settingsContext, code)
                                        showLanguageDialog = false
                                        android.widget.Toast.makeText(settingsContext, "Language: $label", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, color = if (isSelected) MiuiBlue else fg, fontSize = 15.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal)
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MiuiBlue, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLanguageDialog = false }) {
                        Text(AppI18n.tr("close"), color = fg)
                    }
                }
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(AppI18n.tr("about"), color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SurfaceCard)
                .clickable {
                    runCatching {
                        settingsContext.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/azmarefanda/TeleDrive-Gallery"))
                        )
                    }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Code, contentDescription = "GitHub", tint = fg, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("GitHub", color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("azmarefanda/TeleDrive-Gallery", color = Color.Gray, fontSize = 12.sp)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SurfaceCard)
                .clickable {
                    runCatching {
                        settingsContext.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/azdeebo"))
                        )
                    }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = "Instagram", tint = fg, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Instagram", color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("@azdeebo", color = Color.Gray, fontSize = 12.sp)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
        }
    }

    if (showAlbumsCountDialog) {
        var tempCount by remember { mutableIntStateOf(if (albumsPreviewCount <= 0) 0 else albumsPreviewCount) }
        AlertDialog(
            onDismissRequest = { showAlbumsCountDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = DialogBg,
            title = { Text(AppI18n.tr("albums_on_main_tab"), color = fg, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        AppI18n.tr("albums_on_main_tab_desc"),
                        color = Color.Gray,
                        fontSize = 13.sp
                    )
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF282828)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = {
                            tempCount = if (tempCount <= 0) 3 else (tempCount - 1).coerceAtLeast(1)
                        }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease", tint = Color.White)
                        }
                        Text(
                            if (tempCount <= 0) AppI18n.tr("filter_all") else "$tempCount",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(onClick = {
                            tempCount = if (tempCount <= 0) 3 else (tempCount + 1).coerceAtMost(30)
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase", tint = Color.White)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(3 to "3", 6 to "6", 9 to "9", 12 to "12", 0 to AppI18n.tr("filter_all")).forEach { (valCount, label) ->
                            val selected = tempCount == valCount
                            Box(
                                Modifier.weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) MiuiBlue else Color(0xFF282828))
                                    .clickable { tempCount = valCount }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        albumsPreviewCount = tempCount
                        showAlbumsCountDialog = false
                    }
                ) {
                    Text(AppI18n.tr("save"), color = MiuiBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = { showAlbumsCountDialog = false }
                ) {
                    Text(AppI18n.tr("cancel"), color = Color.Gray)
                }
            }
        )
    }
}

@Composable
private fun MiuiSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color.Gray, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MiuiBlue, checkedThumbColor = Color.White)
        )
    }
}

private fun Modifier.pinchColumns() = pointerInput(Unit) {
    awaitEachGesture {
        var zoom = 1f
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.size > 1) {
                zoom *= event.calculateZoom()
                event.changes.forEach { it.consume() }
                if (zoom > 1.25f) { columns = (columns - 1).coerceAtLeast(3); zoom = 1f }
                if (zoom < 0.8f) { columns = (columns + 1).coerceAtMost(7); zoom = 1f }
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
private fun MiuiRecentlyDeletedScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val items = recentlyDeletedItems
    var confirmEmptyAll by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<RecentlyDeletedItem?>(null) }

    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            if (items.isNotEmpty()) {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        confirmEmptyAll = true
                    }
                ) {
                    Text(AppI18n.tr("empty"), color = Color(0xFFFF453A), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text(
            AppI18n.tr("recently_deleted"),
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)
        )
        Text(
            AppI18n.tr("auto_removed_30"),
            color = Color.Gray,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 8.dp, bottom = 16.dp)
        )
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = Color.Gray.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(AppI18n.tr("no_recently_deleted"), color = Color.Gray, fontSize = 15.sp)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(1),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.key }) { item ->
                    val daysLeft = item.daysRemaining()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceCard)
                            .clickable {
                                val type = if (item.isVideo) "video/*" else "image/*"
                                val intent = Intent(context, ViewerActivity::class.java).apply {
                                    if (!item.cloudId.isNullOrBlank()) {
                                        putExtra("cloudId", item.cloudId).setType(type)
                                    } else if (!item.localUri.isNullOrBlank()) {
                                        setDataAndType(Uri.parse(item.localUri), type)
                                    }
                                }
                                runCatching { context.startActivity(intent) }
                                    .onFailure {
                                        Toast.makeText(context, "Unable to open preview", Toast.LENGTH_SHORT).show()
                                    }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val thumbUri = remember(item.key) {
                            when {
                                !item.cloudId.isNullOrBlank() -> Uri.parse("cloud:${item.cloudId}")
                                !item.localUri.isNullOrBlank() -> Uri.parse(item.localUri)
                                else -> null
                            }
                        }
                        if (thumbUri != null) {
                            Tile(
                                item = Media(
                                    uri = thumbUri,
                                    video = item.isVideo,
                                    time = item.deletedAt,
                                    duration = 0L,
                                    album = "",
                                    name = item.name,
                                    size = item.sizeBytes,
                                    cloud = viewerQueue.firstOrNull { it.cloud?.id == item.cloudId }?.cloud
                                ),
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
                                clickable = false
                            )
                        } else {
                            Icon(
                                if (item.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Photo,
                                contentDescription = null,
                                tint = Color.Gray,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name, color = Color.White, fontSize = 14.sp, maxLines = 1)
                            Text(
                                "$daysLeft day${if (daysLeft == 1) "" else "s"} left",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }
                        TextButton(
                            shape = RoundedCornerShape(12.dp),
                            onClick = {
                                val updated = recentlyDeletedItems.filter { it.key != item.key }
                                saveRecentlyDeleted(context, updated)
                                recentlyDeletedItems = updated
                                Toast.makeText(context, "Restored", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text(AppI18n.tr("restore"), color = MiuiBlue, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                itemToDelete = item
                            }
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete permanently", tint = Color(0xFFFF453A), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }

    if (confirmEmptyAll) {
        AlertDialog(
            onDismissRequest = { confirmEmptyAll = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1C1C1E),
            title = { Text(AppI18n.tr("empty_recently_deleted_q"), color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                Text(
                    "Permanently delete all ${items.size} item(s)? This action cannot be undone.",
                    color = Color(0xFFB0B0B8),
                    fontSize = 14.sp
                )
            },
            dismissButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { confirmEmptyAll = false }) {
                    Text(AppI18n.tr("cancel"), color = Color.White)
                }
            },
            confirmButton = {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val newPerm = permanentlyDeletedKeys + items.map { it.key }
                        permanentlyDeletedKeys = newPerm
                        savePermanentlyDeleted(context, newPerm)
                        val toDelete = items.mapNotNull { it.localUri?.takeIf { u -> u.isNotBlank() } }
                        scope.launch(Dispatchers.IO) {
                            toDelete.forEach { uriStr ->
                                runCatching { context.contentResolver.delete(Uri.parse(uriStr), null, null) }
                            }
                        }
                        saveRecentlyDeleted(context, emptyList())
                        recentlyDeletedItems = emptyList()
                        confirmEmptyAll = false
                        Toast.makeText(context, "Recently deleted emptied", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(AppI18n.tr("delete_all"), color = Color(0xFFFF453A), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    itemToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1C1C1E),
            title = { Text(AppI18n.tr("delete_permanently_q"), color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                Text(
                    "Permanently delete \"${target.name}\"? This action cannot be undone.",
                    color = Color(0xFFB0B0B8),
                    fontSize = 14.sp
                )
            },
            dismissButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { itemToDelete = null }) {
                    Text(AppI18n.tr("cancel"), color = Color.White)
                }
            },
            confirmButton = {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val newPerm = permanentlyDeletedKeys + target.key
                        permanentlyDeletedKeys = newPerm
                        savePermanentlyDeleted(context, newPerm)
                        target.localUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
                            scope.launch(Dispatchers.IO) {
                                runCatching { context.contentResolver.delete(Uri.parse(uriStr), null, null) }
                            }
                        }
                        val updated = recentlyDeletedItems.filter { it.key != target.key }
                        saveRecentlyDeleted(context, updated)
                        recentlyDeletedItems = updated
                        itemToDelete = null
                        Toast.makeText(context, "Deleted permanently", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(AppI18n.tr("delete"), color = Color(0xFFFF453A), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun MiuiCreativityScreen(mode: String, cloudFiles: List<DriveFile>, onBack: () -> Unit) {
    val context = LocalContext.current
    var selectedLayout by remember { mutableStateOf("2x2 Grid") }
    var clipDuration by remember { mutableStateOf("3s / photo") }
    var showPicker by remember { mutableStateOf(false) }
    val selectedMedia = remember { mutableStateListOf<Media>() }
    val layouts = listOf("2 Side-by-Side", "2x2 Grid", "1 Large + 2 Small")
    val durations = listOf("2s / photo", "3s / photo", "5s / photo")

    Column(
        Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(horizontal = 16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    AppI18n.tr("add_plus"),
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF242426))
                        .clickable { showPicker = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Save",
                    color = MiuiBlue,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        if (selectedMedia.isEmpty()) {
                            Toast.makeText(context, "Tap + Add to select photos/videos first", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Saved $mode (${selectedMedia.size} items)", Toast.LENGTH_SHORT).show()
                        }
                    }.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
        Text(
            mode,
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(start = 8.dp, bottom = 12.dp)
        )
        Box(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF141414)),
            contentAlignment = Alignment.Center
        ) {
            if (selectedMedia.isEmpty()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        when (mode) {
                            "Video editor" -> Icons.Rounded.Movie
                            "Clip" -> Icons.Rounded.Videocam
                            else -> Icons.Rounded.GridView
                        },
                        contentDescription = mode,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when (mode) {
                            "Video editor" -> "Video Editor Ready"
                            "Clip" -> "Slideshow Clip ($clipDuration)"
                            else -> "${AppI18n.tr("collage_layout_prefix")} " + when (selectedLayout) { "2 Side-by-Side" -> AppI18n.tr("layout_side_by_side"); "2x2 Grid" -> AppI18n.tr("layout_2x2"); "1 Large + 2 Small" -> AppI18n.tr("layout_1l_2s"); else -> selectedLayout }
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(MiuiBlue)
                            .clickable { showPicker = true }
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text(AppI18n.tr("add_photos_videos"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (selectedLayout == "2 Side-by-Side" || selectedMedia.size <= 2) 2 else 2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().padding(10.dp)
                ) {
                    items(selectedMedia, key = { it.uri.toString() }) { m ->
                        Box(Modifier.clip(RoundedCornerShape(12.dp))) {
                            Tile(m, Modifier.fillMaxWidth().aspectRatio(1f), clickable = false)
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .clickable { selectedMedia.remove(m) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val options = if (mode == "Clip") durations else layouts
            options.forEach { opt ->
                val isSelected = if (mode == "Clip") clipDuration == opt else selectedLayout == opt
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) MiuiBlue else Color(0xFF1F1F1F))
                        .clickable {
                            if (mode == "Clip") clipDuration = opt else selectedLayout = opt
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        opt,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }

    if (showPicker) {
        val candidates = remember(viewerQueue) {
            viewerQueue
                .filter { if (mode == "Collage") !it.video else true }
                .take(90)
                .map { p ->
                    Media(
                        uri = p.uri,
                        video = p.video,
                        time = p.cloud?.modifiedAt ?: 0L,
                        duration = 0L,
                        album = "",
                        name = p.cloud?.name ?: "",
                        size = p.cloud?.sizeBytes ?: 0L,
                        cloud = p.cloud,
                        backedUp = p.backedUp
                    )
                }
        }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1C1C1E),
            title = { Text("Select photos / videos", color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                if (candidates.isEmpty()) {
                    Text("No items available yet. Open Photos tab first to load media.", color = Color.Gray, fontSize = 14.sp)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(max = 360.dp)
                    ) {
                        items(candidates, key = { it.uri.toString() }) { m ->
                            val picked = selectedMedia.any { it.uri == m.uri }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (picked) selectedMedia.removeAll { it.uri == m.uri }
                                        else selectedMedia.add(m)
                                    }
                            ) {
                                Tile(m, Modifier.fillMaxWidth().aspectRatio(1f), clickable = false)
                                if (picked) {
                                    Box(
                                        Modifier.matchParentSize().background(MiuiBlue.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { showPicker = false }) {
                    Text("Done (${selectedMedia.size})", color = MiuiBlue, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiuiAllAlbumsScreen(
    albums: List<Pair<String, List<Media>>>,
    moreAlbumsCount: Int,
    sortMode: String,
    onSortModeChange: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenMoreAlbums: () -> Unit,
    onMoveToMoreAlbums: (List<String>) -> Unit,
    onCreateAlbum: (String) -> Unit
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var reorderTarget by remember { mutableStateOf<String?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedKeys = emptySet()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding()
            .padding(horizontal = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (selectionMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        selectionMode = false
                        selectedKeys = emptySet()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = Color.White)
                    }
                    Text("${selectedKeys.size} ${AppI18n.tr("selected_suffix")}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            selectedKeys = if (selectedKeys.size == albums.size) emptySet()
                            else albums.map { it.first }.toSet()
                        }
                    ) {
                        Text(
                            if (selectedKeys.size == albums.size) AppI18n.tr("clear") else AppI18n.tr("filter_all"),
                            color = MiuiBlue,
                            fontSize = 13.sp
                        )
                    }
                    TextButton(
                        shape = RoundedCornerShape(14.dp),
                        enabled = selectedKeys.isNotEmpty(),
                        onClick = {
                            onMoveToMoreAlbums(selectedKeys.toList())
                            selectionMode = false
                            selectedKeys = emptySet()
                        }
                    ) {
                        Text(
                            AppI18n.tr("move"),
                            color = if (selectedKeys.isNotEmpty()) MiuiBlue else Color.Gray,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        selectionMode = true
                        selectedKeys = emptySet()
                    }) {
                        Icon(Icons.Rounded.Checklist, contentDescription = "Select albums", tint = Color.White)
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.Rounded.Sort, contentDescription = "Sort", tint = Color.White)
                        }
                        MiuiRoundedMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            listOf("Date created", "Date modified", "Name", "Custom").forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            when (mode) {
                                                "Date created" -> AppI18n.tr("date_created")
                                                "Date modified" -> AppI18n.tr("sort_date_modified")
                                                "Name" -> AppI18n.tr("sort_name")
                                                "Custom" -> AppI18n.tr("custom")
                                                else -> mode
                                            },
                                            color = if (sortMode == mode) MiuiBlue else Color.White,
                                            fontSize = 14.sp
                                        )
                                    },
                                    trailingIcon = {
                                        if (sortMode == mode) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MiuiBlue, modifier = Modifier.size(18.dp))
                                        }
                                    },
                                    onClick = {
                                        onSortModeChange(mode)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create album", tint = Color.White)
                    }
                }
            }
        }
        Text(
            AppI18n.tr("albums"),
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(start = 8.dp, bottom = if (sortMode == "Custom" && !selectionMode) 4.dp else 14.dp)
        )
        if (selectionMode) {
            Text(
                AppI18n.tr("select_albums_hint"),
                color = Color.Gray,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 8.dp, bottom = 12.dp)
            )
        } else if (sortMode == "Custom") {
            Text(
                AppI18n.tr("custom_albums_hint"),
                color = Color.Gray,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 8.dp, bottom = 12.dp)
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(albums, key = { it.first }) { (name, items) ->
                val isSelected = name in selectedKeys
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = {
                                if (selectionMode) {
                                    selectedKeys = if (isSelected) selectedKeys - name else selectedKeys + name
                                } else {
                                    onOpenAlbum(name)
                                }
                            },
                            onLongClick = {
                                if (selectionMode) {
                                    selectedKeys = if (isSelected) selectedKeys - name else selectedKeys + name
                                } else {
                                    albumActionTarget = name
                                }
                            }
                        )
                        .padding(bottom = 4.dp)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DialogBg)
                            .then(
                                if (isSelected) Modifier.border(2.dp, MiuiBlue, RoundedCornerShape(14.dp))
                                else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val first = items.firstOrNull()
                        if (first != null) {
                            Tile(first, Modifier.fillMaxSize(), clickable = false)
                        } else {
                            Icon(
                                Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = Color.Gray.copy(alpha = 0.6f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        if (selectionMode) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) MiuiBlue else Color.Black.copy(alpha = 0.55f))
                                    .border(1.5.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                    val titleText = albumDisplayTitle(name)
                    val subtitleText = albumDisplaySubtitle(name, items)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        titleText,
                        color = Color.White,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        maxLines = 1
                    )
                    if (subtitleText != null) {
                        Text(
                            subtitleText,
                            color = Color.Gray.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            maxLines = 1
                        )
                    }
                    Text(
                        "${items.size}",
                        color = Color.Gray,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 1
                    )
                }
            }
            item(span = Full) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(SurfaceCard)
                        .clickable { onOpenMoreAlbums() }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("more_albums"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (moreAlbumsCount == 0) "No albums yet" else "$moreAlbumsCount album(s) hidden from All photos",
                            color = Color.Gray,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = DialogBg,
            title = { Text(AppI18n.tr("create_album"), color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    placeholder = { Text(AppI18n.tr("album_name"), color = Color.White.copy(alpha = 0.55f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color.White,
                        focusedBorderColor = Color.White.copy(alpha = 0.85f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        focusedContainerColor = Color(0xFF28282B),
                        unfocusedContainerColor = Color(0xFF28282B)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        val trimmed = newAlbumName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateAlbum(trimmed)
                            newAlbumName = ""
                        }
                        showCreateDialog = false
                    }
                ) {
                    Text(AppI18n.tr("create"), color = MiuiBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = { showCreateDialog = false }
                ) {
                    Text(AppI18n.tr("cancel"), color = Color.Gray)
                }
            }
        )
    }

    reorderTarget?.let { target ->
        val names = albums.map { it.first }
        val index = names.indexOf(target)
        AlertDialog(
            onDismissRequest = { reorderTarget = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = DialogBg,
            title = { Text("Manage \"${albumDisplayTitle(target)}\"", color = Color.White, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF282828))
                            .clickable(enabled = index > 0) {
                                val mutable = names.toMutableList()
                                mutable.removeAt(index)
                                mutable.add(index - 1, target)
                                onReorder(mutable)
                                reorderTarget = null
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, null, tint = if (index > 0) Color.White else Color.Gray)
                        Spacer(Modifier.width(12.dp))
                        Text("Move earlier", color = if (index > 0) Color.White else Color.Gray, fontSize = 14.sp)
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF282828))
                            .clickable(enabled = index in 0 until names.lastIndex) {
                                val mutable = names.toMutableList()
                                mutable.removeAt(index)
                                mutable.add(index + 1, target)
                                onReorder(mutable)
                                reorderTarget = null
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = if (index in 0 until names.lastIndex) Color.White else Color.Gray)
                        Spacer(Modifier.width(12.dp))
                        Text("Move later", color = if (index in 0 until names.lastIndex) Color.White else Color.Gray, fontSize = 14.sp)
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF282828))
                            .clickable {
                                onMoveToMoreAlbums(listOf(target))
                                reorderTarget = null
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = MiuiBlue)
                        Spacer(Modifier.width(12.dp))
                        Text(AppI18n.tr("move_to_more_albums"), color = MiuiBlue, fontSize = 14.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(shape = RoundedCornerShape(14.dp), onClick = { reorderTarget = null }) {
                    Text("Close", color = Color.Gray)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiuiMoreAlbumsScreen(
    albums: List<Pair<String, List<Media>>>,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onRestoreFromMoreAlbums: (List<String>) -> Unit
) {
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedKeys = emptySet()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding()
            .padding(horizontal = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (selectionMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        selectionMode = false
                        selectedKeys = emptySet()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = Color.White)
                    }
                    Text("${selectedKeys.size} ${AppI18n.tr("selected_suffix")}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            selectedKeys = if (selectedKeys.size == albums.size) emptySet()
                            else albums.map { it.first }.toSet()
                        }
                    ) {
                        Text(
                            if (selectedKeys.size == albums.size) AppI18n.tr("clear") else AppI18n.tr("filter_all"),
                            color = MiuiBlue,
                            fontSize = 13.sp
                        )
                    }
                    TextButton(
                        shape = RoundedCornerShape(14.dp),
                        enabled = selectedKeys.isNotEmpty(),
                        onClick = {
                            onRestoreFromMoreAlbums(selectedKeys.toList())
                            selectionMode = false
                            selectedKeys = emptySet()
                        }
                    ) {
                        Text(
                            AppI18n.tr("remove"),
                            color = if (selectedKeys.isNotEmpty()) MiuiBlue else Color.Gray,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                if (albums.isNotEmpty()) {
                    IconButton(onClick = {
                        selectionMode = true
                        selectedKeys = emptySet()
                    }) {
                        Icon(Icons.Rounded.Checklist, contentDescription = "Select albums", tint = Color.White)
                    }
                }
            }
        }
        Text(
            AppI18n.tr("more_albums"),
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
        )
        Text(
            AppI18n.tr("more_albums_sub"),
            color = Color.Gray,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(start = 8.dp, bottom = 14.dp)
        )
        if (albums.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(AppI18n.tr("no_more_albums"), color = Color.Gray, fontSize = 14.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(albums, key = { it.first }) { (name, items) ->
                    val isSelected = name in selectedKeys
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        selectedKeys = if (isSelected) selectedKeys - name else selectedKeys + name
                                    } else {
                                        onOpenAlbum(name)
                                    }
                                },
                                onLongClick = {
                                    selectionMode = true
                                    selectedKeys = if (isSelected) selectedKeys - name else selectedKeys + name
                                }
                            )
                            .padding(bottom = 4.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(DialogBg)
                                .then(
                                    if (isSelected) Modifier.border(2.dp, MiuiBlue, RoundedCornerShape(14.dp))
                                    else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val first = items.firstOrNull()
                            if (first != null) {
                                Tile(first, Modifier.fillMaxSize(), clickable = false)
                            } else {
                                Icon(
                                    Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = Color.Gray.copy(alpha = 0.6f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            if (selectionMode) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) MiuiBlue else Color.Black.copy(alpha = 0.55f))
                                        .border(1.5.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                        val titleText = albumDisplayTitle(name)
                        val subtitleText = albumDisplaySubtitle(name, items)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            titleText,
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            maxLines = 1
                        )
                        if (subtitleText != null) {
                            Text(
                                subtitleText,
                                color = Color.Gray.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                maxLines = 1
                            )
                        }
                        Text(
                            "${items.size}",
                            color = Color.Gray,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun ModernWelcomeDialog() {
    var visible by remember { mutableStateOf(true) }
    if (!visible) return
    val ctx = LocalContext.current

    Dialog(
        onDismissRequest = { visible = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.verticalGradient(
                        colors = if (isLightTheme) listOf(Color(0xFFFFFFFF), Color(0xFFF3F3F7))
                        else listOf(Color(0xFF1C1C20), Color(0xFF111114))
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = if (isLightTheme) listOf(Color(0xFFE4E4EA), Color(0xFFDADAE2))
                        else listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))
                    ),
                    shape = RoundedCornerShape(30.dp)
                )
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF2B2B33), Color(0xFF1A1A1F))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = "TeleDrive Gallery",
                    color = fg,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    letterSpacing = (-0.3).sp
                )

                Spacer(Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "by Azma Refanda",
                        color = Color(0xFFD0D0D6),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/azmarefanda/TeleDrive-Gallery"))
                                    )
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = "GitHub",
                            tint = Color(0xFFE5E5EA),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("GitHub", color = Color(0xFFE5E5EA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/azdeebo"))
                                    )
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = "Instagram",
                            tint = Color(0xFFE5E5EA),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Instagram", color = Color(0xFFE5E5EA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(Modifier.height(22.dp))

                Button(
                    onClick = { visible = false },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLightTheme) Color(0xFF111114) else Color.White,
                        contentColor = if (isLightTheme) Color.White else Color(0xFF0E0E10)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        text = "Continue",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
