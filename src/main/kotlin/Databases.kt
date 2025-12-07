package com.example

import com.example.ObjectDatabase.*
import io.ktor.server.application.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction

fun Application.configureDatabases(): Boolean {
    return try {
        // Берём данные подключения из application.conf
        val host = environment.config.property("postgres.host").getString()
        val port = environment.config.property("postgres.port").getString()
        val dbName = environment.config.property("postgres.database").getString()
        val user = environment.config.property("postgres.user").getString()
        val password = environment.config.property("postgres.password").getString()

        val url = "jdbc:postgresql://$host:$port/$dbName"

        // Подключение к базе
        Database.connect(
            url = url,
            driver = "org.postgresql.Driver",
            user = user,
            password = password
        )

        // Создание схем (если не существует)
        transaction {
            SchemaUtils.create(
                Users, Posts, PostLikes,
                Subscriptions, Comments, Chats,
                Messages, Notifications, Reports
            )
        }

        println("Подключение к базе данных прошло успешно")
        true
    } catch (e: Exception) {
        println("Ошибка подключения к базе данных: ${e.message}")
        false
    }
}
