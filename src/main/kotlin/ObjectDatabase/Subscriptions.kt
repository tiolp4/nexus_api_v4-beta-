package com.example.ObjectDatabase

import org.jetbrains.exposed.dao.id.IntIdTable
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp

object Subscriptions : IntIdTable("subscriptions") {
    val followerId = integer("follower_id").references(Users.id).index()
    val followingId = integer("following_id").references(Users.id).index()
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    init {
        uniqueIndex(followerId, followingId)
    }
}
