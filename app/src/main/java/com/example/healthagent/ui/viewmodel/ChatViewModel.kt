package com.example.healthagent.ui.viewmodel

import android.app.Application
import android.media.MediaPlayer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.healthagent.data.model.Message
import com.example.healthagent.data.remote.ChatResponse
import com.example.healthagent.data.remote.RetrofitInstance
import com.example.healthagent.data.remote.TtsRequest
import com.example.healthagent.data.remote.VoiceInfo
import com.example.healthagent.data.repository.ChatRepository
import com.example.healthagent.data.repository.UserRepository
import com.example.healthagent.util.AudioRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val chatRepo = ChatRepository(application)
    private val userRepo = UserRepository(application)
    private val audioRecorder = AudioRecorder(application)
    private val api = RetrofitInstance.api

    private var mediaPlayer: MediaPlayer? = null
    private var selectedVoiceId: String = "KRo-uwfno-KcEgBM" // Abigail (warm & empathetic)

    val messages: StateFlow<List<Message>> = chatRepo.messages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _emergencyServicesDialogVisible = MutableStateFlow(false)
    val emergencyServicesDialogVisible: StateFlow<Boolean> = _emergencyServicesDialogVisible.asStateFlow()

    private val _emergencySummary = MutableStateFlow<String?>(null)
    val emergencySummary: StateFlow<String?> = _emergencySummary.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<VoiceInfo>> = _availableVoices.asStateFlow()

    init {
        loadVoices()
    }

    private fun loadVoices() {
        viewModelScope.launch {
            try {
                val resp = api.getVoices()
                if (resp.isSuccessful) {
                    _availableVoices.value = resp.body() ?: emptyList()
                }
            } catch (_: Exception) { }
        }
    }

    fun selectVoice(voiceId: String) {
        selectedVoiceId = voiceId
    }

    fun showWelcomeMessageIfNeeded() {
        viewModelScope.launch {
            val shown = userRepo.welcomeShown.first()
            if (!shown) {
                chatRepo.insertLocalAgentMessage(
                    "Hello, start by filling out a simple medical profile, or skip and go to journal"
                )
                userRepo.markWelcomeShown()
            }
        }
    }

    fun sendTextMessage(text: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val userId = userRepo.getUserId()
            val sessionId = userRepo.getSessionId()
            chatRepo.sendTextMessage(text, userId, sessionId)
                .onSuccess { response -> speakServerTts(response) }
                .onFailure { _error.value = "Could not reach the assistant: ${it.message}" }
            _isLoading.value = false
        }
    }

    fun startRecording() {
        currentAudioFile = audioRecorder.startRecording()
        _isRecording.value = true
    }

    private var currentAudioFile: File? = null

    fun stopRecordingAndSend() {
        val file = audioRecorder.stopRecording()
        _isRecording.value = false
        file?.let {
            viewModelScope.launch {
                _isLoading.value = true
                val userId = userRepo.getUserId()
                val sessionId = userRepo.getSessionId()
                chatRepo.sendAudioMessage(it, userId, sessionId)
                    .onSuccess { response -> speakServerTts(response) }
                    .onFailure { _error.value = "Could not send audio: ${it.message}" }
                _isLoading.value = false
            }
        }
    }

    fun requestEmergencySummary() {
        viewModelScope.launch {
            _isLoading.value = true
            val userId = userRepo.getUserId()
            val sessionId = userRepo.getSessionId()
            val name = userRepo.getUserName()
            val profile = userRepo.getUserProfileOnce()
            val profileSummary = if (profile != null) {
                val displayName = profile.preferredName.ifBlank { profile.name.ifBlank { name } }
                "Name: $displayName, Age: ${profile.age}, Sex: ${profile.sex}, " +
                "Blood type: ${profile.bloodType}, Weight: ${profile.weight}, Height: ${profile.height}, " +
                "Conditions: ${profile.conditions}, Medications: ${profile.medications}, " +
                "Allergies: ${profile.allergies}, Physician: ${profile.primaryPhysician}"
            } else if (name.isNotBlank()) {
                "Name: $name — no detailed medical profile on file"
            } else {
                "No medical profile on file"
            }

            val prompt = "EMERGENCY_SERVICES_CONTACT: The user is contacting emergency services. " +
                "Please prepare a concise medical summary of the user that would be relevant to " +
                "first responders based on this profile: $profileSummary. " +
                "Also include any relevant recent context from our conversation."

            chatRepo.sendSystemPrompt(prompt, userId, sessionId)
                .onSuccess { response ->
                    _emergencySummary.value = response.reply
                    speakServerTts(response)
                }
                .onFailure { _error.value = "Could not retrieve medical summary." }
            _isLoading.value = false
        }
    }

    fun showEmergencyServicesDialog() { _emergencyServicesDialogVisible.value = true }
    fun dismissEmergencyServicesDialog() { _emergencyServicesDialogVisible.value = false }
    fun clearEmergencySummary() { _emergencySummary.value = null }
    fun clearError() { _error.value = null }

    fun stopSpeaking() {
        mediaPlayer?.apply { if (isPlaying) stop(); release() }
        mediaPlayer = null
        _isSpeaking.value = false
    }

    /**
     * Sends the reply text to /api/tts with the emotion-tuned speed/temp
     * from the chat response, then plays the returned audio.
     */
    private fun speakServerTts(response: ChatResponse) {
        if (response.reply.isBlank()) return

        viewModelScope.launch {
            try {
                val ttsReq = TtsRequest(
                    text = response.reply,
                    voice_id = selectedVoiceId,
                    speed = response.tts_speed ?: 0f,
                    temp = response.tts_temp ?: 0.65f
                )
                val ttsResp = api.textToSpeech(ttsReq)
                if (ttsResp.isSuccessful) {
                    val audioBytes = ttsResp.body()?.bytes()
                    if (audioBytes != null && audioBytes.size > 200) {
                        playAudioBytes(audioBytes)
                        return@launch
                    }
                }
            } catch (_: Exception) { }
            // Server TTS unavailable — no audio playback (text is still shown in chat)
        }
    }

    private suspend fun playAudioBytes(bytes: ByteArray) {
        withContext(Dispatchers.IO) {
            val tmpFile = File.createTempFile("tts_", ".audio", getApplication<Application>().cacheDir)
            FileOutputStream(tmpFile).use { it.write(bytes) }

            withContext(Dispatchers.Main) {
                stopSpeaking()
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(tmpFile.absolutePath)
                    setOnCompletionListener {
                        _isSpeaking.value = false
                        it.release()
                        mediaPlayer = null
                        tmpFile.delete()
                    }
                    setOnErrorListener { mp, _, _ ->
                        _isSpeaking.value = false
                        mp.release()
                        mediaPlayer = null
                        tmpFile.delete()
                        true
                    }
                    prepare()
                    start()
                    _isSpeaking.value = true
                }
            }
        }
    }

    override fun onCleared() {
        stopSpeaking()
        super.onCleared()
    }
}
