package com.example.ObjectDatabase

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp



object Posts : Table("posts") {
    val id = integer("id").autoIncrement()
    val userId = integer("user_id").references(Users.id)

    val contentText = text("content_text")
    val imageUrl = text("image_url").nullable()   // прикрепление не обязательно

    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, userId) // Индекс для быстрого поиска постов пользователя
    }
}
