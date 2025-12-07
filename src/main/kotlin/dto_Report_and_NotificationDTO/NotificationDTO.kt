package com.example.dto_Report_and_NotificationDTO

import kotlinx.serialization.Serializable

@Serializable
data class NotificationDTO(
    val id: Int,
    val userId: Int,
    val type: String,
    val title: String,
    val message: String,
    val referenceId: Int?,
    val isRead: Boolean,
    val createdAt: String
)
