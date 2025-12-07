package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class PublicUserProfileDTO(
    val username: String,
    val avatarUrl: String? = null,
    val description: String? = null,
    val onlineStatus: String // "Online" или "Offline"
)


data class PublicUserProfileIdDTO(
    val id: Long,
    val username: String,
    val avatarUrl: String?,
    val description: String?,
    val onlineStatus: String,
    val createdAt: String
)