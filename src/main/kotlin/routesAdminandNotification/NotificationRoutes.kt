package com.example.routesAdminandNotification


import com.example.ObjectDatabase.*
import com.example.dto_Report_and_NotificationDTO.MarkNotificationsReadDTO
import com.example.dto_Report_and_NotificationDTO.MarkReadResponse
import com.example.dto_Report_and_NotificationDTO.MessageResponse
import com.example.dto_Report_and_NotificationDTO.NotificationCountDTO
import com.example.dto_Report_and_NotificationDTO.NotificationDTO
import com.example.enumTypes.NotificationType
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDateTime

fun Route.notificationRoutes() {
    authenticate("auth-jwt") {
        // ================= ПОЛУЧЕНИЕ УВЕДОМЛЕНИЙ =================
        get("/notifications") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))

            val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
            val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
            val offset = (page - 1) * limit
            val unreadOnly = call.request.queryParameters["unreadOnly"]?.toBoolean() ?: false

            try {
                val notifications = transaction {
                    // Создаем базовый запрос
                    var query = Notifications.select (Notifications.userId eq userId)

                    // Добавляем фильтр по прочтению если нужно
                    if (unreadOnly) {
                        query = query.andWhere { Notifications.isRead eq false }
                    }

                    // Выполняем запрос с сортировкой и пагинацией
                    query
                        .orderBy(Notifications.createdAt, SortOrder.DESC)
                        .limit(limit).offset(offset.toLong())
                        .map { row ->
                            // Получаем тип как строку и преобразуем в enum
                            val typeStr = row[Notifications.type]
                            val type = try {
                                NotificationType.valueOf(typeStr.toString())
                            } catch (e: IllegalArgumentException) {
                                NotificationType.NewMessage // значение по умолчанию
                            }

                            NotificationDTO(
                                id = row[Notifications.id].value,
                                userId = row[Notifications.userId],
                                type = type.toString(),
                                title = getNotificationTitle(type),
                                message = getNotificationMessage(type),
                                referenceId = row[Notifications.referenceId],
                                isRead = row[Notifications.isRead],
                                createdAt = row[Notifications.createdAt].toString()
                            )
                        }
                }

                call.respond(notifications)
            } catch (e: Exception) {
                println("Error getting notifications: ${e.message}")
                e.printStackTrace()
                call.respond(
                    HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to get notifications: ${e.message}")
                )
            }
        }

        // ================= ПОЛУЧЕНИЕ КОЛИЧЕСТВА УВЕДОМЛЕНИЙ =================
        get("/notifications/count") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))

            try {
                val counts = transaction {
                    // Получаем все уведомления пользователя
                    val userNotifications = Notifications
                        .select (Notifications.userId eq userId )
                        .map { row ->
                            val typeStr = row[Notifications.type]
                            val type = try {
                                NotificationType.valueOf(typeStr.toString())
                            } catch (e: IllegalArgumentException) {
                                NotificationType.NewMessage
                            }
                            Pair(type, row[Notifications.isRead])
                        }

                    val total = userNotifications.size
                    val unread = userNotifications.count { !it.second }

                    // Подсчет по типам
                    val byType = mutableMapOf<NotificationType, Int>()
                    userNotifications
                        .filter { !it.second }
                        .forEach { (type, _) ->
                            byType[type] = byType.getOrDefault(type, 0) + 1
                        }

                    NotificationCountDTO(
                        total = total,
                        unread = unread,
                        byType = byType
                    )
                }

                call.respond(counts)
            } catch (e: Exception) {
                println("Error getting notification count: ${e.message}")
                e.printStackTrace()
                call.respond(
                    HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to get notification count: ${e.message}")
                )
            }
        }

        // ================= ПОМЕТКА УВЕДОМЛЕНИЙ КАК ПРОЧИТАННЫХ =================
        post("/notifications/mark-read") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@post call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))

            val markRead = try {
                call.receive<MarkNotificationsReadDTO>()
            } catch (e: Exception) {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponse("Invalid request format"))
            }

            try {
                val markedCount = transaction {
                    if (markRead.notificationIds.isNotEmpty()) {
                        // Обновляем конкретные уведомления
                        var count = 0
                        markRead.notificationIds.forEach { notificationId ->
                            val updated = Notifications.update({
                                (Notifications.id eq notificationId) and
                                        (Notifications.userId eq userId)
                            }) {
                                it[Notifications.isRead] = true
                            }
                            count += updated
                        }
                        count
                    } else {
                        // Обновляем все уведомления пользователя
                        Notifications.update({ Notifications.userId eq userId }) {
                            it[Notifications.isRead] = true
                        }
                    }
                }

                call.respond(
                    HttpStatusCode.OK,
                    MarkReadResponse(
                        message = "Notifications marked as read",
                        markedCount = markedCount
                    )
                )
            } catch (e: Exception) {
                println("Error marking notifications as read: ${e.message}")
                e.printStackTrace()
                call.respond(
                    HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to mark notifications as read: ${e.message}")
                )
            }
        }

        // ================= УДАЛЕНИЕ УВЕДОМЛЕНИЯ =================
        delete("/notifications/{id}") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@delete call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))

            val notificationId = call.parameters["id"]?.toIntOrNull() ?: run {
                return@delete call.respond(HttpStatusCode.BadRequest, MessageResponse("Invalid notification ID"))
            }

            try {
                val deletedCount = transaction {
                    Notifications.deleteWhere {
                        (Notifications.id eq notificationId) and
                                (Notifications.userId eq userId)
                    }
                }

                if (deletedCount > 0) {
                    call.respond(HttpStatusCode.OK, MessageResponse("Notification deleted successfully"))
                } else {
                    call.respond(HttpStatusCode.NotFound, MessageResponse("Notification not found"))
                }
            } catch (e: Exception) {
                println("Error deleting notification: ${e.message}")
                e.printStackTrace()
                call.respond(
                    HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to delete notification: ${e.message}")
                )
            }
        }

        // ================= УДАЛЕНИЕ ВСЕХ УВЕДОМЛЕНИЙ =================
        delete("/notifications") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@delete call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))

            try {
                val deletedCount = transaction {
                    Notifications.deleteWhere { Notifications.userId eq userId }
                }

                call.respond(
                    HttpStatusCode.OK,
                    MessageResponse("Successfully deleted $deletedCount notification(s)")
                )
            } catch (e: Exception) {
                println("Error deleting all notifications: ${e.message}")
                e.printStackTrace()
                call.respond(
                    HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to delete notifications: ${e.message}")
                )
            }
        }
    }
}

// Вспомогательные функции для текстов уведомлений
private fun getNotificationTitle(type: NotificationType): String {
    return when (type) {
        NotificationType.NewMessage -> "New Message"
        NotificationType.NewComment -> "New Comment"
        NotificationType.NewLike -> "New Like"
        NotificationType.NewFollower -> "New Follower"
        NotificationType.PostReported -> "Post Reported"
        NotificationType.ReportResolved -> "Report Resolved"
        NotificationType.AccountWarning -> "Account Warning"
        NotificationType.AccountSuspended -> "Account Suspended"
        NotificationType.MessageReported -> "Message Reported"
        NotificationType.CommentReported -> "Comment Reported"
        NotificationType.UserReported -> "User Reported"
    }
}

private fun getNotificationMessage(type: NotificationType): String {
    return when (type) {
        NotificationType.NewMessage -> "You have a new message"
        NotificationType.NewComment -> "Someone commented on your post"
        NotificationType.NewLike -> "Someone liked your post"
        NotificationType.NewFollower -> "You have a new follower"
        NotificationType.PostReported -> "A post has been reported"
        NotificationType.ReportResolved -> "Your report has been resolved"
        NotificationType.AccountWarning -> "You have received a warning"
        NotificationType.AccountSuspended -> "Your account has been suspended"
        NotificationType.MessageReported -> "A message has been reported"
        NotificationType.CommentReported -> "A comment has been reported"
        NotificationType.UserReported -> "A user has been reported"
    }
}