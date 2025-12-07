package com.example.dto

import com.example.ObjectDatabase.Users
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.ResultRow

@Serializable
data class UserResponseDTO(
    val id: Int,
    val email: String,
    val username: String,
    val description: String? = null,
    val avatarUrl: String? = null,
    val status: String,
    val createdAt: String
)

fun ResultRow.toUserResponse() = UserResponseDTO(
    id = this[Users.id],
    email = this[Users.email],
    username = this[Users.username],
    description = this[Users.description],
    avatarUrl = this[Users.avatarUrl],
    status = this[Users.status].name,
    createdAt = this[Users.createdAt].toString()
)
