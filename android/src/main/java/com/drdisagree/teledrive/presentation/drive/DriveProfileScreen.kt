package com.drdisagree.teledrive.presentation.drive

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import android.provider.OpenableColumns
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.drdisagree.teledrive.presentation.GalleryActivity
import com.drdisagree.teledrive.presentation.AppI18n
import com.drdisagree.teledrive.presentation.AppThemeState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

private val ProfileBg get() = if (AppThemeState.isLight) Color(0xFFF5F5F7) else Color(0xFF09090B)
private val ProfileCard get() = if (AppThemeState.isLight) Color(0xFFFFFFFF) else Color(0xFF141418)
private val ProfileSurface get() = if (AppThemeState.isLight) Color(0xFFECECF0) else Color(0xFF1C1C22)
private val ProfileBorder get() = if (AppThemeState.isLight) Color(0xFFE2E2E8) else Color(0xFF282830)
private val ProfileTextPrimary get() = if (AppThemeState.isLight) Color(0xFF111114) else Color(0xFFF5F5F7)
private val ProfileTextMuted get() = if (AppThemeState.isLight) Color(0xFF6E6E73) else Color(0xFF8E8E98)
private val ProfileAccentWhite get() = if (AppThemeState.isLight) Color(0xFF111114) else Color(0xFFFFFFFF)
private val ProfileDanger = Color(0xFFFF453A)

@Composable
private fun profileDarkTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ProfileTextPrimary,
    unfocusedTextColor = ProfileTextPrimary,
    cursorColor = ProfileAccentWhite,
    focusedBorderColor = ProfileAccentWhite,
    unfocusedBorderColor = ProfileBorder,
    focusedLabelColor = ProfileTextPrimary,
    unfocusedLabelColor = ProfileTextMuted,
    focusedPlaceholderColor = ProfileTextMuted,
    unfocusedPlaceholderColor = ProfileTextMuted,
    focusedContainerColor = ProfileSurface,
    unfocusedContainerColor = ProfileSurface
)

val ElegantAvatarPalette = listOf(
    "#26262E", "#3B3B46", "#52525E", "#D4D4DC",
    "#2C3E50", "#3D5A80", "#4A4E69", "#5C5470",
    "#2F4F4F", "#3A5A40", "#7F5539", "#6D2E46"
)

object DriveProfileStorage {
    private fun profileFile(context: Context, userId: Long): File {
        val dir = File(context.filesDir, "drive_profiles").apply { mkdirs() }
        return File(dir, "profile_$userId.json")
    }

    fun avatarFile(context: Context, userId: Long): File {
        val dir = File(context.filesDir, "drive_profiles").apply { mkdirs() }
        return File(dir, "avatar_$userId.jpg")
    }

    fun loadLocal(context: Context, userId: Long): DriveUserProfile {
        val file = profileFile(context, userId)
        if (!file.exists()) return DriveUserProfile(userId = userId)
        return runCatching { decodeProfile(file.readText(), userId) }
            .getOrDefault(DriveUserProfile(userId = userId))
    }

    fun saveLocal(context: Context, profile: DriveUserProfile) {
        runCatching {
            profileFile(context, profile.userId).writeText(encodeProfile(profile))
        }
    }

    fun tagFor(userId: Long): String = "#profile:$userId"
    fun fileNameFor(userId: Long): String = "td_profile_$userId.json"

    fun parseColorOrNull(hex: String?): Color? {
        if (hex.isNullOrBlank()) return null
        val normalized = if (hex.startsWith("#")) hex.trim() else "#${hex.trim()}"
        if (normalized.length != 7 && normalized.length != 9) return null
        return runCatching { Color(android.graphics.Color.parseColor(normalized)) }.getOrNull()
    }

    fun autoAvatarColor(userId: Long, name: String): Color {
        val seed = abs((userId * 31L + name.hashCode()).toInt())
        val hex = ElegantAvatarPalette[seed % ElegantAvatarPalette.size]
        return parseColorOrNull(hex) ?: Color(0xFF26262E)
    }

    fun resolveAvatarBg(userId: Long, name: String, customHex: String?): Color =
        parseColorOrNull(customHex) ?: autoAvatarColor(userId, name)

    fun contrastTextColor(bg: Color): Color =
        if (bg.luminance() > 0.52f) Color(0xFF09090B) else Color(0xFFF5F5F7)

    fun encodeProfile(p: DriveUserProfile): String {
        val obj = JSONObject()
        obj.put("userId", p.userId)
        obj.put("nickname", p.nickname.take(DriveUserProfile.MAX_NICKNAME_LENGTH))
        if (p.username != null) obj.put("username", p.username)
        obj.put("bio", p.bio.take(DriveUserProfile.MAX_BIO_LENGTH))
        if (p.avatarPath != null) obj.put("avatarPath", p.avatarPath)
        if (p.avatarColorHex != null) obj.put("avatarColorHex", p.avatarColorHex)
        obj.put("updatedAt", p.updatedAt)
        val arr = JSONArray()
        for (m in p.mediaItems) {
            val mo = JSONObject()
            mo.put("id", m.id)
            mo.put("name", m.name)
            mo.put("mimeType", m.mimeType)
            if (m.localPath != null) mo.put("localPath", m.localPath)
            if (m.cloudFileId != null) mo.put("cloudFileId", m.cloudFileId)
            if (m.sourceDriveId != null) mo.put("sourceDriveId", m.sourceDriveId)
            mo.put("caption", m.caption.take(DriveUserProfile.MAX_MEDIA_CAPTION_LENGTH))
            mo.put("isPinned", m.isPinned)
            mo.put("createdAt", m.createdAt)
            arr.put(mo)
        }
        obj.put("mediaItems", arr)
        return obj.toString()
    }

    fun decodeProfile(raw: String, fallbackUserId: Long): DriveUserProfile {
        val obj = JSONObject(raw)
        val media = mutableListOf<DriveProfileMediaItem>()
        val arr = obj.optJSONArray("mediaItems")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val mo = arr.optJSONObject(i) ?: continue
                media.add(
                    DriveProfileMediaItem(
                        id = mo.optString("id", UUID.randomUUID().toString()),
                        name = mo.optString("name", "Media"),
                        mimeType = mo.optString("mimeType", "image/jpeg"),
                        localPath = mo.optString("localPath").takeIf { it.isNotBlank() },
                        cloudFileId = mo.optString("cloudFileId").takeIf { it.isNotBlank() },
                        sourceDriveId = mo.optString("sourceDriveId").takeIf { it.isNotBlank() },
                        caption = mo.optString("caption", ""),
                        isPinned = mo.optBoolean("isPinned", false),
                        createdAt = mo.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }
        return DriveUserProfile(
            userId = obj.optLong("userId", fallbackUserId),
            nickname = obj.optString("nickname", "").take(DriveUserProfile.MAX_NICKNAME_LENGTH),
            username = obj.optString("username").takeIf { it.isNotBlank() },
            bio = obj.optString("bio", "").take(DriveUserProfile.MAX_BIO_LENGTH),
            avatarPath = obj.optString("avatarPath").takeIf { it.isNotBlank() },
            avatarColorHex = obj.optString("avatarColorHex").takeIf { it.isNotBlank() },
            mediaItems = media,
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    suspend fun syncPull(
        context: Context,
        telegramClient: TelegramClient?,
        sharedChatId: Long?,
        userId: Long
    ): DriveUserProfile {
        val local = loadLocal(context, userId)
        if (telegramClient == null || sharedChatId == null || sharedChatId == 0L) return local
        return withContext(Dispatchers.IO) {
            runCatching {
                val tag = tagFor(userId)
                val targetName = fileNameFor(userId)
                val firstPage = telegramClient.fetchDocuments(sharedChatId, 0L, 100)
                val secondPage = if (firstPage.nextFromMessageId != 0L) {
                    runCatching { telegramClient.fetchDocuments(sharedChatId, firstPage.nextFromMessageId, 100) }.getOrNull()
                } else null
                val thirdCursor = secondPage?.nextFromMessageId ?: 0L
                val thirdPage = if (thirdCursor != 0L) {
                    runCatching { telegramClient.fetchDocuments(sharedChatId, thirdCursor, 100) }.getOrNull()
                } else null
                val allDocs = firstPage.documents +
                    (secondPage?.documents.orEmpty()) +
                    (thirdPage?.documents.orEmpty())
                val doc = allDocs
                    .filter { it.caption.trim().startsWith(tag) || it.fileName == targetName }
                    .maxByOrNull { it.messageId }
                    ?: return@withContext local
                var downloadedPath: String? = null
                telegramClient.downloadDocument(doc.remoteFileId).collect { ev ->
                    if (ev is TelegramDownloadEvent.Completed) downloadedPath = ev.localPath
                }
                val path = downloadedPath ?: return@withContext local
                val rawJson = File(path).readText()
                val rawObj = JSONObject(rawJson)
                val avatarRemoved = rawObj.optBoolean("avatarRemoved", false)
                var remote = decodeProfile(rawJson, userId)
                val localAvatarTarget = avatarFile(context, userId)
                if (avatarRemoved) {
                    runCatching { if (localAvatarTarget.exists()) localAvatarTarget.delete() }
                    remote = remote.copy(avatarPath = null)
                } else {
                    val avatarTag = "#profile_avatar:$userId"
                    val avatarFileName = "profile_avatar_$userId.jpg"
                    val avatarDoc = allDocs
                        .filter { it.caption.trim().startsWith(avatarTag) || it.fileName == avatarFileName }
                        .maxByOrNull { it.messageId }
                    val avPrefs = context.getSharedPreferences("drive_avatar_sync", Context.MODE_PRIVATE)
                    val lastRemoteAvId = avPrefs.getString("av_fid_$userId", null)
                    val needDownloadAvatar = avatarDoc != null &&
                        (!localAvatarTarget.isFile ||
                            avatarDoc.remoteFileId != lastRemoteAvId ||
                            remote.updatedAt >= local.updatedAt)
                    if (needDownloadAvatar && avatarDoc != null) {
                        var downloadedAvatarPath: String? = null
                        telegramClient.downloadDocument(avatarDoc.remoteFileId).collect { ev ->
                            if (ev is TelegramDownloadEvent.Completed) downloadedAvatarPath = ev.localPath
                        }
                        if (downloadedAvatarPath != null) {
                            runCatching {
                                File(downloadedAvatarPath!!).copyTo(localAvatarTarget, overwrite = true)
                                avPrefs.edit().putString("av_fid_$userId", avatarDoc.remoteFileId).apply()
                            }
                        }
                    }
                    remote = if (localAvatarTarget.isFile) {
                        remote.copy(avatarPath = localAvatarTarget.absolutePath)
                    } else {
                        val validLocal = local.avatarPath?.takeIf { File(it).isFile }
                        remote.copy(avatarPath = validLocal)
                    }
                }
                // Download remote profile media items that do not exist locally on this device
                val mediaDir = File(context.filesDir, "profile_media").apply { mkdirs() }
                val syncedMedia = remote.mediaItems.map { item ->
                    val hasLocal = !item.localPath.isNullOrBlank() && File(item.localPath).isFile
                    if (hasLocal) return@map item
                    val mediaTag = "#profile_media:${userId}:${item.id}"
                    val remoteDoc = allDocs.firstOrNull {
                        it.caption.trim().startsWith(mediaTag) || it.fileName.startsWith("profile_media_${userId}_${item.id}")
                    }
                    val candidateIds = listOfNotNull(
                        remoteDoc?.remoteFileId?.takeIf { it.isNotBlank() },
                        item.cloudFileId?.takeIf { it.isNotBlank() }
                    ).distinct()
                    if (candidateIds.isEmpty()) return@map item
                    val ext = item.name.substringAfterLast('.', if (item.isVideo) "mp4" else "jpg").filter { it.isLetterOrDigit() }.lowercase().take(8).ifBlank { if (item.isVideo) "mp4" else "jpg" }
                    val targetFile = File(mediaDir, "pm_${userId}_${item.id}.$ext")
                    var resolvedRemoteId = candidateIds.first()
                    if (!targetFile.isFile) {
                        for (cid in candidateIds) {
                            var dlPath: String? = null
                            runCatching {
                                telegramClient.downloadDocument(cid).collect { ev ->
                                    if (ev is TelegramDownloadEvent.Completed) dlPath = ev.localPath
                                }
                            }
                            if (!dlPath.isNullOrBlank()) {
                                runCatching { File(dlPath!!).copyTo(targetFile, overwrite = true) }
                                if (targetFile.isFile) {
                                    resolvedRemoteId = cid
                                    break
                                }
                            }
                        }
                    }
                    if (targetFile.isFile) item.copy(localPath = targetFile.absolutePath, cloudFileId = resolvedRemoteId)
                    else item.copy(cloudFileId = resolvedRemoteId)
                }
                remote = remote.copy(mediaItems = syncedMedia)
                val syncPrefs = context.getSharedPreferences("drive_avatar_sync", Context.MODE_PRIVATE)
                val lastProfMsgId = syncPrefs.getLong("prof_mid_$userId", -1L)
                val profileDocChanged = doc.messageId != lastProfMsgId ||
                    remote.nickname != local.nickname ||
                    remote.bio != local.bio ||
                    remote.avatarColorHex != local.avatarColorHex
                if (profileDocChanged ||
                    remote.updatedAt >= local.updatedAt ||
                    (local.avatarPath.isNullOrBlank() && !remote.avatarPath.isNullOrBlank()) ||
                    remote.mediaItems.any { r -> r.localPath != null && File(r.localPath).isFile && local.mediaItems.none { it.id == r.id && !it.localPath.isNullOrBlank() && File(it.localPath).isFile } }
                ) {
                    syncPrefs.edit().putLong("prof_mid_$userId", doc.messageId).apply()
                    saveLocal(context, remote)
                    remote
                } else local
            }.getOrDefault(local)
        }
    }

    suspend fun syncPush(
        context: Context,
        telegramClient: TelegramClient?,
        sharedChatId: Long?,
        profile: DriveUserProfile
    ) {
        val stamped = profile.copy(updatedAt = System.currentTimeMillis())
        saveLocal(context, stamped)
        if (telegramClient == null || sharedChatId == null || sharedChatId == 0L) return
        withContext(Dispatchers.IO) {
            runCatching {
                val firstPage = telegramClient.fetchDocuments(sharedChatId, 0L, 100)
                val secondPage = if (firstPage.nextFromMessageId != 0L) {
                    runCatching { telegramClient.fetchDocuments(sharedChatId, firstPage.nextFromMessageId, 100) }.getOrNull()
                } else null
                val thirdCursor = secondPage?.nextFromMessageId ?: 0L
                val thirdPage = if (thirdCursor != 0L) {
                    runCatching { telegramClient.fetchDocuments(sharedChatId, thirdCursor, 100) }.getOrNull()
                } else null
                val allDocs = firstPage.documents +
                    (secondPage?.documents.orEmpty()) +
                    (thirdPage?.documents.orEmpty())
                val avatarTag = "#profile_avatar:${stamped.userId}"
                val avatarFileName = "profile_avatar_${stamped.userId}.jpg"
                val localAvatar = stamped.avatarPath?.let { File(it) }?.takeIf { it.isFile }
                val existingAvatar = allDocs
                    .filter { it.caption.trim().startsWith(avatarTag) || it.fileName == avatarFileName }
                    .maxByOrNull { it.messageId }
                if (localAvatar != null) {
                    val editedAvOk = if (existingAvatar != null) {
                        runCatching {
                            telegramClient.editDocument(sharedChatId, existingAvatar.messageId, localAvatar.absolutePath, avatarTag)
                        }.isSuccess
                    } else false
                    if (!editedAvOk) {
                        runCatching {
                            telegramClient.uploadDocument(
                                chatId = sharedChatId,
                                localPath = localAvatar.absolutePath,
                                fileName = avatarFileName,
                                mimeType = "image/jpeg",
                                caption = avatarTag
                            ).collect { ev ->
                                if (ev is TelegramUploadEvent.Completed) Unit
                            }
                        }
                    }
                }

                // Upload any new local profile media items so other users can preview them
                val uploadedMedia = stamped.mediaItems.map { item ->
                    val localFile = item.localPath?.let { File(it) }?.takeIf { it.isFile }
                    val mediaTag = "#profile_media:${stamped.userId}:${item.id}"
                    val ext = item.name.substringAfterLast('.', if (item.isVideo) "mp4" else "jpg").filter { it.isLetterOrDigit() }.lowercase().take(8).ifBlank { if (item.isVideo) "mp4" else "jpg" }
                    val mediaFileName = "profile_media_${stamped.userId}_${item.id}.$ext"
                    val existingMediaDoc = allDocs.firstOrNull {
                        it.caption.trim().startsWith(mediaTag) || it.fileName == mediaFileName
                    }
                    if (existingMediaDoc != null) {
                        return@map item.copy(cloudFileId = existingMediaDoc.remoteFileId)
                    }
                    if (localFile == null) return@map item
                    var uploadedRemoteId: String? = null
                    runCatching {
                        telegramClient.uploadDocument(
                            chatId = sharedChatId,
                            localPath = localFile.absolutePath,
                            fileName = mediaFileName,
                            mimeType = item.mimeType,
                            caption = mediaTag
                        ).collect { ev ->
                            if (ev is TelegramUploadEvent.Completed) {
                                uploadedRemoteId = ev.document.remoteFileId
                            }
                        }
                    }
                    if (!uploadedRemoteId.isNullOrBlank()) item.copy(cloudFileId = uploadedRemoteId) else item
                }
                val stampedWithMedia = if (uploadedMedia != stamped.mediaItems) {
                    stamped.copy(mediaItems = uploadedMedia).also { saveLocal(context, it) }
                } else stamped

                val tag = tagFor(stampedWithMedia.userId)
                val targetName = fileNameFor(stampedWithMedia.userId)
                val tmp = File(context.cacheDir, targetName)
                val jsonObj = JSONObject(encodeProfile(stampedWithMedia))
                jsonObj.put("avatarRemoved", localAvatar == null)
                tmp.writeText(jsonObj.toString())
                val existing = allDocs
                    .filter { it.caption.trim().startsWith(tag) || it.fileName == targetName }
                    .maxByOrNull { it.messageId }
                val editedJsonOk = if (existing != null) {
                    runCatching {
                        telegramClient.editDocument(sharedChatId, existing.messageId, tmp.absolutePath, tag)
                    }.isSuccess
                } else false
                if (!editedJsonOk) {
                    telegramClient.uploadDocument(
                        chatId = sharedChatId,
                        localPath = tmp.absolutePath,
                        fileName = targetName,
                        mimeType = "application/json",
                        caption = tag
                    ).collect { ev ->
                        if (ev is TelegramUploadEvent.Completed) Unit
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileAvatarView(
    userId: Long,
    name: String,
    photoPath: String?,
    customColorHex: String? = null,
    size: Dp = 38.dp,
    borderWidth: Dp = 1.dp,
    borderColor: Color = Color(0xFF3A3A44),
    modifier: Modifier = Modifier
) {
    val photoFile = if (!photoPath.isNullOrBlank()) File(photoPath) else null
    val fileStamp = if (photoFile != null && photoFile.exists()) "${photoFile.lastModified()}_${photoFile.length()}" else ""
    val bmp = remember(photoPath, fileStamp) {
        if (photoFile != null && photoFile.exists()) {
            runCatching { BitmapFactory.decodeFile(photoPath) }.getOrNull()
        } else null
    }
    val bgColor = remember(userId, name, customColorHex) {
        DriveProfileStorage.resolveAvatarBg(userId, name, customColorHex)
    }
    val fgColor = remember(bgColor) {
        DriveProfileStorage.contrastTextColor(bgColor)
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(borderWidth, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val initial = name.trim().firstOrNull()?.uppercase() ?: "?"
            Text(
                text = initial,
                color = fgColor,
                fontSize = (size.value * 0.4f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ProfileAvatarColorDialog(
    userId: Long,
    displayName: String,
    currentHex: String?,
    onSaveHex: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedHex by remember { mutableStateOf(currentHex.orEmpty()) }
    var hexInput by remember { mutableStateOf(currentHex.orEmpty()) }
    val previewBg = remember(selectedHex, userId, displayName) {
        DriveProfileStorage.resolveAvatarBg(userId, displayName, selectedHex.takeIf { it.isNotBlank() })
    }
    val previewFg = remember(previewBg) { DriveProfileStorage.contrastTextColor(previewBg) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ProfileCard,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text("Avatar Color", color = ProfileTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(previewBg)
                            .border(1.5.dp, Color(0xFF454552), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = displayName.trim().firstOrNull()?.uppercase() ?: "?",
                            color = previewFg,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Curated palette grid (4 x 3)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ElegantAvatarPalette.chunked(4).forEach { rowColors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            rowColors.forEach { hex ->
                                val c = DriveProfileStorage.parseColorOrNull(hex) ?: Color(0xFF26262E)
                                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) ProfileAccentWhite else Color(0xFF3A3A44),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            selectedHex = hex
                                            hexInput = hex
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = DriveProfileStorage.contrastTextColor(c),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Manual HEX input
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw.take(7)
                        if (DriveProfileStorage.parseColorOrNull(hexInput) != null) {
                            selectedHex = if (hexInput.startsWith("#")) hexInput else "#$hexInput"
                        }
                    },
                    label = { Text("HEX Code (e.g. #3D5A80)", color = ProfileTextMuted, fontSize = 12.sp) },
                    singleLine = true,
                    colors = profileDarkTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                TextButton(
                    onClick = {
                        selectedHex = ""
                        hexInput = ""
                    }
                ) {
                    Text("Reset to auto color", color = ProfileTextMuted, fontSize = 12.sp)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(AppI18n.tr("cancel"), color = ProfileTextMuted) }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ProfileAccentWhite, contentColor = ProfileBg),
                onClick = {
                    val finalHex = selectedHex.takeIf { it.isNotBlank() && DriveProfileStorage.parseColorOrNull(it) != null }
                    onSaveHex(finalHex)
                }
            ) {
                Text(AppI18n.tr("save"))
            }
        }
    )
}

@Composable
fun ProfileAvatarCropDialog(
    imageUri: Uri,
    userId: Long,
    onCropped: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rawBitmap = remember(imageUri) {
        runCatching {
            context.contentResolver.openInputStream(imageUri)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var saving by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(24.dp))
                .background(ProfileCard)
                .border(1.dp, ProfileBorder, RoundedCornerShape(24.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Crop Profile Photo",
                color = ProfileTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Pinch to zoom · Drag to position",
                color = ProfileTextMuted,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .size(240.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0A0A0D))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            val nx = (offsetX + pan.x).coerceIn(-360f, 360f)
                            val ny = (offsetY + pan.y).coerceIn(-360f, 360f)
                            // Magnetic center snap
                            offsetX = if (abs(nx) < 16f) 0f else nx
                            offsetY = if (abs(ny) < 16f) 0f else ny
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (rawBitmap != null) {
                    Image(
                        bitmap = rawBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                    )
                }
                // 3x3 Rule-of-thirds grid + circular crop guide
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = 0.35f)
                    val thirdW = size.width / 3f
                    val thirdH = size.height / 3f
                    drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1f)
                    drawLine(gridColor, Offset(thirdW * 2, 0f), Offset(thirdW * 2, size.height), strokeWidth = 1f)
                    drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1f)
                    drawLine(gridColor, Offset(0f, thirdH * 2), Offset(size.width, thirdH * 2), strokeWidth = 1f)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = size.minDimension / 2f,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(AppI18n.tr("cancel"), color = ProfileTextMuted) }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = rawBitmap != null && !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = ProfileAccentWhite, contentColor = ProfileBg),
                    onClick = {
                        val bmp = rawBitmap ?: return@Button
                        saving = true
                        scope.launch(Dispatchers.IO) {
                            val side = (min(bmp.width, bmp.height) / scale.coerceAtLeast(1f)).toInt().coerceIn(1, min(bmp.width, bmp.height))
                            val panFracX = (-offsetX / (240f * scale.coerceAtLeast(1f))).coerceIn(-0.5f, 0.5f)
                            val panFracY = (-offsetY / (240f * scale.coerceAtLeast(1f))).coerceIn(-0.5f, 0.5f)
                            val cx = (((bmp.width - side) / 2f) + panFracX * bmp.width).toInt().coerceIn(0, bmp.width - side)
                            val cy = (((bmp.height - side) / 2f) + panFracY * bmp.height).toInt().coerceIn(0, bmp.height - side)
                            val cropped = Bitmap.createBitmap(bmp, cx, cy, side, side)
                            val scaled = Bitmap.createScaledBitmap(cropped, 512, 512, true)
                            val dest = DriveProfileStorage.avatarFile(context, userId)
                            FileOutputStream(dest).use { fos ->
                                scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                            }
                            withContext(Dispatchers.Main) {
                                saving = false
                                onCropped(dest.absolutePath)
                            }
                        }
                    }
                ) {
                    if (saving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ProfileBg)
                    } else {
                        Text("Save Photo")
                    }
                }
            }
        }
    }
}

@Composable
fun DriveProfileTabContent(
    currentUserId: Long,
    currentUsername: String?,
    sharedChatId: Long?,
    telegramClient: TelegramClient?,
    trashedDriveIds: Set<String>,
    onProfileUpdated: (DriveUserProfile) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var profile by remember(currentUserId) {
        mutableStateOf(DriveProfileStorage.loadLocal(context, currentUserId).copy(username = currentUsername))
    }
    var isSyncing by remember { mutableStateOf(false) }
    var showEditInfoDialog by remember { mutableStateOf(false) }
    var showColorDialog by remember { mutableStateOf(false) }
    var showRemovePhotoConfirm by remember { mutableStateOf(false) }
    var cropSourceUri by remember { mutableStateOf<Uri?>(null) }
    var showAllMediaDialog by remember { mutableStateOf(false) }
    var previewMedia by remember { mutableStateOf<DriveProfileMediaItem?>(null) }
    var captionTarget by remember { mutableStateOf<DriveProfileMediaItem?>(null) }
    var deleteMediaConfirmTarget by remember { mutableStateOf<DriveProfileMediaItem?>(null) }

    // Explicitly open TeleDrive's own GalleryActivity picker instead of GetContent(),
    // which on Android 13/14+ routes to the local Android Photo Picker.
    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data?.takeIf { result.resultCode == android.app.Activity.RESULT_OK }
        if (uri != null) cropSourceUri = uri
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val name = queryMediaFileName(context, uri)
                val dir = File(context.filesDir, "profile_media").apply { mkdirs() }
                val ext = name.substringAfterLast('.', if (mime.startsWith("video/")) "mp4" else "jpg")
                val dest = File(dir, "pm_${UUID.randomUUID()}.$ext")
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        dest.outputStream().use { out -> inp.copyTo(out) }
                    }
                    val newItem = DriveProfileMediaItem(
                        name = name,
                        mimeType = mime,
                        localPath = dest.absolutePath,
                        createdAt = System.currentTimeMillis()
                    )
                    val updated = profile.copy(mediaItems = listOf(newItem) + profile.mediaItems)
                    withContext(Dispatchers.Main) {
                        profile = updated
                        onProfileUpdated(updated)
                        Toast.makeText(context, "Media added to profile", Toast.LENGTH_SHORT).show()
                    }
                    DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated)
                }
            }
        }
    }

    LaunchedEffect(currentUserId, sharedChatId) {
        isSyncing = true
        val remote = DriveProfileStorage.syncPull(context, telegramClient, sharedChatId, currentUserId)
        val tgUsername = currentUsername?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
            ?: runCatching { telegramClient?.getCurrentUser()?.username?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() } }.getOrNull()
            ?: remote.username?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
        profile = remote.copy(username = tgUsername)
        onProfileUpdated(profile)
        isSyncing = false
    }

    val visibleMedia = remember(profile.mediaItems, trashedDriveIds) { profile.visibleMedia(trashedDriveIds) }
    val mainThree = remember(profile.mediaItems, trashedDriveIds) { profile.mainThreeMedia(trashedDriveIds) }
    val displayName = profile.effectiveDisplayName(currentUsername ?: "Me")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ProfileBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile Header Card (Discord-style)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(ProfileCard)
                .border(1.dp, ProfileBorder, RoundedCornerShape(22.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AppI18n.tr("my_profile"),
                    color = ProfileTextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    enabled = !isSyncing,
                    onClick = {
                        DriveHaptics.tap(view)
                        scope.launch {
                            isSyncing = true
                            val r = DriveProfileStorage.syncPull(context, telegramClient, sharedChatId, currentUserId)
                            profile = r.copy(username = currentUsername ?: r.username)
                            onProfileUpdated(profile)
                            isSyncing = false
                        }
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ProfileAccentWhite)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Sync profile", tint = ProfileTextPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            ProfileAvatarView(
                userId = currentUserId,
                name = displayName,
                photoPath = profile.avatarPath,
                customColorHex = profile.avatarColorHex,
                size = 86.dp,
                borderWidth = 2.dp,
                borderColor = Color(0xFF3E3E4A),
                modifier = Modifier.clickable {
                    DriveHaptics.tap(view)
                    runCatching {
                        avatarPicker.launch(
                            Intent(context, GalleryActivity::class.java)
                                .setAction(Intent.ACTION_PICK)
                                .setType("image/*")
                        )
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = displayName,
                color = ProfileTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val cardUsername = (profile.username ?: currentUsername)?.trim()?.removePrefix("@")
            if (!cardUsername.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "@$cardUsername",
                    color = ProfileTextMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = profile.bio.ifBlank { AppI18n.tr("no_bio") },
                color = if (profile.bio.isBlank()) ProfileTextMuted else ProfileTextPrimary.copy(alpha = 0.9f),
                fontSize = 13.sp,
                fontStyle = if (profile.bio.isBlank()) FontStyle.Italic else FontStyle.Normal
            )

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { DriveHaptics.tap(view); showEditInfoDialog = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = ProfileTextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(AppI18n.tr("edit_profile"), color = ProfileTextPrimary, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { DriveHaptics.tap(view); showColorDialog = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = ProfileTextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(AppI18n.tr("color"), color = ProfileTextPrimary, fontSize = 12.sp)
                }
            }

            if (!profile.avatarPath.isNullOrBlank()) {
                TextButton(
                    onClick = { DriveHaptics.tap(view); showRemovePhotoConfirm = true }
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = ProfileDanger, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(AppI18n.tr("remove_photo"), color = ProfileDanger, fontSize = 12.sp)
                }
            }
        }

        // Main 3 Bio Media Section (like Main Albums in Gallery)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(ProfileCard)
                .border(1.dp, ProfileBorder, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Profile Media (${visibleMedia.size})",
                    color = ProfileTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            DriveHaptics.tap(view)
                            mediaPicker.launch(arrayOf("image/*", "video/*"))
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add media", tint = ProfileTextPrimary)
                    }
                    IconButton(
                        onClick = {
                            DriveHaptics.tap(view)
                            showAllMediaDialog = true
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.ArrowForward, contentDescription = "See all media", tint = ProfileTextPrimary)
                    }
                }
            }

            if (mainThree.isEmpty()) {
                Text(
                    text = "No bio media yet. Tap + to add photos or videos.",
                    color = ProfileTextMuted,
                    fontSize = 12.sp,
                    fontStyle = FontStyle.Italic
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    mainThree.forEach { item ->
                        ProfileMediaThumbCard(
                            item = item,
                            modifier = Modifier.weight(1f),
                            onClick = { previewMedia = item }
                        )
                    }
                    repeat((3 - mainThree.size).coerceAtLeast(0)) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    // Edit Nickname & Bio dialog (with unsaved changes confirm dialog)
    if (showEditInfoDialog) {
        var nick by remember { mutableStateOf(profile.nickname) }
        var bio by remember { mutableStateOf(profile.bio) }
        var showDiscardConfirm by remember { mutableStateOf(false) }
        val hasUnsavedChanges = nick.trim() != profile.nickname.trim() || bio.trim() != profile.bio.trim()
        AlertDialog(
            onDismissRequest = {
                if (hasUnsavedChanges) showDiscardConfirm = true else showEditInfoDialog = false
            },
            containerColor = ProfileCard,
            shape = RoundedCornerShape(22.dp),
            title = { Text(AppI18n.tr("edit_profile"), color = ProfileTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Shortcut to change profile photo directly inside Edit Profile
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .clickable {
                                DriveHaptics.tap(view)
                                runCatching {
                                    avatarPicker.launch(
                                        Intent(context, GalleryActivity::class.java)
                                            .setAction(Intent.ACTION_PICK)
                                            .setType("image/*")
                                    )
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            ProfileAvatarView(
                                userId = currentUserId,
                                name = displayName,
                                photoPath = profile.avatarPath,
                                customColorHex = profile.avatarColorHex,
                                size = 72.dp,
                                borderWidth = 2.dp,
                                borderColor = Color(0xFF3E3E4A)
                            )
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(ProfileAccentWhite)
                                    .border(1.5.dp, ProfileCard, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.PhotoCamera,
                                    contentDescription = "Change Photo",
                                    tint = ProfileBg,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = AppI18n.tr("change_photo"),
                            color = ProfileAccentWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    OutlinedTextField(
                        value = nick,
                        onValueChange = { if (it.length <= DriveUserProfile.MAX_NICKNAME_LENGTH) nick = it },
                        label = { Text("${AppI18n.tr("nickname")} (${nick.length}/${DriveUserProfile.MAX_NICKNAME_LENGTH})", color = ProfileTextMuted, fontSize = 12.sp) },
                        singleLine = true,
                        colors = profileDarkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val tgUser = (profile.username ?: currentUsername)?.trim()?.removePrefix("@").orEmpty()
                    OutlinedTextField(
                        value = if (tgUser.isNotBlank()) "@$tgUser" else "No Telegram username",
                        onValueChange = {},
                        readOnly = true,
                        enabled = false,
                        label = { Text("Username (Telegram)", color = ProfileTextMuted, fontSize = 12.sp) },
                        singleLine = true,
                        colors = profileDarkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { if (it.length <= DriveUserProfile.MAX_BIO_LENGTH) bio = it },
                        label = { Text("${AppI18n.tr("bio")} (${bio.length}/${DriveUserProfile.MAX_BIO_LENGTH})", color = ProfileTextMuted, fontSize = 12.sp) },
                        maxLines = 4,
                        colors = profileDarkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    DriveHaptics.tap(view)
                    if (hasUnsavedChanges) showDiscardConfirm = true else showEditInfoDialog = false
                }) { Text(AppI18n.tr("cancel"), color = ProfileTextMuted) }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ProfileAccentWhite, contentColor = ProfileBg),
                    onClick = {
                        DriveHaptics.select(view)
                        val updated = profile.copy(nickname = nick.trim(), bio = bio.trim())
                        profile = updated
                        onProfileUpdated(updated)
                        showEditInfoDialog = false
                        scope.launch { DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated) }
                    }
                ) { Text(AppI18n.tr("save")) }
            }
        )
        if (showDiscardConfirm) {
            AlertDialog(
                onDismissRequest = { showDiscardConfirm = false },
                containerColor = ProfileCard,
                shape = RoundedCornerShape(22.dp),
                title = { Text("Unsaved changes", color = ProfileTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
                text = { Text("Do you want to save your profile changes before closing?", color = ProfileTextMuted, fontSize = 13.sp) },
                dismissButton = {
                    TextButton(onClick = {
                        DriveHaptics.tap(view)
                        showDiscardConfirm = false
                    }) { Text("Continue editing", color = ProfileTextPrimary) }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = {
                            DriveHaptics.tap(view)
                            showDiscardConfirm = false
                            showEditInfoDialog = false
                        }) { Text("Discard", color = ProfileDanger) }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = ProfileAccentWhite, contentColor = ProfileBg),
                            onClick = {
                                DriveHaptics.select(view)
                                val updated = profile.copy(nickname = nick.trim(), bio = bio.trim())
                                profile = updated
                                onProfileUpdated(updated)
                                showDiscardConfirm = false
                                showEditInfoDialog = false
                                scope.launch { DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated) }
                            }
                        ) { Text(AppI18n.tr("save")) }
                    }
                }
            )
        }
    }

    // Confirm Remove PP dialog
    if (showRemovePhotoConfirm) {
        AlertDialog(
            onDismissRequest = { showRemovePhotoConfirm = false },
            containerColor = ProfileCard,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Remove profile photo?", color = ProfileTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text("Your avatar will return to your initial letter for everyone.", color = ProfileTextMuted, fontSize = 13.sp) },
            dismissButton = {
                TextButton(onClick = { showRemovePhotoConfirm = false }) { Text(AppI18n.tr("cancel"), color = ProfileTextMuted) }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ProfileDanger, contentColor = Color.White),
                    onClick = {
                        profile.avatarPath?.let { runCatching { File(it).delete() } }
                        val updated = profile.copy(avatarPath = null)
                        profile = updated
                        onProfileUpdated(updated)
                        showRemovePhotoConfirm = false
                        scope.launch { DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated) }
                    }
                ) { Text("Remove") }
            }
        )
    }

    if (showColorDialog) {
        ProfileAvatarColorDialog(
            userId = currentUserId,
            displayName = displayName,
            currentHex = profile.avatarColorHex,
            onSaveHex = { newHex ->
                val updated = profile.copy(avatarColorHex = newHex)
                profile = updated
                onProfileUpdated(updated)
                showColorDialog = false
                scope.launch { DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated) }
            },
            onDismiss = { showColorDialog = false }
        )
    }

    cropSourceUri?.let { uri ->
        ProfileAvatarCropDialog(
            imageUri = uri,
            userId = currentUserId,
            onCropped = { savedPath ->
                val updated = profile.copy(avatarPath = savedPath)
                profile = updated
                onProfileUpdated(updated)
                cropSourceUri = null
                scope.launch { DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated) }
            },
            onDismiss = { cropSourceUri = null }
        )
    }

    if (showAllMediaDialog) {
        ProfileAllMediaDialog(
            title = "$displayName's Media",
            items = visibleMedia,
            canManage = true,
            onPreview = { previewMedia = it },
            onTogglePin = { item ->
                val curPinned = profile.mediaItems.count { it.isPinned }
                if (!item.isPinned && curPinned >= DriveUserProfile.MAX_PINNED_PROFILE_MEDIA) {
                    Toast.makeText(context, "Max 3 pinned media. Unpin one first.", Toast.LENGTH_SHORT).show()
                } else {
                    val updated = profile.copy(
                        mediaItems = profile.mediaItems.map {
                            if (it.id == item.id) it.copy(isPinned = !it.isPinned) else it
                        }
                    )
                    profile = updated
                    onProfileUpdated(updated)
                    scope.launch { DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated) }
                }
            },
            onEditCaption = { captionTarget = it },
            onDelete = { item ->
                DriveHaptics.tap(view)
                deleteMediaConfirmTarget = item
            },
            onDismiss = { showAllMediaDialog = false }
        )
    }

    deleteMediaConfirmTarget?.let { targetItem ->
        AlertDialog(
            onDismissRequest = { deleteMediaConfirmTarget = null },
            containerColor = ProfileCard,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Delete media?", color = ProfileTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text("Remove this item from your profile media?", color = ProfileTextMuted, fontSize = 13.sp) },
            dismissButton = {
                TextButton(onClick = {
                    DriveHaptics.tap(view)
                    deleteMediaConfirmTarget = null
                }) { Text(AppI18n.tr("cancel"), color = ProfileTextMuted) }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ProfileDanger, contentColor = Color.White),
                    onClick = {
                        DriveHaptics.select(view)
                        targetItem.localPath?.let { runCatching { File(it).delete() } }
                        val updated = profile.copy(mediaItems = profile.mediaItems.filterNot { it.id == targetItem.id })
                        profile = updated
                        onProfileUpdated(updated)
                        deleteMediaConfirmTarget = null
                        scope.launch { DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated) }
                    }
                ) { Text("Delete") }
            }
        )
    }

    captionTarget?.let { item ->
        var cap by remember { mutableStateOf(item.caption) }
        AlertDialog(
            onDismissRequest = { captionTarget = null },
            containerColor = ProfileCard,
            title = { Text("Media Caption", color = ProfileTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = cap,
                    onValueChange = { if (it.length <= DriveUserProfile.MAX_MEDIA_CAPTION_LENGTH) cap = it },
                    label = { Text("${cap.length}/${DriveUserProfile.MAX_MEDIA_CAPTION_LENGTH}", color = ProfileTextMuted, fontSize = 11.sp) },
                    maxLines = 3,
                    colors = profileDarkTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { captionTarget = null }) { Text(AppI18n.tr("cancel"), color = ProfileTextMuted) }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ProfileAccentWhite, contentColor = ProfileBg),
                    onClick = {
                        val updated = profile.copy(
                            mediaItems = profile.mediaItems.map {
                                if (it.id == item.id) it.copy(caption = cap.trim()) else it
                            }
                        )
                        profile = updated
                        onProfileUpdated(updated)
                        captionTarget = null
                        scope.launch { DriveProfileStorage.syncPush(context, telegramClient, sharedChatId, updated) }
                    }
                ) { Text(AppI18n.tr("save")) }
            }
        )
    }

    previewMedia?.let { item ->
        ProfileMediaPreviewDialog(item = item, onDismiss = { previewMedia = null })
    }
}

@Composable
fun DriveUserProfileCardDialog(
    userId: Long,
    fallbackName: String,
    fallbackUsername: String?,
    fallbackPhotoPath: String?,
    sharedChatId: Long?,
    telegramClient: TelegramClient?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var profile by remember(userId) {
        mutableStateOf(
            DriveProfileStorage.loadLocal(context, userId).let { p ->
                if (p.avatarPath == null && fallbackPhotoPath != null) p.copy(avatarPath = fallbackPhotoPath) else p
            }
        )
    }
    var showAllMedia by remember { mutableStateOf(false) }
    var previewMedia by remember { mutableStateOf<DriveProfileMediaItem?>(null) }

    LaunchedEffect(userId, sharedChatId) {
        val remote = DriveProfileStorage.syncPull(context, telegramClient, sharedChatId, userId)
        profile = remote.copy(
            username = remote.username ?: fallbackUsername,
            avatarPath = remote.avatarPath ?: fallbackPhotoPath
        )
    }

    val displayName = profile.effectiveDisplayName(fallbackName)
    val mainThree = remember(profile.mediaItems) { profile.mainThreeMedia() }
    val allVisible = remember(profile.mediaItems) { profile.visibleMedia() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(24.dp))
                .background(ProfileCard)
                .border(1.dp, ProfileBorder, RoundedCornerShape(24.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ProfileTextMuted)
                }
            }
            ProfileAvatarView(
                userId = userId,
                name = displayName,
                photoPath = profile.avatarPath,
                customColorHex = profile.avatarColorHex,
                size = 76.dp,
                borderWidth = 2.dp,
                borderColor = Color(0xFF3E3E4A)
            )
            Spacer(Modifier.height(10.dp))
            Text(displayName, color = ProfileTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (!profile.username.isNullOrBlank()) {
                Text("@${profile.username}", color = ProfileTextMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = profile.bio.ifBlank { AppI18n.tr("no_bio") },
                color = if (profile.bio.isBlank()) ProfileTextMuted else ProfileTextPrimary.copy(alpha = 0.9f),
                fontSize = 13.sp,
                fontStyle = if (profile.bio.isBlank()) FontStyle.Italic else FontStyle.Normal
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Media (${allVisible.size})", color = ProfileTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (allVisible.isNotEmpty()) {
                    IconButton(onClick = { showAllMedia = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.ArrowForward, contentDescription = "See all media", tint = ProfileTextPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            if (mainThree.isEmpty()) {
                Text("No media yet", color = ProfileTextMuted, fontSize = 12.sp, fontStyle = FontStyle.Italic)
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    mainThree.forEach { item ->
                        ProfileMediaThumbCard(
                            item = item,
                            modifier = Modifier.weight(1f),
                            canManage = false,
                            onClick = { previewMedia = item }
                        )
                    }
                    repeat((3 - mainThree.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ProfileSurface, contentColor = ProfileTextPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Close") }
        }
    }

    if (showAllMedia) {
        ProfileAllMediaDialog(
            title = "$displayName's Media",
            items = allVisible,
            canManage = false,
            onPreview = { previewMedia = it },
            onTogglePin = {},
            onEditCaption = {},
            onDelete = {},
            onDismiss = { showAllMedia = false }
        )
    }

    previewMedia?.let {
        ProfileMediaPreviewDialog(
            item = it,
            telegramClient = telegramClient,
            sharedChatId = sharedChatId,
            ownerUserId = userId,
            onDismiss = { previewMedia = null }
        )
    }
}

@Composable
private fun ProfileMediaThumbCard(
    item: DriveProfileMediaItem,
    modifier: Modifier = Modifier,
    canManage: Boolean = true,
    onClick: () -> Unit
) {
    val thumbFile = if (!item.localPath.isNullOrBlank()) File(item.localPath) else null
    val thumbStamp = if (thumbFile != null && thumbFile.exists()) "${thumbFile.lastModified()}_${thumbFile.length()}" else ""
    val bmp = remember(item.localPath, thumbStamp) {
        if (!item.isVideo && thumbFile != null && thumbFile.exists()) {
            runCatching { BitmapFactory.decodeFile(item.localPath) }.getOrNull()
        } else null
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(ProfileSurface)
            .border(1.dp, ProfileBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                when {
                    item.isVideo -> Icons.Rounded.PlayArrow
                    canManage -> Icons.Rounded.Add
                    else -> Icons.Rounded.Refresh
                },
                contentDescription = null,
                tint = if (canManage || item.isVideo) ProfileTextPrimary else ProfileTextMuted,
                modifier = Modifier.size(26.dp)
            )
        }
        if (item.isPinned) {
            Icon(
                Icons.Rounded.PushPin,
                contentDescription = "Pinned",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(14.dp)
            )
        }
    }
}

@Composable
private fun ProfileAllMediaDialog(
    title: String,
    items: List<DriveProfileMediaItem>,
    canManage: Boolean,
    onPreview: (DriveProfileMediaItem) -> Unit,
    onTogglePin: (DriveProfileMediaItem) -> Unit,
    onEditCaption: (DriveProfileMediaItem) -> Unit,
    onDelete: (DriveProfileMediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(modifier = Modifier.fillMaxSize().background(ProfileBg)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ProfileCard)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = ProfileTextPrimary)
                }
                Text(title, color = ProfileTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No media yet", color = ProfileTextMuted, fontSize = 13.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items, key = { it.id }) { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ProfileMediaThumbCard(item = item, canManage = canManage, onClick = { onPreview(item) })
                            if (canManage) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    IconButton(onClick = { onTogglePin(item) }, modifier = Modifier.size(26.dp)) {
                                        Icon(
                                            Icons.Rounded.PushPin,
                                            contentDescription = "Pin",
                                            tint = if (item.isPinned) ProfileAccentWhite else ProfileTextMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    IconButton(onClick = { onEditCaption(item) }, modifier = Modifier.size(26.dp)) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Caption", tint = ProfileTextMuted, modifier = Modifier.size(15.dp))
                                    }
                                    IconButton(onClick = { onDelete(item) }, modifier = Modifier.size(26.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = ProfileDanger, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileMediaPreviewDialog(
    item: DriveProfileMediaItem,
    telegramClient: TelegramClient? = null,
    sharedChatId: Long? = null,
    ownerUserId: Long = 0L,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var resolvedPath by remember(item.id, item.localPath) {
        mutableStateOf(item.localPath?.takeIf { File(it).isFile })
    }
    var isDownloading by remember(item.id) { mutableStateOf(false) }
    var downloadError by remember(item.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(item.id, telegramClient, sharedChatId, ownerUserId) {
        if (resolvedPath != null && File(resolvedPath!!).isFile) return@LaunchedEffect
        if (telegramClient == null) return@LaunchedEffect
        isDownloading = true
        downloadError = null
        withContext(Dispatchers.IO) {
            runCatching {
                val mediaDir = File(context.filesDir, "profile_media").apply { mkdirs() }
                val ext = item.name.substringAfterLast('.', if (item.isVideo) "mp4" else "jpg")
                    .filter { it.isLetterOrDigit() }.lowercase().take(8)
                    .ifBlank { if (item.isVideo) "mp4" else "jpg" }
                val targetFile = File(mediaDir, "pm_${ownerUserId}_${item.id}.$ext")
                if (targetFile.isFile) {
                    resolvedPath = targetFile.absolutePath
                    return@runCatching
                }
                val candidateIds = mutableListOf<String>()
                if (sharedChatId != null && sharedChatId != 0L) {
                    val p1 = runCatching { telegramClient.fetchDocuments(sharedChatId, 0L, 100) }.getOrNull()
                    val p2 = if (p1 != null && p1.nextFromMessageId != 0L) {
                        runCatching { telegramClient.fetchDocuments(sharedChatId, p1.nextFromMessageId, 100) }.getOrNull()
                    } else null
                    val docs = (p1?.documents.orEmpty()) + (p2?.documents.orEmpty())
                    val mediaTag = "#profile_media:${ownerUserId}:${item.id}"
                    val found = docs.firstOrNull {
                        it.caption.trim().startsWith(mediaTag) ||
                            it.fileName.startsWith("profile_media_${ownerUserId}_${item.id}")
                    }
                    if (!found?.remoteFileId.isNullOrBlank()) candidateIds.add(found!!.remoteFileId)
                }
                if (!item.cloudFileId.isNullOrBlank()) candidateIds.add(item.cloudFileId!!)
                for (cid in candidateIds.distinct()) {
                    var dlPath: String? = null
                    runCatching {
                        telegramClient.downloadDocument(cid).collect { ev ->
                            if (ev is TelegramDownloadEvent.Completed) dlPath = ev.localPath
                        }
                    }
                    if (!dlPath.isNullOrBlank()) {
                        runCatching { File(dlPath!!).copyTo(targetFile, overwrite = true) }
                        if (targetFile.isFile) {
                            resolvedPath = targetFile.absolutePath
                            break
                        }
                    }
                }
                if (resolvedPath == null) downloadError = "Media unavailable or not yet synced"
            }.onFailure { err ->
                downloadError = err.message ?: "Download failed"
            }
        }
        isDownloading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            val activePath = resolvedPath
            if (isDownloading) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                    Text("Loading media...", color = Color.White, fontSize = 13.sp)
                }
            } else if (item.isVideo && !activePath.isNullOrBlank() && File(activePath).isFile) {
                var videoError by remember(activePath) { mutableStateOf(false) }
                if (videoError) {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Unable to play this video",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val mc = android.widget.MediaController(ctx)
                                mc.setAnchorView(this)
                                setMediaController(mc)
                                val videoFile = File(activePath)
                                val videoUri = runCatching {
                                    FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", videoFile)
                                }.getOrElse { Uri.fromFile(videoFile) }
                                setVideoURI(videoUri)
                                setOnPreparedListener { mp -> mp.isLooping = true; start() }
                                setOnErrorListener { _, _, _ ->
                                    videoError = true
                                    true
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().align(Alignment.Center)
                    )
                }
            } else if (!activePath.isNullOrBlank() && File(activePath).isFile) {
                val bmp = remember(activePath) { runCatching { BitmapFactory.decodeFile(activePath) }.getOrNull() }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("Preview unavailable", color = Color.White, modifier = Modifier.align(Alignment.Center))
                }
            } else {
                Text(downloadError ?: "Preview unavailable", color = Color.White, modifier = Modifier.align(Alignment.Center))
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
            }
            if (item.caption.isNotBlank()) {
                Surface(
                    color = Color(0xAA09090B),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(20.dp)
                ) {
                    Text(
                        text = item.caption,
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

private fun queryMediaFileName(context: Context, uri: Uri): String {
    var result = "media_${System.currentTimeMillis()}"
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) result = c.getString(idx) ?: result
            }
        }
    }
    return result
}
