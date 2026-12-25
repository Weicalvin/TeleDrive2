package com.drdisagree.teledrive.presentation.gallery

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.local_videos_empty
import com.drdisagree.teledrive.resources.local_videos_failed
import com.drdisagree.teledrive.resources.local_videos_grant
import com.drdisagree.teledrive.resources.local_videos_permission
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private data class LocalVideo(val path: String, val title: String, val mimeType: String, val size: Long)

private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "3gp")

private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "mkv" -> "video/x-matroska"
    "webm" -> "video/webm"
    "avi" -> "video/x-msvideo"
    "mov" -> "video/quicktime"
    "ts" -> "video/mp2t"
    else -> "video/mp4"
}

private fun hasStoragePermission(context: Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, permission) ==
        PackageManager.PERMISSION_GRANTED
}

private fun scanLocalVideos(context: Context): List<LocalVideo> {
    val found = LinkedHashMap<String, LocalVideo>()
    // MediaStore videos (whole device).
    runCatching {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.SIZE,
            @Suppress("DEPRECATION") MediaStore.Video.Media.DATA
        )
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection, null, null,
            MediaStore.Video.Media.DATE_MODIFIED + " DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            @Suppress("DEPRECATION")
            val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameCol) ?: continue
                val data = if (dataCol >= 0) cursor.getString(dataCol) else null
                val path = data?.takeIf { it.isNotBlank() }
                    ?: android.content.ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cursor.getLong(idCol)
                    ).toString()
                found[path] = LocalVideo(
                    path = path,
                    title = name,
                    mimeType = cursor.getString(mimeCol) ?: mimeFor(name),
                    size = cursor.getLong(sizeCol)
                )
            }
        }
    }
    // Download folders (staging moved files may not be indexed yet).
    val download = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    listOf(File(download, "TeleDrive-staging"), File(download, "TeleDrive")).forEach { root ->
        runCatching {
            root.walkTopDown().maxDepth(4).forEach { file ->
                if (file.isFile && file.extension.lowercase() in VIDEO_EXTENSIONS) {
                    found.putIfAbsent(
                        file.absolutePath,
                        LocalVideo(file.absolutePath, file.name, mimeFor(file.name), file.length())
                    )
                }
            }
        }
    }
    return found.values.toList()
}

@Composable
actual fun LocalVideosContent(
    topPadding: Dp,
    bottomPadding: Dp,
    onOpenLocalMedia: (path: String, title: String, mimeType: String) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    var videos by remember { mutableStateOf<List<LocalVideo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val granted = hasStoragePermission(context)

    LaunchedEffect(reload, granted) {
        if (!granted) {
            videos = emptyList()
            return@LaunchedEffect
        }
        runCatching { withContext(Dispatchers.IO) { scanLocalVideos(context) } }
            .onSuccess { videos = it; error = null }
            .onFailure { error = it.message ?: it.javaClass.simpleName; videos = emptyList() }
    }

    Box(
        modifier = modifier.fillMaxSize()
            .padding(top = topPadding, bottom = bottomPadding),
        contentAlignment = Alignment.Center
    ) {
        when {
            !granted -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(stringResource(Res.string.local_videos_permission))
                Button(
                    onClick = {
                        val permission = if (Build.VERSION.SDK_INT >= 33) {
                            Manifest.permission.READ_MEDIA_VIDEO
                        } else {
                            Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                        (context as? Activity)?.requestPermissions(arrayOf(permission), 0)
                        reload++
                    },
                    modifier = Modifier.padding(top = 16.dp)
                ) {
                    Text(stringResource(Res.string.local_videos_grant))
                }
            }

            error != null -> Text(
                stringResource(Res.string.local_videos_failed, error.orEmpty()),
                modifier = Modifier.padding(24.dp)
            )

            videos.isNullOrEmpty() -> Text(
                stringResource(Res.string.local_videos_empty),
                modifier = Modifier.padding(24.dp)
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(8.dp)
            ) {
                items(videos.orEmpty(), key = { it.path }) { video ->
                    ListItem(
                        headlineContent = {
                            Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            Text(
                                text = video.path,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        modifier = Modifier.fillMaxWidth().clickable {
                            onOpenLocalMedia(video.path, video.title, video.mimeType)
                        }
                    )
                }
            }
        }
    }
}
