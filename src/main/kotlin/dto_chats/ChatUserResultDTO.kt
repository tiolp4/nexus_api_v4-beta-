package com.example.dto_chats

import kotlinx.serialization.Serializable

@Serializable
data class ChatUserResultDTO(
    val id: Int,
    val username: String,
    val avatarUrl: String?,
    val online: Boolean = false
)