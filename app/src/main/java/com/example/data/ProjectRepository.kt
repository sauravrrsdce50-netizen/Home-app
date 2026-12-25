package com.example.data

import com.example.data.db.ProjectDao
import com.example.data.db.ProjectEntity
import com.example.model.HouseProject
import com.example.model.PlanGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProjectRepository(private val dao: ProjectDao) {

    fun observeProject(): Flow<HouseProject?> =
        dao.observeActiveProject().map { entity ->
            entity?.jsonPayload?.let { ProjectSerializer.fromJson(it) }
        }

    suspend fun loadOrCreateDefault(): HouseProject {
        val saved = dao.getActiveProject()?.jsonPayload?.let { ProjectSerializer.fromJson(it) }
        if (saved != null) return saved
        val ground = PlanGenerator.generateDefaultPlan(
            20f, 40f,
            com.example.model.GenerationOptions(beds = 2, parking = true, puja = true)
        )
        val first = PlanGenerator.copyForUpperFloor(ground)
        val initial = HouseProject(
            plotW = 20f,
            plotL = 40f,
            floors = 2,
            floorBlocks = listOf(ground, first, emptyList(), emptyList())
        )
        saveProject(initial)
        return initial
    }

    suspend fun saveProject(project: HouseProject) {
        val json = ProjectSerializer.toJson(project)
        dao.upsertProject(
            ProjectEntity(
                id = 1,
                name = "${project.plotW.toInt()}x${project.plotL.toInt()} ${project.facing}",
                jsonPayload = json,
                updatedAt = System.currentTimeMillis()
            )
        )
    }
}
