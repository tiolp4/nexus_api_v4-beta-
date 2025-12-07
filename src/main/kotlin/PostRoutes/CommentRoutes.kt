package com.example.PostRoutes

import com.example.ObjectDatabase.*
import com.example.dto.*
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.transactions.transaction

fun Route.commentRoutes() {
    authenticate("auth-jwt") {
        // ================= СОЗДАНИЕ КОММЕНТАРИЯ =================
        post("/posts/{id}/comments") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@post call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val postId = call.parameters["id"]?.toIntOrNull() ?: run {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid post ID"))
            }

            println("DEBUG: Received request for post $postId from user $userId")

            val createComment = try {
                val dto = call.receive<CreateCommentDTO>()
                println("DEBUG: Parsed DTO: contentText='${dto.contentText}', parentCommentId=${dto.parentCommentId}")
                dto
            } catch (e: Exception) {
                println("DEBUG: Failed to parse JSON: ${e.message}")
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid JSON format: ${e.message}"))
            }

            if (createComment.contentText.isBlank()) {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Comment content cannot be empty"))
            }

            // Проверяем, существует ли пост
            val postExists = transaction {
                Posts.selectAll().firstOrNull { it[Posts.id] == postId } != null
            }

            if (!postExists) {
                return@post call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Post not found"))
            }

            // Если parentCommentId указан, проверяем его существование
            if (createComment.parentCommentId != null) {
                val parentCommentExists = transaction {
                    Comments.selectAll().firstOrNull {
                        it[Comments.id].value == createComment.parentCommentId
                    } != null
                }

                if (!parentCommentExists) {
                    return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Parent comment not found"))
                }
            }

            try {
                val commentId = transaction {
                    Comments.insert {
                        it[Comments.postId] = postId
                        it[Comments.userId] = userId
                        it[Comments.parentCommentId] = createComment.parentCommentId
                        it[Comments.contentText] = createComment.contentText
                        it[Comments.createdAt] = CurrentTimestamp
                        it[Comments.updatedAt] = CurrentTimestamp
                    } get Comments.id
                }

                println("DEBUG: Comment created with ID: ${commentId.value}")

                call.respond(
                    HttpStatusCode.Created,
                    CommentCreatedResponse(
                        message = "Comment created successfully",
                        commentId = commentId.value
                    )
                )
            } catch (e: Exception) {
                println("Error creating comment: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to create comment: ${e.message}"))
            }
        }


        // ================= УДАЛЕНИЕ КОММЕНТАРИЯ =================(работает)
        delete("/comments/{id}") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@delete call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val commentId = call.parameters["id"]?.toIntOrNull() ?: run {
                return@delete call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid comment ID"))
            }

            val comment = transaction {
                Comments.selectAll().firstOrNull { it[Comments.id].value == commentId }
            }

            if (comment == null) {
                return@delete call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Comment not found"))
            }

            if (comment[Comments.userId] != userId) {
                return@delete call.respond(HttpStatusCode.Forbidden, MessageResponseWithChat("You can only delete your own comments"))
            }

            try {
                transaction {
                    val childComments = Comments.selectAll()
                        .filter { it[Comments.parentCommentId] == commentId }

                    for (child in childComments) {
                        Comments.deleteWhere { Comments.id eq child[Comments.id].value }
                    }

                    // Затем удаляем сам комментарий
                    Comments.deleteWhere { Comments.id eq commentId }
                }

                call.respond(HttpStatusCode.OK, MessageResponseWithChat("Comment deleted successfully"))
            } catch (e: Exception) {
                println("Error deleting comment: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to delete comment"))
            }
        }
    }

    // ================= ПОЛУЧЕНИЕ КОММЕНТАРИЕВ К ПОСТУ (публичный) =================(работает)
    get("/posts/{id}/comments") {
        val postId = call.parameters["id"]?.toIntOrNull() ?: run {
            return@get call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid post ID"))
        }

        val postExists = transaction {
            Posts.selectAll().firstOrNull { it[Posts.id] == postId } != null
        }

        if (!postExists) {
            return@get call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Post not found"))
        }

        val includeReplies = call.request.queryParameters["includeReplies"]?.toBoolean() ?: false
        val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
        val offset = (page - 1) * limit

        try {
            val comments = transaction {
                val allComments = Comments.selectAll()
                    .filter { it[Comments.postId] == postId }

                val filteredComments = if (!includeReplies) {
                    allComments.filter { it[Comments.parentCommentId] == null }
                } else {
                    allComments
                }

                // Применяем пагинацию
                val paginatedComments = filteredComments
                    .sortedByDescending { it[Comments.createdAt] }
                    .drop(offset)
                    .take(limit)

                paginatedComments.mapNotNull { commentRow ->
                    val userId = commentRow[Comments.userId]
                    val userRow = Users.selectAll().firstOrNull { it[Users.id] == userId }

                    if (userRow != null) {
                        CommentDTO(
                            id = commentRow[Comments.id].value,
                            userId = userId,
                            username = userRow[Users.username],
                            userAvatar = userRow[Users.avatarUrl],
                            parentCommentId = commentRow[Comments.parentCommentId],
                            contentText = commentRow[Comments.contentText],
                            createdAt = commentRow[Comments.createdAt].toString(),
                            updatedAt = commentRow[Comments.updatedAt].toString()
                        )
                    } else {
                        null
                    }
                }
            }

            call.respond(comments)
        } catch (e: Exception) {
            println("Error getting comments: ${e.message}")
            e.printStackTrace()
            call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to get comments"))
        }
    }

    // ================= ПОЛУЧЕНИЕ ОТВЕТОВ НА КОММЕНТАРИЙ =================(работает)
    get("/comments/{id}/replies") {
        val commentId = call.parameters["id"]?.toIntOrNull() ?: run {
            return@get call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid comment ID"))
        }

        val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
        val offset = (page - 1) * limit

        try {
            val replies = transaction {
                // Находим все ответы на комментарий
                val replyRows = Comments.selectAll()
                    .filter { it[Comments.parentCommentId] == commentId }
                    .sortedBy { it[Comments.createdAt] }
                    .drop(offset)
                    .take(limit)

                replyRows.mapNotNull { replyRow ->
                    val userId = replyRow[Comments.userId]
                    val userRow = Users.selectAll().firstOrNull { it[Users.id] == userId }

                    if (userRow != null) {
                        CommentDTO(
                            id = replyRow[Comments.id].value,
                            userId = userId,
                            username = userRow[Users.username],
                            userAvatar = userRow[Users.avatarUrl],
                            parentCommentId = replyRow[Comments.parentCommentId],
                            contentText = replyRow[Comments.contentText],
                            createdAt = replyRow[Comments.createdAt].toString(),
                            updatedAt = replyRow[Comments.updatedAt].toString()
                        )
                    } else {
                        null
                    }
                }
            }

            call.respond(replies)
        } catch (e: Exception) {
            println("Error getting comment replies: ${e.message}")
            e.printStackTrace()
            call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to get comment replies"))
        }
    }
}

