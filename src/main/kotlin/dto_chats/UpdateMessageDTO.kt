package com.example.dto_chats

import kotlinx.serialization.Serializable

@Serializable
data class UpdateMessageDTO(
    val content: String
)
