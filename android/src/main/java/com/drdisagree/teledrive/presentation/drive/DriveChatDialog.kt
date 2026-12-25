package com.drdisagree.teledrive.presentation.drive

import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drdisagree.teledrive.core.telegram.SharedMemberInfo
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

private val ChatBg = Color(0xFF0B0B0E)
private val ChatHeader = Color(0xFF121216)
private val ChatSurface = Color(0xFF18181E)
private val ChatBorder = Color(0xFF272730)
private val ChatTextPrimary = Color(0xFFF5F5F7)
private val ChatTextMuted = Color(0xFF8E8E98)
private val ChatAccentWhite = Color(0xFFFFFFFF)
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

    suspend fun syncPull(
        context: Context,
        telegramClient: TelegramClient?,
        chatId: Long?,
        target: DriveEntry
    ): List<DriveChatMessage> {
        val key = roomKey(target)
        val local = loadLocal(context, key)
        if (telegramClient == null || chatId == null || chatId == 0L) return local
        return withContext(Dispatchers.IO) {
            runCatching {
                val tag = tagFor(target)
                val targetName = fileNameFor(target)
                val page = telegramClient.fetchDocuments(chatId, 0L, 60)
                val doc = page.documents.firstOrNull {
                    it.caption.trim().startsWith(tag) || it.fileName == targetName
                } ?: return@withContext local
                var downloadedPath: String? = null
                telegramClient.downloadDocument(doc.remoteFileId).collect { ev ->
                    if (ev is TelegramDownloadEvent.Completed) {
                        downloadedPath = ev.localPath
                    }
                }
                val path = downloadedPath ?: return@withContext local
                val remoteText = File(path).readText()
                val remote = decodeMessages(remoteText)
                saveLocal(context, key, remote)
                remote
            }.getOrDefault(local)
        }
    }

    suspend fun syncPush(
        context: Context,
        telegramClient: TelegramClient?,
        chatId: Long?,
        target: DriveEntry,
        messages: List<DriveChatMessage>
    ) {
        val key = roomKey(target)
        saveLocal(context, key, messages)
        if (telegramClient == null || chatId == null || chatId == 0L) return
        withContext(Dispatchers.IO) {
            runCatching {
                val tag = tagFor(target)
                val targetName = fileNameFor(target)
                val tmp = File(context.cacheDir, targetName)
                tmp.writeText(encodeMessages(messages))
                val page = telegramClient.fetchDocuments(chatId, 0L, 60)
                val existing = page.documents.firstOrNull {
                    it.caption.trim().startsWith(tag) || it.fileName == targetName
                }
                if (existing != null) {
                    telegramClient.editDocument(chatId, existing.messageId, tmp.absolutePath, tag)
                } else {
                    telegramClient.uploadDocument(
                        chatId = chatId,
                        localPath = tmp.absolutePath,
                        fileName = targetName,
                        mimeType = "application/json",
                        caption = tag
                    ).collect { ev ->
                        if (ev is TelegramUploadEvent.Completed) {
                            // Uploaded successfully
                        }
                    }
                }
            }
        }
    }
}

private fun formatChatTime(ts: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }
    return sdf.format(Date(ts))
}

@OptIn(ExperimentalFoundationApi::class)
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
    val roomKey = remember(target.id) { DriveChatStorage.roomKey(target) }
    val listState = rememberLazyListState()

    var messages by remember(roomKey) { mutableStateOf(DriveChatStorage.loadLocal(context, roomKey)) }
    var membersMap by remember(sharedChatId) { mutableStateOf<Map<Long, SharedMemberInfo>>(emptyMap()) }
    var profilesMap by remember(sharedChatId) { mutableStateOf<Map<Long, DriveUserProfile>>(emptyMap()) }

    fun resolveSenderName(senderId: Long, storedName: String): String {
        val profNick = profilesMap[senderId]?.nickname?.trim().orEmpty()
        if (profNick.isNotBlank()) return profNick
        val memberDisplay = membersMap[senderId]?.displayName?.trim().orEmpty()
        if (memberDisplay.isNotBlank()) return memberDisplay
        val cleanStored = storedName.trim()
        if (cleanStored.isNotBlank() && cleanStored != "Me") return cleanStored
        return "Member"
    }
    var inputText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<DriveChatMessage?>(null) }
    var editingTarget by remember { mutableStateOf<DriveChatMessage?>(null) }
    var actionTarget by remember { mutableStateOf<DriveChatMessage?>(null) }
    var showCustomEmojiDialog by remember { mutableStateOf<DriveChatMessage?>(null) }
    var showPinnedDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var profileCardTarget by remember { mutableStateOf<Triple<Long, String, Pair<String?, String?>>?>(null) }
    var isSyncing by remember { mutableStateOf(false) }
    var currentMode by remember(target.id, target.chatMode) { mutableStateOf(target.chatMode) }

    val canSend = isAdminOrOwner || currentMode == "ACTIVE"
    var typingUsers by remember(roomKey) { mutableStateOf<List<String>>(emptyList()) }
    var lastTypingPing by remember(roomKey) { mutableStateOf(0L) }
    val pinnedMessages = remember(messages) { messages.filter { it.pinned } }
    var activePinOffset by remember(roomKey) { mutableStateOf(0) }

    // Periodic typing indicator poll (lightweight caption read)
    LaunchedEffect(roomKey, sharedChatId) {
        while (true) {
            delay(2800L)
            typingUsers = DriveChatStorage.syncTypingPull(telegramClient, sharedChatId, target, currentUserId)
        }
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
        messages = DriveChatStorage.syncPull(context, telegramClient, sharedChatId, target)
        val initialSenderIds = (messages.map { it.senderId } + currentUserId).filter { it != 0L }.distinct()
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
        }
        DriveChatStorage.markRead(context, roomKey)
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
                replyToText = replyTarget?.text?.take(90)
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
            DriveChatStorage.syncPush(context, telegramClient, sharedChatId, target, nextList)
        }
    }

    fun toggleReaction(msg: DriveChatMessage, emoji: String) {
        val clean = emoji.trim()
        if (clean.isEmpty()) return
        val nextList = messages.map { m ->
            if (m.id != msg.id) m
            else {
                val curUsers = m.reactions[clean].orEmpty()
                val updatedUsers = if (currentUserId in curUsers) curUsers - currentUserId else curUsers + currentUserId
                val updatedMap = m.reactions.toMutableMap()
                if (updatedUsers.isEmpty()) updatedMap.remove(clean) else updatedMap[clean] = updatedUsers
                m.copy(reactions = updatedMap)
            }
        }
        messages = nextList
        scope.launch { DriveChatStorage.syncPush(context, telegramClient, sharedChatId, target, nextList) }
    }

    fun togglePin(msg: DriveChatMessage) {
        val nextList = messages.map { if (it.id == msg.id) it.copy(pinned = !it.pinned) else it }
        messages = nextList
        scope.launch { DriveChatStorage.syncPush(context, telegramClient, sharedChatId, target, nextList) }
    }

    fun deleteMessage(msg: DriveChatMessage) {
        val nextList = messages.filterNot { it.id == msg.id }
        messages = nextList
        scope.launch { DriveChatStorage.syncPush(context, telegramClient, sharedChatId, target, nextList) }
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
                            currentMode == "READ_ONLY" -> "Read-only · Admins only"
                            currentMode == "HIDDEN" -> "Hidden from members"
                            target.isFolder -> "Folder chat"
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
                            messages = DriveChatStorage.syncPull(context, telegramClient, sharedChatId, target)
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
                if (messages.isEmpty()) {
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
                        itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                            val prev = messages.getOrNull(index - 1)
                            val grouped = prev != null &&
                                prev.senderId == msg.senderId &&
                                (msg.timestamp - prev.timestamp) < 120_000L &&
                                msg.replyToId == null
                            val memberInfo = membersMap[msg.senderId]
                            val avatarPath = memberInfo?.photoPath

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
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
                                        Text(
                                            text = "${msg.replyToSender ?: "Member"}: ",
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
                    Text(
                        text = if (editingTarget != null) "Editing message" else "Replying to ${replyTarget?.senderName}",
                        color = ChatTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            replyTarget = null
                            editingTarget = null
                            inputText = ""
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = ChatTextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // @mention autocomplete popup
            val activeMentionMatch = remember(inputText) {
                Regex("(?:^|\\s)@([\\w.]*)$").find(inputText)
            }
            val mentionQuery = activeMentionMatch?.groupValues?.getOrNull(1)
            val mentionCandidates = remember(mentionQuery, membersMap, currentUserId, currentUserName) {
                if (mentionQuery == null || !canSend) emptyList()
                else {
                    val q = mentionQuery.lowercase()
                    val list = membersMap.values.filter { m ->
                        val handle = m.username.orEmpty().lowercase()
                        val disp = m.displayName.lowercase()
                        q.isEmpty() || handle.contains(q) || disp.contains(q)
                    }
                    list.take(6)
                }
            }
            if (mentionCandidates.isNotEmpty() && activeMentionMatch != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatSurface)
                        .border(1.dp, ChatBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                        .padding(vertical = 4.dp)
                ) {
                    mentionCandidates.forEach { member ->
                        val tagText = if (!member.username.isNullOrBlank()) "@${member.username}" else "@${member.displayName.replace(" ", "")}"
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
                            ChatAvatar(name = member.displayName, photoPath = member.photoPath)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = member.displayName,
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

            // Input bar
            if (canSend) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatHeader)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(ChatSurface)
                            .border(1.dp, ChatBorder, RoundedCornerShape(22.dp))
                            .padding(horizontal = 16.dp, vertical = 11.dp)
                    ) {
                        if (inputText.isEmpty()) {
                            Text("Message #${target.name}", color = ChatTextMuted, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { newVal ->
                                inputText = newVal
                                val now = System.currentTimeMillis()
                                if (newVal.isNotBlank() && canSend && now - lastTypingPing > 3500L) {
                                    lastTypingPing = now
                                    scope.launch {
                                        DriveChatStorage.broadcastTyping(
                                            telegramClient = telegramClient,
                                            chatId = sharedChatId,
                                            target = target,
                                            userId = currentUserId,
                                            userName = currentUserName.ifBlank { "Member" }
                                        )
                                    }
                                }
                            },
                            textStyle = TextStyle(color = ChatTextPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(ChatAccentWhite),
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (inputText.isNotBlank()) ChatAccentWhite else ChatSurface)
                            .clickable(enabled = inputText.isNotBlank()) {
                                DriveHaptics.tap(view)
                                sendMessage()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Send,
                            contentDescription = "Send",
                            tint = if (inputText.isNotBlank()) ChatBg else ChatTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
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
                                    showCustomEmojiDialog = msg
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
                                deleteMessage(msg)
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
                TextButton(onClick = { actionTarget = null }) { Text("Close", color = ChatTextMuted) }
            }
        )
    }

    // Custom Emoji reaction dialog
    showCustomEmojiDialog?.let { msg ->
        var customEmoji by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustomEmojiDialog = null },
            containerColor = ChatHeader,
            title = { Text("Add reaction", color = ChatTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = customEmoji,
                    onValueChange = { if (it.length <= 4) customEmoji = it },
                    placeholder = { Text("Type any emoji", color = ChatTextMuted) },
                    singleLine = true,
                    colors = chatDarkTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { showCustomEmojiDialog = null }) { Text("Cancel", color = ChatTextMuted) }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ChatAccentWhite, contentColor = ChatBg),
                    onClick = {
                        if (customEmoji.isNotBlank()) toggleReaction(msg, customEmoji)
                        showCustomEmojiDialog = null
                    }
                ) { Text("React") }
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
                TextButton(onClick = { showPinnedDialog = false }) { Text("Close", color = ChatAccentWhite) }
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
    if (showSettingsDialog) {
        val modes = listOf(
            "ACTIVE" to "Active — Everyone can chat",
            "READ_ONLY" to "Read-only — Admins/Owners only",
            "HIDDEN" to "Hidden — Hide chat button from members"
        )
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = ChatHeader,
            title = { Text("Chat Settings", color = ChatTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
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
                TextButton(onClick = { showSettingsDialog = false }) { Text("Close", color = ChatTextMuted) }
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
