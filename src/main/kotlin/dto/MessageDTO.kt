package com.example.dto

data class MessageDTO(
    val id: Int? = null,
    val chatId: Int,
    val senderId: Int,
    val contentText: String,
    val isRead: Boolean = false,
    val createdAt: String? = null
)
