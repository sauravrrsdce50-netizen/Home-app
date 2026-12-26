package com.example.model

import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class CostStage(val name: String, val sharePercent: Int, val costLakhs: Float)
data class MaterialItem(val name: String, val quantity: String)
data class VastuCheckItem(val label: String, val zone: String, val isOk: Boolean, val note: String)

/**
 * Editable engineering parameters shown in the Excel-style structural sheet.
 * Changing any value live-recalculates the IS 456:2000 sizing, BBS quantities, and PDF/Excel exports.
 */
data class StructuralInputs(
    val sbcKnM2: Float = 150f,
    val liveLoadKnM2: Float = 2.0f,
    val floorHeightFt: Float = 10.0f,
    val concreteGrade: String = "M20", // M20, M25, M30 (auto-adjusted when null/defaulted by floors if user hasn't locked)
    val autoConcreteGrade: Boolean = true,
    val steelGrade: String = "Fe 500", // Fe 415, Fe 500, Fe 550
    val steelRatePerKg: Float = 68f
)

data class StructuralDesignRow(
    val member: String,
    val sizeSpec: String,
    val mainSteel: String,
    val tiesOrDist: String,
    val coverAndClause: String
)

data class StructuralSheetRow(
    val id: String,
    val element: String,
    val count: Int,
    val dimensionLabel: String,
    val concreteM3: Float,
    val steelKgPerM3: Float,
    val steelKg: Float,
    val steelCostRs: Float,
    val formulaNote: String
)

data class StructuralSummary(
    val concreteGrade: String,
    val steelGrade: String,
    val assumedSbcKnM2: Int,
    val liveLoadKnM2: Float,
    val floorHeightFt: Float,
    val exposureClass: String,
    val maxSpanFt: Float,
    val estColumnLoadKn: Int,
    val developmentLength: String,
    val minCementKgM3: Int,
    val maxWcRatio: String,
    val rows: List<StructuralDesignRow>,
    val sheetRows: List<StructuralSheetRow>,
    val totalConcreteM3: Float,
    val totalConcreteCft: Float,
    val totalSteelKg: Float,
    val totalSteelMt: Float,
    val totalSteelCostRs: Float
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
    fun calculate(
        project: HouseProject,
        inputs: StructuralInputs = StructuralInputs()
    ): ProjectReport {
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

        val structural = calculateIs456StructuralDesign(project, rccCols, inputs)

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
     * Preliminary residential RCC structural design & Excel-style takeoff following IS 456:2000 (LSM).
     * Final drawings must be verified by a licensed structural engineer after soil testing & IS 1893 checks.
     */
    private fun calculateIs456StructuralDesign(
        project: HouseProject,
        rccCols: Int,
        inputs: StructuralInputs
    ): StructuralSummary {
        val floors = project.floors.coerceIn(1, 4)
        val sbcKnM2 = inputs.sbcKnM2.coerceIn(50f, 500f)
        val liveLoad = inputs.liveLoadKnM2.coerceIn(1.5f, 5.0f)
        val floorHeightFt = inputs.floorHeightFt.coerceIn(8.5f, 14f)
        val floorHeightM = floorHeightFt * 0.3048f

        val concreteGrade = if (inputs.autoConcreteGrade) {
            if (floors >= 3) "M25" else "M20"
        } else {
            inputs.concreteGrade
        }
        val steelGrade = inputs.steelGrade
        val steelRate = inputs.steelRatePerKg.coerceIn(30f, 150f)

        val exposure = when (concreteGrade) {
            "M30" -> "Severe"
            "M25" -> "Moderate"
            else -> "Mild"
        }
        val minCement = when (concreteGrade) {
            "M30" -> 320 // IS 456 Table 5 (Severe RCC)
            "M25" -> 300 // Moderate RCC
            else -> 300  // Mild RCC
        }
        val maxWc = when (concreteGrade) {
            "M30" -> "0.45"
            "M25" -> "0.50"
            else -> "0.55"
        }
        val ldMult = when {
            concreteGrade == "M30" && steelGrade == "Fe 415" -> 33
            concreteGrade == "M30" -> 38
            concreteGrade == "M25" && steelGrade == "Fe 415" -> 36
            concreteGrade == "M25" -> 41
            steelGrade == "Fe 415" -> 44
            else -> 49
        }
        val ld = "${ldMult}φ (≈${(ldMult * 12)}mm @ Ø12)"

        // Effective grid span derived from plot dimensions
        val colsX = max(2, ceil(project.plotW / 12f + 1f).toInt())
        val colsY = max(2, ceil(project.plotL / 12f + 1f).toInt())
        val bayXFt = (project.plotW / (colsX - 1)).coerceIn(6f, 14f)
        val bayYFt = (project.plotL / (colsY - 1)).coerceIn(6f, 14f)
        val maxSpanFt = max(bayXFt, bayYFt)
        val minSpanFt = min(bayXFt, bayYFt)

        val maxSpanMm = maxSpanFt * 304.8f
        val minSpanMm = minSpanFt * 304.8f
        val plotWM = project.plotW * 0.3048f
        val plotLM = project.plotL * 0.3048f
        val plotAreaM2 = plotWM * plotLM

        // Tributary area per interior column (sq.m) & factored axial load Pu (IS 456 LSM)
        val tribAreaM2 = ((bayXFt * 0.3048f) * (bayYFt * 0.3048f)).coerceAtLeast(4.5f)
        val deadLoadPerFloor = 9.5f // slab + finishes + masonry wall load approx kN/m²
        val unfactoredLoadKn = tribAreaM2 * floors * (deadLoadPerFloor + liveLoad) * 1.10f
        val puKn = (unfactoredLoadKn * 1.5f).roundToInt()

        // Column sizing (IS 456 Cl. 26.5.3.1 & 39.3)
        val (colB, colD, colBars, mainBarDia) = when {
            floors == 1 && puKn < 420 -> Quad(230, 230, "4#12 + 2#10", 12)
            floors <= 2 && puKn < 780 -> Quad(230, 300, if (puKn > 600) "6#12" else "4#12 + 2#12", 12)
            floors <= 3 && puKn < 1150 -> Quad(230, 380, if (puKn > 950) "4#16 + 4#12" else "6#16", 16)
            else -> Quad(300, 380, if (puKn > 1400) "4#20 + 4#16" else "8#16", 16)
        }
        val tieSpacing = min(min(colB, colD), min(16 * mainBarDia, 300))

        // Isolated footing size from SBC (10% self-weight allowance)
        val reqFootingAreaM2 = (unfactoredLoadKn * 1.10f) / sbcKnM2
        val rawSideMm = (sqrt(reqFootingAreaM2) * 1000f).coerceAtLeast(1000f)
        val footingSideMm = (ceil(rawSideMm / 150f) * 150f).toInt().coerceIn(1050, 3000)
        val footingDepthMm = when {
            floors == 1 && footingSideMm <= 1350 -> 300
            floors <= 2 && footingSideMm <= 1800 -> 375
            floors <= 3 && footingSideMm <= 2100 -> 450
            else -> 525
        }
        val footingSteel = if (floors <= 2 && sbcKnM2 >= 120f) "Ø10 @ 150 c/c B/W" else "Ø12 @ 150 c/c B/W"

        // Floor beam depth from deflection control L/d ≈ 12..15 (IS 456 Cl. 23.2.1)
        val rawBeamDepth = (maxSpanMm / 13f).coerceAtLeast(300f)
        val beamDepthMm = (ceil(rawBeamDepth / 75f) * 75f).toInt().coerceIn(300, 525)
        val beamSteel = when {
            maxSpanFt <= 10.5f && liveLoad <= 2.5f -> "T: 2#12 | B: 3#12"
            floors <= 2 -> "T: 2#12+1#12ex | B: 2#16+1#12"
            else -> "T: 2#16+1#12ex | B: 3#16"
        }

        // Plinth beam
        val plinthDepthMm = if (floors >= 3) 380 else 300
        val plinthSteel = if (floors >= 3) "T: 3#12 | B: 3#12" else "T: 2#12 | B: 3#12"

        // Slab thickness from IS 456 Cl. 23.2.1 (continuous two-way span/28, min 125mm)
        val rawSlabMm = max(125f, minSpanMm / 28f)
        val slabMm = (ceil(rawSlabMm / 25f) * 25f).toInt().coerceIn(125, 175)
        val slabMain = if (slabMm >= 150 || liveLoad >= 3.0f) "Ø10 @ 150 c/c" else "Ø8 @ 150 c/c"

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

        // Excel-style Structural Quantity & Steel Sheet (BOQ / BBS Estimate)
        val colM = (colB / 1000f) * (colD / 1000f)
        val footingM = (footingSideMm / 1000f) * (footingSideMm / 1000f)
        val totalGridBeamLenM = (colsY * plotWM) + (colsX * plotLM)
        val footingConcM3 = rccCols * footingM * (footingDepthMm / 1000f) * 0.72f // sloped/stepped factor
        val plinthConcM3 = totalGridBeamLenM * 0.23f * (plinthDepthMm / 1000f)
        val colConcM3 = rccCols * colM * (floorHeightM * floors + 1.2f) // incl. pedestal below GL
        val beamConcM3 = totalGridBeamLenM * floors * 0.23f * (beamDepthMm / 1000f)
        val slabConcM3 = plotAreaM2 * floors * (slabMm / 1000f)
        val stairConcM3 = floors * (2.6f * 1.05f * 0.22f)
        val lintelLenM = (plotWM + plotLM) * 0.65f * floors
        val lintelConcM3 = lintelLenM * 0.23f * 0.15f
        val chajjaConcM3 = plotWM * floors * 0.60f * 0.10f

        fun makeRow(
            id: String,
            element: String,
            count: Int,
            dimLabel: String,
            concM3: Float,
            steelKgPerM3: Float,
            formula: String
        ): StructuralSheetRow {
            val steelKg = concM3 * steelKgPerM3
            return StructuralSheetRow(
                id = id,
                element = element,
                count = count,
                dimensionLabel = dimLabel,
                concreteM3 = concM3,
                steelKgPerM3 = steelKgPerM3,
                steelKg = steelKg,
                steelCostRs = steelKg * steelRate,
                formulaNote = formula
            )
        }

        // Standard Indian thumb-rule steel densities per m³ of RCC (IS 456 / SP 34 aligned)
        val sheetRows = listOf(
            makeRow(
                "F1", "Isolated Footing", rccCols,
                "${footingSideMm}×${footingSideMm}×${footingDepthMm}",
                footingConcM3, 75f,
                "=N×L×B×D×0.72 | Steel=Vol×75 kg/m³"
            ),
            makeRow(
                "PB", "Plinth Beam", colsX + colsY,
                "230×$plinthDepthMm × ${fmt1(totalGridBeamLenM)}m",
                plinthConcM3, 95f,
                "=ΣL×0.23×D | Steel=Vol×95 kg/m³"
            ),
            makeRow(
                "C1", "RCC Columns", rccCols,
                "${colB}×${colD} × ${fmt1(floorHeightM * floors + 1.2f)}m",
                colConcM3, 155f,
                "=N×b×D×(H×F+1.2) | Steel=Vol×155 kg/m³"
            ),
            makeRow(
                "FB", "Floor Beams", (colsX + colsY) * floors,
                "230×$beamDepthMm × ${fmt1(totalGridBeamLenM * floors)}m",
                beamConcM3, 115f,
                "=ΣL×F×0.23×d | Steel=Vol×115 kg/m³"
            ),
            makeRow(
                "S1", "RCC Floor Slabs", floors,
                "${fmt1(plotAreaM2)}m² × ${slabMm}mm",
                slabConcM3, 82f,
                "=Area×F×t | Steel=Vol×82 kg/m³"
            ),
            makeRow(
                "ST", "Staircase Flight", floors,
                "150mm waist × ${floors} flr",
                stairConcM3, 98f,
                "=F×(2.6×1.05×0.22) | Steel=Vol×98 kg/m³"
            ),
            makeRow(
                "LB", "Lintel & Sill", floors,
                "230×150 × ${fmt1(lintelLenM)}m",
                lintelConcM3, 88f,
                "=L_est×0.23×0.15 | Steel=Vol×88 kg/m³"
            ),
            makeRow(
                "CH", "Front Chajja", floors,
                "600×100 × ${fmt1(plotWM * floors)}m",
                chajjaConcM3, 72f,
                "=W×F×0.60×0.10 | Steel=Vol×72 kg/m³"
            )
        )

        val totalConc = sheetRows.sumOf { it.concreteM3.toDouble() }.toFloat()
        val totalSteel = sheetRows.sumOf { it.steelKg.toDouble() }.toFloat()
        val totalSteelCost = sheetRows.sumOf { it.steelCostRs.toDouble() }.toFloat()

        return StructuralSummary(
            concreteGrade = concreteGrade,
            steelGrade = steelGrade,
            assumedSbcKnM2 = sbcKnM2.roundToInt(),
            liveLoadKnM2 = liveLoad,
            floorHeightFt = floorHeightFt,
            exposureClass = exposure,
            maxSpanFt = maxSpanFormatted,
            estColumnLoadKn = puKn,
            developmentLength = ld,
            minCementKgM3 = minCement,
            maxWcRatio = maxWc,
            rows = rows,
            sheetRows = sheetRows,
            totalConcreteM3 = totalConc,
            totalConcreteCft = totalConc * 35.3147f,
            totalSteelKg = totalSteel,
            totalSteelMt = totalSteel / 1000f,
            totalSteelCostRs = totalSteelCost
        )
    }

    private fun fmt1(v: Float): String = String.format(Locale.US, "%.1f", v)

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
