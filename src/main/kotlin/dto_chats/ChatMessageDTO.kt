package com.example.dto_chats

import kotlinx.serialization.Serializable

@Serializable
data class ChatMessageDTO(
    val id: Int,
    val chatId: Int,
    val senderId: Int,
    val receiverId: Int,
    val content: String,
    val isRead: Boolean,
    val createdAt: String,
    val updatedAt: String
)