package com.example.dto_chats

import kotlinx.serialization.Serializable

@Serializable
data class ChatDTO(
    val id: Int,
    val userId: Int,          // Текущий пользователь
    val otherUserId: Int,     // Собеседник
    val user1Id: Int,
    val user2Id: Int,
    val user1Name: String,
    val user2Name: String,
    val user1Avatar: String?,
    val user2Avatar: String?,
    val lastMessage: ChatMessageDTO?,
    val unreadCount: Int,
    val createdAt: String
)