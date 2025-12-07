package com.example


import com.example.routes.authRoutes
import com.example.routes.profileRoutes
import com.example.routes.publicUserRoutes
import com.example.routesAdminandNotification.notificationRoutes
import com.example.routesAdminandNotification.reportRoutes
import io.ktor.server.routing.Route

fun Route.routeAdmins() {
    // Регистрируем все маршруты
    notificationRoutes()
    reportRoutes()
}
