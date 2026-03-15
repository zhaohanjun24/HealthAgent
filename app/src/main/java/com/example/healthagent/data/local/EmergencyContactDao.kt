package com.example.healthagent.data.local

import androidx.room.*
import com.example.healthagent.data.model.EmergencyContact
import kotlinx.coroutines.flow.Flow

@Dao
interface EmergencyContactDao {
    @Query("SELECT * FROM emergency_contacts ORDER BY name ASC")
    fun getAll(): Flow<List<EmergencyContact>>

    @Query("SELECT * FROM emergency_contacts ORDER BY name ASC")
    suspend fun getAllOnce(): List<EmergencyContact>

    @Insert
    suspend fun insert(contact: EmergencyContact)

    @Delete
    suspend fun delete(contact: EmergencyContact)

    @Update
    suspend fun update(contact: EmergencyContact)
}
