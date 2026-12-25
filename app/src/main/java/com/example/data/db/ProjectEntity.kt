package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "Active Project",
    val jsonPayload: String,
    val updatedAt: Long = System.currentTimeMillis()
)
