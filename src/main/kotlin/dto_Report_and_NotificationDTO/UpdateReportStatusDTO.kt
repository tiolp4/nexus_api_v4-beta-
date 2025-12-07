package com.example.dto_Report_and_NotificationDTO

import com.example.enumTypes.ReportStatus
import kotlinx.serialization.Serializable

@Serializable
data class UpdateReportStatusDTO(
    val status: ReportStatus,
    val notes: String? = null
)