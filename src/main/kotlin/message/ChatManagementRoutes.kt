package com.example.message

import com.example.ObjectDatabase.*
import com.example.dto.*
import com.example.dto_chats.ChatDTO
import com.example.dto_chats.ChatMessageDTO
import com.example.dto_chats.CreateChatDTO
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction

fun Route.chatManagementRoutes() {
    authenticate("auth-jwt") {
        // ================= СОЗДАНИЕ/ПОЛУЧЕНИЕ ЧАТА =================
        post("/chats") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@post call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val createChat = try {
                call.receive<CreateChatDTO>()
            } catch (e: Exception) {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid request format"))
            }

            val otherUserId = createChat.userId

            if (currentUserId == otherUserId) {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Cannot create chat with yourself"))
            }

            val otherUserExists = transaction {
                Users.selectAll().firstOrNull { it[Users.id] == otherUserId } != null
            }

            if (!otherUserExists) {
                return@post call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("User not found"))
            }

            try {
                val chatId = transaction {
                    val existingChat = Chats.selectAll()
                        .firstOrNull {
                            (it[Chats.user1Id] == currentUserId && it[Chats.user2Id] == otherUserId) ||
                                    (it[Chats.user1Id] == otherUserId && it[Chats.user2Id] == currentUserId)
                        }

                    if (existingChat != null) {
                        // Возвращаем существующий чат
                        existingChat[Chats.id].value
                    } else {
                        // Создаем новый чат
                        val user1Id = minOf(currentUserId, otherUserId)
                        val user2Id = maxOf(currentUserId, otherUserId)

                        val insertedId = Chats.insert {
                            it[Chats.user1Id] = user1Id
                            it[Chats.user2Id] = user2Id
                        } get Chats.id

                        insertedId.value
                    }
                }

                call.respond(
                    HttpStatusCode.OK,
                    _root_ide_package_.com.example.dto_chats.MessageResponseWithChat(
                        message = "Chat retrieved/created successfully",
                        chatId = chatId
                    )
                )
            } catch (e: Exception) {
                println("Error creating chat: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to create chat: ${e.message}"))
            }
        }

        // ================= ПОЛУЧЕНИЕ ВСЕХ ЧАТОВ ПОЛЬЗОВАТЕЛЯ =================
        get("/chats") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
            val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
            val offset = (page - 1) * limit

            try {
                val chats = transaction {
                    val userChats = Chats.selectAll()
                        .filter {
                            it[Chats.user1Id] == currentUserId ||
                                    it[Chats.user2Id] == currentUserId
                        }
                        .sortedByDescending { it[Chats.createdAt] }
                        .drop(offset)
                        .take(limit)

                    userChats.mapNotNull { chatRow ->
                        val chatId = chatRow[Chats.id].value
                        val user1Id = chatRow[Chats.user1Id]
                        val user2Id = chatRow[Chats.user2Id]

                        val otherUserId = if (user1Id == currentUserId) user2Id else user1Id

                        val otherUser = Users.selectAll()
                            .firstOrNull { it[Users.id]== otherUserId }

                        if (otherUser != null) {
                            val lastMessage = ChatMessages.selectAll()
                                .filter { it[ChatMessages.chatId] == chatId }
                                .sortedByDescending { it[ChatMessages.createdAt] }
                                .firstOrNull()
                                ?.let { msgRow ->
                                    ChatMessageDTO(
                                        id = msgRow[ChatMessages.id].value,
                                        chatId = chatId,
                                        senderId = msgRow[ChatMessages.senderId],
                                        receiverId = msgRow[ChatMessages.receiverId],
                                        content = msgRow[ChatMessages.content],
                                        isRead = msgRow[ChatMessages.isRead],
                                        createdAt = msgRow[ChatMessages.createdAt].toString(),
                                        updatedAt = msgRow[ChatMessages.updatedAt].toString()
                                    )
                                }

                            val unreadCount = ChatMessages.selectAll()
                                .count {
                                    it[ChatMessages.chatId] == chatId &&
                                            it[ChatMessages.receiverId] == currentUserId &&
                                            !it[ChatMessages.isRead]
                                }

                            ChatDTO(
                                id = chatId,
                                userId = currentUserId,
                                otherUserId = otherUserId,
                                user1Id = user1Id,
                                user2Id = user2Id,
                                user1Name = if (user1Id == currentUserId) "You" else otherUser[Users.username],
                                user2Name = if (user2Id == currentUserId) "You" else otherUser[Users.username],
                                user1Avatar = if (user1Id == currentUserId) null else otherUser[Users.avatarUrl],
                                user2Avatar = if (user2Id == currentUserId) null else otherUser[Users.avatarUrl],
                                lastMessage = lastMessage,
                                unreadCount = unreadCount,
                                createdAt = chatRow[Chats.createdAt].toString()
                            )
                        } else {
                            null
                        }
                    }
                }

                call.respond(chats)
            } catch (e: Exception) {
                println("Error getting chats: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to get chats: ${e.message}"))
            }
        }

        // ================= ПОЛУЧЕНИЕ ИНФОРМАЦИИ О КОНКРЕТНОМ ЧАТЕ =================
        get("/chats/{chatId}") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val chatId = call.parameters["chatId"]?.toIntOrNull() ?: run {
                return@get call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid chat ID"))
            }

            try {
                val chat = transaction {
                    Chats.selectAll().firstOrNull { it[Chats.id].value == chatId }
                }

                if (chat == null) {
                    return@get call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Chat not found"))
                }

                val user1Id = chat[Chats.user1Id]
                val user2Id = chat[Chats.user2Id]

                if (currentUserId != user1Id && currentUserId != user2Id) {
                    return@get call.respond(HttpStatusCode.Forbidden, MessageResponseWithChat("You are not a participant of this chat"))
                }

                val otherUserId = if (currentUserId == user1Id) user2Id else user1Id
                val otherUser = transaction {
                    Users.selectAll().firstOrNull { it[Users.id] == otherUserId }
                }

                if (otherUser == null) {
                    return@get call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Other user not found"))
                }

                val chatInfo = ChatDTO(
                    id = chatId,
                    userId = currentUserId,
                    otherUserId = otherUserId,
                    user1Id = user1Id,
                    user2Id = user2Id,
                    user1Name = if (user1Id == currentUserId) "You" else otherUser[Users.username],
                    user2Name = if (user2Id == currentUserId) "You" else otherUser[Users.username],
                    user1Avatar = if (user1Id == currentUserId) null else otherUser[Users.avatarUrl],
                    user2Avatar = if (user2Id == currentUserId) null else otherUser[Users.avatarUrl],
                    lastMessage = null,
                    unreadCount = 0,
                    createdAt = chat[Chats.createdAt].toString()
                )

                call.respond(chatInfo)
            } catch (e: Exception) {
                println("Error getting chat info: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to get chat info: ${e.message}"))
            }
        }

        // ================= УДАЛЕНИЕ ЧАТА =================
        delete("/chats/{chatId}") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@delete call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val chatId = call.parameters["chatId"]?.toIntOrNull() ?: run {
                return@delete call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid chat ID"))
            }

            try {
                val chat = transaction {
                    Chats.selectAll().firstOrNull { it[Chats.id].value == chatId }
                }

                if (chat == null) {
                    return@delete call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Chat not found"))
                }

                if (currentUserId != chat[Chats.user1Id] && currentUserId != chat[Chats.user2Id]) {
                    return@delete call.respond(HttpStatusCode.Forbidden, MessageResponseWithChat("You are not a participant of this chat"))
                }

                transaction {
                    ChatMessages.deleteWhere { ChatMessages.chatId eq chatId }
                    Chats.deleteWhere { Chats.id eq chatId }
                }

                call.respond(HttpStatusCode.OK, MessageResponseWithChat("Chat deleted successfully"))
            } catch (e: Exception) {
                println("Error deleting chat: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to delete chat: ${e.message}"))
            }
        }
    }
}