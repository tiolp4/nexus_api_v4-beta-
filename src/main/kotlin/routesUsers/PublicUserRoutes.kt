package com.example.routes

import com.example.ObjectDatabase.Users
import com.example.ObjectDatabase.UserStatus
import com.example.dto.PublicUserDTO
import com.example.dto.PublicUserProfileDTO
import com.example.dto.UserResponseDTO
import com.example.repository.UserRepository
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.like
import org.jetbrains.exposed.sql.transactions.transaction

fun Route.publicUserRoutes() {
    val userRepository = UserRepository()
    get("/users/{username}") {
        val usernameParam = call.parameters["username"] ?: run {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Username is required"))
            return@get
        }

        val userProfile = userRepository.getPublicProfileByUsername(usernameParam)

        if (userProfile == null) {
            call.respond(HttpStatusCode.NotFound, mapOf("error" to "User not found"))
            return@get
        }

        call.respond(userProfile)
    }
    get("/users/{id}") {
        val idParam = call.parameters["id"] ?: run {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "User ID is required"))
            return@get
        }

        val userId = try {
            idParam.toLong()
        } catch (e: NumberFormatException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid user ID format"))
            return@get
        }

        val userProfile = userRepository.getPublicProfileById(userId)

        if (userProfile == null) {
            call.respond(HttpStatusCode.NotFound, mapOf("error" to "User not found"))
            return@get
        }

        call.respond(userProfile)
    }
    // ================= Поиск пользователей =================(рабочий)
    get("/users") {
        val usernameQuery = call.request.queryParameters["username"]
        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20

        val users = try {
            transaction {
                val query = if (!usernameQuery.isNullOrBlank()) {
                    Users.select ( Users.username like "%$usernameQuery%" )
                } else {
                    Users.selectAll()
                }

                query.limit(limit).map { userRow ->
                    PublicUserDTO(
                        id = userRow[Users.id],
                        username = userRow[Users.username],
                        description = userRow[Users.description],
                        avatarUrl = userRow[Users.avatarUrl],
                        createdAt = userRow[Users.createdAt].toString()
                    )
                }
            }
        } catch (e: Exception) {
            println("Ошибка при поиске пользователей: ${e.message}")
            emptyList()
        }

        call.respond(users)
    }

    // ================= Проверить доступность username =================
    get("/users/check-username/{username}") {
        val username = call.parameters["username"]
            ?: return@get call.respond(HttpStatusCode.BadRequest, "Username не указан")

        val isAvailable = try {
            transaction {
                Users.select ( Users.username eq username ).empty()
            }
        } catch (e: Exception) {
            println("Ошибка проверки username: ${e.message}")
            true
        }

        call.respond(mapOf(
            "username" to username,
            "available" to isAvailable
        ))
    }

    // ================= Проверить доступность email =================
    get("/users/check-email/{email}") {
        val email = call.parameters["email"]?.lowercase()
            ?: return@get call.respond(HttpStatusCode.BadRequest, "Email не указан")

        val isAvailable = transaction {
            Users.select ( (Users.email eq email) and (Users.status eq UserStatus.Active) )
                .singleOrNull() == null
        }

        call.respond(mapOf(
            "email" to email,
            "available" to isAvailable
        ))
    }

}