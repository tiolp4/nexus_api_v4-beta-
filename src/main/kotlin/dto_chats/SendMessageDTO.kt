package com.example.dto_chats

import kotlinx.serialization.Serializable

@Serializable
data class SendMessageDTO(
    val receiverId: Int,
    val content: String
)