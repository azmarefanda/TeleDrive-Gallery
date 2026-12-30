package com.drdisagree.teledrive.presentation.drive

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.widget.Toast
import com.drdisagree.teledrive.presentation.AppI18n
import com.drdisagree.teledrive.presentation.AppThemeState
import com.google.firebase.messaging.FirebaseMessaging
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.compose.runtime.derivedStateOf
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drdisagree.teledrive.core.telegram.SharedMemberInfo
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import com.drdisagree.teledrive.core.telegram.RemoteDocumentPage
import com.drdisagree.teledrive.core.telegram.TelegramTextMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

private val ChatBg get() = if (AppThemeState.isLight) Color(0xFFF5F5F7) else Color(0xFF0B0B0E)
private val ChatHeader get() = if (AppThemeState.isLight) Color(0xFFFFFFFF) else Color(0xFF121216)
private val ChatSurface get() = if (AppThemeState.isLight) Color(0xFFFFFFFF) else Color(0xFF18181E)
private val ChatBorder get() = if (AppThemeState.isLight) Color(0xFFE2E2E8) else Color(0xFF272730)
private val ChatTextPrimary get() = if (AppThemeState.isLight) Color(0xFF111114) else Color(0xFFF5F5F7)
private val ChatTextMuted get() = if (AppThemeState.isLight) Color(0xFF6E6E73) else Color(0xFF8E8E98)
private val ChatAccentWhite get() = if (AppThemeState.isLight) Color(0xFF111114) else Color(0xFFFFFFFF)
private val ChatDanger = Color(0xFFFF453A)

@Composable
private fun chatDarkTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ChatTextPrimary,
    unfocusedTextColor = ChatTextPrimary,
    cursorColor = ChatAccentWhite,
    focusedBorderColor = ChatAccentWhite,
    unfocusedBorderColor = ChatBorder,
    focusedLabelColor = ChatTextPrimary,
    unfocusedLabelColor = ChatTextMuted,
    focusedPlaceholderColor = ChatTextMuted,
    unfocusedPlaceholderColor = ChatTextMuted,
    focusedContainerColor = ChatSurface,
    unfocusedContainerColor = ChatSurface
)

private val QuickReactionEmojis = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")

object DriveChatStorage {
    private fun prefs(context: Context) =
        context.getSharedPreferences("teledrive_chat_prefs", Context.MODE_PRIVATE)

    fun roomKey(target: DriveEntry): String =
        if (target.isFolder) "f_${target.id}" else "x_${target.id}"

    fun tagFor(target: DriveEntry): String =
        if (target.isFolder) "#chat:${target.id}" else "#fchat:${target.id}"

    fun fileNameFor(target: DriveEntry): String =
        "td_chat_${roomKey(target)}.json"

    private fun localFile(context: Context, key: String): File {
        val dir = File(context.filesDir, "drive_chats").apply { mkdirs() }
        return File(dir, "chat_$key.json")
    }

    fun loadLocal(context: Context, key: String): List<DriveChatMessage> {
        val file = localFile(context, key)
        if (!file.exists()) return emptyList()
        return runCatching { decodeMessages(file.readText()) }.getOrDefault(emptyList())
    }

    fun saveLocal(context: Context, key: String, messages: List<DriveChatMessage>) {
        runCatching { localFile(context, key).writeText(encodeMessages(messages)) }
    }

    fun getLastReadTimestamp(context: Context, key: String): Long =
        prefs(context).getLong("last_read_$key", 0L)

    fun markRead(context: Context, key: String, ts: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("last_read_$key", ts).apply()
    }

    private val activeTyping = mutableMapOf<String, MutableMap<Long, Pair<String, Long>>>()

    fun setLocalTyping(roomKey: String, userId: Long, userName: String) {
        val map = activeTyping.getOrPut(roomKey) { mutableMapOf() }
        map[userId] = userName to System.currentTimeMillis()
    }

    fun clearLocalTyping(roomKey: String, userId: Long) {
        activeTyping[roomKey]?.remove(userId)
    }

    fun getTypingUsers(roomKey: String, excludeUserId: Long): List<String> {
        val now = System.currentTimeMillis()
        val map = activeTyping[roomKey] ?: return emptyList()
        val expired = map.filter { now - it.value.second > 5000L }.keys.toList()
        expired.forEach { map.remove(it) }
        return map.filterKeys { it != excludeUserId }.values.map { it.first }
    }

    suspend fun syncTypingPull(
        telegramClient: TelegramClient?,
        chatId: Long?,
        target: DriveEntry,
        excludeUserId: Long
    ): List<String> {
        val key = roomKey(target)
        val local = getTypingUsers(key, excludeUserId)
        if (telegramClient == null || chatId == null || chatId == 0L) return local
        return withContext(Dispatchers.IO) {
            runCatching {
                val tag = tagFor(target)
                val targetName = fileNameFor(target)
                val page = telegramClient.fetchDocuments(chatId, 0L, 40)
                val doc = page.documents.firstOrNull {
                    it.caption.trim().startsWith(tag) || it.fileName == targetName
                } ?: return@withContext local
                val caption = doc.caption
                val markerIdx = caption.indexOf("|typing:")
                if (markerIdx < 0) return@withContext local
                val raw = caption.substring(markerIdx + 8).trim()
                val now = System.currentTimeMillis()
                val parts = raw.split(";")
                for (p in parts) {
                    val seg = p.split(",")
                    if (seg.size == 3) {
                        val uid = seg[0].toLongOrNull() ?: continue
                        val ts = seg[2].toLongOrNull() ?: continue
                        val name = seg[1]
                        if (now - ts <= 6000L && uid != excludeUserId) {
                            setLocalTyping(key, uid, name)
                        }
                    }
                }
                getTypingUsers(key, excludeUserId)
            }.getOrDefault(local)
        }
    }

    suspend fun broadcastTyping(
        telegramClient: TelegramClient?,
        chatId: Long?,
        target: DriveEntry,
        userId: Long,
        userName: String
    ) {
        val key = roomKey(target)
        setLocalTyping(key, userId, userName)
        if (telegramClient == null || chatId == null || chatId == 0L) return
        withContext(Dispatchers.IO) {
            runCatching {
                val tag = tagFor(target)
                val targetName = fileNameFor(target)
                val page = telegramClient.fetchDocuments(chatId, 0L, 40)
                val doc = page.documents.firstOrNull {
                    it.caption.trim().startsWith(tag) || it.fileName == targetName
                } ?: return@withContext
                val safeName = userName.replace(",", " ").replace(";", " ").take(24)
                val newCaption = "$tag|typing:$userId,$safeName,${System.currentTimeMillis()}"
                telegramClient.editCaption(chatId, doc.messageId, newCaption)
            }
        }
    }

    fun unreadCount(context: Context, target: DriveEntry, currentUserId: Long): Int {
        val key = roomKey(target)
        val lastRead = getLastReadTimestamp(context, key)
        return loadLocal(context, key).count { it.timestamp > lastRead && it.senderId != currentUserId }
    }

    fun encodeMessages(list: List<DriveChatMessage>): String {
        val arr = JSONArray()
        for (m in list) {
            val obj = JSONObject()
            obj.put("id", m.id)
            obj.put("roomId", m.roomId)
            obj.put("senderId", m.senderId)
            obj.put("senderName", m.senderName)
            obj.put("text", m.text)
            obj.put("timestamp", m.timestamp)
            obj.put("edited", m.edited)
            if (m.replyToId != null) obj.put("replyToId", m.replyToId)
            if (m.replyToSender != null) obj.put("replyToSender", m.replyToSender)
            if (m.replyToText != null) obj.put("replyToText", m.replyToText)
            obj.put("pinned", m.pinned)
            val reactObj = JSONObject()
            for ((emoji, users) in m.reactions) {
                val uArr = JSONArray()
                users.forEach { uArr.put(it) }
                reactObj.put(emoji, uArr)
            }
            obj.put("reactions", reactObj)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeMessages(raw: String): List<DriveChatMessage> {
        val arr = JSONArray(raw)
        val out = ArrayList<DriveChatMessage>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val reactMap = mutableMapOf<String, List<Long>>()
            val reactObj = obj.optJSONObject("reactions")
            if (reactObj != null) {
                val keys = reactObj.keys()
                while (keys.hasNext()) {
                    val emoji = keys.next()
                    val uArr = reactObj.optJSONArray(emoji) ?: continue
                    val ids = mutableListOf<Long>()
                    for (j in 0 until uArr.length()) ids.add(uArr.optLong(j))
                    if (ids.isNotEmpty()) reactMap[emoji] = ids
                }
            }
            out.add(
                DriveChatMessage(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    roomId = obj.optString("roomId", ""),
                    senderId = obj.optLong("senderId", 0L),
                    senderName = obj.optString("senderName", "Member"),
                    text = obj.optString("text", ""),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    edited = obj.optBoolean("edited", false),
                    replyToId = obj.optString("replyToId").takeIf { it.isNotBlank() },
                    replyToSender = obj.optString("replyToSender").takeIf { it.isNotBlank() },
                    replyToText = obj.optString("replyToText").takeIf { it.isNotBlank() },
                    pinned = obj.optBoolean("pinned", false),
                    reactions = reactMap
                )
            )
        }
        return out.sortedBy { it.timestamp }
    }

    fun roomTag(target: DriveEntry): String = "#tdc_${roomKey(target).take(16)}"

    fun mergeWithPending(
        pulled: List<DriveChatMessage>,
        current: List<DriveChatMessage>
    ): List<DriveChatMessage> {
        val pulledIds = pulled.map { it.id }.toSet()
        val keepLocal = current.filter { m ->
            (m.isPending || m.sendError != null) && m.id !in pulledIds
        }
        return if (keepLocal.isEmpty()) pulled else (pulled + keepLocal).sortedBy { it.timestamp }
    }

    /**
     * Merges a freshly pulled NEWEST page into what is already on screen. The pulled window replaces
     * the same window of [current] (so edits/deletions inside it show up), while everything older than
     * that window that was loaded earlier (older pages, local cache) is kept instead of being wiped.
     */
    fun mergeFirstPage(
        pulled: List<DriveChatMessage>,
        current: List<DriveChatMessage>
    ): List<DriveChatMessage> {
        if (pulled.isEmpty()) return current
        val windowStart = pulled.minOf { it.timestamp }
        val pulledIds = pulled.map { it.id }.toSet()
        val olderKept = current.filter { m ->
            m.id.startsWith("tg_") &&
                !m.isPending &&
                m.sendError == null &&
                m.id !in pulledIds &&
                m.timestamp < windowStart
        }
        val base = mergeWithPending(pulled, current)
        if (olderKept.isEmpty()) return base
        return (olderKept + base).distinctBy { it.id }.sortedBy { it.timestamp }
    }

    /**
     * Adds the messages an older-page request found to the list as it is NOW. [olderResult] was built
     * from a snapshot taken before the request started, so it must never replace [current].
     */
    fun mergeOlder(
        olderResult: List<DriveChatMessage>,
        current: List<DriveChatMessage>
    ): List<DriveChatMessage> {
        val currentIds = current.map { it.id }.toSet()
        val additions = olderResult.filter { it.id !in currentIds }
        if (additions.isEmpty()) return current
        return (current + additions).sortedBy { it.timestamp }
    }

    private const val OLDER_PAGE_TIMEOUT_MS = 12_000L
    private const val OLDER_PAGE_MAX_ATTEMPTS = 8

    data class CloudPageResult(
        val messages: List<DriveChatMessage>,
        val oldestMessageId: Long,
        val hasMore: Boolean
    )

    private fun cleanMetaValue(raw: String): String =
        raw.replace("\n", " ").replace("\r", " ").trim()

    fun formatForTelegram(
        target: DriveEntry,
        msg: DriveChatMessage,
        role: String = "MEMBER"
    ): String {
        val tag = roomTag(target)
        val replyLine = if (msg.replyToId != null) msg.replyToId else "none"
        val replyPreview = if (!msg.replyToSender.isNullOrBlank() && !msg.replyToText.isNullOrBlank()) {
            "${cleanMetaValue(msg.replyToSender)} — \"${cleanMetaValue(msg.replyToText).take(60)}\""
        } else "none"
        return buildString {
            appendLine("Ver: 2")
            appendLine("Type: CHAT")
            appendLine("Room: ${roomKey(target)}")
            appendLine("Folder: ${cleanMetaValue(target.name)}")
            appendLine("UserID: ${msg.senderId}")
            appendLine("Nick: ${cleanMetaValue(msg.senderName).ifBlank { "Member" }}")
            appendLine("Role: ${cleanMetaValue(role).uppercase()}")
            appendLine("MsgID: ${cleanMetaValue(msg.id)}")
            appendLine("Reply: $replyLine")
            appendLine("ReplyTo: $replyPreview")
            appendLine("Time: ${msg.timestamp}")
            appendLine("Edited: ${msg.edited}")
            appendLine("Msg: ${msg.text}")
            append(tag)
        }
    }

    fun formatVoiceNoteCaption(
        target: DriveEntry,
        msg: DriveChatMessage,
        role: String = "MEMBER"
    ): String {
        val tag = roomTag(target)
        val replyLine = if (msg.replyToId != null) msg.replyToId else "none"
        val replyPreview = if (!msg.replyToSender.isNullOrBlank() && !msg.replyToText.isNullOrBlank()) {
            "${cleanMetaValue(msg.replyToSender)} — \"${cleanMetaValue(msg.replyToText).take(60)}\""
        } else "none"
        return buildString {
            appendLine("Ver: 2")
            appendLine("Type: VN")
            appendLine("Room: ${roomKey(target)}")
            appendLine("Folder: ${cleanMetaValue(target.name)}")
            appendLine("UserID: ${msg.senderId}")
            appendLine("Nick: ${cleanMetaValue(msg.senderName).ifBlank { "Member" }}")
            appendLine("Role: ${cleanMetaValue(role).uppercase()}")
            appendLine("MsgID: ${cleanMetaValue(msg.id)}")
            appendLine("Duration: ${msg.audioDurationSec.coerceAtLeast(1)}")
            appendLine("Reply: $replyLine")
            appendLine("ReplyTo: $replyPreview")
            appendLine("Time: ${msg.timestamp}")
            append(tag)
        }
    }

    fun formatHideEvent(target: DriveEntry, targetTgId: Long, actorId: Long, actorRole: String): String =
        buildString {
            appendLine("Ver: 2")
            appendLine("Type: HIDE")
            appendLine("Room: ${roomKey(target)}")
            appendLine("TargetTgID: $targetTgId")
            appendLine("UserID: $actorId")
            appendLine("Role: ${cleanMetaValue(actorRole).uppercase()}")
            appendLine("Time: ${System.currentTimeMillis()}")
            append(roomTag(target))
        }

    fun formatReactionEvent(target: DriveEntry, targetTgId: Long, actorId: Long, emoji: String?): String =
        buildString {
            appendLine("Ver: 2")
            appendLine("Type: REACT")
            appendLine("Room: ${roomKey(target)}")
            appendLine("TargetTgID: $targetTgId")
            appendLine("UserID: $actorId")
            appendLine("Emoji: ${emoji?.trim().takeUnless { it.isNullOrEmpty() } ?: "none"}")
            appendLine("Time: ${System.currentTimeMillis()}")
            append(roomTag(target))
        }

    fun formatPinEvent(target: DriveEntry, targetTgId: Long, actorId: Long, pinned: Boolean): String =
        buildString {
            appendLine("Ver: 2")
            appendLine("Type: PIN")
            appendLine("Room: ${roomKey(target)}")
            appendLine("TargetTgID: $targetTgId")
            appendLine("UserID: $actorId")
            appendLine("Pinned: $pinned")
            appendLine("Time: ${System.currentTimeMillis()}")
            append(roomTag(target))
        }

    private fun parseV2Fields(target: DriveEntry, raw: String): Map<String, String>? {
        val tag = roomTag(target)
        if (!raw.contains(tag)) return null
        val cleaned = raw.replace(tag, "").trimEnd()
        val lines = cleaned.lines()
        val fields = LinkedHashMap<String, String>()
        var inMsgBody = false
        val msgLines = mutableListOf<String>()
        for (line in lines) {
            if (inMsgBody) {
                msgLines.add(line)
            } else if (line.startsWith("Msg:")) {
                inMsgBody = true
                msgLines.add(line.removePrefix("Msg:").trimStart())
            } else {
                val sep = line.indexOf(':')
                if (sep > 0) {
                    val k = line.substring(0, sep).trim()
                    val v = line.substring(sep + 1).trim()
                    fields[k] = v
                }
            }
        }
        if (inMsgBody) fields["Msg"] = msgLines.joinToString("\n").trim()
        if (fields["Ver"] != "2") return null
        if (fields["Room"] != roomKey(target)) return null
        return fields
    }

    fun applyCloudBatch(
        target: DriveEntry,
        tgMessages: List<com.drdisagree.teledrive.core.telegram.TelegramTextMessage>,
        baseMessages: List<DriveChatMessage> = emptyList()
    ): List<DriveChatMessage> {
        val room = roomKey(target)
        val hiddenTgIds = mutableSetOf<Long>()
        val latestReactionByMsgUser = mutableMapOf<Pair<Long, Long>, Pair<Long, String>>()
        val latestPinByMsg = mutableMapOf<Long, Pair<Long, Boolean>>()
        val chatByTgId = LinkedHashMap<Long, DriveChatMessage>()
        val seenClientIds = mutableSetOf<String>()

        // Preserve any already-loaded messages first
        for (bm in baseMessages) {
            val tgId = bm.id.removePrefix("tg_").toLongOrNull()
            if (tgId != null) {
                chatByTgId[tgId] = bm
            }
        }

        // Chronological order so HIDE/REACT/PIN events apply deterministically
        val sortedTg = tgMessages.sortedBy { it.messageId }
        for (tgMsg in sortedTg) {
            val fields = parseV2Fields(target, tgMsg.text) ?: continue
            val type = fields["Type"]?.uppercase().orEmpty()
            val evTime = fields["Time"]?.toLongOrNull() ?: tgMsg.timestampMs
            when (type) {
                "HIDE" -> {
                    val tId = fields["TargetTgID"]?.toLongOrNull() ?: continue
                    hiddenTgIds.add(tId)
                }
                "REACT" -> {
                    val tId = fields["TargetTgID"]?.toLongOrNull() ?: continue
                    val uId = fields["UserID"]?.toLongOrNull() ?: tgMsg.senderId
                    val em = fields["Emoji"].orEmpty()
                    val key = tId to uId
                    val prev = latestReactionByMsgUser[key]
                    if (prev == null || evTime >= prev.first) {
                        latestReactionByMsgUser[key] = evTime to em
                    }
                }
                "PIN" -> {
                    val tId = fields["TargetTgID"]?.toLongOrNull() ?: continue
                    val pinned = fields["Pinned"]?.toBooleanStrictOrNull() ?: false
                    val prev = latestPinByMsg[tId]
                    if (prev == null || evTime >= prev.first) {
                        latestPinByMsg[tId] = evTime to pinned
                    }
                }
                "CHAT" -> {
                    val clientMsgId = fields["MsgID"].orEmpty()
                    if (clientMsgId.isNotBlank() && !seenClientIds.add(clientMsgId)) continue
                    val body = fields["Msg"].orEmpty()
                    if (body.isBlank()) continue
                    val senderId = fields["UserID"]?.toLongOrNull() ?: tgMsg.senderId
                    val nick = fields["Nick"]?.takeIf { it.isNotBlank() } ?: "Member"
                    val replyIdRaw = fields["Reply"]?.takeIf { it.isNotBlank() && it != "none" }
                    val replyToRaw = fields["ReplyTo"]?.takeIf { it.isNotBlank() && it != "none" }
                    var rSender: String? = null
                    var rText: String? = null
                    if (replyToRaw != null) {
                        val dashIdx = replyToRaw.indexOf(" — ")
                        if (dashIdx > 0) {
                            rSender = replyToRaw.substring(0, dashIdx).trim()
                            rText = replyToRaw.substring(dashIdx + 3).trim().trim('"')
                        } else {
                            rText = replyToRaw
                        }
                    }
                    val edited = tgMsg.isEdited || (fields["Edited"]?.toBooleanStrictOrNull() == true)
                    chatByTgId[tgMsg.messageId] = DriveChatMessage(
                        id = "tg_${tgMsg.messageId}",
                        roomId = room,
                        senderId = senderId,
                        senderName = nick,
                        text = body,
                        timestamp = evTime,
                        edited = edited,
                        replyToId = replyIdRaw,
                        replyToSender = rSender,
                        replyToText = rText
                    )
                }
            }
        }

        // Remove hidden messages & apply latest reactions (max 1 per user per msg) + pin state
        val out = mutableListOf<DriveChatMessage>()
        for ((tgId, msg) in chatByTgId) {
            if (tgId in hiddenTgIds) continue
            val userEmojis = mutableMapOf<Long, String>()
            // Start with existing reactions in baseMessage
            for ((em, users) in msg.reactions) {
                for (u in users) userEmojis[u] = em
            }
            // Apply latest cloud reaction events
            latestReactionByMsgUser.forEach { (k, v) ->
                if (k.first == tgId) {
                    val em = v.second
                    if (em == "none" || em.isBlank()) userEmojis.remove(k.second)
                    else userEmojis[k.second] = em
                }
            }
            val reactMap = linkedMapOf<String, List<Long>>()
            userEmojis.forEach { (uid, em) ->
                reactMap[em] = reactMap[em].orEmpty() + uid
            }
            val pinState = latestPinByMsg[tgId]?.second ?: msg.pinned
            out.add(msg.copy(reactions = reactMap, pinned = pinState))
        }
        return out.sortedBy { it.timestamp }
    }

    suspend fun syncPullPage(
        telegramClient: TelegramClient?,
        chatId: Long?,
        target: DriveEntry,
        fromMessageId: Long = 0L,
        batchSize: Int = 50,
        existing: List<DriveChatMessage> = emptyList()
    ): CloudPageResult {
        if (telegramClient == null || chatId == null || chatId == 0L) {
            return CloudPageResult(existing, 0L, false)
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val deadline = System.currentTimeMillis() + OLDER_PAGE_TIMEOUT_MS
                // Walk Telegram history with ONE cursor (oldest RAW message scanned), independent of
                // how many messages belong to this folder, until this folder yields something new or
                // Telegram reports nothing older.
                val rawBatch = ArrayList<TelegramTextMessage>()
                val docList = ArrayList<com.drdisagree.teledrive.core.telegram.RemoteDocument>()
                var oldestId = 0L
                var exhausted = false
                var failed = false
                var foundNew = false
                var cursor = fromMessageId
                var scanned = 0
                val folderTag = roomTag(target)
                repeat(OLDER_PAGE_MAX_ATTEMPTS) { attempt ->
                    if (foundNew || exhausted || failed) return@repeat
                    val remaining = deadline - System.currentTimeMillis()
                    if (attempt > 0 && remaining <= 0L) return@repeat
                    val callTimeout = remaining.coerceIn(1_500L, OLDER_PAGE_TIMEOUT_MS)
                    val page = withTimeoutOrNull(callTimeout) {
                        runCatching { telegramClient.fetchChatHistoryPage(chatId, cursor, batchSize) }.getOrNull()
                    }
                    if (page == null) {
                        // Timeout / transient error: NOT the end of history.
                        failed = true
                        return@repeat
                    }
                    val freshTexts = if (cursor > 0L) page.texts.filter { it.messageId < cursor } else page.texts
                    val freshDocs = if (cursor > 0L) page.documents.filter { it.messageId < cursor } else page.documents
                    rawBatch.addAll(freshTexts)
                    docList.addAll(freshDocs)
                    scanned += freshTexts.size + freshDocs.size
                    val next = page.nextFromMessageId
                    if (next <= 0L || (cursor > 0L && next >= cursor)) {
                        exhausted = true
                    } else {
                        oldestId = next
                        cursor = next
                    }
                    foundNew = freshTexts.any { it.text.contains(folderTag) } ||
                        freshDocs.any { d ->
                            val fields = parseV2Fields(target, d.caption)
                            fields != null && fields["Type"]?.uppercase() == "VN"
                        }
                }
                val hasMore = !exhausted
                if (scanned == 0) {
                    return@withContext CloudPageResult(
                        existing,
                        if (oldestId > 0L) oldestId else fromMessageId,
                        hasMore = if (failed) fromMessageId > 0L else false
                    )
                }

                val baseList = existing
                val room = roomKey(target)
                val baseById = LinkedHashMap<String, DriveChatMessage>()
                for (m in baseList) baseById[m.id] = m
                val seenVnClientIds = mutableSetOf<String>()

                // Include VN messages BEFORE applyCloudBatch so REACT/PIN/HIDE events apply to VN too
                docList.forEach { doc ->
                    val fields = parseV2Fields(target, doc.caption) ?: return@forEach
                    if (fields["Type"]?.uppercase() != "VN") return@forEach
                    val cId = fields["MsgID"].orEmpty()
                    if (cId.isNotBlank() && !seenVnClientIds.add(cId)) return@forEach
                    val tgKey = "tg_${doc.messageId}"
                    if (baseById.containsKey(tgKey)) return@forEach
                    val senderId = fields["UserID"]?.toLongOrNull() ?: 0L
                    val nick = fields["Nick"]?.takeIf { it.isNotBlank() } ?: "Member"
                    val dur = fields["Duration"]?.toIntOrNull() ?: 1
                    val evTime = fields["Time"]?.toLongOrNull() ?: System.currentTimeMillis()
                    val replyIdRaw = fields["Reply"]?.takeIf { it.isNotBlank() && it != "none" }
                    val replyToRaw = fields["ReplyTo"]?.takeIf { it.isNotBlank() && it != "none" }
                    var rSender: String? = null
                    var rText: String? = null
                    if (replyToRaw != null) {
                        val dashIdx = replyToRaw.indexOf(" — ")
                        if (dashIdx > 0) {
                            rSender = replyToRaw.substring(0, dashIdx).trim()
                            rText = replyToRaw.substring(dashIdx + 3).trim().trim('"')
                        } else {
                            rText = replyToRaw
                        }
                    }
                    baseById[tgKey] = DriveChatMessage(
                        id = tgKey,
                        roomId = room,
                        senderId = senderId,
                        senderName = nick,
                        text = "",
                        timestamp = evTime,
                        replyToId = replyIdRaw,
                        replyToSender = rSender,
                        replyToText = rText,
                        audioRemoteFileId = doc.remoteFileId,
                        audioDurationSec = dur
                    )
                }

                val mergedAll = applyCloudBatch(target, rawBatch, baseById.values.toList())
                CloudPageResult(mergedAll.sortedBy { it.timestamp }, oldestId, hasMore)
            }.getOrDefault(CloudPageResult(existing, 0L, false))
        }
    }

    suspend fun syncPull(
        context: Context,
        telegramClient: TelegramClient?,
        chatId: Long?,
        target: DriveEntry,
        persist: Boolean = true
    ): List<DriveChatMessage> {
        val result = syncPullPage(telegramClient, chatId, target, fromMessageId = 0L, batchSize = 50).messages
        if (persist && result.isNotEmpty()) {
            // Never overwrite the cache with only the newest page: that would wipe older history
            // that was loaded by scrolling up.
            val key = roomKey(target)
            saveLocal(context, key, mergeFirstPage(result, loadLocal(context, key)))
        }
        return result
    }

    suspend fun syncPush(
        context: Context,
        telegramClient: TelegramClient?,
        chatId: Long?,
        target: DriveEntry,
        messages: List<DriveChatMessage>
    ) {
        // 100% cloud/stream mode: no local message history storage
    }
}

private fun formatChatTime(ts: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }
    return sdf.format(Date(ts))
}

private fun formatChatDateKey(ts: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }
    return sdf.format(Date(ts))
}

private fun formatChatDateLabel(ts: Long): String {
    val sdf = SimpleDateFormat("MMMM d, yyyy", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }
    return sdf.format(Date(ts))
}

private fun formatDurationSec(sec: Int): String {
    val safe = sec.coerceAtLeast(0)
    val m = safe / 60
    val s = safe % 60
    return "$m:${s.toString().padStart(2, '0')}"
}

private data class EmojiEntry(val emoji: String, val keywords: String)

private val FullEmojiCatalog: List<EmojiEntry> = listOf(
    EmojiEntry("👍", "thumbs up ok setuju mantap bagus"),
    EmojiEntry("❤️", "heart love hati cinta merah"),
    EmojiEntry("😂", "laugh cry ketawa ngakak funny"),
    EmojiEntry("😮", "wow surprised kaget shock"),
    EmojiEntry("😢", "sad cry sedih nangis"),
    EmojiEntry("🔥", "fire api hot keren mantap"),
    EmojiEntry("😀", "smile happy senyum"),
    EmojiEntry("😃", "grin happy senyum lebar"),
    EmojiEntry("😄", "smile eyes senang"),
    EmojiEntry("😁", "grinning senyum gigi"),
    EmojiEntry("😆", "laughing ketawa"),
    EmojiEntry("😅", "sweat smile lega"),
    EmojiEntry("🤣", "rofl ngakak guling"),
    EmojiEntry("😊", "blush malu senang"),
    EmojiEntry("😇", "angel halo baik"),
    EmojiEntry("🙂", "slight smile senyum tipis"),
    EmojiEntry("🙃", "upside down terbalik"),
    EmojiEntry("😉", "wink kedip"),
    EmojiEntry("😍", "heart eyes cinta suka"),
    EmojiEntry("🥰", "love hearts sayang"),
    EmojiEntry("😘", "kiss cium"),
    EmojiEntry("😋", "yummy enak"),
    EmojiEntry("😛", "tongue lidah"),
    EmojiEntry("😜", "wink tongue bercanda"),
    EmojiEntry("🤪", "zany gila lucu"),
    EmojiEntry("🤨", "raised eyebrow curiga"),
    EmojiEntry("🧐", "monocle teliti"),
    EmojiEntry("🤓", "nerd pintar"),
    EmojiEntry("😎", "cool keren kacamata"),
    EmojiEntry("🤩", "star struck kagum"),
    EmojiEntry("🥳", "party pesta ultah"),
    EmojiEntry("😏", "smirk senyum miring"),
    EmojiEntry("😒", "unamused bosan"),
    EmojiEntry("😞", "disappointed kecewa"),
    EmojiEntry("😔", "pensive murung"),
    EmojiEntry("😟", "worried khawatir"),
    EmojiEntry("😕", "confused bingung"),
    EmojiEntry("🙁", "frown cemberut"),
    EmojiEntry("😣", "persevere tahan"),
    EmojiEntry("😖", "confounded pusing"),
    EmojiEntry("😫", "tired capek lelah"),
    EmojiEntry("😩", "weary lelah"),
    EmojiEntry("🥺", "pleading mohon imut"),
    EmojiEntry("😭", "loudly crying nangis"),
    EmojiEntry("😤", "triumph kesal"),
    EmojiEntry("😠", "angry marah"),
    EmojiEntry("😡", "rage sangat marah"),
    EmojiEntry("🤬", "swearing kesal"),
    EmojiEntry("🤯", "mind blown kaget"),
    EmojiEntry("😳", "flushed malu kaget"),
    EmojiEntry("🥵", "hot panas"),
    EmojiEntry("🥶", "cold dingin"),
    EmojiEntry("😱", "scream takut kaget"),
    EmojiEntry("😨", "fearful takut"),
    EmojiEntry("😰", "anxious cemas"),
    EmojiEntry("🤗", "hug peluk"),
    EmojiEntry("🤔", "thinking mikir"),
    EmojiEntry("🤭", "oops tutup mulut"),
    EmojiEntry("🤫", "shush diam"),
    EmojiEntry("🤥", "lying bohong"),
    EmojiEntry("😶", "no mouth diam"),
    EmojiEntry("😐", "neutral datar"),
    EmojiEntry("😑", "expressionless datar"),
    EmojiEntry("😬", "grimace canggung"),
    EmojiEntry("🙄", "eye roll malas"),
    EmojiEntry("😴", "sleep tidur ngantuk"),
    EmojiEntry("🤤", "drool ngiler"),
    EmojiEntry("🤢", "sick mual"),
    EmojiEntry("🤮", "vomit muntah"),
    EmojiEntry("🤧", "sneeze bersin"),
    EmojiEntry("😷", "mask sakit"),
    EmojiEntry("🤒", "thermometer demam"),
    EmojiEntry("🤕", "bandage sakit"),
    EmojiEntry("🤑", "money uang kaya"),
    EmojiEntry("🤠", "cowboy topi"),
    EmojiEntry("😈", "devil nakal"),
    EmojiEntry("💀", "skull tengkorak"),
    EmojiEntry("👻", "ghost hantu"),
    EmojiEntry("🤡", "clown badut"),
    EmojiEntry("💩", "poop"),
    EmojiEntry("👎", "thumbs down tidak setuju"),
    EmojiEntry("👌", "ok oke mantap"),
    EmojiEntry("✌️", "peace damai"),
    EmojiEntry("🤞", "crossed fingers semoga"),
    EmojiEntry("🤟", "love you"),
    EmojiEntry("🤘", "rock"),
    EmojiEntry("👏", "clap tepuk tangan"),
    EmojiEntry("🙌", "hooray angkat tangan"),
    EmojiEntry("🙏", "pray mohon terima kasih"),
    EmojiEntry("🤝", "handshake salaman"),
    EmojiEntry("💪", "muscle kuat semangat"),
    EmojiEntry("🫡", "salute siap"),
    EmojiEntry("💖", "sparkling heart cinta"),
    EmojiEntry("💗", "growing heart"),
    EmojiEntry("💔", "broken heart patah hati"),
    EmojiEntry("🧡", "orange heart"),
    EmojiEntry("💛", "yellow heart"),
    EmojiEntry("💚", "green heart"),
    EmojiEntry("💙", "blue heart"),
    EmojiEntry("💜", "purple heart"),
    EmojiEntry("🖤", "black heart hitam"),
    EmojiEntry("🤍", "white heart putih"),
    EmojiEntry("💯", "hundred 100 sempurna"),
    EmojiEntry("✨", "sparkles kilau"),
    EmojiEntry("⭐", "star bintang"),
    EmojiEntry("🌟", "glowing star"),
    EmojiEntry("🎉", "tada pesta selamat"),
    EmojiEntry("🎊", "confetti"),
    EmojiEntry("🎁", "gift kado hadiah"),
    EmojiEntry("🏆", "trophy piala juara"),
    EmojiEntry("🎵", "music musik lagu"),
    EmojiEntry("🎶", "notes musik"),
    EmojiEntry("☕", "coffee kopi"),
    EmojiEntry("🍕", "pizza makanan"),
    EmojiEntry("🍔", "burger makanan"),
    EmojiEntry("🍜", "noodle mie ramen"),
    EmojiEntry("🍰", "cake kue"),
    EmojiEntry("⚡", "lightning petir cepat"),
    EmojiEntry("💡", "idea lampu ide"),
    EmojiEntry("📌", "pin"),
    EmojiEntry("✅", "check done selesai benar"),
    EmojiEntry("❌", "cross salah batal"),
    EmojiEntry("⚠️", "warning hati hati"),
    EmojiEntry("🚀", "rocket roket gas"),
    EmojiEntry("👀", "eyes lihat mata"),
    EmojiEntry("💤", "zzz tidur")
)

@OptIn(ExperimentalFoundationApi::class)

private const val DRIVE_CHAT_NOTIF_CHANNEL_ID = "teledrive_chat_messages"

internal object ChatNotificationBridge {
    @Volatile
    var activeRoomKey: String? = null

    @Volatile
    var activeChatId: Long? = null
}

internal object DriveChatNotifPrefs {
    const val MODE_ALL = "ALL"
    const val MODE_MENTIONS = "MENTIONS"
    const val MODE_EVERYONE = "EVERYONE"
    const val MODE_NONE = "NONE"

    fun getMode(context: Context, roomKey: String): String {
        val sp = context.getSharedPreferences("drive_chat_notif", Context.MODE_PRIVATE)
        return sp.getString("mode_$roomKey", MODE_MENTIONS) ?: MODE_MENTIONS
    }

    fun setMode(context: Context, roomKey: String, mode: String) {
        val sp = context.getSharedPreferences("drive_chat_notif", Context.MODE_PRIVATE)
        sp.edit().putString("mode_$roomKey", mode).apply()
    }

    private val everyoneMentionRegex = Regex("""(?:^|[^\w.])@(everyone|all)(?=$|[^\w.])""")

    fun hasEveryoneMention(messageText: String): Boolean {
        return everyoneMentionRegex.containsMatchIn(messageText.lowercase())
    }

    fun hasPersonalMention(
        messageText: String,
        myUsername: String?,
        myDisplayName: String,
        extraAliases: Set<String> = emptySet()
    ): Boolean {
        val lower = messageText.lowercase()
        val candidates = buildSet {
            add(myUsername?.trim()?.removePrefix("@")?.lowercase().orEmpty())
            add(myDisplayName.trim().removePrefix("@").replace(" ", "").lowercase())
            extraAliases.forEach { raw ->
                val cleaned = raw.trim().removePrefix("@").replace(" ", "").lowercase()
                if (cleaned.isNotBlank()) add(cleaned)
            }
        }.filter { it.isNotBlank() && it != "me" && it != "member" }
        return candidates.any { alias ->
            Regex("""(?:^|[^\w.])@${Regex.escape(alias)}(?=$|[^\w.])""").containsMatchIn(lower)
        }
    }

    fun shouldNotify(
        mode: String,
        messageText: String,
        isReplyToMe: Boolean,
        myUsername: String?,
        myDisplayName: String,
        extraAliases: Set<String> = emptySet()
    ): Boolean {
        if (mode == MODE_NONE) return false
        if (mode == MODE_ALL) return true
        val hasEveryone = hasEveryoneMention(messageText)
        if (mode == MODE_EVERYONE) return hasEveryone
        // MODE_MENTIONS (includes replies as mentions + @everyone/@all + @username/@nickname)
        if (hasEveryone || isReplyToMe) return true
        return hasPersonalMention(messageText, myUsername, myDisplayName, extraAliases)
    }

    fun postNotification(
        context: Context,
        roomKey: String,
        roomName: String,
        senderName: String,
        messageText: String,
        isMention: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    DRIVE_CHAT_NOTIF_CHANNEL_ID,
                    "Chat Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifications for TeleDrive shared folder chats"
                }
                nm.createNotificationChannel(ch)
            }
            val safeBody = messageText.ifBlank { "Sent a message" }.take(180)
            val title = if (isMention) "Mention di #$roomName • $senderName" else "#$roomName • $senderName"
            val notif = NotificationCompat.Builder(context, DRIVE_CHAT_NOTIF_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(title)
                .setContentText(safeBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(safeBody))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .build()
            nm.notify((roomKey + senderName + System.currentTimeMillis()).hashCode(), notif)
        }
    }
}

@Composable
fun DriveChatDialog(
    target: DriveEntry,
    sharedChatId: Long?,
    telegramClient: TelegramClient?,
    currentUserId: Long,
    currentUserName: String,
    isAdminOrOwner: Boolean,
    onUpdateChatMode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputFocusRequester = remember { FocusRequester() }
    val roomKey = remember(target.id) { DriveChatStorage.roomKey(target) }
    // Pre-seed from local cache so the chat opens instantly at the very bottom without flashing the top
    var messages by remember(roomKey) { mutableStateOf(DriveChatStorage.loadLocal(context, roomKey)) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (messages.size - 1).coerceAtLeast(0))
    var oldestMessageId by remember(roomKey) { mutableStateOf(0L) }
    var hasMoreMessages by remember(roomKey) { mutableStateOf(false) }
    var isLoadingMore by remember(roomKey) { mutableStateOf(false) }
    var endOfHistoryReached by remember(roomKey) { mutableStateOf(false) }
    var lastAttemptedCursor by remember(roomKey) { mutableStateOf(-1L) }
    var membersMap by remember(sharedChatId) { mutableStateOf<Map<Long, SharedMemberInfo>>(emptyMap()) }
    var profilesMap by remember(sharedChatId) {
        mutableStateOf<Map<Long, DriveUserProfile>>(
            (messages.map { it.senderId } + currentUserId).filter { it != 0L }.distinct()
                .associateWith { DriveProfileStorage.loadLocal(context, it) }
        )
    }

    fun resolveSenderName(senderId: Long, storedName: String): String {
        val profNick = profilesMap[senderId]?.nickname?.trim().orEmpty()
        if (profNick.isNotBlank()) return profNick
        val tgUsername = membersMap[senderId]?.username?.trim()?.removePrefix("@").orEmpty()
        if (tgUsername.isNotBlank()) return tgUsername
        val tgDisplay = membersMap[senderId]?.displayName?.trim().orEmpty()
        if (tgDisplay.isNotBlank()) return tgDisplay
        val manifestNick = target.memberProfiles[senderId]?.trim().orEmpty()
        if (manifestNick.isNotBlank()) return manifestNick
        val cleanStored = storedName.trim()
        if (cleanStored.isNotBlank() && cleanStored != "Me") return cleanStored
        return "Member"
    }
    var inputText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<DriveChatMessage?>(null) }
    var editingTarget by remember { mutableStateOf<DriveChatMessage?>(null) }
    var actionTarget by remember { mutableStateOf<DriveChatMessage?>(null) }
    var showEmojiPickerForMessage by remember { mutableStateOf<DriveChatMessage?>(null) }
    var showEmojiPickerForInput by remember { mutableStateOf(false) }

    // Voice Note Recorder state: IDLE, RECORDING, PAUSED
    var vnState by remember(roomKey) { mutableStateOf("IDLE") }
    var vnElapsedSec by remember(roomKey) { mutableStateOf(0) }
    var vnDraftFile by remember(roomKey) { mutableStateOf<File?>(null) }
    var vnRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableStateOf(0f) }
    var isSendingVn by remember { mutableStateOf(false) }

    // Single shared MediaPlayer for preview & chat VN bubbles (prevents overlapping audio)
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var activePlayingVnId by remember { mutableStateOf<String?>(null) }
    var activeVnProgress by remember { mutableStateOf(0f) }
    var downloadingVnId by remember { mutableStateOf<String?>(null) }

    fun releaseActivePlayer() {
        runCatching { activePlayer?.stop() }
        runCatching { activePlayer?.release() }
        activePlayer = null
        activePlayingVnId = null
        isPreviewPlaying = false
        previewProgress = 0f
        activeVnProgress = 0f
    }

    fun discardVnDraft() {
        runCatching { vnRecorder?.stop() }
        runCatching { vnRecorder?.release() }
        vnRecorder = null
        releaseActivePlayer()
        runCatching { vnDraftFile?.delete() }
        vnDraftFile = null
        vnElapsedSec = 0
        vnState = "IDLE"
    }

    fun startVnRecordingInternal() {
        releaseActivePlayer()
        discardVnDraft()
        val file = File(context.cacheDir, "vn_draft_${roomKey.take(10)}_${System.currentTimeMillis()}.m4a")
        val rec = runCatching {
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64000)
            r.setAudioSamplingRate(22050)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
            r
        }.getOrNull()
        if (rec != null) {
            vnDraftFile = file
            vnRecorder = rec
            vnElapsedSec = 0
            vnState = "RECORDING"
            DriveHaptics.tap(view)
        } else {
            runCatching { file.delete() }
            Toast.makeText(context, "Unable to start microphone recorder", Toast.LENGTH_SHORT).show()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVnRecordingInternal()
        else Toast.makeText(context, "Microphone permission is required for voice notes", Toast.LENGTH_SHORT).show()
    }

    fun pauseVnRecording() {
        if (vnState != "RECORDING") return
        val rec = vnRecorder ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { rec.pause() }
            vnState = "PAUSED"
        } else {
            runCatching { rec.stop() }
            runCatching { rec.release() }
            vnRecorder = null
            vnState = "PAUSED"
        }
        DriveHaptics.tap(view)
    }

    fun resumeVnRecording() {
        if (vnState != "PAUSED") return
        releaseActivePlayer()
        val rec = vnRecorder
        if (rec != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                rec.resume()
                vnState = "RECORDING"
            }.onFailure {
                runCatching { rec.stop() }
                runCatching { rec.release() }
                vnRecorder = null
                Toast.makeText(
                    context,
                    "Unable to resume recording. Your current draft is kept.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            startVnRecordingInternal()
        }
        DriveHaptics.tap(view)
    }

    fun finalizeDraftForPlaybackOrSend(): File? {
        vnRecorder?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
            vnRecorder = null
        }
        return vnDraftFile?.takeIf { it.exists() && it.length() > 0L }
    }

    fun togglePreviewPlayback() {
        if (isPreviewPlaying) {
            releaseActivePlayer()
            return
        }
        val file = if (vnRecorder != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            finalizeDraftForPlaybackOrSend()
        } else {
            vnDraftFile?.takeIf { it.exists() && it.length() > 0L }
        }
        if (file == null) return
        releaseActivePlayer()
        runCatching {
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            mp.setOnCompletionListener { releaseActivePlayer() }
            mp.start()
            activePlayer = mp
            activePlayingVnId = "__PREVIEW__"
            isPreviewPlaying = true
        }.onFailure {
            releaseActivePlayer()
            Toast.makeText(context, "Unable to play voice note preview", Toast.LENGTH_SHORT).show()
        }
    }

    var currentMode by remember(target.id, target.chatMode) { mutableStateOf(target.chatMode) }

    val canSend = isAdminOrOwner || currentMode == "ACTIVE"

    fun sendVoiceNote() {
        if (isSendingVn || !canSend) return
        val file = finalizeDraftForPlaybackOrSend() ?: return
        val duration = vnElapsedSec.coerceAtLeast(1)
        val clientMsgId = java.util.UUID.randomUUID().toString()
        val myRole = if (isAdminOrOwner) "ADMIN" else "MEMBER"
        val curReply = replyTarget
        val tempMsg = DriveChatMessage(
            id = clientMsgId,
            roomId = roomKey,
            senderId = currentUserId,
            senderName = resolveSenderName(currentUserId, currentUserName),
            text = "",
            timestamp = System.currentTimeMillis(),
            replyToId = curReply?.id,
            replyToSender = curReply?.senderName,
            replyToText = if (curReply?.isVoiceNote == true) "Voice note • ${formatDurationSec(curReply.audioDurationSec)}" else curReply?.text?.take(90),
            audioLocalPath = file.absolutePath,
            audioDurationSec = duration,
            isPending = true,
            sendError = null
        )
        isSendingVn = true
        releaseActivePlayer()
        vnState = "IDLE"
        vnElapsedSec = 0
        vnDraftFile = null
        replyTarget = null
        messages = messages + tempMsg

        scope.launch {
            if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
            if (telegramClient != null && sharedChatId != null && sharedChatId != 0L) {
                val caption = DriveChatStorage.formatVoiceNoteCaption(target, tempMsg, role = myRole)
                var uploadedTgId: Long? = null
                var uploadedRemoteId: String? = null
                runCatching {
                    telegramClient.uploadDocument(
                        chatId = sharedChatId,
                        localPath = file.absolutePath,
                        fileName = "vn_${roomKey.take(10)}_${clientMsgId.take(8)}.m4a",
                        mimeType = "audio/mp4",
                        caption = caption,
                        topicId = target.forumTopicId
                    ).collect { ev ->
                        if (ev is TelegramUploadEvent.Completed) {
                            uploadedTgId = ev.document.messageId
                            uploadedRemoteId = ev.document.remoteFileId
                        }
                    }
                }
                if (uploadedTgId != null) {
                    messages = messages.map { m ->
                        if (m.id == clientMsgId) m.copy(
                            id = "tg_$uploadedTgId",
                            audioRemoteFileId = uploadedRemoteId,
                            isPending = false,
                            sendError = null
                        ) else m
                    }
                } else {
                    val errText = "Failed to send voice note"
                    messages = messages.map { m ->
                        if (m.id == clientMsgId) m.copy(isPending = false, sendError = errText) else m
                    }
                    Toast.makeText(context, errText, Toast.LENGTH_SHORT).show()
                }
            }
            isSendingVn = false
        }
    }

    fun playOrPauseVoiceNote(msg: DriveChatMessage) {
        if (activePlayingVnId == msg.id) {
            releaseActivePlayer()
            return
        }
        releaseActivePlayer()
        val localExisting = msg.audioLocalPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (localExisting != null) {
            var mp: MediaPlayer? = null
            runCatching {
                mp = MediaPlayer().apply {
                    setDataSource(localExisting.absolutePath)
                    setOnCompletionListener { releaseActivePlayer() }
                    setOnPreparedListener { player ->
                        if (activePlayer === player) {
                            player.start()
                        } else {
                            runCatching { player.release() }
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        releaseActivePlayer()
                        Toast.makeText(context, "Unable to play voice note", Toast.LENGTH_SHORT).show()
                        true
                    }
                    activePlayer = this
                    activePlayingVnId = msg.id
                    prepareAsync()
                }
            }.onFailure {
                runCatching { mp?.release() }
                releaseActivePlayer()
                Toast.makeText(context, "Unable to play voice note", Toast.LENGTH_SHORT).show()
            }
            return
        }
        val remoteId = msg.audioRemoteFileId ?: return
        if (telegramClient == null) return
        downloadingVnId = msg.id
        scope.launch {
            var downloadedPath: String? = null
            runCatching {
                telegramClient.downloadDocument(remoteId).collect { ev ->
                    if (ev is TelegramDownloadEvent.Completed) {
                        downloadedPath = ev.localPath
                    }
                }
            }
            downloadingVnId = null
            val path = downloadedPath
            if (path != null) {
                messages = messages.map { if (it.id == msg.id) it.copy(audioLocalPath = path) else it }
                var mp: MediaPlayer? = null
                runCatching {
                    mp = MediaPlayer().apply {
                        setDataSource(path)
                        setOnCompletionListener { releaseActivePlayer() }
                        setOnPreparedListener { player ->
                            if (activePlayer === player) {
                                player.start()
                            } else {
                                runCatching { player.release() }
                            }
                        }
                        setOnErrorListener { _, _, _ ->
                            releaseActivePlayer()
                            Toast.makeText(context, "Unable to play voice note", Toast.LENGTH_SHORT).show()
                            true
                        }
                        activePlayer = this
                        activePlayingVnId = msg.id
                        prepareAsync()
                    }
                }.onFailure {
                    runCatching { mp?.release() }
                    releaseActivePlayer()
                    Toast.makeText(context, "Unable to play voice note", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, "Failed to download voice note", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(vnState) {
        while (vnState == "RECORDING") {
            delay(1000L)
            vnElapsedSec += 1
        }
    }

    LaunchedEffect(activePlayingVnId) {
        while (activePlayingVnId != null && activePlayer != null) {
            val mp = activePlayer
            if (mp != null && mp.isPlaying && mp.duration > 0) {
                val p = (mp.currentPosition.toFloat() / mp.duration.toFloat()).coerceIn(0f, 1f)
                if (activePlayingVnId == "__PREVIEW__") previewProgress = p else activeVnProgress = p
            }
            delay(120L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            discardVnDraft()
            releaseActivePlayer()
        }
    }

    DisposableEffect(roomKey, sharedChatId) {
        ChatNotificationBridge.activeRoomKey = roomKey
        ChatNotificationBridge.activeChatId = sharedChatId
        if (sharedChatId != null && sharedChatId != 0L) {
            runCatching {
                FirebaseMessaging.getInstance().subscribeToTopic("room_$sharedChatId")
            }
        }
        onDispose {
            if (ChatNotificationBridge.activeRoomKey == roomKey) {
                ChatNotificationBridge.activeRoomKey = null
            }
            if (ChatNotificationBridge.activeChatId == sharedChatId) {
                ChatNotificationBridge.activeChatId = null
            }
        }
    }
    var showPinnedDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showNotifSettingsDialog by remember { mutableStateOf(false) }
    var notifMode by remember(roomKey) { mutableStateOf(DriveChatNotifPrefs.getMode(context, roomKey)) }
    var deleteConfirmTarget by remember { mutableStateOf<DriveChatMessage?>(null) }
    var unreadBelowIds by remember(roomKey) { mutableStateOf<Set<String>>(emptySet()) }
    val unreadBelowCount = unreadBelowIds.size
    val isAtBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 1
            }
        }
    }
    LaunchedEffect(isAtBottom, messages.size) {
        if (isAtBottom && unreadBelowIds.isNotEmpty()) {
            unreadBelowIds = emptySet()
            DriveChatStorage.markRead(context, roomKey)
        }
    }
    var profileCardTarget by remember { mutableStateOf<Triple<Long, String, Pair<String?, String?>>?>(null) }
    var isSyncing by remember(roomKey) { mutableStateOf(true) }
    var typingUsers by remember(roomKey) { mutableStateOf<List<String>>(emptyList()) }
    var lastTypingPing by remember(roomKey) { mutableStateOf(0L) }
    val pinnedMessages = remember(messages) { messages.filter { it.pinned } }
    var activePinOffset by remember(roomKey) { mutableStateOf(0) }

    // Realtime Telegram chat message listener (openChat + UpdateNewMessage/UpdateMessageContent)
    LaunchedEffect(roomKey, sharedChatId) {
        if (telegramClient != null && sharedChatId != null && sharedChatId != 0L) {
            runCatching { telegramClient.openChat(sharedChatId) }
            telegramClient.messageChanges(sharedChatId).collect {
                val firstPage = DriveChatStorage.syncPullPage(telegramClient, sharedChatId, target, fromMessageId = 0L, batchSize = 50)
                if (firstPage.messages.isNotEmpty()) {
                    val merged = DriveChatStorage.mergeFirstPage(firstPage.messages, messages)
                    if (merged != messages) {
                        messages = merged
                        DriveChatStorage.saveLocal(context, roomKey, merged)
                    }
                }
                // Only seed the pagination cursor when nothing was loaded yet; never rewind it while
                // older pages are already on screen.
                if (oldestMessageId <= 0L && firstPage.oldestMessageId > 0L) {
                    oldestMessageId = firstPage.oldestMessageId
                    hasMoreMessages = firstPage.hasMore
                }
                DriveChatStorage.markRead(context, roomKey)
            }
        }
    }

    // Realtime Telegram typing indicator listener (native UpdateChatAction with auto-expiry)
    val activeTyperTimestamps = remember(roomKey) { mutableMapOf<Long, Long>() }
    LaunchedEffect(roomKey, sharedChatId) {
        if (telegramClient != null && sharedChatId != null && sharedChatId != 0L) {
            telegramClient.typingUpdates(sharedChatId).collect { (uid, isTyping) ->
                if (uid == currentUserId) return@collect
                if (isTyping) {
                    activeTyperTimestamps[uid] = System.currentTimeMillis()
                } else {
                    activeTyperTimestamps.remove(uid)
                }
                val now = System.currentTimeMillis()
                activeTyperTimestamps.entries.removeAll { now - it.value > 3500L }
                typingUsers = activeTyperTimestamps.keys.map { resolveSenderName(it, "") }
            }
        }
    }

    // Auto-clear stale typing indicators when no cancel update arrives
    LaunchedEffect(roomKey) {
        while (true) {
            delay(1000L)
            if (activeTyperTimestamps.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val removed = activeTyperTimestamps.entries.removeAll { now - it.value > 3500L }
                if (removed) {
                    typingUsers = activeTyperTimestamps.keys.map { resolveSenderName(it, "") }
                }
            }
        }
    }

    // Periodic fallback sync (merge-safe, never deletes pending/failed local messages)
    LaunchedEffect(roomKey, sharedChatId) {
        while (true) {
            delay(3200L)
            if (isLoadingMore || isSyncing) continue
            val pulled = DriveChatStorage.syncPull(context, telegramClient, sharedChatId, target, persist = false)
            val missingProfileIds = pulled.map { it.senderId }.filter { it != 0L && !profilesMap.containsKey(it) }.distinct()
            if (missingProfileIds.isNotEmpty()) {
                missingProfileIds.forEach { uid ->
                    runCatching {
                        val pulledProf = DriveProfileStorage.syncPull(context, telegramClient, sharedChatId, uid)
                        profilesMap = profilesMap + (uid to pulledProf)
                    }
                }
            }
            val prevIds = messages.map { it.id }.toSet()
            val merged = DriveChatStorage.mergeFirstPage(pulled, messages)
            if (merged != messages) {
                val wasAtBottom = isAtBottom
                val newlyArrived = merged.filter { it.id !in prevIds }
                if (merged.isNotEmpty() || messages.isEmpty()) {
                    messages = merged
                    DriveChatStorage.saveLocal(context, roomKey, merged)
                }
                val incomingFromOthers = newlyArrived.filter { it.senderId != currentUserId }
                if (incomingFromOthers.isNotEmpty()) {
                    if (wasAtBottom) {
                        unreadBelowIds = emptySet()
                        val targetIdx = merged.lastIndex
                        if (targetIdx >= 0) {
                            scope.launch {
                                delay(40L)
                                runCatching { listState.animateScrollToItem(targetIdx) }
                            }
                        }
                    } else {
                        val lastVisibleIdx = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                        val allNewIds = incomingFromOthers.map { it.id }.toSet()
                        unreadBelowIds = unreadBelowIds + allNewIds
                        // Also make sure any already-loaded messages strictly below the viewport are counted
                        if (lastVisibleIdx >= 0 && lastVisibleIdx < messages.lastIndex) {
                            val hiddenNewIds = messages.subList(lastVisibleIdx + 1, messages.size)
                                .filter { it.senderId != currentUserId && it.id in prevIds.plus(allNewIds) && it.timestamp > DriveChatStorage.getLastReadTimestamp(context, roomKey) }
                                .map { it.id }
                            unreadBelowIds = unreadBelowIds + hiddenNewIds
                        }
                    }
                    incomingFromOthers.forEach { inc ->
                        val repliedOrig = inc.replyToId?.let { rid -> merged.firstOrNull { it.id == rid } }
                        val isReplyToMe = repliedOrig != null && repliedOrig.senderId == currentUserId
                        val myProf = profilesMap[currentUserId] ?: DriveProfileStorage.loadLocal(context, currentUserId)
                        val myMember = membersMap[currentUserId]
                        val resolvedMyUsername = myProf.username?.takeIf { it.isNotBlank() } ?: myMember?.username
                        val resolvedMyDisplay = myProf.effectiveDisplayName(currentUserName)
                        val myAliases = setOfNotNull(
                            myProf.username,
                            myProf.nickname,
                            myMember?.username,
                            myMember?.displayName,
                            currentUserName
                        )
                        val isMentionHit = DriveChatNotifPrefs.hasEveryoneMention(inc.text) ||
                            DriveChatNotifPrefs.hasPersonalMention(
                                messageText = inc.text,
                                myUsername = resolvedMyUsername,
                                myDisplayName = resolvedMyDisplay,
                                extraAliases = myAliases
                            )
                        if (DriveChatNotifPrefs.shouldNotify(
                                mode = notifMode,
                                messageText = inc.text,
                                isReplyToMe = isReplyToMe,
                                myUsername = resolvedMyUsername,
                                myDisplayName = resolvedMyDisplay,
                                extraAliases = myAliases
                            )
                        ) {
                            val senderDisplay = resolveSenderName(inc.senderId, inc.senderName)
                            val body = if (inc.isVoiceNote) "Voice note" else inc.text
                            DriveChatNotifPrefs.postNotification(
                                context = context,
                                roomKey = roomKey,
                                roomName = target.name,
                                senderName = senderDisplay,
                                messageText = body,
                                isMention = isMentionHit || isReplyToMe
                            )
                        }
                    }
                } else if (wasAtBottom && merged.isNotEmpty()) {
                    val targetIdx = merged.lastIndex
                    scope.launch {
                        delay(40L)
                        runCatching { listState.animateScrollToItem(targetIdx) }
                    }
                }
                if (wasAtBottom) {
                    DriveChatStorage.markRead(context, roomKey)
                }
            }
        }
    }

    // Auto-stop typing after 1.5s of inactivity, when cleared, or on close
    LaunchedEffect(inputText, canSend, sharedChatId) {
        if (telegramClient == null || sharedChatId == null || sharedChatId == 0L || !canSend) return@LaunchedEffect
        if (inputText.isBlank()) {
            runCatching { telegramClient.sendStopTypingActionInTopic(sharedChatId, target.forumTopicId) }
            return@LaunchedEffect
        }
        delay(1500L)
        runCatching { telegramClient.sendStopTypingActionInTopic(sharedChatId, target.forumTopicId) }
    }

    LaunchedEffect(roomKey, sharedChatId) {
        DriveChatStorage.markRead(context, roomKey)
        isSyncing = true
        if (telegramClient != null && sharedChatId != null && sharedChatId != 0L) {
            runCatching {
                val list = telegramClient.getChannelMembers(sharedChatId)
                membersMap = list.associateBy { it.userId }
            }
        }
        // Show previously loaded history instantly while the first page syncs
        val cachedMessages = DriveChatStorage.loadLocal(context, roomKey)
        if (cachedMessages.isNotEmpty() && messages.isEmpty()) {
            messages = cachedMessages
        }
        val firstLoadedPage = DriveChatStorage.syncPullPage(
            telegramClient = telegramClient,
            chatId = sharedChatId,
            target = target,
            fromMessageId = 0L,
            batchSize = 100
        )
        if (firstLoadedPage.messages.isNotEmpty()) {
            val merged = DriveChatStorage.mergeFirstPage(firstLoadedPage.messages, messages)
            messages = merged
            DriveChatStorage.saveLocal(context, roomKey, merged)
        }
        if (firstLoadedPage.oldestMessageId > 0L) {
            oldestMessageId = firstLoadedPage.oldestMessageId
            hasMoreMessages = firstLoadedPage.hasMore
        } else {
            // First page could not be fetched (offline / timeout): continue paging from the oldest
            // cached Telegram message so scrolling up still works once the connection is back.
            val cachedOldest = messages.mapNotNull { it.id.removePrefix("tg_").toLongOrNull() }.minOrNull()
            if (cachedOldest != null && cachedOldest > 0L) {
                oldestMessageId = cachedOldest
                hasMoreMessages = true
            }
        }
        val initialSenderIds = (
            messages.map { it.senderId } +
                membersMap.keys +
                target.sharedMemberIds +
                target.memberRoles.keys +
                listOf(target.uploaderUserId, currentUserId)
            ).filter { it != 0L }.distinct()
        if (initialSenderIds.isNotEmpty()) {
            val localLoaded = initialSenderIds.associateWith { DriveProfileStorage.loadLocal(context, it) }
            profilesMap = profilesMap + localLoaded
            initialSenderIds.forEach { uid ->
                runCatching {
                    val pulled = DriveProfileStorage.syncPull(context, telegramClient, sharedChatId, uid)
                    profilesMap = profilesMap + (uid to pulled)
                }
            }
        }
        isSyncing = false
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
            delay(60L)
            if (messages.isNotEmpty()) {
                listState.scrollToItem(messages.lastIndex)
            }
            unreadBelowIds = emptySet()
        }
        DriveChatStorage.markRead(context, roomKey)
    }

    // Infinite scroll: load older history when the user is near the top.
    // The effect watches (nearTop, canLoad, cursor) so it re-fires by itself when a batch only
    // contained other folders' messages (cursor advanced, nothing visible added) and keeps scanning
    // until something shows up or Telegram has nothing older. The list keeps its position because
    // items are keyed by message id and the spinner is an overlay instead of a list item.
    var loadRetryTick by remember(roomKey) { mutableStateOf(0) }
    LaunchedEffect(roomKey, sharedChatId) {
        var failures = 0
        snapshotFlow {
            listOf(
                listState.firstVisibleItemIndex <= 6,
                hasMoreMessages && !isLoadingMore && !isSyncing,
                oldestMessageId,
                loadRetryTick
            )
        }
            .distinctUntilChanged()
            .collect { state ->
                val nearTop = state[0] as Boolean
                val canLoad = state[1] as Boolean
                val cursorToLoad = state[2] as Long
                if (!nearTop) {
                    // Scrolling away re-arms a cursor whose last attempt failed.
                    lastAttemptedCursor = -1L
                    return@collect
                }
                if (!canLoad || cursorToLoad <= 0L || messages.isEmpty()) return@collect
                if (cursorToLoad == lastAttemptedCursor) return@collect
                lastAttemptedCursor = cursorToLoad
                isLoadingMore = true
                try {
                    val olderPage = DriveChatStorage.syncPullPage(
                        telegramClient = telegramClient,
                        chatId = sharedChatId,
                        target = target,
                        fromMessageId = cursorToLoad,
                        batchSize = 100,
                        existing = messages
                    )
                    val before = messages.size
                    val merged = DriveChatStorage.mergeOlder(olderPage.messages, messages)
                    if (merged.size != before) {
                        messages = merged
                        DriveChatStorage.saveLocal(context, roomKey, merged)
                    }
                    val advanced = olderPage.oldestMessageId in 1 until cursorToLoad
                    if (advanced) {
                        oldestMessageId = olderPage.oldestMessageId
                        failures = 0
                    }
                    hasMoreMessages = olderPage.hasMore
                    if (!olderPage.hasMore) {
                        endOfHistoryReached = true
                    } else if (!advanced) {
                        failures++
                    }
                } finally {
                    isLoadingMore = false
                }
                if (hasMoreMessages && failures in 1..3) {
                    // Transient failure (timeout / no network): try again shortly.
                    delay(2_000L)
                    lastAttemptedCursor = -1L
                    loadRetryTick++
                }
            }
    }

    fun sendMessage() {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty() || !canSend) return
        val editMsg = editingTarget
        val nextList = if (editMsg != null) {
            messages.map {
                if (it.id == editMsg.id) it.copy(text = trimmed, edited = true) else it
            }
        } else {
            val newMsg = DriveChatMessage(
                roomId = roomKey,
                senderId = currentUserId,
                senderName = resolveSenderName(currentUserId, currentUserName),
                text = trimmed,
                timestamp = System.currentTimeMillis(),
                replyToId = replyTarget?.id,
                replyToSender = replyTarget?.senderName,
                replyToText = if (replyTarget?.isVoiceNote == true) "Voice note • ${formatDurationSec(replyTarget?.audioDurationSec ?: 0)}" else replyTarget?.text?.take(90),
                isPending = true,
                sendError = null
            )
            messages + newMsg
        }
        messages = nextList
        inputText = ""
        replyTarget = null
        DriveChatStorage.clearLocalTyping(roomKey, currentUserId)
        editingTarget = null
        DriveChatStorage.markRead(context, roomKey)
        scope.launch {
            if (nextList.isNotEmpty()) listState.animateScrollToItem(nextList.lastIndex)
            val myRole = if (isAdminOrOwner) "ADMIN" else "MEMBER"
            if (telegramClient != null && sharedChatId != null && sharedChatId != 0L) {
                if (editMsg != null) {
                    if (editMsg.id.startsWith("tg_")) {
                        val tgId = editMsg.id.removePrefix("tg_").toLongOrNull()
                        if (tgId != null) {
                            val updatedMsg = editMsg.copy(text = trimmed, edited = true)
                            telegramClient.editTextMessage(
                                sharedChatId,
                                tgId,
                                DriveChatStorage.formatForTelegram(target, updatedMsg, role = myRole)
                            )
                        }
                    }
                } else {
                    val created = nextList.lastOrNull()
                    if (created != null) {
                        val sentRes = telegramClient.sendTextMessageInTopic(
                            sharedChatId,
                            target.forumTopicId,
                            DriveChatStorage.formatForTelegram(target, created, role = myRole)
                        )
                        sentRes.onSuccess { tgMsgId ->
                            messages = messages.map { m ->
                                if (m.id == created.id) m.copy(id = "tg_$tgMsgId", isPending = false, sendError = null) else m
                            }
                        }.onFailure { err ->
                            val reason = err.message?.take(80) ?: "Failed to send"
                            messages = messages.map { m ->
                                if (m.id == created.id) m.copy(isPending = false, sendError = reason) else m
                            }
                            Toast.makeText(context, "Send failed: $reason", Toast.LENGTH_LONG).show()
                        }
                        runCatching { telegramClient.sendStopTypingActionInTopic(sharedChatId, target.forumTopicId) }
                    }
                }
            }
        }
    }

    fun toggleReaction(msg: DriveChatMessage, emoji: String) {
        val clean = emoji.trim()
        if (clean.isEmpty()) return
        var chosenForCloud: String? = clean
        val nextList = messages.map { m ->
            if (m.id != msg.id) m
            else {
                val alreadyReactedSame = currentUserId in m.reactions[clean].orEmpty()
                val updatedMap = linkedMapOf<String, List<Long>>()
                // Enforce max 1 emoji per user per message: remove currentUserId from ALL emojis first
                for ((em, users) in m.reactions) {
                    val filtered = users - currentUserId
                    if (filtered.isNotEmpty()) updatedMap[em] = filtered
                }
                if (alreadyReactedSame) {
                    chosenForCloud = null
                } else {
                    updatedMap[clean] = updatedMap[clean].orEmpty() + currentUserId
                }
                m.copy(reactions = updatedMap)
            }
        }
        messages = nextList
        val tgId = msg.id.removePrefix("tg_").toLongOrNull()
        if (tgId != null && telegramClient != null && sharedChatId != null && sharedChatId != 0L) {
            scope.launch {
                telegramClient.sendTextMessageInTopic(
                    sharedChatId,
                    target.forumTopicId,
                    DriveChatStorage.formatReactionEvent(target, tgId, currentUserId, chosenForCloud)
                )
            }
        }
    }

    fun togglePin(msg: DriveChatMessage) {
        val newPinned = !msg.pinned
        messages = messages.map { if (it.id == msg.id) it.copy(pinned = newPinned) else it }
        val tgId = msg.id.removePrefix("tg_").toLongOrNull()
        if (tgId != null && telegramClient != null && sharedChatId != null && sharedChatId != 0L) {
            scope.launch {
                telegramClient.sendTextMessageInTopic(
                    sharedChatId,
                    target.forumTopicId,
                    DriveChatStorage.formatPinEvent(target, tgId, currentUserId, newPinned)
                )
            }
        }
    }

    fun deleteMessage(msg: DriveChatMessage) {
        if (msg.senderId != currentUserId && !isAdminOrOwner) return
        messages = messages.filterNot { it.id == msg.id }
        val tgId = msg.id.removePrefix("tg_").toLongOrNull()
        if (tgId != null && telegramClient != null && sharedChatId != null && sharedChatId != 0L) {
            val myRole = if (isAdminOrOwner) "ADMIN" else "MEMBER"
            scope.launch {
                // Opsi B: send Type: HIDE marker so original message in Telegram stays untouched
                telegramClient.sendTextMessageInTopic(
                    sharedChatId,
                    target.forumTopicId,
                    DriveChatStorage.formatHideEvent(target, tgId, currentUserId, myRole)
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ChatBg)
                .imePadding()
        ) {
            // Header bar (Discord channel style) - respects Android status bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ChatHeader)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { DriveHaptics.tap(view); onDismiss() }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = ChatTextPrimary)
                }
                Text(
                    text = "#",
                    color = ChatTextMuted,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 6.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.name,
                        color = ChatTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            currentMode == "READ_ONLY" -> AppI18n.tr("chat_read_only_sub")
                            currentMode == "HIDDEN" -> AppI18n.tr("chat_hidden_sub")
                            target.isFolder -> AppI18n.tr("chat_folder_sub")
                            else -> "File chat"
                        },
                        color = ChatTextMuted,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                // Pinned messages button (Discord style)
                Box {
                    IconButton(onClick = { DriveHaptics.tap(view); showPinnedDialog = true }) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "Pinned messages",
                            tint = if (pinnedMessages.isNotEmpty()) ChatAccentWhite else ChatTextMuted
                        )
                    }
                    if (pinnedMessages.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ChatDanger)
                        )
                    }
                }
                IconButton(
                    enabled = !isSyncing,
                    onClick = {
                        DriveHaptics.tap(view)
                        scope.launch {
                            isSyncing = true
                            val pulledMessages = DriveChatStorage.syncPull(context, telegramClient, sharedChatId, target, persist = false)
                            if (pulledMessages.isNotEmpty()) {
                                val merged = DriveChatStorage.mergeFirstPage(pulledMessages, messages)
                                messages = merged
                                DriveChatStorage.saveLocal(context, roomKey, merged)
                            }
                            val senderIds = (pulledMessages.map { it.senderId } + currentUserId).filter { it != 0L }.distinct()
                            senderIds.forEach { uid ->
                                runCatching {
                                    val pulledProf = DriveProfileStorage.syncPull(context, telegramClient, sharedChatId, uid)
                                    profilesMap = profilesMap + (uid to pulledProf)
                                }
                            }
                            isSyncing = false
                            DriveChatStorage.markRead(context, roomKey)
                        }
                    }
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(color = ChatAccentWhite, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh chat", tint = ChatTextPrimary)
                    }
                }
                IconButton(onClick = { DriveHaptics.tap(view); showNotifSettingsDialog = true }) {
                    Icon(
                        imageVector = if (notifMode == DriveChatNotifPrefs.MODE_NONE) Icons.Rounded.NotificationsOff else Icons.Rounded.Notifications,
                        contentDescription = "Notification settings",
                        tint = if (notifMode == DriveChatNotifPrefs.MODE_NONE) ChatTextMuted else ChatTextPrimary
                    )
                }
                if (isAdminOrOwner) {
                    IconButton(onClick = { DriveHaptics.tap(view); showSettingsDialog = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Chat settings", tint = ChatTextPrimary)
                    }
                }
            }

            // Discord-style compact Pinned Message Banner (cycles newest -> older on each tap)
            if (pinnedMessages.isNotEmpty()) {
                val pinsNewestFirst = remember(pinnedMessages) { pinnedMessages.asReversed() }
                val safePinIndex = activePinOffset.coerceIn(0, pinsNewestFirst.lastIndex)
                val currentPin = pinsNewestFirst[safePinIndex]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141419))
                        .border(0.5.dp, ChatBorder)
                        .clickable {
                            DriveHaptics.tap(view)
                            val idx = messages.indexOfFirst { it.id == currentPin.id }
                            if (idx >= 0) {
                                scope.launch { listState.animateScrollToItem(idx) }
                            } else {
                                showPinnedDialog = true
                            }
                            if (pinsNewestFirst.size > 1) {
                                activePinOffset = (safePinIndex + 1) % pinsNewestFirst.size
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = ChatTextPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${resolveSenderName(currentPin.senderId, currentPin.senderName)}: ",
                        color = ChatTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = currentPin.text,
                        color = ChatTextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (pinsNewestFirst.size > 1) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${safePinIndex + 1}/${pinsNewestFirst.size}",
                            color = ChatTextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ChatSurface)
                                .clickable {
                                    DriveHaptics.tap(view)
                                    showPinnedDialog = true
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Message List
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty() && isSyncing) {
                    CircularProgressIndicator(
                        color = ChatAccentWhite,
                        strokeWidth = 2.dp,
                        modifier = Modifier.align(Alignment.Center).size(24.dp)
                    )
                } else if (messages.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(ChatSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("#", color = ChatTextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Welcome to #${target.name}",
                            color = ChatTextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "This is the start of the conversation.",
                            color = ChatTextMuted,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (endOfHistoryReached && messages.isNotEmpty() && !isLoadingMore) {
                            item(key = "end_of_history_top") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text("No older messages", color = ChatTextMuted, fontSize = 12.sp)
                                }
                            }
                        }
                        itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                            val prev = messages.getOrNull(index - 1)
                            val curDateKey = formatChatDateKey(msg.timestamp)
                            val showDateDivider = prev == null || formatChatDateKey(prev.timestamp) != curDateKey
                            val grouped = !showDateDivider &&
                                prev != null &&
                                prev.senderId == msg.senderId &&
                                (msg.timestamp - prev.timestamp) < 120_000L &&
                                msg.replyToId == null &&
                                !msg.isVoiceNote &&
                                !prev.isVoiceNote

                            if (showDateDivider) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(modifier = Modifier.weight(1f).height(0.8.dp).background(ChatBorder))
                                    Text(
                                        text = formatChatDateLabel(msg.timestamp),
                                        color = ChatTextMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    )
                                    Box(modifier = Modifier.weight(1f).height(0.8.dp).background(ChatBorder))
                                }
                            }
                            val memberInfo = membersMap[msg.senderId]
                            val avatarPath = memberInfo?.photoPath

                            var rawDragPx by remember(msg.id) { mutableStateOf(0f) }
                            val dragOffsetPx by animateFloatAsState(
                                targetValue = rawDragPx,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 550f),
                                label = "swipeReply"
                            )
                            var hapticTriggered by remember(msg.id) { mutableStateOf(false) }
                            val replyThresholdPx = with(density) { 48.dp.toPx() }
                            val maxDragPx = with(density) { 72.dp.toPx() }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(msg.id, canSend) {
                                        if (!canSend) return@pointerInput
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                if (rawDragPx >= replyThresholdPx) {
                                                    replyTarget = msg
                                                    editingTarget = null
                                                    scope.launch {
                                                        runCatching { inputFocusRequester.requestFocus() }
                                                        keyboardController?.show()
                                                    }
                                                }
                                                rawDragPx = 0f
                                                hapticTriggered = false
                                            },
                                            onDragCancel = {
                                                rawDragPx = 0f
                                                hapticTriggered = false
                                            },
                                            onHorizontalDrag = { _, dragAmount ->
                                                val next = (rawDragPx + dragAmount).coerceIn(0f, maxDragPx)
                                                rawDragPx = next
                                                if (next >= replyThresholdPx && !hapticTriggered) {
                                                    hapticTriggered = true
                                                    DriveHaptics.tap(view)
                                                } else if (next < replyThresholdPx) {
                                                    hapticTriggered = false
                                                }
                                            }
                                        )
                                    }
                            ) {
                                if (dragOffsetPx > 6f) {
                                    val alpha = (dragOffsetPx / replyThresholdPx).coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .padding(start = 10.dp)
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(ChatSurface.copy(alpha = alpha * 0.9f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Reply,
                                            contentDescription = "Reply",
                                            tint = ChatAccentWhite.copy(alpha = alpha),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
                                        .clip(RoundedCornerShape(10.dp))
                                        .combinedClickable(
                                            onClick = {},
                                            onLongClick = {
                                                DriveHaptics.select(view)
                                                actionTarget = msg
                                            }
                                        )
                                        .padding(
                                            start = 6.dp,
                                            end = 6.dp,
                                            top = if (grouped) 2.dp else 10.dp,
                                            bottom = 2.dp
                                        )
                                ) {
                                // Reply preview
                                if (msg.replyToId != null && !msg.replyToText.isNullOrBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .padding(start = 46.dp, bottom = 3.dp)
                                            .clickable {
                                                val idx = messages.indexOfFirst { it.id == msg.replyToId }
                                                if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(14.dp)
                                                .background(ChatTextMuted)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        val repliedMsg = remember(messages, msg.replyToId) {
                                            messages.firstOrNull { it.id == msg.replyToId }
                                        }
                                        val resolvedReplySender = if (repliedMsg != null) {
                                            resolveSenderName(repliedMsg.senderId, msg.replyToSender.orEmpty())
                                        } else {
                                            msg.replyToSender?.takeIf { it.isNotBlank() && it != "Me" } ?: "Member"
                                        }
                                        Text(
                                            text = "$resolvedReplySender: ",
                                            color = ChatTextPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = msg.replyToText,
                                            color = ChatTextMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.Top) {
                                    if (!grouped) {
                                        // Circular Profile Photo (PP bulat) with auto-synced profile & avatar
                                        val syncedProf = profilesMap[msg.senderId]
                                            ?: remember(msg.senderId) { DriveProfileStorage.loadLocal(context, msg.senderId) }
                                        val resolvedName = resolveSenderName(msg.senderId, msg.senderName)
                                        val resolvedPhoto = syncedProf.avatarPath?.takeIf { File(it).isFile } ?: avatarPath
                                        ProfileAvatarView(
                                            userId = msg.senderId,
                                            name = resolvedName,
                                            photoPath = resolvedPhoto,
                                            customColorHex = syncedProf.avatarColorHex,
                                            size = 38.dp,
                                            modifier = Modifier.clickable {
                                                DriveHaptics.tap(view)
                                                profileCardTarget = Triple(
                                                    msg.senderId,
                                                    resolvedName,
                                                    memberInfo?.username to resolvedPhoto
                                                )
                                            }
                                        )
                                    } else {
                                        Spacer(Modifier.width(38.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (!grouped) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = resolveSenderName(msg.senderId, msg.senderName),
                                                    color = ChatTextPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = formatChatTime(msg.timestamp),
                                                    color = ChatTextMuted,
                                                    fontSize = 11.sp
                                                )
                                                if (msg.pinned) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Icon(
                                                        Icons.Rounded.PushPin,
                                                        contentDescription = "Pinned",
                                                        tint = ChatTextMuted,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(2.dp))
                                        }
                                        // Voice note player bubble
                                        if (msg.isVoiceNote) {
                                            val isPlayingThis = activePlayingVnId == msg.id
                                            val isLoadingThis = downloadingVnId == msg.id
                                            val progress = if (isPlayingThis) activeVnProgress else 0f
                                            Row(
                                                modifier = Modifier
                                                    .padding(top = 4.dp, bottom = 2.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(ChatSurface)
                                                    .border(1.dp, ChatBorder, RoundedCornerShape(16.dp))
                                                    .clickable {
                                                        DriveHaptics.tap(view)
                                                        playOrPauseVoiceNote(msg)
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(ChatAccentWhite),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isLoadingThis) {
                                                        CircularProgressIndicator(
                                                            color = ChatBg,
                                                            strokeWidth = 2.dp,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                            contentDescription = if (isPlayingThis) "Pause" else "Play",
                                                            tint = ChatBg,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(10.dp))
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.width(116.dp)
                                                ) {
                                                    val barHeights = listOf(8, 14, 20, 12, 18, 22, 10, 16, 20, 12, 15, 9, 18, 14, 10, 16)
                                                    barHeights.forEachIndexed { bIdx, h ->
                                                        val barFrac = bIdx.toFloat() / barHeights.size.toFloat()
                                                        val activeBar = barFrac <= progress && isPlayingThis
                                                        Box(
                                                            modifier = Modifier
                                                                .width(3.dp)
                                                                .height(h.dp)
                                                                .clip(CircleShape)
                                                                .background(if (activeBar) ChatAccentWhite else ChatTextMuted.copy(alpha = 0.55f))
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(10.dp))
                                                Text(
                                                    text = formatDurationSec(msg.audioDurationSec),
                                                    color = ChatTextPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                        if (msg.text.isNotBlank()) {
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            val formattedText = remember(msg.text) {
                                                buildAnnotatedString {
                                                    val regex = Regex("@[\\w.]+")
                                                    var last = 0
                                                    for (m in regex.findAll(msg.text)) {
                                                        if (m.range.first > last) {
                                                            append(msg.text.substring(last, m.range.first))
                                                        }
                                                        withStyle(
                                                            SpanStyle(
                                                                color = Color(0xFF93C5FD),
                                                                fontWeight = FontWeight.SemiBold,
                                                                background = Color(0x2860A5FA)
                                                            )
                                                        ) {
                                                            append(m.value)
                                                        }
                                                        last = m.range.last + 1
                                                    }
                                                    if (last < msg.text.length) {
                                                        append(msg.text.substring(last))
                                                    }
                                                }
                                            }
                                            Text(
                                                text = formattedText,
                                                color = ChatTextPrimary.copy(alpha = 0.94f),
                                                fontSize = 14.sp,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (msg.edited) {
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "(edited)",
                                                    color = ChatTextMuted,
                                                    fontSize = 10.sp,
                                                    fontStyle = FontStyle.Italic
                                                )
                                            }
                                        }

                                        }

                                        // Reaction chips
                                        if (msg.reactions.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                msg.reactions.forEach { (emoji, users) ->
                                                    val mine = currentUserId in users
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(if (mine) Color(0xFF2C2C38) else ChatSurface)
                                                            .border(
                                                                1.dp,
                                                                if (mine) Color(0xFF6B6B7A) else ChatBorder,
                                                                RoundedCornerShape(10.dp)
                                                            )
                                                            .clickable {
                                                                DriveHaptics.tap(view)
                                                                toggleReaction(msg, emoji)
                                                            }
                                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(emoji, fontSize = 12.sp)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "${users.size}",
                                                            color = ChatTextPrimary,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Medium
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
                    }
                    if (isLoadingMore && messages.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                            shape = CircleShape,
                            color = ChatSurface.copy(alpha = 0.92f)
                        ) {
                            Box(modifier = Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = ChatAccentWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    if (!isAtBottom && messages.isNotEmpty()) {
                        Surface(
                            onClick = {
                                DriveHaptics.tap(view)
                                unreadBelowIds = emptySet()
                                scope.launch {
                                    if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                                }
                            },
                            color = ChatHeader,
                            shape = RoundedCornerShape(999.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ChatBorder),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 14.dp, bottom = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (unreadBelowCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(ChatDanger)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = if (unreadBelowCount > 99) "99+" else unreadBelowCount.toString(),
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "New",
                                        color = ChatTextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Scroll to bottom",
                                    tint = ChatTextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Discord-style animated Typing Indicator
            if (typingUsers.isNotEmpty()) {
                val typingText = when (typingUsers.size) {
                    1 -> "${typingUsers[0]} is typing"
                    2 -> "${typingUsers[0]} and ${typingUsers[1]} are typing"
                    else -> "${typingUsers[0]} and ${typingUsers.size - 1} others are typing"
                }
                TypingIndicatorBar(label = typingText)
            }

            // Reply / Edit banner
            if (replyTarget != null || editingTarget != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatSurface)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(ChatAccentWhite)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (editingTarget != null) "Editing message" else "Replying to ${resolveSenderName(replyTarget?.senderId ?: 0L, replyTarget?.senderName.orEmpty())}",
                            color = ChatAccentWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val snippetText = if (editingTarget != null) {
                            editingTarget?.text.orEmpty()
                        } else if (replyTarget?.isVoiceNote == true) {
                            "Voice note • ${formatDurationSec(replyTarget?.audioDurationSec ?: 0)}"
                        } else {
                            replyTarget?.text.orEmpty()
                        }
                        if (snippetText.isNotBlank()) {
                            Text(
                                text = snippetText,
                                color = ChatTextMuted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            replyTarget = null
                            editingTarget = null
                            inputText = ""
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = AppI18n.tr("cancel"), tint = ChatTextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // @mention autocomplete popup
            val activeMentionMatch = remember(inputText) {
                Regex("(?:^|\\s)@([\\w.]*)$").find(inputText)
            }
            val mentionQuery = activeMentionMatch?.groupValues?.getOrNull(1)
            val folderMemberIds = remember(target.id, target.sharedMemberIds, target.memberRoles, target.uploaderUserId) {
                buildSet {
                    addAll(target.sharedMemberIds)
                    addAll(target.memberRoles.keys)
                    if (target.uploaderUserId != 0L) add(target.uploaderUserId)
                }
            }
            val mentionSpecials = remember(mentionQuery, canSend) {
                if (mentionQuery == null || !canSend) emptyList()
                else {
                    val q = mentionQuery.lowercase()
                    listOf("everyone" to "Notify everyone in this chat", "all" to "Notify all members in this chat")
                        .filter { (tag, _) -> q.isEmpty() || tag.startsWith(q) || tag.contains(q) }
                }
            }
            val mentionCandidates = remember(mentionQuery, membersMap, profilesMap, folderMemberIds, currentUserId, currentUserName) {
                if (mentionQuery == null || !canSend) emptyList()
                else {
                    val q = mentionQuery.lowercase()
                    val eligibleMembers = if (folderMemberIds.isNotEmpty()) {
                        membersMap.values.filter { it.userId in folderMemberIds }
                    } else {
                        membersMap.values
                    }
                    val list = eligibleMembers.filter { m ->
                        val profNick = profilesMap[m.userId]?.nickname?.trim().orEmpty().lowercase()
                        val handle = m.username.orEmpty().lowercase()
                        val disp = m.displayName.lowercase()
                        q.isEmpty() || profNick.contains(q) || handle.contains(q) || disp.contains(q)
                    }
                    list.take(8)
                }
            }
            if ((mentionSpecials.isNotEmpty() || mentionCandidates.isNotEmpty()) && activeMentionMatch != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatSurface)
                        .border(1.dp, ChatBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                        .padding(vertical = 4.dp)
                ) {
                    mentionSpecials.forEach { (tag, desc) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    DriveHaptics.tap(view)
                                    val matchStart = activeMentionMatch.range.first
                                    val prefix = inputText.substring(0, matchStart)
                                    val spacer = if (prefix.isNotEmpty() && !prefix.last().isWhitespace()) " " else ""
                                    inputText = prefix + spacer + "@$tag "
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "@$tag",
                                    color = ChatAccentWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = desc,
                                    color = ChatTextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    mentionCandidates.forEach { member ->
                        val syncedProf = profilesMap[member.userId]
                            ?: remember(member.userId) { DriveProfileStorage.loadLocal(context, member.userId) }
                        val resolvedName = syncedProf.nickname?.trim()?.takeIf { it.isNotBlank() }
                            ?: resolveSenderName(member.userId, member.displayName)
                        val resolvedPhoto = syncedProf.avatarPath?.takeIf { File(it).isFile }
                            ?: member.photoPath
                        val tagText = if (!member.username.isNullOrBlank()) "@${member.username}" else "@${resolvedName.replace(" ", "")}"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    DriveHaptics.tap(view)
                                    val matchStart = activeMentionMatch.range.first
                                    val prefix = inputText.substring(0, matchStart)
                                    val spacer = if (prefix.isNotEmpty() && !prefix.last().isWhitespace()) " " else ""
                                    inputText = prefix + spacer + tagText + " "
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatarView(
                                userId = member.userId,
                                name = resolvedName,
                                photoPath = resolvedPhoto,
                                customColorHex = syncedProf.avatarColorHex,
                                size = 34.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = resolvedName,
                                    color = ChatTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!member.username.isNullOrBlank()) {
                                    Text(
                                        text = "@${member.username}",
                                        color = ChatTextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Input bar (Dark Modern Monochrome: Message + Emoji + Mic / VN Panel)
            if (canSend) {
                if (vnState != "IDLE") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ChatHeader)
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(ChatSurface)
                                .border(1.dp, ChatBorder, RoundedCornerShape(18.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (vnState == "PAUSED") {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(ChatAccentWhite)
                                        .clickable { togglePreviewPlayback() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Preview",
                                        tint = ChatBg,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ChatDanger)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = formatDurationSec(vnElapsedSec),
                                color = ChatTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(12.dp))
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val bars = listOf(6, 10, 14, 9, 16, 12, 8, 15, 11, 16, 9, 13, 7, 14, 10, 12, 8, 15)
                                bars.forEachIndexed { idx, h ->
                                    val frac = idx.toFloat() / bars.size.toFloat()
                                    val lit = if (vnState == "PAUSED") (isPreviewPlaying && frac <= previewProgress) else ((vnElapsedSec + idx) % 4 == 0)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(h.dp)
                                            .clip(CircleShape)
                                            .background(if (lit) ChatAccentWhite else ChatTextMuted.copy(alpha = 0.45f))
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(ChatSurface)
                                    .border(1.dp, ChatBorder, CircleShape)
                                    .clickable {
                                        DriveHaptics.tap(view)
                                        discardVnDraft()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Discard voice note",
                                    tint = ChatDanger,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(ChatSurface)
                                    .border(1.dp, ChatBorder, RoundedCornerShape(22.dp))
                                    .clickable {
                                        if (vnState == "RECORDING") pauseVnRecording() else resumeVnRecording()
                                    }
                                    .padding(horizontal = 24.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (vnState == "RECORDING") Icons.Rounded.Pause else Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = ChatTextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (vnState == "RECORDING") "Pause" else "Resume",
                                    color = ChatTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(if (!isSendingVn) ChatAccentWhite else ChatSurface)
                                    .clickable(enabled = !isSendingVn) {
                                        DriveHaptics.tap(view)
                                        sendVoiceNote()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSendingVn) {
                                    CircularProgressIndicator(
                                        color = ChatTextPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Send,
                                        contentDescription = "Send voice note",
                                        tint = ChatBg,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ChatHeader)
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(ChatSurface)
                                .border(1.dp, ChatBorder, RoundedCornerShape(22.dp))
                                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (inputText.isEmpty()) {
                                    Text(String.format(java.util.Locale.getDefault(), AppI18n.tr("message_channel_hint"), target.name), color = ChatTextMuted, fontSize = 14.sp)
                                }
                                BasicTextField(
                                    value = inputText,
                                    onValueChange = { newVal ->
                                        inputText = newVal
                                        val now = System.currentTimeMillis()
                                        if (newVal.isNotBlank() && canSend && telegramClient != null && sharedChatId != null && sharedChatId != 0L && now - lastTypingPing > 2500L) {
                                            lastTypingPing = now
                                            scope.launch {
                                                runCatching { telegramClient.sendTypingActionInTopic(sharedChatId, target.forumTopicId) }
                                            }
                                        }
                                    },
                                    textStyle = TextStyle(color = ChatTextPrimary, fontSize = 14.sp),
                                    cursorBrush = SolidColor(ChatAccentWhite),
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth().focusRequester(inputFocusRequester)
                                )
                            }
                            IconButton(
                                onClick = {
                                    DriveHaptics.tap(view)
                                    showEmojiPickerForInput = true
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.EmojiEmotions,
                                    contentDescription = "Emoji",
                                    tint = ChatTextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (inputText.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(ChatAccentWhite)
                                    .clickable {
                                        DriveHaptics.tap(view)
                                        sendMessage()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Send,
                                    contentDescription = "Send",
                                    tint = ChatBg,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(ChatSurface)
                                    .border(1.dp, ChatBorder, CircleShape)
                                    .clickable {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) startVnRecordingInternal()
                                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Mic,
                                    contentDescription = "Voice note",
                                    tint = ChatTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatHeader)
                        .navigationBarsPadding()
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Only admins/owners can send messages here",
                        color = ChatTextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    // Long-press action sheet (Reactions + Reply / Edit / Pin / Delete)
    actionTarget?.let { msg ->
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            containerColor = ChatHeader,
            titleContentColor = ChatTextPrimary,
            textContentColor = ChatTextPrimary,
            shape = RoundedCornerShape(22.dp),
            title = { Text(resolveSenderName(msg.senderId, msg.senderName), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Quick emoji reaction bar + '+' button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickReactionEmojis.forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 20.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        DriveHaptics.tap(view)
                                        toggleReaction(msg, emoji)
                                        actionTarget = null
                                    }
                                    .padding(6.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(ChatSurface)
                                .clickable {
                                    actionTarget = null
                                    showEmojiPickerForMessage = msg
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "More emoji", tint = ChatTextPrimary, modifier = Modifier.size(18.dp))
                        }
                    }

                    TextButton(
                        onClick = {
                            replyTarget = msg
                            editingTarget = null
                            actionTarget = null
                            scope.launch {
                                runCatching { inputFocusRequester.requestFocus() }
                                keyboardController?.show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reply", color = ChatTextPrimary)
                    }
                    if (msg.senderId == currentUserId) {
                        TextButton(
                            onClick = {
                                editingTarget = msg
                                replyTarget = null
                                inputText = msg.text
                                actionTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = ChatTextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit message", color = ChatTextPrimary)
                        }
                    }
                    if (isAdminOrOwner) {
                        TextButton(
                            onClick = {
                                togglePin(msg)
                                actionTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, tint = ChatTextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (msg.pinned) "Unpin message" else "Pin message", color = ChatTextPrimary)
                        }
                    }
                    if (msg.senderId == currentUserId || isAdminOrOwner) {
                        TextButton(
                            onClick = {
                                DriveHaptics.tap(view)
                                deleteConfirmTarget = msg
                                actionTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = ChatDanger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete message", color = ChatDanger)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionTarget = null }) { Text(AppI18n.tr("close"), color = ChatTextMuted) }
            }
        )
    }

    // Built-in Emoji Grid + Search picker (for both reactions and message bar)
    if (showEmojiPickerForMessage != null || showEmojiPickerForInput) {
        var emojiQuery by remember { mutableStateOf("") }
        val filteredEmojis = remember(emojiQuery) {
            val q = emojiQuery.trim().lowercase()
            if (q.isEmpty()) FullEmojiCatalog
            else FullEmojiCatalog.filter { it.keywords.contains(q) || it.emoji.contains(q) }
        }
        AlertDialog(
            onDismissRequest = {
                showEmojiPickerForMessage = null
                showEmojiPickerForInput = false
            },
            containerColor = ChatHeader,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = if (showEmojiPickerForMessage != null) "Choose reaction" else "Emoji",
                    color = ChatTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = emojiQuery,
                        onValueChange = { emojiQuery = it },
                        placeholder = { Text("Search emoji...", color = ChatTextMuted, fontSize = 13.sp) },
                        singleLine = true,
                        colors = chatDarkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (filteredEmojis.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No emoji found", color = ChatTextMuted, fontSize = 13.sp)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(6),
                            modifier = Modifier.fillMaxWidth().height(230.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(filteredEmojis, key = { it.emoji }) { entry ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            DriveHaptics.tap(view)
                                            val reactMsg = showEmojiPickerForMessage
                                            if (reactMsg != null) {
                                                toggleReaction(reactMsg, entry.emoji)
                                                showEmojiPickerForMessage = null
                                            } else {
                                                inputText += entry.emoji
                                                showEmojiPickerForInput = false
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(entry.emoji, fontSize = 22.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showEmojiPickerForMessage = null
                    showEmojiPickerForInput = false
                }) {
                    Text(AppI18n.tr("close"), color = ChatTextMuted)
                }
            }
        )
    }

    // Pinned messages dialog (Discord style)
    if (showPinnedDialog) {
        AlertDialog(
            onDismissRequest = { showPinnedDialog = false },
            containerColor = ChatHeader,
            title = { Text("Pinned Messages (${pinnedMessages.size})", color = ChatTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                if (pinnedMessages.isEmpty()) {
                    Text("No pinned messages yet.", color = ChatTextMuted, fontSize = 13.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pinnedMessages.forEach { pm ->
                            Surface(
                                color = ChatSurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showPinnedDialog = false
                                        val idx = messages.indexOfFirst { it.id == pm.id }
                                        if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(resolveSenderName(pm.senderId, pm.senderName), color = ChatTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(2.dp))
                                    Text(pm.text, color = ChatTextMuted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPinnedDialog = false }) { Text(AppI18n.tr("close"), color = ChatAccentWhite) }
            }
        )
    }

    // Discord-mobile-style User Profile Card Dialog
    profileCardTarget?.let { (uid, fallbackName, extra) ->
        DriveUserProfileCardDialog(
            userId = uid,
            fallbackName = fallbackName,
            fallbackUsername = extra.first,
            fallbackPhotoPath = extra.second,
            sharedChatId = sharedChatId,
            telegramClient = telegramClient,
            onDismiss = { profileCardTarget = null }
        )
    }

    // Admin Chat Mode Settings Dialog
    if (showSettingsDialog && isAdminOrOwner) {
        val modes = listOf(
            "ACTIVE" to AppI18n.tr("chat_mode_active"),
            "READ_ONLY" to AppI18n.tr("chat_mode_readonly"),
            "HIDDEN" to AppI18n.tr("chat_mode_hidden")
        )
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = ChatHeader,
            title = { Text(AppI18n.tr("chat_settings"), color = ChatTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    modes.forEach { (code, label) ->
                        val selected = currentMode == code
                        Surface(
                            color = if (selected) Color(0xFF282832) else ChatSurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (selected) ChatAccentWhite else ChatBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    currentMode = code
                                    onUpdateChatMode(code)
                                    showSettingsDialog = false
                                    Toast.makeText(context, "Chat mode updated", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Text(
                                text = label,
                                color = ChatTextPrimary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) { Text(AppI18n.tr("close"), color = ChatTextMuted) }
            }
        )
    }

    // Confirmation Dialog for deleting a chat message
    deleteConfirmTarget?.let { targetMsg ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            containerColor = ChatHeader,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Delete message?", color = ChatTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "This message will be permanently deleted for everyone in this chat.",
                    color = ChatTextMuted,
                    fontSize = 13.sp
                )
            },
            dismissButton = {
                TextButton(onClick = {
                    DriveHaptics.tap(view)
                    deleteConfirmTarget = null
                }) { Text("Cancel", color = ChatTextMuted) }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ChatDanger, contentColor = Color.White),
                    onClick = {
                        DriveHaptics.select(view)
                        deleteMessage(targetMsg)
                        deleteConfirmTarget = null
                    }
                ) { Text("Delete") }
            }
        )
    }

    // Per-room Notification Settings Dialog (accessible to all users)
    if (showNotifSettingsDialog) {
        val notifOptions = listOf(
            DriveChatNotifPrefs.MODE_ALL to ("All messages" to "Notify for every new message in #${target.name}"),
            DriveChatNotifPrefs.MODE_MENTIONS to ("Mentions & Replies" to "Notify for @you, replies to your messages, and @everyone"),
            DriveChatNotifPrefs.MODE_EVERYONE to ("Only @everyone" to "Only notify when someone mentions @everyone or @all"),
            DriveChatNotifPrefs.MODE_NONE to ("Muted" to "No notifications from this chat")
        )
        AlertDialog(
            onDismissRequest = { showNotifSettingsDialog = false },
            containerColor = ChatHeader,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Notifications • #${target.name}", color = ChatTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    notifOptions.forEach { (code, pair) ->
                        val (title, subtitle) = pair
                        val selected = notifMode == code
                        Surface(
                            color = if (selected) Color(0xFF282832) else ChatSurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (selected) ChatAccentWhite else ChatBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    DriveHaptics.tap(view)
                                    notifMode = code
                                    DriveChatNotifPrefs.setMode(context, roomKey, code)
                                    showNotifSettingsDialog = false
                                    Toast.makeText(context, "Notifications: $title", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(text = title, color = ChatTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(text = subtitle, color = ChatTextMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    DriveHaptics.tap(view)
                    showNotifSettingsDialog = false
                }) { Text(AppI18n.tr("close"), color = ChatTextMuted) }
            }
        )
    }
}

@Composable
private fun ChatAvatar(name: String, photoPath: String?) {
    val bmp = remember(photoPath) {
        if (!photoPath.isNullOrBlank() && File(photoPath).exists()) {
            runCatching { BitmapFactory.decodeFile(photoPath) }.getOrNull()
        } else null
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0xFF26262E))
            .border(1.dp, Color(0xFF3A3A44), CircleShape),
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
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "?",
                color = ChatTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TypingIndicatorBar(label: String) {
    val transition = rememberInfiniteTransition(label = "typingDots")
    val dot1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "d1"
    )
    val dot2 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550, delayMillis = 150, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "d2"
    )
    val dot3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550, delayMillis = 300, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "d3"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ChatBg)
            .padding(horizontal = 16.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(dot1, dot2, dot3).forEach { alpha ->
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(ChatTextPrimary.copy(alpha = alpha))
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = ChatTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
