package com.example.model

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

data class CostStage(val name: String, val sharePercent: Int, val costLakhs: Float)
data class MaterialItem(val name: String, val quantity: String)
data class VastuCheckItem(val label: String, val zone: String, val isOk: Boolean, val note: String)

data class ProjectReport(
    val plotAreaSqFt: Float,
    val builtUpSqFt: Float,
    val totalCostLakhs: Float,
    val rccColumns: Int,
    val costStages: List<CostStage>,
    val materials: List<MaterialItem>,
    val vastuChecks: List<VastuCheckItem>,
    val areaSchedule: List<RoomBlock>
)

object ReportCalculator {
    fun calculate(project: HouseProject): ProjectReport {
        val plotArea = project.plotW * project.plotL
        val builtUp = plotArea * project.floors
        val totalCost = builtUp * project.ratePerSqft
        val rccCols = max(
            4,
            (ceil(project.plotW / 12f + 1f).toInt()) * (ceil(project.plotL / 12f + 1f).toInt())
        )

        val stages = listOf(
            CostStage("Foundation & Plinth", 15, (totalCost * 0.15f) / 100_000f),
            CostStage("RCC Superstructure", 25, (totalCost * 0.25f) / 100_000f),
            CostStage("Brickwork & Plaster", 16, (totalCost * 0.16f) / 100_000f),
            CostStage("Flooring & Tiles", 12, (totalCost * 0.12f) / 100_000f),
            CostStage("Plumbing & Electrical", 14, (totalCost * 0.14f) / 100_000f),
            CostStage("Doors, Windows & Paint", 18, (totalCost * 0.18f) / 100_000f)
        )

        val materials = listOf(
            MaterialItem("Cement (OPC / PPC)", "${(builtUp * 0.42f).roundToInt()} Bags"),
            MaterialItem("TMT Steel (10 / 12 / 16mm)", "${(builtUp * 3.8f).roundToInt()} kg"),
            MaterialItem("River Sand", "${(builtUp * 1.8f).roundToInt()} cft"),
            MaterialItem("Aggregate (20mm / 10mm)", "${(builtUp * 1.35f).roundToInt()} cft"),
            MaterialItem("Red Bricks / AAC Blocks", "${(builtUp * 8.5f).roundToInt()} Nos")
        )

        val gBlocks = project.floorBlocks.firstOrNull().orEmpty()
        val vastuTypes = setOf("kitchen", "master", "puja", "stair", "bath")
        val vastuChecks = gBlocks.filter { it.type in vastuTypes }.map { b ->
            val cx = (b.x + b.w / 2f) / max(1f, project.plotW)
            val cy = (b.y + b.h / 2f) / max(1f, project.plotL)
            val rowName = when {
                cy < 0.33f -> "Back"
                cy > 0.66f -> "Front"
                else -> "Mid"
            }
            val colName = when {
                cx < 0.33f -> "Left"
                cx > 0.66f -> "Right"
                else -> "Center"
            }
            var ok = true
            var note = "Good placement"
            if (b.type == "kitchen" && cx > 0.66f && cy < 0.33f) {
                ok = false
                note = "Prefer SE / NW Agni zone"
            }
            if (b.type == "puja" && cy > 0.66f) {
                ok = true
                note = "Ideal near NE / bright front"
            }
            if (b.type == "bath" && cx in 0.33f..0.66f && cy in 0.33f..0.66f) {
                ok = false
                note = "Avoid exact Brahmasthan center"
            }
            if (b.type == "master" && cy > 0.66f) {
                ok = false
                note = "Prefer SW / quiet rear zone"
            }
            VastuCheckItem(b.label, "$rowName-$colName", ok, note)
        }

        return ProjectReport(
            plotAreaSqFt = plotArea,
            builtUpSqFt = builtUp,
            totalCostLakhs = totalCost / 100_000f,
            rccColumns = rccCols,
            costStages = stages,
            materials = materials,
            vastuChecks = vastuChecks,
            areaSchedule = gBlocks
        )
    }
}
