package com.example.healthagent.data.repository

import android.content.Context
import com.example.healthagent.data.local.AppDatabase
import com.example.healthagent.data.model.Message
import com.example.healthagent.data.model.MessageRole
import com.example.healthagent.data.model.MessageType
import com.example.healthagent.data.remote.ChatRequest
import com.example.healthagent.data.remote.ChatResponse
import com.example.healthagent.data.remote.HistoryEntry
import com.example.healthagent.data.remote.RetrofitInstance
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

class ChatRepository(context: Context) {

    private val messageDao = AppDatabase.getInstance(context).messageDao()
    private val api = RetrofitInstance.api

    val messages: Flow<List<Message>> = messageDao.getAllMessages()

    suspend fun insertLocalAgentMessage(content: String, sessionId: String = "") {
        messageDao.insert(
            Message(content = content, role = MessageRole.AGENT, type = MessageType.SYSTEM, sessionId = sessionId)
        )
    }

    /** Build recent conversation history for the server (last 12 exchanges). */
    private suspend fun buildHistory(): List<HistoryEntry> {
        val recent = messageDao.getMessagesSince(
            System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        )
        return recent.takeLast(12).map { m ->
            HistoryEntry(
                role = if (m.role == MessageRole.USER) "user" else "assistant",
                content = m.content
            )
        }
    }

    suspend fun sendTextMessage(
        text: String,
        userId: String,
        sessionId: String
    ): Result<ChatResponse> {
        messageDao.insert(
            Message(content = text, role = MessageRole.USER, type = MessageType.USER_TEXT, sessionId = sessionId)
        )
        val history = buildHistory()
        return callApi { api.sendText(ChatRequest(message = text, history = history)) }
            .also { result ->
                result.onSuccess { r ->
                    if (r.reply.isNotBlank()) {
                        messageDao.insert(Message(content = r.reply, role = MessageRole.AGENT, sessionId = sessionId, emotion = r.emotion ?: ""))
                    }
                }
            }
    }

    suspend fun sendAudioMessage(
        audioFile: File,
        userId: String,
        sessionId: String
    ): Result<ChatResponse> {
        messageDao.insert(
            Message(content = "[Voice message]", role = MessageRole.USER, type = MessageType.USER_AUDIO, sessionId = sessionId)
        )
        val requestBody = audioFile.asRequestBody("audio/wav".toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("audio", audioFile.name, requestBody)
        return callApi { api.sendAudio(part) }
            .also { result ->
                result.onSuccess { r ->
                    val displayText = if (r.transcript.isNullOrBlank()) r.reply else "You said: \"${r.transcript}\"\n\n${r.reply}"
                    if (displayText.isNotBlank()) {
                        messageDao.insert(Message(content = displayText, role = MessageRole.AGENT, sessionId = sessionId, emotion = r.emotion ?: ""))
                    }
                }
            }
    }

    suspend fun sendSystemPrompt(
        prompt: String,
        userId: String,
        sessionId: String
    ): Result<ChatResponse> {
        val history = buildHistory()
        return callApi { api.sendText(ChatRequest(message = prompt, history = history)) }
            .also { result ->
                result.onSuccess { r ->
                    if (r.reply.isNotBlank()) {
                        messageDao.insert(Message(content = r.reply, role = MessageRole.AGENT, sessionId = sessionId, emotion = r.emotion ?: ""))
                    }
                }
            }
    }

    suspend fun getRecentMessages(days: Int = 10): List<Message> {
        val since = System.currentTimeMillis() - days * 24 * 60 * 60 * 1000L
        return messageDao.getMessagesSince(since)
    }

    private suspend fun <T> callApi(block: suspend () -> retrofit2.Response<T>): Result<T> =
        try {
            val response = block()
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                val errorBody = response.errorBody()?.string() ?: response.message()
                Result.failure(Exception("HTTP ${response.code()}: $errorBody"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
}
