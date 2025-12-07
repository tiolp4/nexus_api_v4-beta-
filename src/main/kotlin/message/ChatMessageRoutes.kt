package com.example.message
import com.example.ObjectDatabase.*
import com.example.dto.*
import com.example.dto_chats.ChatMessageDTO
import com.example.dto_chats.MarkAsReadDTO
import com.example.dto_chats.SendMessageDTO
import com.example.dto_chats.UpdateMessageDTO
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.like
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDateTime

fun Route.chatMessageRoutes() {
    authenticate("auth-jwt") {
        // ================= ОТПРАВКА СООБЩЕНИЯ =================
        post("/chats/{chatId}/messages") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@post call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val chatId = call.parameters["chatId"]?.toIntOrNull() ?: run {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid chat ID"))
            }

            val sendMessage = try {
                call.receive<SendMessageDTO>()
            } catch (e: Exception) {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid request format"))
            }

            if (sendMessage.content.isBlank()) {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Message content cannot be empty"))
            }

            try {
                val chat = transaction {
                    Chats.selectAll().firstOrNull { it[Chats.id].value == chatId }
                }

                if (chat == null) {
                    return@post call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Chat not found"))
                }

                val user1Id = chat[Chats.user1Id]
                val user2Id = chat[Chats.user2Id]

                if (currentUserId != user1Id && currentUserId != user2Id) {
                    return@post call.respond(HttpStatusCode.Forbidden, MessageResponseWithChat("You are not a participant of this chat"))
                }

                val receiverId = if (currentUserId == user1Id) user2Id else user1Id

                if (receiverId != sendMessage.receiverId) {
                    return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid receiver"))
                }

                val messageId = transaction {
                    ChatMessages.insert {
                        it[ChatMessages.chatId] = chatId
                        it[ChatMessages.senderId] = currentUserId
                        it[ChatMessages.receiverId] = receiverId
                        it[ChatMessages.content] = sendMessage.content
                        it[ChatMessages.createdAt] = CurrentTimestamp
                        it[ChatMessages.updatedAt] = CurrentTimestamp
                    } get ChatMessages.id
                }

                call.respond(
                    HttpStatusCode.Created,
                    _root_ide_package_.com.example.dto_chats.MessageResponseWithChat(
                        message = "Message sent successfully",
                        messageId = messageId.value,
                        chatId = chatId
                    )
                )
            } catch (e: Exception) {
                println("Error sending message: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to send message"))
            }
        }

        // ================= ПОЛУЧЕНИЕ СООБЩЕНИЙ ЧАТА =================
        get("/chats/{chatId}/messages") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val chatId = call.parameters["chatId"]?.toIntOrNull() ?: run {
                return@get call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid chat ID"))
            }

            val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
            val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 50
            val offset = (page - 1) * limit

            try {
                val chat = transaction {
                    Chats.selectAll().firstOrNull { it[Chats.id].value == chatId }
                }

                if (chat == null) {
                    return@get call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Chat not found"))
                }

                if (currentUserId != chat[Chats.user1Id] && currentUserId != chat[Chats.user2Id]) {
                    return@get call.respond(HttpStatusCode.Forbidden, MessageResponseWithChat("You are not a participant of this chat"))
                }

                val messages = transaction {
                    ChatMessages.selectAll()
                        .filter { it[ChatMessages.chatId] == chatId }
                        .sortedByDescending { it[ChatMessages.createdAt] }
                        .drop(offset)
                        .take(limit)
                        .sortedBy { it[ChatMessages.createdAt] }
                        .map { msgRow ->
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
                }

                transaction {
                    val messageIds = messages.map { it.id }
                    if (messageIds.isNotEmpty()) {
                        ChatMessages.update({
                            ChatMessages.id inList messageIds and
                                    (ChatMessages.receiverId eq currentUserId)
                        }) {
                            it[ChatMessages.isRead] = true
                        }
                    }
                }

                call.respond(messages)
            } catch (e: Exception) {
                println("Error getting messages: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to get messages"))
            }
        }

        // ================= РЕДАКТИРОВАНИЕ СООБЩЕНИЯ =================
        put("/messages/{messageId}") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@put call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val messageId = call.parameters["messageId"]?.toIntOrNull() ?: run {
                return@put call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid message ID"))
            }

            val updateMessage = try {
                call.receive<UpdateMessageDTO>()
            } catch (e: Exception) {
                return@put call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid request format"))
            }

            if (updateMessage.content.isBlank()) {
                return@put call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Message content cannot be empty"))
            }

            try {
                val message = transaction {
                    ChatMessages.selectAll().firstOrNull { it[ChatMessages.id].value == messageId }
                }

                if (message == null) {
                    return@put call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Message not found"))
                }

                if (message[ChatMessages.senderId] != currentUserId) {
                    return@put call.respond(HttpStatusCode.Forbidden, MessageResponseWithChat("You can only edit your own messages"))
                }

                transaction {
                    ChatMessages.update({ ChatMessages.id eq messageId }) {
                        it[ChatMessages.content] = updateMessage.content
                        it[ChatMessages.updatedAt] = CurrentTimestamp
                    }
                }

                call.respond(HttpStatusCode.OK, MessageResponseWithChat("Message updated successfully"))
            } catch (e: Exception) {
                println("Error updating message: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to update message"))
            }
        }

        // ================= УДАЛЕНИЕ СООБЩЕНИЯ =================
        delete("/messages/{messageId}") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@delete call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val messageId = call.parameters["messageId"]?.toIntOrNull() ?: run {
                return@delete call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid message ID"))
            }

            try {
                val message = transaction {
                    ChatMessages.selectAll().firstOrNull { it[ChatMessages.id].value == messageId }
                }

                if (message == null) {
                    return@delete call.respond(HttpStatusCode.NotFound, MessageResponseWithChat("Message not found"))
                }

                if (message[ChatMessages.senderId] != currentUserId) {
                    return@delete call.respond(HttpStatusCode.Forbidden, MessageResponseWithChat("You can only delete your own messages"))
                }

                transaction {
                    ChatMessages.deleteWhere { ChatMessages.id eq messageId }
                }

                call.respond(HttpStatusCode.OK, MessageResponseWithChat("Message deleted successfully"))
            } catch (e: Exception) {
                println("Error deleting message: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to delete message"))
            }
        }

        // ================= ПОМЕТКА СООБЩЕНИЙ КАК ПРОЧИТАННЫХ =================
        post("/messages/mark-as-read") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@post call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val markAsRead = try {
                call.receive<MarkAsReadDTO>()
            } catch (e: Exception) {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Invalid request format"))
            }

            try {
                transaction {
                    if (markAsRead.messageIds.isNotEmpty()) {
                        ChatMessages.update({
                            ChatMessages.id inList markAsRead.messageIds and
                                    (ChatMessages.receiverId eq currentUserId)
                        }) {
                            it[ChatMessages.isRead] = true
                        }
                    }
                }

                call.respond(HttpStatusCode.OK, MessageResponseWithChat("Messages marked as read"))
            } catch (e: Exception) {
                println("Error marking messages as read: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to mark messages as read"))
            }
        }

        // ================= ПОИСК СООБЩЕНИЙ =================
        get("/messages/search") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("Authentication required"))

            val query = call.request.queryParameters["q"] ?: run {
                return@get call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Search query is required"))
            }

            if (query.length < 2) {
                return@get call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Search query must be at least 2 characters"))
            }

            try {
                val messages = transaction {
                    val allMessages = mutableListOf<ChatMessageDTO>()

                    // Получаем все чаты пользователя
                    val userChats = Chats.selectAll()
                        .filter {
                            it[Chats.user1Id] == currentUserId ||
                                    it[Chats.user2Id] == currentUserId
                        }
                        .map { it[Chats.id].value }

                    // Для каждого чата ищем сообщения
                    for (chatId in userChats) {
                        val chatMessages = ChatMessages.selectAll()
                            .filter { it[ChatMessages.chatId] == chatId }
                            .toList()

                        // Фильтруем по тексту
                        val filteredMessages = chatMessages.filter { messageRow ->
                            messageRow[ChatMessages.content].lowercase().contains(query.lowercase())
                        }

                        // Конвертируем в DTO
                        filteredMessages.forEach { msgRow ->
                            allMessages.add(
                                ChatMessageDTO(
                                    id = msgRow[ChatMessages.id].value,
                                    chatId = msgRow[ChatMessages.chatId],
                                    senderId = msgRow[ChatMessages.senderId],
                                    receiverId = msgRow[ChatMessages.receiverId],
                                    content = msgRow[ChatMessages.content],
                                    isRead = msgRow[ChatMessages.isRead],
                                    createdAt = msgRow[ChatMessages.createdAt].toString(),
                                    updatedAt = msgRow[ChatMessages.updatedAt].toString()
                                )
                            )
                        }
                    }

                    // Сортируем по дате
                    allMessages.sortedByDescending { it.createdAt }
                }

                call.respond(messages)
            } catch (e: Exception) {
                println("Error searching messages: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, MessageResponseWithChat("Failed to search messages: ${e.message}"))
            }
        }
    }
}