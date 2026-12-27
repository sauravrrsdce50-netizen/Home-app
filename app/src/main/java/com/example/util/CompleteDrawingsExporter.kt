package com.example.util

import android.graphics.Bitmap
import com.example.model.BlockSide
import com.example.model.ColumnLayoutEngine
import com.example.model.ElevationViewMode
import com.example.model.HouseProject
import com.example.model.ProjectReport
import com.example.model.RoomBlock
import com.example.model.StudioOfficeInfo
import com.example.model.WallTopologyEngine
import com.example.model.formatDimension
import com.example.ui.components.SectionElevationRenderer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Generates a complete **7-sheet A3 Landscape (`420 × 297` proportional frame)** layered
 * AutoCAD R12 ASCII DXF (`AC1009`) drawing set arranged cleanly side-by-side in Model Space.
 * Opens natively in AutoCAD, DWG FastView, BricsCAD, and LibreCAD to print or save as `.dwg`.
 *
 * Layers (22 named, color-coded):
 *  A-BORDER-A3, A-TITLE-A3, A-PLOT-BOUNDARY, A-WALL-EXT, A-WALL-INT, A-DOOR, A-WINDOW,
 *  A-FURN, A-STAIR, A-PASSAGE, A-TEXT, A-DIMS,
 *  S-COL-GRID, S-COLUMN, S-COL-MARK, S-FOOTING, S-BEAM, S-SLAB, S-REBAR,
 *  E-ELEV, E-SEC-CUT, E-SEC-HATCH.
 *
 * Sheets:
 *  A-01 Ground Floor Architectural Plan
 *  A-02 First / Terrace Floor Architectural Plan
 *  A-03 COLUMN MARKING (Arch Plan + RCC Columns + Grid Bubbles + Coordinate Schedule)
 *  S-01 Centre Line & Isolated Footing Layout
 *  S-02 Floor Beam & Slab Framing Plan + Longitudinal/Cross Sections + Beam Schedule
 *  E-01 All-Side Elevations (Front / Rear / Left / Right)
 *  E-02 Working Sections — All 4 Sides (Section A-A, B-B, C-C, D-D)
 */
object CompleteDrawingsExporter {

    private const val A3_RATIO = 420f / 297f // Standard ISO A3 Landscape aspect ratio
    private const val SHEET_COUNT = 7

    private fun fmt(v: Float): String = String.format(Locale.US, "%.3f", v)

    fun generateCompleteDrawingSetPdf(
        project: HouseProject,
        report: ProjectReport,
        logo: Bitmap? = null
    ): ByteArray = CompleteDrawingsPdfExporter.generatePdfBytes(project, report, logo)

    fun generateCompleteDrawingSetDxf(project: HouseProject, report: ProjectReport): String {
        val sb = StringBuilder()
        val plotW = project.plotW.coerceAtLeast(6f)
        val plotL = project.plotL.coerceAtLeast(6f)
        val colPlan = ColumnLayoutEngine.resolve(project)

        // Exact A3 Landscape sheet dimensions sized in feet to comfortably fit the plot + title block
        val sheetH = max(plotL + 26f, max(62f, (plotW + 46f) / A3_RATIO))
        val sheetW = sheetH * A3_RATIO
        val sheetGap = max(14f, sheetW * 0.14f)
        val titleH = sheetH * 0.115f
        val pad = max(2.2f, sheetH * 0.032f)

        fun dxfLine(layer: String, x1: Float, y1: Float, x2: Float, y2: Float, ltype: String? = null) {
            sb.appendLine("0\nLINE\n8\n$layer")
            if (ltype != null) sb.appendLine("6\n$ltype")
            sb.appendLine("10\n${fmt(x1)}\n20\n${fmt(y1)}\n30\n0.0\n11\n${fmt(x2)}\n21\n${fmt(y2)}\n31\n0.0")
        }

        fun dxfRect(layer: String, x: Float, y: Float, w: Float, h: Float, ltype: String? = null) {
            dxfLine(layer, x, y, x + w, y, ltype)
            dxfLine(layer, x + w, y, x + w, y + h, ltype)
            dxfLine(layer, x + w, y + h, x, y + h, ltype)
            dxfLine(layer, x, y + h, x, y, ltype)
        }

        fun dxfCircle(layer: String, cx: Float, cy: Float, r: Float) {
            sb.appendLine("0\nCIRCLE\n8\n$layer\n10\n${fmt(cx)}\n20\n${fmt(cy)}\n30\n0.0\n40\n${fmt(r)}")
        }

        fun dxfArc(layer: String, cx: Float, cy: Float, r: Float, startDeg: Float, endDeg: Float) {
            sb.appendLine("0\nARC\n8\n$layer\n10\n${fmt(cx)}\n20\n${fmt(cy)}\n30\n0.0\n40\n${fmt(r)}\n50\n${fmt(startDeg)}\n51\n${fmt(endDeg)}")
        }

        fun toAscii(raw: String): String = buildString {
            for (ch in raw) {
                when (ch) {
                    '\n', '\r', '\t' -> append(' ')
                    '×' -> append('x')
                    '→' -> append("->")
                    '←' -> append("<-")
                    '•' -> append('|')
                    '°' -> append("deg")
                    '₹' -> append("Rs.")
                    '≤' -> append("<=")
                    '≥' -> append(">=")
                    'τ' -> append("tau")
                    'Ø', 'ø' -> append("dia")
                    '—', '–' -> append('-')
                    '²' -> append('2')
                    else -> if (ch.code in 32..126) append(ch)
                }
            }
        }

        fun dxfText(layer: String, x: Float, y: Float, h: Float, text: String, center: Boolean = true) {
            val clean = toAscii(text)
            sb.appendLine("0\nTEXT\n8\n$layer\n10\n${fmt(x)}\n20\n${fmt(y)}\n30\n0.0\n40\n${fmt(max(0.28f, h))}\n1\n$clean")
            if (center) {
                sb.appendLine("72\n1\n11\n${fmt(x)}\n21\n${fmt(y)}\n31\n0.0")
            }
        }

        fun drawHatchRect(layer: String, x: Float, y: Float, w: Float, h: Float, step: Float) {
            dxfRect(layer, x, y, w, h)
            var d = step
            while (d < w + h) {
                val x1 = x + max(0f, d - h)
                val y1 = y + min(h, d)
                val x2 = x + min(w, d)
                val y2 = y + max(0f, d - w)
                dxfLine("E-SEC-HATCH", x1, y1, x2, y2)
                d += step
            }
        }

        fun drawNorthArrow(cx: Float, cy: Float, r: Float) {
            dxfCircle("A-TITLE-A3", cx, cy, r)
            dxfLine("A-TITLE-A3", cx, cy - r * 0.65f, cx, cy + r * 0.72f)
            dxfLine("A-TITLE-A3", cx, cy + r * 0.72f, cx - r * 0.35f, cy + r * 0.1f)
            dxfLine("A-TITLE-A3", cx, cy + r * 0.72f, cx + r * 0.35f, cy + r * 0.1f)
            dxfText("A-TITLE-A3", cx, cy + r * 1.15f, r * 0.65f, "N")
        }

        fun drawScaleBar(x: Float, y: Float, planScale: Float) {
            val barFt = 10f
            val segW = (barFt / 2f) * planScale
            val bh = max(0.45f, 0.5f * planScale)
            dxfRect("A-DIMS", x, y, segW, bh)
            dxfRect("A-DIMS", x + segW, y, segW, bh)
            dxfLine("A-DIMS", x, y + bh * 0.5f, x + segW, y + bh * 0.5f)
            dxfText("A-DIMS", x, y + bh + 0.55f, 0.42f, "0")
            dxfText("A-DIMS", x + segW, y + bh + 0.55f, 0.42f, "5'")
            dxfText("A-DIMS", x + segW * 2f, y + bh + 0.55f, 0.42f, "10'")
        }

        fun drawA3SheetFrame(sx: Float, sheetNo: String, title: String, scaleLabel: String): FloatArray {
            // Double ISO A3 Landscape border (left filing margin slightly wider for binding)
            dxfRect("A-BORDER-A3", sx, 0f, sheetW, sheetH)
            dxfRect("A-BORDER-A3", sx + 1.4f, 0.8f, sheetW - 2.2f, sheetH - 1.6f)
            // Bottom title block bar
            val tbY = 0.8f
            val tbW = sheetW - 1.6f
            dxfLine("A-TITLE-A3", sx + 0.8f, tbY + titleH, sx + sheetW - 0.8f, tbY + titleH)
            val c1 = sx + tbW * 0.42f
            val c2 = sx + tbW * 0.73f
            val c3 = sx + tbW * 0.88f
            dxfLine("A-TITLE-A3", c1, tbY, c1, tbY + titleH)
            dxfLine("A-TITLE-A3", c2, tbY, c2, tbY + titleH)
            dxfLine("A-TITLE-A3", c3, tbY, c3, tbY + titleH)

            val th = titleH * 0.17f
            // Left: Aura design Studio + Patna address + Mobile
            dxfText("A-TITLE-A3", sx + 2.2f, tbY + titleH * 0.68f, th * 1.12f, "${StudioOfficeInfo.NAME.uppercase()} - ${StudioOfficeInfo.TAGLINE}", center = false)
            dxfText("A-TITLE-A3", sx + 2.2f, tbY + titleH * 0.40f, th * 0.76f, project.officeAddress, center = false)
            dxfText("A-TITLE-A3", sx + 2.2f, tbY + titleH * 0.14f, th * 0.88f, "MOB: ${project.officeMobile} | PATNA - 800001", center = false)

            // Mid: Drawing title & plot metadata
            dxfText("A-TITLE-A3", c1 + 1.5f, tbY + titleH * 0.66f, th * 0.96f, title, center = false)
            dxfText("A-TITLE-A3", c1 + 1.5f, tbY + titleH * 0.36f, th * 0.78f, "PLOT: ${formatDimension(plotW, project.unit)} x ${formatDimension(plotL, project.unit)} | ${project.facing.uppercase()} FACING | G+${project.floors - 1}", center = false)
            dxfText("A-TITLE-A3", c1 + 1.5f, tbY + titleH * 0.12f, th * 0.74f, "OUTER WALL: ${project.outerWallInches}\" | INNER WALL: ${project.innerWallInches}\" | ${report.structural.concreteGrade}/${report.structural.steelGrade}", center = false)

            // Meta: Paper size, Scale, Units
            dxfText("A-TITLE-A3", c2 + 1.2f, tbY + titleH * 0.66f, th * 0.80f, "PAPER: A3 LANDSCAPE (420x297)", center = false)
            dxfText("A-TITLE-A3", c2 + 1.2f, tbY + titleH * 0.36f, th * 0.80f, "SCALE: $scaleLabel", center = false)
            dxfText("A-TITLE-A3", c2 + 1.2f, tbY + titleH * 0.12f, th * 0.78f, "UNIT: ${project.unit.uppercase()} | 22 LAYERS", center = false)

            // Sheet No
            val snCx = (c3 + sx + sheetW - 0.8f) / 2f
            dxfText("A-TITLE-A3", snCx, tbY + titleH * 0.70f, th * 0.74f, "SHEET NO.")
            dxfText("A-TITLE-A3", snCx, tbY + titleH * 0.25f, th * 1.95f, sheetNo)

            // Return usable content rect [left, bottom, right, top]
            return floatArrayOf(sx + pad, tbY + titleH + pad, sx + sheetW - pad, sheetH - pad)
        }

        // --- HEADER (Strict AutoCAD R12 AC1009 compliant — NO invalid R2000+ vars like $INSUNITS) ---
        val totalW = (sheetW + sheetGap) * SHEET_COUNT
        sb.appendLine("0\nSECTION\n2\nHEADER")
        sb.appendLine("9\n\$ACADVER\n1\nAC1009")
        sb.appendLine("9\n\$LUNITS\n70\n4")
        sb.appendLine("9\n\$LUPREC\n70\n2")
        sb.appendLine("9\n\$FILLMODE\n70\n1")
        sb.appendLine("9\n\$LIMMIN\n10\n0.0\n20\n0.0")
        sb.appendLine("9\n\$LIMMAX\n10\n${fmt(totalW)}\n20\n${fmt(sheetH)}")
        sb.appendLine("9\n\$EXTMIN\n10\n-4.0\n20\n-4.0\n30\n0.0")
        sb.appendLine("9\n\$EXTMAX\n10\n${fmt(totalW + 4f)}\n20\n${fmt(sheetH + 4f)}\n30\n0.0")
        sb.appendLine("0\nENDSEC")

        // --- TABLES (VPORT + LTYPE + 22 named color-coded LAYERs) ---
        sb.appendLine("0\nSECTION\n2\nTABLES")
        val viewH = max(sheetH * 1.15f, (totalW / A3_RATIO) * 0.42f)
        sb.appendLine("0\nTABLE\n2\nVPORT\n70\n1")
        sb.appendLine("0\nVPORT\n2\n*ACTIVE\n70\n0")
        sb.appendLine("10\n0.0\n20\n0.0\n11\n1.0\n21\n1.0")
        sb.appendLine("12\n${fmt(totalW * 0.5f)}\n22\n${fmt(sheetH * 0.5f)}")
        sb.appendLine("40\n${fmt(viewH)}\n41\n${fmt(totalW / max(1f, sheetH))}")
        sb.appendLine("0\nENDTAB")
        sb.appendLine("0\nTABLE\n2\nLTYPE\n70\n3")
        sb.appendLine("0\nLTYPE\n2\nCONTINUOUS\n70\n0\n3\nSolid line\n72\n65\n73\n0\n40\n0.0")
        sb.appendLine("0\nLTYPE\n2\nCENTER\n70\n0\n3\nCenter ____ _ ____\n72\n65\n73\n4\n40\n2.4\n49\n1.4\n49\n-0.35\n49\n0.3\n49\n-0.35")
        sb.appendLine("0\nLTYPE\n2\nDASHED\n70\n0\n3\nDashed __ __ __\n72\n65\n73\n2\n40\n1.0\n49\n0.6\n49\n-0.4")
        sb.appendLine("0\nENDTAB")

        val layers = listOf(
            Triple("A-BORDER-A3", 7, "CONTINUOUS"),
            Triple("A-TITLE-A3", 7, "CONTINUOUS"),
            Triple("A-PLOT-BOUNDARY", 3, "CENTER"),
            Triple("A-WALL-EXT", 7, "CONTINUOUS"),
            Triple("A-WALL-INT", 9, "CONTINUOUS"),
            Triple("A-DOOR", 30, "CONTINUOUS"),
            Triple("A-WINDOW", 4, "CONTINUOUS"),
            Triple("A-FURN", 8, "CONTINUOUS"),
            Triple("A-STAIR", 6, "CONTINUOUS"),
            Triple("A-PASSAGE", 130, "CONTINUOUS"),
            Triple("A-TEXT", 7, "CONTINUOUS"),
            Triple("A-DIMS", 2, "CONTINUOUS"),
            Triple("S-COL-GRID", 1, "CENTER"),
            Triple("S-COLUMN", 1, "CONTINUOUS"),
            Triple("S-COL-MARK", 2, "CONTINUOUS"),
            Triple("S-FOOTING", 5, "CONTINUOUS"),
            Triple("S-BEAM", 4, "CONTINUOUS"),
            Triple("S-SLAB", 3, "DASHED"),
            Triple("S-REBAR", 1, "CONTINUOUS"),
            Triple("E-ELEV", 7, "CONTINUOUS"),
            Triple("E-SEC-CUT", 7, "CONTINUOUS"),
            Triple("E-SEC-HATCH", 1, "CONTINUOUS")
        )
        sb.appendLine("0\nTABLE\n2\nLAYER\n70\n${layers.size}")
        layers.forEach { (name, aci, lt) ->
            sb.appendLine("0\nLAYER\n2\n$name\n70\n0\n62\n$aci\n6\n$lt")
        }
        sb.appendLine("0\nENDTAB\n0\nENDSEC")

        // --- ENTITIES ---
        sb.appendLine("0\nSECTION\n2\nENTITIES")

        /** Draws a complete architectural floor plan inside content rect, honoring uniform inner walls & custom doors. */
        fun drawFloorPlanDxf(
            floorIdx: Int,
            ox: Float,
            oy: Float,
            planScale: Float,
            showFurn: Boolean,
            showLabels: Boolean,
            wallLayerOverride: String? = null
        ) {
            fun sx(fx: Float) = ox + fx * planScale
            fun sy(fy: Float) = oy + (plotL - fy) * planScale

            dxfRect("A-PLOT-BOUNDARY", sx(0f), sy(plotL), plotW * planScale, plotL * planScale, "CENTER")
            dxfText("A-DIMS", sx(plotW / 2f), sy(-1.4f), 0.72f * planScale, "WIDTH: ${formatDimension(plotW, project.unit)}")
            dxfText("A-DIMS", sx(plotW / 2f), sy(plotL + 1.8f), 0.72f * planScale, "ROAD SIDE (${project.facing.uppercase()} FACING)")

            // Draw deduplicated single-thickness walls (shared common walls drawn ONCE, broken cleanly at doors/windows!)
            val topology = WallTopologyEngine.build(project, floorIdx)
            for (wall in topology.walls) {
                val wLayer = wallLayerOverride ?: if (wall.isOuter) "A-WALL-EXT" else "A-WALL-INT"
                val solids = WallTopologyEngine.subtractOpenings(wall, topology.openings)
                for ((s0, s1) in solids) {
                    if (wall.horizontal) {
                        val yTopD = sy(wall.bandStartFt)
                        val yBotD = sy(wall.bandEndFt)
                        dxfRect(wLayer, sx(s0), yBotD, (s1 - s0) * planScale, (yTopD - yBotD))
                    } else {
                        val xLeftD = sx(wall.bandStartFt)
                        val xRightD = sx(wall.bandEndFt)
                        val yBotD = sy(s1)
                        val yTopD = sy(s0)
                        dxfRect(wLayer, xLeftD, yBotD, (xRightD - xLeftD), (yTopD - yBotD))
                    }
                }
            }

            for (b in project.blocksForFloor(floorIdx)) {
                if (b.type == "column") continue
                val rx = sx(b.x)
                val ry = sy(b.y + b.h)
                val rw = b.w * planScale
                val rh = b.h * planScale
                val touchesOuter = b.x <= 0.6f || b.y <= 0.6f || b.x + b.w >= plotW - 0.6f || b.y + b.h >= plotL - 0.6f
                val rawWtFt = when {
                    b.type == "passage" || b.type == "parking" || b.type == "gate" || b.type == "ots" -> 0f
                    project.uniformInnerWalls && !touchesOuter -> project.innerWallInches / 12f
                    b.wallThickness > 0.05f -> b.wallThickness
                    else -> (if (touchesOuter) project.outerWallInches else project.innerWallInches) / 12f
                }
                val wt = rawWtFt * planScale
                if (b.type == "passage" || b.type == "parking" || b.type == "gate" || b.type == "ots" || b.type == "stair") {
                    val specialLayer = when (b.type) {
                        "stair" -> "A-STAIR"
                        "passage" -> "A-PASSAGE"
                        else -> "A-WALL-INT"
                    }
                    dxfRect(specialLayer, rx, ry, rw, rh)
                }

                if (b.type == "stair") {
                    val isTwoWay = b.stairType.equals("two_way", ignoreCase = true)
                    if (!isTwoWay) {
                        val steps = max(5, (max(b.w, b.h) / 0.9f).toInt())
                        for (i in 1 until steps) {
                            if (b.h >= b.w) {
                                val yy = ry + (rh / steps) * i
                                dxfLine("A-STAIR", rx, yy, rx + rw, yy)
                            } else {
                                val xx = rx + (rw / steps) * i
                                dxfLine("A-STAIR", xx, ry, xx, ry + rh)
                            }
                        }
                    } else if (b.h >= b.w) {
                        val landH = rh * 0.25f
                        val runH = rh - landH
                        val landBot = ry + runH
                        dxfLine("A-STAIR", rx, landBot, rx + rw, landBot)
                        dxfLine("A-STAIR", rx + rw / 2f, ry, rx + rw / 2f, landBot)
                        val steps = max(4, (b.h * 0.75f / 0.88f).toInt())
                        for (i in 1 until steps) {
                            val yy = ry + (runH / steps) * i
                            dxfLine("A-STAIR", rx, yy, rx + rw, yy)
                        }
                        dxfText("A-STAIR", rx + rw * 0.25f, ry + runH * 0.2f, 0.36f * planScale, "UP")
                        dxfText("A-STAIR", rx + rw * 0.75f, ry + runH * 0.8f, 0.36f * planScale, "2-WAY")
                    } else {
                        val landW = rw * 0.25f
                        val runW = rw - landW
                        val landLeft = rx + runW
                        dxfLine("A-STAIR", landLeft, ry, landLeft, ry + rh)
                        dxfLine("A-STAIR", rx, ry + rh / 2f, landLeft, ry + rh / 2f)
                        val steps = max(4, (b.w * 0.75f / 0.88f).toInt())
                        for (i in 1 until steps) {
                            val xx = rx + (runW / steps) * i
                            dxfLine("A-STAIR", xx, ry, xx, ry + rh)
                        }
                        dxfText("A-STAIR", rx + runW * 0.2f, ry + rh * 0.75f, 0.36f * planScale, "UP")
                        dxfText("A-STAIR", rx + runW * 0.8f, ry + rh * 0.25f, 0.36f * planScale, "2-WAY")
                    }
                }

                // Customizable doors with exact doorOffsetRatio, doorWidthFt, doorType, doorSwingIn
                if (project.showDoorsWindows && b.door != BlockSide.NONE && b.type != "passage" && b.type != "gate") {
                    val sideLenFt = if (b.door == BlockSide.TOP || b.door == BlockSide.BOTTOM) b.w else b.h
                    val dwFt = b.doorWidthFt.coerceIn(1.8f, max(1.8f, sideLenFt - 0.6f))
                    val off = b.doorOffsetRatio.coerceIn(0.12f, 0.88f)
                    val startOffsetFt = ((sideLenFt - dwFt) * off).coerceIn(0.15f, max(0.15f, sideLenFt - dwFt - 0.15f))
                    val dw = dwFt * planScale
                    val so = startOffsetFt * planScale
                    val swingIn = b.doorSwingIn
                    val dType = b.doorType.lowercase(Locale.US)

                    when (b.door) {
                        BlockSide.BOTTOM -> {
                            val dx = rx + so
                            when (dType) {
                                "sliding" -> {
                                    dxfLine("A-DOOR", dx, ry + 0.08f * planScale, dx + dw * 0.55f, ry + 0.08f * planScale)
                                    dxfLine("A-DOOR", dx + dw * 0.45f, ry - 0.08f * planScale, dx + dw, ry - 0.08f * planScale)
                                }
                                "arch" -> {
                                    dxfLine("A-DOOR", dx, ry, dx + dw, ry, "DASHED")
                                }
                                "double" -> {
                                    val hw = dw / 2f
                                    if (swingIn) {
                                        dxfLine("A-DOOR", dx, ry, dx, ry + hw)
                                        dxfArc("A-DOOR", dx, ry, hw, 0f, 90f)
                                        dxfLine("A-DOOR", dx + dw, ry, dx + dw, ry + hw)
                                        dxfArc("A-DOOR", dx + dw, ry, hw, 90f, 180f)
                                    } else {
                                        dxfLine("A-DOOR", dx, ry, dx, ry - hw)
                                        dxfArc("A-DOOR", dx, ry, hw, 270f, 360f)
                                        dxfLine("A-DOOR", dx + dw, ry, dx + dw, ry - hw)
                                        dxfArc("A-DOOR", dx + dw, ry, hw, 180f, 270f)
                                    }
                                }
                                else -> {
                                    val mir = b.doorMirrored
                                    val hx = if (mir) dx + dw else dx
                                    if (swingIn) {
                                        dxfLine("A-DOOR", hx, ry, hx, ry + dw)
                                        dxfArc("A-DOOR", hx, ry, dw, if (mir) 90f else 0f, if (mir) 180f else 90f)
                                    } else {
                                        dxfLine("A-DOOR", hx, ry, hx, ry - dw)
                                        dxfArc("A-DOOR", hx, ry, dw, if (mir) 180f else 270f, if (mir) 270f else 360f)
                                    }
                                }
                            }
                        }
                        BlockSide.TOP -> {
                            val dx = rx + so
                            val ty = ry + rh
                            when (dType) {
                                "sliding" -> {
                                    dxfLine("A-DOOR", dx, ty - 0.08f * planScale, dx + dw * 0.55f, ty - 0.08f * planScale)
                                    dxfLine("A-DOOR", dx + dw * 0.45f, ty + 0.08f * planScale, dx + dw, ty + 0.08f * planScale)
                                }
                                "arch" -> dxfLine("A-DOOR", dx, ty, dx + dw, ty, "DASHED")
                                "double" -> {
                                    val hw = dw / 2f
                                    if (swingIn) {
                                        dxfLine("A-DOOR", dx, ty, dx, ty - hw)
                                        dxfArc("A-DOOR", dx, ty, hw, 270f, 360f)
                                        dxfLine("A-DOOR", dx + dw, ty, dx + dw, ty - hw)
                                        dxfArc("A-DOOR", dx + dw, ty, hw, 180f, 270f)
                                    } else {
                                        dxfLine("A-DOOR", dx, ty, dx, ty + hw)
                                        dxfArc("A-DOOR", dx, ty, hw, 0f, 90f)
                                        dxfLine("A-DOOR", dx + dw, ty, dx + dw, ty + hw)
                                        dxfArc("A-DOOR", dx + dw, ty, hw, 90f, 180f)
                                    }
                                }
                                else -> {
                                    val mir = b.doorMirrored
                                    val hx = if (mir) dx + dw else dx
                                    if (swingIn) {
                                        dxfLine("A-DOOR", hx, ty, hx, ty - dw)
                                        dxfArc("A-DOOR", hx, ty, dw, if (mir) 180f else 270f, if (mir) 270f else 360f)
                                    } else {
                                        dxfLine("A-DOOR", hx, ty, hx, ty + dw)
                                        dxfArc("A-DOOR", hx, ty, dw, if (mir) 90f else 0f, if (mir) 180f else 90f)
                                    }
                                }
                            }
                        }
                        BlockSide.LEFT -> {
                            val dy = ry + so
                            when (dType) {
                                "sliding" -> {
                                    dxfLine("A-DOOR", rx + 0.08f * planScale, dy, rx + 0.08f * planScale, dy + dw * 0.55f)
                                    dxfLine("A-DOOR", rx - 0.08f * planScale, dy + dw * 0.45f, rx - 0.08f * planScale, dy + dw)
                                }
                                "arch" -> dxfLine("A-DOOR", rx, dy, rx, dy + dw, "DASHED")
                                "double" -> {
                                    val hw = dw / 2f
                                    if (swingIn) {
                                        dxfLine("A-DOOR", rx, dy, rx + hw, dy)
                                        dxfArc("A-DOOR", rx, dy, hw, 0f, 90f)
                                        dxfLine("A-DOOR", rx, dy + dw, rx + hw, dy + dw)
                                        dxfArc("A-DOOR", rx, dy + dw, hw, 270f, 360f)
                                    } else {
                                        dxfLine("A-DOOR", rx, dy, rx - hw, dy)
                                        dxfArc("A-DOOR", rx, dy, hw, 90f, 180f)
                                        dxfLine("A-DOOR", rx, dy + dw, rx - hw, dy + dw)
                                        dxfArc("A-DOOR", rx, dy + dw, hw, 180f, 270f)
                                    }
                                }
                                else -> {
                                    val mir = b.doorMirrored
                                    val hy = if (mir) dy + dw else dy
                                    if (swingIn) {
                                        dxfLine("A-DOOR", rx, hy, rx + dw, hy)
                                        dxfArc("A-DOOR", rx, hy, dw, if (mir) 270f else 0f, if (mir) 360f else 90f)
                                    } else {
                                        dxfLine("A-DOOR", rx, hy, rx - dw, hy)
                                        dxfArc("A-DOOR", rx, hy, dw, if (mir) 180f else 90f, if (mir) 270f else 180f)
                                    }
                                }
                            }
                        }
                        BlockSide.RIGHT -> {
                            val dy = ry + so
                            val rxx = rx + rw
                            when (dType) {
                                "sliding" -> {
                                    dxfLine("A-DOOR", rxx - 0.08f * planScale, dy, rxx - 0.08f * planScale, dy + dw * 0.55f)
                                    dxfLine("A-DOOR", rxx + 0.08f * planScale, dy + dw * 0.45f, rxx + 0.08f * planScale, dy + dw)
                                }
                                "arch" -> dxfLine("A-DOOR", rxx, dy, rxx, dy + dw, "DASHED")
                                "double" -> {
                                    val hw = dw / 2f
                                    if (swingIn) {
                                        dxfLine("A-DOOR", rxx, dy, rxx - hw, dy)
                                        dxfArc("A-DOOR", rxx, dy, hw, 90f, 180f)
                                        dxfLine("A-DOOR", rxx, dy + dw, rxx - hw, dy + dw)
                                        dxfArc("A-DOOR", rxx, dy + dw, hw, 180f, 270f)
                                    } else {
                                        dxfLine("A-DOOR", rxx, dy, rxx + hw, dy)
                                        dxfArc("A-DOOR", rxx, dy, hw, 0f, 90f)
                                        dxfLine("A-DOOR", rxx, dy + dw, rxx + hw, dy + dw)
                                        dxfArc("A-DOOR", rxx, dy + dw, hw, 270f, 360f)
                                    }
                                }
                                else -> {
                                    val mir = b.doorMirrored
                                    val hy = if (mir) dy + dw else dy
                                    if (swingIn) {
                                        dxfLine("A-DOOR", rxx, hy, rxx - dw, hy)
                                        dxfArc("A-DOOR", rxx, hy, dw, if (mir) 180f else 90f, if (mir) 270f else 180f)
                                    } else {
                                        dxfLine("A-DOOR", rxx, hy, rxx + dw, hy)
                                        dxfArc("A-DOOR", rxx, hy, dw, if (mir) 270f else 0f, if (mir) 360f else 90f)
                                    }
                                }
                            }
                        }
                        BlockSide.NONE -> Unit
                    }
                }

                // Triple-line windows on A-WINDOW
                if (project.showDoorsWindows && b.window != BlockSide.NONE) {
                    val ww = b.windowWidthFt.coerceIn(1.5f, max(b.w, b.h) * 0.7f) * planScale
                    val offW = 0.14f * planScale
                    when (b.window) {
                        BlockSide.BOTTOM -> {
                            val x0 = rx + (rw - ww) / 2f
                            dxfLine("A-WINDOW", x0, ry, x0 + ww, ry)
                            dxfLine("A-WINDOW", x0, ry + offW, x0 + ww, ry + offW)
                            dxfLine("A-WINDOW", x0, ry + offW * 2f, x0 + ww, ry + offW * 2f)
                        }
                        BlockSide.TOP -> {
                            val x0 = rx + (rw - ww) / 2f
                            dxfLine("A-WINDOW", x0, ry + rh, x0 + ww, ry + rh)
                            dxfLine("A-WINDOW", x0, ry + rh - offW, x0 + ww, ry + rh - offW)
                            dxfLine("A-WINDOW", x0, ry + rh - offW * 2f, x0 + ww, ry + rh - offW * 2f)
                        }
                        BlockSide.LEFT -> {
                            val y0 = ry + (rh - ww) / 2f
                            dxfLine("A-WINDOW", rx, y0, rx, y0 + ww)
                            dxfLine("A-WINDOW", rx + offW, y0, rx + offW, y0 + ww)
                            dxfLine("A-WINDOW", rx + offW * 2f, y0, rx + offW * 2f, y0 + ww)
                        }
                        BlockSide.RIGHT -> {
                            val y0 = ry + (rh - ww) / 2f
                            dxfLine("A-WINDOW", rx + rw, y0, rx + rw, y0 + ww)
                            dxfLine("A-WINDOW", rx + rw - offW, y0, rx + rw - offW, y0 + ww)
                            dxfLine("A-WINDOW", rx + rw - offW * 2f, y0, rx + rw - offW * 2f, y0 + ww)
                        }
                        BlockSide.NONE -> Unit
                    }
                }

                // Simplified furniture on A-FURN
                if (showFurn && project.showFurniture && b.w > 4f && b.h > 4f) {
                    when (b.type) {
                        "bedroom", "master" -> dxfRect("A-FURN", rx + (rw - min(5f * planScale, rw - 1.5f * planScale)) / 2f, ry + rh - 6.2f * planScale, min(5f * planScale, rw - 1.5f * planScale), min(5.5f * planScale, rh - 1.8f * planScale))
                        "living" -> dxfRect("A-FURN", rx + rw * 0.14f, ry + rh * 0.60f, rw * 0.56f, rh * 0.24f)
                        "dining" -> dxfRect("A-FURN", rx + rw * 0.22f, ry + rh * 0.30f, rw * 0.56f, rh * 0.40f)
                        "kitchen" -> {
                            dxfRect("A-FURN", rx + wt, ry + rh - wt - 2f * planScale, rw - wt * 2f, 2f * planScale)
                            dxfRect("A-FURN", rx + wt, ry + rh * 0.25f, 2f * planScale, rh * 0.55f)
                        }
                    }
                }

                if (showLabels && b.w >= 2f && b.h >= 2f) {
                    dxfText("A-TEXT", rx + rw / 2f, ry + rh / 2f + 0.38f * planScale, min(0.72f * planScale, min(rw, rh) * 0.13f), b.label.uppercase())
                    dxfText("A-DIMS", rx + rw / 2f, ry + rh / 2f - 0.58f * planScale, min(0.52f * planScale, min(rw, rh) * 0.09f), "${formatDimension(b.w, project.unit)}x${formatDimension(b.h, project.unit)}")
                }
            }
        }

        // === SHEET 1: A-01 Ground Floor Architectural Plan ===
        val c1 = drawA3SheetFrame(0f, "A-01", "GROUND FLOOR ARCHITECTURAL PLAN", "1:100 (A3)")
        val cw1 = (c1[2] - c1[0]) * 0.66f
        val ch1 = c1[3] - c1[1]
        val sc1 = min((cw1 - 6f) / plotW, (ch1 - 6f) / plotL).coerceAtMost(1.3f)
        drawFloorPlanDxf(0, c1[0] + (cw1 - plotW * sc1) / 2f, c1[1] + (ch1 - plotL * sc1) / 2f + 1f, sc1, showFurn = true, showLabels = true)
        drawNorthArrow(c1[0] + cw1 - 3f, c1[3] - 4f, 1.8f)
        drawScaleBar(c1[0] + 1.5f, c1[1] + 0.6f, sc1)
        // Schedule on right
        val schedX1 = c1[0] + cw1 + 2.5f
        var schedY1 = c1[3] - 2.5f
        dxfText("A-TEXT", schedX1, schedY1, 0.95f, "ROOM SCHEDULE (GF)", center = false); schedY1 -= 1.6f
        project.blocksForFloor(0).filter { it.type != "column" }.take(18).forEach { b ->
            dxfText("A-DIMS", schedX1, schedY1, 0.68f, "${b.label.take(14).padEnd(15)} ${formatDimension(b.w, project.unit)}x${formatDimension(b.h, project.unit)}", center = false)
            schedY1 -= 1.35f
        }
        schedY1 -= 1.4f
        dxfText("A-TEXT", schedX1, schedY1, 0.85f, "LAYER LEGEND (A3 DXF)", center = false); schedY1 -= 1.4f
        dxfText("A-WALL-EXT", schedX1, schedY1, 0.62f, "A-WALL-EXT: ${project.outerWallInches}\" Outer Wall", center = false); schedY1 -= 1.15f
        dxfText("A-WALL-INT", schedX1, schedY1, 0.62f, "A-WALL-INT: ${project.innerWallInches}\" Uniform Inner Wall", center = false); schedY1 -= 1.15f
        dxfText("A-DOOR", schedX1, schedY1, 0.62f, "A-DOOR: Custom Swing/Sliding/Arch", center = false); schedY1 -= 1.15f
        dxfText("A-WINDOW", schedX1, schedY1, 0.62f, "A-WINDOW: Triple-Line Glazed", center = false)

        // === SHEET 2: A-02 First / Terrace Floor Plan ===
        val s2x = sheetW + sheetGap
        val upperIdx = if (project.floors > 1) 1 else 0
        val upperTitle = if (project.floors > 1) "FIRST FLOOR ARCHITECTURAL PLAN" else "TERRACE & PARAPET PLAN"
        val c2 = drawA3SheetFrame(s2x, "A-02", upperTitle, "1:100 (A3)")
        val sc2 = min((c2[2] - c2[0] - 8f) / plotW, (c2[3] - c2[1] - 8f) / plotL).coerceAtMost(1.3f)
        drawFloorPlanDxf(upperIdx, c2[0] + (c2[2] - c2[0] - plotW * sc2) / 2f, c2[1] + (c2[3] - c2[1] - plotL * sc2) / 2f + 1f, sc2, showFurn = true, showLabels = true)
        drawNorthArrow(c2[2] - 4f, c2[3] - 4f, 1.8f)

        // === SHEET 3: A-03 COLUMN MARKING (Dedicated Architectural + RCC Columns + Schedule) ===
        val s3x = (sheetW + sheetGap) * 2f
        val c3 = drawA3SheetFrame(s3x, "A-03", "COLUMN MARKING (ARCH PLAN + RCC COLUMNS)", "1:100 (A3)")
        val cw3 = (c3[2] - c3[0]) * 0.64f
        val ch3 = c3[3] - c3[1]
        val sc3 = min((cw3 - 10f) / plotW, (ch3 - 10f) / plotL).coerceAtMost(1.2f)
        val ox3 = c3[0] + (cw3 - plotW * sc3) / 2f
        val oy3 = c3[1] + (ch3 - plotL * sc3) / 2f + 1f
        // Underlying Architectural Plan
        drawFloorPlanDxf(0, ox3, oy3, sc3, showFurn = false, showLabels = false, wallLayerOverride = "A-WALL-INT")
        // Grid lines & bubbles
        colPlan.gridX.forEachIndexed { i, axis ->
            val gx = ox3 + axis.coordFt * sc3
            dxfLine("S-COL-GRID", gx, oy3 - 2.6f * sc3, gx, oy3 + (plotL + 2.6f) * sc3, "CENTER")
            dxfCircle("S-COL-MARK", gx, oy3 + (plotL + 3.6f) * sc3, 0.9f * sc3)
            dxfText("S-COL-MARK", gx, oy3 + (plotL + 3.35f) * sc3, 0.72f * sc3, axis.label.ifBlank { "${'A' + i}" })
        }
        colPlan.gridY.forEachIndexed { j, axis ->
            val gy = oy3 + (plotL - axis.coordFt) * sc3
            dxfLine("S-COL-GRID", ox3 - 2.6f * sc3, gy, ox3 + (plotW + 2.6f) * sc3, gy, "CENTER")
            dxfCircle("S-COL-MARK", ox3 - 3.6f * sc3, gy, 0.9f * sc3)
            dxfText("S-COL-MARK", ox3 - 3.6f * sc3, gy - 0.25f * sc3, 0.72f * sc3, axis.label.ifBlank { "${j + 1}" })
        }
        // RCC Columns overlaid cleanly on S-COLUMN, clamped flush inside plot bounds with diagonal crosshatch
        colPlan.columns.forEach { col ->
            val cw = (col.widthIn / 12f) * sc3
            val cd = (col.depthIn / 12f) * sc3
            val cLeft = (ox3 + col.x * sc3 - cw / 2f).coerceIn(ox3, max(ox3, ox3 + plotW * sc3 - cw))
            val cBot = (oy3 + (plotL - col.y) * sc3 - cd / 2f).coerceIn(oy3, max(oy3, oy3 + plotL * sc3 - cd))
            dxfRect("S-COLUMN", cLeft, cBot, cw, cd)
            dxfLine("S-COLUMN", cLeft, cBot, cLeft + cw, cBot + cd)
            dxfLine("S-COLUMN", cLeft, cBot + cd, cLeft + cw, cBot)
            dxfText("S-COL-MARK", cLeft + cw + 0.35f, cBot + cd + 0.25f, 0.52f * sc3, col.label, center = false)
        }
        // Right side Column Marking Schedule table
        val tX = c3[0] + cw3 + 2.5f
        var tY = c3[3] - 2.5f
        dxfText("S-COL-MARK", tX, tY, 0.92f, "COLUMN MARKING SCHEDULE (${colPlan.columns.size} NOS)", center = false); tY -= 1.5f
        dxfText("A-TEXT", tX, tY, 0.68f, "COL    GRID    X(ft)   Y(ft)   SIZE(in)", center = false); tY -= 0.7f
        dxfLine("S-COL-MARK", tX, tY, c3[2] - 1f, tY); tY -= 1.1f
        colPlan.columns.take(24).forEach { col ->
            val gxIdx = colPlan.gridX.indices.minByOrNull { abs(colPlan.gridX[it].coordFt - col.x) } ?: 0
            val gyIdx = colPlan.gridY.indices.minByOrNull { abs(colPlan.gridY[it].coordFt - col.y) } ?: 0
            val gRef = if (colPlan.gridX.isNotEmpty() && colPlan.gridY.isNotEmpty()) "${'A' + gxIdx}-${gyIdx + 1}" else "-"
            val rowStr = String.format(Locale.US, "%-5s  %-5s   %5.2f   %5.2f   %dx%d\"", col.label, gRef, col.x, col.y, col.widthIn.toInt(), col.depthIn.toInt())
            dxfText("A-DIMS", tX, tY, 0.62f, rowStr, center = false)
            tY -= 1.25f
        }

        // === SHEET 4: S-01 Centre Line & Isolated Footing Layout ===
        val s4x = (sheetW + sheetGap) * 3f
        val c4 = drawA3SheetFrame(s4x, "S-01", "CENTRE LINE & FOOTING LAYOUT PLAN", "1:100 (A3)")
        val sc4 = min((c4[2] - c4[0] - 12f) / plotW, (c4[3] - c4[1] - 12f) / plotL).coerceAtMost(1.25f)
        val ox4 = c4[0] + (c4[2] - c4[0] - plotW * sc4) / 2f
        val oy4 = c4[1] + (c4[3] - c4[1] - plotL * sc4) / 2f + 1f
        dxfRect("A-PLOT-BOUNDARY", ox4, oy4, plotW * sc4, plotL * sc4, "CENTER")
        colPlan.gridX.forEachIndexed { i, axis ->
            val gx = ox4 + axis.coordFt * sc4
            dxfLine("S-COL-GRID", gx, oy4 - 3f * sc4, gx, oy4 + (plotL + 3f) * sc4, "CENTER")
            dxfCircle("S-COL-MARK", gx, oy4 + (plotL + 4f) * sc4, 0.9f * sc4)
            dxfText("S-COL-MARK", gx, oy4 + (plotL + 3.7f) * sc4, 0.72f * sc4, axis.label.ifBlank { "${'A' + i}" })
        }
        colPlan.gridY.forEachIndexed { j, axis ->
            val gy = oy4 + (plotL - axis.coordFt) * sc4
            dxfLine("S-COL-GRID", ox4 - 3f * sc4, gy, ox4 + (plotW + 3f) * sc4, gy, "CENTER")
            dxfCircle("S-COL-MARK", ox4 - 4f * sc4, gy, 0.9f * sc4)
            dxfText("S-COL-MARK", ox4 - 4f * sc4, gy - 0.25f * sc4, 0.72f * sc4, axis.label.ifBlank { "${j + 1}" })
        }
        colPlan.columns.forEach { col ->
            val cx = ox4 + col.x * sc4
            val cy = oy4 + (plotL - col.y) * sc4
            val ftg = 4.0f * sc4
            val cw = (col.widthIn / 12f) * sc4
            val cd = (col.depthIn / 12f) * sc4
            val cLeft = (cx - cw / 2f).coerceIn(ox4, max(ox4, ox4 + plotW * sc4 - cw))
            val cBot = (cy - cd / 2f).coerceIn(oy4, max(oy4, oy4 + plotL * sc4 - cd))
            dxfRect("S-FOOTING", cx - ftg / 2f, cy - ftg / 2f, ftg, ftg)
            dxfRect("S-COLUMN", cLeft, cBot, cw, cd)
            dxfText("S-COL-MARK", cLeft + cw + 0.35f, cBot + cd + 0.35f, 0.48f * sc4, col.label, center = false)
        }

        // === SHEET 5: S-02 Floor Beam & Slab Framing Plan + Longitudinal/Cross Sections ===
        val s5x = (sheetW + sheetGap) * 4f
        val c5 = drawA3SheetFrame(s5x, "S-02", "FLOOR BEAM & SLAB FRAMING + SECTIONS", "1:100 (A3)")
        val bw5 = (c5[2] - c5[0]) * 0.48f
        val sc5 = min((bw5 - 6f) / plotW, (c5[3] - c5[1] - 8f) / plotL).coerceAtMost(1.1f)
        val ox5 = c5[0] + (bw5 - plotW * sc5) / 2f
        val oy5 = c5[1] + (c5[3] - c5[1] - plotL * sc5) / 2f
        val gxL = colPlan.gridX.map { it.coordFt }.ifEmpty { listOf(0f, plotW) }
        val gyL = colPlan.gridY.map { it.coordFt }.ifEmpty { listOf(0f, plotL) }
        gxL.forEach { xFt -> dxfRect("S-BEAM", ox5 + (xFt - 0.38f) * sc5, oy5, 0.76f * sc5, plotL * sc5) }
        gyL.forEach { yFt -> dxfRect("S-BEAM", ox5, oy5 + (plotL - yFt - 0.38f) * sc5, plotW * sc5, 0.76f * sc5) }
        var sNo = 1
        for (j in 0 until max(0, gyL.size - 1)) {
            for (i in 0 until max(0, gxL.size - 1)) {
                val px = ox5 + ((gxL[i] + gxL[i + 1]) / 2f) * sc5
                val py = oy5 + (plotL - (gyL[j] + gyL[j + 1]) / 2f) * sc5
                dxfText("S-SLAB", px, py, 0.7f * sc5, "S$sNo")
                sNo++
            }
        }
        // Beam detailing & schedule on right half
        val fb1 = report.structural.beams.firstOrNull { it.id == "FB1" } ?: report.structural.beams.firstOrNull()
        val detX = c5[0] + bw5 + 3f
        val detW = c5[2] - detX - 2f
        var detY = c5[3] - 4f
        if (fb1 != null) {
            dxfText("A-TEXT", detX + detW / 2f, detY, 0.85f, "FB1 LONGITUDINAL SECTION (${fb1.widthMm}x${fb1.depthMm}mm)")
            detY -= 7f
            val bH = 4.2f
            dxfRect("S-COLUMN", detX, detY - 1.5f, 1.6f, bH + 3.0f)
            dxfRect("S-COLUMN", detX + detW - 1.6f, detY - 1.5f, 1.6f, bH + 3.0f)
            dxfRect("S-BEAM", detX + 1.6f, detY, detW - 3.2f, bH)
            dxfLine("S-REBAR", detX + 0.5f, detY + 0.5f, detX + detW - 0.5f, detY + 0.5f)
            dxfLine("S-REBAR", detX + 0.5f, detY + bH - 0.5f, detX + detW - 0.5f, detY + bH - 0.5f)
            val stN = max(6, (detW / 1.8f).toInt())
            for (k in 1 until stN) {
                val sx = detX + 1.6f + ((detW - 3.2f) / stN) * k
                dxfLine("E-SEC-HATCH", sx, detY + 0.35f, sx, detY + bH - 0.35f)
            }
            detY -= 5.2f
            // Cross section A-A
            val csW = 4.2f; val csH = 5.6f
            dxfRect("S-BEAM", detX + 2f, detY - csH, csW, csH)
            dxfRect("S-REBAR", detX + 2.4f, detY - csH + 0.4f, csW - 0.8f, csH - 0.8f)
            dxfText("A-TEXT", detX + 4.1f, detY - csH - 1.2f, 0.65f, "SEC A-A")
            dxfText("A-DIMS", detX + 8.5f, detY - 1.2f, 0.68f, "TOP: ${fb1.topSteelLabel}", center = false)
            dxfText("A-DIMS", detX + 8.5f, detY - 2.6f, 0.68f, "BOT: ${fb1.botSteelLabel}", center = false)
            dxfText("A-DIMS", detX + 8.5f, detY - 4.0f, 0.68f, "TIES: ${fb1.stirrupLabel}", center = false)
            dxfText("A-DIMS", detX + 8.5f, detY - 5.4f, 0.68f, "Mu=${String.format(Locale.US, "%.1f/%.1f", fb1.muKnM, fb1.muLimKnM)} kNm", center = false)
            detY -= csH + 3.5f
        }
        dxfText("A-TEXT", detX, detY, 0.80f, "IS 456 BEAM SCHEDULE", center = false); detY -= 1.4f
        report.structural.beams.forEach { bm ->
            dxfText("A-DIMS", detX, detY, 0.58f, "${bm.id} ${bm.widthMm}x${bm.depthMm} L=${String.format(Locale.US, "%.1f'", bm.spanFt)} ${if (bm.allOk) "PASS" else "CHK"}", center = false)
            detY -= 1.25f
        }

        // === SHEET 6: E-01 All-Side Elevations (Front, Rear, Left, Right in 2x2 Grid) ===
        val s6x = (sheetW + sheetGap) * 5f
        val c6 = drawA3SheetFrame(s6x, "E-01", "ALL-SIDE ELEVATIONS (FRONT / REAR / LEFT / RIGHT)", "1:120 (A3)")
        val gap6 = 2.6f
        val cellW6 = (c6[2] - c6[0] - gap6) / 2f
        val cellH6 = (c6[3] - c6[1] - gap6) / 2f
        val elevModes = listOf(
            ElevationViewMode.FRONT to Pair(0, 1),
            ElevationViewMode.REAR to Pair(1, 1),
            ElevationViewMode.LEFT to Pair(0, 0),
            ElevationViewMode.RIGHT to Pair(1, 0)
        )
        elevModes.forEach { (mode, cell) ->
            val lx = c6[0] + cell.first * (cellW6 + gap6)
            val ly = c6[1] + cell.second * (cellH6 + gap6)
            dxfRect("A-BORDER-A3", lx, ly, cellW6, cellH6)
            val isFR = mode == ElevationViewMode.FRONT || mode == ElevationViewMode.REAR
            val spanFt = if (isFR) plotW else plotL
            val fH = 10f
            val totalH = 2.5f + project.floors * fH + 3f
            val sc = min((cellW6 - 8f) / spanFt, (cellH6 - 9f) / (totalH + 5f))
            val bx = lx + (cellW6 - spanFt * sc) / 2f
            val glY = ly + 3.2f
            val plY = glY + 2.5f * sc
            dxfLine("E-ELEV", bx - 2f, glY, bx + spanFt * sc + 2f, glY)
            dxfRect("E-ELEV", bx, glY, spanFt * sc, 2.5f * sc)
            for (f in 0 until project.floors) {
                val fy = plY + f * fH * sc
                dxfRect("E-ELEV", bx, fy, spanFt * sc, fH * sc)
                dxfRect("E-ELEV", bx - 0.5f * sc, fy + fH * sc - 0.45f * sc, (spanFt + 1f) * sc, 0.55f * sc)
                SectionElevationRenderer.selectSideBlocks(project, f, mode).forEach { b ->
                    val pos = if (isFR) b.x else b.y
                    val len = if (isFR) b.w else b.h
                    val wx = bx + pos * sc + max(0.3f, (len - b.windowWidthFt) * 0.5f) * sc
                    val ww = min(len * 0.65f, b.windowWidthFt) * sc
                    if (b.type != "parking" && b.type != "passage" && ww > 0.2f) {
                        dxfRect("A-WINDOW", wx, fy + 3.0f * sc, ww, 4.0f * sc)
                    }
                }
            }
            // Parapet
            val roofY = plY + project.floors * fH * sc
            dxfRect("E-ELEV", bx, roofY, spanFt * sc, 3.0f * sc)
            dxfText("A-TEXT", lx + cellW6 / 2f, ly + cellH6 - 1.5f, 0.80f, "${mode.label.uppercase()} ELEVATION")
            dxfText("A-DIMS", lx + cellW6 / 2f, ly + 1.1f, 0.56f, "SPAN: ${formatDimension(spanFt, project.unit)} | G+${project.floors - 1}")
        }

        // === SHEET 7: E-02 Working Sections — All 4 Sides (A-A, B-B, C-C, D-D in 2x2 Grid) ===
        val s7x = (sheetW + sheetGap) * 6f
        val c7 = drawA3SheetFrame(s7x, "E-02", "WORKING SECTIONS — ALL 4 SIDES (A-A, B-B, C-C, D-D)", "1:120 (A3)")
        val gap7 = 2.6f
        val cellW7 = (c7[2] - c7[0] - gap7) / 2f
        val cellH7 = (c7[3] - c7[1] - gap7) / 2f
        val secDefs = listOf(
            Triple("SECTION A-A (LONG. FRONT->BACK)", true, false) to Pair(0, 1),
            Triple("SECTION B-B (CROSS LEFT->RIGHT)", false, false) to Pair(1, 1),
            Triple("SECTION C-C (LONG. REAR->FRONT)", true, true) to Pair(0, 0),
            Triple("SECTION D-D (CROSS RIGHT->LEFT)", false, true) to Pair(1, 0)
        )
        secDefs.forEach { (def, cell) ->
            val (secTitle, isLong, mirrored) = def
            val lx = c7[0] + cell.first * (cellW7 + gap7)
            val ly = c7[1] + cell.second * (cellH7 + gap7)
            dxfRect("A-BORDER-A3", lx, ly, cellW7, cellH7)
            val spanFt = if (isLong) plotL else plotW
            val fH = 10f
            val fdnD = 5.0f
            val totalH = fdnD + 2.5f + project.floors * fH + 4.5f
            val sc = min((cellW7 - 10f) / spanFt, (cellH7 - 10f) / totalH)
            val bx = lx + (cellW7 - spanFt * sc) / 2f
            val ftgBotY = ly + 3.0f
            val glY = ftgBotY + fdnD * sc
            val plY = glY + 2.5f * sc

            // Ground line
            dxfLine("A-PLOT-BOUNDARY", bx - 2.2f, glY, bx + spanFt * sc + 2.2f, glY, "CENTER")
            dxfText("A-DIMS", bx + spanFt * sc + 2.8f, glY, 0.48f, "GL")
            dxfText("A-DIMS", bx + spanFt * sc + 2.8f, plY, 0.48f, "PL+2'-6\"")
            dxfText("A-DIMS", bx + spanFt * sc + 2.8f, ftgBotY, 0.48f, "FDN-5'")

            // Columns, footings & PCC aligned to ColumnLayoutEngine grid axes
            val axes = (if (isLong) colPlan.gridY else colPlan.gridX).map { it.coordFt }.ifEmpty { listOf(0f, spanFt) }
            axes.forEachIndexed { idx, posFt ->
                val p = if (mirrored) spanFt - posFt else posFt
                val cx = bx + p * sc
                val colW = 0.85f * sc
                val ftgW = 4.0f * sc
                // PCC + Footing
                dxfRect("S-FOOTING", cx - ftgW * 0.56f, ftgBotY - 0.35f * sc, ftgW * 1.12f, 0.35f * sc)
                dxfRect("S-FOOTING", cx - ftgW / 2f, ftgBotY, ftgW, 1.3f * sc)
                // Column shaft
                val roofY = plY + project.floors * fH * sc
                dxfRect("S-COLUMN", cx - colW / 2f, ftgBotY + 1.3f * sc, colW, roofY - (ftgBotY + 1.3f * sc))
                // Grid bubble above roof
                val gLbl = if (isLong) "${idx + 1}" else "${'A' + idx}"
                dxfCircle("S-COL-MARK", cx, roofY + 3.6f * sc, 0.72f * sc)
                dxfText("S-COL-MARK", cx, roofY + 3.35f * sc, 0.52f * sc, gLbl)
            }

            // Plinth beam
            dxfRect("S-BEAM", bx, plY - 1.0f * sc, spanFt * sc, 1.0f * sc)

            // Floors, hatched cut masonry walls, slabs, floor beams & stair flights
            for (f in 0 until project.floors) {
                val yF = plY + f * fH * sc
                val yTop = yF + fH * sc
                val slabT = 0.5f * sc
                val cutMid = if (isLong) plotW / 2f else plotL / 2f
                val blocks = project.blocksForFloor(f).filter { it.type != "gate" && it.type != "column" }
                val hit = blocks.filter { b ->
                    if (isLong) cutMid in (b.x - 0.5f)..(b.x + b.w + 0.5f)
                    else cutMid in (b.y - 0.5f)..(b.y + b.h + 0.5f)
                }
                (hit.ifEmpty { blocks }).forEach { b ->
                    val sRaw = if (isLong) b.y else b.x
                    val lRaw = if (isLong) b.h else b.w
                    val sMapped = if (mirrored) spanFt - (sRaw + lRaw) else sRaw
                    val rx0 = bx + sMapped * sc
                    val rw = lRaw * sc
                    val wt = max(0.35f, b.wallThickness) * sc
                    if (b.type == "stair") {
                        val st = 10
                        val sw = rw / st
                        val sh = (yTop - slabT - yF) / st
                        for (k in 0 until st) {
                            dxfLine("A-STAIR", rx0 + k * sw, yF + k * sh, rx0 + k * sw, yF + (k + 1) * sh)
                            dxfLine("A-STAIR", rx0 + k * sw, yF + (k + 1) * sh, rx0 + (k + 1) * sw, yF + (k + 1) * sh)
                        }
                    } else if (b.type != "parking" && b.type != "passage" && b.type != "ots") {
                        drawHatchRect("E-SEC-CUT", rx0, yF, wt, yTop - slabT - yF, max(0.35f, wt * 0.9f))
                        drawHatchRect("E-SEC-CUT", rx0 + rw - wt, yF, wt, yTop - slabT - yF, max(0.35f, wt * 0.9f))
                    }
                    if (rw > 2.2f) {
                        dxfText("A-TEXT", rx0 + rw / 2f, (yF + yTop - slabT) / 2f, min(0.55f, rw * 0.14f), b.label.uppercase().take(10))
                    }
                }
                // RCC Slab + Floor Beam drops
                dxfRect("S-SLAB", bx - 0.5f * sc, yTop - slabT, (spanFt + 1f) * sc, slabT)
                axes.forEach { posFt ->
                    val p = if (mirrored) spanFt - posFt else posFt
                    val cx = bx + p * sc
                    dxfRect("S-BEAM", cx - 0.42f * sc, yTop - slabT - 0.9f * sc, 0.84f * sc, 0.9f * sc)
                }
            }

            // Cut parapet walls on terrace
            val roofY = plY + project.floors * fH * sc
            val pt = max(0.38f, project.outerWallInches / 12f) * sc
            drawHatchRect("E-SEC-CUT", bx, roofY, pt, 3.0f * sc, max(0.3f, pt * 0.9f))
            drawHatchRect("E-SEC-CUT", bx + spanFt * sc - pt, roofY, pt, 3.0f * sc, max(0.3f, pt * 0.9f))

            dxfText("A-TEXT", lx + cellW7 / 2f, ly + cellH7 - 1.5f, 0.72f, secTitle)
            dxfText("A-DIMS", lx + cellW7 / 2f, ly + 1.0f, 0.50f, "WALL: ${project.outerWallInches}\"/${project.innerWallInches}\" | ${report.structural.concreteGrade}/${report.structural.steelGrade}")
        }

        sb.appendLine("0\nENDSEC\n0\nEOF")
        return sb.toString()
    }
}
