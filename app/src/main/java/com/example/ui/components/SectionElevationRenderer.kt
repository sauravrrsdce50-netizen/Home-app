package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.ColumnLayoutEngine
import com.example.model.ElevationViewMode
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.formatDimension
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Shared architectural renderer for all 4 exterior elevations (Front, Rear, Left, Right)
 * and true structural building sections (Section A-A Longitudinal, Section B-B Cross).
 * Reused identically by [com.example.ui.screens.ElevationScreen], PNG export, and PDF drawing sheets.
 */
object SectionElevationRenderer {

    fun selectSideBlocks(project: HouseProject, floorIndex: Int, mode: ElevationViewMode): List<RoomBlock> {
        val list = project.blocksForFloor(floorIndex).filter { it.type != "gate" && it.type != "column" }
        if (list.isEmpty()) return emptyList()
        return when (mode) {
            ElevationViewMode.FRONT -> {
                val hit = list.filter { it.y + it.h >= project.plotL - 3.5f }
                if (hit.isNotEmpty()) hit.sortedBy { it.x }
                else {
                    val m = list.maxOf { it.y + it.h }
                    list.filter { it.y + it.h >= m - 6f }.sortedBy { it.x }
                }
            }
            ElevationViewMode.REAR -> {
                val hit = list.filter { it.y <= 3.5f }
                if (hit.isNotEmpty()) hit.sortedBy { it.x }
                else {
                    val m = list.minOf { it.y }
                    list.filter { it.y <= m + 6f }.sortedBy { it.x }
                }
            }
            ElevationViewMode.LEFT -> {
                val hit = list.filter { it.x <= 3.5f }
                if (hit.isNotEmpty()) hit.sortedBy { it.y }
                else {
                    val m = list.minOf { it.x }
                    list.filter { it.x <= m + 6f }.sortedBy { it.y }
                }
            }
            ElevationViewMode.RIGHT -> {
                val hit = list.filter { it.x + it.w >= project.plotW - 3.5f }
                if (hit.isNotEmpty()) hit.sortedBy { it.y }
                else {
                    val m = list.maxOf { it.x + it.w }
                    list.filter { it.x + it.w >= m - 6f }.sortedBy { it.y }
                }
            }
            else -> list
        }
    }

    fun render(
        canvas: Canvas,
        project: HouseProject,
        mode: ElevationViewMode,
        width: Float,
        height: Float,
        dusk: Boolean = project.elevDusk,
        includeFooter: Boolean = true,
        logo: Bitmap? = null
    ) {
        val footerH = if (includeFooter) max(34f, height * 0.08f) else 0f
        val drawH = height - footerH
        if (mode == ElevationViewMode.SECTION_AA ||
            mode == ElevationViewMode.SECTION_BB ||
            mode == ElevationViewMode.SECTION_CC ||
            mode == ElevationViewMode.SECTION_DD
        ) {
            renderSection(canvas, project, mode, width, drawH, dusk)
        } else {
            renderSideElevation(canvas, project, mode, width, drawH, dusk)
        }
        if (includeFooter) {
            ArchitecturalSymbols.drawOfficeFooterStrip(canvas, project, width, height, footerH, dark = dusk, logo = logo)
        }
    }

    private fun renderSideElevation(
        canvas: Canvas,
        project: HouseProject,
        mode: ElevationViewMode,
        w: Float,
        h: Float,
        dusk: Boolean
    ) {
        val pal = project.elevPalette
        val isFrontRear = mode == ElevationViewMode.FRONT || mode == ElevationViewMode.REAR
        val spanFt = max(4f, if (isFrontRear) project.plotW else project.plotL)

        // Sky
        val sky = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                if (dusk) intArrayOf(Color.parseColor("#071026"), Color.parseColor("#142B4F"), Color.parseColor("#28436A"))
                else intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#7DD3FC"), Color.parseColor("#E0F2FE")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, sky)

        // Moon / Sun
        val orb = Paint(Paint.ANTI_ALIAS_FLAG)
        if (dusk) {
            orb.color = Color.argb(55, 253, 230, 138)
            canvas.drawCircle(w * 0.14f, h * 0.21f, w * 0.05f, orb)
            orb.color = Color.parseColor("#FEF3C7")
            canvas.drawCircle(w * 0.14f, h * 0.21f, w * 0.02f, orb)
        } else {
            orb.color = Color.argb(70, 254, 240, 138)
            canvas.drawCircle(w * 0.85f, h * 0.19f, w * 0.075f, orb)
            orb.color = Color.parseColor("#FEF9C3")
            canvas.drawCircle(w * 0.85f, h * 0.19f, w * 0.03f, orb)
        }

        // Ground & Road
        val groundY = h * 0.80f
        val curbH = h * 0.025f
        canvas.drawRect(0f, groundY, w, groundY + curbH, Paint().apply {
            color = if (dusk) Color.parseColor("#152033") else Color.parseColor("#94A3B8")
        })
        canvas.drawRect(0f, groundY + curbH, w, h, Paint().apply {
            color = if (dusk) Color.parseColor("#1E293B") else Color.parseColor("#475569")
        })
        val dash = Paint().apply {
            color = Color.argb(180, 251, 191, 36)
            strokeWidth = max(2f, h * 0.005f)
            pathEffect = DashPathEffect(floatArrayOf(22f, 16f), 0f)
        }
        canvas.drawLine(0f, groundY + curbH + (h - groundY - curbH) * 0.52f, w, groundY + curbH + (h - groundY - curbH) * 0.52f, dash)

        // Building envelope
        val maxW = w * 0.68f
        val bx = w * 0.12f
        val plinthH = h * 0.044f
        val floorBaseY = groundY - plinthH
        val fH = min(h * 0.21f, (h * 0.49f) / project.floors)
        val scaleX = maxW / spanFt

        val trim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.trimHex.toInt() }
        val trimStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.trimHex.toInt(); style = Paint.Style.STROKE; strokeWidth = max(1.5f, w * 0.002f)
        }
        val darkP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        val ledP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047") }
        val ledGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(66, 251, 191, 36) }
        val shrubD = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dusk) Color.parseColor("#14532D") else Color.parseColor("#16A34A") }
        val shrubL = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dusk) Color.parseColor("#166534") else Color.parseColor("#22C55E") }

        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = if (dusk) Color.WHITE else Color.parseColor("#0F172A")
            textSize = (w * 0.023f).coerceIn(13f, 28f)
        }
        val dimP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = if (dusk) Color.parseColor("#93C5FD") else Color.parseColor("#0F172A")
            textSize = (w * 0.015f).coerceIn(9f, 18f)
        }

        // Landscaping shrubs
        listOf(bx - w * 0.04f, bx + maxW + w * 0.015f).forEach { sx ->
            canvas.drawCircle(sx + w * 0.012f, groundY - w * 0.014f, w * 0.022f, shrubD)
            canvas.drawCircle(sx + w * 0.002f, groundY - w * 0.010f, w * 0.015f, shrubL)
        }

        // Plinth (+2'-6")
        canvas.drawRect(bx - 6f, floorBaseY, bx + maxW + 6f, groundY, Paint().apply {
            color = if (dusk) Color.parseColor("#334155") else Color.parseColor("#64748B")
        })
        canvas.drawRect(bx - 9f, floorBaseY, bx + maxW + 9f, floorBaseY + 5f, trim)

        var mumty: RoomBlock? = project.blocksForFloor(0).firstOrNull { it.type == "stair" }
        for (f in 0 until project.floors) {
            val y = floorBaseY - (f + 1) * fH
            val wall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (if (f % 2 == 0) pal.wallHex else pal.wallDarkHex).toInt()
            }
            canvas.drawRect(bx, y, bx + maxW, y + fH, wall)
            canvas.drawRect(bx, y, bx + maxW, y + fH, trimStroke)

            // Chajja slab overhang & dusk LED
            canvas.drawRect(bx - 10f, y - 2f, bx + maxW + 10f, y + max(7f, fH * 0.08f), trim)
            if (dusk) {
                canvas.drawRect(bx - 10f, y + 6f, bx + maxW + 10f, y + 16f, ledGlow)
                canvas.drawRect(bx - 8f, y + 7f, bx + maxW + 8f, y + 11f, ledP)
            }

            val sideBlocks = selectSideBlocks(project, f, mode)
            for (b in sideBlocks) {
                val posFt = if (isFrontRear) b.x else b.y
                val lenFt = if (isFrontRear) b.w else b.h
                val rx = bx + posFt * scaleX
                val rw = max(18f, lenFt * scaleX)
                if (b.type == "stair") mumty = b

                when (b.type) {
                    "parking" -> {
                        canvas.drawRect(rx + 4f, y + fH * 0.14f, rx + rw - 4f, y + fH, Paint().apply {
                            color = if (dusk) Color.parseColor("#0F172A") else Color.parseColor("#334155")
                        })
                        val lp = Paint(titleP).apply { textSize = (rw * 0.11f).coerceIn(8f, 18f); color = Color.parseColor("#CBD5E1") }
                        canvas.drawText("PARKING", rx + rw / 2f, y + fH * 0.62f, lp)
                    }
                    "shop" -> {
                        val fh2 = fH * 0.22f
                        canvas.drawRect(rx + 4f, y + 10f, rx + rw - 4f, y + 10f + fh2, Paint().apply { color = Color.parseColor("#1E3A8A") })
                        canvas.drawRect(rx + 6f, y + 12f + fh2, rx + rw - 6f, y + fH, Paint().apply { color = Color.parseColor("#64748B") })
                    }
                    "balcony" -> {
                        val railH = fH * 0.36f
                        val rt = y + fH - railH
                        canvas.drawRect(rx + 4f, y + 10f, rx + rw - 4f, y + fH, Paint().apply { color = Color.argb(65, 30, 41, 59) })
                        canvas.drawRect(rx + 4f, rt, rx + rw - 4f, y + fH - 2f, Paint().apply { color = Color.argb(140, 125, 211, 252) })
                        canvas.drawLine(rx + 2f, rt, rx + rw - 2f, rt, Paint().apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 2.5f })
                    }
                    "passage" -> {
                        val px = rx + 5f
                        val pw = max(12f, rw - 10f)
                        canvas.drawRect(px, y + fH * 0.15f, px + pw, y + fH, Paint().apply { color = Color.parseColor("#134E4A") })
                        canvas.drawRect(px, y + fH * 0.15f, px + pw, y + fH * 0.22f, Paint().apply { color = Color.parseColor("#14B8A6") })
                    }
                    "stair" -> {
                        val sx = rx + 6f
                        val sw = max(14f, rw - 12f)
                        val sh = fH * 0.78f
                        canvas.drawRect(sx, y + fH * 0.14f, sx + sw, y + fH * 0.14f + sh, Paint().apply {
                            color = if (dusk) Color.parseColor("#0C4A6E") else Color.parseColor("#38BDF8")
                        })
                        if (dusk) canvas.drawRect(sx + sw / 2f - 2f, y + fH * 0.14f, sx + sw / 2f + 2f, y + fH * 0.14f + sh, ledP)
                        val mul = Paint().apply { color = Color.WHITE; strokeWidth = 1.6f }
                        canvas.drawLine(sx + sw / 2f, y + fH * 0.14f, sx + sw / 2f, y + fH * 0.14f + sh, mul)
                        canvas.drawRect(sx, y + fH * 0.14f, sx + sw, y + fH * 0.14f + sh, Paint().apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.6f })
                    }
                    else -> {
                        // Window scaled to room's windowWidthFt
                        val ww = min(rw * 0.58f, max(18f, b.windowWidthFt * scaleX))
                        val wh = if (b.type == "bath") fH * 0.28f else fH * 0.46f
                        val wx = rx + (rw - ww) / 2f
                        val wy = if (b.type == "bath") y + fH * 0.20f else y + fH * 0.26f
                        canvas.drawRect(wx - 4f, wy - 4f, wx + ww + 4f, wy, trim)
                        canvas.drawRoundRect(RectF(wx, wy, wx + ww, wy + wh), 3f, 3f, Paint().apply {
                            color = if (dusk) Color.argb(205, 245, 158, 11) else Color.argb(225, 56, 189, 248)
                        })
                        val fr = Paint().apply { color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 1.8f }
                        canvas.drawLine(wx + ww / 2f, wy, wx + ww / 2f, wy + wh, fr)
                        canvas.drawLine(wx, wy + wh * 0.5f, wx + ww, wy + wh * 0.5f, fr)
                        canvas.drawRoundRect(RectF(wx, wy, wx + ww, wy + wh), 3f, 3f, fr)
                        canvas.drawRect(wx - 4f, wy + wh, wx + ww + 4f, wy + wh + 4f, trim)
                    }
                }
            }

            // Floor height label on right
            val fLbl = if (f == 0) "GF +10'-0\"" else "F$f +${(f + 1) * 10}'-0\""
            canvas.drawText(fLbl, bx + maxW + 18f, y + fH * 0.55f, dimP)
            canvas.drawLine(bx + maxW + 6f, y, bx + maxW + 15f, y, Paint().apply {
                color = if (dusk) Color.parseColor("#38BDF8") else Color.parseColor("#0F172A"); strokeWidth = 1.4f
            })
        }

        // Main gate on FRONT elevation only
        if (mode == ElevationViewMode.FRONT) {
            val gateBlock = project.blocksForFloor(0).firstOrNull { it.type == "gate" }
            val gw = if (gateBlock != null) max(30f, gateBlock.w * scaleX) else maxW * 0.34f
            val gx = if (gateBlock != null) bx + gateBlock.x * scaleX else bx + (maxW - gw) / 2f
            val gh = plinthH + fH * 0.34f
            val gt = groundY - gh
            canvas.drawRect(gx - 8f, gt - 4f, gx, groundY, trim)
            canvas.drawRect(gx + gw, gt - 4f, gx + gw + 8f, groundY, trim)
            canvas.drawRect(gx, gt, gx + gw, groundY, Paint().apply { color = Color.argb(220, 15, 23, 42) })
            val bar = Paint().apply { color = Color.parseColor("#FBBF24"); strokeWidth = 1.6f }
            val bars = max(4, (gw / 10f).toInt())
            for (i in 1 until bars) {
                val lx = gx + (gw / bars) * i
                canvas.drawLine(lx, gt + 3f, lx, groundY, bar)
            }
        }

        // Roof parapet + mumty + overhead tank
        val topY = floorBaseY - project.floors * fH
        val paraH = h * 0.042f
        canvas.drawRect(bx - 10f, topY - paraH, bx + maxW + 10f, topY, trim)
        canvas.drawRect(bx + 8f, topY - paraH * 0.65f, bx + maxW - 8f, topY - paraH * 0.22f, Paint().apply { color = Color.argb(136, 56, 189, 248) })

        val mPos = if (mumty != null) (if (isFrontRear) mumty.x else mumty.y) else spanFt * 0.66f
        val mLen = if (mumty != null) (if (isFrontRear) mumty.w else mumty.h) else spanFt * 0.26f
        val mx = (bx + mPos * scaleX).coerceIn(bx, bx + maxW - 32f)
        val mw = (mLen * scaleX).coerceIn(32f, maxW * 0.42f)
        val mh = min(h * 0.11f, fH * 0.68f)
        val mTop = topY - paraH - mh
        canvas.drawRect(mx, mTop, mx + mw, mTop + mh, Paint().apply { color = pal.wallDarkHex.toInt() })
        canvas.drawRect(mx - 5f, mTop - 5f, mx + mw + 5f, mTop + 2f, trim)
        canvas.drawRect(mx + mw * 0.25f, mTop + mh * 0.25f, mx + mw * 0.75f, mTop + mh * 0.62f, Paint().apply {
            color = if (dusk) Color.argb(190, 253, 230, 138) else Color.argb(215, 56, 189, 248)
        })
        val tankW = min(mw * 0.56f, w * 0.045f)
        val tankH = mh * 0.40f
        canvas.drawRoundRect(RectF(mx + (mw - tankW) / 2f, mTop - 5f - tankH, mx + (mw + tankW) / 2f, mTop - 5f), 4f, 4f, darkP)

        // Vertical levels spine
        canvas.drawText("PL +2'-6\"", bx + maxW + 18f, floorBaseY + 4f, dimP)
        canvas.drawText("GL ±0'-0\"", bx + maxW + 18f, groundY + 4f, dimP)
        canvas.drawText("PARAPET", bx + maxW + 18f, topY - paraH + 4f, dimP)

        // Bottom width dimension bar
        val dimY = groundY + curbH + h * 0.06f
        val barP = Paint().apply { color = Color.parseColor("#FBBF24"); strokeWidth = 2f }
        canvas.drawLine(bx, dimY, bx + maxW, dimY, barP)
        canvas.drawLine(bx, dimY - 6f, bx, dimY + 6f, barP)
        canvas.drawLine(bx + maxW, dimY - 6f, bx + maxW, dimY + 6f, barP)
        val sideDimLabel = if (isFrontRear) "WIDTH" else "DEPTH"
        canvas.drawText(
            "$sideDimLabel: ${formatDimension(spanFt, project.unit)}  (${mode.label.uppercase()} VIEW)",
            bx + maxW / 2f,
            dimY - 6f,
            Paint(titleP).apply { color = Color.parseColor("#FEF08A"); textSize = (w * 0.018f).coerceIn(10f, 20f) }
        )

        // Header
        canvas.drawText(
            "AURA DESIGN — ${mode.label.uppercase()} ELEVATION (G+${project.floors - 1} • ${project.facing.uppercase()} FACING)",
            w / 2f,
            h * 0.078f,
            titleP
        )
    }

    private fun renderSection(
        canvas: Canvas,
        project: HouseProject,
        mode: ElevationViewMode,
        w: Float,
        h: Float,
        dusk: Boolean
    ) {
        val isLong = mode == ElevationViewMode.SECTION_AA || mode == ElevationViewMode.SECTION_CC
        val mirrored = mode == ElevationViewMode.SECTION_CC || mode == ElevationViewMode.SECTION_DD
        val spanFt = max(4f, if (isLong) project.plotL else project.plotW)
        val cutCoord = if (isLong) project.plotW / 2f else project.plotL / 2f
        val colPlan = ColumnLayoutEngine.resolve(project)
        val rawAxes = (if (isLong) colPlan.gridY else colPlan.gridX).map { it.coordFt }
        val axesFt = if (rawAxes.isNotEmpty()) rawAxes else {
            val n = max(2, ceil(spanFt / 12f).toInt())
            (0..n).map { (spanFt / n) * it }
        }

        val bgColor = if (dusk) Color.parseColor("#0A162B") else Color.parseColor("#FFFFFF")
        val inkColor = if (dusk) Color.parseColor("#E2E8F0") else Color.parseColor("#0F172A")
        val gridCol = if (dusk) Color.argb(36, 56, 189, 248) else Color.argb(26, 15, 23, 42)
        val rccFill = if (dusk) Color.parseColor("#475569") else Color.parseColor("#64748B")
        val wallHatchCol = if (dusk) Color.parseColor("#F59E0B") else Color.parseColor("#B91C1C")
        val soilCol = if (dusk) Color.parseColor("#292524") else Color.parseColor("#E7E5E4")
        val plinthFill = if (dusk) Color.parseColor("#1E293B") else Color.parseColor("#CBD5E1")
        val accentCol = if (dusk) Color.parseColor("#38BDF8") else Color.parseColor("#0284C7")

        canvas.drawColor(bgColor)

        val maxW = w * 0.68f
        val bx = w * 0.12f
        val scaleX = maxW / spanFt
        val groundY = h * 0.72f
        val fdnH = h * 0.13f
        val plinthH = h * 0.045f
        val floorBaseY = groundY - plinthH
        val fH = min(h * 0.18f, (h * 0.44f) / project.floors)
        val slabT = max(6f, fH * 0.06f)
        val beamH = max(8f, fH * 0.11f)

        // Subtle drafting grid
        val gridP = Paint().apply { color = gridCol; strokeWidth = 1f }
        var gx = bx
        while (gx <= bx + maxW) {
            canvas.drawLine(gx, h * 0.10f, gx, groundY + fdnH, gridP)
            gx += maxW / 8f
        }

        // Earth / Sub-soil below GL
        canvas.drawRect(0f, groundY, w, h, Paint().apply { color = soilCol })
        // Earth diagonal hatching ticks
        val soilHatch = Paint().apply { color = Color.argb(60, 120, 113, 108); strokeWidth = 1.2f }
        var hx = 10f
        while (hx < w) {
            canvas.drawLine(hx, groundY + 4f, hx - 12f, groundY + 20f, soilHatch)
            canvas.drawLine(hx + 6f, groundY + 28f, hx - 6f, groundY + 44f, soilHatch)
            hx += 32f
        }

        // Plinth filling zone
        canvas.drawRect(bx, floorBaseY, bx + maxW, groundY, Paint().apply { color = plinthFill })

        val rccPaint = Paint().apply { color = rccFill; style = Paint.Style.FILL }
        val outlineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkColor; style = Paint.Style.STROKE; strokeWidth = 1.8f }
        val hatchP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = wallHatchCol; strokeWidth = 1.4f }

        // Columns + Isolated Footings + PCC bed aligned on ColumnLayoutEngine grid axes
        val colW = max(7f, (colPlan.widthIn / 12f) * scaleX)
        val ftgW = max(22f, scaleX * 4.2f)
        val ftgH = fdnH * 0.34f
        val pccH = max(4f, fdnH * 0.10f)
        val ftgBotY = groundY + fdnH

        axesFt.forEachIndexed { i, posFt ->
            val mappedFt = if (mirrored) spanFt - posFt else posFt
            val cx = bx + mappedFt * scaleX
            // PCC 1:4:8 bed
            canvas.drawRect(cx - ftgW * 0.56f, ftgBotY, cx + ftgW * 0.56f, ftgBotY + pccH, Paint().apply {
                color = if (dusk) Color.parseColor("#334155") else Color.parseColor("#94A3B8")
            })
            // Footing trapezoidal step
            val ftgPath = Path().apply {
                moveTo(cx - ftgW / 2f, ftgBotY)
                lineTo(cx + ftgW / 2f, ftgBotY)
                lineTo(cx + ftgW / 2f, ftgBotY - ftgH * 0.45f)
                lineTo(cx + colW / 2f + 2f, ftgBotY - ftgH)
                lineTo(cx - colW / 2f - 2f, ftgBotY - ftgH)
                lineTo(cx - ftgW / 2f, ftgBotY - ftgH * 0.45f)
                close()
            }
            canvas.drawPath(ftgPath, rccPaint)
            canvas.drawPath(ftgPath, outlineP)

            // Column shaft up to terrace
            val colTopY = floorBaseY - project.floors * fH
            canvas.drawRect(cx - colW / 2f, colTopY, cx + colW / 2f, ftgBotY - ftgH, rccPaint)
            canvas.drawRect(cx - colW / 2f, colTopY, cx + colW / 2f, ftgBotY - ftgH, outlineP)

            // Grid bubble above roof
            val bY = colTopY - h * 0.095f
            canvas.drawCircle(cx, bY, max(9f, w * 0.013f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentCol; style = Paint.Style.STROKE; strokeWidth = 1.6f })
            val gLabel = if (isLong) "${i + 1}" else "${('A' + i)}"
            val gText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentCol; textAlign = Paint.Align.CENTER; textSize = max(9f, w * 0.012f); typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(gLabel, cx, bY + gText.textSize * 0.35f, gText)
        }

        // Plinth beam (PB)
        canvas.drawRect(bx - 4f, floorBaseY, bx + maxW + 4f, floorBaseY + beamH * 0.85f, rccPaint)
        canvas.drawRect(bx - 4f, floorBaseY, bx + maxW + 4f, floorBaseY + beamH * 0.85f, outlineP)

        val lblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor; textAlign = Paint.Align.CENTER; textSize = (w * 0.015f).coerceIn(9f, 16f); typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dimP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentCol; textAlign = Paint.Align.LEFT; textSize = (w * 0.014f).coerceIn(8f, 14f); typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        fun drawHatchedCutWall(x0: Float, y0: Float, x1: Float, y1: Float) {
            canvas.drawRect(x0, y0, x1, y1, Paint().apply {
                color = if (dusk) Color.parseColor("#78350F") else Color.parseColor("#FEE2E2")
            })
            var yy = y0
            while (yy < y1) {
                canvas.drawLine(x0, yy, x1, min(y1, yy + (x1 - x0)), hatchP)
                yy += max(6f, (x1 - x0) * 1.1f)
            }
            canvas.drawRect(x0, y0, x1, y1, outlineP)
        }

        // Draw each floor's sliced rooms, walls, slabs, floor beams, stair flights
        var mumtySpan: Pair<Float, Float>? = null
        for (f in 0 until project.floors) {
            val yFloor = floorBaseY - f * fH
            val yCeil = yFloor - fH

            // Room cuts intersecting the section plane
            val blocks = project.blocksForFloor(f)
            val intersected = blocks.filter { b ->
                b.type != "gate" && b.type != "column" &&
                    if (isLong) (cutCoord in (b.x - 0.5f)..(b.x + b.w + 0.5f))
                    else (cutCoord in (b.y - 0.5f)..(b.y + b.h + 0.5f))
            }
            val displayBlocks = if (intersected.isNotEmpty()) intersected else blocks.filter { it.type != "gate" && it.type != "column" }

            for (b in displayBlocks) {
                val startRaw = if (isLong) b.y else b.x
                val lenFt = if (isLong) b.h else b.w
                val startFt = if (mirrored) spanFt - (startRaw + lenFt) else startRaw
                val rx0 = bx + startFt * scaleX
                val rx1 = rx0 + lenFt * scaleX
                val wtPx = max(4f, (if (b.wallThickness > 0.05f) b.wallThickness else project.outerWallInches / 12f) * scaleX)

                // Subtle interior room tint
                val baseC = b.colorHex.toInt()
                canvas.drawRect(rx0, yCeil + slabT, rx1, yFloor, Paint().apply {
                    color = Color.argb(if (dusk) 36 else 22, Color.red(baseC), Color.green(baseC), Color.blue(baseC))
                })

                if (b.type == "stair") {
                    mumtySpan = rx0 to rx1
                    // Draw stepped stair flight profile in section
                    val steps = 10
                    val stepW = (rx1 - rx0) / steps
                    val stepH = fH / steps
                    val stairPath = Path().apply {
                        moveTo(rx0, yFloor)
                        for (s in 0 until steps) {
                            lineTo(rx0 + s * stepW, yFloor - (s + 1) * stepH)
                            lineTo(rx0 + (s + 1) * stepW, yFloor - (s + 1) * stepH)
                        }
                        lineTo(rx1, yCeil + slabT + stepH * 0.6f)
                        lineTo(rx0 + stepW * 0.4f, yFloor)
                        close()
                    }
                    canvas.drawPath(stairPath, rccPaint)
                    canvas.drawPath(stairPath, outlineP)
                } else if (b.type != "parking" && b.type != "passage" && b.type != "ots") {
                    // Cut brick walls on both sides with exact custom wall thickness
                    drawHatchedCutWall(rx0, yCeil + slabT, rx0 + wtPx, yFloor)
                    drawHatchedCutWall(rx1 - wtPx, yCeil + slabT, rx1, yFloor)
                    // Doorway / window elevation cue inside room matching doorOffsetRatio
                    if (project.showDoorsWindows && rx1 - rx0 > wtPx * 4f) {
                        val doorH = fH * 0.68f
                        val dw = min((rx1 - rx0) * 0.25f, scaleX * b.doorWidthFt)
                        val off = b.doorOffsetRatio.coerceIn(0.12f, 0.88f)
                        val dx = rx0 + ((rx1 - rx0 - dw) * off).coerceIn(wtPx, max(wtPx, rx1 - rx0 - dw - wtPx))
                        canvas.drawRect(dx, yFloor - doorH, dx + dw, yFloor, Paint().apply {
                            color = if (dusk) Color.argb(60, 245, 158, 11) else Color.argb(40, 180, 83, 9)
                        })
                        canvas.drawRect(dx, yFloor - doorH, dx + dw, yFloor, Paint().apply {
                            color = Color.parseColor("#F59E0B"); style = Paint.Style.STROKE; strokeWidth = 1.4f
                        })
                    }
                }

                // Room label & height
                if (rx1 - rx0 > 32f) {
                    canvas.drawText(b.label.uppercase(), (rx0 + rx1) / 2f, (yCeil + yFloor) / 2f - 4f, lblP)
                    canvas.drawText(
                        "${formatDimension(lenFt, project.unit)} × 10'",
                        (rx0 + rx1) / 2f,
                        (yCeil + yFloor) / 2f + lblP.textSize,
                        Paint(lblP).apply { textSize = lblP.textSize * 0.8f; color = accentCol }
                    )
                }
            }

            // Cut RCC Floor Slab + projecting Floor Beams (FB) at exact column axes
            canvas.drawRect(bx - 12f, yCeil, bx + maxW + 12f, yCeil + slabT, rccPaint)
            canvas.drawRect(bx - 12f, yCeil, bx + maxW + 12f, yCeil + slabT, outlineP)
            axesFt.forEach { posFt ->
                val mappedFt = if (mirrored) spanFt - posFt else posFt
                val cx = bx + mappedFt * scaleX
                canvas.drawRect(cx - colW / 2f, yCeil + slabT, cx + colW / 2f, yCeil + beamH, rccPaint)
                canvas.drawRect(cx - colW / 2f, yCeil + slabT, cx + colW / 2f, yCeil + beamH, outlineP)
            }

            val flLbl = if (f == 0) "GF +10'-0\"" else "F$f +${(f + 1) * 10}'-0\""
            canvas.drawText(flLbl, bx + maxW + 18f, yCeil + slabT + 4f, dimP)
        }

        // Roof Parapet Walls (3'-0")
        val roofY = floorBaseY - project.floors * fH
        val paraH = h * 0.042f
        val pt = max(5f, (project.outerWallInches / 12f) * scaleX)
        drawHatchedCutWall(bx, roofY - paraH, bx + pt, roofY)
        drawHatchedCutWall(bx + maxW - pt, roofY - paraH, bx + maxW, roofY)

        // Mumty tower + overhead tank
        if (mumtySpan != null) {
            val (mx0, mx1) = mumtySpan
            val mh = min(h * 0.10f, fH * 0.72f)
            drawHatchedCutWall(mx0, roofY - mh, mx0 + pt, roofY)
            drawHatchedCutWall(mx1 - pt, roofY - mh, mx1, roofY)
            canvas.drawRect(mx0 - 5f, roofY - mh - slabT, mx1 + 5f, roofY - mh, rccPaint)
            canvas.drawRect(mx0 - 5f, roofY - mh - slabT, mx1 + 5f, roofY - mh, outlineP)
            val tw = min((mx1 - mx0) * 0.55f, 38f)
            val tx = (mx0 + mx1 - tw) / 2f
            canvas.drawRoundRect(RectF(tx, roofY - mh - slabT - mh * 0.45f, tx + tw, roofY - mh - slabT), 4f, 4f, Paint().apply {
                color = if (dusk) Color.parseColor("#38BDF8") else Color.parseColor("#0F172A")
            })
        }

        // Ground & Level Lines
        val glP = Paint().apply { color = Color.parseColor("#F59E0B"); strokeWidth = 2.2f }
        canvas.drawLine(bx - 24f, groundY, bx + maxW + 14f, groundY, glP)
        canvas.drawText("GL ±0'-0\"", bx + maxW + 18f, groundY + 4f, dimP)
        canvas.drawText("PL +2'-6\"", bx + maxW + 18f, floorBaseY + 4f, dimP)
        canvas.drawText("FDN -5'-0\"", bx + maxW + 18f, ftgBotY + 4f, dimP)
        canvas.drawText("PARAPET", bx + maxW + 18f, roofY - paraH + 4f, dimP)

        // Header Banner
        val secName = when (mode) {
            ElevationViewMode.SECTION_AA -> "SECTION A-A (LONG. FRONT→BACK)"
            ElevationViewMode.SECTION_BB -> "SECTION B-B (CROSS LEFT→RIGHT)"
            ElevationViewMode.SECTION_CC -> "SECTION C-C (LONG. REAR→FRONT)"
            ElevationViewMode.SECTION_DD -> "SECTION D-D (CROSS RIGHT→LEFT)"
            else -> mode.label.uppercase()
        }
        canvas.drawText(
            "AURA DESIGN — $secName • ${formatDimension(spanFt, project.unit)} • WALL ${project.outerWallInches}\"/ ${project.innerWallInches}\"",
            w / 2f,
            h * 0.068f,
            Paint(lblP).apply { textSize = (w * 0.021f).coerceIn(11f, 25f) }
        )
    }
}
