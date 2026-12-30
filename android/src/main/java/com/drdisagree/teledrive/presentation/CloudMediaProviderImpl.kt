package com.drdisagree.teledrive.presentation

import android.content.ContentUris
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Point
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.CloudMediaProvider
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.drdisagree.teledrive.core.media.LocalStreamServer
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.repository.FileRepository
import java.io.File
import java.io.FileNotFoundException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.context.GlobalContext

/**
 * Lets the Android photo picker show TeleDrive photos and videos next to local ones.
 * Needs a one-time allowlist on the phone, see the README / release notes.
 */
@RequiresApi(33)
class CloudMediaProviderImpl : CloudMediaProvider() {
    private val files: FileRepository? get() = runCatching { GlobalContext.getOrNull()?.get<FileRepository>() }.getOrNull()
    private val sources: MediaSourceFactory? get() = runCatching { GlobalContext.getOrNull()?.get<MediaSourceFactory>() }.getOrNull()
    private val server: LocalStreamServer? get() = runCatching { GlobalContext.getOrNull()?.get<LocalStreamServer>() }.getOrNull()
    private val telegram: TelegramClient? get() = runCatching { GlobalContext.getOrNull()?.get<TelegramClient>() }.getOrNull()

    override fun onCreate() = true

    private companion object {
        const val QUERY_TIMEOUT_MS = 8_000L
        const val PREVIEW_TIMEOUT_MS = 8_000L
    }

    private fun isReady(): Boolean = GlobalContext.getOrNull() != null

    private fun cloud(): List<DriveFile> {
        if (!isReady()) return emptyList()
        val repo = files ?: return emptyList()
        return runCatching {
            runBlocking {
                repo.observeFiles(
                    FileQuerySpec(categories = listOf(FileCategory.IMAGE, FileCategory.VIDEO))
                ).first()
            }.filter { it.messageId != null && !it.isHidden && it.trashedAt == null }
                .distinctBy { it.id }
                .sortedByDescending { it.modifiedAt }
        }.getOrDefault(emptyList())
    }

    private fun generation(list: List<DriveFile>) = (list.maxOfOrNull { it.addedAt } ?: 0L).coerceAtLeast(1L)

    override fun onGetMediaCollectionInfo(extras: Bundle): Bundle {
        val list = runCatching { cloud() }.getOrDefault(emptyList())
        val configIntent = android.content.Intent(context, MainActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Bundle().apply {
            // A new id makes the picker re-read everything, which also covers deleted files
            putString(
                android.provider.CloudMediaProviderContract.MediaCollectionInfo.MEDIA_COLLECTION_ID,
                "gallery-${list.size}-${generation(list)}"
            )
            putLong(
                android.provider.CloudMediaProviderContract.MediaCollectionInfo.LAST_MEDIA_SYNC_GENERATION,
                generation(list)
            )
            putString(
                android.provider.CloudMediaProviderContract.MediaCollectionInfo.ACCOUNT_NAME,
                "TeleDrive"
            )
            putParcelable(
                android.provider.CloudMediaProviderContract.MediaCollectionInfo.ACCOUNT_CONFIGURATION_INTENT,
                configIntent
            )
        }
    }

    /** (Size, lowercase display name) to MediaStore uri, avoiding collisions between different files of equal size. */
    private fun onPhone(): Map<Pair<Long, String>, String> {
        val found = HashMap<Pair<Long, String>, String>()
        val ctx = context ?: return emptyMap()
        runCatching {
            ctx.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf("_id", "media_type", "_size", MediaStore.MediaColumns.DISPLAY_NAME),
                "media_type IN (1,3)", null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val base = if (c.getInt(1) == 3) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val name = c.getString(3).orEmpty().lowercase()
                    if (name.isNotEmpty()) {
                        found[c.getLong(2) to name] = ContentUris.withAppendedId(base, c.getLong(0)).toString()
                    }
                }
            }
        }
        return found
    }

    private fun mime(f: DriveFile) = f.mimeType.takeIf { it.contains('/') && it != "application/octet-stream" }
        ?: if (f.category == FileCategory.VIDEO) "video/mp4" else "image/jpeg"

    override fun onQueryMedia(extras: Bundle): Cursor {
        val local = onPhone()
        val cursor = MatrixCursor(arrayOf(
            "id", "media_store_uri", "date_taken_millis", "sync_generation", "size_bytes", "mime_type",
            "standard_mime_type_extension", "duration_millis", "is_favorite", "width", "height", "orientation"
        ))
        cloud().forEach { f ->
            cursor.addRow(arrayOf<Any?>(
                f.id, local[f.sizeBytes to f.name.lowercase()], f.modifiedAt, f.addedAt, f.sizeBytes, mime(f),
                0, f.durationMs ?: 0L, 0, f.width ?: 0, f.height ?: 0, 0
            ))
        }
        return cursor
    }

    override fun onQueryDeletedMedia(extras: Bundle): Cursor = MatrixCursor(arrayOf("id"))

    override fun onQueryAlbums(extras: Bundle): Cursor = MatrixCursor(
        arrayOf("id", "display_name", "date_taken_millis", "media_count", "media_cover_id")
    )

    private fun find(id: String): DriveFile {
        val repo = files ?: throw FileNotFoundException("TeleDrive is not signed in")
        return runCatching { runBlocking { withTimeoutOrNull(QUERY_TIMEOUT_MS) { repo.getFiles(listOf(id)).firstOrNull() } } }
            .getOrNull() ?: throw FileNotFoundException(id)
    }

    override fun onOpenMedia(
        mediaId: String, extras: Bundle?, signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val file = find(mediaId)
        val ctx = context ?: throw FileNotFoundException("Provider not ready")
        val folder = File(ctx.cacheDir, "share/${file.id.replace('/', '_')}")
        val target = File(folder, file.name.replace('/', '_'))
        if (target.length() != file.sizeBytes) runBlocking(Dispatchers.IO) {
            val partial = File(folder, target.name + ".part")
            val sourceFactory = sources ?: throw FileNotFoundException("TeleDrive is not signed in")
            val streamServer = server ?: throw FileNotFoundException("TeleDrive is not signed in")
            try {
                val source = sourceFactory.sourceFor(file) ?: throw FileNotFoundException("not synced yet")
                folder.mkdirs()
                URL(streamServer.serve(file.name, file.mimeType, source)).openStream().use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            signal?.throwIfCanceled()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
                check(partial.length() == file.sizeBytes) { "incomplete download" }
                if (target.exists() && !target.delete()) {
                    throw FileNotFoundException("Could not replace cached download")
                }
                if (!partial.renameTo(target)) {
                    throw FileNotFoundException("Could not finalize download")
                }
            } finally {
                partial.delete()
            }
        }
        target.setLastModified(System.currentTimeMillis())
        return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun onOpenPreview(
        mediaId: String, size: Point, extras: Bundle?, signal: CancellationSignal?
    ): AssetFileDescriptor {
        val file = find(mediaId)
        val chat = file.chatId ?: throw FileNotFoundException("no preview")
        val message = file.messageId ?: throw FileNotFoundException("no preview")
        val client = telegram ?: throw FileNotFoundException("TeleDrive is not signed in")
        val bytes = runCatching { runBlocking(Dispatchers.IO) { withTimeoutOrNull(PREVIEW_TIMEOUT_MS) { client.fetchThumbnail(chat, message) } } }
            .getOrNull() ?: throw FileNotFoundException("no preview")
        val ctx = context ?: throw FileNotFoundException("Provider not ready")
        val target = File(ctx.cacheDir, "share/t_${file.id.replace('/', '_')}.jpg")
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return AssetFileDescriptor(
            ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY), 0, bytes.size.toLong()
        )
    }
}
