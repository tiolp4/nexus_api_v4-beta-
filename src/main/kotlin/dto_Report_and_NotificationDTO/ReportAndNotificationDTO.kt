package com.example.dto_Report_and_NotificationDTO

// ReportAndNotificationDTO.kt
import kotlinx.serialization.Serializable

@Serializable
data class ReportResponse(
    val message: String,
    val reportId: Int? = null
)

@Serializable
data class NotificationResponse(
    val message: String,
    val notificationId: Int? = null
)

@Serializable
data class MarkReadResponse(
    val message: String,
    val markedCount: Int
)

@Serializable
data class DeleteResponse(
    val message: String,
    val deletedCount: Int
)

// Существующие DTO оставить как есть:
@Serializable
data class MessageResponse(
    val message: String,
    val messageId: Int? = null,
    val chatId: Int? = null
)