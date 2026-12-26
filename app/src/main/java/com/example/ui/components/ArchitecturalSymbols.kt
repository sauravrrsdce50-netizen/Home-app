package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.StudioOfficeInfo
import kotlin.math.max
import kotlin.math.min

/**
 * Shared architectural CAD symbol renderer for Android Canvas.
 * Reused identically by the interactive 2D Studio Canvas, PNG exporter, and multi-sheet PDF exporter.
 */
object ArchitecturalSymbols {

    fun drawRoomWallAndDetails(
        canvas: Canvas,
        b: RoomBlock,
        ox: Float,
        oy: Float,
        scale: Float,
        dark: Boolean,
        isSelected: Boolean,
        showFurniture: Boolean,
        showDoorsWindows: Boolean,
        wallColorArgb: Int,
        wallFillArgb: Int,
        accentArgb: Int
    ) {
        val left = ox + b.x * scale
        val top = oy + b.y * scale
        val bw = b.w * scale
        val bh = b.h * scale
        val openType = b.type == "parking" || b.type == "gate" || b.type == "passage" || b.type == "ots" || b.type == "column"
        val wtPx = if (!openType && b.wallThickness > 0.05f) {
            (b.wallThickness * scale).coerceIn(2f, min(bw, bh) * 0.22f)
        } else {
            0f
        }

        // Room base floor fill
        val base = b.colorHex.toInt()
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (dark) 62 else 46, Color.red(base), Color.green(base), Color.blue(base))
            style = Paint.Style.FILL
        }
        canvas.drawRect(left, top, left + bw, top + bh, fillPaint)

        // True double-line masonry walls scaled to exact wallThickness
        if (wtPx >= 2f && bw > wtPx * 2.5f && bh > wtPx * 2.5f) {
            val wallFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = wallFillArgb
                style = Paint.Style.FILL
            }
            // Top, Bottom, Left, Right wall bands
            canvas.drawRect(left, top, left + bw, top + wtPx, wallFill)
            canvas.drawRect(left, top + bh - wtPx, left + bw, top + bh, wallFill)
            canvas.drawRect(left, top + wtPx, left + wtPx, top + bh - wtPx, wallFill)
            canvas.drawRect(left + bw - wtPx, top + wtPx, left + bw, top + bh - wtPx, wallFill)

            val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSelected) accentArgb else wallColorArgb
                style = Paint.Style.STROKE
                strokeWidth = if (isSelected) 3.2f else 1.5f
            }
            canvas.drawRect(left, top, left + bw, top + bh, edgePaint)
            val innerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSelected) accentArgb else wallColorArgb
                style = Paint.Style.STROKE
                strokeWidth = 1.1f
            }
            canvas.drawRect(left + wtPx, top + wtPx, left + bw - wtPx, top + bh - wtPx, innerStroke)
        } else {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSelected) accentArgb else wallColorArgb
                style = Paint.Style.STROKE
                strokeWidth = if (isSelected) 3.4f else 1.5f
            }
            canvas.drawRect(left, top, left + bw, top + bh, strokePaint)
        }

        // Furniture layout inside clear interior space
        if (showFurniture && !openType && bw > 26f && bh > 26f) {
            drawRoomFurniture(canvas, b, left + wtPx, top + wtPx, bw - wtPx * 2f, bh - wtPx * 2f, dark)
        } else if (showFurniture && (b.type == "parking" || b.type == "balcony") && bw > 28f && bh > 28f) {
            drawRoomFurniture(canvas, b, left, top, bw, bh, dark)
        }

        // Doors (90° swing arc + leaf + wall cutout) and Windows (triple-line glazing + chajja)
        if (showDoorsWindows) {
            val maskBg = if (dark) Color.parseColor("#0A1F3D") else Color.parseColor("#F8FAFC")
            if (b.door != BlockSide.NONE && !openType) {
                drawDoorSymbol(canvas, b, left, top, bw, bh, max(2f, wtPx), scale, dark, maskBg)
            }
            if (b.window != BlockSide.NONE && b.type != "column") {
                drawWindowSymbol(canvas, b, left, top, bw, bh, max(2f, wtPx), scale, dark, maskBg)
            }
        }
    }

    private fun drawDoorSymbol(
        canvas: Canvas,
        b: RoomBlock,
        left: Float,
        top: Float,
        bw: Float,
        bh: Float,
        wtPx: Float,
        scale: Float,
        dark: Boolean,
        maskBg: Int
    ) {
        val sideLen = if (b.door == BlockSide.BOTTOM || b.door == BlockSide.TOP) bw else bh
        val maxDw = sideLen - wtPx * 2.4f
        if (maxDw < 10f) return
        val dw = (b.doorWidthFt * scale).coerceIn(10f, maxDw)
        val doorColor = if (dark) Color.parseColor("#FBBF24") else Color.parseColor("#B45309")
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, Color.red(doorColor), Color.green(doorColor), Color.blue(doorColor))
            style = Paint.Style.STROKE
            strokeWidth = max(1.1f, scale * 0.055f)
            pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
        }
        val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = doorColor
            style = Paint.Style.STROKE
            strokeWidth = max(2.2f, scale * 0.10f)
        }
        val maskPaint = Paint().apply {
            color = maskBg
            style = Paint.Style.FILL
        }

        when (b.door) {
            BlockSide.BOTTOM -> {
                val x0 = left + (bw - dw) / 2f
                val yWallOut = top + bh
                val yWallIn = top + bh - wtPx
                canvas.drawRect(x0, yWallIn - 1f, x0 + dw, yWallOut + 1f, maskPaint)
                // Hinge at left, swings inward (up)
                canvas.drawLine(x0, yWallIn, x0, yWallIn - dw, leafPaint)
                canvas.drawArc(RectF(x0 - dw, yWallIn - dw, x0 + dw, yWallIn + dw), 270f, 90f, false, arcPaint)
            }
            BlockSide.TOP -> {
                val x0 = left + (bw - dw) / 2f
                val yWallOut = top
                val yWallIn = top + wtPx
                canvas.drawRect(x0, yWallOut - 1f, x0 + dw, yWallIn + 1f, maskPaint)
                canvas.drawLine(x0, yWallIn, x0, yWallIn + dw, leafPaint)
                canvas.drawArc(RectF(x0 - dw, yWallIn - dw, x0 + dw, yWallIn + dw), 0f, 90f, false, arcPaint)
            }
            BlockSide.LEFT -> {
                val y0 = top + (bh - dw) / 2f
                val xWallOut = left
                val xWallIn = left + wtPx
                canvas.drawRect(xWallOut - 1f, y0, xWallIn + 1f, y0 + dw, maskPaint)
                canvas.drawLine(xWallIn, y0, xWallIn + dw, y0, leafPaint)
                canvas.drawArc(RectF(xWallIn - dw, y0 - dw, xWallIn + dw, y0 + dw), 0f, 90f, false, arcPaint)
            }
            BlockSide.RIGHT -> {
                val y0 = top + (bh - dw) / 2f
                val xWallOut = left + bw
                val xWallIn = left + bw - wtPx
                canvas.drawRect(xWallIn - 1f, y0, xWallOut + 1f, y0 + dw, maskPaint)
                canvas.drawLine(xWallIn, y0, xWallIn - dw, y0, leafPaint)
                canvas.drawArc(RectF(xWallIn - dw, y0 - dw, xWallIn + dw, y0 + dw), 90f, 90f, false, arcPaint)
            }
            BlockSide.NONE -> Unit
        }
    }

    private fun drawWindowSymbol(
        canvas: Canvas,
        b: RoomBlock,
        left: Float,
        top: Float,
        bw: Float,
        bh: Float,
        wtPx: Float,
        scale: Float,
        dark: Boolean,
        maskBg: Int
    ) {
        val sideLen = if (b.window == BlockSide.BOTTOM || b.window == BlockSide.TOP) bw else bh
        val maxWw = sideLen - wtPx * 2.2f
        if (maxWw < 10f) return
        val ww = (b.windowWidthFt * scale).coerceIn(10f, maxWw)
        val glassColor = if (dark) Color.parseColor("#38BDF8") else Color.parseColor("#0284C7")
        val sillColor = if (dark) Color.parseColor("#BAE6FD") else Color.parseColor("#0F172A")
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sillColor
            style = Paint.Style.STROKE
            strokeWidth = max(1.0f, scale * 0.045f)
        }
        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glassColor
            style = Paint.Style.STROKE
            strokeWidth = max(1.6f, scale * 0.08f)
        }
        val maskPaint = Paint().apply {
            color = maskBg
            style = Paint.Style.FILL
        }

        when (b.window) {
            BlockSide.BOTTOM -> {
                val x0 = left + (bw - ww) / 2f
                val y0 = top + bh - wtPx
                val y1 = top + bh
                canvas.drawRect(x0, y0, x0 + ww, y1, maskPaint)
                canvas.drawRect(x0, y0, x0 + ww, y1, framePaint)
                canvas.drawLine(x0, (y0 + y1) / 2f - 1.5f, x0 + ww, (y0 + y1) / 2f - 1.5f, glassPaint)
                canvas.drawLine(x0, (y0 + y1) / 2f + 1.5f, x0 + ww, (y0 + y1) / 2f + 1.5f, glassPaint)
            }
            BlockSide.TOP -> {
                val x0 = left + (bw - ww) / 2f
                val y0 = top
                val y1 = top + wtPx
                canvas.drawRect(x0, y0, x0 + ww, y1, maskPaint)
                canvas.drawRect(x0, y0, x0 + ww, y1, framePaint)
                canvas.drawLine(x0, (y0 + y1) / 2f - 1.5f, x0 + ww, (y0 + y1) / 2f - 1.5f, glassPaint)
                canvas.drawLine(x0, (y0 + y1) / 2f + 1.5f, x0 + ww, (y0 + y1) / 2f + 1.5f, glassPaint)
            }
            BlockSide.LEFT -> {
                val y0 = top + (bh - ww) / 2f
                val x0 = left
                val x1 = left + wtPx
                canvas.drawRect(x0, y0, x1, y0 + ww, maskPaint)
                canvas.drawRect(x0, y0, x1, y0 + ww, framePaint)
                canvas.drawLine((x0 + x1) / 2f - 1.5f, y0, (x0 + x1) / 2f - 1.5f, y0 + ww, glassPaint)
                canvas.drawLine((x0 + x1) / 2f + 1.5f, y0, (x0 + x1) / 2f + 1.5f, y0 + ww, glassPaint)
            }
            BlockSide.RIGHT -> {
                val y0 = top + (bh - ww) / 2f
                val x0 = left + bw - wtPx
                val x1 = left + bw
                canvas.drawRect(x0, y0, x1, y0 + ww, maskPaint)
                canvas.drawRect(x0, y0, x1, y0 + ww, framePaint)
                canvas.drawLine((x0 + x1) / 2f - 1.5f, y0, (x0 + x1) / 2f - 1.5f, y0 + ww, glassPaint)
                canvas.drawLine((x0 + x1) / 2f + 1.5f, y0, (x0 + x1) / 2f + 1.5f, y0 + ww, glassPaint)
            }
            BlockSide.NONE -> Unit
        }
    }

    private fun drawRoomFurniture(
        canvas: Canvas,
        b: RoomBlock,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        dark: Boolean
    ) {
        if (w < 18f || h < 18f) return
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.argb(145, 226, 232, 240) else Color.argb(150, 30, 41, 59)
            style = Paint.Style.STROKE
            strokeWidth = 1.25f
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.argb(46, 248, 250, 252) else Color.argb(42, 71, 85, 105)
            style = Paint.Style.FILL
        }
        val accentFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.argb(72, 56, 189, 248) else Color.argb(65, 14, 165, 233)
            style = Paint.Style.FILL
        }

        val pad = min(w, h) * 0.08f
        when (b.type) {
            "bedroom", "master" -> {
                val bedW = min(w * 0.56f, h * 0.52f).coerceAtLeast(12f)
                val bedH = min(h * 0.54f, bedW * 1.15f).coerceAtLeast(14f)
                val bx = x + (w - bedW) / 2f
                val by = y + pad
                canvas.drawRoundRect(RectF(bx, by, bx + bedW, by + bedH), 3f, 3f, fill)
                canvas.drawRoundRect(RectF(bx, by, bx + bedW, by + bedH), 3f, 3f, stroke)
                // Pillows
                val pw = bedW * 0.36f
                val ph = bedH * 0.16f
                canvas.drawRoundRect(RectF(bx + bedW * 0.08f, by + bedH * 0.07f, bx + bedW * 0.08f + pw, by + bedH * 0.07f + ph), 2f, 2f, accentFill)
                canvas.drawRoundRect(RectF(bx + bedW * 0.08f, by + bedH * 0.07f, bx + bedW * 0.08f + pw, by + bedH * 0.07f + ph), 2f, 2f, stroke)
                canvas.drawRoundRect(RectF(bx + bedW * 0.56f, by + bedH * 0.07f, bx + bedW * 0.56f + pw, by + bedH * 0.07f + ph), 2f, 2f, accentFill)
                canvas.drawRoundRect(RectF(bx + bedW * 0.56f, by + bedH * 0.07f, bx + bedW * 0.56f + pw, by + bedH * 0.07f + ph), 2f, 2f, stroke)
                // Folded duvet line
                canvas.drawLine(bx, by + bedH * 0.42f, bx + bedW, by + bedH * 0.42f, stroke)
                // Side tables
                val st = min(w * 0.12f, 12f)
                if (bx - st - 2f > x) {
                    canvas.drawRect(bx - st - 2f, by + 2f, bx - 2f, by + st + 2f, stroke)
                }
                if (bx + bedW + st + 2f < x + w) {
                    canvas.drawRect(bx + bedW + 2f, by + 2f, bx + bedW + st + 2f, by + st + 2f, stroke)
                }
                // Wardrobe strip on right edge
                val ww = max(6f, w * 0.10f)
                if (w > 46f) {
                    canvas.drawRect(x + w - ww - 2f, y + h * 0.42f, x + w - 2f, y + h - pad, fill)
                    canvas.drawRect(x + w - ww - 2f, y + h * 0.42f, x + w - 2f, y + h - pad, stroke)
                }
            }
            "living" -> {
                val sofaD = min(w, h) * 0.19f
                // Back sofa
                canvas.drawRoundRect(RectF(x + pad, y + pad, x + w * 0.72f, y + pad + sofaD), 3f, 3f, fill)
                canvas.drawRoundRect(RectF(x + pad, y + pad, x + w * 0.72f, y + pad + sofaD), 3f, 3f, stroke)
                // Side L-sofa arm
                canvas.drawRoundRect(RectF(x + pad, y + pad + sofaD, x + pad + sofaD, y + h * 0.62f), 3f, 3f, fill)
                canvas.drawRoundRect(RectF(x + pad, y + pad + sofaD, x + pad + sofaD, y + h * 0.62f), 3f, 3f, stroke)
                // Coffee table
                val tx0 = x + pad + sofaD * 1.45f
                val ty0 = y + pad + sofaD * 1.45f
                canvas.drawRoundRect(RectF(tx0, ty0, x + w * 0.66f, y + h * 0.56f), 4f, 4f, accentFill)
                canvas.drawRoundRect(RectF(tx0, ty0, x + w * 0.66f, y + h * 0.56f), 4f, 4f, stroke)
                // TV unit on right wall
                val tvW = max(5f, w * 0.08f)
                canvas.drawRect(x + w - tvW - 2f, y + h * 0.25f, x + w - 2f, y + h * 0.66f, stroke)
            }
            "dining" -> {
                val tw = w * 0.56f
                val th = h * 0.42f
                val tx = x + (w - tw) / 2f
                val ty = y + (h - th) / 2f
                canvas.drawRoundRect(RectF(tx, ty, tx + tw, ty + th), 4f, 4f, fill)
                canvas.drawRoundRect(RectF(tx, ty, tx + tw, ty + th), 4f, 4f, stroke)
                val cr = min(tw, th) * 0.16f
                listOf(0.28f, 0.72f).forEach { frac ->
                    val cx = tx + tw * frac
                    canvas.drawCircle(cx, ty - cr - 2f, cr, stroke)
                    canvas.drawCircle(cx, ty + th + cr + 2f, cr, stroke)
                }
            }
            "kitchen" -> {
                val cd = min(w, h) * 0.24f
                // L-counter top & left
                canvas.drawRect(x + 2f, y + 2f, x + w - 2f, y + 2f + cd, fill)
                canvas.drawRect(x + 2f, y + 2f, x + w - 2f, y + 2f + cd, stroke)
                canvas.drawRect(x + 2f, y + 2f + cd, x + 2f + cd, y + h * 0.80f, fill)
                canvas.drawRect(x + 2f, y + 2f + cd, x + 2f + cd, y + h * 0.80f, stroke)
                // Gas burners
                val br = max(2.2f, cd * 0.20f)
                val sx = x + w * 0.58f
                val sy = y + 2f + cd * 0.5f
                canvas.drawCircle(sx - br * 1.5f, sy, br, stroke)
                canvas.drawCircle(sx + br * 1.5f, sy, br, stroke)
                // Sink rectangle
                canvas.drawRoundRect(RectF(x + 4f, y + h * 0.42f, x + cd - 1f, y + h * 0.66f), 2f, 2f, accentFill)
                canvas.drawRoundRect(RectF(x + 4f, y + h * 0.42f, x + cd - 1f, y + h * 0.66f), 2f, 2f, stroke)
            }
            "bath" -> {
                // WC (top right)
                val wcW = w * 0.28f
                val wcH = h * 0.30f
                val wx = x + w - wcW - pad
                val wy = y + pad
                canvas.drawRect(wx, wy, wx + wcW, wy + wcH * 0.30f, fill)
                canvas.drawRect(wx, wy, wx + wcW, wy + wcH * 0.30f, stroke)
                canvas.drawOval(RectF(wx + wcW * 0.1f, wy + wcH * 0.32f, wx + wcW * 0.9f, wy + wcH), stroke)
                // Washbasin (left)
                val br = min(w, h) * 0.14f
                canvas.drawCircle(x + pad + br, y + h * 0.52f, br, accentFill)
                canvas.drawCircle(x + pad + br, y + h * 0.52f, br, stroke)
                // Shower drain corner (top left)
                val sd = min(w, h) * 0.34f
                canvas.drawRect(x + 2f, y + 2f, x + sd, y + sd, stroke)
                canvas.drawLine(x + 2f, y + 2f, x + sd, y + sd, stroke)
                canvas.drawLine(x + sd, y + 2f, x + 2f, y + sd, stroke)
            }
            "office" -> {
                val dw = w * 0.58f
                val dh = h * 0.24f
                val dx = x + (w - dw) / 2f
                val dy = y + pad
                canvas.drawRect(dx, dy, dx + dw, dy + dh, fill)
                canvas.drawRect(dx, dy, dx + dw, dy + dh, stroke)
                canvas.drawCircle(x + w / 2f, dy + dh + min(w, h) * 0.14f, min(w, h) * 0.10f, stroke)
            }
            "puja" -> {
                val mw = w * 0.52f
                val mh = h * 0.26f
                val mx = x + (w - mw) / 2f
                canvas.drawRect(mx, y + pad, mx + mw, y + pad + mh, accentFill)
                canvas.drawRect(mx, y + pad, mx + mw, y + pad + mh, stroke)
                canvas.drawCircle(x + w / 2f, y + pad + mh * 0.5f, min(mw, mh) * 0.22f, stroke)
            }
            "parking" -> {
                // Top-down car silhouette
                val cw = min(w * 0.58f, h * 0.50f)
                val ch = min(h * 0.72f, cw * 1.95f)
                val cx = x + (w - cw) / 2f
                val cy = y + (h - ch) / 2f
                val carRect = RectF(cx, cy, cx + cw, cy + ch)
                canvas.drawRoundRect(carRect, cw * 0.22f, cw * 0.22f, fill)
                canvas.drawRoundRect(carRect, cw * 0.22f, cw * 0.22f, stroke)
                // Windshield & rear glass
                canvas.drawRoundRect(RectF(cx + cw * 0.14f, cy + ch * 0.22f, cx + cw * 0.86f, cy + ch * 0.36f), 3f, 3f, accentFill)
                canvas.drawRoundRect(RectF(cx + cw * 0.14f, cy + ch * 0.68f, cx + cw * 0.86f, cy + ch * 0.80f), 3f, 3f, accentFill)
                // Side mirrors
                canvas.drawRect(cx - 4f, cy + ch * 0.26f, cx, cy + ch * 0.32f, stroke)
                canvas.drawRect(cx + cw, cy + ch * 0.26f, cx + cw + 4f, cy + ch * 0.32f, stroke)
            }
            "balcony" -> {
                val r = min(w, h) * 0.14f
                if (r >= 3f) {
                    canvas.drawCircle(x + r + 5f, y + h - r - 4f, r, stroke)
                    canvas.drawCircle(x + w - r - 5f, y + h - r - 4f, r, stroke)
                }
                canvas.drawLine(x + 2f, y + h - 4f, x + w - 2f, y + h - 4f, stroke)
            }
            "shop" -> {
                canvas.drawRect(x + pad, y + h * 0.58f, x + w - pad, y + h * 0.72f, fill)
                canvas.drawRect(x + pad, y + h * 0.58f, x + w - pad, y + h * 0.72f, stroke)
            }
            "store" -> {
                val sw = w * 0.22f
                canvas.drawRect(x + 2f, y + pad, x + 2f + sw, y + h - pad, stroke)
                canvas.drawRect(x + w - sw - 2f, y + pad, x + w - 2f, y + h - pad, stroke)
            }
        }
    }

    /**
     * Draws an Architect's Office footer strip with Studio Name, Patna Address, and Mobile Number.
     */
    fun drawOfficeFooterStrip(
        canvas: Canvas,
        project: HouseProject,
        width: Float,
        height: Float,
        stripHeight: Float = 52f,
        dark: Boolean = true,
        logo: Bitmap? = null
    ) {
        val top = height - stripHeight
        val bg = Paint().apply { color = if (dark) Color.parseColor("#0B1426") else Color.parseColor("#0F172A") }
        val line = Paint().apply { color = Color.parseColor("#F59E0B"); strokeWidth = 2.5f }
        canvas.drawRect(0f, top, width, height, bg)
        canvas.drawLine(0f, top, width, top, line)

        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE047")
            textSize = (stripHeight * 0.34f).coerceIn(13f, 22f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = (stripHeight * 0.26f).coerceIn(10f, 16f)
            textAlign = Paint.Align.LEFT
        }
        val right = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = (stripHeight * 0.30f).coerceIn(11f, 18f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val pad = width * 0.025f
        var textStartX = pad
        if (logo != null && !logo.isRecycled) {
            val logoSize = (stripHeight - 10f).coerceAtLeast(22f)
            val lLeft = pad
            val lTop = top + (stripHeight - logoSize) / 2f
            val frameRect = RectF(lLeft, lTop, lLeft + logoSize, lTop + logoSize)
            canvas.drawRoundRect(
                frameRect,
                6f,
                6f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            )
            canvas.drawRoundRect(
                frameRect,
                6f,
                6f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F59E0B")
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f
                }
            )
            val inset = 2f
            canvas.drawBitmap(
                logo,
                null,
                RectF(lLeft + inset, lTop + inset, lLeft + logoSize - inset, lTop + logoSize - inset),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            textStartX = lLeft + logoSize + max(10f, pad * 0.55f)
        }

        canvas.drawText(
            "${StudioOfficeInfo.NAME.uppercase()}  •  ${StudioOfficeInfo.TAGLINE}",
            textStartX,
            top + stripHeight * 0.42f,
            bold
        )
        canvas.drawText(
            project.officeAddress,
            textStartX,
            top + stripHeight * 0.80f,
            body
        )
        canvas.drawText(
            "MOB: ${project.officeMobile}",
            width - pad,
            top + stripHeight * 0.62f,
            right
        )
    }
}
