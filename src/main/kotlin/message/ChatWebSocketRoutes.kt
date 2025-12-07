package com.example.message

import com.example.ObjectDatabase.*
import com.example.dto.*
import com.example.dto_chats.ChatMessageDTO
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDateTime
import java.util.*
import kotlin.collections.LinkedHashSet

private val connections = Collections.synchronizedSet<Connection?>(LinkedHashSet())
private val json = Json { ignoreUnknownKeys = true }

private data class Connection(
    val userId: Int,
    val session: DefaultWebSocketSession
)

fun Route.chatWebSocketRoutes() {
    authenticate("auth-jwt") {
        webSocket("/chat/ws") {
            val principal = call.principal<JWTPrincipal>()
            val currentUserId = principal?.getClaim("userId", Int::class)
                ?: return@webSocket close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Authentication required"))

            val connection = Connection(currentUserId, this)
            connections.add(connection)

            try {
                println("User $currentUserId connected to chat WebSocket")

                // Отправляем приветственное сообщение
                val welcomeMessage = WebSocketResponseDTO(
                    type = "connected",
                    message = "Connected to chat. User ID: $currentUserId"
                )
                connection.session.send(Frame.Text(json.encodeToString(welcomeMessage)))

                // Обработка входящих сообщений
                for (frame in incoming) {
                    frame as? Frame.Text ?: continue

                    val receivedText = frame.readText()
                    println("Received from user $currentUserId: $receivedText")

                    try {
                        val message = json.decodeFromString<WebSocketMessageDTO>(receivedText)

                        when (message.type) {
                            "send_message" -> handleSendMessage(currentUserId, message, connection)
                            "typing" -> handleTypingIndicator(currentUserId, message)
                            "read_receipt" -> handleReadReceipt(currentUserId, message)
                            else -> {
                                val errorResponse = WebSocketResponseDTO(
                                    type = "error",
                                    success = false,
                                    error = "Unknown message type: ${message.type}"
                                )
                                connection.session.send(Frame.Text(json.encodeToString(errorResponse)))
                            }
                        }
                    } catch (e: Exception) {
                        println("Error processing WebSocket message: ${e.message}")
                        val errorResponse = WebSocketResponseDTO(
                            type = "error",
                            success = false,
                            error = "Invalid message format: ${e.message}"
                        )
                        connection.session.send(Frame.Text(json.encodeToString(errorResponse)))
                    }
                }
            } catch (e: Exception) {
                println("WebSocket error for user $currentUserId: ${e.message}")
            } finally {
                println("User $currentUserId disconnected from chat WebSocket")
                connections.remove(connection)
            }
        }
    }
}

private suspend fun handleSendMessage(senderId: Int, message: WebSocketMessageDTO, senderConnection: Connection) {
    try {
        val chatId = message.chatId ?: run {
            val errorResponse = WebSocketResponseDTO(
                type = "error",
                success = false,
                error = "Chat ID is required"
            )
            senderConnection.session.send(Frame.Text(json.encodeToString(errorResponse)))
            return
        }

        val content = message.content ?: run {
            val errorResponse = WebSocketResponseDTO(
                type = "error",
                success = false,
                error = "Message content is required"
            )
            senderConnection.session.send(Frame.Text(json.encodeToString(errorResponse)))
            return
        }

        // Проверяем чат и получателя
        val chat = transaction {
            Chats.selectAll().firstOrNull { it[Chats.id].value == chatId }
        }

        if (chat == null) {
            val errorResponse = WebSocketResponseDTO(
                type = "error",
                success = false,
                error = "Chat not found"
            )
            senderConnection.session.send(Frame.Text(json.encodeToString(errorResponse)))
            return
        }

        val user1Id = chat[Chats.user1Id]
        val user2Id = chat[Chats.user2Id]

        if (senderId != user1Id && senderId != user2Id) {
            val errorResponse = WebSocketResponseDTO(
                type = "error",
                success = false,
                error = "You are not a participant of this chat"
            )
            senderConnection.session.send(Frame.Text(json.encodeToString(errorResponse)))
            return
        }

        val receiverId = if (senderId == user1Id) user2Id else user1Id

        // Сохраняем сообщение в БД
        val (messageId, createdAt) = transaction {
            val insertedId = ChatMessages.insert {
                it[ChatMessages.chatId] = chatId
                it[ChatMessages.senderId] = senderId
                it[ChatMessages.receiverId] = receiverId
                it[ChatMessages.content] = content
                it[ChatMessages.createdAt] = CurrentTimestamp
                it[ChatMessages.updatedAt] = CurrentTimestamp
            } get ChatMessages.id

            val createdTime = LocalDateTime.now()
            insertedId.value to createdTime
        }

        // Создаем DTO для отправки
        val messageDTO = ChatMessageDTO(
            id = messageId,
            chatId = chatId,
            senderId = senderId,
            receiverId = receiverId,
            content = content,
            isRead = false,
            createdAt = createdAt.toString(),
            updatedAt = createdAt.toString()
        )

        // Отправляем сообщение отправителю (подтверждение)
        val sentResponse = WebSocketResponseDTO(
            type = "message_sent",
            success = true,
            message = "Message sent successfully",
            chatMessage = messageDTO
        )
        senderConnection.session.send(Frame.Text(json.encodeToString(sentResponse)))

        // Отправляем сообщение получателю, если он онлайн
        connections.forEach { conn ->
            if (conn?.userId == receiverId) {
                try {
                    val newMessageResponse = WebSocketResponseDTO(
                        type = "new_message",
                        success = true,
                        chatMessage = messageDTO
                    )
                    conn.session.send(Frame.Text(json.encodeToString(newMessageResponse)))

                    // Помечаем сообщение как доставленное (но не прочитанное)
                    transaction {
                        // TODO ()
                    }
                } catch (e: Exception) {
                    println("Error sending message to user $receiverId: ${e.message}")
                }
            }
        }

    } catch (e: Exception) {
        println("Error handling send message: ${e.message}")
        val errorResponse = WebSocketResponseDTO(
            type = "error",
            success = false,
            error = "Failed to send message: ${e.message}"
        )
        senderConnection.session.send(Frame.Text(json.encodeToString(errorResponse)))
    }
}

private suspend fun handleTypingIndicator(senderId: Int, message: WebSocketMessageDTO) {
    val chatId = message.chatId ?: return
    val receiverId = message.receiverId ?: return
    val isTyping = message.data?.isTyping ?: true

    // Отправляем индикатор набора текста получателю
    connections.forEach { conn ->
        if (conn?.userId == receiverId) {
            try {
                val typingResponse = WebSocketResponseDTO(
                    type = "typing",
                    success = true,
                    data = WebSocketDataDTO(
                        isTyping = isTyping,
                        timestamp = System.currentTimeMillis()
                    )
                )
                conn.session.send(Frame.Text(json.encodeToString(typingResponse)))
            } catch (e: Exception) {
                println("Error sending typing indicator: ${e.message}")
            }
        }
    }
}

private suspend fun handleReadReceipt(userId: Int, message: WebSocketMessageDTO) {
    val messageIds = message.data?.messageIds ?: return

    transaction {
        if (messageIds.isNotEmpty()) {
            ChatMessages.update({
                ChatMessages.id inList messageIds and
                        (ChatMessages.receiverId eq userId)
            }) {
                it[ChatMessages.isRead] = true
            }
        }
    }

    // Уведомляем отправителей о прочтении
    val sendersToNotify = mutableSetOf<Int>()
    transaction {
        messageIds.forEach { msgId ->
            val messageRow = ChatMessages.selectAll().firstOrNull { it[ChatMessages.id].value == msgId }
            messageRow?.let {
                sendersToNotify.add(it[ChatMessages.senderId])
            }
        }
    }

    val data = WebSocketDataDTO(
        messageIds = messageIds,
        timestamp = System.currentTimeMillis()
    )

    // Уведомляем отправителей
    connections.forEach { conn ->
        if (conn?.userId in sendersToNotify) {
            try {
                val receiptResponse = WebSocketResponseDTO(
                    type = "read_receipt",
                    success = true,
                    data = data
                )
                conn.session.send(Frame.Text(json.encodeToString(receiptResponse)))
            } catch (e: Exception) {
                println("Error sending read receipt: ${e.message}")
            }
        }
    }
}