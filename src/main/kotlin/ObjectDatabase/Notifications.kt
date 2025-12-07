package com.example.ObjectDatabase

import com.example.enumTypes.NotificationType
import com.example.enumTypes.ReportStatus
import org.jetbrains.exposed.dao.id.IntIdTable
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp
import org.postgresql.util.PGobject

object Notifications: IntIdTable("notifications") {
    val userId = integer("user_id").references(Users.id).index()

    val type = customEnumeration(
        name = "type",
        sql = "notification_type",
        fromDb = { NotificationType.valueOf(it as String) },
        toDb = { value ->
            PGobject().apply {
                type = "notification_type"
                this.value = (value as NotificationType).name
            }
        }
    )
    val status = varchar("status", 20)

    val referenceId = integer("reference_id").nullable()

    val isRead = bool("is_read").default(false)

    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

}