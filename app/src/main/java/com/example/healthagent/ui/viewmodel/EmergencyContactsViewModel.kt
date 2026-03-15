package com.example.healthagent.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.healthagent.data.model.EmergencyContact
import com.example.healthagent.data.repository.UserRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EmergencyContactsViewModel(application: Application) : AndroidViewModel(application) {

    private val userRepo = UserRepository(application)

    val contacts: StateFlow<List<EmergencyContact>> = userRepo.getEmergencyContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addContact(name: String, phone: String, relationship: String) {
        viewModelScope.launch {
            userRepo.addEmergencyContact(EmergencyContact(name = name, phone = phone, relationship = relationship))
        }
    }

    fun removeContact(contact: EmergencyContact) {
        viewModelScope.launch {
            userRepo.removeEmergencyContact(contact)
        }
    }
}
