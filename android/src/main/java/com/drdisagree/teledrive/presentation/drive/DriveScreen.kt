package com.drdisagree.teledrive.presentation.drive

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// Refined modern dark palette
private val DarkBg = Color(0xFF0C0E12)
private val DarkTopBar = Color(0xFF151820)
private val DarkCard = Color(0xFF171A22)
private val DarkCardSelected = Color(0xFF182A44)
private val DarkDialog = Color(0xFF1C1F26)
private val DarkBottomBar = Color(0xFF12141A)
private val DarkSurfaceElevated = Color(0xFF232732)
private val DarkBorder = Color(0xFF2A2F3B)
private val DarkTextPrimary = Color(0xFFF2F4F8)
private val DarkTextSecondary = Color(0xFF98A0B2)
private val DarkAccent = Color(0xFF0D84FF)
private val DarkAccentSoft = Color(0xFF223759)
private val DarkSharedTint = Color(0xFF7C8CFF)
private val DarkDanger = Color(0xFFFF453A)

private enum class DriveNavTab {
    HOME,
    PRIVATE,
    SHARED,
    TRASH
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
    val view = LocalView.current
    val store = remember { DriveStore(context) }

    var entries by remember { mutableStateOf(store.loadEntries()) }
    var currentFolderId by remember { mutableStateOf<String?>(null) }
    var activeTab by remember { mutableStateOf(DriveNavTab.HOME) }
    var searchQuery by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf(DriveViewMode.GRID) }
    var sortField by remember { mutableStateOf(DriveSortField.NAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showFabMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var moveTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var shareTarget by remember { mutableStateOf<DriveEntry?>(null) }
    var deleteConfirmTargets by remember { mutableStateOf<List<DriveEntry>>(emptyList()) }
    var permanentDeleteTargets by remember { mutableStateOf<List<DriveEntry>>(emptyList()) }

    val currentUserId = 1001L
    val isCurrentUserAdmin = true

    val showingTrash = activeTab == DriveNavTab.TRASH
    val filterChannel = when (activeTab) {
        DriveNavTab.PRIVATE -> DriveChannelType.PRIVATE
        DriveNavTab.SHARED -> DriveChannelType.SHARED
        else -> null
    }

    fun persist(next: List<DriveEntry>) {
        entries = next
        store.saveEntries(next)
    }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val parent = entries.firstOrNull { it.id == currentFolderId }
        val channelType = parent?.channelType ?: filterChannel ?: DriveChannelType.PRIVATE
        val code = if (channelType == DriveChannelType.SHARED) DriveEntry.CODE_SHARED else DriveEntry.CODE_PRIVATE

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
                uploaderUserId = currentUserId,
                uploaderName = "Saya",
                isShared = channelType == DriveChannelType.SHARED
            )
        }
        DriveHaptics.confirmAction(context)
        persist(newItems + entries)
        val chLabel = if (channelType == DriveChannelType.SHARED) "Channel Shared" else "Channel Pribadi"
        Toast.makeText(context, "${newItems.size} file masuk ke $chLabel", Toast.LENGTH_SHORT).show()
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

    val visibleItems = remember(entries, currentFolderId, activeTab, searchQuery, sortField, sortAscending) {
        val filtered = entries.filter { item ->
            val trashMatch = if (showingTrash) item.isTrashed else !item.isTrashed
            if (!trashMatch) return@filter false
            if (!showingTrash && item.parentId != currentFolderId) return@filter false
            if (filterChannel != null && item.channelType != filterChannel) return@filter false
            if (searchQuery.isNotBlank() && !item.name.contains(searchQuery.trim(), ignoreCase = true)) return@filter false
            true
        }
        val baseComparator: Comparator<DriveEntry> = when (sortField) {
            DriveSortField.NAME -> compareBy { it.name.lowercase(Locale.getDefault()) }
            DriveSortField.DATE_MODIFIED -> compareBy { it.modifiedAt }
            DriveSortField.SIZE -> compareBy { it.sizeBytes }
            DriveSortField.TYPE -> compareBy { it.kind.name }
        }
        val finalComparator = if (sortAscending) baseComparator else baseComparator.reversed()
        filtered.sortedWith(
            compareByDescending<DriveEntry> { it.isFolder }.then(finalComparator)
        )
    }

    LaunchedEffect(activeTab) {
        if (activeTab == DriveNavTab.TRASH) {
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
                // Top pill search bar (inspired by screenshot, cleaner & simpler)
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
                                        showingTrash -> activeTab = DriveNavTab.HOME
                                        else -> onBackToGallery()
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (selectedIds.isNotEmpty()) Icons.Rounded.Close else Icons.Rounded.ArrowBack,
                                    contentDescription = "Kembali",
                                    tint = DarkTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(Modifier.width(4.dp))

                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = when {
                                            selectedIds.isNotEmpty() -> "${selectedIds.size} dipilih"
                                            breadcrumbs.isNotEmpty() -> "Cari di ${breadcrumbs.last().name}"
                                            showingTrash -> "Cari di Trash"
                                            else -> "Search in Drive"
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
                                        contentDescription = "Hapus pencarian",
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
                }

                // Clean sub-tabs: My Drive | Shared
                if (!showingTrash && breadcrumbs.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        SubTabItem(
                            title = "My Drive",
                            selected = activeTab == DriveNavTab.HOME || activeTab == DriveNavTab.PRIVATE,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.PRIVATE
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SubTabItem(
                            title = "Shared",
                            selected = activeTab == DriveNavTab.SHARED,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.SHARED
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(DarkBorder.copy(alpha = 0.55f))
                    )
                }

                // Breadcrumb path when inside a folder
                if (breadcrumbs.isNotEmpty() && !showingTrash) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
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

                // Toolbar: Sort pill on left, segmented List/Grid toggle on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    DriveHaptics.tap(view)
                                    showSortMenu = true
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = when (sortField) {
                                    DriveSortField.NAME -> "Name"
                                    DriveSortField.DATE_MODIFIED -> "Modified"
                                    DriveSortField.SIZE -> "Size"
                                    DriveSortField.TYPE -> "Type"
                                },
                                color = DarkTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(DarkSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                    contentDescription = "Urutan",
                                    tint = DarkTextPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = DarkDialog
                        ) {
                            listOf(
                                DriveSortField.NAME to "Name",
                                DriveSortField.DATE_MODIFIED to "Date modified",
                                DriveSortField.SIZE to "Size",
                                DriveSortField.TYPE to "Type"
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
            }
        },
        floatingActionButton = {
            if (!showingTrash && selectedIds.isEmpty()) {
                Box {
                    FloatingActionButton(
                        onClick = {
                            DriveHaptics.tap(view)
                            showFabMenu = true
                        },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = DarkAccent,
                        contentColor = Color.White,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah", modifier = Modifier.size(26.dp))
                    }
                    DropdownMenu(
                        expanded = showFabMenu,
                        onDismissRequest = { showFabMenu = false },
                        containerColor = DarkDialog
                    ) {
                        DropdownMenuItem(
                            text = { Text("Folder Baru") },
                            leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
                            colors = darkMenuItemColors(),
                            onClick = {
                                DriveHaptics.tap(view)
                                showFabMenu = false
                                showCreateFolderDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Upload File") },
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
                                    Toast.makeText(context, "${chosen.size} item dipulihkan", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = DarkAccent)
                            ) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Pulihkan")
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
                                Text("Hapus Permanen")
                            }
                        } else {
                            if (chosen.size == 1) {
                                IconButton(onClick = {
                                    DriveHaptics.tap(view)
                                    renameTarget = chosen.first()
                                }) {
                                    Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename", tint = DarkTextPrimary)
                                }
                                IconButton(onClick = {
                                    DriveHaptics.tap(view)
                                    moveTarget = chosen.first()
                                }) {
                                    Icon(Icons.Rounded.DriveFileMove, contentDescription = "Pindah", tint = DarkTextPrimary)
                                }
                                IconButton(onClick = {
                                    DriveHaptics.tap(view)
                                    shareTarget = chosen.first()
                                }) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Bagikan", tint = DarkTextPrimary)
                                }
                            }
                            IconButton(
                                onClick = {
                                    val allowed = chosen.filter { it.canDelete(currentUserId, isCurrentUserAdmin) }
                                    if (allowed.isEmpty()) {
                                        DriveHaptics.deleteWarning(context)
                                        Toast.makeText(context, "Anda hanya bisa menghapus file milik sendiri", Toast.LENGTH_SHORT).show()
                                    } else {
                                        DriveHaptics.deleteWarning(context)
                                        deleteConfirmTargets = allowed
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = DarkDanger)
                            }
                        }
                    }
                }
            } else {
                // Sleek dark bottom navigation bar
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
                            label = "Home",
                            selected = activeTab == DriveNavTab.HOME,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.HOME
                                currentFolderId = null
                            }
                        )
                        BottomNavItem(
                            icon = Icons.Rounded.Lock,
                            label = "Private",
                            selected = activeTab == DriveNavTab.PRIVATE,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.PRIVATE
                                currentFolderId = null
                            }
                        )
                        BottomNavItem(
                            icon = Icons.Rounded.FolderShared,
                            label = "Shared",
                            selected = activeTab == DriveNavTab.SHARED,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.SHARED
                                currentFolderId = null
                            }
                        )
                        BottomNavItem(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "Trash",
                            selected = activeTab == DriveNavTab.TRASH,
                            onClick = {
                                DriveHaptics.tap(view)
                                activeTab = DriveNavTab.TRASH
                                currentFolderId = null
                            }
                        )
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
                            imageVector = if (showingTrash) Icons.Rounded.DeleteOutline else Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = DarkTextSecondary.copy(alpha = 0.75f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (showingTrash) "Trash masih kosong" else "Belum ada folder atau file",
                        style = MaterialTheme.typography.titleMedium,
                        color = DarkTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (showingTrash) {
                            "Item yang dihapus akan disimpan di sini selama 30 hari."
                        } else {
                            "Tekan tombol + untuk membuat folder Private atau Shared, atau mengunggah file."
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
                                            currentFolderId = item.id
                                        } else {
                                            openEntry(context, item)
                                        }
                                    },
                                    onLongClick = {
                                        DriveHaptics.select(view)
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    },
                                    onRename = { renameTarget = item },
                                    onMove = { moveTarget = item },
                                    onShare = { shareTarget = item },
                                    onDownload = { openEntry(context, item) },
                                    onDelete = {
                                        if (showingTrash) {
                                            DriveHaptics.deleteWarning(context)
                                            permanentDeleteTargets = listOf(item)
                                        } else if (item.canDelete(currentUserId, isCurrentUserAdmin)) {
                                            DriveHaptics.deleteWarning(context)
                                            deleteConfirmTargets = listOf(item)
                                        } else {
                                            DriveHaptics.deleteWarning(context)
                                            Toast.makeText(context, "Anda hanya bisa menghapus file milik sendiri", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onRestore = {
                                        DriveHaptics.confirmAction(context)
                                        persist(
                                            entries.map {
                                                if (it.id == item.id) it.copy(trashedAt = null, parentId = it.originalParentId) else it
                                            }
                                        )
                                        Toast.makeText(context, "${item.name} dipulihkan", Toast.LENGTH_SHORT).show()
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
                                            currentFolderId = item.id
                                        } else {
                                            openEntry(context, item)
                                        }
                                    },
                                    onLongClick = {
                                        DriveHaptics.select(view)
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    },
                                    onRename = { renameTarget = item },
                                    onMove = { moveTarget = item },
                                    onShare = { shareTarget = item },
                                    onDownload = { openEntry(context, item) },
                                    onDelete = {
                                        if (showingTrash) {
                                            DriveHaptics.deleteWarning(context)
                                            permanentDeleteTargets = listOf(item)
                                        } else if (item.canDelete(currentUserId, isCurrentUserAdmin)) {
                                            DriveHaptics.deleteWarning(context)
                                            deleteConfirmTargets = listOf(item)
                                        } else {
                                            DriveHaptics.deleteWarning(context)
                                            Toast.makeText(context, "Anda hanya bisa menghapus file milik sendiri", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onRestore = {
                                        DriveHaptics.confirmAction(context)
                                        persist(
                                            entries.map {
                                                if (it.id == item.id) it.copy(trashedAt = null, parentId = it.originalParentId) else it
                                            }
                                        )
                                        Toast.makeText(context, "${item.name} dipulihkan", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog: Buat Folder Baru (pilihan jelas Private vs Shared Folder)
    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        var isSharedFolder by remember { mutableStateOf(activeTab == DriveNavTab.SHARED) }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Folder Baru", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = folderName,
                        onValueChange = { folderName = it },
                        label = { Text("Nama folder") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Simpan ke channel Telegram:",
                        color = DarkTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChannelChoiceCard(
                            title = "Private",
                            subtitle = "Channel pribadi (p)",
                            icon = Icons.Rounded.Lock,
                            accent = DarkAccent,
                            selected = !isSharedFolder,
                            onClick = {
                                DriveHaptics.tap(view)
                                isSharedFolder = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ChannelChoiceCard(
                            title = "Shared",
                            subtitle = "Channel shared (s)",
                            icon = Icons.Rounded.FolderShared,
                            accent = DarkSharedTint,
                            selected = isSharedFolder,
                            onClick = {
                                DriveHaptics.tap(view)
                                isSharedFolder = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = folderName.trim()
                        if (trimmed.isNotEmpty()) {
                            val type = if (isSharedFolder) DriveChannelType.SHARED else DriveChannelType.PRIVATE
                            val code = if (isSharedFolder) DriveEntry.CODE_SHARED else DriveEntry.CODE_PRIVATE
                            val newFolder = DriveEntry(
                                name = trimmed,
                                parentId = currentFolderId,
                                channelType = type,
                                channelCode = code,
                                kind = DriveItemKind.FOLDER,
                                uploaderUserId = currentUserId,
                                uploaderName = "Saya",
                                isShared = isSharedFolder,
                                inviteLink = if (isSharedFolder) "https://t.me/+teledrive-${UUID.randomUUID().toString().take(8)}" else null
                            )
                            DriveHaptics.confirmAction(context)
                            persist(listOf(newFolder) + entries)
                            showCreateFolderDialog = false
                            if (isSharedFolder) shareTarget = newFolder
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = Color.White)
                ) {
                    Text("Buat")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreateFolderDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text("Batal") }
            }
        )
    }

    // Dialog: Rename
    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Ubah Nama", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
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
                            persist(entries.map {
                                if (it.id == target.id) it.copy(name = trimmed, modifiedAt = System.currentTimeMillis()) else it
                            })
                            renameTarget = null
                            selectedIds = emptySet()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = Color.White)
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(
                    onClick = { renameTarget = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text("Batal") }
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
            title = { Text("Pindahkan \"${target.name}\"", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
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
                            Text("Root Drive (Utama)")
                        }
                    } else {
                        Text(
                            text = "Item di folder shared hanya dapat dipindahkan di dalam sesama folder shared.",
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
                ) { Text("Tutup") }
            }
        )
    }

    // Dialog: Share / Add Friend / Invite Link
    shareTarget?.let { target ->
        var usernameInput by remember { mutableStateOf("") }
        val link = target.inviteLink ?: "https://t.me/+teledrive-${target.id.take(8)}"
        AlertDialog(
            onDismissRequest = { shareTarget = null },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Bagikan \"${target.name}\"", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it },
                        label = { Text("Tambah via @username / kontak") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (usernameInput.isNotBlank()) {
                                DriveHaptics.confirmAction(context)
                                val fakeId = usernameInput.trim().hashCode().toLong()
                                persist(entries.map {
                                    if (it.id == target.id) {
                                        it.copy(
                                            isShared = true,
                                            channelType = DriveChannelType.SHARED,
                                            channelCode = DriveEntry.CODE_SHARED,
                                            inviteLink = link,
                                            sharedMemberIds = it.sharedMemberIds + fakeId
                                        )
                                    } else it
                                })
                                Toast.makeText(context, "Undangan dikirim ke ${usernameInput.trim()}", Toast.LENGTH_SHORT).show()
                                usernameInput = ""
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add Friend")
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = DarkSurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = link,
                                color = DarkTextPrimary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    DriveHaptics.tap(view)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Invite Link", link))
                                    Toast.makeText(context, "Link undangan disalin", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin link", tint = DarkAccent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { shareTarget = null },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = Color.White)
                ) { Text("Selesai") }
            }
        )
    }

    // Dialog: Konfirmasi Pindah ke Trash
    if (deleteConfirmTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteConfirmTargets = emptyList() },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Pindahkan ke Trash?", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "${deleteConfirmTargets.size} item akan dipindahkan ke Trash selama 30 hari sebelum dihapus permanen. Anda masih bisa memulihkannya kapan saja.",
                    color = DarkTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        DriveHaptics.deleteWarning(context)
                        val ids = deleteConfirmTargets.map { it.id }.toSet()
                        val now = System.currentTimeMillis()
                        persist(entries.map {
                            if (it.id in ids) it.copy(trashedAt = now, originalParentId = it.parentId) else it
                        })
                        deleteConfirmTargets = emptyList()
                        selectedIds = emptySet()
                        Toast.makeText(context, "Dipindahkan ke Trash", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkDanger, contentColor = Color.White)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteConfirmTargets = emptyList() },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text("Batal") }
            }
        )
    }

    // Dialog: Konfirmasi Hapus Permanen
    if (permanentDeleteTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { permanentDeleteTargets = emptyList() },
            containerColor = DarkDialog,
            titleContentColor = DarkTextPrimary,
            textContentColor = DarkTextSecondary,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Hapus Permanen?", color = DarkTextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "${permanentDeleteTargets.size} item akan dihapus selamanya dan tidak bisa dipulihkan.",
                    color = DarkTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        DriveHaptics.deleteWarning(context)
                        val ids = permanentDeleteTargets.map { it.id }.toSet()
                        persist(entries.filterNot { it.id in ids })
                        permanentDeleteTargets = emptyList()
                        selectedIds = emptySet()
                        Toast.makeText(context, "Dihapus permanen", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkDanger, contentColor = Color.White)
                ) { Text("Hapus Selamanya") }
            },
            dismissButton = {
                TextButton(
                    onClick = { permanentDeleteTargets = emptyList() },
                    colors = ButtonDefaults.textButtonColors(contentColor = DarkTextSecondary)
                ) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun SubTabItem(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = if (selected) DarkAccent else DarkTextSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                .background(if (selected) DarkAccent else Color.Transparent)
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
private fun ChannelChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else DarkSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.8f) else DarkBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else DarkTextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            color = DarkTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = subtitle,
            color = DarkTextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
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
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DarkTextPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = if (showingTrash) {
                    "Sisa ${item.daysLeftInTrash()} hari"
                } else {
                    val tag = if (item.channelType == DriveChannelType.SHARED) "Shared (s)" else "Private (p)"
                    if (item.isFolder) "$tag • Folder" else "$tag • ${formatSize(item.sizeBytes)} • ${formatDate(item.modifiedAt)}"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = DarkTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Opsi", tint = DarkTextSecondary, modifier = Modifier.size(18.dp))
                }
                ItemDropdownMenu(
                    expanded = menuExpanded,
                    showingTrash = showingTrash,
                    isFolder = item.isFolder,
                    onDismiss = { menuExpanded = false },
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Compact, balanced icon badge (NOT oversized!)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Opsi",
                            tint = DarkTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    ItemDropdownMenu(
                        expanded = menuExpanded,
                        showingTrash = showingTrash,
                        isFolder = item.isFolder,
                        onDismiss = { menuExpanded = false },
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
            Text(
                text = if (showingTrash) {
                    "Sisa ${item.daysLeftInTrash()} hari"
                } else if (item.channelType == DriveChannelType.SHARED) {
                    "Shared • s"
                } else {
                    "Private • p"
                },
                color = DarkTextSecondary,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ItemDropdownMenu(
    expanded: Boolean,
    showingTrash: Boolean,
    isFolder: Boolean,
    onDismiss: () -> Unit,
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
                text = { Text("Pulihkan") },
                leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null) },
                colors = darkMenuItemColors(DarkAccent),
                onClick = { onDismiss(); onRestore() }
            )
            DropdownMenuItem(
                text = { Text("Hapus Permanen") },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                colors = darkMenuItemColors(DarkDanger),
                onClick = { onDismiss(); onDelete() }
            )
        } else {
            if (!isFolder) {
                DropdownMenuItem(
                    text = { Text("Buka / Unduh") },
                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                    colors = darkMenuItemColors(),
                    onClick = { onDismiss(); onDownload() }
                )
            }
            DropdownMenuItem(
                text = { Text("Ubah Nama") },
                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                colors = darkMenuItemColors(),
                onClick = { onDismiss(); onRename() }
            )
            DropdownMenuItem(
                text = { Text("Pindahkan") },
                leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null) },
                colors = darkMenuItemColors(),
                onClick = { onDismiss(); onMove() }
            )
            DropdownMenuItem(
                text = { Text("Bagikan / Add Friend") },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                colors = darkMenuItemColors(),
                onClick = { onDismiss(); onShare() }
            )
            DropdownMenuItem(
                text = { Text("Hapus") },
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

private fun openEntry(context: Context, item: DriveEntry) {
    val uriStr = item.localUri ?: run {
        Toast.makeText(context, "File belum tersedia secara lokal", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(uriStr), item.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, "Tidak ada aplikasi untuk membuka format ini", Toast.LENGTH_SHORT).show()
    }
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
