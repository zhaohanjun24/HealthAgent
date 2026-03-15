package com.example.healthagent.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.healthagent.data.repository.UserRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val userRepo = UserRepository(application)

    /**
     * Null = DataStore hasn't emitted yet (still loading).
     * False = not logged in. True = logged in.
     * SplashScreen waits for non-null before navigating.
     */
    val isLoggedIn: StateFlow<Boolean?> = userRepo.isLoggedIn
        .map { it as Boolean? }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun register(name: String, email: String, onComplete: () -> Unit) {
        viewModelScope.launch {
            userRepo.register(name, email)
            onComplete()
        }
    }
}
