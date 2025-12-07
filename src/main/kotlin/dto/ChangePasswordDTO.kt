package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class ChangePasswordDTO(
    val currentPassword: String,
    val newPassword: String
)