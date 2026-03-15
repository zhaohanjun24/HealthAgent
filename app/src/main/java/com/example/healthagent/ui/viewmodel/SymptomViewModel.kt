package com.example.healthagent.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.healthagent.data.model.Symptom
import com.example.healthagent.data.repository.UserRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SymptomViewModel(application: Application) : AndroidViewModel(application) {

    private val userRepo = UserRepository(application)

    val symptoms: StateFlow<List<Symptom>> = userRepo.getSymptoms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addSymptom(
        name: String,
        severity: Int,
        duration: String,
        bodyArea: String,
        notes: String
    ) {
        viewModelScope.launch {
            userRepo.addSymptom(
                Symptom(
                    name = name.trim(),
                    severity = severity,
                    duration = duration.trim(),
                    bodyArea = bodyArea.trim(),
                    notes = notes.trim()
                )
            )
        }
    }

    fun resolveSymptom(symptom: Symptom) {
        viewModelScope.launch { userRepo.resolveSymptom(symptom.id) }
    }

    fun deleteSymptom(symptom: Symptom) {
        viewModelScope.launch { userRepo.deleteSymptom(symptom) }
    }
}
