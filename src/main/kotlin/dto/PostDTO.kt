package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class PostDTO(
    val id: Long? = null,
    val userId: Long,
    val contentText: String,
    val imageUrl: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class CreatePostDTO(
    val contentText: String,
    val imageUrl: String? = null
)

@Serializable
data class UpdatePostDTO(
    val contentText: String? = null,
    val imageUrl: String? = null
)


@Serializable
data class PostResponseDTO(
    val message: String,
    val postId: Int
)

@Serializable
data class MessageResponseWithChat(val message: String)

@Serializable
data class PostCreatedResponse(val message: String, val postId: Int)

@Serializable
data class PostUpdateRequest(
    val contentText: String
)