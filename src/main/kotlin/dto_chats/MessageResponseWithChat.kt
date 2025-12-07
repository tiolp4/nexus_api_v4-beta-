package com.example.dto_chats

import kotlinx.serialization.Serializable

@Serializable
data class MessageResponseWithChat(
    val message: String,
    val messageId: Int? = null,
    val chatId: Int? = null
)