package com.example

import com.example.jwt.configureSecurity
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.websocket.*
import kotlin.time.Duration.Companion.seconds

fun main() {
    embeddedServer(Netty, port = 8080, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    install(WebSockets) {
        pingPeriod = 15.seconds
        timeout = 15.seconds
        maxFrameSize = Long.MAX_VALUE
        masking = false
    }
    configureHTTP()
    configureMonitoring()
    configureDatabases()
    configureSecurity()
    install(ContentNegotiation) {
        json()
    }
    routing {
        registerAllRoutes()
        postAllRoutes()
        chatsAllRoutes()
        routeAdmins()
    }
}