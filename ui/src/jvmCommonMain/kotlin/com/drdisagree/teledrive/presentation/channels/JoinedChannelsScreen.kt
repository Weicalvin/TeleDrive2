package com.drdisagree.teledrive.presentation.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.drdisagree.teledrive.core.telegram.JoinedChannel
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.domain.model.SortDirection
import com.drdisagree.teledrive.presentation.common.AppBackHandler
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.glass.GlassDropdownMenu
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.navigation.LocalBottomBarInset
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.app_nothing_matches_search
import com.drdisagree.teledrive.resources.channel_category_all
import com.drdisagree.teledrive.resources.channel_category_audio
import com.drdisagree.teledrive.resources.channel_category_document
import com.drdisagree.teledrive.resources.channel_category_image
import com.drdisagree.teledrive.resources.channel_category_video
import com.drdisagree.teledrive.resources.channel_files_empty
import com.drdisagree.teledrive.resources.channel_files_load_more
import com.drdisagree.teledrive.resources.channel_files_search
import com.drdisagree.teledrive.resources.channel_media_unsupported
import com.drdisagree.teledrive.resources.channel_sort_date
import com.drdisagree.teledrive.resources.channel_sort_duration
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.common_clear
import com.drdisagree.teledrive.resources.common_loading
import com.drdisagree.teledrive.resources.common_retry
import com.drdisagree.teledrive.resources.files_sort
import com.drdisagree.teledrive.resources.files_sort_ascending
import com.drdisagree.teledrive.resources.files_sort_descending
import com.drdisagree.teledrive.resources.files_sort_name
import com.drdisagree.teledrive.resources.files_sort_size
import com.drdisagree.teledrive.resources.joined_channels_channel
import com.drdisagree.teledrive.resources.joined_channels_empty
import com.drdisagree.teledrive.resources.joined_channels_empty_desc
import com.drdisagree.teledrive.resources.joined_channels_load_failed
import com.drdisagree.teledrive.resources.joined_channels_members
import com.drdisagree.teledrive.resources.joined_channels_search_channels
import com.drdisagree.teledrive.resources.joined_channels_supergroup
import com.drdisagree.teledrive.resources.joined_channels_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Bottom-navigation 「頻道」 tab: channels/supergroups the user joined in
 * Telegram, browsed as a tree 頻道 → 分類 → 檔案. The channel and category
 * levels keep large file-manager rows; the file level uses the gallery's
 * thumbnail grid. Both levels are searchable (channel name, then file
 * name/caption inside a channel), and files sort by date/duration/name/size
 * with an ascending/descending toggle. This is separate from
 * [ChannelsScreen], which manages TeleDrive storage drives.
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
    // Scroll positions survive opening a video and coming back (and
    // switching tree levels): rememberSaveable restores them from the
    // back-stack entry instead of jumping back to the first item.
    val channelListState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    }
    val categoryListState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    }
    val fileGridState = rememberSaveable(
        state.selectedChannel?.chatId,
        state.category,
        saver = LazyGridState.Saver
    ) { LazyGridState() }
    var lastOpenedMessageId by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastOpenedChannelId by rememberSaveable { mutableStateOf<Long?>(null) }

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
                    } else {
                        GlassToolbarItem {
                            ChannelSortMenu(
                                current = state.sortField,
                                direction = state.sortDirection,
                                onSelect = viewModel::setSort
                            )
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
            ) {
                if (state.selectedChannel == null) {
                    ChannelSearchField(
                        query = state.channelQuery,
                        placeholder = stringResource(Res.string.joined_channels_search_channels),
                        onQueryChange = viewModel::setChannelQuery
                    )
                } else {
                    ChannelSearchField(
                        query = state.fileQuery,
                        placeholder = stringResource(Res.string.channel_files_search),
                        onQueryChange = viewModel::setFileQuery
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    when {
                        state.selectedChannel == null -> ChannelList(
                            state = state,
                            listState = channelListState,
                            lastOpenedChannelId = lastOpenedChannelId,
                            onRetry = viewModel::refresh,
                            onOpen = { channel ->
                                lastOpenedChannelId = channel.chatId
                                viewModel.openChannel(channel)
                            }
                        )

                        // Searching from the category level goes straight
                        // to matching files across all categories.
                        state.category == null && state.fileQuery.isBlank() -> CategoryList(
                            state = state,
                            listState = categoryListState,
                            onOpen = viewModel::openCategory,
                            onLoadMore = viewModel::loadMoreFiles
                        )

                        else -> FileGrid(
                            state = state,
                            gridState = fileGridState,
                            lastOpenedMessageId = lastOpenedMessageId,
                            onLoadMore = viewModel::loadMoreFiles,
                            onOpen = { document ->
                                lastOpenedMessageId = document.messageId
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
    }
}

@Composable
private fun ChannelSearchField(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
            Icon(Icons.Filled.Search, contentDescription = null)
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(Res.string.common_clear)
                    )
                }
            }
        } else {
            null
        },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Gallery-style sort menu: tap a field to sort by it, tap again to flip. */
@Composable
private fun ChannelSortMenu(
    current: ChannelFileSortField,
    direction: SortDirection,
    onSelect: (ChannelFileSortField, SortDirection) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.AutoMirrored.Filled.Sort,
                contentDescription = stringResource(Res.string.files_sort)
            )
        }
        GlassDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            FocusRingHost {
                ChannelFileSortField.entries.forEach { field ->
                    val selected = field == current
                    val ascending = direction == SortDirection.ASCENDING
                    DropdownMenuItem(
                        text = { Text(stringResource(field.labelRes())) },
                        trailingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = if (ascending) {
                                        Icons.Filled.ArrowUpward
                                    } else {
                                        Icons.Filled.ArrowDownward
                                    },
                                    contentDescription = stringResource(
                                        if (ascending) {
                                            Res.string.files_sort_ascending
                                        } else {
                                            Res.string.files_sort_descending
                                        }
                                    ),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            expanded = false
                            val newDirection = when {
                                selected && ascending -> SortDirection.DESCENDING
                                selected -> SortDirection.ASCENDING
                                // First tap: newest/longest/largest first,
                                // names A→Z.
                                field == ChannelFileSortField.NAME -> SortDirection.ASCENDING
                                else -> SortDirection.DESCENDING
                            }
                            onSelect(field, newDirection)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelList(
    state: JoinedChannelsUiState,
    listState: LazyListState,
    lastOpenedChannelId: Long?,
    onRetry: () -> Unit,
    onOpen: (JoinedChannel) -> Unit
) {
    when {
        state.loading -> LoadingBox()
        state.loadFailed -> EmptyState(
            icon = Icons.Filled.Campaign,
            title = stringResource(Res.string.joined_channels_load_failed),
            actionLabel = stringResource(Res.string.common_retry),
            onAction = onRetry
        )

        state.channels.isEmpty() -> EmptyState(
            icon = Icons.Filled.Campaign,
            title = stringResource(Res.string.joined_channels_empty),
            description = stringResource(Res.string.joined_channels_empty_desc)
        )

        state.visibleChannels.isEmpty() -> EmptyState(
            icon = Icons.Filled.Search,
            title = stringResource(Res.string.app_nothing_matches_search)
        )

        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.visibleChannels, key = { it.chatId }) { channel ->
                ChannelBigRow(
                    channel = channel,
                    selected = channel.chatId == lastOpenedChannelId,
                    onClick = { onOpen(channel) }
                )
            }
        }
    }
}

@Composable
private fun CategoryList(
    state: JoinedChannelsUiState,
    listState: LazyListState,
    onOpen: (ChannelFileCategory) -> Unit,
    onLoadMore: () -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 8.dp),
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

/** Gallery-style thumbnail grid for the file level. */
@Composable
private fun FileGrid(
    state: JoinedChannelsUiState,
    gridState: LazyGridState,
    lastOpenedMessageId: Long?,
    onLoadMore: () -> Unit,
    onOpen: (RemoteDocument) -> Unit
) {
    val files = state.visibleFiles
    if (files.isEmpty() && !state.filesLoading) {
        Column(modifier = Modifier.fillMaxSize()) {
            EmptyState(
                icon = if (state.fileQuery.isBlank()) {
                    Icons.AutoMirrored.Filled.InsertDriveFile
                } else {
                    Icons.Filled.Search
                },
                title = stringResource(
                    if (state.fileQuery.isBlank()) {
                        Res.string.channel_files_empty
                    } else {
                        Res.string.app_nothing_matches_search
                    }
                ),
                modifier = Modifier.weight(1f)
            )
            if (!state.endReached) {
                // Search/sort only cover loaded pages; loading more can
                // still surface matches further back in the channel.
                LoadMoreRow(loading = false, onClick = onLoadMore)
            }
        }
        return
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 112.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(files, key = { _, document -> document.messageId }) { _, document ->
            ChannelFileGridItem(
                document = document,
                selected = document.messageId == lastOpenedMessageId,
                onClick = { onOpen(document) }
            )
        }
        if (!state.endReached || state.filesLoading) {
            item(key = "load-more", span = { GridItemSpan(maxLineSpan) }) {
                LoadMoreRow(loading = state.filesLoading, onClick = onLoadMore)
            }
        }
    }
}

@Composable
private fun LoadingBox() {
    Box(
        modifier = Modifier.fillMaxSize(),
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
    thumbnail: (@Composable () -> Unit)? = null,
    selected: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
            )
            .then(
                if (selected) {
                    Modifier.border(
                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                        MaterialTheme.shapes.large
                    )
                } else {
                    Modifier
                }
            )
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
private fun ChannelBigRow(
    channel: JoinedChannel,
    selected: Boolean = false,
    onClick: () -> Unit
) {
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
        selected = selected,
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

/**
 * Gallery [com.drdisagree.teledrive.presentation.components.FileGridItem]
 * look for a channel file: square thumbnail (or large type icon), duration
 * badge, name, then size · date.
 */
@Composable
private fun ChannelFileGridItem(
    document: RemoteDocument,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val title = document.fileName.ifBlank {
        document.caption.lineSequence().firstOrNull().orEmpty()
    }
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
            )
            .then(
                if (selected) {
                    Modifier.border(
                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                        MaterialTheme.shapes.large
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            val thumbnail = document.miniThumbnail
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = document.typeIcon(),
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (document.durationSeconds > 0) {
                Text(
                    text = Formatters.duration(document.durationSeconds * 1000L),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${Formatters.bytes(document.sizeBytes)} · " +
                        Formatters.date(document.dateSeconds * 1000L),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun RemoteDocument.typeIcon(): ImageVector = when {
    mimeType.startsWith("video/") -> Icons.Filled.Movie
    mimeType.startsWith("audio/") -> Icons.Filled.MusicNote
    mimeType.startsWith("image/") -> Icons.Filled.Image
    else -> Icons.AutoMirrored.Filled.InsertDriveFile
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

private fun ChannelFileSortField.labelRes() = when (this) {
    ChannelFileSortField.DATE -> Res.string.channel_sort_date
    ChannelFileSortField.DURATION -> Res.string.channel_sort_duration
    ChannelFileSortField.NAME -> Res.string.files_sort_name
    ChannelFileSortField.SIZE -> Res.string.files_sort_size
}
