package com.example.ObjectDatabase

import com.example.enumTypes.ReportStatus
import org.jetbrains.exposed.dao.id.IntIdTable
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp

object Reports: IntIdTable("reports") {
    val reporterId = integer("reporter_id").references(Users.id).index()

    val reportedUserId = integer("reported_user_id")
        .references(Users.id)
        .nullable()

    val reportedPostId = integer("reported_post_id")
        .references(Posts.id)
        .nullable()

    val reportedCommentId = integer("reported_comment_id")
        .references(Comments.id)
        .nullable()

    val reason = text("reason")

    val status = varchar("status", 20)
        .default(ReportStatus.Pending.name)

    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val resolvedAt = timestamp("resolved_at").nullable()

}