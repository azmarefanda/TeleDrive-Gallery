package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.domain.model.Country
import com.drdisagree.teledrive.domain.model.LinkMetadata
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** No TDLib types cross this boundary. */
interface TelegramClient {

    val authState: StateFlow<TelegramAuthState>

    val sessionRevoked: Flow<Unit>
    val connectionState: StateFlow<TelegramConnectionState>

    /** Safe to call repeatedly. */
    suspend fun start(credentials: TelegramCredentials)

    /** Scanning every chat is skipped once a name search finds all of [knownChatIds]. */
    suspend fun listStorageChannels(knownChatIds: List<Long> = emptyList()): List<StorageChannel>

    suspend fun createStorageChannel(label: String): StorageChannel

    /** Replaces a message's document in place, keeping its id and manifest. */
    suspend fun editDocument(
        chatId: Long,
        messageId: Long,
        localPath: String,
        caption: String
    ): RemoteDocument

    /** Link metadata fetched by Telegram, so the device never calls the site. */
    suspend fun linkPreview(url: String, withImage: Boolean): LinkMetadata?

    suspend fun renameStorageChannel(chatId: Long, label: String): String

    /** Deletes the channel and everything in it, for every member. */
    suspend fun deleteStorageChannel(chatId: Long)

    /** True when the chat is reachable, false when gone, null when unclear. */
    suspend fun chatExists(chatId: Long): Boolean?

    /**
     * Null when the channel has no picture; failures throw so callers can tell that apart from
     * unreachable.
     */
    suspend fun fetchChannelPhoto(chatId: Long): String?

    suspend fun setChannelPhoto(chatId: Long, path: String?): String?

    suspend fun countries(): List<Country>

    suspend fun detectedCountryCode(): String?

    suspend fun submitPhoneNumber(phoneNumber: String)

    suspend fun requestQrCodeAuthentication()

    /** TDLib offers no way back from QR login, so the client is closed and started again. */
    suspend fun restartAuthentication()

    suspend fun submitEmailAddress(email: String)

    suspend fun submitEmailCode(code: String)

    suspend fun submitCode(code: String)

    suspend fun submitPassword(password: String)

    suspend fun resendCode()

    suspend fun logout()

    suspend fun getCurrentUser(): TelegramUser

    suspend fun getLimits(): TelegramLimits

    suspend fun applyProxy(proxy: TelegramProxy?)

    suspend fun testProxy(proxy: TelegramProxy)

    suspend fun reconnect()

    /**
     * Finds the channel again by its marker after a local wipe, creating one only when none exists.
     */
    suspend fun ensureStorageChat(knownChatId: Long?): Long

    /** Cancelling the collection aborts the upload and deletes the pending message. When [topicId] is non-zero, uploads into that Forum Topic instead of the chat's General topic. */
    fun uploadDocument(
        chatId: Long,
        localPath: String,
        fileName: String,
        mimeType: String,
        caption: String,
        thumbnailPath: String? = null,
        topicId: Long = 0L
    ): Flow<TelegramUploadEvent>

    /** Telegram stores one copy server side, so this costs no upload bandwidth. */
    suspend fun copyDocument(
        chatId: Long,
        remoteFileId: String,
        fileName: String,
        mimeType: String,
        caption: String
    ): RemoteDocument

    /** Cancelling the collection cancels the download. */
    fun downloadDocument(remoteFileId: String): Flow<TelegramDownloadEvent>

    /** Telegram's own generated preview, for files with no local copy; null when there is none. */
    suspend fun fetchThumbnail(chatId: Long, messageId: Long): ByteArray?

    suspend fun resolveFile(remoteFileId: String): TelegramFileInfo

    suspend fun getFileInfo(fileId: Int): TelegramFileInfo

    /** Non-blocking; re-targets a download already in progress. */
    suspend fun requestFileRange(fileId: Int, offset: Long, limit: Long)

    suspend fun readFilePart(fileId: Int, offset: Long, count: Long): ByteArray

    suspend fun cancelFileDownload(fileId: Int)

    fun claimFile(fileId: Int) = Unit

    fun releaseFile(fileId: Int) = Unit

    fun isFileClaimed(fileId: Int): Boolean = false

    fun fileClaimCount(fileId: Int): Long = 0

    suspend fun clearDownloadedFiles()

    suspend fun deleteLocalCopy(remoteFileId: String)

    fun fileUpdates(fileId: Int): Flow<TelegramFileInfo>

    suspend fun fetchDocuments(chatId: Long, fromMessageId: Long, limit: Int): RemoteDocumentPage

    suspend fun getDocument(chatId: Long, messageId: Long): RemoteDocument?

    suspend fun editCaption(chatId: Long, messageId: Long, caption: String)

    suspend fun deleteMessages(chatId: Long, messageIds: List<Long>)

    /**
     * Leaves out this session's own sends, edits and deletions, unsent messages and cache-only
     * deletions.
     */
    fun messageChanges(chatId: Long): Flow<MessageChange>

    /** Telegram only pushes a channel's changes reliably while it is open. */
    suspend fun openChat(chatId: Long)

    suspend fun closeChat(chatId: Long)

    /** Creates a real Telegram invite link for a shared channel. */
    suspend fun createChatInviteLink(chatId: Long, name: String = "TeleDrive Shared"): String? = null

    /** Searches a Telegram @username and adds that user to a shared channel. */
    suspend fun addMemberByUsername(chatId: Long, username: String): Result<Long> =
        Result.failure(UnsupportedOperationException("Adding members is not supported on this platform"))

    /** Lists members of a shared channel with their username and optional small profile photo path. */
    suspend fun getChannelMembers(chatId: Long): List<SharedMemberInfo> = emptyList()

    /** Removes (kicks) a member from a shared channel. */
    suspend fun removeMember(chatId: Long, userId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException("Removing members is not supported on this platform"))

    /** Lists joined TeleDrive Shared channels, including ones where this user is not the creator. */
    suspend fun listJoinedSharedChannels(knownChatIds: List<Long> = emptyList()): List<StorageChannel> =
        listStorageChannels(knownChatIds)

    /** Bans a member from a shared channel so they cannot rejoin even with an invite link. */
    suspend fun banMember(chatId: Long, userId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException("Banning members is not supported on this platform"))

    /** Updates a member's real Telegram channel rights (upload/edit/delete/invite/promote). */
    suspend fun updateMemberRights(
        chatId: Long,
        userId: Long,
        canPost: Boolean,
        canEdit: Boolean,
        canDelete: Boolean,
        canInvite: Boolean,
        canPromote: Boolean
    ): Result<Unit> =
        Result.failure(UnsupportedOperationException("Updating member rights is not supported on this platform"))

    /** Sends a plain text chat message directly to a Telegram shared channel/group. */
    suspend fun sendTextMessage(chatId: Long, text: String): Result<Long> =
        Result.failure(UnsupportedOperationException("Text messages are not supported on this platform"))

    /** Edits a plain text chat message in place. */
    suspend fun editTextMessage(chatId: Long, messageId: Long, text: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Editing text messages is not supported on this platform"))

    /** Fetches recent plain text chat messages from a Telegram shared channel/group. */
    suspend fun fetchTextMessages(chatId: Long, fromMessageId: Long = 0L, limit: Int = 80): List<TelegramTextMessage> =
        emptyList()

    /**
     * One sequential history page (newest -> oldest) holding BOTH plain text messages and
     * documents/voice notes, so chat pagination needs a single round-trip and a single cursor.
     *
     * [ChatHistoryPage.nextFromMessageId] is the id of the oldest RAW message scanned (even when it
     * mapped to neither text nor document) and is 0 only when Telegram has no older messages.
     * The default implementation falls back to the two legacy calls.
     */
    suspend fun fetchChatHistoryPage(chatId: Long, fromMessageId: Long, limit: Int): ChatHistoryPage =
        coroutineScope {
            val textJob = async { runCatching { fetchTextMessages(chatId, fromMessageId, limit) }.getOrNull() }
            val docJob = async { runCatching { fetchDocuments(chatId, fromMessageId, limit) }.getOrNull() }
            val texts = textJob.await().orEmpty()
            val docPage = docJob.await()
            val docs = docPage?.documents.orEmpty()
            val oldest = (texts.map { it.messageId } + docs.map { it.messageId })
                .filter { it > 0L }
                .minOrNull() ?: 0L
            val next = docPage?.nextFromMessageId?.takeIf { it > 0L } ?: oldest
            ChatHistoryPage(
                texts = texts,
                documents = docs,
                nextFromMessageId = next,
                rawCount = texts.size + docs.size
            )
        }

    /** Emits a Telegram typing indicator in the chat (best-effort). */
    suspend fun sendTypingAction(chatId: Long) = Unit

    /** Cancels an active Telegram typing indicator in the chat (best-effort). */
    suspend fun sendStopTypingAction(chatId: Long) = Unit

    /** Realtime stream of (userId, isTyping) in the chat. */
    fun typingUpdates(chatId: Long): Flow<Pair<Long, Boolean>> = kotlinx.coroutines.flow.emptyFlow()

    /** Creates a new Telegram Supergroup with Topics (Forum) enabled for Shared Drive. */
    suspend fun createSharedForumSupergroup(label: String): StorageChannel

    /** Creates a Forum Topic inside a Supergroup and returns its topic/thread ID (0 on failure). */
    suspend fun createForumTopic(chatId: Long, name: String): Long = 0L

    /** Renames an existing Forum Topic inside a Supergroup. */
    suspend fun editForumTopic(chatId: Long, messageThreadId: Long, name: String): Boolean = false

    /** Returns true only if chatId is a Supergroup with Forum Topics enabled (not a broadcast channel). */
    suspend fun isForumSupergroup(chatId: Long): Boolean = false

    /** Sends a plain text message inside a Forum Topic (or General when topicId == 0L). */
    suspend fun sendTextMessageInTopic(chatId: Long, topicId: Long, text: String): Result<Long> =
        sendTextMessage(chatId, text)

    /** Emits a typing action inside a Forum Topic (or General when topicId == 0L). */
    suspend fun sendTypingActionInTopic(chatId: Long, topicId: Long) = sendTypingAction(chatId)

    /** Stops a typing action inside a Forum Topic (or General when topicId == 0L). */
    suspend fun sendStopTypingActionInTopic(chatId: Long, topicId: Long) = sendStopTypingAction(chatId)
}

data class ChatHistoryPage(
    val texts: List<TelegramTextMessage>,
    val documents: List<RemoteDocument>,
    /** Cursor for the next (older) page; 0 when Telegram has nothing older. */
    val nextFromMessageId: Long,
    /** Raw messages scanned for this page, including ones that mapped to nothing. */
    val rawCount: Int = 0
)

data class TelegramTextMessage(
    val messageId: Long,
    val senderId: Long,
    val text: String,
    val timestampMs: Long,
    val isEdited: Boolean = false
)

data class SharedMemberInfo(
    val userId: Long,
    val username: String?,
    val displayName: String,
    val photoPath: String? = null,
    val isCreator: Boolean = false,
    val isAdmin: Boolean = false,
    val canPostMessages: Boolean = false,
    val canEditMessages: Boolean = false,
    val canDeleteMessages: Boolean = false,
    val canInviteUsers: Boolean = false,
    val canPromoteMembers: Boolean = false
)
