package com.example.dto_Report_and_NotificationDTO

import kotlinx.serialization.Serializable

@Serializable
data class MarkNotificationsReadDTO(
    val notificationIds: List<Int>
)