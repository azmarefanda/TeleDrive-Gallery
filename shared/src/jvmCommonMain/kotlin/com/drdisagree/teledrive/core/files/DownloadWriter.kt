package com.drdisagree.teledrive.core.files

import java.io.OutputStream

interface DownloadWriter {

    fun write(
        fileName: String,
        mimeType: String,
        folderPath: String? = null,
        body: (OutputStream) -> Unit
    ): String?

    fun write(
        fileName: String,
        mimeType: String,
        folderPath: String? = null,
        modifiedAtMs: Long?,
        body: (OutputStream) -> Unit
    ): String? = write(fileName, mimeType, folderPath, body)

    fun openPartial(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        token: String?
    ): PartialDownload?

    fun freeBytes(folderPath: String?): Long?

    fun findCopy(
        fileName: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? = null
}
