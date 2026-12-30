package com.drdisagree.teledrive.presentation.drive

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class DriveStore(context: Context) {

    private val prefs = context.getSharedPreferences("teledrive_drive_mode_v1", Context.MODE_PRIVATE)

    fun loadEntries(): List<DriveEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        val result = mutableListOf<DriveEntry>()
        val now = System.currentTimeMillis()
        val retentionMs = DriveEntry.TRASH_RETENTION_DAYS * 24L * 60L * 60L * 1000L
        val maxSaneTrashAgeMs = retentionMs * 12L
        var purgedAny = false
        var skippedCorrupt = false

        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        for (i in 0 until array.length()) {
            val parsed = runCatching {
                val obj = array.getJSONObject(i)
                val trashedAt = if (obj.isNull("trashedAt")) null else obj.optLong("trashedAt")
                if (trashedAt != null && now > trashedAt) {
                    val trashAge = now - trashedAt
                    if (trashAge >= retentionMs && trashAge <= maxSaneTrashAgeMs) {
                        purgedAny = true
                        return@runCatching null
                    }
                }
                val membersArr = obj.optJSONArray("sharedMemberIds") ?: JSONArray()
                val members = buildSet {
                    for (m in 0 until membersArr.length()) {
                        add(membersArr.getLong(m))
                    }
                }
                val modifiedAt = obj.optLong("modifiedAt", now)
                val safeChannelType = runCatching {
                    DriveChannelType.valueOf(obj.optString("channelType", DriveChannelType.PRIVATE.name))
                }.getOrDefault(DriveChannelType.PRIVATE)
                val safeKind = runCatching {
                    DriveItemKind.valueOf(obj.optString("kind", DriveItemKind.OTHER.name))
                }.getOrDefault(DriveItemKind.OTHER)
                DriveEntry(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    parentId = if (obj.isNull("parentId")) null else obj.optString("parentId"),
                    channelType = safeChannelType,
                    channelCode = obj.optString("channelCode", DriveEntry.CODE_PRIVATE),
                    kind = safeKind,
                        mimeType = obj.optString("mimeType", "application/octet-stream"),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        localUri = if (obj.isNull("localUri")) null else obj.optString("localUri"),
                        cloudFileId = if (obj.isNull("cloudFileId")) null else obj.optString("cloudFileId"),
                        telegramMessageId = if (obj.isNull("telegramMessageId")) null else obj.optLong("telegramMessageId"),
                        isCloudSynced = if (obj.optString("kind") == DriveItemKind.FOLDER.name) {
                            obj.optBoolean("isCloudSynced", false)
                        } else {
                            val hasRef = !obj.isNull("cloudFileId") || !obj.isNull("telegramMessageId") || obj.optBoolean("mirroredToShared", false)
                            hasRef && obj.optBoolean("isCloudSynced", !obj.isNull("telegramMessageId"))
                        },
                        isUploading = false,
                        uploaderUserId = obj.optLong("uploaderUserId", 0L),
                        uploaderName = obj.optString("uploaderName", "Me"),
                        createdAt = obj.optLong("createdAt", now),
                        modifiedAt = modifiedAt,
                        lastOpenedAt = obj.optLong("lastOpenedAt", modifiedAt),
                        isStarred = obj.optBoolean("isStarred", false),
                        isPinned = obj.optBoolean("isPinned", false),
                        coverUri = if (obj.isNull("coverUri")) null else obj.optString("coverUri"),
                        coverMessageId = if (obj.isNull("coverMessageId")) null else obj.optLong("coverMessageId"),
                        coverChatId = if (obj.isNull("coverChatId")) null else obj.optLong("coverChatId"),
                        membersCanChangeCover = obj.optBoolean("membersCanChangeCover", true),
                        isShared = obj.optBoolean("isShared", false),
                        sharedMemberIds = members,
                        memberRoles = obj.optJSONObject("memberRoles")?.let { rolesObj ->
                            buildMap {
                                val keys = rolesObj.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next()
                                    k.toLongOrNull()?.let { uid -> put(uid, rolesObj.optString(k, "VIEWER")) }
                                }
                            }
                        } ?: emptyMap(),
                        memberRenameRights = obj.optJSONObject("memberRenameRights")?.let { renObj ->
                            buildMap {
                                val keys = renObj.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next()
                                    k.toLongOrNull()?.let { uid -> put(uid, renObj.optBoolean(k, false)) }
                                }
                            }
                        } ?: emptyMap(),
                        sharedChatId = if (obj.isNull("sharedChatId")) null else obj.optLong("sharedChatId"),
                        mirroredToShared = obj.optBoolean("mirroredToShared", false),
                        inviteLink = if (obj.isNull("inviteLink")) null else obj.optString("inviteLink"),
                        trashedAt = trashedAt,
                        originalParentId = if (obj.isNull("originalParentId")) null else obj.optString("originalParentId"),
                        chatMode = obj.optString("chatMode", "ACTIVE").ifBlank { "ACTIVE" },
                        forumTopicId = obj.optLong("forumTopicId", 0L),
                        memberProfiles = obj.optJSONObject("memberProfiles")?.let { profObj ->
                            buildMap {
                                val keys = profObj.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next()
                                    val uid = k.toLongOrNull() ?: continue
                                    val v = profObj.optString(k, "")
                                    if (v.isNotEmpty()) put(uid, v)
                                }
                            }
                        } ?: emptyMap()
                )
            }.onFailure {
                skippedCorrupt = true
            }.getOrNull()
            if (parsed != null) {
                result.add(parsed)
            }
        }
        if (purgedAny && !skippedCorrupt) {
            saveEntries(result)
        }
        return result
    }

    fun saveEntries(entries: List<DriveEntry>) {
        val array = JSONArray()
        for (entry in entries) {
            val members = JSONArray().apply {
                entry.sharedMemberIds.forEach { put(it) }
            }
            val obj = JSONObject().apply {
                put("id", entry.id)
                put("name", entry.name)
                put("parentId", entry.parentId ?: JSONObject.NULL)
                put("channelType", entry.channelType.name)
                put("channelCode", entry.channelCode)
                put("kind", entry.kind.name)
                put("mimeType", entry.mimeType)
                put("sizeBytes", entry.sizeBytes)
                put("localUri", entry.localUri ?: JSONObject.NULL)
                put("cloudFileId", entry.cloudFileId ?: JSONObject.NULL)
                put("telegramMessageId", entry.telegramMessageId ?: JSONObject.NULL)
                put("isCloudSynced", entry.isCloudSynced)
                put("uploaderUserId", entry.uploaderUserId)
                put("uploaderName", entry.uploaderName)
                put("createdAt", entry.createdAt)
                put("modifiedAt", entry.modifiedAt)
                put("lastOpenedAt", entry.lastOpenedAt)
                put("isStarred", entry.isStarred)
                put("isPinned", entry.isPinned)
                put("coverUri", entry.coverUri ?: JSONObject.NULL)
                put("coverMessageId", entry.coverMessageId ?: JSONObject.NULL)
                put("coverChatId", entry.coverChatId ?: JSONObject.NULL)
                put("membersCanChangeCover", entry.membersCanChangeCover)
                put("isShared", entry.isShared)
                put("sharedMemberIds", members)
                val rolesObj = JSONObject()
                entry.memberRoles.forEach { (uid, role) -> rolesObj.put(uid.toString(), role) }
                put("memberRoles", rolesObj)
                val renameObj = JSONObject()
                entry.memberRenameRights.forEach { (uid, allowed) -> renameObj.put(uid.toString(), allowed) }
                put("memberRenameRights", renameObj)
                put("sharedChatId", entry.sharedChatId ?: JSONObject.NULL)
                put("mirroredToShared", entry.mirroredToShared)
                put("inviteLink", entry.inviteLink ?: JSONObject.NULL)
                put("trashedAt", entry.trashedAt ?: JSONObject.NULL)
                put("originalParentId", entry.originalParentId ?: JSONObject.NULL)
                put("chatMode", entry.chatMode)
                put("forumTopicId", entry.forumTopicId)
                val profilesObj = JSONObject()
                entry.memberProfiles.forEach { (uid, profileName) -> profilesObj.put(uid.toString(), profileName) }
                put("memberProfiles", profilesObj)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    fun privateChannelId(): Long = prefs.getLong(KEY_PRIVATE_CHAT_ID, 0L)
    fun setPrivateChannelId(chatId: Long) = prefs.edit().putLong(KEY_PRIVATE_CHAT_ID, chatId).apply()

    fun sharedChannelId(): Long = prefs.getLong(KEY_SHARED_CHAT_ID, 0L)
    fun setSharedChannelId(chatId: Long) = prefs.edit().putLong(KEY_SHARED_CHAT_ID, chatId).apply()

    fun manifestMessageId(chatId: Long): Long = prefs.getLong("${KEY_MANIFEST_MSG_PREFIX}$chatId", 0L)
    fun setManifestMessageId(chatId: Long, msgId: Long) =
        prefs.edit().putLong("${KEY_MANIFEST_MSG_PREFIX}$chatId", msgId).apply()

    fun privateManifestMessageId(chatId: Long): Long = prefs.getLong("${KEY_PRIVATE_MANIFEST_MSG_PREFIX}$chatId", 0L)
    fun setPrivateManifestMessageId(chatId: Long, msgId: Long) =
        prefs.edit().putLong("${KEY_PRIVATE_MANIFEST_MSG_PREFIX}$chatId", msgId).apply()

    companion object {
        private const val KEY_ENTRIES = "drive_entries_json"
        private const val KEY_PRIVATE_CHAT_ID = "drive_private_chat_id"
        private const val KEY_SHARED_CHAT_ID = "drive_shared_chat_id"
        private const val KEY_MANIFEST_MSG_PREFIX = "drive_manifest_msg_"
        private const val KEY_PRIVATE_MANIFEST_MSG_PREFIX = "drive_private_manifest_msg_"
    }
}
