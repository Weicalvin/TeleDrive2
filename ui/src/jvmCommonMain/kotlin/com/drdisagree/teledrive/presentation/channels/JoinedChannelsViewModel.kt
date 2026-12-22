package com.drdisagree.teledrive.presentation.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.telegram.JoinedChannel
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.core.telegram.TelegramClient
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

data class JoinedChannelsUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val channels: List<JoinedChannel> = emptyList(),
    /** Non-null once a channel is opened (category level). */
    val selectedChannel: JoinedChannel? = null,
    /** Non-null once a category is opened (file level). */
    val category: ChannelFileCategory? = null,
    val files: List<RemoteDocument> = emptyList(),
    val filesLoading: Boolean = false,
    val endReached: Boolean = false
) {
    val visibleFiles: List<RemoteDocument>
        get() = category?.let { selected -> files.filter { selected.matches(it.mimeType) } }
            ?: files

    fun countFor(category: ChannelFileCategory): Int =
        files.count { category.matches(it.mimeType) }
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

    fun openChannel(channel: JoinedChannel) {
        nextFromMessageId = 0L
        _uiState.update {
            it.copy(
                selectedChannel = channel,
                category = null,
                files = emptyList(),
                endReached = false
            )
        }
        loadMoreFiles()
    }

    fun openCategory(category: ChannelFileCategory) {
        _uiState.update { it.copy(category = category) }
    }

    /** Returns true when the back press was consumed inside the tree. */
    fun back(): Boolean {
        val state = _uiState.value
        return when {
            state.category != null -> {
                _uiState.update { it.copy(category = null) }
                true
            }

            state.selectedChannel != null -> {
                _uiState.update {
                    it.copy(selectedChannel = null, files = emptyList(), endReached = false)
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
