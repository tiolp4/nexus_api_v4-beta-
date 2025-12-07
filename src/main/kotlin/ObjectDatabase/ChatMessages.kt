package com.example.ObjectDatabase

import org.jetbrains.exposed.dao.id.IntIdTable
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp

object ChatMessages : IntIdTable("chat_messages") {
    val chatId = integer("chat_id").references(Chats.id).index()
    val senderId = integer("sender_id").references(Users.id).index()
    val receiverId = integer("receiver_id").references(Users.id).index()
    val content = text("content")
    val isRead = bool("is_read").default(false)
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)
}