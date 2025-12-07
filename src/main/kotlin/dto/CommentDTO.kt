package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class CommentDTO(
    val id: Int,
    val userId: Int,
    val username: String,
    val userAvatar: String?,
    val parentCommentId: Int?,
    val contentText: String,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class CreateCommentDTO(
    val contentText: String,
    val parentCommentId: Int? = null
)

@Serializable
data class UpdateCommentDTO(
    val contentText: String
)
@Serializable
data class CommentCreatedResponse(
    val message: String,
    val commentId: Int
)