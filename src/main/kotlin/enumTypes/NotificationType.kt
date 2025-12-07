package com.example.enumTypes

import kotlinx.serialization.Serializable

@Serializable
enum class NotificationType {
    NewMessage,
    UserReported,
    NewComment,
    NewLike,
    NewFollower,
    PostReported,
    ReportResolved,
    AccountWarning,
    AccountSuspended,
    MessageReported,
    CommentReported
}