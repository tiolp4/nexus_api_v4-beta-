package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class PostLikeDTO(
    val id: Long? = null,
    val postId: Long,
    val userId: Long,
    val createdAt: String? = null
)
@Serializable
data class PostLikeResponse(
    val id: Int,
    val userId: Int,
    val username: String,
    val userAvatar: String?,
    val createdAt: String
)

@Serializable
data class UserLikeDTO(
    val id: Int,
    val username: String,
    val avatarUrl: String?
)