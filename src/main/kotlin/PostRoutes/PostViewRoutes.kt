package com.example.PostRoutes


import com.example.ObjectDatabase.*
import com.example.dto.MessageResponseWithChat
import com.example.dto.PostDetailDTO
import com.example.dto.PostFeedItemDTO
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction

fun Route.postViewRoutes() {
    // ================= ПОЛУЧЕНИЕ ПОСТА ПО ID (публичный) =================(исправлен)
    get("/posts/{id}") {
        val postId = call.parameters["id"]?.toIntOrNull()
            ?: return@get call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid post ID"))

        try {
            // Находим пост
            val post = transaction {
                Posts.selectAll().firstOrNull { it[Posts.id] == postId }
            } ?: return@get call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Post not found"))

            val userId = post[Posts.userId]

            // Отладочный вывод
            println("DEBUG: Found post with ID: $postId, userId: $userId")

            // Находим пользователя
            val user = transaction {
                Users.selectAll().firstOrNull { it[Users.id] == userId }
            } ?: return@get call.respond(HttpStatusCode.InternalServerError,
                MessageResponseWithChat("User not found for post (user ID: $userId)"))

            // Получаем количество лайков
            val likesCount = transaction {
                PostLikes.selectAll().count { it[PostLikes.post_id] == postId }.toInt()
            }

            // Получаем количество комментариев
            val commentsCount = transaction {
                Comments.selectAll().count { it[Comments.postId] == postId }.toInt()
            }

            // Проверяем, лайкал ли текущий пользователь
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)

            val isLiked = if (currentUserId != null) {
                transaction {
                    PostLikes.selectAll().any {
                        it[PostLikes.post_id] == postId && it[PostLikes.user_id] == currentUserId
                    }
                }
            } else false

            // Создаем DTO
            val response = PostDetailDTO(
                id = post[Posts.id],
                userId = userId,
                username = user[Users.username],
                userAvatar = user[Users.avatarUrl],
                contentText = post[Posts.contentText],
                imageUrl = post[Posts.imageUrl],
                createdAt = post[Posts.createdAt].toString(),
                updatedAt = post[Posts.updatedAt].toString(),
                likesCount = likesCount,
                commentsCount = commentsCount,
                isLiked = isLiked
            )

            call.respond(response)
        } catch (e: Exception) {
            println("ERROR: ${e.message}")
            e.printStackTrace()
            call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Internal server error: ${e.message}"))
        }
    }




    // ================= ПОЛУЧЕНИЕ ВСЕХ ПОСТОВ (альтернатива ленте) =================(исправлен)
    get("/posts") {
        val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
        val offset = (page - 1) * limit

        val posts = transaction {
            Posts
                .join(Users, JoinType.INNER, onColumn = Posts.userId, otherColumn = Users.id)
                .selectAll()
                .orderBy(Posts.createdAt, SortOrder.DESC)
                .limit(limit).offset(offset.toLong())
                .map { row ->
                    val postId = row[Posts.id]

                    val likesCount = PostLikes.select ( PostLikes.post_id eq postId ).count()
                    val commentsCount = Comments.select ( Comments.postId eq postId ).count()

                    PostFeedItemDTO(
                        id = postId,
                        userId = row[Posts.userId],
                        username = row[Users.username],
                        userAvatar = row[Users.avatarUrl],
                        contentText = row[Posts.contentText],
                        imageUrl = row[Posts.imageUrl],
                        createdAt = row[Posts.createdAt].toString(),
                        updatedAt = row[Posts.updatedAt].toString(),
                        likesCount = likesCount.toInt(),
                        commentsCount = commentsCount.toInt()
                    )
                }
        }

        call.respond(posts)
    }

}