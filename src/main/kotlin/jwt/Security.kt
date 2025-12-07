package com.example.jwt

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*

fun Application.configureSecurity() {
    val secret = "your-secret-key-change-in-production"
    val issuer = "com.example"
    val audience = "users"

    install(Authentication) {
        jwt("auth-jwt") {
            realm = "com.example"

            // Создаем JWTVerifier
            val jwtVerifier: JWTVerifier = JWT
                .require(Algorithm.HMAC256(secret))
                .withIssuer(issuer)
                .withAudience(audience)
                .build()

            // Передаем его в функцию verifier()
            verifier { jwtVerifier }

            validate { credential ->
                val userId = credential.payload.getClaim("userId").asInt()
                val username = credential.payload.getClaim("username").asString()

                if (userId != null && username != null && username.isNotEmpty()) {
                    JWTPrincipal(credential.payload)
                } else {
                    null
                }
            }
        }
    }
}