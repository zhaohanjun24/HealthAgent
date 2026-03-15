package com.example.healthagent.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "symptoms")
data class Symptom(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val severity: Int = 0,       // 0–10
    val duration: String = "",
    val bodyArea: String = "",
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = "active" // "active" | "resolved"
)
