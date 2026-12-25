package com.example.util

import android.content.Context
import android.content.Intent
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
import androidx.core.content.FileProvider
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.formatDimension
import com.example.ui.screens.selectFrontElevationBlocks
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

object ExportUtils {

    fun sharePlanPng(context: Context, project: HouseProject): Boolean {
        return try {
            val bitmap = renderPlanBitmap(project)
            shareBitmap(context, bitmap, "aura_design_plan.png", "Aura design 2D Floor Plan")
        } catch (_: Exception) {
            false
        }
    }

    fun shareElevationPng(context: Context, project: HouseProject): Boolean {
        return try {
            val bitmap = renderElevationBitmap(project)
            shareBitmap(context, bitmap, "aura_design_elevation.png", "Aura design Front Elevation")
        } catch (_: Exception) {
            false
        }
    }

    private fun shareBitmap(context: Context, bitmap: Bitmap, fileName: String, title: String): Boolean {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        return true
    }

    private fun renderPlanBitmap(project: HouseProject): Bitmap {
        val width = 1600
        val height = 1200
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val dark = project.blueprint
        val bgColor = if (dark) Color.parseColor("#0A1F3D") else Color.parseColor("#F8FAFC")
        val gridColor = if (dark) Color.argb(42, 56, 189, 248) else Color.argb(24, 15, 23, 42)
        val wallColor = if (dark) Color.parseColor("#38BDF8") else Color.parseColor("#0F172A")
        val textColor = if (dark) Color.parseColor("#E0F2FE") else Color.parseColor("#0F172A")
        val mutedColor = if (dark) Color.parseColor("#93C5FD") else Color.parseColor("#475569")

        canvas.drawColor(bgColor)

        val pad = 120f
        val scaleX = (width - pad * 2f) / project.plotW
        val scaleY = (height - pad * 2f - 60f) / project.plotL
        val scale = min(scaleX, scaleY)
        val drawW = project.plotW * scale
        val drawH = project.plotL * scale
        val ox = (width - drawW) / 2f
        val oy = (height - drawH) / 2f - 10f

        val gridPaint = Paint().apply {
            color = gridColor
            strokeWidth = 1.5f
        }
        var gx = 0f
        while (gx <= project.plotW) {
            val sx = ox + gx * scale
            canvas.drawLine(sx, oy, sx, oy + drawH, gridPaint)
            gx += 1f
        }
        var gy = 0f
        while (gy <= project.plotL) {
            val sy = oy + gy * scale
            canvas.drawLine(ox, sy, ox + drawW, sy, gridPaint)
            gy += 1f
        }

        val plotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.argb(25, 14, 165, 233) else Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRect(ox, oy, ox + drawW, oy + drawH, plotPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = wallColor
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRect(ox, oy, ox + drawW, oy + drawH, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textAlign = Paint.Align.CENTER
        }

        textPaint.textSize = 28f
        canvas.drawText(
            "AURA DESIGN — ${project.plotW.toInt()}×${project.plotL.toInt()} ft (${project.facing.uppercase()} FACING) • FLOOR ${if (project.activeFloor == 0) "GROUND" else project.activeFloor}",
            width / 2f,
            54f,
            textPaint
        )
        subPaint.textSize = 24f
        canvas.drawText(
            "ROAD SIDE (${project.facing.uppercase()} FACING) — ${formatDimension(project.plotW, project.unit)} × ${formatDimension(project.plotL, project.unit)}",
            width / 2f,
            oy + drawH + 54f,
            subPaint
        )

        if (project.showVastu) {
            val zones = listOf(listOf("NW", "N", "NE"), listOf("W", "Center", "E"), listOf("SW", "S", "SE"))
            val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F59E0B")
                style = Paint.Style.STROKE
                strokeWidth = 3f
                pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
            }
            val vt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 245, 158, 11)
                textAlign = Paint.Align.CENTER
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            for (r in 0..2) {
                for (c in 0..2) {
                    val rx = ox + c * drawW / 3f
                    val ry = oy + r * drawH / 3f
                    canvas.drawRect(rx, ry, rx + drawW / 3f, ry + drawH / 3f, vp)
                    canvas.drawText(zones[r][c], rx + drawW / 6f, ry + drawH / 6f + 10f, vt)
                }
            }
        }

        for (b in project.currentBlocks) {
            val left = ox + b.x * scale
            val top = oy + b.y * scale
            val bw = b.w * scale
            val bh = b.h * scale
            val baseColor = b.colorHex.toInt()
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(if (dark) 82 else 65, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                style = Paint.Style.FILL
            }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = wallColor
                style = Paint.Style.STROKE
                strokeWidth = max(2f, b.wallThickness * scale * 0.25f)
            }
            canvas.drawRect(left, top, left + bw, top + bh, fillPaint)
            canvas.drawRect(left, top, left + bw, top + bh, strokePaint)

            // Passage dashed walkway centerline
            if (b.type == "passage") {
                val pPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (dark) Color.parseColor("#5EEAD4") else Color.parseColor("#0F766E")
                    strokeWidth = 4f
                    pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
                }
                if (b.h >= b.w) {
                    canvas.drawLine(left + bw / 2f, top + 8f, left + bw / 2f, top + bh - 8f, pPaint)
                } else {
                    canvas.drawLine(left + 8f, top + bh / 2f, left + bw - 8f, top + bh / 2f, pPaint)
                }
            }

            if (b.door != BlockSide.NONE) {
                val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F59E0B")
                    strokeWidth = 7f
                }
                val dw = min(2.6f, min(b.w, b.h) * 0.45f) * scale
                when (b.door) {
                    BlockSide.BOTTOM -> canvas.drawLine(left + bw / 2f - dw / 2f, top + bh, left + bw / 2f + dw / 2f, top + bh, dp)
                    BlockSide.TOP -> canvas.drawLine(left + bw / 2f - dw / 2f, top, left + bw / 2f + dw / 2f, top, dp)
                    BlockSide.LEFT -> canvas.drawLine(left, top + bh / 2f - dw / 2f, left, top + bh / 2f + dw / 2f, dp)
                    BlockSide.RIGHT -> canvas.drawLine(left + bw, top + bh / 2f - dw / 2f, left + bw, top + bh / 2f + dw / 2f, dp)
                    BlockSide.NONE -> Unit
                }
            }

            if (b.window != BlockSide.NONE) {
                val wp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#38BDF8")
                    strokeWidth = 7f
                }
                val ww = min(3.2f, min(b.w, b.h) * 0.5f) * scale
                when (b.window) {
                    BlockSide.BOTTOM -> canvas.drawLine(left + bw / 2f - ww / 2f, top + bh, left + bw / 2f + ww / 2f, top + bh, wp)
                    BlockSide.TOP -> canvas.drawLine(left + bw / 2f - ww / 2f, top, left + bw / 2f + ww / 2f, top, wp)
                    BlockSide.LEFT -> canvas.drawLine(left, top + bh / 2f - ww / 2f, left, top + bh / 2f + ww / 2f, wp)
                    BlockSide.RIGHT -> canvas.drawLine(left + bw, top + bh / 2f - ww / 2f, left + bw, top + bh / 2f + ww / 2f, wp)
                    BlockSide.NONE -> Unit
                }
            }

            if (b.type != "column") {
                val fSize = max(14f, min(bw / (b.label.length * 0.65f + 1f), min(bh * 0.28f, 26f)))
                textPaint.textSize = fSize
                canvas.drawText(b.label, left + bw / 2f, top + bh / 2f, textPaint)
                if (bh > 44f) {
                    subPaint.textSize = fSize * 0.8f
                    canvas.drawText(
                        "${formatDimension(b.w, project.unit)} × ${formatDimension(b.h, project.unit)}",
                        left + bw / 2f,
                        top + bh / 2f + fSize * 1.15f,
                        subPaint
                    )
                }
            }
        }
        return bmp
    }

    private fun renderElevationBitmap(project: HouseProject): Bitmap {
        val width = 1600
        val height = 1020
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val dusk = project.elevDusk
        val pal = project.elevPalette

        val skyPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                if (dusk) intArrayOf(Color.parseColor("#071026"), Color.parseColor("#142B4F"), Color.parseColor("#28436A"))
                else intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#7DD3FC"), Color.parseColor("#E0F2FE")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), skyPaint)

        // Moon / Sun
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (dusk) {
            orbPaint.color = Color.argb(55, 253, 230, 138)
            canvas.drawCircle(width * 0.14f, height * 0.20f, 74f, orbPaint)
            orbPaint.color = Color.parseColor("#FEF3C7")
            canvas.drawCircle(width * 0.14f, height * 0.20f, 30f, orbPaint)
        } else {
            orbPaint.color = Color.argb(70, 254, 240, 138)
            canvas.drawCircle(width * 0.85f, height * 0.19f, 100f, orbPaint)
            orbPaint.color = Color.parseColor("#FEF9C3")
            canvas.drawCircle(width * 0.85f, height * 0.19f, 40f, orbPaint)
        }

        val groundY = height * 0.81f
        val curbH = height * 0.022f
        val curbPaint = Paint().apply { color = if (dusk) Color.parseColor("#152033") else Color.parseColor("#94A3B8") }
        canvas.drawRect(0f, groundY, width.toFloat(), groundY + curbH, curbPaint)
        val roadPaint = Paint().apply { color = if (dusk) Color.parseColor("#1E293B") else Color.parseColor("#475569") }
        canvas.drawRect(0f, groundY + curbH, width.toFloat(), height.toFloat(), roadPaint)

        val dashPaint = Paint().apply {
            color = Color.argb(190, 251, 191, 36)
            strokeWidth = 6f
            pathEffect = DashPathEffect(floatArrayOf(36f, 26f), 0f)
        }
        val roadMidY = groundY + curbH + (height - (groundY + curbH)) * 0.50f
        canvas.drawLine(0f, roadMidY, width.toFloat(), roadMidY, dashPaint)

        val maxW = width * 0.70f
        val bx = width * 0.11f
        val plinthH = height * 0.042f
        val floorBaseY = groundY - plinthH
        val fH = min(height * 0.21f, (height * 0.50f) / project.floors)
        val scaleX = maxW / project.plotW

        val trimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.trimHex.toInt() }
        val strokeTrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.trimHex.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        val ledPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047") }
        val ledGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(72, 251, 191, 36) }
        val woodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#92400E") }
        val woodLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B45309"); strokeWidth = 2f }
        val shrubDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dusk) Color.parseColor("#14532D") else Color.parseColor("#16A34A") }
        val shrubLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dusk) Color.parseColor("#166534") else Color.parseColor("#22C55E") }

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dusk) Color.parseColor("#93C5FD") else Color.parseColor("#0F172A")
            textAlign = Paint.Align.LEFT
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        // Side shrubs
        listOf(bx - 64f, bx + maxW + 26f).forEach { sx ->
            canvas.drawCircle(sx + 18f, groundY - 24f, 36f, shrubDark)
            canvas.drawCircle(sx + 4f, groundY - 18f, 26f, shrubLight)
            canvas.drawCircle(sx + 38f, groundY - 16f, 24f, shrubLight)
        }

        // Plinth
        val plinthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dusk) Color.parseColor("#334155") else Color.parseColor("#64748B") }
        canvas.drawRect(bx - 8f, floorBaseY, bx + maxW + 8f, groundY, plinthPaint)
        canvas.drawRect(bx - 12f, floorBaseY, bx + maxW + 12f, floorBaseY + 8f, trimPaint)

        var mumtyBlock = project.blocksForFloor(0).firstOrNull { it.type == "stair" }
        for (f in 0 until project.floors) {
            val y = floorBaseY - (f + 1) * fH
            val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (if (f % 2 == 0) pal.wallHex else pal.wallDarkHex).toInt()
            }
            canvas.drawRect(bx, y, bx + maxW, y + fH, wallPaint)
            canvas.drawRect(bx, y, bx + maxW, y + fH, strokeTrim)

            // Wood cladding strip
            val cladW = min(maxW * 0.065f, 36f)
            canvas.drawRect(bx + 3f, y + 14f, bx + 3f + cladW, y + fH - 4f, woodPaint)
            var cx = bx + 9f
            while (cx < bx + cladW) {
                canvas.drawLine(cx, y + 14f, cx, y + fH - 4f, woodLine)
                cx += 7f
            }

            // Chajja slab + warm dusk LED
            canvas.drawRect(bx - 18f, y - 4f, bx + maxW + 18f, y + 14f, trimPaint)
            if (dusk) {
                canvas.drawRect(bx - 18f, y + 12f, bx + maxW + 18f, y + 30f, ledGlow)
                canvas.drawRect(bx - 14f, y + 13f, bx + maxW + 14f, y + 20f, ledPaint)
            }

            val frontBlocks = selectFrontElevationBlocks(project, f)
            for (b in frontBlocks) {
                val rx = bx + b.x * scaleX
                val rw = max(40f, b.w * scaleX)
                if (b.type == "stair") mumtyBlock = b

                when (b.type) {
                    "parking" -> {
                        val bay = Paint().apply { color = if (dusk) Color.parseColor("#0F172A") else Color.parseColor("#334155") }
                        canvas.drawRect(rx + 10f, y + 20f, rx + rw - 10f, y + fH, bay)
                        canvas.drawRect(rx + 4f, y + 18f, rx + 16f, y + fH, trimPaint)
                        canvas.drawRect(rx + rw - 16f, y + 18f, rx + rw - 4f, y + fH, trimPaint)
                        if (dusk) {
                            listOf(0.32f, 0.68f).forEach { frac ->
                                val lx = rx + rw * frac
                                val beam = Path().apply {
                                    moveTo(lx - 6f, y + 24f)
                                    lineTo(lx + 6f, y + 24f)
                                    lineTo(lx + 26f, y + fH)
                                    lineTo(lx - 26f, y + fH)
                                    close()
                                }
                                canvas.drawPath(beam, Paint().apply { color = Color.argb(44, 253, 230, 138) })
                                canvas.drawCircle(lx, y + 25f, 6f, Paint().apply { color = Color.parseColor("#FEF08A") })
                            }
                        }
                        labelPaint.color = Color.argb(210, 203, 213, 225)
                        labelPaint.textSize = 20f
                        canvas.drawText("PARKING", rx + rw / 2f, y + fH * 0.62f, labelPaint)
                    }
                    "shop" -> {
                        val fH2 = fH * 0.22f
                        canvas.drawRect(rx + 10f, y + 18f, rx + rw - 10f, y + 18f + fH2, Paint().apply { color = Color.parseColor("#1E3A8A") })
                        canvas.drawRect(rx + 12f, y + 18f + fH2 + 4f, rx + rw - 12f, y + fH, Paint().apply { color = Color.parseColor("#64748B") })
                        val slatP = Paint().apply { color = Color.parseColor("#334155"); strokeWidth = 2f }
                        var sy = y + 18f + fH2 + 12f
                        while (sy < y + fH) {
                            canvas.drawLine(rx + 12f, sy, rx + rw - 12f, sy, slatP)
                            sy += 10f
                        }
                        labelPaint.color = Color.parseColor("#FEF08A")
                        labelPaint.textSize = 20f
                        canvas.drawText(b.label.uppercase(), rx + rw / 2f, y + 18f + fH2 * 0.68f, labelPaint)
                    }
                    "passage" -> {
                        val px = rx + 10f
                        val pw = max(24f, rw - 20f)
                        canvas.drawRect(px, y + 20f, px + pw, y + fH, Paint().apply { color = if (dusk) Color.parseColor("#0D2E35") else Color.parseColor("#134E4A") })
                        canvas.drawRect(px, y + 20f, px + pw, y + 30f, Paint().apply { color = Color.parseColor("#14B8A6") })
                        val lp = Paint().apply { color = Color.argb(135, 153, 246, 228); strokeWidth = 2f }
                        val count = max(3, (pw / 14f).toInt())
                        for (i in 1 until count) {
                            val lx = px + (pw / count) * i
                            canvas.drawLine(lx, y + 30f, lx, y + fH, lp)
                        }
                    }
                    "stair" -> {
                        val sx = rx + 12f
                        val sw = max(26f, rw - 24f)
                        val sh = fH - 28f
                        canvas.drawRect(sx, y + 20f, sx + sw, y + 20f + sh, Paint().apply {
                            color = if (dusk) Color.parseColor("#0C4A6E") else Color.parseColor("#38BDF8")
                        })
                        if (dusk) canvas.drawRect(sx + sw / 2f - 4f, y + 20f, sx + sw / 2f + 4f, y + 20f + sh, ledPaint)
                        val mul = Paint().apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 2.5f }
                        canvas.drawLine(sx + sw / 2f, y + 20f, sx + sw / 2f, y + 20f + sh, mul)
                        for (k in 1..2) {
                            val my = y + 20f + (sh / 3f) * k
                            canvas.drawLine(sx, my, sx + sw, my, mul)
                        }
                        canvas.drawRect(sx, y + 20f, sx + sw, y + 20f + sh, Paint().apply {
                            color = Color.parseColor("#E2E8F0"); style = Paint.Style.STROKE; strokeWidth = 3f
                        })
                    }
                    "balcony" -> {
                        val railH = fH * 0.36f
                        val railTop = y + fH - railH
                        canvas.drawRect(rx + 6f, y + 18f, rx + rw - 6f, y + fH, Paint().apply { color = Color.argb(80, 30, 41, 59) })
                        canvas.drawRect(rx + 6f, railTop, rx + rw - 6f, y + fH - 3f, Paint().apply { color = Color.argb(136, 125, 211, 252) })
                        canvas.drawLine(rx + 4f, railTop, rx + rw - 4f, railTop, Paint().apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 4f })
                    }
                    else -> {
                        val ww = min(rw * 0.56f, 150f)
                        val wh = fH * 0.48f
                        val wx = rx + (rw - ww) / 2f
                        val wy = y + fH * 0.25f
                        canvas.drawRect(wx - 8f, wy - 7f, wx + ww + 8f, wy, trimPaint)
                        val wp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = if (dusk) Color.argb(200, 245, 158, 11) else Color.argb(220, 56, 189, 248)
                        }
                        canvas.drawRoundRect(RectF(wx, wy, wx + ww, wy + wh), 6f, 6f, wp)
                        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); style = Paint.Style.STROKE; strokeWidth = 3f }
                        canvas.drawLine(wx + ww / 2f, wy, wx + ww / 2f, wy + wh, frame)
                        canvas.drawLine(wx, wy + wh * 0.52f, wx + ww, wy + wh * 0.52f, frame)
                        canvas.drawRoundRect(RectF(wx, wy, wx + ww, wy + wh), 6f, 6f, frame)
                        canvas.drawRect(wx - 7f, wy + wh, wx + ww + 7f, wy + wh + 7f, trimPaint)
                    }
                }
            }

            // Right elevation height marker
            val lbl = if (f == 0) "GF +10'-0\"" else "F$f +${(f + 1) * 10}'-0\""
            canvas.drawText(lbl, bx + maxW + 44f, y + fH * 0.54f, dimPaint)
        }

        // Main Gate
        val gateBlock = project.blocksForFloor(0).firstOrNull { it.type == "gate" }
        val gateW = if (gateBlock != null) max(56f, gateBlock.w * scaleX) else maxW * 0.34f
        val gateX = if (gateBlock != null) bx + gateBlock.x * scaleX else bx + (maxW - gateW) / 2f
        val gateH = plinthH + fH * 0.34f
        val gateTop = groundY - gateH
        canvas.drawRect(gateX - 14f, gateTop - 6f, gateX, groundY, trimPaint)
        canvas.drawRect(gateX + gateW, gateTop - 6f, gateX + gateW + 14f, groundY, trimPaint)
        canvas.drawRect(gateX, gateTop, gateX + gateW, groundY, Paint().apply { color = Color.argb(220, 15, 23, 42) })
        val barP = Paint().apply { color = Color.argb(190, 251, 191, 36); strokeWidth = 2.5f }
        val bars = max(4, (gateW / 14f).toInt())
        for (i in 1 until bars) {
            val barX = gateX + (gateW / bars) * i
            canvas.drawLine(barX, gateTop + 4f, barX, groundY, barP)
        }

        // Roof parapet + mumty + tank
        val topY = floorBaseY - project.floors * fH
        val paraH = height * 0.044f
        canvas.drawRect(bx - 18f, topY - paraH, bx + maxW + 18f, topY, trimPaint)
        canvas.drawRect(bx + 14f, topY - paraH * 0.65f, bx + maxW - 14f, topY - paraH * 0.22f, Paint().apply { color = Color.argb(136, 56, 189, 248) })

        val mx = if (mumtyBlock != null) bx + mumtyBlock.x * scaleX else bx + maxW - min(maxW * 0.28f, 140f)
        val mw = if (mumtyBlock != null) max(64f, mumtyBlock.w * scaleX) else min(maxW * 0.28f, 140f)
        val mh = min(height * 0.11f, fH * 0.68f)
        val mumtyTop = topY - paraH - mh
        canvas.drawRect(mx, mumtyTop, mx + mw, mumtyTop + mh, Paint().apply { color = pal.wallDarkHex.toInt() })
        canvas.drawRect(mx - 8f, mumtyTop - 8f, mx + mw + 8f, mumtyTop + 3f, trimPaint)
        canvas.drawRect(mx + mw * 0.25f, mumtyTop + mh * 0.22f, mx + mw * 0.75f, mumtyTop + mh * 0.62f, Paint().apply {
            color = if (dusk) Color.argb(190, 253, 230, 138) else Color.argb(210, 56, 189, 248)
        })
        val tankW = min(mw * 0.58f, 52f)
        val tankH = mh * 0.42f
        val tankX = mx + (mw - tankW) / 2f
        val tankTop = mumtyTop - 8f - tankH
        canvas.drawRoundRect(RectF(tankX, tankTop, tankX + tankW, tankTop + tankH), 6f, 6f, darkPaint)

        // Dimension spine & labels
        val spineX = bx + maxW + 28f
        val spineP = Paint().apply { color = if (dusk) Color.argb(150, 56, 189, 248) else Color.argb(150, 15, 23, 42); strokeWidth = 2.5f }
        canvas.drawLine(spineX, topY - paraH, spineX, groundY, spineP)
        canvas.drawText("PL +2'-6\"", spineX + 16f, floorBaseY + 6f, dimPaint)
        canvas.drawText("GL ±0'-0\"", spineX + 16f, groundY + 6f, dimPaint)
        canvas.drawText("PARAPET", spineX + 16f, topY - paraH + 6f, dimPaint)

        // Horizontal width bar
        val dimY = groundY + curbH + height * 0.055f
        val dimBarP = Paint().apply { color = Color.parseColor("#FBBF24"); strokeWidth = 3f }
        canvas.drawLine(bx, dimY, bx + maxW, dimY, dimBarP)
        canvas.drawLine(bx, dimY - 10f, bx, dimY + 10f, dimBarP)
        canvas.drawLine(bx + maxW, dimY - 10f, bx + maxW, dimY + 10f, dimBarP)
        labelPaint.color = Color.parseColor("#FEF08A")
        labelPaint.textSize = 26f
        canvas.drawText(
            "PLOT WIDTH: ${formatDimension(project.plotW, project.unit)} (${project.facing.uppercase()} FACING)",
            bx + maxW / 2f,
            dimY - 10f,
            labelPaint
        )

        labelPaint.textSize = 32f
        labelPaint.color = if (dusk) Color.WHITE else Color.parseColor("#0F172A")
        canvas.drawText(
            "AURA DESIGN — FRONT ELEVATION (${project.plotW.toInt()}' WIDE • G+${project.floors - 1})",
            width / 2f,
            64f,
            labelPaint
        )
        return bmp
    }
}
