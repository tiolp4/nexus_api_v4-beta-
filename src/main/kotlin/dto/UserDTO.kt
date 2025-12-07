package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class UserDTO(
    val id: Int? = null,
    val email: String,
    val passwordHash: String,
    val username: String,
    val description: String? = null,
    val avatarUrl: String? = null,
    val status: String? = "Active",
    val createdAt: String? = null
)