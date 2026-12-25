package com.drdisagree.teledrive.presentation.preview

import org.jetbrains.compose.resources.StringResource
import com.drdisagree.teledrive.core.media.MediaPart
import com.drdisagree.teledrive.presentation.preview.document.DocumentContent
import com.drdisagree.teledrive.presentation.preview.document.SheetContent

sealed interface PreviewContent {

    data object Loading : PreviewContent

    data class DownloadProgress(val transferred: Long, val total: Long) : PreviewContent

    /** [model] is a file path or a ByteArray, both renderable by Coil. */
    data class Image(val model: Any) : PreviewContent

    data class LocalMedia(
        val path: String,
        val isAudio: Boolean,
        val mimeType: String = ""
    ) : PreviewContent

    /** Network media URL: http/https/ftp/sftp/smb. [authHeader] is a
     *  ready-made Authorization header value for http/https. */
    data class NetworkMedia(
        val url: String,
        val isAudio: Boolean,
        val mimeType: String = "",
        val authHeader: String = ""
    ) : PreviewContent

    data class StreamedMedia(
        val remoteFileId: String,
        val isAudio: Boolean,
        val parts: List<MediaPart> = emptyList(),
        val encrypted: Boolean = false,
        /** Container hint for extractor selection; empty when unknown. */
        val mimeType: String = "",
        /** Source message, used to refresh an expired file reference. */
        val chatId: Long = 0L,
        val messageId: Long = 0L
    ) : PreviewContent

    data class Pdf(val path: String) : PreviewContent

    data class PlainText(val text: String, val truncated: Boolean) : PreviewContent

    data class Document(val content: DocumentContent) : PreviewContent

    data class Spreadsheet(val sheets: List<SheetContent>) : PreviewContent

    data class Archive(val entries: List<ArchiveEntry>, val format: String) : PreviewContent

    data class RequiresDownload(val sizeBytes: Long) : PreviewContent

    data class Unsupported(val reasonRes: StringResource) : PreviewContent

    data class Failed(val messageRes: StringResource) : PreviewContent
}
