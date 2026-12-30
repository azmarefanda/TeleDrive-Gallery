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
        val launchingAsPicker = intent.action == Intent.ACTION_GET_CONTENT ||
            intent.action == Intent.ACTION_PICK ||
            intent.action == "android.provider.action.PICK_IMAGES"
        if (savedInstanceState == null && !launchingAsPicker) {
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
        settingOnThisDay = prefs.getBoolean("settingO
