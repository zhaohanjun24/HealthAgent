package com.example.healthagent.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.healthagent.data.model.UserProfile
import com.example.healthagent.data.repository.UserRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MedicalProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val userRepo = UserRepository(application)

    val profile: StateFlow<UserProfile?> = userRepo.getUserProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveProfile(profile: UserProfile, onComplete: () -> Unit) {
        viewModelScope.launch {
            userRepo.saveUserProfile(profile)
            userRepo.markProfileCompleted()
            onComplete()
        }
    }

    fun skipProfile(onComplete: () -> Unit) {
        viewModelScope.launch {
            userRepo.markProfileCompleted()
            onComplete()
        }
    }
}
