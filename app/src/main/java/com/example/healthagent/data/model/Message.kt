package com.example.healthagent.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MessageRole { USER, AGENT }
enum class MessageType { USER_TEXT, USER_AUDIO, AGENT, SYSTEM }

@Entity(tableName = "messages")
data class Message(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val content: String,
    val role: MessageRole,
    val type: MessageType = MessageType.USER_TEXT,
    val timestamp: Long = System.currentTimeMillis(),
    val sessionId: String = "",
    val emotion: String = ""
)
