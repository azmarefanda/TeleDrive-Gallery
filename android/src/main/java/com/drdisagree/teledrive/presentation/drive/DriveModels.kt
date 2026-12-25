package com.drdisagree.teledrive.presentation.drive

import java.util.UUID

enum class DriveChannelType {
    PRIVATE,
    SHARED
}

enum class DriveViewMode {
    LIST,
    GRID
}

enum class DriveSortField {
    NAME,
    DATE_MODIFIED,
    SIZE,
    TYPE
}

enum class DriveTypeFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCS("Docs")
}

enum class DriveItemKind {
    FOLDER,
    IMAGE,
    VIDEO,
    AUDIO,
    DOCUMENT,
    ARCHIVE,
    APK,
    OTHER
}

data class DriveMember(
    val userId: Long,
    val displayName: String,
    val username: String? = null,
    val isAdmin: Boolean = false
)

data class DriveEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val parentId: String? = null,
    val channelType: DriveChannelType = DriveChannelType.PRIVATE,
    val channelCode: String = "p",
    val kind: DriveItemKind = DriveItemKind.DOCUMENT,
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val localUri: String? = null,
    val cloudFileId: String? = null,
    val telegramMessageId: Long? = null,
    val isCloudSynced: Boolean = false,
    val isUploading: Boolean = false,
    val uploaderUserId: Long = 0L,
    val uploaderName: String = "Me",
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val isStarred: Boolean = false,
    val isPinned: Boolean = false,
    val coverUri: String? = null,
    val coverMessageId: Long? = null,
    val coverChatId: Long? = null,
    val membersCanChangeCover: Boolean = true,
    val isShared: Boolean = false,
    val sharedMemberIds: Set<Long> = emptySet(),
    val memberRoles: Map<Long, String> = emptyMap(),
    val memberRenameRights: Map<Long, Boolean> = emptyMap(),
    val sharedChatId: Long? = null,
    val mirroredToShared: Boolean = false,
    val inviteLink: String? = null,
    val trashedAt: Long? = null,
    val originalParentId: String? = null,
    val chatMode: String = "ACTIVE",
    val forumTopicId: Long = 0L,
    val memberProfiles: Map<Long, String> = emptyMap()
) {
    val isFolder: Boolean get() = kind == DriveItemKind.FOLDER
    val isTrashed: Boolean get() = trashedAt != null

    fun daysLeftInTrash(now: Long = System.currentTimeMillis()): Int {
        val trashed = trashedAt ?: return 0
        val elapsedMs = (now - trashed).coerceAtLeast(0L)
        val thirtyDaysMs = TRASH_RETENTION_DAYS * 24L * 60L * 60L * 1000L
        val remainingMs = (thirtyDaysMs - elapsedMs).coerceAtLeast(0L)
        return ((remainingMs + 86_399_999L) / 86_400_000L).toInt()
    }

    fun canDelete(currentUserId: Long, isCurrentUserAdmin: Boolean): Boolean {
        if (channelType == DriveChannelType.PRIVATE) return true
        return isCurrentUserAdmin || uploaderUserId == currentUserId
    }

    fun canRename(): Boolean = true

    fun canChangeCoverBy(currentUserId: Long, isChannelCreator: Boolean = false): Boolean {
        if (channelType == DriveChannelType.PRIVATE) return true
        if (isChannelCreator || uploaderUserId == currentUserId) return true
        val role = memberRoles[currentUserId]
        if (role == "OWNER" || role == "ADMIN") return true
        return membersCanChangeCover
    }

    fun canRenameBy(currentUserId: Long, folder: DriveEntry?): Boolean {
        if (channelType == DriveChannelType.PRIVATE) return true
        if (uploaderUserId == currentUserId) return true
        val targetFolder = if (isFolder) this else folder
        if (targetFolder == null) return true
        if (targetFolder.uploaderUserId == currentUserId) return true
        val role = targetFolder.memberRoles[currentUserId]
        if (role == "OWNER" || role == "ADMIN") return true
        return targetFolder.memberRenameRights[currentUserId] == true
    }

    fun roleRank(userId: Long, isChannelCreator: Boolean = false): Int {
        if (isChannelCreator || uploaderUserId == userId) return 3
        return when (memberRoles[userId]) {
            "OWNER" -> 3
            "ADMIN" -> 2
            "EDITOR" -> 1
            "VIEWER" -> 0
            else -> 0
        }
    }

    fun canMoveInto(targetParentId: String?, targetFolder: DriveEntry?): Boolean {
        if (channelType == DriveChannelType.SHARED) {
            if (targetParentId == null) return false
            return targetFolder != null && targetFolder.channelType == DriveChannelType.SHARED
        }
        return true
    }

    companion object {
        const val TRASH_RETENTION_DAYS = 30L
        const val CODE_PRIVATE = "p"
        const val CODE_SHARED = "s"

        fun inferKind(name: String, mimeType: String?): DriveItemKind {
            val lower = name.lowercase()
            val mime = mimeType.orEmpty().lowercase()
            return when {
                mime.startsWith("image/") || lower.endsWithAny(".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic") -> DriveItemKind.IMAGE
                mime.startsWith("video/") || lower.endsWithAny(".mp4", ".mkv", ".mov", ".webm", ".avi", ".m4v", ".3gp", ".flv", ".ts") -> DriveItemKind.VIDEO
                mime.startsWith("audio/") || lower.endsWithAny(".mp3", ".m4a", ".wav", ".ogg", ".flac", ".aac", ".opus", ".wma") -> DriveItemKind.AUDIO
                lower.endsWithAny(".zip", ".rar", ".7z", ".tar", ".gz") -> DriveItemKind.ARCHIVE
                lower.endsWith(".apk") || mime == "application/vnd.android.package-archive" -> DriveItemKind.APK
                mime.startsWith("text/") || lower.endsWithAny(".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".txt", ".md", ".csv", ".json") -> DriveItemKind.DOCUMENT
                else -> DriveItemKind.OTHER
            }
        }

        private fun String.endsWithAny(vararg suffixes: String): Boolean =
            suffixes.any { this.endsWith(it) }
    }
}

data class DriveUiState(
    val entries: List<DriveEntry> = emptyList(),
    val currentFolderId: String? = null,
    val showingTrash: Boolean = false,
    val filterChannel: DriveChannelType? = null,
    val searchQuery: String = "",
    val viewMode: DriveViewMode = DriveViewMode.GRID,
    val sortField: DriveSortField = DriveSortField.NAME,
    val sortAscending: Boolean = true,
    val selectedIds: Set<String> = emptySet(),
    val currentUserId: Long = 1001L,
    val isCurrentUserAdmin: Boolean = true,
    val knownFriends: List<DriveMember> = emptyList()
)

data class DriveChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val roomId: String,
    val senderId: Long,
    val senderName: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val edited: Boolean = false,
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyToText: String? = null,
    val pinned: Boolean = false,
    val reactions: Map<String, List<Long>> = emptyMap(),
    val audioRemoteFileId: String? = null,
    val audioLocalPath: String? = null,
    val audioDurationSec: Int = 0,
    val isPending: Boolean = false,
    val sendError: String? = null
) {
    val isVoiceNote: Boolean
        get() = !audioRemoteFileId.isNullOrBlank() || !audioLocalPath.isNullOrBlank() || audioDurationSec > 0
}

data class DriveProfileMediaItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mimeType: String = "image/jpeg",
    val localPath: String? = null,
    val cloudFileId: String? = null,
    val sourceDriveId: String? = null,
    val caption: String = "",
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val isVideo: Boolean get() = mimeType.lowercase().startsWith("video/")
}

data class DriveUserProfile(
    val userId: Long,
    val nickname: String = "",
    val username: String? = null,
    val bio: String = "",
    val avatarPath: String? = null,
    val avatarColorHex: String? = null,
    val mediaItems: List<DriveProfileMediaItem> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun effectiveDisplayName(fallback: String = "User"): String =
        nickname.trim().ifEmpty { fallback.trim().ifEmpty { "User" } }

    fun visibleMedia(trashedDriveIds: Set<String> = emptySet()): List<DriveProfileMediaItem> =
        mediaItems.filter { it.sourceDriveId == null || it.sourceDriveId !in trashedDriveIds }

    fun mainThreeMedia(trashedDriveIds: Set<String> = emptySet()): List<DriveProfileMediaItem> {
        val visible = visibleMedia(trashedDriveIds)
        val pinned = visible.filter { it.isPinned }.sortedByDescending { it.createdAt }
        return if (pinned.isNotEmpty()) {
            pinned.take(MAX_PINNED_PROFILE_MEDIA)
        } else {
            visible.sortedByDescending { it.createdAt }.take(MAX_PINNED_PROFILE_MEDIA)
        }
    }

    companion object {
        const val MAX_NICKNAME_LENGTH = 32
        const val MAX_BIO_LENGTH = 190
        const val MAX_MEDIA_CAPTION_LENGTH = 100
        const val MAX_PINNED_PROFILE_MEDIA = 3
    }
}
