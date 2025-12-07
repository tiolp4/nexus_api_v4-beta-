package com.example


import com.example.routes.authRoutes
import com.example.routes.profileRoutes
import com.example.routes.publicUserRoutes
import io.ktor.server.routing.Route

fun Route.registerAllRoutes() {
    // Регистрируем все маршруты
    authRoutes()          // POST /register, POST /login
    profileRoutes()       // GET/PUT/DELETE /me и связанные
    publicUserRoutes()    // GET /users, GET /users/{id} и другие публичные
}
