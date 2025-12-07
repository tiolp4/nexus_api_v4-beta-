package com.example.dto

data class SubscriptionDTO(
    val id: Int? = null,
    val followerId: Int,
    val followingId: Int,
    val createdAt: String? = null
)
