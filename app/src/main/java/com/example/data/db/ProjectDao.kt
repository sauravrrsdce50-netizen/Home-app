package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE id = 1 LIMIT 1")
    fun observeActiveProject(): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = 1 LIMIT 1")
    suspend fun getActiveProject(): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)
}
