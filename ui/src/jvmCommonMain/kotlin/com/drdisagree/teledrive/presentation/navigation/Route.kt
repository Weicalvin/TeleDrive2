package com.drdisagree.teledrive.presentation.navigation

import kotlinx.serialization.Serializable

sealed interface Route {

    @Serializable
    data object Onboarding : Route

    @Serializable
    data object Home : Route

    @Serializable
    data class Files(
        val folderId: String? = null,
        val focusFileId: String? = null
    ) : Route

    @Serializable
    data object Gallery : Route

    @Serializable
    data class GalleryAlbum(val folderId: String?, val title: String) : Route

    @Serializable
    /**
     * The fields besides [fileId] reproduce the grid's list, so paging sideways keeps the order the
     * user saw.
     */
    data class Preview(
        val fileId: String,
        val mediaOnly: Boolean = false,
        val folderId: String? = null,
        val filterByFolder: Boolean = false,
        val nameQuery: String? = null,
        val categories: String? = null,
        val favoritesOnly: Boolean = false,
        val availableOfflineOnly: Boolean = false,
        val hiddenOnly: Boolean = false,
        val archivedOnly: Boolean = false,
        val sortField: String? = null,
        val sortDescending: Boolean = false
    ) : Route

    @Serializable
    data object Transfers : Route

    @Serializable
    data class Search(val category: String? = null) : Route

    @Serializable
    data object Trash : Route

    @Serializable
    data object Channels : Route

    /** Joined Telegram channels/supergroups (bottom navigation tab). */
    @Serializable
    data object JoinedChannels : Route

    /** Plays one media message from a joined channel, streamed via TDLib. */
    @Serializable
    data class ChannelMedia(
        val chatId: Long,
        val messageId: Long,
        val remoteFileId: String,
        val title: String,
        val mimeType: String
    ) : Route

    /** Plays one local device video file. */
    @Serializable
    data class LocalMedia(
        val path: String,
        val title: String,
        val mimeType: String
    ) : Route

    @Serializable
    data class NoteEditor(
        val fileId: String? = null,
        val folderId: String? = null,
        val title: String? = null,
        val sharedText: String? = null
    ) : Route

    @Serializable
    data class Collection(val type: String) : Route

    /** Network resources: DLNA / FTP / WebDAV / SMB / SFTP servers. */
    @Serializable
    data object Network : Route

    /** Playlists: favorites, URL, recent, custom lists. */
    @Serializable
    data object Playlist : Route

    /** Plays one network media URL (http/https/ftp/sftp/smb). */
    @Serializable
    data class NetworkMedia(
        val url: String,
        val title: String,
        val mimeType: String
    ) : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data class SettingsSection(val section: String) : Route

    @Serializable
    data object Exclusions : Route

    @Serializable
    data object Proxy : Route
}
