package com.example.util

import android.graphics.Bitmap
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.ProjectReport
import com.example.model.StudioOfficeInfo
import com.example.model.formatDimension
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Generates a complete multi-sheet AutoCAD R12 ASCII DXF (`AC1009`) CAD file arranged side-by-side
 * in Model Space. Opens directly in AutoCAD, DWG FastView, BricsCAD, LibreCAD, and DWG converters.
 *
 * Includes:
 * 1) Ground Floor Architectural Plan (double-line custom walls, door swing arcs, triple-line windows, furniture)
 * 2) Centre Line & Column / Footing Layout Plan
 * 3) Floor Beam & Slab Framing Plan
 * 4) Building Sections A-A & B-B (Footings, Plinth Beam, Floor Beams, Slabs, Cut Walls)
 * 5) 2D Projected 3D Isometric Sketch
 */
object CompleteDrawingsExporter {

    private fun fmt(v: Float): String = String.format(Locale.US, "%.3f", v)

    fun generateCompleteDrawingSetPdf(
        project: HouseProject,
        report: ProjectReport,
        logo: Bitmap? = null
    ): ByteArray = CompleteDrawingsPdfExporter.generatePdfBytes(project, report, logo)

    fun generateCompleteDrawingSetDxf(project: HouseProject, report: ProjectReport): String {
        val sb = StringBuilder()
        val plotW = project.plotW
        val plotL = project.plotL
        val sheetW = max(plotW + 24f, 44f)
        val sheetH = max(plotL + 22f, 52f)
        val sheetGap = 14f

        fun dxfLine(layer: String, x1: Float, y1: Float, x2: Float, y2: Float) {
            sb.appendLine("0\nLINE\n8\n$layer\n10\n${fmt(x1)}\n20\n${fmt(y1)}\n30\n0.0\n11\n${fmt(x2)}\n21\n${fmt(y2)}\n31\n0.0")
        }

        fun dxfRect(layer: String, x: Float, y: Float, w: Float, h: Float) {
            dxfLine(layer, x, y, x + w, y)
            dxfLine(layer, x + w, y, x + w, y + h)
            dxfLine(layer, x + w, y + h, x, y + h)
            dxfLine(layer, x, y + h, x, y)
        }

        fun dxfCircle(layer: String, cx: Float, cy: Float, r: Float) {
            sb.appendLine("0\nCIRCLE\n8\n$layer\n10\n${fmt(cx)}\n20\n${fmt(cy)}\n30\n0.0\n40\n${fmt(r)}")
        }

        fun dxfArc(layer: String, cx: Float, cy: Float, r: Float, startDeg: Float, endDeg: Float) {
            sb.appendLine("0\nARC\n8\n$layer\n10\n${fmt(cx)}\n20\n${fmt(cy)}\n30\n0.0\n40\n${fmt(r)}\n50\n${fmt(startDeg)}\n51\n${fmt(endDeg)}")
        }

        fun dxfText(layer: String, x: Float, y: Float, h: Float, text: String) {
            val clean = text.replace("\n", " ").replace("\r", " ")
            sb.appendLine("0\nTEXT\n8\n$layer\n10\n${fmt(x)}\n20\n${fmt(y)}\n30\n0.0\n40\n${fmt(h)}\n1\n$clean\n72\n1\n11\n${fmt(x)}\n21\n${fmt(y)}\n31\n0.0")
        }

        fun drawSheetFrame(sx: Float, sheetNo: String, title: String) {
            dxfRect("TITLE_BLOCK", sx, 0f, sheetW, sheetH)
            dxfLine("TITLE_BLOCK", sx, 6.2f, sx + sheetW, 6.2f)
            dxfText("TITLE_BLOCK", sx + sheetW / 2f, sheetH - 2.4f, 1.3f, "$sheetNo - $title")
            dxfText("TITLE_BLOCK", sx + sheetW / 2f, 4.2f, 0.9f, "${StudioOfficeInfo.NAME.uppercase()} | ${StudioOfficeInfo.TAGLINE}")
            dxfText("TITLE_BLOCK", sx + sheetW / 2f, 2.5f, 0.65f, project.officeAddress)
            dxfText("TITLE_BLOCK", sx + sheetW / 2f, 1.0f, 0.72f, "MOB: ${project.officeMobile} | PLOT: ${formatDimension(plotW, project.unit)} x ${formatDimension(plotL, project.unit)} | G+${project.floors - 1}")
        }

        // HEADER
        sb.appendLine("0\nSECTION\n2\nHEADER")
        sb.appendLine("9\n\$ACADVER\n1\nAC1009")
        sb.appendLine("9\n\$INSUNITS\n70\n2") // Feet
        sb.appendLine("9\n\$EXTMIN\n10\n-5.0\n20\n-5.0\n30\n0.0")
        sb.appendLine("9\n\$EXTMAX\n10\n${fmt((sheetW + sheetGap) * 5f)}\n20\n${fmt(sheetH + 5f)}\n30\n0.0")
        sb.appendLine("0\nENDSEC")

        // TABLES (Named CAD layers)
        val layers = listOf(
            "PLOT_BOUNDARY" to 3,
            "WALLS" to 7,
            "ROOMS" to 5,
            "FURNITURE" to 8,
            "DOORS" to 30,
            "WINDOWS" to 4,
            "STAIRS" to 6,
            "PASSAGES" to 130,
            "GRID_LINES" to 1,
            "COLUMNS" to 1,
            "FOOTINGS" to 5,
            "BEAMS" to 4,
            "SLABS" to 3,
            "SECTIONS" to 2,
            "DIMENSIONS" to 2,
            "TEXT" to 7,
            "TITLE_BLOCK" to 7
        )
        sb.appendLine("0\nSECTION\n2\nTABLES\n0\nTABLE\n2\nLAYER\n70\n${layers.size}")
        layers.forEach { (name, aci) ->
            sb.appendLine("0\nLAYER\n2\n$name\n70\n0\n62\n$aci\n6\nCONTINUOUS")
        }
        sb.appendLine("0\nENDTAB\n0\nENDSEC")

        sb.appendLine("0\nSECTION\n2\nENTITIES")

        // --- SHEET 1: Ground Floor Architectural Plan ---
        val s1x = 0f
        drawSheetFrame(s1x, "A-01", "GROUND FLOOR ARCHITECTURAL PLAN")
        val ox1 = s1x + (sheetW - plotW) / 2f
        val oy1 = 10f
        fun dy1(screenY: Float): Float = oy1 + (plotL - screenY)
        dxfRect("PLOT_BOUNDARY", ox1, oy1, plotW, plotL)
        dxfText("DIMENSIONS", ox1 + plotW / 2f, oy1 - 1.6f, 0.7f, "ROAD SIDE (${project.facing.uppercase()} FACING) - ${formatDimension(plotW, project.unit)}")

        for (b in project.blocksForFloor(0)) {
            val rx = ox1 + b.x
            val ry = dy1(b.y + b.h)
            val layer = when (b.type) {
                "stair" -> "STAIRS"
                "passage" -> "PASSAGES"
                "column" -> "COLUMNS"
                else -> "WALLS"
            }
            dxfRect(layer, rx, ry, b.w, b.h)
            val wt = b.wallThickness
            if (wt > 0.08f && b.w > wt * 2.5f && b.h > wt * 2.5f && b.type != "passage" && b.type != "column") {
                dxfRect("WALLS", rx + wt, ry + wt, b.w - wt * 2f, b.h - wt * 2f)
            }
            if (b.type == "stair") {
                val steps = max(5, (max(b.w, b.h) / 0.9f).toInt())
                for (i in 1 until steps) {
                    if (b.h >= b.w) {
                        val yy = ry + (b.h / steps) * i
                        dxfLine("STAIRS", rx, yy, rx + b.w, yy)
                    } else {
                        val xx = rx + (b.w / steps) * i
                        dxfLine("STAIRS", xx, ry, xx, ry + b.h)
                    }
                }
            }
            // Doors with 90-degree swing arcs
            if (project.showDoorsWindows && b.door != BlockSide.NONE && b.type != "column" && b.type != "passage") {
                val dw = b.doorWidthFt.coerceIn(1.8f, min(b.w, b.h) * 0.7f)
                when (b.door) {
                    BlockSide.BOTTOM -> {
                        val dx = rx + (b.w - dw) / 2f
                        dxfLine("DOORS", dx, ry, dx, ry + dw)
                        dxfArc("DOORS", dx, ry, dw, 0f, 90f)
                    }
                    BlockSide.TOP -> {
                        val dx = rx + (b.w - dw) / 2f
                        dxfLine("DOORS", dx, ry + b.h, dx, ry + b.h - dw)
                        dxfArc("DOORS", dx, ry + b.h, dw, 270f, 360f)
                    }
                    BlockSide.LEFT -> {
                        val dy = ry + (b.h - dw) / 2f
                        dxfLine("DOORS", rx, dy, rx + dw, dy)
                        dxfArc("DOORS", rx, dy, dw, 0f, 90f)
                    }
                    BlockSide.RIGHT -> {
                        val dy = ry + (b.h - dw) / 2f
                        dxfLine("DOORS", rx + b.w, dy, rx + b.w - dw, dy)
                        dxfArc("DOORS", rx + b.w, dy, dw, 90f, 180f)
                    }
                    BlockSide.NONE -> Unit
                }
            }
            // Triple-line windows
            if (project.showDoorsWindows && b.window != BlockSide.NONE) {
                val ww = b.windowWidthFt.coerceIn(1.5f, max(b.w, b.h) * 0.7f)
                when (b.window) {
                    BlockSide.BOTTOM -> {
                        val x0 = rx + (b.w - ww) / 2f
                        dxfLine("WINDOWS", x0, ry, x0 + ww, ry)
                        dxfLine("WINDOWS", x0, ry + 0.15f, x0 + ww, ry + 0.15f)
                        dxfLine("WINDOWS", x0, ry + 0.30f, x0 + ww, ry + 0.30f)
                    }
                    BlockSide.TOP -> {
                        val x0 = rx + (b.w - ww) / 2f
                        dxfLine("WINDOWS", x0, ry + b.h, x0 + ww, ry + b.h)
                        dxfLine("WINDOWS", x0, ry + b.h - 0.15f, x0 + ww, ry + b.h - 0.15f)
                        dxfLine("WINDOWS", x0, ry + b.h - 0.30f, x0 + ww, ry + b.h - 0.30f)
                    }
                    BlockSide.LEFT -> {
                        val y0 = ry + (b.h - ww) / 2f
                        dxfLine("WINDOWS", rx, y0, rx, y0 + ww)
                        dxfLine("WINDOWS", rx + 0.15f, y0, rx + 0.15f, y0 + ww)
                    }
                    BlockSide.RIGHT -> {
                        val y0 = ry + (b.h - ww) / 2f
                        dxfLine("WINDOWS", rx + b.w, y0, rx + b.w, y0 + ww)
                        dxfLine("WINDOWS", rx + b.w - 0.15f, y0, rx + b.w - 0.15f, y0 + ww)
                    }
                    BlockSide.NONE -> Unit
                }
            }
            // Simplified CAD furniture outlines
            if (project.showFurniture && b.w > 4f && b.h > 4f) {
                when (b.type) {
                    "bedroom", "master" -> dxfRect("FURNITURE", rx + (b.w - 5f) / 2f, ry + b.h - 6.5f, min(5f, b.w - 2f), min(5.5f, b.h - 2f))
                    "dining" -> dxfRect("FURNITURE", rx + b.w * 0.2f, ry + b.h * 0.3f, b.w * 0.6f, b.h * 0.4f)
                    "kitchen" -> {
                        dxfRect("FURNITURE", rx + wt, ry + b.h - wt - 2f, b.w - wt * 2f, 2f)
                        dxfRect("FURNITURE", rx + wt, ry + b.h * 0.25f, 2f, b.h * 0.55f)
                    }
                }
            }
            if (b.type != "column" && b.w >= 2f && b.h >= 2f) {
                dxfText("TEXT", rx + b.w / 2f, ry + b.h / 2f + 0.4f, min(0.65f, min(b.w, b.h) * 0.12f), b.label.uppercase())
                dxfText("DIMENSIONS", rx + b.w / 2f, ry + b.h / 2f - 0.6f, min(0.50f, min(b.w, b.h) * 0.09f), "${formatDimension(b.w, project.unit)}x${formatDimension(b.h, project.unit)}")
            }
        }

        // --- SHEET 2: Centre Line & Column/Footing Layout ---
        val s2x = sheetW + sheetGap
        drawSheetFrame(s2x, "S-01", "CENTRE LINE & COLUMN / FOOTING LAYOUT")
        val ox2 = s2x + (sheetW - plotW) / 2f
        val oy2 = 10f
        val colsX = max(2, ceil(plotW / 12f + 1f).toInt())
        val colsY = max(2, ceil(plotL / 12f + 1f).toInt())
        val bayX = plotW / (colsX - 1)
        val bayY = plotL / (colsY - 1)
        for (i in 0 until colsX) {
            val gx = ox2 + i * bayX
            dxfLine("GRID_LINES", gx, oy2 - 3f, gx, oy2 + plotL + 3f)
            dxfCircle("GRID_LINES", gx, oy2 + plotL + 4.2f, 1.0f)
            dxfText("TEXT", gx, oy2 + plotL + 3.9f, 0.7f, "${'A' + i}")
        }
        for (j in 0 until colsY) {
            val gy = oy2 + j * bayY
            dxfLine("GRID_LINES", ox2 - 3f, gy, ox2 + plotW + 3f, gy)
            dxfCircle("GRID_LINES", ox2 - 4.2f, gy, 1.0f)
            dxfText("TEXT", ox2 - 4.2f, gy - 0.3f, 0.7f, "${j + 1}")
        }
        var cNo = 1
        for (j in 0 until colsY) {
            for (i in 0 until colsX) {
                val gx = ox2 + i * bayX
                val gy = oy2 + j * bayY
                dxfRect("FOOTINGS", gx - 2.0f, gy - 2.0f, 4.0f, 4.0f)
                dxfRect("COLUMNS", gx - 0.45f, gy - 0.45f, 0.9f, 0.9f)
                dxfText("TEXT", gx + 1.0f, gy + 0.6f, 0.48f, "C$cNo")
                cNo++
            }
        }

        // --- SHEET 3: Floor Beam & Slab Framing Plan + Beam Sections ---
        val s3x = (sheetW + sheetGap) * 2f
        drawSheetFrame(s3x, "S-03", "FLOOR BEAM & SLAB FRAMING PLAN + SECTIONS")
        val ox3 = s3x + 6f
        val oy3 = 10f
        for (i in 0 until colsX) {
            val gx = ox3 + i * bayX
            dxfRect("BEAMS", gx - 0.38f, oy3, 0.76f, plotL)
        }
        for (j in 0 until colsY) {
            val gy = oy3 + j * bayY
            dxfRect("BEAMS", ox3, gy - 0.38f, plotW, 0.76f)
        }
        var sNo = 1
        for (j in 0 until colsY - 1) {
            for (i in 0 until colsX - 1) {
                val px = ox3 + (i + 0.5f) * bayX
                val py = oy3 + (j + 0.5f) * bayY
                dxfText("SLABS", px, py, 0.75f, "S$sNo")
                sNo++
            }
        }
        // CAD Beam Longitudinal & Cross-Section to the right of framing plan
        val fb1 = report.structural.beams.firstOrNull { it.id == "FB1" }
        if (fb1 != null) {
            val secX = max(ox3 + plotW + 3f, s3x + sheetW * 0.56f)
            val secW = max(12f, (s3x + sheetW - secX - 3f))
            val secY = oy3 + plotL * 0.55f
            val bmH = 2.6f
            // Longitudinal Beam
            dxfText("TEXT", secX + secW / 2f, secY + bmH + 2.2f, 0.65f, "FB1 LONGITUDINAL SECTION (${fb1.widthMm}x${fb1.depthMm}mm)")
            dxfRect("BEAMS", secX, secY, 1.4f, bmH + 2f)
            dxfRect("BEAMS", secX + secW - 1.4f, secY, 1.4f, bmH + 2f)
            dxfRect("BEAMS", secX + 1.4f, secY + 0.8f, secW - 2.8f, bmH)
            dxfLine("COLUMNS", secX + 0.4f, secY + 1.1f, secX + secW - 0.4f, secY + 1.1f) // bottom steel
            dxfLine("COLUMNS", secX + 0.4f, secY + bmH + 0.5f, secX + secW - 0.4f, secY + bmH + 0.5f) // top steel
            // Stirrups
            val stCount = max(6, (secW / 1.2f).toInt())
            for (k in 1 until stCount) {
                val sx = secX + 1.4f + ((secW - 2.8f) / stCount) * k
                dxfLine("SECTIONS", sx, secY + 1.0f, sx, secY + bmH + 0.6f)
            }
            // Cross-section box below
            val csW = 2.6f
            val csH = 3.6f
            val csX = secX + secW * 0.25f
            val csY = oy3 + 12f
            dxfRect("BEAMS", csX, csY, csW, csH)
            dxfRect("SECTIONS", csX + 0.35f, csY + 0.35f, csW - 0.7f, csH - 0.7f)
            for (b in 0 until fb1.topBarCount) {
                val fx = if (fb1.topBarCount == 1) 0.5f else b.toFloat() / (fb1.topBarCount - 1)
                dxfCircle("COLUMNS", csX + 0.55f + fx * (csW - 1.1f), csY + csH - 0.55f, 0.14f)
            }
            for (b in 0 until fb1.botBarCount) {
                val fx = if (fb1.botBarCount == 1) 0.5f else b.toFloat() / (fb1.botBarCount - 1)
                dxfCircle("COLUMNS", csX + 0.55f + fx * (csW - 1.1f), csY + 0.55f, 0.16f)
            }
            dxfText("TEXT", csX + csW / 2f, csY - 0.9f, 0.55f, "SEC A-A: ${fb1.widthMm}x${fb1.depthMm}")
            dxfText("TEXT", secX + secW / 2f, oy3 + 8.6f, 0.52f, "${fb1.topSteelLabel} | ${fb1.botSteelLabel} | ${fb1.stirrupLabel}")
            dxfText("TEXT", secX + secW / 2f, oy3 + 7.4f, 0.50f, "GRADE: ${report.structural.concreteGrade}/${report.structural.steelGrade} | Mu=${String.format(Locale.US, "%.1f/%.1f", fb1.muKnM, fb1.muLimKnM)} kNm")
        }

        // --- SHEET 4: Sections A-A & B-B ---
        val s4x = (sheetW + sheetGap) * 3f
        drawSheetFrame(s4x, "A-04", "BUILDING SECTION A-A & STRUCTURAL NOTES")
        val ox4 = s4x + (sheetW - plotL) / 2f
        val glY = 16f
        val fH = 10f
        dxfLine("SECTIONS", ox4 - 4f, glY, ox4 + plotL + 4f, glY)
        dxfText("TEXT", ox4 - 3f, glY + 0.5f, 0.55f, "GL")
        for (f in 0..project.floors) {
            val sy = glY + 2.5f + f * fH
            dxfRect("SECTIONS", ox4 - 0.5f, sy, plotL + 1f, 0.5f)
        }
        for (j in 0 until colsY) {
            val cx = ox4 + j * bayY
            dxfRect("FOOTINGS", cx - 2.0f, glY - 5.0f, 4.0f, 1.2f)
            dxfRect("COLUMNS", cx - 0.4f, glY - 3.8f, 0.8f, 3.8f + 2.5f + project.floors * fH)
        }
        dxfText("TEXT", s4x + sheetW / 2f, 10f, 0.6f, "CONC: ${report.structural.concreteGrade} | STEEL: ${report.structural.steelGrade} | SBC: ${report.structural.assumedSbcKnM2} kN/m2")

        // --- SHEET 5: 2D Projected 3D Isometric Sketch ---
        val s5x = (sheetW + sheetGap) * 4f
        drawSheetFrame(s5x, "A-05", "3D ISOMETRIC SKETCH (2D CAD PROJECTION)")
        val isoCx = s5x + sheetW / 2f
        val isoCy = 18f
        val ang = Math.toRadians(30.0)
        val cA = cos(ang).toFloat()
        val sA = sin(ang).toFloat()
        val sc = min(sheetW / ((plotW + plotL) * 1.4f), sheetH / (plotL + project.floors * 10f + 16f))
        fun isoPt(x: Float, y: Float, z: Float): Pair<Float, Float> {
            val rx = x - plotW / 2f
            val rz = z - plotL / 2f
            return (isoCx + (rx - rz) * cA * sc) to (isoCy + ((rx + rz) * sA + y) * sc)
        }
        fun dxfIsoBox(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float) {
            val a = isoPt(x0, y0, z0); val b = isoPt(x1, y0, z0); val c2 = isoPt(x1, y0, z1); val d = isoPt(x0, y0, z1)
            val e = isoPt(x0, y1, z0); val f = isoPt(x1, y1, z0); val g = isoPt(x1, y1, z1); val h = isoPt(x0, y1, z1)
            listOf(a to b, b to c2, c2 to d, d to a, e to f, f to g, g to h, h to e, a to e, b to f, c2 to g, d to h).forEach { (p1, p2) ->
                dxfLine("WALLS", p1.first, p1.second, p2.first, p2.second)
            }
        }
        dxfIsoBox(0f, 0f, 0f, plotW, project.floors * 10f, plotL)
        project.blocksForFloor(0).filter { it.type != "gate" }.forEach { b ->
            dxfIsoBox(b.x, 0.5f, b.y, b.x + b.w, 9.5f, b.y + b.h)
        }

        sb.appendLine("0\nENDSEC\n0\nEOF")
        return sb.toString()
    }
}
