package com.example.healthagent.data.remote

data class ChatRequest(
    val message: String,
    val history: List<HistoryEntry> = emptyList()
)

data class HistoryEntry(
    val role: String,
    val content: String
)

data class ChatResponse(
    val reply: String = "",
    val transcript: String? = null,
    val emotion: String? = null,
    val tts_speed: Float? = null,
    val tts_temp: Float? = null,
    val error: String? = null
)

data class TtsRequest(
    val text: String,
    val voice_id: String = "KRo-uwfno-KcEgBM",
    val speed: Float = 0f,
    val temp: Float = 0.65f
)

data class VoiceInfo(
    val id: String,
    val name: String,
    val gender: String,
    val accent: String,
    val desc: String
)
