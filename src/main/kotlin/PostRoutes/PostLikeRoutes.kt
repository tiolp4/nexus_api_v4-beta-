package com.example.PostRoutes

import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq


import com.example.ObjectDatabase.*
import com.example.dto.MessageResponseWithChat
import com.example.dto.PostLikeResponse
import com.example.dto.UserLikeDTO
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import kotlin.collections.mapOf

fun Route.postLikeRoutes() {
    authenticate("auth-jwt") {
        // ================= ДОБАВЛЕНИЕ ЛАЙКА К ПОСТУ =================(рабочий)
        post("/posts/{id}/like") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)?.toLong()
                ?: throw IllegalStateException("No user ID")

            val postId = call.parameters["id"]?.toLongOrNull() ?: run {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid post ID"))
                return@post
            }

            // Проверяем, существует ли пост
            val postExists = transaction {
                Posts.select ( Posts.id eq postId.toInt() ).count() > 0
            }

            if (!postExists) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "Post not found"))
                return@post
            }

            // Проверяем, не лайкнул ли уже пользователь этот пост
            val alreadyLiked = transaction {
                PostLikes.select (
                    (PostLikes.post_id eq postId.toInt()) and (PostLikes.user_id eq userId.toInt())
                ).count() > 0
            }

            if (alreadyLiked) {
                call.respond(HttpStatusCode.Conflict, mapOf("error" to "You have already liked this post"))
                return@post
            }

            try {
                transaction {
                    PostLikes.insert {
                        it[PostLikes.post_id] = postId.toInt()
                        it[PostLikes.user_id] = userId.toInt()
                    }
                }

                call.respond(HttpStatusCode.Created, mapOf("message" to "Post liked successfully"))
            } catch (e: Exception) {
                println("Error liking post: ${e.message}")
                call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Failed to like post"))
            }
        }

        // ================= УДАЛЕНИЕ ЛАЙКА С ПОСТА =================(рабочий)
        delete("/posts/{id}/like") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)?.toLong()
                ?: throw IllegalStateException("No user ID")

            val postId = call.parameters["id"]?.toLongOrNull() ?: run {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid post ID"))
                return@delete
            }

            try {
                val deletedCount = transaction {
                    PostLikes.deleteWhere {
                        (PostLikes.post_id eq postId.toInt()) and (PostLikes.user_id eq userId.toInt())
                    }
                }

                if (deletedCount > 0) {
                    call.respond(HttpStatusCode.OK, mapOf("message" to "Like removed successfully"))
                } else {
                    call.respond(HttpStatusCode.NotFound, mapOf("error" to "Like not found"))
                }
            } catch (e: Exception) {
                println("Error removing like: ${e.message}")
                call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Failed to remove like"))
            }
        }

        // ================= ПОЛУЧЕНИЕ ЛАЙКОВ ПОСТА =================(исправлен)
        get("/posts/{id}/likes") {
            val postId = call.parameters["id"]?.toIntOrNull() ?: run {
                call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid post ID"))
                return@get
            }

            // Проверяем существование поста
            val postExists = transaction {
                Posts.selectAll().firstOrNull { it[Posts.id] == postId } != null
            }

            if (!postExists) {
                call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Post not found"))
                return@get
            }

            val likes = transaction {
                // Получаем все лайки для поста
                val likeRows = PostLikes.selectAll()
                    .filter { it[PostLikes.post_id] == postId }
                    .sortedByDescending { it[PostLikes.created_at] }

                // Создаем список DTO
                likeRows.mapNotNull { likeRow ->
                    val userId = likeRow[PostLikes.user_id]

                    // Находим пользователя
                    val userRow = Users.selectAll().firstOrNull { it[Users.id] == userId }

                    if (userRow != null) {
                        PostLikeResponse(
                            id = likeRow[PostLikes.id].value,
                            userId = userId,
                            username = userRow[Users.username],
                            userAvatar = userRow[Users.avatarUrl],
                            createdAt = likeRow[PostLikes.created_at].toString()
                        )
                    } else {
                        null // Пропускаем лайки от несуществующих пользователей
                    }
                }
            }

            call.respond(likes)
        }

        // ================= ПОЛЬЗОВАТЕЛИ, КОТОРЫМ ПОНРАВИЛСЯ ПОСТ =================(исправлен)
        get("/posts/{id}/likes/users") {
            val postId = call.parameters["id"]?.toIntOrNull() ?: run {
                call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid post ID"))
                return@get
            }

            // Проверяем существование поста
            val postExists = transaction {
                Posts.selectAll().firstOrNull { it[Posts.id] == postId } != null
            }

            if (!postExists) {
                call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Post not found"))
                return@get
            }

            try {
                val users = transaction {
                    // Получаем всех пользователей, которые лайкнули пост
                    PostLikes.selectAll()
                        .filter { it[PostLikes.post_id] == postId }
                        .map { likeRow ->
                            val userId = likeRow[PostLikes.user_id]

                            // Находим информацию о пользователе
                            val userRow = Users.selectAll().firstOrNull { it[Users.id] == userId }

                            if (userRow != null) {
                                // Создаем DTO для пользователя
                                UserLikeDTO(
                                    id = userId,
                                    username = userRow[Users.username],
                                    avatarUrl = userRow[Users.avatarUrl]
                                )
                            } else {
                                null
                            }
                        }
                        .filterNotNull()
                        .distinctBy { it.id } // Убираем дубликаты, если есть
                }

                call.respond(users)
            } catch (e: Exception) {
                println("Error getting users who liked post $postId: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to get users"))
            }
        }
    }
}