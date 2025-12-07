package com.example.ObjectDatabase

import org.jetbrains.exposed.dao.id.IntIdTable
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp

object PostLikes: IntIdTable("post_likes") {
    val post_id = integer("post_id").references(Posts.id).index()
    val user_id = integer("user_id").references(Users.id).index()
    val created_at = timestamp("created_at").defaultExpression(CurrentTimestamp)


    init {
        uniqueIndex(post_id, user_id) // Один лайк от пользователя на пост
        index(false, post_id)
        index(false, user_id)
    }
}