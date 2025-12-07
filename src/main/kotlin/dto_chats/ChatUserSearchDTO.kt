package com.example.dto_chats

import kotlinx.serialization.Serializable

@Serializable
data class ChatUserSearchDTO(
    val query: String,
    val excludeIds: List<Int> = emptyList(),
    val page: Int = 1,
    val limit: Int = 20
)