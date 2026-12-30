package com.drdisagree.teledrive.presentation

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

fun share(context: Context, uri: Uri, video: Boolean) {
    val send = Intent(Intent.ACTION_SEND)
        .setType(if (video) "video/*" else "image/*")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    runCatching {
        context.startActivity(Intent.createChooser(send, "Share"))
    }.onFailure {
        Toast.makeText(context, "No app available to share", Toast.LENGTH_SHORT).show()
    }
}
