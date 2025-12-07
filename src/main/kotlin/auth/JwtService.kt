package com.example.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.util.*

object JwtService {
    private const val SECRET = "your-secret-key-change-in-production"
    private const val ISSUER = "com.example"
    private const val AUDIENCE = "users"
    private const val VALIDITY_IN_MS = 86400000L

    private val algorithm = Algorithm.HMAC256(SECRET)

    fun generateToken(userId: Int, username: String): String {
        return JWT.create()
            .withIssuer(ISSUER)
            .withAudience(AUDIENCE)
            .withClaim("userId", userId)
            .withClaim("username", username)
            .withExpiresAt(Date(System.currentTimeMillis() + VALIDITY_IN_MS))
            .sign(algorithm)
    }
}