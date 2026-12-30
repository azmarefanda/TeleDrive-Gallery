package com.drdisagree.teledrive.presentation.drive

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import android.net.Uri
import androidx.core.content.FileProvider
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.mutableIntStateOf
import com.drdisagree.teledrive.presentation.MainActivity
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.TransferSection
import com.drdisagree.teledrive.domain.model.TransferTask
import com.drdisagree.teledrive.core.media.ThumbnailStore
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.core.telegram.SharedMemberInfo
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.presentation.GalleryActivity
import com.drdisagree.teledrive.presentation.ViewerActivity
import com.drdisagree.teledrive.presentation.AppI18n
import com.drdisagree.teledrive.presentation.AppThemeState
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.material3.OutlinedButton
import com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// Adaptive modern palette (switches cleanly between Dark and Light via AppThemeState)
private val DarkBg get() = if (AppThemeState.isLight) Color(0xFFF5F5F7) else Color(0xFF000000)
private val DarkTopBar get() = if (AppThemeState.isLight) Color(0xFFFFFFFF) else Color(0xFF0D0D0F)
private val DarkCard get() = if (AppThemeState.isLight) Color(0xFFFFFFFF) else Color(0xFF1C1C1E)
private val DarkCardSelected get() = if (AppThemeState.isLight) Color(0xFFE8E8ED) else Color(0xFF2C2C2E)
private val DarkDialog get() = if (AppThemeState.isLight) Color(0xFFFFFFFF) else Color(0xFF1C1C1E)
private val DarkBottomBar get() = if (AppThemeState.isLight) Color(0xFFFFFFFF) else Color(0xFF0A0A0C)
private val DarkSurfaceElevated get() = if (AppThemeState.isLight) Color(0xFFEBEBF0) else Color(0xFF2C2C2E)
private val DarkBorder get() = if (AppThemeState.isLight) Color(0xFFE2E2E8) else Color(0xFF2C2C2E)
private val DarkTextPrimary get() = if (AppThemeState.isLight) Color(0xFF111114) else Color(0xFFFFFFFF)
private val DarkTextSecondary get() = if (AppThemeState.isLight) Color(0xFF6E6E73) else Color(0xFF9A9AA3)
private val DarkAccent get() = if (AppThemeState.isLight) Color(0xFF111114) else Color(0xFFFFFFFF)
private val DarkOnAccent get() = if (AppThemeState.isLight) Color(0xFFFFFFFF) else Color(0xFF000000)
private val DarkAccentSoft get() = if (AppThemeState.isLight) Color(0xFFEAEAEF) else Color(0xFF2C2C2E)
private val DarkSharedTint get() = if (AppThemeState.isLight) Color(0xFF5E5E66) else Color(0xFFB4B4BE)
private val DarkStarGold = Color(0xFFFFC107)
private val DarkSuccess = Color(0xFF34C759)
private val DarkDanger = Color(0xFFFF453A)

private enum class DriveNavTab {
    HOME,
    RECENT,
    STARRED,
    TRASH,
    PROFILE
}

@Composable
private fun darkTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = DarkTextPrimary,
    unfocusedTextColor = DarkTextPrimary,
    focusedContainerColor = DarkSurfaceElevated,
    unfocusedContainerColor = DarkSurfaceElevated,
    focusedBorderColor = DarkAccent,
    unfocusedBorderColor = DarkBorder,
    cursorColor = DarkAccent,
    focusedLabelColor = DarkAccent,
    unfocusedLabelColor = DarkTextSecondary,
    focusedPlaceholderColor = DarkTextSecondary,
    unfocusedPlaceholderColor = DarkTextSecondary
)

@Composable
private fun darkMenuItemColors(tint: Color = DarkTextPrimary) = MenuDefaults.itemColors(
    textColor = tint,
    leadingIconColor = tint
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DriveScreen(
    onBackToGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    remember { AppI18n.init(context); true }
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val store = remember { DriveStore(context) }

    val fileRepo = remember {
        runCatching { GlobalContext.getOrNull()?.get<FileRepository>() }.getOrNull()
    }
    val transferRepo = remember {
        runCatching { GlobalContext.getOrNull()?.get<TransferRepository>() }.getOrNull()
    }
    val telegramClient = remember {
        runCatching { GlobalContext.getOrNull()?.get<TelegramClient>() }.getOrNull()
    }

    var entries by remember { mutableStateOf(store.loadEntries()) }
    val driveCloudFileIds = remember(entries) {
        entries.mapNotNull { it.cloudFileId }.toHashSet()
    }

    // Observe real TeleDrive transfer progress, filtered to Drive mode uploads ONLY
    val rawActiveTransfers by remember(transferRepo) {
        transferRepo?.observeSection(TransferSection.ACTIVE, 100) ?: emptyFlow()
    }.collectAsState(initial = emptyList())
    val rawFailedTransfers by remember(transferRepo) {
        transferRepo?.observeSection(TransferSection.FAILED, 100) ?: emptyFlow()
    }.collectAsState(initial = emptyList())
    val rawCompletedTransfers by remember(transferRepo) {
        transferRepo?.observeSection(TransferSection.COMPLETED, 100) ?: emptyFlow()
    }.collectAsState(initial = emptyList())

    val activeTransfers = remember(rawActiveTransfers, driveCloudFileIds) {
        rawActiveTransfers.filter { it.fileId != null && it.fileId in driveCloudFileIds }
    }
    val failedTransfers = remember(rawFailedTransfers, driveCloudFileIds) {
        rawFailedTransfers.filter { it.fileId != null && it.fileId in driveCloudFileIds }
    }
    val completedTransfers = remember(rawCompletedTransfers, driveCloudFileIds) {
        rawCompletedTransfers.filter { it.fileId != null && it.fileId in driveCloudFileIds }
    }
    var sharedUploadProgress by remember { mutableStateOf<Map<String, Triple<String, Long, Long>>>(emptyMap()) }
    val activeTransferCount = activeTransfers.size + sharedUploadProgress.size
    var currentFolderId by remember { mutableStateOf<String?>(null) }
    var activeTab by remember { mutableStateOf(DriveNavTab.HOME) }
    var searchQuery by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf(DriveViewMode.GRID) }
    var sortField by remember { mutableStateOf(DriveSortField.NAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showTransfersDialog by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showDriveSettingsDialog by remember { mutableStateOf(false) }
    var showStorageInfoDialog by remember { mutableStateOf(false) }
    var mirroringIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showFabMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var moveTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var shareTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var activeTypeFilter by remember { mutableStateOf(DriveTypeFilter.ALL) }
    var detailsTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var chatTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var folderSettingsTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var coverCropTarget by remember { mutableStateOf<Pair<DriveEntry, Uri>?>(null) }
    // Explicitly open TeleDrive's own GalleryActivity picker instead of GetContent(),
    // which on Android 13/14+ routes to the local Android Photo Picker.
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data?.takeIf { result.resultCode == android.app.Activity.RESULT_OK }
        val targetFolder = folderSettingsTarget
        if (uri != null && targetFolder != null) {
            coverCropTarget = targetFolder to uri
        }
    }
    var deleteConfirmTargets by remember { mutableStateOf<List<DriveEntry>>(emptyList()) }
    var leaveFolderTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var permanentDeleteTargets by remember { mutableStateOf<List<DriveEntry>>(emptyList()) }

    var currentUserId by remember { mutableStateOf(1001L) }
    var myDriveProfile by remember(currentUserId) { mutableStateOf(DriveProfileStorage.loadLocal(context, currentUserId)) }
    LaunchedEffect(entries) {
        entries.asSequence()
            .mapNotNull { it.sharedChatId }
            .filter { it != 0L }
            .distinct()
            .forEach { chatId ->
                runCatching {
                    FirebaseMessaging.getInstance().subscribeToTopic("room_$chatId")
                }
            }
    }
    val isCurrentUserAdmin = false

    LaunchedEffect(telegramClient) {
        if (telegramClient != null) {
            val realUser = runCatching { telegramClient.getCurrentUser() }.getOrNull()
            if (realUser != null && realUser.id != 0L) {
                val realId = realUser.id
                currentUserId = realId
                val loadedProf = DriveProfileStorage.loadLocal(context, realId)
                val tgFallbackNick = realUser.username?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
                    ?: listOfNotNull(realUser.firstName?.takeIf { it.isNotBlank() }, realUser.lastName?.takeIf { it.isNotBlank() }).joinToString(" ").trim()
                var seededProf = loadedProf.copy(
                    username = realUser.username?.trim()?.removePrefix("@") ?: loadedProf.username
                )
                var shouldAutoPushProfile = false
                if (seededProf.nickname.isBlank() && tgFallbackNick.isNotBlank()) {
                    seededProf = seededProf.copy(nickname = tgFallbackNick)
                    shouldAutoPushProfile = true
                }
                val seededAvatar = seededProf.avatarPath
                val hasValidLocalAvatar = !seededAvatar.isNullOrBlank() && java.io.File(seededAvatar).isFile
                val realPhoto = realUser.photoPath
                if (!hasValidLocalAvatar && !realPhoto.isNullOrBlank()) {
                    val tgPhotoFile = java.io.File(realPhoto)
                    if (tgPhotoFile.isFile) {
                        val destAvatar = DriveProfileStorage.avatarFile(context, realId)
                        val copied = runCatching {
                            tgPhotoFile.copyTo(destAvatar, overwrite = true)
                            destAvatar.isFile
                        }.getOrDefault(false)
                        if (copied) {
                            seededProf = seededProf.copy(avatarPath = destAvatar.absolutePath)
                            shouldAutoPushProfile = true
                        }
                    }
                }
                if (shouldAutoPushProfile) {
                    DriveProfileStorage.saveLocal(context, seededProf)
                    val activeShared = store.sharedChannelId().takeIf { it != 0L }
                    if (activeShared != null) {
                        scope.launch {
                            DriveProfileStorage.syncPush(context, telegramClient, activeShared, seededProf)
                        }
                    }
                }
                myDriveProfile = seededProf
                val currentLocal = store.loadEntries()
                var migrated = false
                val updated = currentLocal.map { e ->
                    if (e.uploaderUserId == 1001L || e.uploaderUserId == 0L) {
                        migrated = true
                        e.copy(uploaderUserId = realId)
                    } else e
                }
                if (migrated) {
                    entries = updated
                    store.saveEntries(updated)
                }
            }
        }
    }

    val showingTrash = activeTab == DriveNavTab.TRASH

    BackHandler(
        enabled = selectedIds.isNotEmpty() || searchQuery.isNotEmpty() || currentFolderId != null || activeTab != DriveNavTab.HOME
    ) {
        DriveHaptics.tap(view)
        when {
            selectedIds.isNotEmpty() -> selectedIds = emptySet()
            searchQuery.isNotEmpty() -> searchQuery = ""
            currentFolderId != null -> {
                val parent = entries.firstOrNull { it.id == currentFolderId }?.parentId
                currentFolderId = parent
            }
            activeTab != DriveNavTab.HOME -> activeTab = DriveNavTab.HOME
        }
    }
    val currentFolder = remember(entries, currentFolderId) {
        entries.firstOrNull { it.id == currentFolderId }
    }

    fun persist(next: List<DriveEntry>) {
        entries = next
        store.saveEntries(next)
    }

    // Observe real DriveFile records from FileRepository so hasRemoteCopy/messageId updates live
    val trackedCloudIds = remember(entries) {
        entries.mapNotNull { it.cloudFileId }.distinct()
    }
    val trackedCloudFiles by remember(fileRepo, trackedCloudIds) {
        if (fileRepo != null && trackedCloudIds.isNotEmpty()) {
            fileRepo.observeFilesByIds(trackedCloudIds)
        } else {
            emptyFlow()
        }
    }.collectAsState(initial = emptyList())

    var isSyncingShared by remember { mutableStateOf(false) }

    fun folderPathOf(item: DriveEntry, allEntries: List<DriveEntry>): String {
        val byId = allEntries.associateBy { it.id }
        val parts = mutableListOf<String>()
        var cursor = if (item.isFolder) item else item.parentId?.let { byId[it] }
        val visited = mutableSetOf<String>()
        while (cursor != null && visited.add(cursor.id)) {
            parts.add(cursor.name)
            cursor = cursor.parentId?.let { byId[it] }
        }
        return if (parts.isEmpty()) "/" else "/" + parts.reversed().joinToString("/")
    }

    fun formatWibDate(ts: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy • HH:mm 'WIB'", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }
        return sdf.format(Date(ts))
    }

    fun buildSharedCaption(item: DriveEntry, folderName: String, allEntries: List<DriveEntry>): String {
        val path = folderPathOf(item, allEntries)
        val ext = item.name.substringAfterLast('.', "").uppercase().ifBlank { item.kind.name }
        val sizeText = formatSize(item.sizeBytes)
        val uploader = item.uploaderName.ifBlank { "User $currentUserId" }
        return buildString {
            appendLine("Shared • $folderName")
            appendLine("File: ${item.name}")
            appendLine("Folder: $path")
            appendLine("Type: ${item.kind.name.lowercase().replaceFirstChar { it.uppercase() }} ($ext) • $sizeText")
            appendLine("Uploaded by: $uploader")
            append("Date: ${formatWibDate(item.createdAt)}")
        }
    }

        fun encodeSharedManifestJson(allEntries: List<DriveEntry>): String {
        val arr = JSONArray()
        allEntries.filter { it.channelType == DriveChannelType.SHARED && !it.isTrashed }.forEach { e ->
            val obj = JSONObject().apply {
                put("id", e.id)
                put("name", e.name)
                put("parentId", e.parentId ?: JSONObject.NULL)
                put("kind", e.kind.name)
                put("mimeType", e.mimeType)
                put("sizeBytes", e.sizeBytes)
                put("telegramMessageId", e.telegramMessageId ?: JSONObject.NULL)
                put("uploaderUserId", e.uploaderUserId)
                put("uploaderName", e.uploaderName)
                put("createdAt", e.createdAt)
                put("modifiedAt", e.modifiedAt)
                put("isPinned", e.isPinned)
                put("coverMessageId", e.coverMessageId ?: JSONObject.NULL)
                put("coverChatId", e.coverChatId ?: JSONObject.NULL)
                put("membersCanChangeCover", e.membersCanChangeCover)
                put("sharedChatId", e.sharedChatId ?: JSONObject.NULL)
                put("forumTopicId", e.forumTopicId)
                val profObj = JSONObject().apply { e.memberProfiles.forEach { (k, v) -> put(k.toString(), v) } }
                put("memberProfiles", profObj)
                val mArr = JSONArray().apply { e.sharedMemberIds.forEach { put(it) } }
                put("sharedMemberIds", mArr)
                val rObj = JSONObject().apply { e.memberRoles.forEach { (k, v) -> put(k.toString(), v) } }
                put("memberRoles", rObj)
                val renObj = JSONObject().apply { e.memberRenameRights.forEach { (k, v) -> put(k.toString(), v) } }
                put("memberRenameRights", renObj)
            }
            arr.put(obj)
        }
        val deletedArr = JSONArray().apply {
            allEntries.filter { it.channelType == DriveChannelType.SHARED && it.isTrashed }.forEach { put(it.id) }
        }
        return JSONObject().apply {
            put("v", 2)
            put("updatedAt", System.currentTimeMillis())
            put("entries", arr)
            put("deletedIds", deletedArr)
        }.toString()
    }

    suspend fun publishSharedManifest(chatId: Long, allEntries: List<DriveEntry>) {
        if (telegramClient == null || chatId == 0L) return
        val json = encodeSharedManifestJson(allEntries)
        val manifestFile = withContext(Dispatchers.IO) {
            java.io.File(context.cacheDir, "td_drive_manifest.json").apply {
                writeText(json)
            }
        }
        val existingMsgId = store.manifestMessageId(chatId)
        val updated = if (existingMsgId != 0L) {
            runCatching {
                telegramClient.editDocument(
                    chatId = chatId,
                    messageId = existingMsgId,
                    localPath = manifestFile.absolutePath,
                    caption = "#TD_DRIVE_MANIFEST"
                )
            }.getOrNull()
        } else null
        if (updated != null) {
            store.setManifestMessageId(chatId, updated.messageId)
        } else {
            runCatching {
                telegramClient.uploadDocument(
                    chatId = chatId,
                    localPath = manifestFile.absolutePath,
                    fileName = "td_drive_manifest.json",
                    mimeType = "application/json",
                    caption = "#TD_DRIVE_MANIFEST"
                ).collect { ev ->
                    if (ev is TelegramUploadEvent.Completed) {
                        store.setManifestMessageId(chatId, ev.document.messageId)
                    }
                }
            }
        }
    }

    suspend fun pullSharedManifest(): String {
        if (telegramClient == null) return "Telegram client not ready"
        if (isSyncingShared) return "Sync already in progress"
        isSyncingShared = true
        var statusMsg = "No shared manifest found yet"
        val res = runCatching {
            var foundManifest = false
            val savedChatId = store.sharedChannelId()
            val candidateChats = buildList {
                if (savedChatId != 0L) add(savedChatId)
                runCatching {
                    telegramClient.listJoinedSharedChannels(if (savedChatId != 0L) listOf(savedChatId) else emptyList())
                }.getOrDefault(emptyList()).forEach { ch ->
                    if (ch.chatId !in this) add(ch.chatId)
                }
            }
            if (candidateChats.isEmpty()) {
                statusMsg = "No TeleDrive Shared channel found"
                return@runCatching
            }
            for (chatId in candidateChats) {
                val page = runCatching { telegramClient.fetchDocuments(chatId, 0L, 100) }.getOrNull() ?: continue
                val manifestDoc = page.documents.firstOrNull {
                    it.caption.contains("#TD_DRIVE_MANIFEST") ||
                        it.fileName.contains("td_drive_manifest", ignoreCase = true)
                } ?: continue
                val isForumChat = runCatching { telegramClient.isForumSupergroup(chatId) }.getOrDefault(false)
                if (!isForumChat) continue
                // Only store as this user's own shared channel if they are the creator/owner
                val isCreatorOfChat = if (currentUserId != 0L) {
                    runCatching { telegramClient.getChannelMembers(chatId) }.getOrDefault(emptyList())
                        .any { it.userId == currentUserId && it.isCreator }
                } else false
                if (isCreatorOfChat) {
                    store.setSharedChannelId(chatId)
                }
                store.setManifestMessageId(chatId, manifestDoc.messageId)
                var downloadedPath: String? = null
                var downloadError: String? = null
                runCatching {
                    telegramClient.downloadDocument(manifestDoc.remoteFileId).collect { ev ->
                        when (ev) {
                            is com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent.Completed -> {
                                downloadedPath = ev.localPath
                            }
                            else -> Unit
                        }
                    }
                }.onFailure { downloadError = it.message }
                val rawJson = downloadedPath?.let { path ->
                    withContext(Dispatchers.IO) { runCatching { java.io.File(path).readText() }.getOrNull() }
                }
                if (rawJson.isNullOrBlank()) {
                    statusMsg = "Manifest download failed: ${downloadError ?: "empty file"}"
                    continue
                }
                val root = JSONObject(rawJson)
                val arr = root.optJSONArray("entries") ?: continue
                val currentLocal = store.loadEntries().associateBy { it.id }.toMutableMap()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val mArr = obj.optJSONArray("sharedMemberIds") ?: JSONArray()
                    val members = buildSet {
                        for (m in 0 until mArr.length()) add(mArr.getLong(m))
                    }
                    val roles = obj.optJSONObject("memberRoles")?.let { ro ->
                        buildMap {
                            val keys = ro.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                k.toLongOrNull()?.let { uid -> put(uid, ro.optString(k, "VIEWER")) }
                            }
                        }
                    } ?: emptyMap()
                    val renames = obj.optJSONObject("memberRenameRights")?.let { rn ->
                        buildMap {
                            val keys = rn.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                k.toLongOrNull()?.let { uid -> put(uid, rn.optBoolean(k, false)) }
                            }
                        }
                    } ?: emptyMap()
                    val existing = currentLocal[id]
                    val remoteEntry = DriveEntry(
                        id = id,
                        name = obj.getString("name"),
                        parentId = if (obj.isNull("parentId")) null else obj.optString("parentId"),
                        channelType = DriveChannelType.SHARED,
                        channelCode = DriveEntry.CODE_SHARED,
                        kind = runCatching { DriveItemKind.valueOf(obj.optString("kind", "OTHER")) }.getOrDefault(DriveItemKind.OTHER),
                        mimeType = obj.optString("mimeType", "application/octet-stream"),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        localUri = existing?.localUri,
                        cloudFileId = existing?.cloudFileId,
                        telegramMessageId = if (obj.isNull("telegramMessageId")) existing?.telegramMessageId else obj.optLong("telegramMessageId"),
                        isCloudSynced = true,
                        isUploading = false,
                        uploaderUserId = obj.optLong("uploaderUserId", 0L),
                        uploaderName = obj.optString("uploaderName", "Member"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        modifiedAt = obj.optLong("modifiedAt", System.currentTimeMillis()),
                        lastOpenedAt = existing?.lastOpenedAt ?: obj.optLong("modifiedAt", System.currentTimeMillis()),
                        isStarred = existing?.isStarred ?: false,
                        isPinned = obj.optBoolean("isPinned", existing?.isPinned ?: false),
                        coverUri = existing?.coverUri,
                        coverMessageId = if (obj.isNull("coverMessageId")) existing?.coverMessageId else obj.optLong("coverMessageId"),
                        coverChatId = if (obj.isNull("coverChatId")) existing?.coverChatId else obj.optLong("coverChatId"),
                        membersCanChangeCover = obj.optBoolean("membersCanChangeCover", true),
                        isShared = true,
                        sharedMemberIds = members,
                        memberRoles = roles,
                        memberRenameRights = renames,
                        sharedChatId = if (obj.isNull("sharedChatId")) chatId else obj.optLong("sharedChatId"),
                        forumTopicId = obj.optLong("forumTopicId", existing?.forumTopicId ?: 0L),
                        memberProfiles = obj.optJSONObject("memberProfiles")?.let { po ->
                            buildMap {
                                val keys = po.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next()
                                    k.toLongOrNull()?.let { uid -> put(uid, po.optString(k, "")) }
                                }
                            }
                        } ?: existing?.memberProfiles.orEmpty(),
                        mirroredToShared = true
                    )
                    val mergedEntry = if (existing != null) {
                        val base = if (remoteEntry.modifiedAt >= existing.modifiedAt) remoteEntry else existing
                        base.copy(
                            memberProfiles = base.memberProfiles,
                            sharedMemberIds = base.sharedMemberIds,
                            memberRoles = base.memberRoles,
                            forumTopicId = if (remoteEntry.forumTopicId != 0L) remoteEntry.forumTopicId else existing.forumTopicId
                        )
                    } else remoteEntry
                    currentLocal[id] = mergedEntry
                }
                val remoteDeletedIds = buildSet {
                    val dArr = root.optJSONArray("deletedIds")
                    if (dArr != null) {
                        for (di in 0 until dArr.length()) add(dArr.getString(di))
                    }
                }
                val remoteActiveIds = buildSet {
                    for (ri in 0 until arr.length()) add(arr.getJSONObject(ri).getString("id"))
                }
                val mergedList = currentLocal.values.filterNot { localItem ->
                    localItem.channelType == DriveChannelType.SHARED &&
                        !localItem.isTrashed &&
                        (localItem.id in remoteDeletedIds ||
                            (localItem.sharedChatId == chatId && localItem.id !in remoteActiveIds))
                }
                persist(mergedList)
                foundManifest = true
                statusMsg = "Synced ${arr.length()} shared item(s)"
                break
            }
            if (!foundManifest && savedChatId != 0L) {
                val localShared = store.loadEntries()
                if (localShared.any { it.channelType == DriveChannelType.SHARED && !it.isTrashed }) {
                    publishSharedManifest(savedChatId, localShared)
                    statusMsg = "Published local shared folders"
                }
            }
        }
        res.onFailure { err ->
            statusMsg = "Sync failed: ${err.message ?: err::class.simpleName}"
        }
        isSyncingShared = false
        return statusMsg
    }

    LaunchedEffect(telegramClient, currentUserId) {
        if (telegramClient != null) {
            pullSharedManifest()
        }
    }

    fun hasAccessToEntry(item: DriveEntry, byId: Map<String, DriveEntry>, uid: Long): Boolean {
        if (item.channelType != DriveChannelType.SHARED) return true
        if (item.uploaderUserId == uid) return true
        var cursor: DriveEntry? = item
        val visited = mutableSetOf<String>()
        while (cursor != null && visited.add(cursor.id)) {
            if (cursor.uploaderUserId == uid ||
                uid in cursor.sharedMemberIds ||
                cursor.memberRoles.containsKey(uid)
            ) {
                return true
            }
            cursor = cursor.parentId?.let { byId[it] }
        }
        return false
    }

        fun isSharedChannelBrokenError(error: Throwable?): Boolean {
        val msg = error?.message.orEmpty().lowercase()
        return msg.contains("no write access") ||
            msg.contains("chat_write_forbidden") ||
            msg.contains("have no rights") ||
            msg.contains("chat not found") ||
            msg.contains("channel_invalid") ||
            msg.contains("channel_private") ||
            msg.contains("forbidden") ||
            msg.contains("not a member") ||
            msg.contains("kicked")
    }

    val sharedCreateLock = remember { kotlinx.coroutines.sync.Mutex() }

    suspend fun isOwnedSharedSupergroup(chatId: Long): Boolean {
        if (telegramClient == null || chatId == 0L || currentUserId == 0L) return false
        val stillForum = runCatching { telegramClient.isForumSupergroup(chatId) }.getOrDefault(false)
        if (!stillForum) return false
        val members = runCatching { telegramClient.getChannelMembers(chatId) }.getOrDefault(emptyList())
        return members.any { it.userId == currentUserId && it.isCreator }
    }

    /**
     * Creates (or reuses) a shared forum supergroup OWNED by the current user.
     * Never reuses another user's TeleDrive Shared supergroup where this user was only added as a member.
     * Caller MUST hold sharedCreateLock; returns null on failure.
     */
    suspend fun ensureSharedLocked(): Long? {
        if (telegramClient == null) return null
        val currentSaved = store.sharedChannelId()
        if (currentSaved != 0L && isOwnedSharedSupergroup(currentSaved)) {
            return currentSaved
        }
        // Check if this user already owns another TeleDrive Shared forum supergroup in Telegram
        val joined = runCatching {
            telegramClient.listJoinedSharedChannels(if (currentSaved != 0L) listOf(currentSaved) else emptyList())
        }.getOrDefault(emptyList())
        val existingOwned = joined.firstOrNull { ch -> isOwnedSharedSupergroup(ch.chatId) }?.chatId
        if (existingOwned != null && existingOwned != 0L) {
            store.setSharedChannelId(existingOwned)
            return existingOwned
        }
        // Otherwise create a brand new TeleDrive Shared supergroup owned by this user
        store.setSharedChannelId(0L)
        return runCatching {
            telegramClient.createSharedForumSupergroup("Shared").chatId
        }.onSuccess { newId ->
            store.setSharedChannelId(newId)
        }.onFailure { err ->
            Toast.makeText(
                context,
                "Failed to create TeleDrive Shared supergroup: ${err.message ?: err::class.simpleName}",
                Toast.LENGTH_LONG
            ).show()
        }.getOrNull()
    }

    suspend fun ensureWritableSharedChannel(preferredId: Long?): Long? =
        sharedCreateLock.withLock { ensureSharedLocked() }

    suspend fun recreateSharedChannel(): Long? =
        sharedCreateLock.withLock { ensureSharedLocked() }

    LaunchedEffect(trackedCloudFiles) {
        if (trackedCloudFiles.isEmpty()) return@LaunchedEffect
        val byId = trackedCloudFiles.associateBy { it.id }
        var changed = false
        val toMirror = mutableListOf<Pair<DriveEntry, String>>()
        val updated = entries.map { item ->
            val cf = item.cloudFileId?.let { byId[it] } ?: return@map item
            val synced = cf.hasRemoteCopy
            val remoteFileId = cf.remoteFileId
            val parentFolder = entries.firstOrNull { it.id == item.parentId }
            val inShared = item.channelType == DriveChannelType.SHARED || item.isShared || parentFolder?.isShared == true
            if (synced && !item.mirroredToShared && inShared && !remoteFileId.isNullOrBlank() && item.id !in mirroringIds) {
                toMirror.add(item to remoteFileId)
            }
            if (synced != item.isCloudSynced || cf.messageId != item.telegramMessageId || (synced && item.isUploading)) {
                changed = true
                item.copy(
                    isCloudSynced = synced,
                    telegramMessageId = cf.messageId,
                    isUploading = if (synced) false else item.isUploading
                )
            } else {
                item
            }
        }
        if (changed) persist(updated)

        if (toMirror.isNotEmpty() && telegramClient != null) {
            toMirror.forEach { (item, remoteId) ->
                mirroringIds = mirroringIds + item.id
                scope.launch {
                    var targetChatId = ensureWritableSharedChannel(item.sharedChatId)
                    val initialTargetChatId = targetChatId
                    if (initialTargetChatId != null) {
                        val latestForName = store.loadEntries()
                        val folderName = latestForName.firstOrNull { it.id == item.parentId }?.name ?: "Shared"
                        var copyResult = runCatching {
                            telegramClient.copyDocument(
                                chatId = initialTargetChatId,
                                remoteFileId = remoteId,
                                fileName = item.name,
                                mimeType = item.mimeType,
                                caption = buildSharedCaption(item, folderName, store.loadEntries())
                            )
                        }
                        if (copyResult.isFailure && isSharedChannelBrokenError(copyResult.exceptionOrNull())) {
                            val freshChatId = recreateSharedChannel()
                            if (freshChatId != null) {
                                targetChatId = freshChatId
                                copyResult = runCatching {
                                    telegramClient.copyDocument(
                                        chatId = freshChatId,
                                        remoteFileId = remoteId,
                                        fileName = item.name,
                                        mimeType = item.mimeType,
                                        caption = buildSharedCaption(item, folderName, store.loadEntries())
                                    )
                                }
                            }
                        }
                        if (copyResult.isSuccess && targetChatId != null) {
                            val latest = store.loadEntries()
                            persist(latest.map {
                                if (it.id == item.id || (item.parentId != null && it.id == item.parentId)) {
                                    it.copy(
                                        sharedChatId = targetChatId,
                                        mirroredToShared = if (it.id == item.id) true else it.mirroredToShared,
                                        channelType = DriveChannelType.SHARED,
                                        channelCode = "s"
                                    )
                                } else it
                            })
                        } else {
                            val msg = copyResult.exceptionOrNull()?.message ?: "unknown error"
                            Toast.makeText(context, "Could not sync to Shared channel: $msg", Toast.LENGTH_SHORT).show()
                        }
                    }
                    mirroringIds = mirroringIds - item.id
                }
            }
        }
    }

    // Keep cloud sync icon accurate based on real completedTransfers from TransferRepository
    LaunchedEffect(completedTransfers) {
        if (completedTransfers.isEmpty()) return@LaunchedEffect
        val syncedCloudIds = completedTransfers.mapNotNull { it.fileId }.toSet()
        if (syncedCloudIds.isEmpty()) return@LaunchedEffect
        var changed = false
        val updated = entries.map { item ->
            if (item.cloudFileId != null && item.cloudFileId in syncedCloudIds && (!item.isCloudSynced || item.isUploading)) {
                changed = true
                item.copy(isCloudSynced = true, isUploading = false)
            } else {
                item
            }
        }
        if (changed) persist(updated)
    }

    fun toggleStar(target: DriveEntry) {
        DriveHaptics.tap(view)
        persist(
            entries.map {
                if (it.id == target.id) it.copy(isStarred = !it.isStarred) else it
            }
        )
    }

    fun markOpened(target: DriveEntry) {
        val now = System.currentTimeMillis()
        persist(
            entries.map {
                if (it.id == target.id) it.copy(lastOpenedAt = now) else it
            }
        )
    }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val parent = entries.firstOrNull { it.id == currentFolderId }
        val channelType = parent?.channelType ?: DriveChannelType.PRIVATE
        val code = if (channelType == DriveChannelType.SHARED) DriveEntry.CODE_SHARED else DriveEntry.CODE_PRIVATE
        val now = System.currentTimeMillis()

        val newItems = uris.map { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val meta = queryFileMeta(context, uri)
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            DriveEntry(
                name = meta.first,
                parentId = currentFolderId,
                channelType = channelType,
                channelCode = code,
                kind = DriveEntry.inferKind(meta.first, mime),
                mimeType = mime,
                sizeBytes = meta.second,
                localUri = uri.toString(),
                cloudFileId = null,
                isCloudSynced = false,
                isUploading = true,
                uploaderUserId = currentUserId,
                uploaderName = myDriveProfile.nickname.ifBlank { "Member" },
                createdAt = now,
                modifiedAt = now,
                lastOpenedAt = now,
                isShared = channelType == DriveChannelType.SHARED
            )
        }
        DriveHaptics.confirmAction(context)
        persist(newItems + entries)

        val chLabel = if (channelType == DriveChannelType.SHARED) "Shared Channel (s)" else "Private Channel (p)"
        Toast.makeText(context, "Uploading ${newItems.size} file(s) to $chLabel...", Toast.LENGTH_SHORT).show()

        scope.launch {
            if (fileRepo == null || transferRepo == null) {
                val ids = newItems.map { it.id }.toSet()
                persist(entries.map { if (it.id in ids) it.copy(isUploading = false, isCloudSynced = false) else it })
                Toast.makeText(context, "TeleDrive upload service unavailable", Toast.LENGTH_LONG).show()
                return@launch
            }

            var queuedCount = 0
            var failCount = 0

            for ((index, item) in newItems.withIndex()) {
                val uri = uris[index]
                val tempFile = withContext(Dispatchers.IO) {
                    copyUriToTempFile(context, uri, item.name)
                }
                if (tempFile == null) {
                    failCount++
                    persist(entries.map { if (it.id == item.id) it.copy(isUploading = false, isCloudSynced = false) else it })
                    continue
                }

                if (channelType == DriveChannelType.SHARED) {
                    // Shared folders upload ONLY to the TeleDrive Shared Telegram channel (never Private)
                    if (telegramClient == null) {
                        failCount++
                        persist(store.loadEntries().map {
                            if (it.id == item.id) it.copy(isUploading = false, isCloudSynced = false) else it
                        })
                        Toast.makeText(context, "Telegram client unavailable for Shared upload", Toast.LENGTH_LONG).show()
                        continue
                    }
                    var targetChatId = ensureWritableSharedChannel(parent?.sharedChatId)
                    if (targetChatId == null || targetChatId == 0L) {
                        failCount++
                        persist(store.loadEntries().map {
                            if (it.id == item.id) it.copy(isUploading = false, isCloudSynced = false) else it
                        })
                        continue
                    }
                    val folderName = parent?.name ?: "Shared"
                    var uploadedMsgId: Long? = null
                    suspend fun doSharedUpload(chatId: Long, topicId: Long): Result<Unit> = runCatching {
                        uploadedMsgId = null
                        sharedUploadProgress = sharedUploadProgress + (
                            item.id to Triple(item.name, 0L, item.sizeBytes.coerceAtLeast(0L))
                        )
                        try {
                            telegramClient.uploadDocument(
                                chatId = chatId,
                                localPath = tempFile.absolutePath,
                                fileName = item.name,
                                mimeType = item.mimeType,
                                caption = buildSharedCaption(item, folderName, store.loadEntries()),
                                topicId = topicId
                            ).collect { event ->
                                when (event) {
                                    is TelegramUploadEvent.Progress -> {
                                        sharedUploadProgress = sharedUploadProgress + (
                                            item.id to Triple(item.name, event.transferredBytes, event.totalBytes)
                                        )
                                    }
                                    is TelegramUploadEvent.Completed -> {
                                        uploadedMsgId = event.document.messageId
                                    }
                                    else -> Unit
                                }
                            }
                        } finally {
                            sharedUploadProgress = sharedUploadProgress - item.id
                        }
                    }
                    var sharedTopicId = item.forumTopicId
                    if (sharedTopicId == 0L) {
                        sharedTopicId = item.sharedChatId?.let { targetChatId }.takeIf { it != 0L } ?: 0L
                    }
                    var uploadResult = doSharedUpload(targetChatId, sharedTopicId)
                    if (uploadResult.isFailure && isSharedChannelBrokenError(uploadResult.exceptionOrNull())) {
                        val freshChatId = recreateSharedChannel()
                        if (freshChatId != null && freshChatId != 0L) {
                            targetChatId = freshChatId
                            uploadResult = doSharedUpload(freshChatId, sharedTopicId)
                        }
                    }
                    if (uploadResult.isSuccess && uploadedMsgId != null) {
                        queuedCount++
                        val updatedAfterUpload = store.loadEntries().map {
                            when (it.id) {
                                item.id -> it.copy(
                                    channelType = DriveChannelType.SHARED,
                                    channelCode = DriveEntry.CODE_SHARED,
                                    isShared = true,
                                    sharedChatId = targetChatId,
                                    telegramMessageId = uploadedMsgId,
                                    mirroredToShared = true,
                                    isUploading = false,
                                    isCloudSynced = true
                                )
                                parent?.id -> it.copy(sharedChatId = targetChatId)
                                else -> it
                            }
                        }
                        persist(updatedAfterUpload)
                        publishSharedManifest(targetChatId, updatedAfterUpload)
                    } else {
                        failCount++
                        val errMsg = uploadResult.exceptionOrNull()?.message ?: "Upload did not complete"
                        Toast.makeText(context, "Shared upload failed: $errMsg", Toast.LENGTH_LONG).show()
                        persist(store.loadEntries().map {
                            if (it.id == item.id) it.copy(isUploading = false, isCloudSynced = false) else it
                        })
                    }
                } else {
                    // Private folder upload via TeleDrive FileRepository & TransferRepository
                    val importResult = fileRepo.importLocalFile(
                        localPath = tempFile.absolutePath,
                        folderId = null,
                        displayName = item.name
                    )

                    when (importResult) {
                        is AppResult.Success -> {
                            val cloudFile = importResult.value
                            val enqueueResult = transferRepo.enqueueUpload(cloudFile.id)
                            val isQueued = enqueueResult is AppResult.Success
                            val alreadyBackedUp = cloudFile.hasRemoteCopy
                            persist(
                                store.loadEntries().map {
                                    if (it.id == item.id) {
                                        it.copy(
                                            cloudFileId = cloudFile.id,
                                            telegramMessageId = cloudFile.messageId,
                                            isUploading = isQueued && !alreadyBackedUp,
                                            isCloudSynced = alreadyBackedUp
                                        )
                                    } else it
                                }
                            )
                            if (isQueued || alreadyBackedUp) queuedCount++ else failCount++
                        }
                        is AppResult.Failure -> {
                            failCount++
                            persist(store.loadEntries().map { if (it.id == item.id) it.copy(isUploading = false, isCloudSynced = false) else it })
                        }
                    }
                }
            }

            val summary = buildString {
                if (queuedCount > 0) append("$queuedCount file(s) queued for cloud upload")
                if (failCount > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("$failCount failed")
                }
            }
            if (summary.isNotEmpty()) {
                Toast.makeText(context, summary, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val breadcrumbs = remember(entries, currentFolderId) {
        val map = entries.associateBy { it.id }
        val chain = mutableListOf<DriveEntry>()
        var cursor = currentFolderId
        var guard = 0
        while (cursor != null && guard++ < 32) {
            val folder = map[cursor] ?: break
            chain.add(folder)
            cursor = folder.parentId
        }
        chain.reversed()
    }

    val visibleItems = remember(entries, currentFolderId, currentUserId, activeTab, searchQuery, sortField, sortAscending, activeTypeFilter) {
        val byId = entries.associateBy { it.id }
        val filtered = entries.filter { item ->
            val trashMatch = if (showingTrash) item.isTrashed else !item.isTrashed
            if (!trashMatch) return@filter false
            if (!hasAccessToEntry(item, byId, currentUserId)) return@filter false
            when (activeTab) {
                DriveNavTab.HOME -> {
                    if (searchQuery.isBlank() && item.parentId != currentFolderId) return@filter false
                }
                DriveNavTab.RECENT -> {
                    if (item.isFolder && searchQuery.isBlank()) return@filter false
                }
                DriveNavTab.STARRED -> {
                    if (!item.isStarred) return@filter false
                }
                DriveNavTab.TRASH -> Unit
                DriveNavTab.PROFILE -> Unit
            }
            if (searchQuery.isNotBlank() && !item.name.contains(searchQuery.trim(), ignoreCase = true)) return@filter false
            if (activeTypeFilter != DriveTypeFilter.ALL) {
                if (item.isFolder) return@filter false
                val match = when (activeTypeFilter) {
                    DriveTypeFilter.ALL -> true
                    DriveTypeFilter.PHOTOS -> item.kind == DriveItemKind.IMAGE
                    DriveTypeFilter.VIDEOS -> item.kind == DriveItemKind.VIDEO
                    DriveTypeFilter.AUDIO -> item.kind == DriveItemKind.AUDIO
                    DriveTypeFilter.DOCS -> item.kind == DriveItemKind.DOCUMENT || item.kind == DriveItemKind.ARCHIVE || item.kind == DriveItemKind.APK || item.kind == DriveItemKind.OTHER
                }
                if (!match) return@filter false
            }
            true
        }
        if (activeTab == DriveNavTab.RECENT) {
            filtered.sortedByDescending { it.lastOpenedAt }
        } else {
            val baseComparator: Comparator<DriveEntry> = when (sortField) {
                DriveSortField.NAME -> compareBy { it.name.lowercase(Locale.getDefault()) }
                DriveSortField.DATE_MODIFIED -> compareBy { it.modifiedAt }
                DriveSortField.SIZE -> compareBy { it.sizeBytes }
                DriveSortField.TYPE -> compareBy { it.kind.name }
            }
            val finalComparator = if (sortAscending) baseComparator else baseComparator.reversed()
            filtered.sortedWith(
                compareByDescending<DriveEntry> { it.isFolder && it.isPinned }
                    .thenByDescending { it.isFolder }
                    .then(finalComparator)
            )
        }
    }

    LaunchedEffect(entries, currentFolderId, currentUserId) {
        val activeId = currentFolderId ?: return@LaunchedEffect
        val byId = entries.associateBy { it.id }
        val activeFolder = byId[activeId]
        if (activeFolder == null || !hasAccessToEntry(activeFolder, byId, currentUserId)) {
            currentFolderId = null
            selectedIds = emptySet()
            Toast.makeText(context, "You no longer have access to this folder", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(activeTab) {
        if (activeTab != DriveNavTab.HOME) {
            currentFolderId = null
            selectedIds = emptySet()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = DarkBg,
        contentColor = DarkTextPrimary,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkBg)
                    .statusBarsPadding()
            ) {
                // Pill Search Bar + Upload Progress button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(DarkTopBar)
                            .border(1.dp, DarkBorder.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    DriveHaptics.tap(view)
                                    when {
                                        selectedIds.isNotEmpty() -> selectedIds = emptySet()
                                        currentFolderId != null -> currentFolderId = breadcrumbs.dropLast(1).lastOrNull()?.id
                                        activeTab != DriveNavTab.HOME -> activeTab = DriveNavTab.HOME
                                        else -> onBackToGallery()
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (selectedIds.isNotEmpty()) Icons.Rounded.Close else Icons.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = DarkTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(Modifier.width(4.dp))

                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = when {
                                            selectedIds.isNotEmpty() -> "${selectedIds.size} ${AppI18n.tr("selected_suffix")}"
                                            breadcrumbs.isNotEmpty() -> "${AppI18n.tr("search_in")} ${breadcrumbs.last().name}"
                                            activeTab == DriveNavTab.RECENT -> AppI18n.tr("search_recent")
                                            activeTab == DriveNavTab.STARRED -> AppI18n.tr("search_starred")
                                            showingTrash -> AppI18n.tr("search_trash")
                                            else -> AppI18n.tr("search_drive")
                                        },
                                        color = DarkTextSecondary,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = DarkTextPrimary,
                                        fontSize = 15.sp
                                    ),
                                    cursorBrush = SolidColor(DarkAccent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        DriveHaptics.tap(view)
                                        searchQuery = ""
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = DarkTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = DarkTextSecondary,
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .size(20.dp)
                                )
                            }
                        }
                    }

                    // Discord-style Folder Chat button with unread badge
                    val activeFolderForChat = currentFolder
                    val canShowFolderChat = activeFolderForChat != null && (
                        activeFolderForChat.chatMode != "HIDDEN" ||
                            isCurrentUserAdmin ||
                            activeFolderForChat.uploaderUserId == currentUserId ||
                            activeFolderForChat.memberRoles[currentUserId] in setOf("OWNER", "ADMIN")
                    )
                    if (canShowFolderChat && activeFolderForChat != null) {
                        var unreadChat by remember(activeFolderForChat.id) {
                            mutableStateOf(DriveChatStorage.unreadCount(context, activeFolderForChat, currentUserId))
                        }
                        LaunchedEffect(activeFolderForChat.id, chatTarget) {
                            unreadChat = DriveChatStorage.unreadCount(context, activeFolderForChat, currentUserId)
                            if (chatTarget == null && telegramClient != null) {
                                val sChatId = activeFolderForChat.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
                                if (sChatId != null && sChatId != 0L) {
                                    while (chatTarget == null) {
                                        runCatching {
                                            DriveChatStorage.syncPull(context, telegramClient, sChatId, activeFolderForChat)
                                            unreadChat = DriveChatStorage.unreadCount(context, activeFolderForChat, currentUserId)
                                        }
                                        kotlinx.coroutines.delay(5000L)
                                    }
                                }
                            }
                        }
                        Box(modifier = Modifier.size(42.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(DarkTopBar)
                                    .border(1.dp, DarkBorder.copy(alpha = 0.6f), CircleShape)
                                    .clickable {
                                        DriveHaptics.tap(view)
                                        chatTarget = activeFolderForChat
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forum,
                                    contentDescription = AppI18n.tr("folder_chat"),
                                    tint = DarkTextPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            if (unreadChat > 0) {
                                val badgeText = if (unreadChat > 99) "99+" else unreadChat.toString()
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 4.dp, y = (-3).dp)
                                        .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF453A))
                                        .border(1.5.dp, DarkBg, CircleShape)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = badgeText,
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 10.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Upload Progress / Transfers button with live badge
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(DarkTopBar)
                            .border(1.dp, DarkBorder.copy(alpha = 0.6f), CircleShape)
                            .clickable(enabled = !isSyncingShared) {
                                DriveHaptics.tap(view)
                                scope.launch {
                                    val msg = pullSharedManifest()
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSyncingShared) {
                            CircularProgressIndicator(color = DarkAccent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Sync shared folders",
                                tint = DarkTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                                        Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(DarkTopBar)
                            .border(
                                1.dp,
                                if (activeTransferCount > 0) DarkAccent.copy(alpha = 0.7f) else DarkBorder.copy(alpha = 0.6f),
                                CircleShape
                            )
                            .clickable {
                                DriveHaptics.tap(view)
                                showTransfersDialog = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = "Upload progress",
                            tint = if (activeTransferCount > 0) DarkAccent else DarkTextPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                        if (activeTransferCount > 0 || failedTransfers.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 6.dp, end = 6.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(if (failedTransfers.isNotEmpty() && activeTransferCount == 0) DarkDanger else DarkAccent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (if (activeTransferCount > 0) activeTransferCount else failedTransfers.size).coerceAtMost(9).toString(),
                                    color = if (failedTransfers.isNotEmpty() && activeTransferCount == 0) Color.White else DarkOnAccent,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Top-right 3-dot menu button
                    Box {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(DarkTopBar)
                                .border(1.dp, DarkBorder, CircleShape)
                                .clickable {
                                    DriveHaptics.tap(view)
                                    showHeaderMenu = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = DarkTextPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showHeaderMenu,
                            onDismissRequest = { showHeaderMenu = false },
                            containerColor = DarkDialog,
                            modifier = Modifier.border(1.dp, DarkBorder, RoundedCornerShape(16.dp))
                        ) {
                            if (currentFolder?.isShared == true && !showingTrash) {
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("members")) },
                                    leadingIcon = { Icon(Icons.Rounded.FolderShared, contentDescription = null) },
                                    colors = darkMenuItemColors(),
                                    onClick = {
                                        DriveHaptics.tap(view)
                                        showHeaderMenu = false
                                        showMembersDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("add_people_cap")) },
                                    leadingIcon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                                    colors = darkMenuItemColors(),
                                    onClick = {
                                        DriveHaptics.tap(view)
                                        showHeaderMenu = false
                                        shareTarget = currentFolder
                                    }
                                )
                            }
                            if (activeTab == DriveNavTab.HOME && visibleItems.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("select_all")) },
                                    leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
                                    colors = darkMenuItemColors(),
                                    onClick = {
                                        DriveHaptics.tap(view)
                                        showHeaderMenu = false
                                        selectedIds = visibleItems.map { it.id }.toSet()
                                    }
                                )
                            }
                            if (activeTab == DriveNavTab.HOME) {
                                DropdownMenuItem(
                                    text = { Text(AppI18n.tr("storage_info")) },
                                    leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null) },
                                    colors = darkMenuItemColors(),
                                    onClick = {
                                        DriveHaptics.tap(view)
                                        showHeaderMenu = false
                                        showStorageInfoDialog = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(AppI18n.tr("settings")) },
                                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                                colors = darkMenuItemColors(),
                                onClick = {
                                    DriveHaptics.tap(view)
                                    showHeaderMenu = false
                                    showDriveSettingsDialog = true
                                }
                            )
                        }
                    }
                }

                // Breadcrumb path when inside a folder
                if (breadcrumbs.isNotEmpty() && !showingTrash) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Drive",
                            color = DarkTextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable {
                                DriveHaptics.tap(view)
                                currentFolderId = null
                            }
                        )
                        breadcrumbs.forEachIndexed { idx, crumb ->
                            Text("/", color = DarkTextSecondary.copy(alpha = 0.5f), fontSize = 13.sp)
                            val isLast = idx == breadcrumbs.lastIndex
                            Text(
                                text = crumb.name,
                                color = if (isLast) DarkTextPrimary else DarkTextSecondary,
                                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable {
                                    DriveHaptics.tap(view)
                                    currentFolderId = crumb.id
                                }
                            )
                        }
                    }
                }

                // Inside a Shared folder: compact bar to add people / manage invite link
                if (currentFolder?.channelType == DriveChannelType.SHARED && !showingTrash) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DarkSharedTint.copy(alpha = 0.12f))
                            .border(1.dp, DarkSharedTint.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .clickable {
                                DriveHaptics.tap(view)
                                shareTarget = currentFolder
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderShared,
                                contentDescription = null,
                                tint = DarkSharedTint,
                                modifier = Modifier.size(18.dp)
                            )
                            val memberCount = currentFolder.sharedMemberIds.size
                            Text(
                                text = if (memberCount == 0) {
                                    AppI18n.tr("shared_folder_only_you")
                                } else {
                                    String.format(java.util.Locale.getDefault(), AppI18n.tr("shared_folder_members"), memberCount)
                                },
                                color = DarkTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = null,
                                tint = DarkSharedTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = AppI18n.tr("add_people"),
                                color = DarkSharedTint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Toolbar: Sort pill on left, segmented List/Grid toggle on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    DriveHaptics.tap(view)
                                    if (activeTab != DriveNavTab.RECENT) showSortMenu = true
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (activeTab == DriveNavTab.RECENT) {
                                    AppI18n.tr("latest")
                                } else when (sortField) {
                                    DriveSortField.NAME -> AppI18n.tr("sort_name")
                                    DriveSortField.DATE_MODIFIED -> AppI18n.tr("sort_modified")
                                    DriveSortField.SIZE -> AppI18n.tr("sort_size")
                                    DriveSortField.TYPE -> AppI18n.tr("sort_type")
                                },
                                color = DarkTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (activeTab != DriveNavTab.RECENT) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(DarkSurfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                        contentDescription = "Sort order",
                                        tint = DarkTextPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = DarkDialog
                        ) {
                            listOf(
                                DriveSortField.NAME to AppI18n.tr("sort_name"),
                                DriveSortField.DATE_MODIFIED to AppI18n.tr("sort_date_modified"),
                                DriveSortField.SIZE to AppI18n.tr("sort_size"),
                                DriveSortField.TYPE to AppI18n.tr("sort_type")
                            ).forEach { (field, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    colors = darkMenuItemColors(if (sortField == field) DarkAccent else DarkTextPrimary),
                                    onClick = {
                                        DriveHaptics.tap(view)
                                        if (sortField == field) {
                                            sortAscending = !sortAscending
                                        } else {
                                            sortField = field
                                            sortAscending = true
                                        }
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Segmented List / Grid toggle pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(DarkTopBar)
                            .border(1.dp, DarkBorder.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val isList = viewMode == DriveViewMode.LIST
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isList) DarkAccentSoft else Color.Transparent)
                                .clickable {
                                    DriveHaptics.tap(view)
                                    viewMode = DriveViewMode.LIST
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ViewList,
                                contentDescription = "List view",
                                tint = if (isList) DarkTextPrimary else DarkTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (!isList) DarkAccentSoft else Color.Transparent)
                                .clickable {
                                    DriveHaptics.tap(view)
                                    viewMode = DriveViewMode.GRID
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = "Grid view",
                                tint = if (!isList) DarkTextPrimary else DarkTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                // Quick File Type Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DriveTypeFilter.values().forEach { filter ->
                        val selected = activeTypeFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (selected) DarkAccent else DarkTopBar)
                                .border(
                                    1.dp,
                                    if (selected) DarkAccent else DarkBorder.copy(alpha = 0.6f),
                                    RoundedCornerShape(20.dp)
                                )
                                .clickable {
                                    DriveHaptics.tap(view)
                                    activeTypeFilter = filter
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = when (filter) {
                                    DriveTypeFilter.ALL -> AppI18n.tr("filter_all")
                                    DriveTypeFilter.PHOTOS -> AppI18n.tr("filter_photos")
                                    DriveTypeFilter.VIDEOS -> AppI18n.tr("filter_videos")
                                    DriveTypeFilter.AUDIO -> AppI18n.tr("filter_audio")
                                    DriveTypeFilter.DOCS -> AppI18n.tr("filter_docs")
                                },
                                color = if (selected) DarkOnAccent else DarkTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (activeTab == DriveNavTab.HOME && selectedIds.isEmpty()) {
                Box {
                    FloatingActionButton(
                        onClick = {
                            DriveHaptics.tap(view)
                            showFabMenu = true
                        },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = DarkAccent,
                        contentColor = DarkOnAccent,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add", modifier = Modifier.size(26.dp))
                    }
                    DropdownMenu(
                        expanded = showFabMenu,
                        onDismissRequest = { showFabMenu = false },
                        containerColor = DarkDialog
                    ) {
                        DropdownMenuItem(
                            text = { Text(AppI18n.tr("new_folder")) },
                            leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
                            colors = darkMenuItemColors(),
                            onClick = {
                                DriveHaptics.tap(view)
                                showFabMenu = false
                                showCreateFolderDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(AppI18n.tr("upload_file")) },
                            leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                            colors = darkMenuItemColors(),
                            onClick = {
                                DriveHaptics.tap(view)
                                showFabMenu = false
                                uploadLauncher.launch(arrayOf("*/*"))
                            }
                        )

                    }
                }
            }
        },
        bottomBar = {
            if (selectedIds.isNotEmpty()) {
                val chosen = entries.filter { it.id in selectedIds }
                Surface(
                    color = DarkBottomBar,
                    contentColor = DarkTextPrimary,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showingTrash) {
                            TextButton(
                                onClick = {
                                    DriveHaptics.confirmAction(context)
                                    val restoreSet = chosen.map { it.id }.toSet()
                                    persist(
                                        entries.map {
                                            if (it.id in restoreSet) it.copy(trashedAt = null, parentId = it.originalParentId) else it
                                        }
                                    )
                                    selectedIds = emptySet()
                                    Toast.makeText(context, "${chosen.size} item(s) restored", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = DarkAccent)
                            ) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Restore")
                            }
                            TextButton(
                                onClick = {
                                    DriveHaptics.deleteWarning(context)
                                    permanentDeleteTargets = chosen
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = DarkDanger)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Delete Forever")
                            }
                        } else {
                            if (chosen.size == 1) {
                                val first = chosen.first()
                                IconButton(onClick = { toggleStar(first); selectedIds = emptySet() }) {
                                    Icon(
                                        if (first.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                        contentDescription = "Star",
                                        tint = if (first.isStarred) DarkStarGold else DarkTextPrimary
                                    )
                                }
                                IconButton(onClick = {
                                    DriveHaptics.tap(view)
                                    renameTarget = first
                                }) {
                                    Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename", tint = DarkTextPrimary)
                                }
                                IconButton(onClick = {
                                    DriveHaptics.tap(view)
                                    moveTarget = first
                                }) {
                                    Icon(Icons.Rounded.DriveFileMove, contentDescription = "Move", tint = DarkTextPrimary)
                                }
                                IconButton(onClick = {
                                    DriveHaptics.tap(view)
                                    shareTarget = first
                                }) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share", tint = DarkTextPrimary)
                                }
                            }
                            IconButton(
                                onClick = {
                                    val allowed = chosen.filter { it.canDelete(currentUserId, isCurrentUserAdmin) }
                                    if (allowed.isEmpty()) {
                                        DriveHaptics.deleteWarning(context)
                                        Toast.makeText(context, "You can only delete your own files", Toast.LENGTH_SHORT).show()
                                    } else {
                                        DriveHaptics.deleteWarning(context)
                                        deleteConfirmTargets = allowed
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = DarkDanger)
                            }
                        }
                    }
                }
            } else {
                // Bottom Navigation: Home, Recent, Starred, Trash
                Surface(
                    color = DarkBottomBar,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomNavItem(
                            icon = Icons.Rounded.Home,
                            label = AppI18n.tr("home"),
                            selected = activeTab == DriveNavTab.HOME,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.HOME
                                currentFolderId = null
                            }
                        )
                        BottomNavItem(
                            icon = Icons.Rounded.History,
                            label = AppI18n.tr("recent"),
                            selected = activeTab == DriveNavTab.RECENT,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.RECENT
                                currentFolderId = null
                            }
                        )
                        BottomNavItem(
                            icon = Icons.Rounded.StarOutline,
                            label = AppI18n.tr("starred"),
                            selected = activeTab == DriveNavTab.STARRED,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.STARRED
                                currentFolderId = null
                            }
                        )
                        BottomNavItem(
                            icon = Icons.Rounded.DeleteOutline,
                            label = AppI18n.tr("trash"),
                            selected = activeTab == DriveNavTab.TRASH,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.TRASH
                                currentFolderId = null
                            }
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    DriveHaptics.tap(view)
                                    activeTab = DriveNavTab.PROFILE
                                    currentFolderId = null
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            ProfileAvatarView(
                                userId = currentUserId,
                                name = myDriveProfile.effectiveDisplayName("Me"),
                                photoPath = myDriveProfile.avatarPath,
                                customColorHex = myDriveProfile.avatarColorHex,
                                size = 24.dp,
                                borderWidth = if (activeTab == DriveNavTab.PROFILE) 2.dp else 1.dp,
                                borderColor = if (activeTab == DriveNavTab.PROFILE) DarkTextPrimary else DarkBorder
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = AppI18n.tr("profile"),
                                color = if (activeTab == DriveNavTab.PROFILE) DarkTextPrimary else DarkTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (activeTab == DriveNavTab.PROFILE) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBg)
                .padding(innerPadding)
        ) {
            if (activeTab == DriveNavTab.PROFILE) {
                val activeSharedId = store.sharedChannelId().takeIf { it != 0L }
                val trashedSet = remember(entries) { entries.filter { it.isTrashed }.map { it.id }.toSet() }
                Box(modifier = Modifier.fillMaxSize().background(DarkBg).zIndex(20f)) {
                    DriveProfileTabContent(
                        currentUserId = currentUserId,
                        currentUsername = myDriveProfile.username,
                        sharedChatId = activeSharedId,
                        telegramClient = telegramClient,
                        trashedDriveIds = trashedSet,
                        onProfileUpdated = { myDriveProfile = it }
                    )
                }
            }
            if (visibleItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(DarkCard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (activeTab) {
                                DriveNavTab.TRASH -> Icons.Rounded.DeleteOutline
                                DriveNavTab.PROFILE -> Icons.Rounded.FolderOpen
                                DriveNavTab.STARRED -> Icons.Rounded.StarOutline
                                DriveNavTab.RECENT -> Icons.Rounded.History
                                DriveNavTab.HOME -> Icons.Rounded.FolderOpen
                            },
                            contentDescription = null,
                            tint = DarkTextSecondary.copy(alpha = 0.75f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = when (activeTab) {
                            DriveNavTab.TRASH -> AppI18n.tr("trash_empty")
                            DriveNavTab.PROFILE -> AppI18n.tr("profile")
                            DriveNavTab.STARRED -> AppI18n.tr("no_starred")
                            DriveNavTab.RECENT -> AppI18n.tr("no_recent")
                            DriveNavTab.HOME -> AppI18n.tr("no_home")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = DarkTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when (activeTab) {
                            DriveNavTab.TRASH -> AppI18n.tr("trash_empty_sub")
                            DriveNavTab.PROFILE -> ""
                            DriveNavTab.STARRED -> AppI18n.tr("no_starred_sub")
                            DriveNavTab.RECENT -> AppI18n.tr("no_recent_sub")
                            DriveNavTab.HOME -> AppI18n.tr("no_home_sub")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkTextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                AnimatedContent(
                    targetState = viewMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "driveViewMode"
                ) { mode ->
                    if (mode == DriveViewMode.LIST) {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(visibleItems, key = { it.id }) { item ->
                                val isSelected = item.id in selectedIds
                                DriveListRow(
                                    item = item,
                                    isSelected = isSelected,
                                    showingTrash = showingTrash,
                                    containerColor = if (isSelected) DarkCardSelected else DarkCard,
                                    onClick = {
                                        DriveHaptics.tap(view)
                                        if (selectedIds.isNotEmpty()) {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        } else if (item.isFolder && !showingTrash) {
                                            activeTab = DriveNavTab.HOME
                                            currentFolderId = item.id
                                        } else {
                                            markOpened(item)
                                            openEntry(context, item)
                                        }
                                    },
                                    onLongClick = {
                                        DriveHaptics.select(view)
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    },
                                    onToggleStar = { toggleStar(item) },
                                    onDetails = { detailsTarget = item },
                                    onOpenChat = { chatTarget = item },
                                    onFolderSettings = { folderSettingsTarget = item },
                                    onRename = { renameTarget = item },
                                    onMove = { moveTarget = item },
                                    onShare = { shareTarget = item },
                                    onDownload = {
                                        markOpened(item)
                                        openEntry(context, item)
                                    },
                                    onDelete = {
                                        if (showingTrash) {
                                            DriveHaptics.deleteWarning(context)
                                            permanentDeleteTargets = listOf(item)
                                        } else if (item.canDelete(currentUserId, isCurrentUserAdmin)) {
                                            DriveHaptics.deleteWarning(context)
                                            deleteConfirmTargets = listOf(item)
                                        } else if (item.isFolder && item.isShared && currentUserId != 0L && item.uploaderUserId != currentUserId) {
                                            DriveHaptics.deleteWarning(context)
                                            leaveFolderTarget = item
                                        } else {
                                            DriveHaptics.deleteWarning(context)
                                            Toast.makeText(context, "You can only delete your own files", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onRestore = {
                                        DriveHaptics.confirmAction(context)
                                        persist(
                                            entries.map {
                                                if (it.id == item.id) it.copy(trashedAt = null, parentId = it.originalParentId) else it
                                            }
                                        )
                                        Toast.makeText(context, "${item.name} restored", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(visibleItems, key = { it.id }) { item ->
                                val isSelected = item.id in selectedIds
                                DriveGridCard(
                                    item = item,
                                    isSelected = isSelected,
                                    showingTrash = showingTrash,
                                    containerColor = if (isSelected) DarkCardSelected else DarkCard,
                                    onClick = {
                                        DriveHaptics.tap(view)
                                        if (selectedIds.isNotEmpty()) {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        } else if (item.isFolder && !showingTrash) {
                                            activeTab = DriveNavTab.HOME
                                            currentFolderId = item.id
                                        } else {
                                            markOpened(item)
                                            openEntry(context, item)
                                        }
                                    },
                                    onLongClick = {
                                        DriveHaptics.select(view)
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    },
                                    onToggleStar = { toggleStar(item) },
                                    onTogglePin = {
                                        val nextList = entries.map {
                                            if (it.id == item.id) it.copy(isPinned = !it.isPinned) else it
                                        }
                                        persist(nextList)
                                        val chId = item.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
                                        if (item.channelType == DriveChannelType.SHARED && chId != null) {
                                            scope.launch { publishSharedManifest(chId, nextList) }
                                        }
                                    },
                                    onDetails = { detailsTarget = item },
                                    onOpenChat = { chatTarget = item },
                                    onFolderSettings = { folderSettingsTarget = item },
                                    onRename = { renameTarget = item },
                                    onMove = { moveTarget = item },
                                    onShare = { shareTarget = item },
                                    onDownload = {
                                        markOpened(item)
                                        openEntry(context, item)
                                    },
                                    onDelete = {
                                        if (showingTrash) {
                                            DriveHaptics.deleteWarning(context)
                                            permanentDeleteTargets = listOf(item)
                                        } else if (item.canDelete(currentUserId, isCurrentUserAdmin)) {
                                            DriveHaptics.deleteWarning(context)
                                            deleteConfirmTargets = listOf(item)
                                        } else if (item.isFolder && item.isShared && currentUserId != 0L && item.uploaderUserId != currentUserId) {
                                            DriveHaptics.deleteWarning(context)
                                            leaveFolderTarget = item
                                        } else {
                                            DriveHaptics.deleteWarning(context)
                                            Toast.makeText(context, "You can only delete your own files", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onRestore = {
                                        DriveHaptics.confirmAction(context)
                                        persist(
                                            entries.map {
                                                if (it.id == item.id) it.copy(trashedAt = null, parentId = it.originalParentId) else it
                                            }
                                        )
                                        Toast.makeText(context, "${item.name} restored", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog: Upload Progress / Transfers
    if (showTransfersDialog) {
        AlertDialog(
            onDismissRequest = { showTransfersDialog = false },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(AppI18n.tr("uploads_transfers"), color = DarkTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    if (activeTransferCount > 0) {
                        Text(
                            text = "$activeTransferCount active",
                            color = DarkAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            text = {
                val allEmpty = activeTransfers.isEmpty() && sharedUploadProgress.isEmpty() && failedTransfers.isEmpty() && completedTransfers.isEmpty()
                if (allEmpty) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = DarkTextSecondary.copy(alpha = 0.6f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No active uploads",
                            color = DarkTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Files uploaded in Drive will show their live cloud backup progress here.",
                            color = DarkTextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeTransfers.isNotEmpty() || sharedUploadProgress.isNotEmpty()) {
                            item {
                                Text("Uploading", color = DarkAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            items(sharedUploadProgress.entries.toList(), key = { "shared_${it.key}" }) { (_, info) ->
                                val (fileName, transferred, total) = info
                                val fraction = if (total > 0L) (transferred.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                val pct = (fraction * 100f).toInt()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1F1F24))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = fileName,
                                            color = DarkTextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "$pct%",
                                            color = DarkAccent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = DarkAccent,
                                        trackColor = DarkBorder
                                    )
                                }
                            }
                            items(activeTransfers, key = { it.id }) { task ->
                                TransferProgressRow(
                                    task = task,
                                    isFailed = false,
                                    isDone = false,
                                    onCancel = {
                                        scope.launch { transferRepo?.cancel(task.id) }
                                    },
                                    onRetry = {}
                                )
                            }
                        }
                        if (failedTransfers.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text("Failed", color = DarkDanger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            items(failedTransfers, key = { it.id }) { task ->
                                TransferProgressRow(
                                    task = task,
                                    isFailed = true,
                                    isDone = false,
                                    onCancel = {
                                        scope.launch { transferRepo?.cancel(task.id) }
                                    },
                                    onRetry = {
                                        scope.launch { transferRepo?.retry(task.id) }
                                    }
                                )
                            }
                        }
                        if (completedTransfers.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text(AppI18n.tr("completed"), color = DarkSuccess, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            items(completedTransfers.take(10), key = { it.id }) { task ->
                                TransferProgressRow(
                                    task = task,
                                    isFailed = false,
                                    isDone = true,
                                    onCancel = {},
                                    onRetry = {}
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showTransfersDialog = false },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = DarkOnAccent)
                ) { Text(AppI18n.tr("close")) }
            },
            dismissButton = if (completedTransfers.isNotEmpty()) {
                {
                    TextButton(
                        onClick = { scope.launch { transferRepo?.clearFinished() } },
                        colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                    ) { Text(AppI18n.tr("clear_finished")) }
                }
            } else null
        )
    }

    // Dialog: New Folder (defaults to Private; toggle Shared folder; inherits Shared inside a Shared folder)
    if (showCreateFolderDialog) {
        val parentIsShared = currentFolder?.channelType == DriveChannelType.SHARED
        var folderName by remember { mutableStateOf("") }
        var isSharedFolder by remember(parentIsShared) { mutableStateOf(parentIsShared) }

        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text(AppI18n.tr("new_folder"), color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = folderName,
                        onValueChange = { folderName = it },
                        label = { Text(AppI18n.tr("folder_name_label")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DarkSurfaceElevated)
                            .border(1.dp, if (isSharedFolder) DarkSharedTint.copy(alpha = 0.6f) else DarkBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppI18n.tr("shared_folder_label"),
                                color = DarkTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = when {
                                    parentIsShared -> AppI18n.tr("inherits_shared_sub")
                                    isSharedFolder -> AppI18n.tr("synced_shared_sub")
                                    else -> AppI18n.tr("private_personal_sub")
                                },
                                color = DarkTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = isSharedFolder,
                            enabled = !parentIsShared,
                            onCheckedChange = {
                                DriveHaptics.tap(view)
                                isSharedFolder = it
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = DarkSharedTint,
                                uncheckedThumbColor = DarkTextSecondary,
                                uncheckedTrackColor = DarkCard,
                                uncheckedBorderColor = DarkBorder,
                                disabledCheckedThumbColor = Color.White.copy(alpha = 0.8f),
                                disabledCheckedTrackColor = DarkSharedTint.copy(alpha = 0.6f)
                            )
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = folderName.trim()
                        if (trimmed.isNotEmpty()) {
                            val finalShared = parentIsShared || isSharedFolder
                            val type = if (finalShared) DriveChannelType.SHARED else DriveChannelType.PRIVATE
                            val code = if (finalShared) DriveEntry.CODE_SHARED else DriveEntry.CODE_PRIVATE
                            val now = System.currentTimeMillis()
                            val inheritedChatId = if (parentIsShared) currentFolder?.sharedChatId else null
                            val inheritedInvite = if (parentIsShared) currentFolder?.inviteLink else null
                            val newFolder = DriveEntry(
                                name = trimmed,
                                parentId = currentFolderId,
                                channelType = type,
                                channelCode = code,
                                kind = DriveItemKind.FOLDER,
                                isCloudSynced = true,
                                uploaderUserId = currentUserId,
                                uploaderName = myDriveProfile.nickname.ifBlank { "Member" },
                                createdAt = now,
                                modifiedAt = now,
                                lastOpenedAt = now,
                                isShared = finalShared,
                                sharedChatId = inheritedChatId,
                                inviteLink = inheritedInvite,
                                sharedMemberIds = if (finalShared && currentUserId != 0L) setOf(currentUserId) else emptySet(),
                                memberRoles = if (finalShared && currentUserId != 0L) mapOf(currentUserId to "OWNER") else emptyMap()
                            )
                            DriveHaptics.confirmAction(context)
                            persist(listOf(newFolder) + entries)
                            showCreateFolderDialog = false
                            val info = if (finalShared) "Shared folder \"$trimmed\" created" else "Folder \"$trimmed\" created"
                            Toast.makeText(context, info, Toast.LENGTH_SHORT).show()

                            // Reuse ONE single Telegram Shared channel across all Shared folders
                            if (finalShared && inheritedChatId == null && telegramClient != null) {
                                scope.launch {
                                    val chatId = sharedCreateLock.withLock {
                                        val prevId = store.sharedChannelId()
                                        val ownedId = ensureSharedLocked()
                                        if (ownedId != null && ownedId != 0L) {
                                            if (ownedId != prevId) {
                                                Toast.makeText(context, "Supergroup 'TeleDrive Shared' ready in your Telegram", Toast.LENGTH_SHORT).show()
                                            }
                                            ownedId
                                        } else {
                                            0L
                                        }
                                    }
                                    if (chatId != 0L) {
                                        val realLink = runCatching {
                                            telegramClient.createChatInviteLink(chatId, trimmed)
                                        }.getOrNull()
                                        val topicId = runCatching {
                                            telegramClient.createForumTopic(chatId, trimmed)
                                        }.getOrDefault(0L)
                                        if (topicId == 0L) {
                                            Toast.makeText(
                                                context,
                                                "Topic could not be created; files will go to the General topic",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                        val ownerName = myDriveProfile.nickname.ifBlank { "Owner" }
                                        val updatedAfterCreate = store.loadEntries().map {
                                            if (it.id == newFolder.id) {
                                                it.copy(
                                                    sharedChatId = chatId,
                                                    inviteLink = realLink,
                                                    forumTopicId = topicId,
                                                    uploaderName = ownerName,
                                                    sharedMemberIds = if (currentUserId != 0L) it.sharedMemberIds + currentUserId else it.sharedMemberIds,
                                                    memberRoles = if (currentUserId != 0L) it.memberRoles + (currentUserId to "OWNER") else it.memberRoles,
                                                    memberProfiles = it.memberProfiles + (currentUserId to ownerName)
                                                )
                                            } else it
                                        }
                                        persist(updatedAfterCreate)
                                        publishSharedManifest(chatId, updatedAfterCreate)
                                        Toast.makeText(context, "Shared folder \"$trimmed\" linked to TeleDrive Shared", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Could not prepare TeleDrive Shared supergroup", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = DarkOnAccent)
                ) {
                    Text(AppI18n.tr("create_btn"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreateFolderDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text(AppI18n.tr("cancel")) }
            }
        )
    }

    // Dialog: Rename
    chatTarget?.let { target ->
        val chId = target.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
        val isAdminForChat = isCurrentUserAdmin ||
            target.uploaderUserId == currentUserId ||
            target.memberRoles[currentUserId] in setOf("OWNER", "ADMIN")
        DriveChatDialog(
            target = target,
            sharedChatId = chId,
            telegramClient = telegramClient,
            currentUserId = currentUserId,
            currentUserName = myDriveProfile.nickname.ifBlank { "Member" },
            isAdminOrOwner = isAdminForChat,
            onUpdateChatMode = { newMode ->
                if (!isAdminForChat) return@DriveChatDialog
                val updated = entries.map {
                    if (it.id == target.id) it.copy(chatMode = newMode) else it
                }
                persist(updated)
                if (target.channelType == DriveChannelType.SHARED && chId != null) {
                    scope.launch { publishSharedManifest(chId, updated) }
                }
            },
            onDismiss = { chatTarget = null }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text(AppI18n.tr("rename"), color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = darkTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty()) {
                            DriveHaptics.confirmAction(context)
                            val updatedAfterRename = entries.map {
                                if (it.id == target.id) it.copy(name = trimmed, modifiedAt = System.currentTimeMillis()) else it
                            }
                            persist(updatedAfterRename)
                            val chId = target.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
                            if (target.channelType == DriveChannelType.SHARED && chId != null) {
                                scope.launch {
                                    if (target.forumTopicId != 0L && telegramClient != null) {
                                        runCatching { telegramClient.editForumTopic(chId, target.forumTopicId, trimmed) }
                                    }
                                    publishSharedManifest(chId, updatedAfterRename)
                                }
                            }
                            renameTarget = null
                            selectedIds = emptySet()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = DarkOnAccent)
                ) { Text(AppI18n.tr("save")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { renameTarget = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text(AppI18n.tr("cancel")) }
            }
        )
    }

    // Dialog: Move
    moveTarget?.let { target ->
        val candidates = entries.filter {
            it.isFolder && !it.isTrashed && it.id != target.id && target.canMoveInto(it.id, it)
        }
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Move \"${target.name}\"", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (target.channelType == DriveChannelType.PRIVATE) {
                        TextButton(
                            onClick = {
                                DriveHaptics.confirmAction(context)
                                persist(entries.map { if (it.id == target.id) it.copy(parentId = null) else it })
                                moveTarget = null
                                selectedIds = emptySet()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = DarkTextPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = DarkAccent)
                            Spacer(Modifier.width(8.dp))
                            Text("Drive Root")
                        }
                    } else {
                        Text(
                            text = AppI18n.tr("shared_move_hint"),
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkTextSecondary
                        )
                    }
                    candidates.forEach { folder ->
                        TextButton(
                            onClick = {
                                DriveHaptics.confirmAction(context)
                                persist(entries.map { if (it.id == target.id) it.copy(parentId = folder.id) else it })
                                moveTarget = null
                                selectedIds = emptySet()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = DarkTextPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                if (folder.isShared) Icons.Rounded.FolderShared else Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = if (folder.isShared) DarkSharedTint else DarkAccent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { moveTarget = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text(AppI18n.tr("close")) }
            }
        )
    }

    // Dialog: Joined Members (Circular PP + @username)
    if (showMembersDialog && currentFolder != null) {
        val folder = currentFolder
        val targetChatId = folder.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
        var membersList by remember(folder.id, targetChatId) { mutableStateOf<List<SharedMemberInfo>>(emptyList()) }
        var memberProfilesMap by remember(folder.id, targetChatId) { mutableStateOf<Map<Long, DriveUserProfile>>(emptyMap()) }
        var isLoadingMembers by remember(folder.id, targetChatId) { mutableStateOf(true) }
        var kickConfirmTarget by remember(folder.id) { mutableStateOf<SharedMemberInfo?>(null) }
        var banConfirmTarget by remember(folder.id) { mutableStateOf<SharedMemberInfo?>(null) }
        var editRightsTarget by remember(folder.id) { mutableStateOf<SharedMemberInfo?>(null) }

        LaunchedEffect(folder.id, targetChatId) {
            isLoadingMembers = true
            val rawMembers = if (targetChatId != null && telegramClient != null) {
                runCatching { telegramClient.getChannelMembers(targetChatId) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val latestFolder = store.loadEntries().firstOrNull { it.id == folder.id } ?: folder
            val fromTelegram = rawMembers.filter { m ->
                m.userId == latestFolder.uploaderUserId ||
                    m.userId in latestFolder.sharedMemberIds ||
                    latestFolder.memberRoles.containsKey(m.userId)
            }
            membersList = if (fromTelegram.isNotEmpty()) {
                fromTelegram
            } else {
                val fallbackIds = linkedSetOf<Long>()
                if (latestFolder.uploaderUserId != 0L) fallbackIds.add(latestFolder.uploaderUserId)
                fallbackIds.addAll(latestFolder.sharedMemberIds)
                fallbackIds.addAll(latestFolder.memberRoles.keys)
                fallbackIds.map { uid ->
                    val isOwner = uid == latestFolder.uploaderUserId || latestFolder.memberRoles[uid] == "OWNER"
                    val profileName = latestFolder.memberProfiles[uid]?.substringBefore("|")?.takeIf { it.isNotBlank() }
                    val display = when {
                        uid == currentUserId -> myDriveProfile.nickname.ifBlank { profileName ?: "You" }
                        profileName != null -> profileName
                        uid == latestFolder.uploaderUserId -> latestFolder.uploaderName.takeIf { it.isNotBlank() && it != "Me" } ?: "Owner"
                        else -> "Member $uid"
                    }
                    SharedMemberInfo(
                        userId = uid,
                        username = null,
                        displayName = display,
                        isCreator = isOwner,
                        isAdmin = isOwner || latestFolder.memberRoles[uid] == "ADMIN"
                    )
                }
            }
            // Load custom TeleDrive profiles so Members tab matches Profile photo & name
            val initialProfiles = linkedMapOf<Long, DriveUserProfile>()
            membersList.forEach { m ->
                initialProfiles[m.userId] = if (m.userId == currentUserId) {
                    myDriveProfile
                } else {
                    DriveProfileStorage.loadLocal(context, m.userId)
                }
            }
            memberProfilesMap = initialProfiles
            isLoadingMembers = false

            // Background sync latest custom profiles from Telegram chat
            if (targetChatId != null && telegramClient != null) {
                val updated = initialProfiles.toMutableMap()
                membersList.forEach { m ->
                    if (m.userId != currentUserId) {
                        val pulled = runCatching {
                            DriveProfileStorage.syncPull(context, telegramClient, targetChatId, m.userId)
                        }.getOrNull()
                        if (pulled != null) {
                            updated[m.userId] = pulled
                        }
                    }
                }
                memberProfilesMap = updated
            }
        }

        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = {
                Text(
                    "${AppI18n.tr("members")} • ${folder.name}",
                    color = DarkTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        isLoadingMembers -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    color = DarkAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Loading members...", color = DarkTextSecondary, fontSize = 13.sp)
                            }
                        }
                        membersList.isEmpty() -> {
                            Text(
                                AppI18n.tr("no_members_yet"),
                                color = DarkTextSecondary,
                                fontSize = 13.sp
                            )
                        }
                        else -> {
                            val latestFolder = entries.firstOrNull { it.id == folder.id } ?: folder
                            val folderMembers = membersList.filter { m ->
                                m.userId == latestFolder.uploaderUserId ||
                                    m.userId in latestFolder.sharedMemberIds ||
                                    latestFolder.memberRoles.containsKey(m.userId)
                            }
                            fun roleOf(m: SharedMemberInfo): String = when {
                                latestFolder.memberRoles[m.userId] == "OWNER" || m.userId == latestFolder.uploaderUserId -> "OWNER"
                                latestFolder.memberRoles[m.userId] != null -> latestFolder.memberRoles[m.userId] ?: "EDITOR"
                                else -> "EDITOR"
                            }
                            val owners = folderMembers.filter { roleOf(it) == "OWNER" }
                            val admins = folderMembers.filter { roleOf(it) == "ADMIN" }
                            val regularMembers = folderMembers.filter { roleOf(it) != "OWNER" && roleOf(it) != "ADMIN" }

                            val sections = buildList {
                                if (owners.isNotEmpty()) add(String.format(java.util.Locale.getDefault(), AppI18n.tr("owner_section"), owners.size) to owners)
                                if (admins.isNotEmpty()) add(String.format(java.util.Locale.getDefault(), AppI18n.tr("admin_section"), admins.size) to admins)
                                if (regularMembers.isNotEmpty()) add(String.format(java.util.Locale.getDefault(), AppI18n.tr("members_section"), regularMembers.size) to regularMembers)
                            }

                            sections.forEach { (header, groupMembers) ->
                                Text(
                                    text = header,
                                    color = DarkTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                                )
                                groupMembers.forEach { member ->
                                    val currentRole = roleOf(member)
                                    var roleMenuOpen by remember(member.userId) { mutableStateOf(false) }
                                    val customProfile = if (member.userId == currentUserId) {
                                        myDriveProfile
                                    } else {
                                        memberProfilesMap[member.userId]
                                    }
                                    val effectiveDisplayName = customProfile?.effectiveDisplayName(member.displayName)
                                        ?: member.displayName
                                    val effectiveAvatarPath = customProfile?.avatarPath
                                        ?.takeIf { it.isNotBlank() && File(it).exists() }
                                        ?: member.photoPath
                                    val avatarBmp = remember(effectiveAvatarPath) {
                                        effectiveAvatarPath?.let { p ->
                                            runCatching { BitmapFactory.decodeFile(p) }.getOrNull()
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(DarkSurfaceElevated)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when (currentRole) {
                                                        "OWNER" -> DarkAccent.copy(alpha = 0.28f)
                                                        "ADMIN" -> DarkSharedTint.copy(alpha = 0.28f)
                                                        else -> DarkBorder
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (avatarBmp != null) {
                                                Image(
                                                    bitmap = avatarBmp.asImageBitmap(),
                                                    contentDescription = effectiveDisplayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                                )
                                            } else {
                                                Text(
                                                    text = effectiveDisplayName.take(1).uppercase(),
                                                    color = DarkTextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = if (!member.username.isNullOrBlank()) "@${member.username}" else effectiveDisplayName,
                                                    color = DarkTextPrimary,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                val (badgeText, badgeColor) = when (currentRole) {
                                                    "OWNER" -> AppI18n.tr("role_owner") to DarkAccent
                                                    "ADMIN" -> AppI18n.tr("role_admin") to DarkSharedTint
                                                    "VIEWER" -> AppI18n.tr("role_viewer") to DarkTextSecondary
                                                    else -> AppI18n.tr("role_editor") to DarkSuccess
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(badgeColor.copy(alpha = 0.18f))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = badgeText,
                                                        color = badgeColor,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            if (!member.username.isNullOrBlank() && effectiveDisplayName != member.username) {
                                                Text(
                                                    text = effectiveDisplayName,
                                                    color = DarkTextSecondary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        val myMemberInfo = membersList.firstOrNull { it.userId == currentUserId }
                                        val myRoleStr = myMemberInfo?.let { roleOf(it) } ?: if (latestFolder.uploaderUserId == currentUserId) "OWNER" else "VIEWER"
                                        val myRank = when (myRoleStr) {
                                            "OWNER" -> 3
                                            "ADMIN" -> 2
                                            "EDITOR" -> 1
                                            else -> 0
                                        }
                                        val targetRank = when (currentRole) {
                                            "OWNER" -> 3
                                            "ADMIN" -> 2
                                            "EDITOR" -> 1
                                            else -> 0
                                        }
                                        if (currentRole != "OWNER" && myRank >= 2 && myRank > targetRank) {
                                            Box {
                                                IconButton(
                                                    onClick = {
                                                        DriveHaptics.tap(view)
                                                        roleMenuOpen = true
                                                    },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MoreVert,
                                                        contentDescription = "Manage member",
                                                        tint = DarkTextSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = roleMenuOpen,
                                                    onDismissRequest = { roleMenuOpen = false },
                                                    containerColor = DarkDialog,
                                                    modifier = Modifier.border(1.dp, DarkBorder, RoundedCornerShape(14.dp))
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text(AppI18n.tr("edit_admin_rights")) },
                                                        colors = darkMenuItemColors(),
                                                        onClick = {
                                                            roleMenuOpen = false
                                                            editRightsTarget = member
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(AppI18n.tr("remove_from_folder"), color = DarkDanger) },
                                                        colors = darkMenuItemColors(),
                                                        onClick = {
                                                            roleMenuOpen = false
                                                            kickConfirmTarget = member
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMembersDialog = false }) {
                    Text(AppI18n.tr("close"), color = DarkAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showMembersDialog = false
                    shareTarget = folder
                }) {
                    Text(AppI18n.tr("add_people_cap"), color = DarkTextSecondary)
                }
            }
        )
        editRightsTarget?.let { target ->
            val targetLabel = if (!target.username.isNullOrBlank()) "@${target.username}" else target.displayName
            var canPost by remember(target.userId) { mutableStateOf(target.canPostMessages) }
            var canEdit by remember(target.userId) { mutableStateOf(target.canEditMessages) }
            var canDelete by remember(target.userId) { mutableStateOf(target.canDeleteMessages) }
            var canInvite by remember(target.userId) { mutableStateOf(target.canInviteUsers) }
            val latestForRights = entries.firstOrNull { it.id == folder.id } ?: folder
            var canRename by remember(target.userId) { mutableStateOf(latestForRights.memberRenameRights[target.userId] == true) }
            var canPromote by remember(target.userId) { mutableStateOf(target.canPromoteMembers) }
            var isSaving by remember(target.userId) { mutableStateOf(false) }
            val callerIsOwner = (latestForRights.uploaderUserId == currentUserId) ||
                (latestForRights.memberRoles[currentUserId] == "OWNER")

            AlertDialog(
                onDismissRequest = { if (!isSaving) editRightsTarget = null },
                containerColor = DarkDialog,
                titleContentColor = DarkTextPrimary,
                textContentColor = DarkTextSecondary,
                shape = RoundedCornerShape(24.dp),
                title = {
                    Text(
                        AppI18n.tr("edit_admin_rights"),
                        color = DarkTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(targetLabel, color = DarkAccent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TextButton(onClick = {
                                canPost = false; canEdit = false; canDelete = false; canInvite = false; canPromote = false
                            }) { Text("View only", fontSize = 11.sp, color = DarkTextSecondary) }
                            TextButton(onClick = {
                                canPost = true; canEdit = true; canDelete = false; canInvite = false; canPromote = false
                            }) { Text("Can edit", fontSize = 11.sp, color = DarkSuccess) }
                            TextButton(onClick = {
                                canPost = true; canEdit = true; canDelete = true; canInvite = true; canPromote = false
                            }) { Text("Admin", fontSize = 11.sp, color = DarkSharedTint) }
                        }
                        @Composable
                        fun RightRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, color = DarkTextPrimary, fontSize = 13.sp)
                                Switch(checked = checked, onCheckedChange = onChange)
                            }
                        }
                        RightRow(AppI18n.tr("right_post"), canPost) { canPost = it }
                        RightRow(AppI18n.tr("right_edit"), canEdit) { canEdit = it }
                        RightRow(AppI18n.tr("right_delete"), canDelete) { canDelete = it }
                        RightRow(AppI18n.tr("right_rename"), canRename) { canRename = it }
                        RightRow(AppI18n.tr("right_invite"), canInvite) { canInvite = it }
                        if (callerIsOwner) {
                            RightRow(AppI18n.tr("right_promote"), canPromote) { canPromote = it }
                        }
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = {
                                editRightsTarget = null
                                banConfirmTarget = target
                            }
                        ) {
                            Text(AppI18n.tr("ban_from_folder"), color = DarkDanger, fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(enabled = !isSaving, onClick = { editRightsTarget = null }) {
                        Text(AppI18n.tr("cancel"), color = DarkTextSecondary)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            isSaving = true
                            scope.launch {
                                val chId = targetChatId
                                val res = if (chId != null && telegramClient != null) {
                                    telegramClient.updateMemberRights(
                                        chatId = chId,
                                        userId = target.userId,
                                        canPost = canPost,
                                        canEdit = canEdit,
                                        canDelete = canDelete,
                                        canInvite = canInvite,
                                        canPromote = canPromote
                                    )
                                } else {
                                    Result.failure(IllegalStateException("Shared channel not available"))
                                }
                                isSaving = false
                                if (res.isSuccess) {
                                    val newRole = when {
                                        canInvite || canPromote -> "ADMIN"
                                        canPost || canEdit || canDelete -> "EDITOR"
                                        else -> "VIEWER"
                                    }
                                    membersList = membersList.map {
                                        if (it.userId == target.userId) {
                                            it.copy(
                                                isAdmin = (canPost || canEdit || canDelete || canInvite || canPromote),
                                                canPostMessages = canPost,
                                                canEditMessages = canEdit,
                                                canDeleteMessages = canDelete,
                                                canInviteUsers = canInvite,
                                                canPromoteMembers = canPromote
                                            )
                                        } else it
                                    }
                                    val updatedEntries = entries.map {
                                        if (it.id == folder.id) {
                                            it.copy(
                                                sharedMemberIds = it.sharedMemberIds + target.userId,
                                                memberRoles = it.memberRoles + (target.userId to newRole),
                                                memberRenameRights = it.memberRenameRights + (target.userId to canRename)
                                            )
                                        } else it
                                    }
                                    persist(updatedEntries)
                                    if (chId != null) {
                                        publishSharedManifest(chId, updatedEntries)
                                    }
                                    editRightsTarget = null
                                    Toast.makeText(context, "Updated rights for $targetLabel", Toast.LENGTH_SHORT).show()
                                } else {
                                    val msg = res.exceptionOrNull()?.message ?: "Permission denied by Telegram"
                                    Toast.makeText(context, "Failed: $msg", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) {
                        Text(if (isSaving) "Saving..." else "Save")
                    }
                }
            )
        }

        banConfirmTarget?.let { target ->
            val targetLabel = if (!target.username.isNullOrBlank()) "@${target.username}" else target.displayName
            AlertDialog(
                onDismissRequest = { banConfirmTarget = null },
                containerColor = DarkDialog,
                titleContentColor = DarkTextPrimary,
                textContentColor = DarkTextSecondary,
                shape = RoundedCornerShape(24.dp),
                title = { Text(AppI18n.tr("ban_member_q"), color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
                text = {
                    Text(
                        String.format(java.util.Locale.getDefault(), AppI18n.tr("ban_member_desc"), targetLabel, folder.name),
                        color = DarkTextSecondary,
                        fontSize = 13.sp
                    )
                },
                dismissButton = {
                    TextButton(onClick = { banConfirmTarget = null }) {
                        Text(AppI18n.tr("cancel"), color = DarkTextSecondary)
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = DarkDanger, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            banConfirmTarget = null
                            scope.launch {
                                val chId = targetChatId
                                val banned = Result.success(Unit)
                                if (banned.isSuccess) {
                                    membersList = membersList.filterNot { it.userId == target.userId }
                                    val updatedAfterBan = store.loadEntries().map {
                                        if (it.id == folder.id) {
                                            it.copy(
                                                sharedMemberIds = it.sharedMemberIds - target.userId,
                                                memberRoles = it.memberRoles - target.userId,
                                                memberRenameRights = it.memberRenameRights - target.userId
                                            )
                                        } else it
                                    }
                                    persist(updatedAfterBan)
                                    if (chId != null) publishSharedManifest(chId, updatedAfterBan)
                                    Toast.makeText(context, "Banned $targetLabel", Toast.LENGTH_SHORT).show()
                                } else {
                                    val msg = banned.exceptionOrNull()?.message ?: "Permission denied by Telegram"
                                    Toast.makeText(context, "Could not ban: $msg", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) {
                        Text(AppI18n.tr("ban"))
                    }
                }
            )
        }

        kickConfirmTarget?.let { target ->
            val targetLabel = if (!target.username.isNullOrBlank()) "@${target.username}" else target.displayName
            AlertDialog(
                onDismissRequest = { kickConfirmTarget = null },
                containerColor = DarkDialog,
                titleContentColor = DarkTextPrimary,
                textContentColor = DarkTextSecondary,
                shape = RoundedCornerShape(24.dp),
                title = { Text(AppI18n.tr("remove_member_q"), color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
                text = {
                    Text(
                        String.format(java.util.Locale.getDefault(), AppI18n.tr("remove_member_desc"), targetLabel, folder.name),
                        color = DarkTextSecondary,
                        fontSize = 13.sp
                    )
                },
                dismissButton = {
                    TextButton(onClick = { kickConfirmTarget = null }) {
                        Text(AppI18n.tr("cancel"), color = DarkTextSecondary)
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = DarkDanger, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            kickConfirmTarget = null
                            scope.launch {
                                val chId = targetChatId
                                membersList = membersList.filterNot { it.userId == target.userId }
                                val allNow = store.loadEntries()
                                val byIdNow = allNow.associateBy { it.id }
                                val subtreeIds = mutableSetOf(folder.id)
                                var added = true
                                while (added) {
                                    added = false
                                    for (e in allNow) {
                                        if (e.id !in subtreeIds && e.parentId != null && e.parentId in subtreeIds) {
                                            subtreeIds.add(e.id)
                                            added = true
                                        }
                                    }
                                }
                                val updatedAfterKick = allNow.map {
                                    if (it.id in subtreeIds) {
                                        it.copy(
                                            sharedMemberIds = it.sharedMemberIds - target.userId,
                                            memberRoles = it.memberRoles - target.userId,
                                            memberRenameRights = it.memberRenameRights - target.userId
                                        )
                                    } else it
                                }
                                persist(updatedAfterKick)
                                if (chId != null) publishSharedManifest(chId, updatedAfterKick)
                                Toast.makeText(context, "Removed $targetLabel from folder", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("Remove")
                    }
                }
            )
        }

    }

    // Dialog: Storage Info
    if (showStorageInfoDialog) {
        val activeFiles = entries.filter { !it.isTrashed && !it.isFolder }
        val activeFolders = entries.filter { !it.isTrashed && it.isFolder }
        val sharedCount = activeFolders.count { it.isShared }
        val syncedCount = activeFiles.count { it.isCloudSynced && (it.cloudFileId != null || it.telegramMessageId != null || it.mirroredToShared) }
        val totalBytes = activeFiles.sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = { showStorageInfoDialog = false },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text(AppI18n.tr("storage_and_info"), color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("files_stat"), activeFiles.size, syncedCount), color = DarkTextPrimary, fontSize = 14.sp)
                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("folders_stat"), activeFolders.size, sharedCount), color = DarkTextPrimary, fontSize = 14.sp)
                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("total_size_stat"), android.text.format.Formatter.formatFileSize(context, totalBytes)), color = DarkTextPrimary, fontSize = 14.sp)
                    val sharedCh = store.sharedChannelId()
                    Text(
                        String.format(java.util.Locale.getDefault(), AppI18n.tr("shared_channel_stat"), if (sharedCh != 0L) AppI18n.tr("connected") else AppI18n.tr("not_created_yet")),
                        color = DarkTextSecondary,
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showStorageInfoDialog = false },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = DarkOnAccent)
                ) { Text(AppI18n.tr("ok")) }
            }
        )
    }

    // Full-screen Drive Settings (matching Gallery mode Settings UI)
    if (showDriveSettingsDialog) {
        val langPrefs = remember { context.getSharedPreferences("teledrive_app_prefs", Context.MODE_PRIVATE) }
        val galleryPrefs = remember { context.getSharedPreferences("teledrive_gallery_prefs", Context.MODE_PRIVATE) }
        var selectedLangCode by remember { mutableStateOf(langPrefs.getString("app_language_code", "en") ?: "en") }
        var showLanguageDialog by remember { mutableStateOf(false) }
        var settingBestPhoto by remember { mutableStateOf(galleryPrefs.getBoolean("settingBestPhoto", true)) }
        var settingOnThisDay by remember { mutableStateOf(galleryPrefs.getBoolean("settingOnThisDay", true)) }
        var settingConvertHeif by remember { mutableStateOf(galleryPrefs.getBoolean("settingConvertHeif", false)) }
        var albumsPreviewCount by remember { mutableIntStateOf(galleryPrefs.getInt("albumsPreviewCount", 3)) }
        var showAlbumsCountDialog by remember { mutableStateOf(false) }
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

        Dialog(
            onDismissRequest = { showDriveSettingsDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(DarkBg)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 36.dp, bottom = 28.dp)
            ) {
                IconButton(onClick = { showDriveSettingsDialog = false }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = DarkTextPrimary)
                }
                Text(
                    "Drive",
                    color = DarkTextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Light,
                    modifier = Modifier.padding(start = 8.dp, bottom = 20.dp)
                )

                // TeleDrive Backup Card (synced with Gallery mode)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCard)
                        .clickable {
                            DriveHaptics.tap(view)
                            runCatching {
                                context.startActivity(Intent(context, MainActivity::class.java))
                            }
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Cloud,
                        contentDescription = null,
                        tint = Color(0xFF0A84FF),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("backup_on"), color = DarkTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(AppI18n.tr("backup_sub"), color = DarkTextSecondary, fontSize = 13.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DarkTextSecondary)
                }

                Spacer(Modifier.height(20.dp))
                // Appearance Theme Switcher (Dark / Light)
                Text("Appearance", color = DarkTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(DarkCard)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isLightSelected = AppThemeState.isLight
                    val isDarkSelected = !isLightSelected
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isDarkSelected) DarkAccent else Color.Transparent)
                            .clickable {
                                DriveHaptics.tap(view)
                                AppThemeState.setTheme("Dark")
                                context.getSharedPreferences("teledrive_gallery_prefs", Context.MODE_PRIVATE)
                                    .edit().putString("appTheme", "Dark").apply()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DarkMode,
                            contentDescription = "Dark",
                            tint = if (isDarkSelected) DarkOnAccent else DarkTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Dark",
                            color = if (isDarkSelected) DarkOnAccent else DarkTextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (isDarkSelected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isLightSelected) DarkAccent else Color.Transparent)
                            .clickable {
                                DriveHaptics.tap(view)
                                AppThemeState.setTheme("Light")
                                context.getSharedPreferences("teledrive_gallery_prefs", Context.MODE_PRIVATE)
                                    .edit().putString("appTheme", "Light").apply()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LightMode,
                            contentDescription = "Light",
                            tint = if (isLightSelected) DarkOnAccent else DarkTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Light",
                            color = if (isLightSelected) DarkOnAccent else DarkTextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (isLightSelected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(AppI18n.tr("display"), color = DarkTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCard)
                        .clickable {
                            viewMode = if (viewMode == DriveViewMode.GRID) DriveViewMode.LIST else DriveViewMode.GRID
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (viewMode == DriveViewMode.GRID) Icons.Rounded.GridView else Icons.Rounded.ViewList,
                        contentDescription = null,
                        tint = DarkTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("default_layout"), color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (viewMode == DriveViewMode.GRID) AppI18n.tr("grid_view") else AppI18n.tr("list_view"),
                            color = DarkTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DarkTextSecondary)
                }

                Spacer(Modifier.height(16.dp))
                Text(AppI18n.tr("gallery_picks"), color = DarkTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCard)
                        .clickable {
                            val next = !settingBestPhoto
                            settingBestPhoto = next
                            galleryPrefs.edit().putBoolean("settingBestPhoto", next).apply()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("best_photo"), color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(AppI18n.tr("best_photo_sub"), color = DarkTextSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settingBestPhoto,
                        onCheckedChange = {
                            settingBestPhoto = it
                            galleryPrefs.edit().putBoolean("settingBestPhoto", it).apply()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF0A84FF)
                        )
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCard)
                        .clickable {
                            val next = !settingOnThisDay
                            settingOnThisDay = next
                            galleryPrefs.edit().putBoolean("settingOnThisDay", next).apply()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("on_this_day"), color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(AppI18n.tr("on_this_day_sub"), color = DarkTextSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settingOnThisDay,
                        onCheckedChange = {
                            settingOnThisDay = it
                            galleryPrefs.edit().putBoolean("settingOnThisDay", it).apply()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF0A84FF)
                        )
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(AppI18n.tr("send"), color = DarkTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCard)
                        .clickable {
                            val next = !settingConvertHeif
                            settingConvertHeif = next
                            galleryPrefs.edit().putBoolean("settingConvertHeif", next).apply()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("convert_heif"), color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(AppI18n.tr("convert_heif_sub"), color = DarkTextSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settingConvertHeif,
                        onCheckedChange = {
                            settingConvertHeif = it
                            galleryPrefs.edit().putBoolean("settingConvertHeif", it).apply()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF0A84FF)
                        )
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(AppI18n.tr("browse"), color = DarkTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCard)
                        .clickable { showAlbumsCountDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("albums_main_tab"), color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (albumsPreviewCount <= 0) AppI18n.tr("show_all_albums")
                            else String.format(java.util.Locale.getDefault(), AppI18n.tr("show_n_albums"), albumsPreviewCount),
                            color = DarkTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        if (albumsPreviewCount <= 0) AppI18n.tr("filter_all") else "$albumsPreviewCount",
                        color = Color(0xFF0A84FF),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DarkTextSecondary)
                }

                Spacer(Modifier.height(16.dp))
                Text(AppI18n.tr("general"), color = DarkTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCard)
                        .clickable { showLanguageDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = DarkTextPrimary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("language"), color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(currentLangLabel, color = DarkTextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DarkTextSecondary)
                }

                Spacer(Modifier.height(16.dp))
                Text(AppI18n.tr("storage"), color = DarkTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCard)
                        .clickable {
                            if (activeTransferCount > 0) {
                                Toast.makeText(
                                    context,
                                    "Cannot clear cache while uploads are active",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val cacheDir = java.io.File(context.cacheDir, "drive_uploads")
                                        if (cacheDir.exists()) cacheDir.deleteRecursively()
                                    }
                                    Toast.makeText(
                                        context,
                                        "Temporary upload cache cleared",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = DarkDanger, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppI18n.tr("clear_cache"), color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(AppI18n.tr("clear_cache_sub"), color = DarkTextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DarkTextSecondary)
                }

                Spacer(Modifier.height(20.dp))
                Text(AppI18n.tr("about"), color = DarkTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DarkCard)
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/azmarefanda/TeleDrive-Gallery"))
                                )
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Code, contentDescription = "GitHub", tint = DarkTextPrimary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("GitHub", color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("azmarefanda/TeleDrive-Gallery", color = DarkTextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DarkTextSecondary)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DarkCard)
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/azdeebo"))
                                )
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = "Instagram", tint = DarkTextPrimary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Instagram", color = DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("@azdeebo", color = DarkTextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DarkTextSecondary)
                }
            }
        }

        if (showAlbumsCountDialog) {
            var tempCount by remember { mutableIntStateOf(if (albumsPreviewCount <= 0) 0 else albumsPreviewCount) }
            AlertDialog(
                onDismissRequest = { showAlbumsCountDialog = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = Color(0xFF1C1C1C),
                title = { Text(AppI18n.tr("albums_on_main_tab"), color = Color.White, fontWeight = FontWeight.Medium) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(AppI18n.tr("albums_on_main_tab_desc"), color = Color.Gray, fontSize = 13.sp)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF282828)).padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = {
                                tempCount = if (tempCount <= 0) 3 else (tempCount - 1).coerceAtLeast(1)
                            }) {
                                Icon(Icons.Rounded.Remove, contentDescription = null, tint = Color.White)
                            }
                            Text(
                                if (tempCount <= 0) AppI18n.tr("filter_all") else "$tempCount",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(onClick = {
                                tempCount = (if (tempCount <= 0) 1 else tempCount + 1).coerceAtMost(20)
                            }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAlbumsCountDialog = false }) {
                        Text(AppI18n.tr("cancel"), color = Color.Gray)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        albumsPreviewCount = tempCount
                        galleryPrefs.edit().putInt("albumsPreviewCount", tempCount).apply()
                        showAlbumsCountDialog = false
                    }) {
                        Text(AppI18n.tr("save"), color = Color(0xFF0A84FF), fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }

        if (showLanguageDialog) {
            AlertDialog(
                onDismissRequest = { showLanguageDialog = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = Color(0xFF1C1C1C),
                title = { Text(AppI18n.tr("language"), color = Color.White, fontWeight = FontWeight.Medium) },
                text = {
                    Column(
                        Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        languageOptions.forEach { (code, label) ->
                            val isSelected = code == selectedLangCode
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) Color(0xFF2B2B34) else Color.Transparent)
                                    .clickable {
                                        selectedLangCode = code
                                        AppI18n.setLanguage(context, code)
                                        showLanguageDialog = false
                                        Toast.makeText(context, "Language: $label", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    label,
                                    color = if (isSelected) Color.White else Color(0xFFD0D0D8),
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLanguageDialog = false }) {
                        Text(AppI18n.tr("close"), color = Color.White)
                    }
                }
            )
        }
    }

    // Dialog: Share / Manage Members / Real Telegram Invite Link
    shareTarget?.let { target ->
        val latestTarget = entries.firstOrNull { it.id == target.id } ?: target
        var usernameInput by remember(target.id) { mutableStateOf("") }
        var isWorking by remember(target.id) { mutableStateOf(false) }
        var realLink by remember(target.id, latestTarget.inviteLink) { mutableStateOf(latestTarget.inviteLink) }
        var activeChatId by remember(target.id, latestTarget.sharedChatId) { mutableStateOf(latestTarget.sharedChatId) }

        LaunchedEffect(target.id) {
            if (telegramClient == null) return@LaunchedEffect
            if (activeChatId == null || realLink.isNullOrBlank() || realLink?.contains("teledrive-") == true) {
                isWorking = true
                val chatId = ensureWritableSharedChannel(activeChatId)
                if (chatId != null) {
                    activeChatId = chatId
                    val generated = runCatching {
                        telegramClient.createChatInviteLink(chatId, latestTarget.name)
                    }.getOrNull()
                    if (!generated.isNullOrBlank()) {
                        realLink = generated
                    }
                    persist(entries.map {
                        if (it.id == target.id) {
                            it.copy(
                                isShared = true,
                                channelType = DriveChannelType.SHARED,
                                channelCode = DriveEntry.CODE_SHARED,
                                sharedChatId = chatId,
                                inviteLink = generated ?: it.inviteLink
                            )
                        } else it
                    })
                }
                isWorking = false
            }
        }

        AlertDialog(
            onDismissRequest = { shareTarget = null },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("${AppI18n.tr("add_people_cap")} • ${latestTarget.name}", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it },
                        label = { Text(AppI18n.tr("add_via_username")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !isWorking && usernameInput.isNotBlank(),
                        onClick = {
                            DriveHaptics.tap(view)
                            val uname = usernameInput.trim()
                            if (uname.isNotEmpty() && telegramClient != null) {
                                isWorking = true
                                scope.launch {
                                    val chatId = ensureWritableSharedChannel(activeChatId)
                                    if (chatId == null) {
                                        isWorking = false
                                        Toast.makeText(context, "Failed to prepare Telegram shared channel", Toast.LENGTH_LONG).show()
                                        return@launch
                                    }
                                    activeChatId = chatId
                                    val rawResult = telegramClient.addMemberByUsername(chatId, uname)
                                    val resolvedUserId: Long? = rawResult.getOrNull() ?: run {
                                        val msg = rawResult.exceptionOrNull()?.message.orEmpty().lowercase()
                                        if (msg.contains("already") || msg.contains("participant")) {
                                            runCatching { telegramClient.getChannelMembers(chatId) }
                                                .getOrDefault(emptyList())
                                                .firstOrNull { it.username.equals(uname, ignoreCase = true) }
                                                ?.userId
                                        } else null
                                    }
                                    if (resolvedUserId != null) {
                                        DriveHaptics.confirmAction(context)
                                        val updatedAfterAdd = store.loadEntries().map {
                                            if (it.id == target.id) {
                                                it.copy(
                                                    isShared = true,
                                                    channelType = DriveChannelType.SHARED,
                                                    channelCode = DriveEntry.CODE_SHARED,
                                                    sharedChatId = chatId,
                                                    inviteLink = realLink ?: it.inviteLink,
                                                    sharedMemberIds = it.sharedMemberIds + resolvedUserId,
                                                    memberRoles = if (it.memberRoles.containsKey(resolvedUserId)) it.memberRoles else it.memberRoles + (resolvedUserId to "EDITOR")
                                                )
                                            } else it
                                        }
                                        persist(updatedAfterAdd)
                                        publishSharedManifest(chatId, updatedAfterAdd)
                                        isWorking = false
                                        Toast.makeText(context, "Added @$uname to folder", Toast.LENGTH_SHORT).show()
                                        usernameInput = ""
                                    } else {
                                        isWorking = false
                                        val err = rawResult.exceptionOrNull()
                                        Toast.makeText(context, err?.message ?: "Failed to add @$uname", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = DarkOnAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(if (isWorking) AppI18n.tr("working") else AppI18n.tr("add_member"))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { shareTarget = null },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = DarkOnAccent)
                ) { Text(AppI18n.tr("done")) }
            }
        )
    }

    // Dialog: File Details
    detailsTarget?.let { target ->
        val path = folderPathOf(target, entries)
        val ext = target.name.substringAfterLast('.', "").uppercase().ifBlank { target.kind.name }
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text(AppI18n.tr("file_details"), color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("detail_name"), target.name), color = DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("detail_folder"), path), color = DarkTextSecondary, fontSize = 12.sp)
                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("detail_type"), target.kind.name, ext), color = DarkTextSecondary, fontSize = 12.sp)
                    if (!target.isFolder) {
                        Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("detail_size"), formatSize(target.sizeBytes)), color = DarkTextSecondary, fontSize = 12.sp)
                    }
                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("detail_uploaded_by"), target.uploaderName.ifBlank { "Me" }), color = DarkTextSecondary, fontSize = 12.sp)
                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("detail_date"), formatWibDate(target.createdAt)), color = DarkTextSecondary, fontSize = 12.sp)
                    Text(
                        String.format(java.util.Locale.getDefault(), AppI18n.tr("detail_status"), if (target.isCloudSynced) AppI18n.tr("synced_to_teledrive") else AppI18n.tr("local_only")),
                        color = if (target.isCloudSynced) Color(0xFF4CAF50) else DarkTextSecondary,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsTarget = null }) {
                    Text(AppI18n.tr("close"), color = DarkAccent)
                }
            }
        )
    }

    // Dialog: Folder Settings (Cover, Reset Cover, Member cover permission)
    folderSettingsTarget?.let { f ->
        val latest = entries.firstOrNull { it.id == f.id } ?: f
        val canEditCover = latest.canChangeCoverBy(currentUserId)
        val isOwnerOrAdmin = latest.uploaderUserId == currentUserId ||
            latest.memberRoles[currentUserId] == "OWNER" ||
            latest.memberRoles[currentUserId] == "ADMIN"
        AlertDialog(
            onDismissRequest = { folderSettingsTarget = null },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("${AppI18n.tr("folder_settings")} • ${latest.name}", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Cover is always tappable (no need to remove the old cover first)
                    Button(
                        enabled = canEditCover,
                        onClick = {
                            DriveHaptics.tap(view)
                            coverPickerLauncher.launch(
                                Intent(context, GalleryActivity::class.java)
                                    .setAction(Intent.ACTION_PICK)
                                    .setType("image/*")
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = DarkOnAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(AppI18n.tr("change_cover"))
                    }
                    if (!latest.coverUri.isNullOrBlank() || latest.coverMessageId != null) {
                        OutlinedButton(
                            enabled = canEditCover,
                            onClick = {
                                DriveHaptics.tap(view)
                                val updated = entries.map {
                                    if (it.id == latest.id) it.copy(coverUri = null, coverMessageId = null, coverChatId = null) else it
                                }
                                persist(updated)
                                val chId = latest.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
                                if (latest.channelType == DriveChannelType.SHARED && chId != null) {
                                    scope.launch { publishSharedManifest(chId, updated) }
                                }
                                Toast.makeText(context, "Folder cover reset", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(AppI18n.tr("reset_cover"), color = DarkDanger)
                        }
                    }
                    if (isOwnerOrAdmin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(AppI18n.tr("members_can_change_cover"), color = DarkTextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = latest.membersCanChangeCover,
                                onCheckedChange = { allowed ->
                                    DriveHaptics.tap(view)
                                    val updated = entries.map {
                                        if (it.id == latest.id) it.copy(membersCanChangeCover = allowed) else it
                                    }
                                    persist(updated)
                                    val chId = latest.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
                                    if (latest.channelType == DriveChannelType.SHARED && chId != null) {
                                        scope.launch { publishSharedManifest(chId, updated) }
                                    }
                                }
                            )
                        }
                    }
                    if (!canEditCover) {
                        Text("Only Owner/Admin can change this folder's cover.", color = DarkTextSecondary, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { folderSettingsTarget = null }) {
                    Text(AppI18n.tr("done"), color = DarkAccent)
                }
            }
        )
    }

    // Full-screen smooth 1:1 Interactive Cover Crop & Pan Editor
    coverCropTarget?.let { (folder, uri) ->
        var scale by remember(uri) { mutableStateOf(1f) }
        var offsetX by remember(uri) { mutableStateOf(0f) }
        var offsetY by remember(uri) { mutableStateOf(0f) }
        var boxSizePx by remember(uri) { mutableStateOf(1f) }
        var savingCover by remember(uri) { mutableStateOf(false) }
        val previewBmp by produceState<Bitmap?>(initialValue = null, uri) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
        }
        fun clampOffsets(newScale: Float, rawX: Float, rawY: Float): Pair<Float, Float> {
            val bmp = previewBmp
            val extraX = if (bmp != null && bmp.height > 0) {
                val baseW = if (bmp.width >= bmp.height) boxSizePx * (bmp.width.toFloat() / bmp.height.toFloat()) else boxSizePx
                ((baseW * newScale) - boxSizePx).coerceAtLeast(0f) / 2f
            } else {
                (boxSizePx * (newScale - 1f)).coerceAtLeast(0f) / 2f
            }
            val extraY = if (bmp != null && bmp.width > 0) {
                val baseH = if (bmp.height > bmp.width) boxSizePx * (bmp.height.toFloat() / bmp.width.toFloat()) else boxSizePx
                ((baseH * newScale) - boxSizePx).coerceAtLeast(0f) / 2f
            } else {
                (boxSizePx * (newScale - 1f)).coerceAtLeast(0f) / 2f
            }
            val cx = rawX.coerceIn(-extraX, extraX)
            val cy = rawY.coerceIn(-extraY, extraY)
            return (if (kotlin.math.abs(cx) < 10f) 0f else cx) to (if (kotlin.math.abs(cy) < 10f) 0f else cy)
        }
        Dialog(
            onDismissRequest = { if (!savingCover) coverCropTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Clean Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(enabled = !savingCover, onClick = { coverCropTarget = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = Color.White)
                    }
                    Text(
                        AppI18n.tr("adjust_cover"),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        enabled = !savingCover && previewBmp != null,
                        onClick = {
                            val srcBmp = previewBmp ?: return@Button
                            savingCover = true
                            DriveHaptics.tap(view)
                            scope.launch {
                                val savedFile = withContext(Dispatchers.IO) {
                                    val outSize = 512
                                    val outBmp = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
                                    val canvas = android.graphics.Canvas(outBmp)
                                    val baseScale = maxOf(outSize.toFloat() / srcBmp.width, outSize.toFloat() / srcBmp.height)
                                    val finalScale = baseScale * scale
                                    val pxRatio = outSize.toFloat() / boxSizePx.coerceAtLeast(1f)
                                    val matrix = android.graphics.Matrix().apply {
                                        postTranslate(-srcBmp.width / 2f, -srcBmp.height / 2f)
                                        postScale(finalScale, finalScale)
                                        postTranslate(outSize / 2f + offsetX * pxRatio, outSize / 2f + offsetY * pxRatio)
                                    }
                                    canvas.drawBitmap(srcBmp, matrix, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                                    val dir = java.io.File(context.filesDir, "folder_covers").apply { mkdirs() }
                                    val fOut = java.io.File(dir, "cover_${folder.id}_${System.currentTimeMillis()}.jpg")
                                    fOut.outputStream().use { outBmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                    fOut
                                }
                                val localCoverUri = Uri.fromFile(savedFile).toString()
                                var coverMsgId: Long? = null
                                val chId = folder.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
                                if (folder.channelType == DriveChannelType.SHARED && telegramClient != null && chId != null) {
                                    runCatching {
                                        telegramClient.uploadDocument(
                                            chatId = chId,
                                            localPath = savedFile.absolutePath,
                                            fileName = "cover_${folder.id}.jpg",
                                            mimeType = "image/jpeg",
                                            caption = "#TD_FOLDER_COVER • ${folder.name}",
                                            topicId = folder.forumTopicId
                                        ).collect { ev ->
                                            if (ev is TelegramUploadEvent.Completed) {
                                                coverMsgId = ev.document.messageId
                                            }
                                        }
                                    }
                                }
                                val updated = store.loadEntries().map {
                                    if (it.id == folder.id) {
                                        it.copy(
                                            coverUri = localCoverUri,
                                            coverMessageId = coverMsgId ?: it.coverMessageId,
                                            coverChatId = if (coverMsgId != null) chId else it.coverChatId
                                        )
                                    } else it
                                }
                                persist(updated)
                                if (folder.channelType == DriveChannelType.SHARED && chId != null) {
                                    publishSharedManifest(chId, updated)
                                }
                                DriveHaptics.confirmAction(context)
                                savingCover = false
                                coverCropTarget = null
                                folderSettingsTarget = null
                                Toast.makeText(context, AppI18n.tr("folder_cover_updated"), Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(if (savingCover) AppI18n.tr("saving") else AppI18n.tr("save"), fontWeight = FontWeight.SemiBold)
                    }
                }

                // Centered 1:1 Crop Canvas with crisp 3x3 rule-of-thirds grid
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF121216))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                        .onSizeChanged { boxSizePx = it.width.toFloat().coerceAtLeast(1f) }
                        .pointerInput(previewBmp) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                val (nx, ny) = clampOffsets(nextScale, offsetX + pan.x, offsetY + pan.y)
                                scale = nextScale
                                offsetX = nx
                                offsetY = ny
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    previewBmp?.let { bmp ->
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val baseScale = maxOf(w / bmp.width.toFloat(), h / bmp.height.toFloat())
                            val finalScale = baseScale * scale
                            val matrix = android.graphics.Matrix().apply {
                                postTranslate(-bmp.width / 2f, -bmp.height / 2f)
                                postScale(finalScale, finalScale)
                                postTranslate(w / 2f + offsetX, h / 2f + offsetY)
                            }
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawBitmap(
                                    bmp,
                                    matrix,
                                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                                )
                            }
                        }
                        // Subtle 3x3 rule-of-thirds grid
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val gridColor = Color.White.copy(alpha = 0.28f)
                            val w = size.width
                            val h = size.height
                            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.5f)
                            drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 1.5f)
                            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.5f)
                            drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 1.5f)
                        }
                    } ?: CircularProgressIndicator(color = Color.White)
                }

                // Bottom Minimal Controls (Zoom Slider + Reset)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp, start = 8.dp, end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            String.format(Locale.getDefault(), AppI18n.tr("zoom_pinch_drag"), String.format(Locale.getDefault(), "%.1fx", scale)),
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp
                        )
                        TextButton(
                            enabled = scale != 1f || offsetX != 0f || offsetY != 0f,
                            onClick = {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            }
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = AppI18n.tr("reset"), tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(AppI18n.tr("reset"), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                        }
                    }
                    Slider(
                        value = scale,
                        onValueChange = { next ->
                            val (nx, ny) = clampOffsets(next, offsetX, offsetY)
                            scale = next
                            offsetX = nx
                            offsetY = ny
                        },
                        valueRange = 1f..4f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

        // Dialog: Move to Trash confirmation
    if (deleteConfirmTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteConfirmTargets = emptyList() },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text(AppI18n.tr("move_to_trash_q"), color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    String.format(java.util.Locale.getDefault(), AppI18n.tr("move_to_trash_desc"), deleteConfirmTargets.size),
                    color = DarkTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        DriveHaptics.deleteWarning(context)
                        val ids = deleteConfirmTargets.map { it.id }.toSet()
                        val now = System.currentTimeMillis()
                        val updatedAfterDelete = entries.map {
                            if (it.id in ids) it.copy(trashedAt = now, originalParentId = it.parentId) else it
                        }
                        persist(updatedAfterDelete)
                        val sharedIdsToSync = deleteConfirmTargets
                            .filter { it.channelType == DriveChannelType.SHARED }
                            .mapNotNull { it.sharedChatId ?: store.sharedChannelId().takeIf { cid -> cid != 0L } }
                            .distinct()
                        if (telegramClient != null && sharedIdsToSync.isNotEmpty()) {
                            scope.launch {
                                sharedIdsToSync.forEach { cid -> publishSharedManifest(cid, updatedAfterDelete) }
                            }
                        }
                        deleteConfirmTargets = emptyList()
                        selectedIds = emptySet()
                        Toast.makeText(context, "Moved to Trash", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkDanger, contentColor = Color.White)
                ) { Text(AppI18n.tr("delete")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteConfirmTargets = emptyList() },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text(AppI18n.tr("cancel")) }
            }
        )
    }

    // Dialog: Delete Forever confirmation
    if (permanentDeleteTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { permanentDeleteTargets = emptyList() },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Delete Forever?", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "${permanentDeleteTargets.size} item(s) will be permanently deleted and cannot be recovered.",
                    color = DarkTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        DriveHaptics.deleteWarning(context)
                        val ids = permanentDeleteTargets.map { it.id }.toSet()
                        val sharedIdsToSync = permanentDeleteTargets
                            .filter { it.channelType == DriveChannelType.SHARED }
                            .mapNotNull { it.sharedChatId ?: store.sharedChannelId().takeIf { cid -> cid != 0L } }
                            .distinct()
                        val updatedAfterPerm = entries.filterNot { it.id in ids }
                        persist(updatedAfterPerm)
                        if (telegramClient != null && sharedIdsToSync.isNotEmpty()) {
                            scope.launch {
                                sharedIdsToSync.forEach { cid -> publishSharedManifest(cid, updatedAfterPerm) }
                            }
                        }
                        permanentDeleteTargets = emptyList()
                        selectedIds = emptySet()
                        Toast.makeText(context, "Deleted forever", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkDanger, contentColor = Color.White)
                ) { Text("Delete Forever") }
            },
            dismissButton = {
                TextButton(
                    onClick = { permanentDeleteTargets = emptyList() },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text(AppI18n.tr("cancel")) }
            }
        )
    }

    // Dialog: Leave Shared Folder confirmation
    leaveFolderTarget?.let { folder ->
        AlertDialog(
            onDismissRequest = { leaveFolderTarget = null },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Leave \"${folder.name}\"?", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "You will leave this shared folder and it will be removed from your Drive list. The folder remains available for the owner and other members.",
                    color = DarkTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        DriveHaptics.deleteWarning(context)
                        val updatedEntries = entries.mapNotNull { e ->
                            if (e.id == folder.id) {
                                val nextMembers = e.sharedMemberIds - currentUserId
                                val nextRoles = e.memberRoles - currentUserId
                                val nextProfiles = e.memberProfiles - currentUserId
                                e.copy(
                                    sharedMemberIds = nextMembers,
                                    memberRoles = nextRoles,
                                    memberProfiles = nextProfiles,
                                    modifiedAt = System.currentTimeMillis()
                                )
                            } else e
                        }
                        val targetChat = folder.sharedChatId ?: store.sharedChannelId().takeIf { it != 0L }
                        // Remove locally for the user who left
                        persist(updatedEntries.filterNot { it.id == folder.id || it.parentId == folder.id })
                        if (telegramClient != null && targetChat != null && targetChat != 0L) {
                            scope.launch {
                                publishSharedManifest(targetChat, updatedEntries)
                            }
                        }
                        if (currentFolderId == folder.id) currentFolderId = null
                        leaveFolderTarget = null
                        Toast.makeText(context, "Left \"${folder.name}\"", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkDanger, contentColor = Color.White)
                ) { Text("Leave Folder") }
            },
            dismissButton = {
                TextButton(
                    onClick = { leaveFolderTarget = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text(AppI18n.tr("cancel")) }
            }
        )
    }
}

@Composable
private fun TransferProgressRow(
    task: TransferTask,
    isFailed: Boolean,
    isDone: Boolean,
    onCancel: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DarkSurfaceElevated)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = task.displayName,
                color = DarkTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isFailed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRetry, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = DarkAccent, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onCancel, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = DarkTextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            } else if (!isDone) {
                IconButton(onClick = onCancel, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = DarkTextSecondary, modifier = Modifier.size(16.dp))
                }
            } else {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = DarkSuccess, modifier = Modifier.size(18.dp))
            }
        }
        if (!isDone && !isFailed) {
            LinearProgressIndicator(
                progress = { task.progress },
                color = DarkAccent,
                trackColor = DarkCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
        val statusText = when {
            isFailed -> task.errorMessage ?: "Upload failed"
            isDone -> String.format(java.util.Locale.getDefault(), AppI18n.tr("synced_to_cloud_size"), formatSize(task.sizeBytes))
            else -> {
                val pct = (task.progress * 100).toInt()
                val speed = if (task.speedBytesPerSecond > 0) " • ${formatSize(task.speedBytesPerSecond)}/s" else ""
                "$pct% • ${formatSize(task.transferredBytes)} / ${formatSize(task.sizeBytes)}$speed"
            }
        }
        Text(
            text = statusText,
            color = if (isFailed) DarkDanger else DarkTextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) DarkAccentSoft else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) DarkTextPrimary else DarkTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) DarkTextPrimary else DarkTextSecondary
        )
    }
}

@Composable
private fun CloudStatusBadge(item: DriveEntry) {
    when {
        item.isUploading -> CircularProgressIndicator(
            color = DarkAccent,
            strokeWidth = 1.5.dp,
            modifier = Modifier.size(12.dp)
        )
        item.isCloudSynced && (item.cloudFileId != null || item.telegramMessageId != null || item.mirroredToShared) -> Icon(
            imageVector = Icons.Rounded.CloudDone,
            contentDescription = "Backed up",
            tint = DarkSuccess,
            modifier = Modifier.size(13.dp)
        )
        else -> Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = "On this device",
            tint = DarkTextSecondary.copy(alpha = 0.65f),
            modifier = Modifier.size(12.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DriveListRow(
    item: DriveEntry,
    isSelected: Boolean,
    showingTrash: Boolean,
    containerColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleStar: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onTogglePin: () -> Unit = {},
    onDetails: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onFolderSettings: () -> Unit = {},
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "rowScale"
    )
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .border(
                1.dp,
                if (isSelected) DarkAccent.copy(alpha = 0.5f) else DarkBorder.copy(alpha = 0.4f),
                RoundedCornerShape(18.dp)
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val (icon, tint) = iconForEntry(item)
            val listCtx = LocalContext.current
            val listThumb by produceState<Bitmap?>(initialValue = null, item.id, item.localUri, item.cloudFileId, item.sharedChatId, item.telegramMessageId) {
                value = loadDriveThumbnail(listCtx, item)
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                if (!isSelected && listThumb != null && (item.kind == DriveItemKind.IMAGE || item.kind == DriveItemKind.VIDEO || item.kind == DriveItemKind.AUDIO)) {
                    Image(
                        bitmap = listThumb!!.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = DarkTextPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.isStarred) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = DarkStarGold,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val subtitle = if (showingTrash) {
                        "${item.daysLeftInTrash()} day(s) left"
                    } else {
                        val tag = if (item.channelType == DriveChannelType.SHARED) "Shared • s" else "Private • p"
                        if (item.isFolder) {
                            tag
                        } else {
                            "$tag • ${formatSize(item.sizeBytes)} • ${formatDate(item.modifiedAt)}"
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = DarkTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.isFolder && !showingTrash) {
                        CloudStatusBadge(item)
                    }
                }
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = DarkTextSecondary, modifier = Modifier.size(18.dp))
                }
                ItemDropdownMenu(
                    expanded = menuExpanded,
                    showingTrash = showingTrash,
                    isFolder = item.isFolder,
                    isStarred = item.isStarred,
                    isPinned = item.isPinned,
                    onDismiss = { menuExpanded = false },
                    onToggleStar = onToggleStar,
                    onTogglePin = onTogglePin,
                    onDetails = onDetails,
                    onOpenChat = onOpenChat,
                    onFolderSettings = onFolderSettings,
                    onDownload = onDownload,
                    onRename = onRename,
                    onMove = onMove,
                    onShare = onShare,
                    onDelete = onDelete,
                    onRestore = onRestore
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DriveGridCard(
    item: DriveEntry,
    isSelected: Boolean,
    showingTrash: Boolean,
    containerColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleStar: () -> Unit,
    onTogglePin: () -> Unit = {},
    onDetails: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onFolderSettings: () -> Unit = {},
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 0.965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "gridScale"
    )
    val (icon, tint) = iconForEntry(item)
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .border(
                1.dp,
                if (isSelected) DarkAccent.copy(alpha = 0.55f) else DarkBorder.copy(alpha = 0.4f),
                RoundedCornerShape(18.dp)
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            val ctx = LocalContext.current
            val thumbBitmap by produceState<Bitmap?>(initialValue = null, item.id, item.localUri, item.cloudFileId, item.coverUri, item.coverChatId, item.coverMessageId, item.sharedChatId, item.telegramMessageId) {
                value = loadDriveThumbnail(ctx, item)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (!isSelected && thumbBitmap != null) DarkSurfaceElevated else tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                if (!isSelected && thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap!!.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (isSelected) DarkAccent else tint,
                        modifier = Modifier.size(44.dp)
                    )
                }
                if (!isSelected && item.kind == DriveItemKind.VIDEO) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (item.isFolder && item.isPinned) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(DarkAccent.copy(alpha = 0.9f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = Color.Black,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                if (!item.isFolder) {
                    val extBadge = item.name.substringAfterLast('.', "").uppercase().take(4)
                    if (extBadge.isNotEmpty() && extBadge.length <= 4) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(extBadge, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                ) {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Options",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    ItemDropdownMenu(
                        expanded = menuExpanded,
                        showingTrash = showingTrash,
                        isFolder = item.isFolder,
                        isStarred = item.isStarred,
                        isPinned = item.isPinned,
                        onDismiss = { menuExpanded = false },
                        onToggleStar = onToggleStar,
                        onTogglePin = onTogglePin,
                        onDetails = onDetails,
                        onOpenChat = onOpenChat,
                        onFolderSettings = onFolderSettings,
                        onDownload = onDownload,
                        onRename = onRename,
                        onMove = onMove,
                        onShare = onShare,
                        onDelete = onDelete,
                        onRestore = onRestore
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = item.name,
                color = DarkTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = if (showingTrash) {
                        "${item.daysLeftInTrash()} day(s) left"
                    } else if (item.channelType == DriveChannelType.SHARED) {
                        "Shared • s"
                    } else {
                        "Private • p"
                    },
                    color = DarkTextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
                if (!item.isFolder && !showingTrash) {
                    CloudStatusBadge(item)
                }
            }
        }
    }
}

@Composable
private fun ItemDropdownMenu(
    expanded: Boolean,
    showingTrash: Boolean,
    isFolder: Boolean,
    isStarred: Boolean,
    isPinned: Boolean = false,
    onDismiss: () -> Unit,
    onToggleStar: () -> Unit,
    onTogglePin: () -> Unit = {},
    onDetails: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onFolderSettings: () -> Unit = {},
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = DarkDialog
    ) {
        if (showingTrash) {
            DropdownMenuItem(
                text = { Text("Restore") },
                leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null) },
                colors = darkMenuItemColors(DarkAccent),
                onClick = { onDismiss(); onRestore() }
            )
            DropdownMenuItem(
                text = { Text("Delete Forever") },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                colors = darkMenuItemColors(DarkDanger),
                onClick = { onDismiss(); onDelete() }
            )
        } else {
            if (!isFolder) {
                DropdownMenuItem(
                    text = { Text("Open / Stream") },
                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                    colors = darkMenuItemColors(),
                    onClick = { onDismiss(); onDownload() }
                )
            }
            DropdownMenuItem(
                text = { Text(if (isFolder) AppI18n.tr("folder_chat") else AppI18n.tr("file_chat")) },
                leadingIcon = { Icon(Icons.Rounded.Forum, contentDescription = null) },
                colors = darkMenuItemColors(),
                onClick = { onDismiss(); onOpenChat() }
            )
            DropdownMenuItem(
                text = { Text(AppI18n.tr("file_details")) },
                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                colors = darkMenuItemColors(),
                onClick = { onDismiss(); onDetails() }
            )
            if (isFolder) {
                DropdownMenuItem(
                    text = { Text(if (isPinned) AppI18n.tr("unpin_folder") else AppI18n.tr("pin_folder")) },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                    colors = darkMenuItemColors(if (isPinned) DarkAccent else DarkTextPrimary),
                    onClick = { onDismiss(); onTogglePin() }
                )
                DropdownMenuItem(
                    text = { Text(AppI18n.tr("folder_settings")) },
                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    colors = darkMenuItemColors(),
                    onClick = { onDismiss(); onFolderSettings() }
                )
            }
            DropdownMenuItem(
                text = { Text(if (isStarred) AppI18n.tr("remove_star") else AppI18n.tr("add_star")) },
                leadingIcon = {
                    Icon(
                        if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = null
                    )
                },
                colors = darkMenuItemColors(if (isStarred) DarkStarGold else DarkTextPrimary),
                onClick = { onDismiss(); onToggleStar() }
            )
            DropdownMenuItem(
                text = { Text(AppI18n.tr("rename")) },
                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                colors = darkMenuItemColors(),
                onClick = { onDismiss(); onRename() }
            )
            DropdownMenuItem(
                text = { Text(AppI18n.tr("move")) },
                leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null) },
                colors = darkMenuItemColors(),
                onClick = { onDismiss(); onMove() }
            )
            DropdownMenuItem(
                text = { Text(AppI18n.tr("share_add_member")) },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                colors = darkMenuItemColors(),
                onClick = { onDismiss(); onShare() }
            )
            DropdownMenuItem(
                text = { Text(AppI18n.tr("delete")) },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                colors = darkMenuItemColors(DarkDanger),
                onClick = { onDismiss(); onDelete() }
            )
        }
    }
}

private fun iconForEntry(item: DriveEntry): Pair<ImageVector, Color> = when {
    item.isFolder && item.isShared -> Icons.Rounded.FolderShared to DarkSharedTint
    item.isFolder -> Icons.Rounded.Folder to Color(0xFF56A8FF)
    item.kind == DriveItemKind.IMAGE -> Icons.Rounded.Image to Color(0xFF26A69A)
    item.kind == DriveItemKind.VIDEO -> Icons.Rounded.VideoFile to Color(0xFFEF5350)
    item.kind == DriveItemKind.AUDIO -> Icons.Rounded.AudioFile to Color(0xFFAB47BC)
    item.kind == DriveItemKind.DOCUMENT -> Icons.Rounded.Description to Color(0xFF29B6F6)
    item.kind == DriveItemKind.ARCHIVE -> Icons.Rounded.Archive to Color(0xFFFFA726)
    item.kind == DriveItemKind.APK -> Icons.Rounded.Android to Color(0xFF66BB6A)
    else -> Icons.Rounded.InsertDriveFile to Color(0xFF90A4AE)
}


private object DriveThumbCache {
    private val cache = LruCache<String, Bitmap>(64)
    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bmp: Bitmap) { cache.put(key, bmp) }
}

private suspend fun loadDriveThumbnail(context: Context, item: DriveEntry): Bitmap? =
    withContext(Dispatchers.IO) {
        if (item.isFolder) {
            val coverKey = "cover_${item.id}_${item.coverUri.orEmpty()}_${item.coverChatId ?: 0L}_${item.coverMessageId ?: 0L}"
            DriveThumbCache.get(coverKey)?.let { return@withContext it }
            var coverBmp: Bitmap? = null
            if (!item.coverUri.isNullOrBlank()) {
                val cUri = runCatching { Uri.parse(item.coverUri) }.getOrNull()
                if (cUri != null) {
                    coverBmp = runCatching {
                        context.contentResolver.openInputStream(cUri)?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                }
            }
            if (coverBmp == null && item.coverChatId != null && item.coverChatId != 0L &&
                item.coverMessageId != null && item.coverMessageId != 0L
            ) {
                val client = runCatching { GlobalContext.getOrNull()?.get<TelegramClient>() }.getOrNull()
                if (client != null) {
                    val bytes = runCatching {
                        client.fetchThumbnail(item.coverChatId, item.coverMessageId)
                    }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        coverBmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                    }
                }
            }
            if (coverBmp != null) DriveThumbCache.put(coverKey, coverBmp)
            return@withContext coverBmp
        }
        if (item.kind != DriveItemKind.IMAGE && item.kind != DriveItemKind.VIDEO && item.kind != DriveItemKind.AUDIO) return@withContext null
        val key = "${item.id}_${item.localUri.orEmpty()}_${item.cloudFileId.orEmpty()}_${item.sharedChatId ?: 0L}_${item.telegramMessageId ?: 0L}"
        DriveThumbCache.get(key)?.let { return@withContext it }
        var bmp: Bitmap? = null
        val uriStr = item.localUri
        if (!uriStr.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull()
            if (uri != null) {
                bmp = runCatching {
                    when (item.kind) {
                        DriveItemKind.IMAGE -> {
                            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            context.contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it, null, opts)
                            }
                            var sample = 1
                            while (opts.outWidth / sample > 480 || opts.outHeight / sample > 480) {
                                sample *= 2
                            }
                            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                            context.contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it, null, decodeOpts)
                            }
                        }
                        DriveItemKind.VIDEO -> {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(context, uri)
                                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            } finally {
                                runCatching { retriever.release() }
                            }
                        }
                        DriveItemKind.AUDIO -> {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(context, uri)
                                val art = retriever.embeddedPicture
                                art?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                            } finally {
                                runCatching { retriever.release() }
                            }
                        }
                        else -> null
                    }
                }.getOrNull()
            }
        }
        // Fallback: fetch thumbnail from TeleDrive Shared channel for files uploaded by other members
        if (bmp == null && item.sharedChatId != null && item.sharedChatId != 0L &&
            item.telegramMessageId != null && item.telegramMessageId != 0L
        ) {
            val client = runCatching { GlobalContext.getOrNull()?.get<TelegramClient>() }.getOrNull()
            if (client != null) {
                val bytes = runCatching {
                    client.fetchThumbnail(item.sharedChatId, item.telegramMessageId)
                }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                }
            }
        }
        // Fallback: fetch thumbnail for Private Drive files via ThumbnailStore / FileRepository
        val cloudId = item.cloudFileId
        if (bmp == null && !cloudId.isNullOrBlank()) {
            val thumbStore = runCatching { GlobalContext.getOrNull()?.get<ThumbnailStore>() }.getOrNull()
            if (thumbStore != null) {
                val bytes = runCatching { thumbStore.thumbnailBytes(cloudId) }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                }
            }
            if (bmp == null) {
                val fileRepo = runCatching { GlobalContext.getOrNull()?.get<FileRepository>() }.getOrNull()
                val driveFile = runCatching { fileRepo?.getFile(cloudId) }.getOrNull()
                if (driveFile != null) {
                    val localPath = driveFile.localPath
                    if (!localPath.isNullOrBlank() && java.io.File(localPath).isFile) {
                        bmp = runCatching {
                            when (item.kind) {
                                DriveItemKind.IMAGE -> {
                                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeFile(localPath, opts)
                                    var sample = 1
                                    while (opts.outWidth / sample > 480 || opts.outHeight / sample > 480) {
                                        sample *= 2
                                    }
                                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                                    BitmapFactory.decodeFile(localPath, decodeOpts)
                                }
                                DriveItemKind.VIDEO -> {
                                    val retriever = MediaMetadataRetriever()
                                    try {
                                        retriever.setDataSource(localPath)
                                        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                    } finally {
                                        runCatching { retriever.release() }
                                    }
                                }
                                DriveItemKind.AUDIO -> {
                                    val retriever = MediaMetadataRetriever()
                                    try {
                                        retriever.setDataSource(localPath)
                                        val art = retriever.embeddedPicture
                                        art?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                                    } finally {
                                        runCatching { retriever.release() }
                                    }
                                }
                                else -> null
                            }
                        }.getOrNull()
                    }
                    val thumbChatId = driveFile.chatId
                    val thumbMessageId = driveFile.messageId
                    if (bmp == null && thumbChatId != null && thumbChatId != 0L &&
                        thumbMessageId != null && thumbMessageId != 0L
                    ) {
                        val client = runCatching { GlobalContext.getOrNull()?.get<TelegramClient>() }.getOrNull()
                        if (client != null) {
                            val bytes = runCatching {
                                client.fetchThumbnail(thumbChatId, thumbMessageId)
                            }.getOrNull()
                            if (bytes != null && bytes.isNotEmpty()) {
                                bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                            }
                        }
                    }
                }
            }
        }
        if (bmp != null) DriveThumbCache.put(key, bmp)
        bmp
    }

private fun effectiveMimeType(item: DriveEntry): String {
    val raw = item.mimeType.trim().lowercase()
    if (raw.isNotEmpty() && raw != "application/octet-stream") return item.mimeType
    val lower = item.name.lowercase()
    return when {
        lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
        lower.endsWith(".mov") -> "video/quicktime"
        lower.endsWith(".mkv") -> "video/x-matroska"
        lower.endsWith(".webm") -> "video/webm"
        lower.endsWith(".avi") -> "video/x-msvideo"
        lower.endsWith(".3gp") -> "video/3gpp"
        lower.endsWith(".flv") -> "video/x-flv"
        lower.endsWith(".ts") -> "video/mp2t"
        lower.endsWith(".mp3") -> "audio/mpeg"
        lower.endsWith(".m4a") -> "audio/mp4"
        lower.endsWith(".wav") -> "audio/wav"
        lower.endsWith(".ogg") || lower.endsWith(".opus") -> "audio/ogg"
        lower.endsWith(".flac") -> "audio/flac"
        lower.endsWith(".aac") -> "audio/aac"
        lower.endsWith(".wma") -> "audio/x-ms-wma"
        lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
        lower.endsWith(".png") -> "image/png"
        lower.endsWith(".webp") -> "image/webp"
        lower.endsWith(".gif") -> "image/gif"
        lower.endsWith(".heic") -> "image/heic"
        else -> item.mimeType.ifBlank { "application/octet-stream" }
    }
}

private fun openEntry(context: Context, item: DriveEntry) {
    val resolvedMime = effectiveMimeType(item)
    // 1. Prefer direct in-app streaming via TeleDrive's ViewerActivity whenever cloudFileId is available
    val cloudId = item.cloudFileId
    val isDriveSynced = item.isCloudSynced && (item.cloudFileId != null || item.telegramMessageId != null || item.mirroredToShared)
    if (!cloudId.isNullOrBlank()) {
        val intent = Intent(context, ViewerActivity::class.java).apply {
            putExtra("cloudId", cloudId)
            putExtra("fileName", item.name)
            putExtra("driveSynced", isDriveSynced)
            putExtra("driveChannel", item.channelType.name)
            if (!item.localUri.isNullOrBlank()) {
                setDataAndType(Uri.parse(item.localUri), resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                setType(resolvedMime)
            }
        }
        runCatching {
            context.startActivity(intent)
            return
        }
    }

    // 2. Shared file uploaded by another member (no localUri / cloudFileId yet): fetch from TeleDrive Shared channel
    if (item.localUri.isNullOrBlank() &&
        item.sharedChatId != null && item.sharedChatId != 0L &&
        item.telegramMessageId != null && item.telegramMessageId != 0L
    ) {
        val client = runCatching { GlobalContext.getOrNull()?.get<TelegramClient>() }.getOrNull()
        if (client != null) {
            Toast.makeText(context, "Opening from TeleDrive Shared...", Toast.LENGTH_SHORT).show()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                val localPath = withContext(Dispatchers.IO) {
                    val doc = runCatching { client.getDocument(item.sharedChatId, item.telegramMessageId) }.getOrNull()
                        ?: return@withContext null
                    var path: String? = null
                    runCatching {
                        client.downloadDocument(doc.remoteFileId).collect { ev ->
                            if (ev is com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent.Completed) {
                                path = ev.localPath
                            }
                        }
                    }
                    path
                }
                if (localPath.isNullOrBlank()) {
                    Toast.makeText(context, "Could not download file from Shared channel", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val localFile = java.io.File(localPath)
                val fileUri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
                }.getOrElse { Uri.fromFile(localFile) }
                val isMedia = item.kind == DriveItemKind.IMAGE || item.kind == DriveItemKind.VIDEO || item.kind == DriveItemKind.AUDIO
                val targetIntent = if (isMedia) {
                    Intent(context, ViewerActivity::class.java).apply {
                        setDataAndType(fileUri, resolvedMime)
                        putExtra("fileName", item.name)
                        putExtra("driveSynced", true)
                        putExtra("driveChannel", item.channelType.name)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } else {
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(fileUri, item.mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                runCatching { context.startActivity(targetIntent) }
                    .onFailure {
                        Toast.makeText(context, "No app available to open ${item.name}", Toast.LENGTH_SHORT).show()
                    }
            }
            return
        }
    }

    // 3. Keep preview in-app via ViewerActivity even before cloud upload finishes (no external Gallery redirect)
    val uriStr = item.localUri ?: run {
        Toast.makeText(context, "Waiting for cloud upload to finish...", Toast.LENGTH_SHORT).show()
        return
    }
    val isMedia = item.kind == DriveItemKind.IMAGE || item.kind == DriveItemKind.VIDEO || item.kind == DriveItemKind.AUDIO
    if (isMedia) {
        val viewerIntent = Intent(context, ViewerActivity::class.java).apply {
            setDataAndType(Uri.parse(uriStr), resolvedMime)
            putExtra("fileName", item.name)
            putExtra("driveSynced", isDriveSynced)
            putExtra("driveChannel", item.channelType.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(viewerIntent)
            return
        }
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(uriStr), item.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, "No app found to open this file type", Toast.LENGTH_SHORT).show()
    }
}

private fun copyUriToTempFile(context: Context, uri: Uri, displayName: String): File? {
    return runCatching {
        val dir = File(context.cacheDir, "drive_uploads").apply { mkdirs() }
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(dir, "${System.currentTimeMillis()}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null
        dest
    }.getOrNull()
}

private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
    var name = uri.lastPathSegment ?: "file"
    var size = 0L
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
            if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
        }
    }
    return name to size
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.getDefault(), "%.1f MB", mb)
    return String.format(Locale.getDefault(), "%.2f GB", mb / 1024.0)
}

private fun formatDate(millis: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))