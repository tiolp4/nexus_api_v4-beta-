package com.example.routesAdminandNotification

import CreateReportDTO
import com.example.ObjectDatabase.*
import com.example.dto_Report_and_NotificationDTO.AdminStatsDTO
import com.example.dto_Report_and_NotificationDTO.MessageResponse
import com.example.dto_Report_and_NotificationDTO.ReportDTO
import com.example.dto_Report_and_NotificationDTO.ReportResponse
import com.example.dto_Report_and_NotificationDTO.UpdateReportStatusDTO
import com.example.enumTypes.NotificationType
import com.example.enumTypes.ReportStatus
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.transactions.transaction
import kotlin.time.ExperimentalTime
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalTime::class)
fun Route.reportRoutes() {
    authenticate("auth-jwt") {
        // ================= СОЗДАНИЕ РЕПОРТА =================
        post("/reports") {
            val principal = call.principal<JWTPrincipal>()
            val reporterId = principal?.getClaim("userId", Int::class)
                ?: return@post call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))

            val createReport = try {
                call.receive<CreateReportDTO>()
            } catch (e: Exception) {
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponse("Invalid request format"))
            }

            // Валидация: хотя бы одна цель репорта должна быть указана
            if (createReport.reportedUserId == null &&
                createReport.reportedPostId == null &&
                createReport.reportedCommentId == null) {
                return@post call.respond(HttpStatusCode.BadRequest,
                    MessageResponse("At least one report target must be specified")
                )
            }

            if (createReport.reason.isBlank() || createReport.reason.length < 10) {
                return@post call.respond(HttpStatusCode.BadRequest,
                    MessageResponse("Report reason must be at least 10 characters")
                )
            }

            try {
                // Проверяем существование репортируемой сущности
                if (createReport.reportedUserId != null) {
                    val userExists = transaction {
                        Users.selectAll().firstOrNull { it[Users.id] == createReport.reportedUserId } != null
                    }
                    if (!userExists) {
                        return@post call.respond(HttpStatusCode.NotFound,
                            MessageResponse("Reported user not found")
                        )
                    }
                }

                if (createReport.reportedPostId != null) {
                    val postExists = transaction {
                        Posts.selectAll().firstOrNull { it[Posts.id] == createReport.reportedPostId } != null
                    }
                    if (!postExists) {
                        return@post call.respond(HttpStatusCode.NotFound,
                            MessageResponse("Reported post not found")
                        )
                    }
                }

                if (createReport.reportedCommentId != null) {
                    val commentExists = transaction {
                        Comments.selectAll().firstOrNull { it[Comments.id].value == createReport.reportedCommentId } != null
                    }
                    if (!commentExists) {
                        return@post call.respond(HttpStatusCode.NotFound,
                            MessageResponse("Reported comment not found")
                        )
                    }
                }



                val reportId = transaction {
                    Reports.insert {
                        it[Reports.reporterId] = reporterId
                        it[Reports.reportedUserId] = createReport.reportedUserId
                        it[Reports.reportedPostId] = createReport.reportedPostId
                        it[Reports.reportedCommentId] = createReport.reportedCommentId
                        it[Reports.reason] = createReport.reason
                        it.set(Reports.status, ReportStatusExpression(ReportStatus.Pending))
                        it[Reports.createdAt] = CurrentTimestamp
                    } get Reports.id
                }

                createAdminNotification(
                    type = when {
                        createReport.reportedUserId != null -> NotificationType.UserReported
                        createReport.reportedPostId != null -> NotificationType.PostReported
                        createReport.reportedCommentId != null -> NotificationType.CommentReported
                        else -> NotificationType.UserReported
                    },
                    referenceId = reportId.value,
                    message = "New report submitted"
                )

                call.respond(
                    HttpStatusCode.Created,
                    ReportResponse(
                        message = "Report submitted successfully",
                        reportId = reportId.value
                    )
                )
            } catch (e: Exception) {
                println("Error creating report: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to submit report: ${e.message}")
                )
            }
        }

        // ================= ПОЛУЧЕНИЕ МОИХ РЕПОРТОВ =================
        get("/reports/my") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))

            val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
            val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
            val offset = (page - 1) * limit

            try {
                val reports = transaction {
                    Reports.selectAll()
                        .filter { it[Reports.reporterId] == userId }
                        .sortedByDescending { it[Reports.createdAt] }
                        .drop(offset)
                        .take(limit)
                        .map { reportRow ->
                            val reportedUserName = reportRow[Reports.reportedUserId]?.let { reportedUserId ->
                                Users.selectAll()
                                    .firstOrNull { it[Users.id] == reportedUserId }
                                    ?.get(Users.username)
                            }

                            val reportedPostContent = reportRow[Reports.reportedPostId]?.let { postId ->
                                Posts.selectAll()
                                    .firstOrNull { it[Posts.id] == postId }
                                    ?.get(Posts.contentText)
                            }

                            val reportedCommentContent = reportRow[Reports.reportedCommentId]?.let { commentId ->
                                Comments.selectAll()
                                    .firstOrNull { it[Comments.id].value == commentId }
                                    ?.get(Comments.contentText)
                            }

                            ReportDTO(
                                id = reportRow[Reports.id].value,
                                reporterId = userId,
                                reporterName = "", // Можно добавить JOIN если нужно
                                reportedUserId = reportRow[Reports.reportedUserId],
                                reportedUserName = reportedUserName,
                                reportedPostId = reportRow[Reports.reportedPostId],
                                reportedPostContent = reportedPostContent,
                                reportedCommentId = reportRow[Reports.reportedCommentId],
                                reportedCommentContent = reportedCommentContent,
                                reason = reportRow[Reports.reason],
                                status = reportRow[Reports.status],
                                createdAt = reportRow[Reports.createdAt].toString(),
                                resolvedAt = reportRow[Reports.resolvedAt]?.toString(),
                                resolvedBy = null,
                                resolvedByName = null
                            )
                        }
                }

                call.respond(reports)
            } catch (e: Exception) {
                println("Error getting my reports: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to get reports: ${e.message}")
                )
            }
        }

        // ================= АДМИН: ПОЛУЧЕНИЕ ВСЕХ РЕПОРТОВ =================
        get("/reports") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))



            val status = call.request.queryParameters["status"]?.let {
                ReportStatus.valueOf(it)
            }
            val type = call.request.queryParameters["type"] // user, post, comment
            val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
            val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 50
            val offset = (page - 1) * limit

            try {
                val reports = transaction {
                    var query = Reports.selectAll()

                    if (status != null) {
                        query = query.where { Reports.status eq status.toString() }
                    }

                    if (type != null) {
                        when (type) {
                            "user" -> query = query.andWhere { Reports.reportedUserId.isNotNull() }
                            "post" -> query = query.andWhere { Reports.reportedPostId.isNotNull() }
                            "comment" -> query = query.andWhere { Reports.reportedCommentId.isNotNull() }
                        }
                    }

                    query
                        .orderBy(Reports.createdAt, SortOrder.DESC)
                        .limit(limit).offset(start = offset.toLong())
                        .map { reportRow ->
                            val reporterId = reportRow[Reports.reporterId]
                            val reportedUserId = reportRow[Reports.reportedUserId]
                            val reportedPostId = reportRow[Reports.reportedPostId]
                            val reportedCommentId = reportRow[Reports.reportedCommentId]

                            val reporter = Users.selectAll()
                                .firstOrNull { it[Users.id] == reporterId }

                            val reportedUser = reportedUserId?.let { userId ->
                                Users.selectAll()
                                    .firstOrNull { it[Users.id] == userId }
                            }

                            val reportedPost = reportedPostId?.let { postId ->
                                Posts.selectAll()
                                    .firstOrNull { it[Posts.id] == postId }
                            }

                            val reportedComment = reportedCommentId?.let { commentId ->
                                Comments.selectAll()
                                    .firstOrNull { it[Comments.id].value == commentId }
                            }

                            ReportDTO(
                                id = reportRow[Reports.id].value,
                                reporterId = reporterId,
                                reporterName = reporter?.get(Users.username) ?: "Unknown",
                                reportedUserId = reportedUserId,
                                reportedUserName = reportedUser?.get(Users.username),
                                reportedPostId = reportedPostId,
                                reportedPostContent = reportedPost?.get(Posts.contentText),
                                reportedCommentId = reportedCommentId,
                                reportedCommentContent = reportedComment?.get(Comments.contentText),
                                reason = reportRow[Reports.reason],
                                status = reportRow[Reports.status],
                                createdAt = reportRow[Reports.createdAt].toString(),
                                resolvedAt = reportRow[Reports.resolvedAt]?.toString(),
                                resolvedBy = null,
                                resolvedByName = null
                            )
                        }
                }

                call.respond(reports)
            } catch (e: Exception) {
                println("Error getting reports: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to get reports: ${e.message}")
                )
            }
        }

        // ================= АДМИН: ОБНОВЛЕНИЕ СТАТУСА РЕПОРТА =================
        put("/reports/{id}") {
            val principal = call.principal<JWTPrincipal>()
            val adminId = principal?.getClaim("userId", Int::class)
                ?: return@put call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))

            val reportId = call.parameters["id"]?.toIntOrNull() ?: run {
                return@put call.respond(HttpStatusCode.BadRequest, MessageResponse("Invalid report ID"))
            }

            val updateStatus = try {
                call.receive<UpdateReportStatusDTO>()
            } catch (e: Exception) {
                return@put call.respond(HttpStatusCode.BadRequest, MessageResponse("Invalid request format"))
            }

            // TODO: Проверка прав администратора

            try {
                val report = transaction {
                    Reports.selectAll().firstOrNull { it[Reports.id].value == reportId }
                }

                if (report == null) {
                    return@put call.respond(HttpStatusCode.NotFound, MessageResponse("Report not found"))
                }

                transaction {
                    Reports.update({ Reports.id eq reportId }) {
                        it[Reports.status] = updateStatus.status.toString()
                        if (updateStatus.status == ReportStatus.Resolved || updateStatus.status == ReportStatus.Approved) {
                            it[Reports.resolvedAt] = CurrentTimestamp
                        }
                    }
                }

                val reporterId = report[Reports.reporterId]
                createNotification(
                    userId = reporterId,
                    type = NotificationType.ReportResolved,
                    referenceId = reportId,
                    message = "Your report #$reportId has been ${updateStatus.status.name.lowercase()}"
                )

                // Если репорт одобрен, создаем уведомление для репортируемого пользователя
                if (updateStatus.status == ReportStatus.Approved) {
                    val reportedUserId = report[Reports.reportedUserId]
                    if (reportedUserId != null) {
                        createNotification(
                            userId = reportedUserId,
                            type = NotificationType.AccountWarning,
                            referenceId = reportId,
                            message = "Your content has been reported and reviewed"
                        )
                    }
                }

                call.respond(HttpStatusCode.OK, MessageResponse("Report status updated successfully"))
            } catch (e: Exception) {
                println("Error updating report status: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to update report status: ${e.message}")
                )
            }
        }

        // ================= АДМИН: СТАТИСТИКА РЕПОРТОВ =================
        get("/reports/stats") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@get call.respond(HttpStatusCode.Unauthorized, MessageResponse("Authentication required"))


            try {
                val stats = transaction {
                    // Получаем все данные
                    val allReports = Reports.selectAll()
                        .map { row ->
                            mapOf(
                                "status" to row[Reports.status],
                                "createdAt" to row[Reports.createdAt],
                                "reportedUserId" to row[Reports.reportedUserId],
                                "reportedPostId" to row[Reports.reportedPostId],
                                "reportedCommentId" to row[Reports.reportedCommentId]
                            )
                        }

                    val totalReports = allReports.size
                    val pendingReports = allReports.count { it["status"] == ReportStatus.Pending }
                    val resolvedReports = allReports.count {
                        it["status"] == ReportStatus.Resolved ||
                                it["status"] == ReportStatus.Approved
                    }

                    val today = LocalDateTime.now().withHour(0).withMinute(0).withSecond(0)

                    val todayReports = allReports.count {
                        val createdAtInstant = it["createdAt"] as Instant
                        val createdAtLocal = LocalDateTime.ofInstant(createdAtInstant, ZoneId.systemDefault())
                        createdAtLocal.isAfter(today)
                    }

                    val userReports = allReports.count { it["reportedUserId"] != null }
                    val postReports = allReports.count { it["reportedPostId"] != null }
                    val commentReports = allReports.count { it["reportedCommentId"] != null }

                    AdminStatsDTO(
                        totalReports = totalReports,
                        pendingReports = pendingReports,
                        resolvedReports = resolvedReports,
                        todayReports = todayReports,
                        userReports = userReports,
                        postReports = postReports,
                        commentReports = commentReports
                    )
                }

                call.respond(stats)
            } catch (e: Exception) {
                println("Error getting report stats: ${e.message}")
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError,
                    MessageResponse("Failed to get report stats: ${e.message}")
                )
            }
        }
    }
}

// Вспомогательные функции для уведомлений
private fun createNotification(userId: Int, type: NotificationType, referenceId: Int?, message: String) {
    transaction {
        Notifications.insert {
            it[Notifications.userId] = userId
            it[Notifications.type] = type
            it[Notifications.referenceId] = referenceId
            it[Notifications.isRead] = false
            it[Notifications.createdAt] = CurrentTimestamp
        }
    }
}

private fun createAdminNotification(type: NotificationType, referenceId: Int?, message: String) {

    transaction {
        val adminUsers = Users.selectAll().limit(5)
        for (admin in adminUsers) {
            Notifications.insert {
                it[Notifications.userId] = admin[Users.id]
                it[Notifications.type] = type
                it[Notifications.referenceId] = referenceId
                it[Notifications.isRead] = false
                it[Notifications.createdAt] = CurrentTimestamp
            }
        }
    }
}

class ReportStatusExpression(private val status: ReportStatus) : Expression<String>() {
    override fun toQueryBuilder(queryBuilder: QueryBuilder) {
        queryBuilder.append("'", status.name, "'::report_status")
    }
}
