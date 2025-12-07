package com.example.ObjectDatabase

import org.jetbrains.exposed.dao.id.IntIdTable
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp

object Comments : IntIdTable("comments") {
    val postId = integer("post_id").references(Posts.id).index()
    val userId = integer("user_id").references(Users.id).index()

    val parentCommentId = integer("parent_comment_id")
        .references(id)
        .nullable()

    val contentText = text("content_text")

    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    init {
        index(false, postId)
        index(false, userId)
        index(false, parentCommentId)
    }
}