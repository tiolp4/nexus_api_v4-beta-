package com.example.dto_Report_and_NotificationDTO

import kotlinx.serialization.Serializable

@Serializable
data class ReportDTO(
    val id: Int,
    val reporterId: Int,
    val reporterName: String,
    val reportedUserId: Int?,
    val reportedUserName: String?,
    val reportedPostId: Int?,
    val reportedPostContent: String?,
    val reportedCommentId: Int?,
    val reportedCommentContent: String?,
    val reason: String,
    val status: String,
    val createdAt: String,
    val resolvedAt: String?,
    val resolvedBy: Int?,
    val resolvedByName: String?
)