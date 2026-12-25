package com.drdisagree.teledrive.presentation.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.telegram.JoinedChannel
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.domain.model.SortDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Tree level under a channel: 頻道 → 分類 → 檔案. */
enum class ChannelFileCategory {
    ALL, VIDEO, AUDIO, IMAGE, DOCUMENT;

    fun matches(mimeType: String): Boolean = when (this) {
        ALL -> true
        VIDEO -> mimeType.startsWith("video/")
        AUDIO -> mimeType.startsWith("audio/")
        IMAGE -> mimeType.startsWith("image/")
        DOCUMENT -> !mimeType.startsWith("video/") &&
                !mimeType.startsWith("audio/") &&
                !mimeType.startsWith("image/")
    }
}

/**
 * Sort keys for channel files. Sorting is multi-condition: the chosen field
 * is primary, then the other of date/duration breaks ties, then name, so
 * equal-length or same-day files keep a stable, predictable order.
 */
enum class ChannelFileSortField {
    DATE, DURATION, NAME, SIZE
}

data class JoinedChannelsUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val channels: List<JoinedChannel> = emptyList(),
    /** Search text on the channel list (matches title and @username). */
    val channelQuery: String = "",
    /** Non-null once a channel is opened (category level). */
    val selectedChannel: JoinedChannel? = null,
    /** Non-null once a category is opened (file level). */
    val category: ChannelFileCategory? = null,
    val files: List<RemoteDocument> = emptyList(),
    val filesLoading: Boolean = false,
    val endReached: Boolean = false,
    /** Search text inside a channel (matches file name and caption). */
    val fileQuery: String = "",
    val sortField: ChannelFileSortField = ChannelFileSortField.DATE,
    val sortDirection: SortDirection = SortDirection.DESCENDING
) {
    val visibleChannels: List<JoinedChannel>
        get() {
            val query = channelQuery.trim()
            if (query.isEmpty()) return channels
            return channels.filter { channel ->
                channel.title.contains(query, ignoreCase = true) ||
                        channel.username?.contains(query, ignoreCase = true) == true
            }
        }

    /**
     * Files of the open category (all categories while searching from the
     * category level), filtered by [fileQuery] and sorted by
     * [sortField]/[sortDirection]. Only already-loaded pages are searched
     * and sorted; loading more pages extends both.
     */
    val visibleFiles: List<RemoteDocument>
        get() {
            val selected = category
            val query = fileQuery.trim()
            val filtered = files.filter { document ->
                (selected == null || selected.matches(document.mimeType)) &&
                        (query.isEmpty() ||
                                document.fileName.contains(query, ignoreCase = true) ||
                                document.caption.contains(query, ignoreCase = true))
            }
            return filtered.sortedWith(fileComparator(sortField, sortDirection))
        }

    fun countFor(category: ChannelFileCategory): Int =
        files.count { category.matches(it.mimeType) }
}

private fun fileComparator(
    field: ChannelFileSortField,
    direction: SortDirection
): Comparator<RemoteDocument> {
    val sign = if (direction == SortDirection.ASCENDING) 1 else -1
    return Comparator { a, b ->
        val primary = when (field) {
            ChannelFileSortField.DATE -> a.dateSeconds.compareTo(b.dateSeconds)
            ChannelFileSortField.DURATION -> compareDurations(a, b, sign)
            ChannelFileSortField.NAME ->
                a.fileName.compareTo(b.fileName, ignoreCase = true)

            ChannelFileSortField.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
        }
        // Duration already applied the direction (unknown lengths stay last
        // either way); the other fields take the sign here.
        val directed = if (field == ChannelFileSortField.DURATION) primary else primary * sign
        if (directed != 0) return@Comparator directed
        // Secondary condition: the other of date/duration, newest/longest
        // first regardless of the primary direction.
        val secondary = when (field) {
            ChannelFileSortField.DURATION -> b.dateSeconds.compareTo(a.dateSeconds)
            else -> compareDurations(a, b, sign = -1)
        }
        if (secondary != 0) return@Comparator secondary
        a.fileName.compareTo(b.fileName, ignoreCase = true)
    }
}

/** Compares lengths with unknown (0) always last, in either direction. */
private fun compareDurations(a: RemoteDocument, b: RemoteDocument, sign: Int): Int = when {
    a.durationSeconds <= 0 && b.durationSeconds <= 0 -> 0
    a.durationSeconds <= 0 -> 1
    b.durationSeconds <= 0 -> -1
    else -> a.durationSeconds.compareTo(b.durationSeconds) * sign
}

class JoinedChannelsViewModel(
    private val telegramClient: TelegramClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(JoinedChannelsUiState())
    val uiState: StateFlow<JoinedChannelsUiState> = _uiState.asStateFlow()

    private var nextFromMessageId: Long = 0L

    init {
        refresh()
    }

    fun refresh() {
        _uiState.update { it.copy(loading = true, loadFailed = false) }
        viewModelScope.launch {
            try {
                val channels = telegramClient.listJoinedChannels()
                _uiState.update {
                    it.copy(loading = false, loadFailed = false, channels = channels)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    fun setChannelQuery(query: String) {
        _uiState.update { it.copy(channelQuery = query) }
    }

    fun setFileQuery(query: String) {
        _uiState.update { it.copy(fileQuery = query) }
    }

    fun setSort(field: ChannelFileSortField, direction: SortDirection) {
        _uiState.update { it.copy(sortField = field, sortDirection = direction) }
    }

    fun openChannel(channel: JoinedChannel) {
        nextFromMessageId = 0L
        _uiState.update {
            it.copy(
                selectedChannel = channel,
                category = null,
                files = emptyList(),
                endReached = false,
                fileQuery = ""
            )
        }
        loadMoreFiles()
    }

    fun openCategory(category: ChannelFileCategory) {
        _uiState.update { it.copy(category = category, fileQuery = "") }
    }

    /** Returns true when the back press was consumed inside the tree. */
    fun back(): Boolean {
        val state = _uiState.value
        return when {
            state.category != null -> {
                _uiState.update { it.copy(category = null, fileQuery = "") }
                true
            }

            // Searching from the category level shows files directly;
            // back first clears the search back to the category list.
            state.selectedChannel != null && state.fileQuery.isNotEmpty() -> {
                _uiState.update { it.copy(fileQuery = "") }
                true
            }

            state.selectedChannel != null -> {
                _uiState.update {
                    it.copy(
                        selectedChannel = null,
                        files = emptyList(),
                        endReached = false,
                        fileQuery = ""
                    )
                }
                true
            }

            else -> false
        }
    }

    fun loadMoreFiles() {
        val channel = _uiState.value.selectedChannel ?: return
        if (_uiState.value.filesLoading || _uiState.value.endReached) return
        _uiState.update { it.copy(filesLoading = true) }
        viewModelScope.launch {
            try {
                val page = telegramClient.fetchDocuments(
                    chatId = channel.chatId,
                    fromMessageId = nextFromMessageId,
                    limit = PAGE_SIZE
                )
                nextFromMessageId = page.nextFromMessageId
                _uiState.update { state ->
                    // The user may have left this channel while loading.
                    if (state.selectedChannel?.chatId != channel.chatId) {
                        state.copy(filesLoading = false)
                    } else {
                        val known = state.files.mapTo(HashSet()) { it.messageId }
                        state.copy(
                            files = state.files + page.documents.filter { it.messageId !in known },
                            filesLoading = false,
                            // A page of pure text messages maps to no
                            // documents but still advances the cursor.
                            endReached = page.nextFromMessageId == 0L
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(filesLoading = false, endReached = true) }
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 100
    }
}
