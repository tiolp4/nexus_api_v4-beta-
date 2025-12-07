package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class UserUpdateDTO(
    val username: String? = null,
    val description: String? = null,
    val avatarUrl: String? = null
)