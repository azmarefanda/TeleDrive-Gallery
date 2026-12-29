package com.drdisagree.teledrive.presentation.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidImageClipboard(private val context: Context) : ImageClipboard {

    override val confirmsCopy: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override suspend fun copy(path: String, mimeType: String): Boolean = runCatching {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@runCatching false
        val copy = withContext(Dispatchers.IO) {
            val source = File(path)
            if (!source.isFile || !source.canRead()) return@withContext null
            val folder = File(context.cacheDir, CLIP_FOLDER).apply {
                mkdirs()
            }
            val target = File(folder, "image_${System.currentTimeMillis()}.${source.extension.ifBlank { "jpg" }}")
            source.copyTo(target, overwrite = true)
            folder.listFiles()?.forEach { existing ->
                if (existing.absolutePath != target.absolutePath) {
                    existing.delete()
                }
            }
            target
        } ?: return@runCatching false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
        val clip = ClipData(copy.name, arrayOf(mimeType), ClipData.Item(uri))
        clipboard.setPrimaryClip(clip)
        true
    }.getOrDefault(false)

    private companion object {
        const val CLIP_FOLDER = "clipboard"
    }
}
