package com.drdisagree.teledrive.presentation.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.drdisagree.teledrive.core.telegram.JoinedChannel
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.presentation.common.AppBackHandler
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.navigation.LocalBottomBarInset
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.channel_category_all
import com.drdisagree.teledrive.resources.channel_category_audio
import com.drdisagree.teledrive.resources.channel_category_document
import com.drdisagree.teledrive.resources.channel_category_image
import com.drdisagree.teledrive.resources.channel_category_video
import com.drdisagree.teledrive.resources.channel_files_empty
import com.drdisagree.teledrive.resources.channel_files_load_more
import com.drdisagree.teledrive.resources.channel_media_unsupported
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.common_loading
import com.drdisagree.teledrive.resources.common_retry
import com.drdisagree.teledrive.resources.joined_channels_channel
import com.drdisagree.teledrive.resources.joined_channels_empty
import com.drdisagree.teledrive.resources.joined_channels_empty_desc
import com.drdisagree.teledrive.resources.joined_channels_load_failed
import com.drdisagree.teledrive.resources.joined_channels_members
import com.drdisagree.teledrive.resources.joined_channels_supergroup
import com.drdisagree.teledrive.resources.joined_channels_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Bottom-navigation 「頻道」 tab: channels/supergroups the user joined in
 * Telegram, browsed as a tree 頻道 → 分類 → 檔案 with large file-manager
 * rows. This is separate from [ChannelsScreen], which manages TeleDrive
 * storage drives.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinedChannelsScreen(
    onOpenMedia: (RemoteDocument) -> Unit,
    viewModel: JoinedChannelsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val unsupportedMessage = stringResource(Res.string.channel_media_unsupported)

    AppBackHandler(enabled = state.selectedChannel != null) { viewModel.back() }

    val category = state.category
    val selectedChannel = state.selectedChannel
    val title = when {
        category != null -> stringResource(category.labelRes())
        selectedChannel != null -> selectedChannel.title
        else -> stringResource(Res.string.joined_channels_title)
    }

    GlassScaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { GlassToolbarTitle { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                navigationIcon = {
                    if (state.selectedChannel != null) {
                        GlassToolbarItem {
                            IconButton(onClick = { viewModel.back() }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(Res.string.common_back)
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (state.selectedChannel == null) {
                        GlassToolbarItem {
                            IconButton(onClick = viewModel::refresh) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = stringResource(Res.string.common_retry)
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        val contentPadding = padding.add(
            horizontal = 16.dp,
            top = 8.dp,
            bottom = 16.dp + LocalBottomBarInset.current
        )
        FocusRingHost(modifier = Modifier.fillMaxSize()) {
            when {
                state.selectedChannel == null -> ChannelList(
                    state = state,
                    contentPadding = contentPadding,
                    onRetry = viewModel::refresh,
                    onOpen = viewModel::openChannel
                )

                state.category == null -> CategoryList(
                    state = state,
                    contentPadding = contentPadding,
                    onOpen = viewModel::openCategory,
                    onLoadMore = viewModel::loadMoreFiles
                )

                else -> FileList(
                    state = state,
                    contentPadding = contentPadding,
                    onLoadMore = viewModel::loadMoreFiles,
                    onOpen = { document ->
                        if (document.mimeType.startsWith("video/") ||
                            document.mimeType.startsWith("audio/")
                        ) {
                            onOpenMedia(document)
                        } else {
                            scope.launch {
                                snackbarHostState.showSnackbar(unsupportedMessage)
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ChannelList(
    state: JoinedChannelsUiState,
    contentPadding: PaddingValues,
    onRetry: () -> Unit,
    onOpen: (JoinedChannel) -> Unit
) {
    when {
        state.loading -> LoadingBox(contentPadding)
        state.loadFailed -> EmptyState(
            icon = Icons.Filled.Campaign,
            title = stringResource(Res.string.joined_channels_load_failed),
            actionLabel = stringResource(Res.string.common_retry),
            onAction = onRetry,
            modifier = Modifier.padding(contentPadding)
        )

        state.channels.isEmpty() -> EmptyState(
            icon = Icons.Filled.Campaign,
            title = stringResource(Res.string.joined_channels_empty),
            description = stringResource(Res.string.joined_channels_empty_desc),
            modifier = Modifier.padding(contentPadding)
        )

        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.channels, key = { it.chatId }) { channel ->
                ChannelBigRow(channel = channel, onClick = { onOpen(channel) })
            }
        }
    }
}

@Composable
private fun CategoryList(
    state: JoinedChannelsUiState,
    contentPadding: PaddingValues,
    onOpen: (ChannelFileCategory) -> Unit,
    onLoadMore: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(ChannelFileCategory.entries, key = { it.name }) { category ->
            BigRow(
                icon = category.icon(),
                title = stringResource(category.labelRes()),
                subtitle = "${state.countFor(category)}" +
                        if (state.filesLoading) " · ${stringResource(Res.string.common_loading)}" else "",
                onClick = { onOpen(category) }
            )
        }
        if (!state.endReached) {
            item(key = "load-more") {
                LoadMoreRow(loading = state.filesLoading, onClick = onLoadMore)
            }
        }
    }
}

@Composable
private fun FileList(
    state: JoinedChannelsUiState,
    contentPadding: PaddingValues,
    onLoadMore: () -> Unit,
    onOpen: (RemoteDocument) -> Unit
) {
    val files = state.visibleFiles
    if (files.isEmpty() && !state.filesLoading) {
        Column(modifier = Modifier.fillMaxSize()) {
            EmptyState(
                icon = Icons.AutoMirrored.Filled.InsertDriveFile,
                title = stringResource(Res.string.channel_files_empty),
                modifier = Modifier
                    .weight(1f)
                    .padding(contentPadding)
            )
            if (!state.endReached) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(contentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    LoadMoreRow(loading = false, onClick = onLoadMore)
                }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(files, key = { it.messageId }) { document ->
            ChannelFileRow(document = document, onClick = { onOpen(document) })
        }
        if (!state.endReached || state.filesLoading) {
            item(key = "load-more") {
                LoadMoreRow(loading = state.filesLoading, onClick = onLoadMore)
            }
        }
    }
}

@Composable
private fun LoadingBox(contentPadding: PaddingValues) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun LoadMoreRow(loading: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.padding(12.dp))
        } else {
            Button(onClick = onClick) {
                Text(stringResource(Res.string.channel_files_load_more))
            }
        }
    }
}

/** Large file-manager row, matching FileListItem's 56dp thumbnail card. */
@Composable
private fun BigRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    thumbnail: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            if (thumbnail != null) {
                thumbnail()
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChannelBigRow(channel: JoinedChannel, onClick: () -> Unit) {
    val kind = stringResource(
        if (channel.isChannel) {
            Res.string.joined_channels_channel
        } else {
            Res.string.joined_channels_supergroup
        }
    )
    val subtitle = buildString {
        append(kind)
        channel.username?.let { append(" · @$it") }
        if (channel.memberCount > 0) {
            append(" · ")
            append(stringResource(Res.string.joined_channels_members, channel.memberCount))
        }
    }
    BigRow(
        icon = if (channel.isChannel) Icons.Filled.Campaign else Icons.Filled.Groups,
        title = channel.title,
        subtitle = subtitle,
        onClick = onClick,
        thumbnail = channel.photoPath?.let { path ->
            {
                AsyncImage(
                    model = path,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                )
            }
        }
    )
}

@Composable
private fun ChannelFileRow(document: RemoteDocument, onClick: () -> Unit) {
    val subtitle = buildString {
        append(Formatters.bytes(document.sizeBytes))
        append(" · ")
        append(Formatters.date(document.dateSeconds * 1000L))
        document.caption.takeIf { it.isNotBlank() }?.let {
            append(" · ")
            append(it.replace('\n', ' '))
        }
    }
    BigRow(
        icon = when {
            document.mimeType.startsWith("video/") -> Icons.Filled.Movie
            document.mimeType.startsWith("audio/") -> Icons.Filled.MusicNote
            document.mimeType.startsWith("image/") -> Icons.Filled.Image
            else -> Icons.AutoMirrored.Filled.InsertDriveFile
        },
        title = document.fileName.ifBlank { document.caption.lineSequence().firstOrNull().orEmpty() },
        subtitle = subtitle,
        onClick = onClick,
        thumbnail = document.miniThumbnail?.let { bytes ->
            {
                AsyncImage(
                    model = bytes,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    )
}

private fun ChannelFileCategory.labelRes() = when (this) {
    ChannelFileCategory.ALL -> Res.string.channel_category_all
    ChannelFileCategory.VIDEO -> Res.string.channel_category_video
    ChannelFileCategory.AUDIO -> Res.string.channel_category_audio
    ChannelFileCategory.IMAGE -> Res.string.channel_category_image
    ChannelFileCategory.DOCUMENT -> Res.string.channel_category_document
}

private fun ChannelFileCategory.icon(): ImageVector = when (this) {
    ChannelFileCategory.ALL -> Icons.Filled.Folder
    ChannelFileCategory.VIDEO -> Icons.Filled.Movie
    ChannelFileCategory.AUDIO -> Icons.Filled.MusicNote
    ChannelFileCategory.IMAGE -> Icons.Filled.Image
    ChannelFileCategory.DOCUMENT -> Icons.AutoMirrored.Filled.InsertDriveFile
}
