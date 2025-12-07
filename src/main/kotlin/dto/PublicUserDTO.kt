package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class PublicUserDTO(
    val id: Int,
    val username: String,
    val description: String? = null,
    val avatarUrl: String? = null,
    val createdAt: String
)