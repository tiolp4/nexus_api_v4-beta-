package com.example.routes

import com.example.ObjectDatabase.Users
import com.example.auth.JwtService
import com.example.dto.AuthRequestDTO
import com.example.dto.AuthResponseDTO
import com.example.dto.RegisterResponseDTO
import com.example.dto.UserDTO
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.exceptions.ExposedSQLException
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.mindrot.jbcrypt.BCrypt

fun Route.authRoutes() {

    post("/register") {
        val userDTO = try {
            call.receive<UserDTO>()
        } catch (e: ContentTransformationException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Некорректные данные"))
            return@post
        }

        val emailLower = userDTO.email.trim().lowercase()

        // Валидация данных
        if (emailLower.isBlank() || userDTO.passwordHash.isBlank() || userDTO.username.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Все поля обязательны"))
            return@post
        }

        try {
            val userId = transaction {
                val hashedPassword = BCrypt.hashpw(userDTO.passwordHash, BCrypt.gensalt())
                println("HASHED PASSWORD BEFORE INSERT: $hashedPassword")

                val id = Users.insert {
                    it[Users.email] = emailLower
                    it[Users.passwordHash] = hashedPassword
                    it[Users.username] = userDTO.username
                    it[Users.description] = userDTO.description ?: ""
                } get Users.id

                id
            }

            println("REGISTER RAW PASSWORD: ${userDTO.passwordHash}")
            println("EMAIL RAW: ${userDTO.email}")

            call.respond(
                HttpStatusCode.Created,
                RegisterResponseDTO(id = userId, email = emailLower)
            )

        } catch (e: ExposedSQLException) {
            when {
                e.message?.contains("users_email_key") == true ||
                        e.message?.contains("duplicate key value violates unique constraint") == true -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        mapOf("error" to "Email уже занят")
                    )
                }
                e.message?.contains("users_username_key") == true -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        mapOf("error" to "Имя пользователя уже занято")
                    )
                }
                else -> {
                    println("Database error: ${e.message}")
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        mapOf("error" to "Внутренняя ошибка сервера")
                    )
                }
            }
            return@post
        } catch (e: Exception) {
            println("Unexpected error: ${e.message}")
            call.respond(
                HttpStatusCode.InternalServerError,
                mapOf("error" to "Внутренняя ошибка сервера")
            )
            return@post
        }
    }



    post("/login") {
        val authRequest = call.receive<AuthRequestDTO>()
        val emailLower = authRequest.email.trim().replace("\\s+".toRegex(), "").lowercase()
        println("LOGIN ATTEMPT: '$emailLower'")

        // Ищем пользователя в базе (включая все нужные поля)
        val userRow = transaction {
            Users.selectAll().firstOrNull { row ->
                row[Users.email].equals(emailLower, ignoreCase = true)
            }
        }

        if (userRow == null) {
            println("LOGIN FAILED: user not found for email ${authRequest.email}")
            call.respond(HttpStatusCode.Unauthorized, "Неверный email или пароль")
            return@post
        }

        val userId = userRow[Users.id]
        val userEmail = userRow[Users.email]
        val username = userRow[Users.username]
        val passwordHash = userRow[Users.passwordHash]

        println("FOUND USER: $userEmail")
        println("STORED HASH: $passwordHash")

        if (!BCrypt.checkpw(authRequest.password, passwordHash)) {
            println("LOGIN FAILED: incorrect password for email ${authRequest.email}")
            call.respond(HttpStatusCode.Unauthorized, "Неверный email или пароль")
            return@post
        }

        val token = JwtService.generateToken(userId, username)

        call.respond(
            AuthResponseDTO(
                token = token,
                userId = userId,
                username = username
            )
        )
        println("LOGIN SUCCESS: $userEmail")
    }
}
