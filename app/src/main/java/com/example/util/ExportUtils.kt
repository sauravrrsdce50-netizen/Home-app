package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.formatDimension
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

object ExportUtils {

    fun sharePlanPng(context: Context, project: HouseProject): Boolean {
        return try {
            val bitmap = renderPlanBitmap(project)
            shareBitmap(context, bitmap, "auro_design_plan.png", "Auro Design 2D Floor Plan")
        } catch (_: Exception) {
            false
        }
    }

    fun shareElevationPng(context: Context, project: HouseProject): Boolean {
        return try {
            val bitmap = renderElevationBitmap(project)
            shareBitmap(context, bitmap, "auro_design_elevation.png", "Auro Design Front Elevation")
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

        // Outer labels
        textPaint.textSize = 28f
        canvas.drawText(
            "AURO DESIGN — ${project.plotW.toInt()}×${project.plotL.toInt()} ft (${project.facing.uppercase()} FACING) • FLOOR ${if (project.activeFloor == 0) "GROUND" else project.activeFloor}",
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

        // Draw blocks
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

            // Doors & windows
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
        val height = 960
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val dusk = project.elevDusk
        val pal = project.elevPalette

        val skyPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                if (dusk) Color.parseColor("#0B1530") else Color.parseColor("#38BDF8"),
                if (dusk) Color.parseColor("#1E3A5F") else Color.parseColor("#E0F2FE"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), skyPaint)

        val baseY = height * 0.87f
        val roadPaint = Paint().apply {
            color = if (dusk) Color.parseColor("#1E293B") else Color.parseColor("#64748B")
        }
        canvas.drawRect(0f, baseY, width.toFloat(), height.toFloat(), roadPaint)

        val dashPaint = Paint().apply {
            color = Color.argb(150, 251, 191, 36)
            strokeWidth = 6f
            pathEffect = DashPathEffect(floatArrayOf(34f, 24f), 0f)
        }
        canvas.drawLine(0f, baseY + (height - baseY) / 2f, width.toFloat(), baseY + (height - baseY) / 2f, dashPaint)

        val maxW = width * 0.78f
        val bx = (width - maxW) / 2f
        val fH = min(180f, (height * 0.63f) / project.floors)
        val scaleX = maxW / project.plotW

        val trimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.trimHex.toInt() }
        val ledPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FBBF24") }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        for (f in 0 until project.floors) {
            val y = baseY - (f + 1) * fH
            val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (if (f % 2 == 0) pal.wallHex else pal.wallDarkHex).toInt()
            }
            canvas.drawRect(bx, y, bx + maxW, y + fH, wallPaint)
            canvas.drawRect(bx - 20f, y, bx + maxW + 20f, y + 14f, trimPaint)
            if (dusk) {
                canvas.drawRect(bx - 16f, y + 14f, bx + maxW + 16f, y + 20f, ledPaint)
            }
            val blocks = project.blocksForFloor(f).filter { it.y + it.h >= project.plotL - 2f && it.type != "gate" }
            for (b in blocks) {
                val rx = bx + b.x * scaleX
                val rw = max(44f, b.w * scaleX)
                if (b.type == "parking" || b.type == "shop") {
                    val bayPaint = Paint().apply { color = Color.parseColor("#1E293B") }
                    canvas.drawRect(rx + 14f, y + 28f, rx + rw - 14f, y + fH, bayPaint)
                    labelPaint.textSize = 20f
                    canvas.drawText(b.label.uppercase(), rx + rw / 2f, y + fH * 0.65f, labelPaint)
                } else if (b.type == "stair") {
                    val sp = Paint().apply {
                        color = if (dusk) Color.parseColor("#0C4A6E") else Color.parseColor("#38BDF8")
                    }
                    canvas.drawRect(rx + 16f, y + 24f, rx + rw - 16f, y + fH - 8f, sp)
                    if (dusk) canvas.drawRect(rx + rw / 2f - 4f, y + 24f, rx + rw / 2f + 4f, y + fH - 8f, ledPaint)
                } else {
                    val ww = min(rw * 0.58f, 160f)
                    val wp = Paint().apply {
                        color = if (dusk) Color.argb(165, 245, 158, 11) else Color.argb(200, 56, 189, 248)
                    }
                    canvas.drawRoundRect(
                        RectF(rx + (rw - ww) / 2f, y + 36f, rx + (rw + ww) / 2f, y + fH * 0.85f),
                        6f, 6f, wp
                    )
                }
            }
        }
        val topY = baseY - project.floors * fH
        canvas.drawRect(bx - 20f, topY - 38f, bx + maxW + 20f, topY, trimPaint)

        labelPaint.textSize = 30f
        labelPaint.color = if (dusk) Color.WHITE else Color.parseColor("#0F172A")
        canvas.drawText(
            "AURO DESIGN — FRONT ELEVATION (${project.plotW.toInt()}' WIDE • G+${project.floors - 1})",
            width / 2f,
            60f,
            labelPaint
        )
        return bmp
    }
}
