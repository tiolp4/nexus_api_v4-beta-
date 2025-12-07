package com.example.dto_chats

import kotlinx.serialization.Serializable

@Serializable
data class MarkAsReadDTO(
    val messageIds: List<Int>
)