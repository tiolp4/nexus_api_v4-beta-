package com.example.routes

import com.example.ObjectDatabase.Users
import com.example.ObjectDatabase.UserStatus
import com.example.dto.*
import io.ktor.http.*
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.http.content.streamProvider
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.transactions.transaction
import org.mindrot.jbcrypt.BCrypt
import java.io.File

fun Route.profileRoutes() {
    val uploadDir = File("uploads")
    if (!uploadDir.exists()) {
        uploadDir.mkdirs()
    }
    authenticate("auth-jwt") {
        // ================= Получить профиль текущего пользователя =================(работает)
        get("/me") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class) ?: throw IllegalStateException("No user ID")

            val userColumns = listOf(
                Users.id,
                Users.email,
                Users.username,
                Users.description,
                Users.avatarUrl,
                Users.status,
                Users.createdAt
            )
            val user = transaction {
                // Используем select() для выбора конкретных столбцов
                Users.select(userColumns)
                    // Используем where() для добавления условий фильтрации
                    .where { Users.id eq userId }
                    .singleOrNull()
            }
            if (user == null) {
                call.respond(HttpStatusCode.NotFound, "Пользователь не найден")
            } else {
                call.respond(
                    UserResponseDTO(
                        id = user[Users.id],
                        email = user[Users.email],
                        username = user[Users.username],
                        description = user[Users.description],
                        avatarUrl = user[Users.avatarUrl],
                        status = user[Users.status].toString(),
                        createdAt = user[Users.createdAt].toString()
                    )
                )
            }
        }

        // ================= Обновить профиль =================(работает)
        put("/me") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class) ?: throw IllegalStateException("No user ID")

            val updateRequest = call.receive<UserUpdateDTO>()

            try {
                transaction {
                    if (updateRequest.username != null) {
                        val existingUser = Users.select (
                            (Users.username eq updateRequest.username) and (Users.id neq userId)
                        ).singleOrNull()
                        if (existingUser != null) {
                            throw IllegalStateException("Username already taken")
                        }
                    }

                    Users.update({ Users.id eq userId }) {
                        updateRequest.username?.let { username -> it[Users.username] = username }
                        updateRequest.description?.let { description -> it[Users.description] = description }
                        updateRequest.avatarUrl?.let { avatarUrl -> it[Users.avatarUrl] = avatarUrl }
                    }
                }

                call.respond(HttpStatusCode.OK, mapOf("message" to "Профиль обновлен"))
            } catch (e: IllegalStateException) {
                call.respond(HttpStatusCode.Conflict, e.message ?: "Конфликт данных")
            } catch (e: Exception) {
                call.respond(HttpStatusCode.InternalServerError, "Ошибка при обновлении профиля")
            }
        }
        //работает
        put("/me/password") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class) ?: throw IllegalStateException("No user ID")

            // Обработка ошибок десериализации
            val passwordRequest = try {
                call.receive<ChangePasswordDTO>()
            } catch (e: ContentTransformationException) {
                call.respond(HttpStatusCode.BadRequest, mapOf(
                    "error" to "Некорректный формат данных",
                    "details" to "Ожидается {currentPassword: string, newPassword: string}"
                ))
                return@put
            }

            // Валидация
            if (passwordRequest.currentPassword.isBlank() || passwordRequest.newPassword.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, mapOf(
                    "error" to "Поля пароля не могут быть пустыми"
                ))
                return@put
            }

            if (passwordRequest.newPassword.length < 6) {
                call.respond(HttpStatusCode.BadRequest, mapOf(
                    "error" to "Новый пароль должен содержать минимум 6 символов"
                ))
                return@put
            }

            // Получаем текущий хеш пароля
            val currentPasswordHash = try {
                transaction {
                    Users.selectAll()
                        .where { Users.id eq userId }
                        .singleOrNull()
                        ?.get(Users.passwordHash)
                }
            } catch (e: NoSuchElementException) {
                call.respond(HttpStatusCode.NotFound, "Пользователь не найден")
                return@put
            }

            if (currentPasswordHash == null) {
                call.respond(HttpStatusCode.NotFound, "Пользователь не найден")
                return@put
            }

            // Проверяем текущий пароль
            if (!BCrypt.checkpw(passwordRequest.currentPassword, currentPasswordHash)) {
                call.respond(HttpStatusCode.Unauthorized, mapOf(
                    "error" to "Неверный текущий пароль"
                ))
                return@put
            }

            // Хэшируем новый пароль
            val newPasswordHash = BCrypt.hashpw(passwordRequest.newPassword, BCrypt.gensalt())

            // Обновляем пароль в базе
            try {
                transaction {
                    Users.update({ Users.id eq userId }) {
                        it[Users.passwordHash] = newPasswordHash
                    }
                }
            } catch (e: Exception) {
                call.respond(HttpStatusCode.InternalServerError, mapOf(
                    "error" to "Ошибка при обновлении пароля"
                ))
                return@put
            }

            // Успешный ответ
            call.respond(HttpStatusCode.OK, mapOf(
                "message" to "Пароль успешно изменен"
            ))
        }
        //работает
        post("/me/avatar") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: throw IllegalStateException("No user ID")

            val multipart = call.receiveMultipart()
            var avatarUrl: String? = null

            multipart.forEachPart { part ->
                if (part is PartData.FileItem) {
                    val bytes = part.streamProvider().readBytes()
                    val fileName = "${userId}_${part.originalFileName}"
                    val file = File(uploadDir, fileName)
                    file.writeBytes(bytes)
                    avatarUrl = "/uploads/$fileName"
                }
                part.dispose()
            }

            if (avatarUrl == null) {
                call.respond(HttpStatusCode.BadRequest, mapOf("message" to "Файл не загружен"))
                return@post
            }

            transaction {
                Users.update({ Users.id eq userId }) {
                    it[Users.avatarUrl] = avatarUrl!!
                }
            }

            call.respond(HttpStatusCode.OK, mapOf(
                "message" to "Аватар обновлен",
                "avatarUrl" to avatarUrl
            ))
        }
        //работает
        delete("/me/avatar") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class) ?: throw IllegalStateException("No user ID")

            transaction {
                Users.update({ Users.id eq userId }) {
                    it[Users.avatarUrl] = null
                }
            }

            call.respond(HttpStatusCode.OK, mapOf("message" to "Аватар удален"))
        }

    }
}
