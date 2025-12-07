package com.example.enumTypes

import kotlinx.serialization.Serializable



@Serializable
enum class ReportStatus {
    Pending,
    Approved,
    Resolved
}

