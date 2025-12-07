package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class PostDetailDTO(
    val id: Int,
    val userId: Int,
    val username: String,
    val userAvatar: String?,
    val contentText: String,
    val imageUrl: String?,
    val createdAt: String,
    val updatedAt: String,
    val likesCount: Int,
    val commentsCount: Int,
    val isLiked: Boolean
)
