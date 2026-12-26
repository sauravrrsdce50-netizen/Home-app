package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.ElevationViewMode
import com.example.model.HouseProject
import com.example.model.formatDimension
import com.example.ui.components.ArchitecturalSymbols
import com.example.ui.components.SectionElevationRenderer
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

object ExportUtils {

    fun sharePlanPng(context: Context, project: HouseProject): Boolean {
        return try {
            val logo = runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.aura_logo) }.getOrNull()
            val bitmap = renderPlanBitmap(project, logo)
            shareBitmap(context, bitmap, "aura_design_plan.png", "Aura design 2D Floor Plan")
        } catch (_: Exception) {
            false
        }
    }

    fun shareElevationPng(
        context: Context,
        project: HouseProject,
        mode: ElevationViewMode = ElevationViewMode.FRONT
    ): Boolean {
        return try {
            val logo = runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.aura_logo) }.getOrNull()
            val bmp = Bitmap.createBitmap(1600, 1080, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            SectionElevationRenderer.render(
                canvas = canvas,
                project = project,
                mode = mode,
                width = 1600f,
                height = 1080f,
                dusk = project.elevDusk,
                includeFooter = true,
                logo = logo
            )
            shareBitmap(context, bmp, "aura_design_${mode.key}.png", "Aura design ${mode.label} View")
        } catch (_: Exception) {
            false
        }
    }

    fun share3DRenderPng(context: Context, bitmap: Bitmap, fileName: String = "aura_design_3d_render.png"): Boolean {
        return try {
            shareBitmap(context, bitmap, fileName, "Aura design 3D Render")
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

    private fun renderPlanBitmap(project: HouseProject, logo: Bitmap? = null): Bitmap {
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
        val footerH = 72f
        val scaleX = (width - pad * 2f) / project.plotW
        val scaleY = (height - footerH - pad * 2f - 40f) / project.plotL
        val scale = min(scaleX, scaleY)
        val drawW = project.plotW * scale
        val drawH = project.plotL * scale
        val ox = (width - drawW) / 2f
        val oy = (height - footerH - drawH) / 2f + 10f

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
        subPaint.textSize = 22f
        canvas.drawText(
            "ROAD SIDE (${project.facing.uppercase()} FACING) — ${formatDimension(project.plotW, project.unit)} × ${formatDimension(project.plotL, project.unit)} • WALLS: ${project.outerWallInches}\"/${project.innerWallInches}\"",
            width / 2f,
            oy + drawH + 46f,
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

        val wallFillArgb = if (dark) Color.argb(180, 30, 58, 95) else Color.parseColor("#CBD5E1")
        val amberArgb = Color.parseColor("#F59E0B")

        for (b in project.currentBlocks) {
            val left = ox + b.x * scale
            val top = oy + b.y * scale
            val bw = b.w * scale
            val bh = b.h * scale
            ArchitecturalSymbols.drawRoomWallAndDetails(
                canvas = canvas,
                b = b,
                ox = ox,
                oy = oy,
                scale = scale,
                dark = dark,
                isSelected = false,
                showFurniture = project.showFurniture,
                showDoorsWindows = project.showDoorsWindows,
                wallColorArgb = wallColor,
                wallFillArgb = wallFillArgb,
                accentArgb = amberArgb
            )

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
        ArchitecturalSymbols.drawOfficeFooterStrip(canvas, project, width.toFloat(), height.toFloat(), footerH, dark = dark, logo = logo)
        return bmp
    }
}
