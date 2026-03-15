package com.example.healthagent.data.local

import androidx.room.*
import com.example.healthagent.data.model.Symptom
import kotlinx.coroutines.flow.Flow

@Dao
interface SymptomDao {
    @Query("SELECT * FROM symptoms ORDER BY timestamp DESC")
    fun getAll(): Flow<List<Symptom>>

    @Query("SELECT * FROM symptoms WHERE status = 'active' ORDER BY timestamp DESC")
    fun getActive(): Flow<List<Symptom>>

    @Query("SELECT * FROM symptoms ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<Symptom>

    @Insert
    suspend fun insert(symptom: Symptom): Long

    @Update
    suspend fun update(symptom: Symptom)

    @Delete
    suspend fun delete(symptom: Symptom)

    @Query("UPDATE symptoms SET status = 'resolved' WHERE id = :id")
    suspend fun resolve(id: Long)
}
