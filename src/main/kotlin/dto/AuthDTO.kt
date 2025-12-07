package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class AuthRequestDTO(
    val email: String,
    val password: String
)
@Serializable
data class AuthResponseDTO(
    val token: String,
    val userId: Int,
    val username: String
)

@Serializable
data class RegisterResponseDTO(
    val id: Int,
    val email: String
)
