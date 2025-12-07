package com.example.dto_Report_and_NotificationDTO

import kotlinx.serialization.Serializable

@Serializable
data class AdminStatsDTO(
    val totalReports: Int,
    val pendingReports: Int,
    val resolvedReports: Int,
    val todayReports: Int,
    val userReports: Int,
    val postReports: Int,
    val commentReports: Int
)