package com.example.repository

import com.example.ObjectDatabase.UserStatus
import com.example.ObjectDatabase.Users
import com.example.dto.PublicUserProfileDTO
import com.example.dto.PublicUserProfileIdDTO
import com.example.dto.PublicUsernameDTO
import com.example.dto.UserResponseDTO
import com.example.dto.toUserResponse
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction

class UserRepository {

    fun getPublicProfileByUsername(username: String): PublicUserProfileDTO? = transaction {
        val query = Users.selectAll().where { Users.username eq username }

        val row = query.firstOrNull() ?: return@transaction null

        PublicUserProfileDTO(
            username = row[Users.username],
            avatarUrl = row[Users.avatarUrl],
            description = row[Users.description],
            onlineStatus = if (row[Users.status] == UserStatus.Active) "Online" else "Offline"
        )
    }

    fun getPublicProfileById(userId: Long): PublicUserProfileIdDTO? = transaction {
        Users.selectAll()
            .where { Users.id eq userId.toInt() }
            .singleOrNull()
            ?.let { row ->
                PublicUserProfileIdDTO(
                    id = row[Users.id].toLong(),
                    username = row[Users.username],
                    avatarUrl = row[Users.avatarUrl],
                    description = row[Users.description],
                    onlineStatus = if (row[Users.status] == UserStatus.Active) "Online" else "Offline",
                    createdAt = row[Users.createdAt].toString()
                )
            }
    }
}