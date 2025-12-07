package com.example.dto_Report_and_NotificationDTO

import com.example.enumTypes.NotificationType
import kotlinx.serialization.Serializable

@Serializable
data class NotificationCountDTO(
    val total: Int,
    val unread: Int,
    val byType: Map<NotificationType, Int>
)