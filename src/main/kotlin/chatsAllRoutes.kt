package com.example

import com.example.message.chatManagementRoutes
import com.example.message.chatMessageRoutes
import com.example.message.chatWebSocketRoutes

import io.ktor.server.routing.Route

fun Route.chatsAllRoutes() {
    // Регистрируем все маршруты
    chatMessageRoutes()
    chatManagementRoutes()
    chatWebSocketRoutes()
}
