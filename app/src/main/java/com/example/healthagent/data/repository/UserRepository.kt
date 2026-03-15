package com.example.healthagent.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.healthagent.data.local.AppDatabase
import com.example.healthagent.data.model.EmergencyContact
import com.example.healthagent.data.model.Symptom
import com.example.healthagent.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

class UserRepository(private val context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val profileDao = db.userProfileDao()
    private val contactDao = db.emergencyContactDao()
    private val symptomDao = db.symptomDao()

    companion object {
        val KEY_IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        val KEY_USER_ID = stringPreferencesKey("user_id")
        val KEY_USER_NAME = stringPreferencesKey("user_name")
        val KEY_SESSION_ID = stringPreferencesKey("session_id")
        val KEY_WELCOME_SHOWN = booleanPreferencesKey("welcome_shown")
        val KEY_PROFILE_COMPLETED = booleanPreferencesKey("profile_completed")
    }

    val isLoggedIn: Flow<Boolean> = context.dataStore.data.map { it[KEY_IS_LOGGED_IN] ?: false }
    val userId: Flow<String> = context.dataStore.data.map { it[KEY_USER_ID] ?: "" }
    val sessionId: Flow<String> = context.dataStore.data.map { it[KEY_SESSION_ID] ?: "" }
    val userName: Flow<String> = context.dataStore.data.map { it[KEY_USER_NAME] ?: "" }
    val welcomeShown: Flow<Boolean> = context.dataStore.data.map { it[KEY_WELCOME_SHOWN] ?: false }
    val profileCompleted: Flow<Boolean> = context.dataStore.data.map { it[KEY_PROFILE_COMPLETED] ?: false }

    suspend fun register(name: String, email: String) {
        val uid = email.replace(Regex("[^a-zA-Z0-9]"), "_")
        val sid = "session_${System.currentTimeMillis()}"
        context.dataStore.edit { prefs ->
            prefs[KEY_IS_LOGGED_IN] = true
            prefs[KEY_USER_ID] = uid
            prefs[KEY_USER_NAME] = name
            prefs[KEY_SESSION_ID] = sid
            prefs[KEY_WELCOME_SHOWN] = false
            prefs[KEY_PROFILE_COMPLETED] = false
        }
    }

    suspend fun markWelcomeShown() {
        context.dataStore.edit { it[KEY_WELCOME_SHOWN] = true }
    }

    suspend fun markProfileCompleted() {
        context.dataStore.edit { it[KEY_PROFILE_COMPLETED] = true }
    }

    suspend fun getUserId(): String = context.dataStore.data.map { it[KEY_USER_ID] ?: "" }.first()
    suspend fun getSessionId(): String = context.dataStore.data.map { it[KEY_SESSION_ID] ?: "" }.first()
    suspend fun getUserName(): String = context.dataStore.data.map { it[KEY_USER_NAME] ?: "" }.first()

    fun getUserProfile(): Flow<UserProfile?> = profileDao.getProfile()
    suspend fun getUserProfileOnce(): UserProfile? = profileDao.getProfileOnce()

    suspend fun saveUserProfile(profile: UserProfile) = profileDao.insert(profile)

    fun getEmergencyContacts(): Flow<List<EmergencyContact>> = contactDao.getAll()
    suspend fun getEmergencyContactsOnce(): List<EmergencyContact> = contactDao.getAllOnce()
    suspend fun addEmergencyContact(contact: EmergencyContact) = contactDao.insert(contact)
    suspend fun removeEmergencyContact(contact: EmergencyContact) = contactDao.delete(contact)
    suspend fun updateEmergencyContact(contact: EmergencyContact) = contactDao.update(contact)

    // Symptom journal
    fun getSymptoms(): Flow<List<Symptom>> = symptomDao.getAll()
    suspend fun getSymptomsOnce(): List<Symptom> = symptomDao.getAllOnce()
    suspend fun addSymptom(symptom: Symptom) = symptomDao.insert(symptom)
    suspend fun resolveSymptom(id: Long) = symptomDao.resolve(id)
    suspend fun deleteSymptom(symptom: Symptom) = symptomDao.delete(symptom)
}
