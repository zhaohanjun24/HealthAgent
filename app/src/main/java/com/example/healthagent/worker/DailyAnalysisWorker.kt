package com.example.healthagent.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.healthagent.data.repository.ChatRepository
import com.example.healthagent.data.repository.UserRepository
import kotlinx.coroutines.flow.first

class DailyAnalysisWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val userRepo = UserRepository(applicationContext)
            val isLoggedIn = userRepo.isLoggedIn.first()
            if (!isLoggedIn) return Result.success()

            val userId = userRepo.getUserId()
            val sessionId = userRepo.getSessionId()
            val chatRepo = ChatRepository(applicationContext)
            val recentCount = chatRepo.getRecentMessages(10).size

            val prompt = "DAILY_ANALYSIS: Please review all information from the last 10 days " +
                "($recentCount messages in our conversation history). If there is any conclusion " +
                "relevant to the user's health or well-being, or any direction worth suggesting, " +
                "please share it with the user in a compassionate and concise message."

            chatRepo.sendSystemPrompt(prompt, userId, sessionId)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
