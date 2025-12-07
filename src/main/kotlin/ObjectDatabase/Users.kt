package com.example.ObjectDatabase

import org.jetbrains.exposed.sql.javatime.timestamp


import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp

enum class UserStatus {
    Active, Blocked
}
object Users : Table("users") {
    val id = integer("id").autoIncrement()
    val email = varchar("email", 255).uniqueIndex()
    val passwordHash = varchar("password_hash", 255)
    val username = varchar("username", 50).uniqueIndex()
    val description = text("description").nullable()
    val avatarUrl = text("avatar_url").nullable()

    val status = enumerationByName("status", 20, UserStatus::class)
        .default(UserStatus.Active)

    val createdAt = timestamp("created_at")
        .defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)
}
