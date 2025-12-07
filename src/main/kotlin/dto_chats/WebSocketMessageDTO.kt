// Создайте новый файл WebSocketDTO.kt
package com.example.dto

import com.example.dto_chats.ChatMessageDTO
import kotlinx.serialization.Serializable

@Serializable
data class WebSocketMessageDTO(
    val type: String,
    val chatId: Int? = null,
    val receiverId: Int? = null,
    val content: String? = null,
    val data: WebSocketDataDTO? = null
)

@Serializable
data class WebSocketDataDTO(
    val isTyping: Boolean? = null,
    val messageIds: List<Int>? = null,
    val timestamp: Long? = null
)

@Serializable
data class WebSocketResponseDTO(
    val type: String,
    val success: Boolean = true,
    val message: String? = null,
    val chatMessage: ChatMessageDTO? = null,
    val data: WebSocketDataDTO? = null,
    val error: String? = null
)