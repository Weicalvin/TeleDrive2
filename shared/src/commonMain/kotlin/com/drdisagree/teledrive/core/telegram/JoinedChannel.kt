package com.drdisagree.teledrive.core.telegram

/**
 * A Telegram channel or supergroup the signed-in user has joined, as opposed
 * to a TeleDrive storage drive. [isChannel] distinguishes broadcast channels
 * from supergroups.
 */
data class JoinedChannel(
    val chatId: Long,
    val title: String,
    val isChannel: Boolean,
    val username: String? = null,
    val photoPath: String? = null,
    val memberCount: Int = 0
)
