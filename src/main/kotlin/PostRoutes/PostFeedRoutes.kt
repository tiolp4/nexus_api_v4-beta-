package com.example.PostRoutes

import com.example.ObjectDatabase.*
import com.example.dto.MessageResponseWithChat
import com.example.dto.PostFeedItemDTO
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction

fun Route.postFeedRoutes() {
    // ================= ПОИСК ПОСТОВ =================(исправлен работает с параметром ?q=текст)
    get("/posts/search") {
        val query = call.request.queryParameters["q"]

        // Добавим логирование для отладки
        println("DEBUG: Search query received = '$query'")
        println("DEBUG: All query parameters = ${call.request.queryParameters.entries()}")

        if (query.isNullOrBlank()) {
            call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Search query is required"))
            return@get
        }

        if (query.length < 3) {
            call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Search query must be at least 3 characters"))
            return@get
        }

        val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
        val offset = (page - 1) * limit

        try {
            println("DEBUG: Searching for '$query', page=$page, limit=$limit")

            val posts = transaction {
                // Простой и надежный подход
                val allPosts = Posts.selectAll()
                    .filter {
                        it[Posts.contentText].lowercase().contains(query.lowercase())
                    }
                    .sortedByDescending { it[Posts.createdAt] }
                    .drop(offset)
                    .take(limit)

                allPosts.mapNotNull { postRow ->
                    val postId = postRow[Posts.id]
                    val userId = postRow[Posts.userId]

                    // Находим пользователя
                    val userRow = Users.selectAll().firstOrNull { it[Users.id] == userId }

                    if (userRow != null) {
                        val likesCount = PostLikes.selectAll().count { it[PostLikes.post_id] == postId }
                        val commentsCount = Comments.selectAll().count { it[Comments.postId] == postId }

                        PostFeedItemDTO(
                            id = postId,
                            userId = userId,
                            username = userRow[Users.username],
                            userAvatar = userRow[Users.avatarUrl],
                            contentText = postRow[Posts.contentText],
                            imageUrl = postRow[Posts.imageUrl],
                            createdAt = postRow[Posts.createdAt].toString(),
                            updatedAt = postRow[Posts.updatedAt].toString(),
                            likesCount = likesCount,
                            commentsCount = commentsCount
                        )
                    } else {
                        println("DEBUG: User not found for post $postId, userId=$userId")
                        null
                    }
                }
            }

            println("DEBUG: Found ${posts.size} posts")
            call.respond(posts)

        } catch (e: Exception) {
            println("ERROR in search: ${e.message}")
            e.printStackTrace()
            call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to search posts"))
        }
    }

    // ================= ПОСТЫ КОНКРЕТНОГО ПОЛЬЗОВАТЕЛЯ =================
    get("/users/{id}/posts") {
        val userId = call.parameters["id"]?.toIntOrNull() ?: run {
            call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid user ID"))
            return@get
        }

        // Проверяем существование пользователя
        val userExists = transaction {
            Users.selectAll().firstOrNull { it[Users.id] == userId } != null
        }

        if (!userExists) {
            call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("User not found"))
            return@get
        }

        val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
        val offset = (page - 1) * limit

        try {
            val posts = transaction {
                // Альтернативный подход без сложного JOIN
                val userPosts = Posts.selectAll()
                    .filter { it[Posts.userId] == userId }
                    .sortedByDescending { it[Posts.createdAt] }
                    .drop(offset)
                    .take(limit)

                userPosts.mapNotNull { postRow ->
                    val postId = postRow[Posts.id]

                    // Находим пользователя
                    val userRow = Users.selectAll().firstOrNull { it[Users.id] == userId }

                    if (userRow != null) {
                        val likesCount = PostLikes.selectAll().count { it[PostLikes.post_id] == postId }
                        val commentsCount = Comments.selectAll().count { it[Comments.postId] == postId }

                        PostFeedItemDTO(
                            id = postId,
                            userId = userId,
                            username = userRow[Users.username],
                            userAvatar = userRow[Users.avatarUrl],
                            contentText = postRow[Posts.contentText],
                            imageUrl = postRow[Posts.imageUrl],
                            createdAt = postRow[Posts.createdAt].toString(),
                            updatedAt = postRow[Posts.updatedAt].toString(),
                            likesCount = likesCount,
                            commentsCount = commentsCount
                        )
                    } else {
                        null
                    }
                }
            }

            if (posts.isEmpty()) {
                call.respond(HttpStatusCode.OK, emptyList<PostFeedItemDTO>())
            } else {
                call.respond(posts)
            }
        } catch (e: Exception) {
            println("Error getting user posts: ${e.message}")
            e.printStackTrace()
            call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to get user posts"))
        }
    }
}