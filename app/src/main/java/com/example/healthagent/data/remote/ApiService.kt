package com.example.healthagent.data.remote

import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface ApiService {

    @POST("api/chat")
    suspend fun sendText(@Body request: ChatRequest): Response<ChatResponse>

    @Multipart
    @POST("api/voice")
    suspend fun sendAudio(@Part audio: MultipartBody.Part): Response<ChatResponse>

    @POST("api/tts")
    suspend fun textToSpeech(@Body request: TtsRequest): Response<ResponseBody>

    @GET("api/voices")
    suspend fun getVoices(): Response<List<VoiceInfo>>
}
