package com.example.healthagent.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey
    val id: Int = 1,
    // Basic identity
    val name: String = "",
    val preferredName: String = "",
    val email: String = "",
    val dateOfBirth: String = "",
    val age: String = "",
    val sex: String = "",
    // Physical
    val weight: String = "",
    val height: String = "",
    val bloodType: String = "",
    // Medical
    val conditions: String = "",
    val medications: String = "",
    val allergies: String = "",
    // Care team & admin
    val primaryPhysician: String = "",
    val insuranceInfo: String = "",
    // Emergency
    val emergencyEmail: String = "",
    // Extra
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
