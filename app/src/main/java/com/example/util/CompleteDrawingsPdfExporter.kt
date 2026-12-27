package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.model.BeamDesignCheck
import com.example.model.ColumnLayoutEngine
import com.example.model.ElevationViewMode
import com.example.model.HouseProject
import com.example.model.ProjectReport
import com.example.model.StudioOfficeInfo
import com.example.model.formatDimension
import com.example.ui.components.ArchitecturalSymbols
import com.example.ui.components.SectionElevationRenderer
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Generates a complete 9-sheet A4 Landscape Architectural & Structural Drawing Set PDF:
 * A-01 Ground Floor Plan, A-02 Upper Floor Plan, A-03 All-Side Elevations, A-04 Sections A-A & B-B,
 * A-05 3D Perspective Sketch, S-01 Centre Line & Column/Footing Layout, S-02 Foundation & Column Details,
 * S-03 Floor Beam & Slab Framing Plan, S-04 Structural BOQ & Cost Summary.
 */
object CompleteDrawingsPdfExporter {

    private const val PAGE_W = 842 // A4 landscape points
    private const val PAGE_H = 595
    private const val MARGIN = 18f
    private const val TITLE_BAR_H = 62f

    fun generatePdfBytes(project: HouseProject, report: ProjectReport, logo: Bitmap? = null): ByteArray {
        val doc = PdfDocument()

        fun addSheet(sheetNo: String, title: String, scaleText: String, drawContent: (Canvas, RectF) -> Unit) {
            val idx = doc.pages.size + 1
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, idx).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)

            // Outer double CAD sheet border
            val outer = RectF(MARGIN, MARGIN, PAGE_W - MARGIN, PAGE_H - MARGIN)
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1.6f
            }
            c.drawRect(outer, ink)
            c.drawRect(RectF(outer.left + 3f, outer.top + 3f, outer.right - 3f, outer.bottom - 3f), Paint(ink).apply { strokeWidth = 0.6f })

            val contentArea = RectF(outer.left + 10f, outer.top + 10f, outer.right - 10f, outer.bottom - TITLE_BAR_H - 8f)
            drawContent(c, contentArea)

            drawTitleBlock(c, project, sheetNo, title, scaleText, outer, logo)
            doc.finishPage(page)
        }

        // A-01: Ground Floor Architectural Plan
        addSheet("A-01", "GROUND FLOOR ARCHITECTURAL PLAN", "1:100") { c, area ->
            drawFloorPlanSheet(c, project, 0, area, showSchedule = true)
        }

        // A-02: Upper Floor / Terrace Plan
        val upperIdx = if (project.floors > 1) 1 else 0
        val upperTitle = if (project.floors > 1) "FIRST FLOOR / TYPICAL PLAN" else "TERRACE & PARAPET PLAN"
        addSheet("A-02", upperTitle, "1:100") { c, area ->
            drawFloorPlanSheet(c, project, upperIdx, area, showSchedule = false)
        }

        // A-03: COLUMN MARKING (Dedicated Architectural + RCC Column Layout & Coordinate Schedule)
        addSheet("A-03", "COLUMN MARKING (ARCH PLAN + RCC COLUMN SCHEDULE)", "1:100") { c, area ->
            drawColumnMarkingSheet(c, project, area)
        }

        // A-04: All-Side Elevations (2x2 Grid)
        addSheet("A-04", "ALL-SIDE ELEVATIONS (FRONT / REAR / LEFT / RIGHT)", "1:120") { c, area ->
            drawAllSideElevationsSheet(c, project, area)
        }

        // A-05: Working Building Sections — All 4 Sides (A-A, B-B, C-C, D-D)
        addSheet("A-05", "WORKING SECTIONS — ALL 4 SIDES (A-A, B-B, C-C, D-D)", "1:120") { c, area ->
            drawSectionsSheet(c, project, area)
        }

        // A-06: 3D Isometric Perspective Sketch
        addSheet("A-06", "3D ISOMETRIC ARCHITECTURAL SKETCH", "NTS") { c, area ->
            draw3DSketchSheet(c, project, area)
        }

        // S-01: Centre Line & Column/Footing Layout Plan
        addSheet("S-01", "CENTRE LINE & COLUMN / FOOTING LAYOUT", "1:100") { c, area ->
            drawCentreLineSheet(c, project, report, area)
        }

        // S-02: Foundation & Column Details + IS 456:2000 Schedule
        addSheet("S-02", "FOUNDATION & COLUMN SCHEDULE (IS 456:2000)", "NTS") { c, area ->
            drawFoundationDetailsSheet(c, project, report, area)
        }

        // S-03: Floor Beam & Slab Framing Plan + Beam Schedule
        addSheet("S-03", "FLOOR BEAM & SLAB FRAMING PLAN + DESIGN", "1:100") { c, area ->
            drawBeamFramingSheet(c, project, report, area)
        }

        // S-04: Structural BOQ, Material Takeoff & Cost Summary
        addSheet("S-04", "STRUCTURAL BOQ, MATERIAL TAKEOFF & COST", "NTS") { c, area ->
            drawBoqSummarySheet(c, project, report, area)
        }

        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    private fun drawTitleBlock(
        c: Canvas,
        project: HouseProject,
        sheetNo: String,
        title: String,
        scaleText: String,
        outer: RectF,
        logo: Bitmap? = null
    ) {
        val top = outer.bottom - TITLE_BAR_H
        val bg = Paint().apply { color = Color.parseColor("#F8FAFC") }
        c.drawRect(outer.left + 3f, top, outer.right - 3f, outer.bottom - 3f, bg)

        val border = Paint().apply { color = Color.parseColor("#0F172A"); strokeWidth = 1.2f }
        c.drawLine(outer.left + 3f, top, outer.right - 3f, top, border)

        val col1X = outer.left + 318f
        val col2X = outer.right - 220f
        val col3X = outer.right - 78f
        c.drawLine(col1X, top, col1X, outer.bottom - 3f, border)
        c.drawLine(col2X, top, col2X, outer.bottom - 3f, border)
        c.drawLine(col3X, top, col3X, outer.bottom - 3f, border)

        val h1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A"); textSize = 12.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155"); textSize = 7.4f
        }
        val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B45309"); textSize = 7.6f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        // Left: Aura design Logo + Studio Name + Address + Mobile
        var textX = outer.left + 12f
        if (logo != null && !logo.isRecycled) {
            val lSize = TITLE_BAR_H - 12f
            val lLeft = outer.left + 10f
            val lTop = top + 5f
            val frame = RectF(lLeft, lTop, lLeft + lSize, lTop + lSize)
            c.drawRoundRect(frame, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            c.drawRoundRect(frame, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B45309"); style = Paint.Style.STROKE; strokeWidth = 1f
            })
            c.drawBitmap(
                logo,
                null,
                RectF(lLeft + 2f, lTop + 2f, lLeft + lSize - 2f, lTop + lSize - 2f),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            textX = lLeft + lSize + 8f
        }
        c.drawText(StudioOfficeInfo.NAME.uppercase(), textX, top + 16f, h1)
        c.drawText(StudioOfficeInfo.TAGLINE, textX, top + 26f, gold)
        c.drawText(project.officeAddress, textX, top + 38f, Paint(sub).apply { textSize = 6.5f })
        c.drawText("MOB: ${project.officeMobile}  •  PATNA - 800001", textX, top + 50f, Paint(h1).apply { textSize = 8f; color = Color.parseColor("#0369A1") })

        // Mid: Drawing Title
        c.drawText("DRAWING TITLE:", col1X + 10f, top + 14f, Paint(sub).apply { textSize = 6.6f; color = Color.parseColor("#64748B") })
        c.drawText(title, col1X + 10f, top + 30f, Paint(h1).apply { textSize = 8.9f })
        c.drawText(
            "PLOT: ${formatDimension(project.plotW, project.unit)} × ${formatDimension(project.plotL, project.unit)}  •  ${project.facing.uppercase()} FACING  •  G+${project.floors - 1}",
            col1X + 10f,
            top + 46f,
            sub
        )

        // Meta: Wall width & Scale
        c.drawText("OUTER WALL: ${project.outerWallInches}\"", col2X + 10f, top + 18f, sub)
        c.drawText("INNER WALL: ${project.innerWallInches}\"", col2X + 10f, top + 31f, sub)
        c.drawText("SCALE: $scaleText  •  UNIT: ${project.unit.uppercase()}", col2X + 10f, top + 45f, Paint(h1).apply { textSize = 7.6f })

        // Sheet No box
        val sheetBg = Paint().apply { color = Color.parseColor("#0F172A") }
        c.drawRect(col3X, top, outer.right - 3f, outer.bottom - 3f, sheetBg)
        val centerS = (col3X + outer.right - 3f) / 2f
        c.drawText("SHEET NO.", centerS, top + 18f, Paint(sub).apply { color = Color.parseColor("#CBD5E1"); textAlign = Paint.Align.CENTER; textSize = 6.8f })
        c.drawText(sheetNo, centerS, top + 42f, Paint(h1).apply { color = Color.parseColor("#FDE047"); textAlign = Paint.Align.CENTER; textSize = 18f })
    }

    private fun drawFloorPlanSheet(
        c: Canvas,
        project: HouseProject,
        floorIndex: Int,
        area: RectF,
        showSchedule: Boolean
    ) {
        val blocks = project.blocksForFloor(floorIndex)
        val planArea = if (showSchedule) RectF(area.left, area.top, area.right - 210f, area.bottom) else area
        val pad = 34f
        val scale = min((planArea.width() - pad * 2f) / project.plotW, (planArea.height() - pad * 2f) / project.plotL)
        val dw = project.plotW * scale
        val dh = project.plotL * scale
        val ox = planArea.left + (planArea.width() - dw) / 2f
        val oy = planArea.top + (planArea.height() - dh) / 2f

        // Plot boundary & dims
        val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1.8f }
        c.drawRect(ox, oy, ox + dw, oy + dh, borderP)

        val dimP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textAlign = Paint.Align.CENTER; textSize = 8.5f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
        c.drawText("PLOT WIDTH: ${formatDimension(project.plotW, project.unit)}", ox + dw / 2f, oy - 10f, dimP)
        c.drawText("ROAD SIDE (${project.facing.uppercase()} FACING)", ox + dw / 2f, oy + dh + 16f, dimP)
        c.save()
        c.rotate(-90f, ox - 12f, oy + dh / 2f)
        c.drawText("DEPTH: ${formatDimension(project.plotL, project.unit)}", ox - 12f, oy + dh / 2f, dimP)
        c.restore()

        val wallColor = Color.parseColor("#0F172A")
        val wallFill = Color.parseColor("#CBD5E1")
        val amber = Color.parseColor("#B45309")
        val labelP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#334155"); textAlign = Paint.Align.CENTER }

        for (b in blocks) {
            ArchitecturalSymbols.drawRoomWallAndDetails(
                canvas = c, b = b, ox = ox, oy = oy, scale = scale, dark = false, isSelected = false,
                showFurniture = project.showFurniture, showDoorsWindows = false,
                wallColorArgb = wallColor, wallFillArgb = wallFill, accentArgb = amber,
                drawRoomWalls = false
            )
        }
        ArchitecturalSymbols.drawUniformWalls(
            canvas = c, project = project, floorIndex = floorIndex,
            ox = ox, oy = oy, scale = scale,
            wallColorArgb = wallColor, wallFillArgb = wallFill
        )
        for (b in blocks) {
            if (project.showDoorsWindows) {
                ArchitecturalSymbols.drawBlockOpenings(
                    canvas = c, b = b, ox = ox, oy = oy, scale = scale, dark = false,
                    innerWallInches = project.innerWallInches, outerWallInches = project.outerWallInches,
                    plotW = project.plotW, plotL = project.plotL
                )
            }
            if (b.type == "stair") {
                ArchitecturalSymbols.drawStairPlanDetails(
                    canvas = c, b = b,
                    left = ox + b.x * scale, top = oy + b.y * scale,
                    bw = b.w * scale, bh = b.h * scale, scale = scale,
                    wallColorArgb = wallColor, accentArgb = amber
                )
            }
            if (b.type != "column") {
                val lx = ox + (b.x + b.w / 2f) * scale
                val ly = oy + (b.y + b.h / 2f) * scale
                val fz = min(9.5f, max(5.5f, min(b.w, b.h) * scale * 0.16f))
                labelP.textSize = fz
                c.drawText(b.label.uppercase(), lx, ly, labelP)
                subP.textSize = fz * 0.78f
                c.drawText("${formatDimension(b.w, project.unit)}×${formatDimension(b.h, project.unit)}", lx, ly + fz * 1.15f, subP)
            }
        }

        // North Arrow top-right of planArea
        drawNorthArrow(c, planArea.right - 26f, planArea.top + 30f, 16f)

        // Room schedule panel on right
        if (showSchedule) {
            val sx = area.right - 196f
            var sy = area.top + 14f
            val hd = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 9.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            val cell = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B"); textSize = 7.4f }
            c.drawText("ROOM SCHEDULE (GF)", sx, sy, hd)
            sy += 6f
            c.drawLine(sx, sy, area.right - 4f, sy, Paint().apply { color = Color.parseColor("#0F172A"); strokeWidth = 1f })
            sy += 12f
            blocks.filter { it.type != "column" }.take(18).forEach { b ->
                c.drawText(b.label.take(16), sx, sy, cell)
                c.drawText("${formatDimension(b.w, project.unit)}×${formatDimension(b.h, project.unit)}", sx + 96f, sy, cell)
                c.drawText(String.format(Locale.US, "%.0f sf", b.areaSqFt), sx + 150f, sy, cell)
                sy += 13f
            }
            sy += 12f
            c.drawText("DOOR / WINDOW LEGEND", sx, sy, hd)
            sy += 14f
            c.drawText("• Outer Walls: ${project.outerWallInches}\" Brick Masonry", sx, sy, cell); sy += 12f
            c.drawText("• Inner Walls: ${project.innerWallInches}\" Partition Wall", sx, sy, cell); sy += 12f
            c.drawText("• Doors: Quarter-Arc Swing (D1/D2)", sx, sy, cell); sy += 12f
            c.drawText("• Windows: Triple-Line Glazed (W1/W2)", sx, sy, cell); sy += 12f
            c.drawText("• Furniture: Auto-Scaled CAD Blocks", sx, sy, cell)
        }
    }

    private fun drawAllSideElevationsSheet(c: Canvas, project: HouseProject, area: RectF) {
        val gap = 10f
        val cellW = (area.width() - gap) / 2f
        val cellH = (area.height() - gap) / 2f
        val modes = listOf(
            ElevationViewMode.FRONT to Pair(0, 0),
            ElevationViewMode.REAR to Pair(1, 0),
            ElevationViewMode.LEFT to Pair(0, 1),
            ElevationViewMode.RIGHT to Pair(1, 1)
        )
        modes.forEach { (mode, pos) ->
            val left = area.left + pos.first * (cellW + gap)
            val top = area.top + pos.second * (cellH + gap)
            c.save()
            c.translate(left, top)
            c.clipRect(0f, 0f, cellW, cellH)
            SectionElevationRenderer.render(c, project, mode, cellW, cellH, dusk = false, includeFooter = false)
            c.restore()
            c.drawRect(left, top, left + cellW, top + cellH, Paint().apply {
                color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1f
            })
        }
    }

    private fun drawColumnMarkingSheet(c: Canvas, project: HouseProject, area: RectF) {
        val colPlan = ColumnLayoutEngine.resolve(project)
        val planArea = RectF(area.left, area.top, area.right - 224f, area.bottom)
        val pad = 42f
        val scale = min(
            (planArea.width() - pad * 2f) / project.plotW.coerceAtLeast(1f),
            (planArea.height() - pad * 2f) / project.plotL.coerceAtLeast(1f)
        )
        val dw = project.plotW * scale
        val dh = project.plotL * scale
        val ox = planArea.left + (planArea.width() - dw) / 2f
        val oy = planArea.top + (planArea.height() - dh) / 2f

        // Background Architectural Floor Plan (subtle lineweight so columns pop clearly)
        val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1.6f
        }
        c.drawRect(ox, oy, ox + dw, oy + dh, borderP)

        val wallColor = Color.parseColor("#475569")
        val wallFill = Color.parseColor("#E2E8F0")
        val amber = Color.parseColor("#B45309")
        val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B"); textAlign = Paint.Align.CENTER
        }
        for (b in project.blocksForFloor(0)) {
            if (b.type == "column") continue
            ArchitecturalSymbols.drawRoomWallAndDetails(
                canvas = c, b = b, ox = ox, oy = oy, scale = scale, dark = false, isSelected = false,
                showFurniture = false, showDoorsWindows = false,
                wallColorArgb = wallColor, wallFillArgb = wallFill, accentArgb = amber,
                drawRoomWalls = false
            )
        }
        ArchitecturalSymbols.drawUniformWalls(
            canvas = c, project = project, floorIndex = 0,
            ox = ox, oy = oy, scale = scale,
            wallColorArgb = wallColor, wallFillArgb = wallFill
        )
        for (b in project.blocksForFloor(0)) {
            if (b.type == "column") continue
            if (project.showDoorsWindows) {
                ArchitecturalSymbols.drawBlockOpenings(
                    canvas = c, b = b, ox = ox, oy = oy, scale = scale, dark = false,
                    innerWallInches = project.innerWallInches, outerWallInches = project.outerWallInches,
                    plotW = project.plotW, plotL = project.plotL
                )
            }
            if (b.type == "stair") {
                ArchitecturalSymbols.drawStairPlanDetails(
                    canvas = c, b = b,
                    left = ox + b.x * scale, top = oy + b.y * scale,
                    bw = b.w * scale, bh = b.h * scale, scale = scale,
                    wallColorArgb = wallColor, accentArgb = amber
                )
            }
            val lx = ox + (b.x + b.w / 2f) * scale
            val ly = oy + (b.y + b.h / 2f) * scale
            val fz = min(7.5f, max(4.8f, min(b.w, b.h) * scale * 0.14f))
            subP.textSize = fz
            c.drawText(b.label.uppercase().take(12), lx, ly, subP)
        }

        // Overlay RCC Columns, Grid Axes, Grid Bubbles & C1..Cn tags
        ArchitecturalSymbols.drawColumnOverlay(
            canvas = c,
            plan = colPlan,
            ox = ox,
            oy = oy,
            plotW = project.plotW,
            plotL = project.plotL,
            scale = scale,
            dark = false,
            showGrid = true,
            showLabels = true
        )

        drawNorthArrow(c, planArea.right - 22f, planArea.top + 26f, 14f)

        // Dimension labels
        val dimP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A"); textAlign = Paint.Align.CENTER; textSize = 8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        c.drawText(
            "COLUMN MARKING PLAN — ${colPlan.columns.size} RCC COLS (${colPlan.widthIn.toInt()}\"×${colPlan.depthIn.toInt()}\")",
            ox + dw / 2f,
            oy + dh + 22f,
            dimP
        )

        // Right panel: Column Coordinate & Size Schedule Table
        val sx = area.right - 212f
        var sy = area.top + 14f
        val hd = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A"); textSize = 9.0f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val th = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 6.8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cell = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B"); textSize = 6.7f }

        c.drawText("COLUMN MARKING SCHEDULE", sx, sy, hd); sy += 6f
        c.drawRect(sx, sy, area.right - 4f, sy + 15f, Paint().apply { color = Color.parseColor("#B91C1C") })
        c.drawText("COL", sx + 4f, sy + 10.5f, th)
        c.drawText("GRID", sx + 34f, sy + 10.5f, th)
        c.drawText("X (ft)", sx + 74f, sy + 10.5f, th)
        c.drawText("Y (ft)", sx + 114f, sy + 10.5f, th)
        c.drawText("SIZE (in)", sx + 156f, sy + 10.5f, th)
        sy += 15f

        val maxRows = min(colPlan.columns.size, 26)
        for (idx in 0 until maxRows) {
            val col = colPlan.columns[idx]
            if (idx % 2 == 1) c.drawRect(sx, sy, area.right - 4f, sy + 13.5f, Paint().apply { color = Color.parseColor("#FEF2F2") })
            val gxIdx = colPlan.gridX.indices.minByOrNull { kotlin.math.abs(colPlan.gridX[it].coordFt - col.x) } ?: 0
            val gyIdx = colPlan.gridY.indices.minByOrNull { kotlin.math.abs(colPlan.gridY[it].coordFt - col.y) } ?: 0
            val gRef = if (colPlan.gridX.isNotEmpty() && colPlan.gridY.isNotEmpty()) "${'A' + gxIdx}-${gyIdx + 1}" else "-"
            c.drawText(col.label, sx + 4f, sy + 9.5f, Paint(cell).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = Color.parseColor("#B91C1C") })
            c.drawText(gRef, sx + 34f, sy + 9.5f, cell)
            c.drawText(String.format(Locale.US, "%.2f", col.x), sx + 74f, sy + 9.5f, cell)
            c.drawText(String.format(Locale.US, "%.2f", col.y), sx + 114f, sy + 9.5f, cell)
            c.drawText("${col.widthIn.toInt()}×${col.depthIn.toInt()}\"", sx + 156f, sy + 9.5f, cell)
            sy += 13.5f
        }
        if (colPlan.columns.size > maxRows) {
            c.drawText("... +${colPlan.columns.size - maxRows} more columns (see DXF)", sx + 4f, sy + 10f, cell)
            sy += 13f
        }
        sy += 10f
        c.drawText("• All columns snapped to wall junctions", sx, sy, cell); sy += 11f
        c.drawText("• Outer Wall: ${project.outerWallInches}\" | Inner: ${project.innerWallInches}\"", sx, sy, cell); sy += 11f
        c.drawText("• Datum (0,0): Top-Left Plot Corner", sx, sy, cell)
    }

    private fun drawSectionsSheet(c: Canvas, project: HouseProject, area: RectF) {
        val gap = 10f
        val cellW = (area.width() - gap) / 2f
        val cellH = (area.height() - gap) / 2f
        val modes = listOf(
            ElevationViewMode.SECTION_AA to Pair(0, 0),
            ElevationViewMode.SECTION_BB to Pair(1, 0),
            ElevationViewMode.SECTION_CC to Pair(0, 1),
            ElevationViewMode.SECTION_DD to Pair(1, 1)
        )
        modes.forEach { (mode, pos) ->
            val left = area.left + pos.first * (cellW + gap)
            val top = area.top + pos.second * (cellH + gap)
            c.save()
            c.translate(left, top)
            c.clipRect(0f, 0f, cellW, cellH)
            SectionElevationRenderer.render(c, project, mode, cellW, cellH, dusk = false, includeFooter = false)
            c.restore()
            c.drawRect(left, top, left + cellW, top + cellH, Paint().apply {
                color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1f
            })
        }
    }

    private fun draw3DSketchSheet(c: Canvas, project: HouseProject, area: RectF) {
        val cx = area.centerX()
        val cy = area.centerY() + 26f
        val floorH = 10f
        val totalH = project.floors * floorH
        val scale = min(area.width() / ((project.plotW + project.plotL) * 1.15f), area.height() / ((project.plotW + project.plotL) * 0.6f + totalH * 1.25f)) * 0.92f
        val angle = Math.toRadians(30.0)
        val cosA = cos(angle).toFloat()
        val sinA = sin(angle).toFloat()

        fun iso(x: Float, y: Float, z: Float): Pair<Float, Float> {
            val rx = x - project.plotW / 2f
            val rz = z - project.plotL / 2f
            val sx = cx + (rx - rz) * cosA * scale
            val sy = cy + ((rx + rz) * sinA - y) * scale
            return sx to sy
        }

        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1.0f }

        fun drawIsoBox(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, topCol: Int, leftCol: Int, rightCol: Int) {
            fun quad(a: Pair<Float, Float>, b: Pair<Float, Float>, d: Pair<Float, Float>, e: Pair<Float, Float>, col: Int) {
                val p = Path().apply { moveTo(a.first, a.second); lineTo(b.first, b.second); lineTo(d.first, d.second); lineTo(e.first, e.second); close() }
                c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.FILL })
                c.drawPath(p, edge)
            }
            val p000 = iso(x0, y0, z0); val p100 = iso(x1, y0, z0); val p101 = iso(x1, y0, z1); val p001 = iso(x0, y0, z1)
            val p010 = iso(x0, y1, z0); val p110 = iso(x1, y1, z0); val p111 = iso(x1, y1, z1); val p011 = iso(x0, y1, z1)
            quad(p001, p101, p111, p011, leftCol) // front
            quad(p101, p100, p110, p111, rightCol) // right
            quad(p010, p110, p111, p011, topCol) // top
        }

        // Plinth slab
        drawIsoBox(-0.6f, 0f, -0.6f, project.plotW + 0.6f, 2.5f, project.plotL + 0.6f, Color.parseColor("#E2E8F0"), Color.parseColor("#94A3B8"), Color.parseColor("#CBD5E1"))
        val baseY = 2.5f
        for (f in 0 until project.floors) {
            val fy = baseY + f * floorH
            drawIsoBox(0f, fy, 0f, project.plotW, fy + 0.5f, project.plotL, Color.parseColor("#F1F5F9"), Color.parseColor("#64748B"), Color.parseColor("#94A3B8"))
            val wallTop = fy + floorH - 0.5f
            project.blocksForFloor(f).filter { it.type != "gate" }.forEach { b ->
                val isOpen = b.type == "parking" || b.type == "balcony" || b.type == "passage" || b.type == "ots"
                val bh = if (isOpen) fy + 3.1f else wallTop
                val tC = if (f % 2 == 0) Color.WHITE else Color.parseColor("#F1F5F9")
                drawIsoBox(b.x, fy + 0.5f, b.y, b.x + b.w, bh, b.y + b.h, tC, Color.parseColor("#CBD5E1"), Color.parseColor("#E2E8F0"))
            }
        }
        val roofY = baseY + project.floors * floorH
        drawIsoBox(-0.5f, roofY, -0.5f, project.plotW + 0.5f, roofY + 0.6f, project.plotL + 0.5f, Color.parseColor("#F8FAFC"), Color.parseColor("#94A3B8"), Color.parseColor("#CBD5E1"))

        val stair = project.blocksForFloor(0).firstOrNull { it.type == "stair" }
        if (stair != null) {
            drawIsoBox(stair.x, roofY + 0.6f, stair.y, stair.x + stair.w, roofY + 7.6f, stair.y + stair.h, Color.WHITE, Color.parseColor("#CBD5E1"), Color.parseColor("#E2E8F0"))
        }

        c.drawText(
            "3D ISOMETRIC SKETCH — ${formatDimension(project.plotW, project.unit)} × ${formatDimension(project.plotL, project.unit)} (G+${project.floors - 1})",
            area.centerX(), area.top + 16f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textAlign = Paint.Align.CENTER; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        )
        c.drawText(
            "Import matching .obj file into SketchUp for full editable 3D model with door/window cutouts & furniture.",
            area.centerX(), area.bottom - 8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#475569"); textAlign = Paint.Align.CENTER; textSize = 8f }
        )
    }

    private fun drawCentreLineSheet(c: Canvas, project: HouseProject, report: ProjectReport, area: RectF) {
        val colPlan = ColumnLayoutEngine.resolve(project)
        val planArea = RectF(area.left, area.top, area.right - 205f, area.bottom)
        val pad = 42f
        val scale = min((planArea.width() - pad * 2f) / project.plotW, (planArea.height() - pad * 2f) / project.plotL)
        val dw = project.plotW * scale
        val dh = project.plotL * scale
        val ox = planArea.left + (planArea.width() - dw) / 2f
        val oy = planArea.top + (planArea.height() - dh) / 2f

        val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DC2626"); strokeWidth = 0.8f
            pathEffect = DashPathEffect(floatArrayOf(12f, 4f, 2f, 4f), 0f)
        }
        val ftgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0284C7"); style = Paint.Style.STROKE; strokeWidth = 1.0f }
        val pccP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); style = Paint.Style.STROKE; strokeWidth = 0.6f }
        val colP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); style = Paint.Style.FILL }
        val lbl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textAlign = Paint.Align.CENTER; textSize = 7.2f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

        val gxList = colPlan.gridX.map { it.coordFt }.ifEmpty { listOf(0f, project.plotW) }
        val gyList = colPlan.gridY.map { it.coordFt }.ifEmpty { listOf(0f, project.plotL) }

        // Vertical grid lines A, B, C...
        gxList.forEachIndexed { i, xFt ->
            val gx = ox + xFt * scale
            c.drawLine(gx, oy - 24f, gx, oy + dh + 18f, dash)
            c.drawCircle(gx, oy - 30f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DC2626"); style = Paint.Style.STROKE; strokeWidth = 1f })
            c.drawText("${'A' + i}", gx, oy - 27f, lbl)
            if (i < gxList.lastIndex) {
                val nx = ox + gxList[i + 1] * scale
                val span = gxList[i + 1] - xFt
                c.drawText(String.format(Locale.US, "%.1f'", span), (gx + nx) / 2f, oy - 12f, Paint(lbl).apply { color = Color.parseColor("#0369A1") })
            }
        }

        // Horizontal grid lines 1, 2, 3...
        gyList.forEachIndexed { j, yFt ->
            val gy = oy + yFt * scale
            c.drawLine(ox - 24f, gy, ox + dw + 18f, gy, dash)
            c.drawCircle(ox - 30f, gy, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DC2626"); style = Paint.Style.STROKE; strokeWidth = 1f })
            c.drawText("${j + 1}", ox - 30f, gy + 2.8f, lbl)
            if (j < gyList.lastIndex) {
                val ny = oy + gyList[j + 1] * scale
                val span = gyList[j + 1] - yFt
                c.drawText(String.format(Locale.US, "%.1f'", span), ox - 14f, (gy + ny) / 2f + 2f, Paint(lbl).apply { color = Color.parseColor("#0369A1") })
            }
        }

        // Plot boundary light outline
        c.drawRect(ox, oy, ox + dw, oy + dh, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B"); style = Paint.Style.STROKE; strokeWidth = 0.8f
        })

        // Exact ColumnLayoutEngine columns & isolated footings
        val ftgHalf = max(8f, scale * 2.0f)
        val pccHalf = ftgHalf + 2.5f
        colPlan.columns.forEach { col ->
            val gx = ox + col.x * scale
            val gy = oy + col.y * scale
            val cw = max(5.6f, (col.widthIn / 12f) * scale)
            val cd = max(5.6f, (col.depthIn / 12f) * scale)
            val cLeft = (gx - cw / 2f).coerceIn(ox, max(ox, ox + dw - cw))
            val cTop = (gy - cd / 2f).coerceIn(oy, max(oy, oy + dh - cd))
            c.drawRect(gx - pccHalf, gy - pccHalf, gx + pccHalf, gy + pccHalf, pccP)
            c.drawRect(gx - ftgHalf, gy - ftgHalf, gx + ftgHalf, gy + ftgHalf, ftgP)
            c.drawRect(cLeft, cTop, cLeft + cw, cTop + cd, colP)
            c.drawText(col.label, cLeft + cw + 8f, cTop - 1f, Paint(lbl).apply { textSize = 5.8f; color = Color.parseColor("#DC2626") })
        }

        // Side summary notes
        val sx = area.right - 190f
        var sy = area.top + 16f
        val hd = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 9.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val tx = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B"); textSize = 7.6f }
        c.drawText("CENTRE LINE NOTES", sx, sy, hd); sy += 14f
        c.drawText("• Total Columns: ${colPlan.columns.size} Nos", sx, sy, tx); sy += 13f
        c.drawText("• Column Size: ${colPlan.widthIn.toInt()}\" × ${colPlan.depthIn.toInt()}\"", sx, sy, tx); sy += 13f
        c.drawText("• Grid Axes X: ${gxList.size} (${if (gxList.isNotEmpty()) "A–${'A' + gxList.lastIndex}" else "-"})", sx, sy, tx); sy += 13f
        c.drawText("• Grid Axes Y: ${gyList.size} (1–${gyList.size})", sx, sy, tx); sy += 13f
        c.drawText("• Concrete: ${report.structural.concreteGrade} | Steel: ${report.structural.steelGrade}", sx, sy, tx); sy += 13f
        c.drawText("• Assumed SBC: ${report.structural.assumedSbcKnM2} kN/m²", sx, sy, tx); sy += 18f
        c.drawText("IS 456:2000 MEMBER SIZES", sx, sy, hd); sy += 14f
        report.structural.rows.take(5).forEach { r ->
            c.drawText("• ${r.member}: ${r.sizeSpec}", sx, sy, tx); sy += 12f
        }
    }

    private fun drawFoundationDetailsSheet(c: Canvas, project: HouseProject, report: ProjectReport, area: RectF) {
        val sx = area.left + 8f
        var sy = area.top + 18f
        val hd = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 10.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val tx = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B"); textSize = 8f }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1.4f }

        // Footing Cross-Section Diagram
        c.drawText("TYPICAL ISOLATED FOOTING (F1) SECTION", sx, sy, hd)
        val fCx = sx + 120f
        val fBot = sy + 145f
        c.drawRect(fCx - 85f, fBot, fCx + 85f, fBot + 14f, Paint().apply { color = Color.parseColor("#CBD5E1") })
        c.drawRect(fCx - 85f, fBot, fCx + 85f, fBot + 14f, ink)
        val ftgPath = Path().apply {
            moveTo(fCx - 72f, fBot); lineTo(fCx + 72f, fBot); lineTo(fCx + 72f, fBot - 22f)
            lineTo(fCx + 18f, fBot - 48f); lineTo(fCx - 18f, fBot - 48f); lineTo(fCx - 72f, fBot - 22f); close()
        }
        c.drawPath(ftgPath, Paint().apply { color = Color.parseColor("#E2E8F0") })
        c.drawPath(ftgPath, ink)
        c.drawRect(fCx - 16f, sy + 24f, fCx + 16f, fBot - 48f, Paint().apply { color = Color.parseColor("#E2E8F0") })
        c.drawRect(fCx - 16f, sy + 24f, fCx + 16f, fBot - 48f, ink)
        val barP = Paint().apply { color = Color.parseColor("#DC2626"); strokeWidth = 1.8f }
        c.drawLine(fCx - 10f, sy + 26f, fCx - 10f, fBot - 8f, barP)
        c.drawLine(fCx + 10f, sy + 26f, fCx + 10f, fBot - 8f, barP)
        c.drawLine(fCx - 66f, fBot - 8f, fCx + 66f, fBot - 8f, barP)
        c.drawText("PCC 1:4:8 (100mm)", fCx + 92f, fBot + 10f, tx)
        c.drawText("Main Mesh B/W (50mm Cover)", fCx + 92f, fBot - 16f, tx)

        // Typical Column Cross-Section
        val cCx = area.left + 440f
        c.drawText("TYPICAL RCC COLUMN (C1) SECTION", cCx - 95f, sy, hd)
        c.drawRect(cCx - 50f, sy + 30f, cCx + 50f, sy + 140f, Paint().apply { color = Color.parseColor("#F1F5F9") })
        c.drawRect(cCx - 50f, sy + 30f, cCx + 50f, sy + 140f, ink)
        c.drawRect(cCx - 40f, sy + 40f, cCx + 40f, sy + 130f, Paint(ink).apply { color = Color.parseColor("#0284C7") })
        listOf(cCx - 34f to sy + 46f, cCx + 34f to sy + 46f, cCx - 34f to sy + 124f, cCx + 34f to sy + 124f, cCx - 34f to sy + 85f, cCx + 34f to sy + 85f).forEach { (bx, by) ->
            c.drawCircle(bx, by, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DC2626") })
        }
        val colRow = report.structural.rows.firstOrNull()
        c.drawText("${colRow?.sizeSpec ?: "230×300 mm"} | ${colRow?.mainSteel ?: "6#12"}", cCx - 62f, sy + 158f, tx)
        c.drawText("Ties: ${colRow?.tiesOrDist ?: "Ø8 @ 150 c/c"}", cCx - 48f, sy + 172f, tx)

        // Full IS 456:2000 Schedule Table below
        var ty = sy + 204f
        c.drawText("IS 456:2000 STRUCTURAL DESIGN SCHEDULE (CONCRETE: ${report.structural.concreteGrade}, STEEL: ${report.structural.steelGrade})", sx, ty, hd)
        ty += 12f
        val cols = listOf(sx, sx + 140f, sx + 265f, sx + 430f, sx + 575f)
        c.drawRect(sx, ty, area.right - 8f, ty + 18f, Paint().apply { color = Color.parseColor("#0F172A") })
        val th = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        listOf("MEMBER", "SIZE / THICKNESS", "MAIN STEEL", "STIRRUPS / DIST.", "COVER • CLAUSE").forEachIndexed { i, h ->
            c.drawText(h, cols[i] + 4f, ty + 12f, th)
        }
        ty += 18f
        report.structural.rows.forEachIndexed { idx, r ->
            if (idx % 2 == 1) c.drawRect(sx, ty, area.right - 8f, ty + 18f, Paint().apply { color = Color.parseColor("#F1F5F9") })
            c.drawText(r.member, cols[0] + 4f, ty + 12f, tx)
            c.drawText(r.sizeSpec, cols[1] + 4f, ty + 12f, tx)
            c.drawText(r.mainSteel, cols[2] + 4f, ty + 12f, tx)
            c.drawText(r.tiesOrDist, cols[3] + 4f, ty + 12f, tx)
            c.drawText(r.coverAndClause, cols[4] + 4f, ty + 12f, tx)
            ty += 18f
        }
        ty += 16f
        c.drawText("Note: Preliminary residential sizing per IS 456:2000 (LSM) & IS 875. Verify with licensed structural engineer after soil SBC test.", sx, ty, Paint(tx).apply { color = Color.parseColor("#64748B") })
    }

    private fun drawBeamFramingSheet(c: Canvas, project: HouseProject, report: ProjectReport, area: RectF) {
        val colsX = max(2, ceil(project.plotW / 12f + 1f).toInt())
        val colsY = max(2, ceil(project.plotL / 12f + 1f).toInt())
        val hd = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 9.0f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val tx = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B"); textSize = 6.8f }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1.0f }

        // Top-Left: Beam & Slab Framing Plan
        val planArea = RectF(area.left, area.top + 14f, area.left + 265f, area.top + 288f)
        c.drawText("BEAM & SLAB FRAMING PLAN (FB / PB)", area.left + 6f, area.top + 11f, hd)
        c.drawRect(planArea, Paint(ink).apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 0.7f })

        val pad = 22f
        val scale = min((planArea.width() - pad * 2f) / project.plotW, (planArea.height() - pad * 2f) / project.plotL)
        val dw = project.plotW * scale
        val dh = project.plotL * scale
        val ox = planArea.left + (planArea.width() - dw) / 2f
        val oy = planArea.top + (planArea.height() - dh) / 2f
        val bayX = project.plotW / (colsX - 1)
        val bayY = project.plotL / (colsY - 1)

        val beamP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D4ED8"); style = Paint.Style.STROKE; strokeWidth = max(3f, scale * 0.6f) }
        val slabLbl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textAlign = Paint.Align.CENTER; textSize = 6.8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

        for (i in 0 until colsX) {
            val gx = ox + i * bayX * scale
            c.drawLine(gx, oy, gx, oy + dh, beamP)
        }
        for (j in 0 until colsY) {
            val gy = oy + j * bayY * scale
            c.drawLine(ox, gy, ox + dw, gy, beamP)
        }
        var sNo = 1
        for (j in 0 until colsY - 1) {
            for (i in 0 until colsX - 1) {
                val px = ox + (i + 0.5f) * bayX * scale
                val py = oy + (j + 0.5f) * bayY * scale
                c.drawText("S$sNo", px, py, slabLbl)
                c.drawText("2-Way", px, py + 7.5f, Paint(slabLbl).apply { textSize = 5.2f; color = Color.parseColor("#475569") })
                sNo++
            }
        }

        // Top-Right: Beam Longitudinal & Cross Sections for Primary Beam (FB1)
        val secBox = RectF(planArea.right + 12f, area.top + 14f, area.right - 4f, area.top + 288f)
        c.drawText(
            "IS 456:2000 BEAM DETAILING — ${report.structural.concreteGrade} / ${report.structural.steelGrade} (τc,max = ${String.format(Locale.US, "%.1f", report.structural.tauCMaxMpa)} MPa)",
            secBox.left,
            area.top + 11f,
            hd
        )
        c.drawRect(secBox, Paint(ink).apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 0.7f })

        val fb1 = report.structural.beams.firstOrNull { it.id == "FB1" } ?: report.structural.beams.firstOrNull()
        if (fb1 != null) {
            drawPdfBeamSections(c, fb1, secBox, hd, tx, ink)
        }

        // Bottom: Full Beam Design Schedule Table (IS 456 Checked)
        var ty = area.top + 306f
        c.drawText(
            "CHECKED BEAM DESIGN SCHEDULE (IS 456:2000 LSM • MOMENT / SHEAR / DEFLECTION)",
            area.left + 6f,
            ty - 4f,
            hd
        )
        val xCols = listOf(
            area.left + 4f,   // ID
            area.left + 44f,  // Size
            area.left + 110f, // Span
            area.left + 150f, // Mu / Mu,lim
            area.left + 232f, // Vu / τv
            area.left + 322f, // L/d
            area.left + 382f, // Top Steel
            area.left + 488f, // Bottom Steel
            area.left + 566f, // Stirrups
            area.left + 698f  // Status
        )
        c.drawRect(area.left + 4f, ty, area.right - 4f, ty + 16f, Paint().apply { color = Color.parseColor("#0F172A") })
        val th = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 6.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        listOf("ID", "SIZE (mm)", "SPAN", "Mu / Mu,lim", "Vu • τv/τc,max", "L/d ≤ max", "TOP STEEL", "BOT STEEL", "STIRRUPS (2L-Ø8)", "STATUS").forEachIndexed { i, h ->
            c.drawText(h, xCols[i] + 3f, ty + 11f, th)
        }
        ty += 16f
        report.structural.beams.forEachIndexed { idx, bm ->
            if (idx % 2 == 1) c.drawRect(area.left + 4f, ty, area.right - 4f, ty + 17f, Paint().apply { color = Color.parseColor("#F1F5F9") })
            c.drawText(bm.id, xCols[0] + 3f, ty + 11f, Paint(tx).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = Color.parseColor("#1D4ED8") })
            c.drawText("${bm.widthMm}×${bm.depthMm}", xCols[1] + 3f, ty + 11f, tx)
            c.drawText(String.format(Locale.US, "%.1f'", bm.spanFt), xCols[2] + 3f, ty + 11f, tx)
            c.drawText(String.format(Locale.US, "%.1f/%.1f kNm", bm.muKnM, bm.muLimKnM), xCols[3] + 3f, ty + 11f, tx)
            c.drawText(String.format(Locale.US, "%.0fkN • %.2f/%.1f", bm.vuKn, bm.tauV, bm.tauCMax), xCols[4] + 3f, ty + 11f, tx)
            c.drawText(String.format(Locale.US, "%.1f/%.0f", bm.actualSpanToDepth, bm.maxSpanToDepth), xCols[5] + 3f, ty + 11f, tx)
            c.drawText(bm.topSteelLabel, xCols[6] + 3f, ty + 11f, tx)
            c.drawText(bm.botSteelLabel, xCols[7] + 3f, ty + 11f, tx)
            c.drawText(bm.stirrupLabel, xCols[8] + 3f, ty + 11f, tx)
            val statusColor = if (bm.allOk) Color.parseColor("#15803D") else Color.parseColor("#B45309")
            c.drawText(if (bm.allOk) "PASS" else "CHECK", xCols[9] + 3f, ty + 11f, Paint(tx).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = statusColor })
            ty += 17f
        }
        c.drawText(
            "Notes: Clear cover = 25mm (40mm for PB). Provide 135° seismic hooks on all stirrups. Verify final BBS with a licensed structural engineer.",
            area.left + 6f,
            ty + 14f,
            Paint(tx).apply { color = Color.parseColor("#64748B") }
        )
    }

    private fun drawPdfBeamSections(
        c: Canvas,
        bm: BeamDesignCheck,
        box: RectF,
        hd: Paint,
        tx: Paint,
        ink: Paint
    ) {
        // 1) Longitudinal Section (upper half of box)
        val lX0 = box.left + 22f
        val lX1 = box.right - 22f
        val lY0 = box.top + 32f
        val lBeamH = 56f
        val lY1 = lY0 + lBeamH
        val colW = 24f

        c.drawText(
            "LONGITUDINAL SECTION — ${bm.id} (${bm.widthMm}×${bm.depthMm} mm, Span ${String.format(Locale.US, "%.1f", bm.spanFt)}')",
            box.left + 12f,
            box.top + 18f,
            Paint(hd).apply { textSize = 7.6f; color = Color.parseColor("#1D4ED8") }
        )

        // Support Columns
        val colFill = Paint().apply { color = Color.parseColor("#CBD5E1") }
        c.drawRect(lX0, lY0 - 10f, lX0 + colW, lY1 + 22f, colFill)
        c.drawRect(lX0, lY0 - 10f, lX0 + colW, lY1 + 22f, ink)
        c.drawRect(lX1 - colW, lY0 - 10f, lX1, lY1 + 22f, colFill)
        c.drawRect(lX1 - colW, lY0 - 10f, lX1, lY1 + 22f, ink)

        // Beam Concrete Outline
        val beamFill = Paint().apply { color = Color.parseColor("#F1F5F9") }
        c.drawRect(lX0 + colW, lY0, lX1 - colW, lY1, beamFill)
        c.drawRect(lX0 + colW, lY0, lX1 - colW, lY1, ink)

        // Stirrups (tighter spacing in L/4 support zones vs midspan)
        val innerX0 = lX0 + colW
        val innerX1 = lX1 - colW
        val clearSpan = innerX1 - innerX0
        val stirrupP = Paint().apply { color = Color.parseColor("#0284C7"); strokeWidth = 0.8f }
        val qtr = clearSpan * 0.25f
        var sx = innerX0 + 8f
        while (sx < innerX1 - 6f) {
            c.drawLine(sx, lY0 + 6f, sx, lY1 - 6f, stirrupP)
            val inSupportZone = (sx - innerX0) < qtr || (innerX1 - sx) < qtr
            sx += if (inSupportZone) 10f else 18f
        }

        // Top hanger bar & bottom main bar + support extra bars
        val rebarP = Paint().apply { color = Color.parseColor("#DC2626"); strokeWidth = 2.1f }
        val extraP = Paint().apply { color = Color.parseColor("#B45309"); strokeWidth = 2.0f }
        c.drawLine(lX0 + 8f, lY0 + 8f, lX1 - 8f, lY0 + 8f, rebarP)
        c.drawLine(lX0 + 8f, lY1 - 8f, lX1 - 8f, lY1 - 8f, rebarP)
        // L-bends into columns
        c.drawLine(lX0 + 8f, lY0 + 8f, lX0 + 8f, lY0 + 26f, rebarP)
        c.drawLine(lX1 - 8f, lY0 + 8f, lX1 - 8f, lY0 + 26f, rebarP)
        c.drawLine(lX0 + 8f, lY1 - 8f, lX0 + 8f, lY1 - 24f, rebarP)
        c.drawLine(lX1 - 8f, lY1 - 8f, lX1 - 8f, lY1 - 24f, rebarP)
        if (bm.topExtraBars > 0) {
            c.drawLine(lX0 + 10f, lY0 + 15f, innerX0 + clearSpan * 0.30f, lY0 + 15f, extraP)
            c.drawLine(innerX1 - clearSpan * 0.30f, lY0 + 15f, lX1 - 10f, lY0 + 15f, extraP)
        }

        // Labels below longitudinal beam
        val midX = (innerX0 + innerX1) / 2f
        val centTx = Paint(tx).apply { textAlign = Paint.Align.CENTER }
        c.drawText("L/4: @${bm.stirrupSupportMm} c/c", innerX0 + qtr * 0.5f, lY1 + 12f, centTx)
        c.drawText("MIDSPAN: @${bm.stirrupMidMm} c/c", midX, lY1 + 12f, centTx)
        c.drawText("L/4: @${bm.stirrupSupportMm} c/c", innerX1 - qtr * 0.5f, lY1 + 12f, centTx)
        c.drawText("A-A (Support)", innerX0 + 28f, lY0 - 4f, Paint(centTx).apply { color = Color.parseColor("#B45309") })
        c.drawText("B-B (Midspan)", midX, lY0 - 4f, Paint(centTx).apply { color = Color.parseColor("#0284C7") })

        // 2) Cross-Sections A-A (Support) & B-B (Midspan)
        fun drawCrossSec(cx: Float, cy: Float, titleStr: String, showExtraTop: Boolean) {
            val secW = 58f
            val secH = (58f * (bm.depthMm.toFloat() / bm.widthMm.toFloat())).coerceIn(62f, 92f)
            val x0 = cx - secW / 2f
            val y0 = cy - secH / 2f
            c.drawText(titleStr, cx, y0 - 8f, Paint(centTx).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = Color.parseColor("#0F172A") })
            c.drawRect(x0, y0, x0 + secW, y0 + secH, beamFill)
            c.drawRect(x0, y0, x0 + secW, y0 + secH, ink)
            // Stirrup loop with 25mm cover
            val cov = 7f
            c.drawRect(x0 + cov, y0 + cov, x0 + secW - cov, y0 + secH - cov, Paint(ink).apply { color = Color.parseColor("#0284C7"); strokeWidth = 1.4f })
            // Top bars
            val barFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DC2626") }
            val extraFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B45309") }
            val totalTop = if (showExtraTop) bm.topBarCount + bm.topExtraBars else bm.topBarCount
            for (i in 0 until totalTop) {
                val frac = if (totalTop == 1) 0.5f else i.toFloat() / (totalTop - 1)
                val bx = x0 + cov + 4f + frac * (secW - cov * 2f - 8f)
                val p = if (showExtraTop && i >= 1 && i < totalTop - 1) extraFill else barFill
                c.drawCircle(bx, y0 + cov + 4f, 3.2f, p)
            }
            // Bottom bars
            for (i in 0 until bm.botBarCount) {
                val frac = if (bm.botBarCount == 1) 0.5f else i.toFloat() / (bm.botBarCount - 1)
                val bx = x0 + cov + 4f + frac * (secW - cov * 2f - 8f)
                c.drawCircle(bx, y0 + secH - cov - 4f, 3.5f, barFill)
            }
            c.drawText("${bm.widthMm}mm", cx, y0 + secH + 10f, centTx)
            c.drawText("${bm.depthMm}mm", x0 + secW + 17f, cy + 2f, tx)
        }

        val secY = box.top + 194f
        drawCrossSec(box.left + box.width() * 0.25f, secY, "SEC A-A (SUPPORT)", showExtraTop = true)
        drawCrossSec(box.left + box.width() * 0.58f, secY, "SEC B-B (MIDSPAN)", showExtraTop = false)

        // Key check summary callout on far right
        val noteX = box.left + box.width() * 0.76f
        var ny = box.top + 162f
        c.drawText("STEEL & CHECKS", noteX, ny, Paint(hd).apply { textSize = 7.4f }); ny += 12f
        c.drawText(bm.topSteelLabel, noteX, ny, tx); ny += 10f
        c.drawText(bm.botSteelLabel, noteX, ny, tx); ny += 10f
        c.drawText(bm.stirrupLabel, noteX, ny, tx); ny += 12f
        c.drawText("Mu: ${String.format(Locale.US, "%.1f/%.1f", bm.muKnM, bm.muLimKnM)}", noteX, ny, tx); ny += 10f
        c.drawText("τv: ${String.format(Locale.US, "%.2f", bm.tauV)} MPa", noteX, ny, tx); ny += 10f
        c.drawText(
            bm.statusNote,
            noteX,
            ny,
            Paint(tx).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = if (bm.allOk) Color.parseColor("#15803D") else Color.parseColor("#B45309") }
        )
    }

    private fun drawBoqSummarySheet(c: Canvas, project: HouseProject, report: ProjectReport, area: RectF) {
        val sx = area.left + 8f
        var sy = area.top + 18f
        val hd = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 10.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val th = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 7.8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val tx = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B"); textSize = 7.8f }

        c.drawText("RCC STRUCTURAL QUANTITY & STEEL SCHEDULE (BOQ)", sx, sy, hd); sy += 12f
        val cols = listOf(sx, sx + 48f, sx + 195f, sx + 245f, sx + 410f, sx + 485f, sx + 560f, sx + 645f)
        c.drawRect(sx, sy, area.right - 8f, tyEnd(sy), Paint().apply { color = Color.parseColor("#14532D") })
        listOf("ID", "ELEMENT", "NOS", "DIMENSIONS", "CONC (m³)", "kg/m³", "STEEL (kg)", "COST (₹)").forEachIndexed { i, h ->
            c.drawText(h, cols[i] + 4f, sy + 12f, th)
        }
        sy += 18f
        report.structural.sheetRows.forEachIndexed { idx, r ->
            if (idx % 2 == 1) c.drawRect(sx, sy, area.right - 8f, sy + 17f, Paint().apply { color = Color.parseColor("#F0FDF4") })
            c.drawText(r.id, cols[0] + 4f, sy + 12f, tx)
            c.drawText(r.element, cols[1] + 4f, sy + 12f, tx)
            c.drawText("${r.count}", cols[2] + 4f, sy + 12f, tx)
            c.drawText(r.dimensionLabel, cols[3] + 4f, sy + 12f, tx)
            c.drawText(String.format(Locale.US, "%.2f", r.concreteM3), cols[4] + 4f, sy + 12f, tx)
            c.drawText(String.format(Locale.US, "%.0f", r.steelKgPerM3), cols[5] + 4f, sy + 12f, tx)
            c.drawText(String.format(Locale.US, "%.0f", r.steelKg), cols[6] + 4f, sy + 12f, tx)
            c.drawText(String.format(Locale.US, "₹%.0f", r.steelCostRs), cols[7] + 4f, sy + 12f, tx)
            sy += 17f
        }
        c.drawRect(sx, sy, area.right - 8f, sy + 19f, Paint().apply { color = Color.parseColor("#0F172A") })
        val tot = Paint(th).apply { color = Color.parseColor("#FDE047") }
        c.drawText("TOTAL", cols[0] + 4f, sy + 13f, tot)
        c.drawText("ALL RCC MEMBERS", cols[1] + 4f, sy + 13f, tot)
        c.drawText(String.format(Locale.US, "%.2f", report.structural.totalConcreteM3), cols[4] + 4f, sy + 13f, tot)
        c.drawText(String.format(Locale.US, "%.0f", report.structural.totalSteelKg), cols[6] + 4f, sy + 13f, tot)
        c.drawText(String.format(Locale.US, "₹%.0f", report.structural.totalSteelCostRs), cols[7] + 4f, sy + 13f, tot)
        sy += 36f

        c.drawText("MATERIAL & COST SUMMARY (₹ ${project.ratePerSqft}/SQ.FT • ${report.builtUpSqFt.toInt()} SQ.FT)", sx, sy, hd); sy += 16f
        report.materials.forEach { m ->
            c.drawText("• ${m.name}: ${m.quantity}", sx + 6f, sy, tx); sy += 13f
        }
        sy += 8f
        c.drawText(String.format(Locale.US, "ESTIMATED TOTAL PROJECT COST: ₹ %.2f LAKHS", report.totalCostLakhs), sx, sy, Paint(hd).apply { color = Color.parseColor("#B45309") })
    }

    private fun tyEnd(y: Float) = y + 18f

    private fun drawNorthArrow(c: Canvas, cx: Float, cy: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1.2f }
        c.drawCircle(cx, cy, r, p)
        val arrow = Path().apply { moveTo(cx, cy - r + 2f); lineTo(cx - r * 0.45f, cy + r * 0.55f); lineTo(cx, cy + r * 0.25f); lineTo(cx + r * 0.45f, cy + r * 0.55f); close() }
        c.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") })
        c.drawText("N", cx, cy - r - 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DC2626"); textAlign = Paint.Align.CENTER; textSize = 8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) })
    }
}
