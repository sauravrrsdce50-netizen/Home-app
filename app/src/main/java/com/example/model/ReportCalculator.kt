package com.example.model

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class CostStage(val name: String, val sharePercent: Int, val costLakhs: Float)
data class MaterialItem(val name: String, val quantity: String)
data class VastuCheckItem(val label: String, val zone: String, val isOk: Boolean, val note: String)

data class StructuralDesignRow(
    val member: String,
    val sizeSpec: String,
    val mainSteel: String,
    val tiesOrDist: String,
    val coverAndClause: String
)

data class StructuralSummary(
    val concreteGrade: String,
    val steelGrade: String,
    val assumedSbcKnM2: Int,
    val exposureClass: String,
    val maxSpanFt: Float,
    val estColumnLoadKn: Int,
    val developmentLength: String,
    val minCementKgM3: Int,
    val maxWcRatio: String,
    val rows: List<StructuralDesignRow>
)

data class ProjectReport(
    val plotAreaSqFt: Float,
    val builtUpSqFt: Float,
    val totalCostLakhs: Float,
    val rccColumns: Int,
    val costStages: List<CostStage>,
    val materials: List<MaterialItem>,
    val vastuChecks: List<VastuCheckItem>,
    val areaSchedule: List<RoomBlock>,
    val structural: StructuralSummary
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

        val structural = calculateIs456StructuralDesign(project, rccCols)

        return ProjectReport(
            plotAreaSqFt = plotArea,
            builtUpSqFt = builtUp,
            totalCostLakhs = totalCost / 100_000f,
            rccColumns = rccCols,
            costStages = stages,
            materials = materials,
            vastuChecks = vastuChecks,
            areaSchedule = gBlocks,
            structural = structural
        )
    }

    /**
     * Preliminary residential RCC structural member sizing following IS 456:2000 (Limit State Method).
     * Assumes Fe 500 TMT bars, residential live load 2.0 kN/m² (IS 875 Part 2), Moderate exposure,
     * and safe bearing capacity (SBC) 150 kN/m². Final design must be verified by a licensed engineer.
     */
    private fun calculateIs456StructuralDesign(
        project: HouseProject,
        rccCols: Int
    ): StructuralSummary {
        val floors = project.floors.coerceIn(1, 4)
        val isHighGrade = floors >= 3
        val concreteGrade = if (isHighGrade) "M25" else "M20"
        val steelGrade = "Fe 500"
        val sbcKnM2 = 150
        val exposure = if (isHighGrade) "Moderate" else "Mild"
        val minCement = 300 // IS 456 Table 5 (Mild/Moderate RCC)
        val maxWc = if (isHighGrade) "0.50" else "0.55" // IS 456 Table 5
        val ld = if (isHighGrade) "41φ (≈500mm @ Ø12)" else "49φ (≈590mm @ Ø12)"

        // Effective grid span derived from plot dimensions (capped to typical residential bays)
        val colsX = max(2, ceil(project.plotW / 12f + 1f).toInt())
        val colsY = max(2, ceil(project.plotL / 12f + 1f).toInt())
        val bayXFt = (project.plotW / (colsX - 1)).coerceIn(6f, 14f)
        val bayYFt = (project.plotL / (colsY - 1)).coerceIn(6f, 14f)
        val maxSpanFt = max(bayXFt, bayYFt)
        val minSpanFt = min(bayXFt, bayYFt)

        val maxSpanMm = maxSpanFt * 304.8f
        val minSpanMm = minSpanFt * 304.8f

        // Tributary area per interior column (sq.m) & factored axial load Pu (IS 456 LSM)
        val tribAreaM2 = ((bayXFt * 0.3048f) * (bayYFt * 0.3048f)).coerceAtLeast(4.5f)
        // ~11.5 kN/m²/floor service load (slab + finishes + brick walls + live load) x 1.5 partial safety factor
        val unfactoredLoadKn = tribAreaM2 * floors * 11.5f * 1.10f
        val puKn = (unfactoredLoadKn * 1.5f).roundToInt()

        // Column sizing (IS 456 Cl. 26.5.3.1 & 39.3)
        val (colB, colD, colBars, mainBarDia) = when (floors) {
            1 -> Quad(230, 230, "4#12 + 2#10", 12)
            2 -> Quad(230, 300, if (puKn > 650) "6#12" else "4#12 + 2#12", 12)
            3 -> Quad(230, 380, if (puKn > 1050) "4#16 + 4#12" else "6#16", 16)
            else -> Quad(300, 380, if (puKn > 1450) "4#20 + 4#16" else "8#16", 16)
        }
        val tieSpacing = min(min(colB, colD), min(16 * mainBarDia, 300))

        // Isolated footing size from SBC = 150 kN/m² (10% self-weight allowance)
        val reqFootingAreaM2 = (unfactoredLoadKn * 1.10f) / sbcKnM2
        val rawSideMm = (sqrt(reqFootingAreaM2) * 1000f).coerceAtLeast(1000f)
        val footingSideMm = (ceil(rawSideMm / 150f) * 150f).toInt().coerceIn(1050, 2700)
        val footingDepthMm = when (floors) {
            1 -> 300
            2 -> 375
            3 -> 450
            else -> 525
        }
        val footingSteel = if (floors <= 2) "Ø10 @ 150 c/c B/W" else "Ø12 @ 150 c/c B/W"

        // Floor beam depth from deflection control L/d = 12..15 (IS 456 Cl. 23.2.1)
        val rawBeamDepth = (maxSpanMm / 13f).coerceAtLeast(300f)
        val beamDepthMm = (ceil(rawBeamDepth / 75f) * 75f).toInt().coerceIn(300, 525)
        val beamSteel = when {
            maxSpanFt <= 10.5f -> "T: 2#12 | B: 3#12"
            floors <= 2 -> "T: 2#12+1#12ex | B: 2#16+1#12"
            else -> "T: 2#16+1#12ex | B: 3#16"
        }

        // Plinth beam (ground contact, min 40mm cover)
        val plinthDepthMm = if (floors >= 3) 380 else 300
        val plinthSteel = if (floors >= 3) "T: 3#12 | B: 3#12" else "T: 2#12 | B: 3#12"

        // Slab thickness from IS 456 Cl. 23.2.1 (continuous two-way span/28..32, min 125mm)
        val rawSlabMm = max(125f, minSpanMm / 28f)
        val slabMm = (ceil(rawSlabMm / 25f) * 25f).toInt().coerceIn(125, 175)
        val slabMain = if (slabMm >= 150) "Ø10 @ 150 c/c" else "Ø8 @ 150 c/c"

        val maxSpanFormatted = String.format(Locale.US, "%.1f", maxSpanFt).toFloat()

        val rows = listOf(
            StructuralDesignRow(
                member = "Column (C1, ×$rccCols)",
                sizeSpec = "$colB × $colD mm",
                mainSteel = colBars,
                tiesOrDist = "Ø8 @ $tieSpacing c/c",
                coverAndClause = "40 mm • Cl. 26.5.3"
            ),
            StructuralDesignRow(
                member = "Footing (F1)",
                sizeSpec = "${footingSideMm}×${footingSideMm}×${footingDepthMm} mm",
                mainSteel = footingSteel,
                tiesOrDist = "PCC 1:4:8 (100mm)",
                coverAndClause = "50 mm • Cl. 26.4.2"
            ),
            StructuralDesignRow(
                member = "Plinth Beam (PB)",
                sizeSpec = "230 × $plinthDepthMm mm",
                mainSteel = plinthSteel,
                tiesOrDist = "Ø8 @ 150 c/c",
                coverAndClause = "40 mm • Table 16"
            ),
            StructuralDesignRow(
                member = "Floor Beam (FB)",
                sizeSpec = "230 × $beamDepthMm mm",
                mainSteel = beamSteel,
                tiesOrDist = "Ø8 @ 100/150 c/c",
                coverAndClause = "25 mm • Cl. 23.2.1"
            ),
            StructuralDesignRow(
                member = "RCC Slab (S1)",
                sizeSpec = "$slabMm mm thick",
                mainSteel = slabMain,
                tiesOrDist = "Dist Ø8 @ 200 c/c",
                coverAndClause = "20 mm • Cl. 26.5.2"
            ),
            StructuralDesignRow(
                member = "Stair Waist Slab",
                sizeSpec = "150 mm thick",
                mainSteel = "Ø10 @ 150 c/c",
                tiesOrDist = "Dist Ø8 @ 200 c/c",
                coverAndClause = "20 mm • Cl. 33.1"
            ),
            StructuralDesignRow(
                member = "Lintel Beam (LB)",
                sizeSpec = "230 × 150 mm",
                mainSteel = "T: 2#10 | B: 2#10",
                tiesOrDist = "Ø6/Ø8 @ 150 c/c",
                coverAndClause = "25 mm • Table 16"
            ),
            StructuralDesignRow(
                member = "Chajja (≤600mm)",
                sizeSpec = "100 mm thick",
                mainSteel = "Top Ø8 @ 150 c/c",
                tiesOrDist = "Dist Ø8 @ 200 c/c",
                coverAndClause = "20 mm • Cl. 23.2.1"
            )
        )

        return StructuralSummary(
            concreteGrade = concreteGrade,
            steelGrade = steelGrade,
            assumedSbcKnM2 = sbcKnM2,
            exposureClass = exposure,
            maxSpanFt = maxSpanFormatted,
            estColumnLoadKn = puKn,
            developmentLength = ld,
            minCementKgM3 = minCement,
            maxWcRatio = maxWc,
            rows = rows
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
