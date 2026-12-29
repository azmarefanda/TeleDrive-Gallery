package com.drdisagree.teledrive.presentation.common

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/**
 * Files only in Telegram cannot be shared, so callers filter first and tell the user what is
 * missing.
 */
fun shareLocalFiles(
    context: Context,
    paths: List<String>,
    mimeType: String,
    chooserTitle: String
) {
    if (paths.isEmpty()) return
    val uris = ArrayList<Uri>()
    for (path in paths) {
        val file = File(path)
        if (!file.isFile) continue
        runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }.onSuccess { uris.add(it) }
    }
    if (uris.isEmpty()) {
        Toast.makeText(context, "Unable to share selected file(s)", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uris.first())
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType.ifBlank { "*/*" }
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
    }
    val clipData = ClipData.newRawUri(null, uris.first())
    for (i in 1 until uris.size) {
        clipData.addItem(ClipData.Item(uris[i]))
    }
    intent.clipData = clipData
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, chooserTitle)
        )
    }.onFailure {
        Toast.makeText(context, "No app available to share file(s)", Toast.LENGTH_SHORT).show()
    }
}
