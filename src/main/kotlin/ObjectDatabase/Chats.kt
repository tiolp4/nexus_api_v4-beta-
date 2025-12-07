package com.example.ObjectDatabase

import org.jetbrains.exposed.dao.id.IntIdTable
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp

object Chats: IntIdTable("chats") {
    val user1Id = integer("user1_id").references(Users.id).index()
    val user2Id = integer("user2_id").references(Users.id).index()

    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    init {
        uniqueIndex(user1Id, user2Id)
    }
}