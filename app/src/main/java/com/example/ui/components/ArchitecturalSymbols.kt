package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.model.BlockSide
import com.example.model.ColumnMarkingPlan
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.StudioOfficeInfo
import com.example.model.WallTopologyEngine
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
        accentArgb: Int,
        drawRoomWalls: Boolean = true
    ) {
        val left = ox + b.x * scale
        val top = oy + b.y * scale
        val bw = b.w * scale
        val bh = b.h * scale
        val openType = b.type == "parking" || b.type == "gate" || b.type == "passage" || b.type == "ots" || b.type == "column"
        val maxWtPx = min(bw, bh) * 0.22f
        val wtPx = if (!openType && b.wallThickness > 0.05f && maxWtPx >= 2f) {
            (b.wallThickness * scale).coerceIn(2f, maxWtPx)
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

        if (drawRoomWalls) {
            // Legacy per-room double-line walls
            if (wtPx >= 2f && bw > wtPx * 2.5f && bh > wtPx * 2.5f) {
                val wallFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = wallFillArgb
                    style = Paint.Style.FILL
                }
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
        } else if (isSelected || openType) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSelected) accentArgb else Color.argb(120, Color.red(wallColorArgb), Color.green(wallColorArgb), Color.blue(wallColorArgb))
                style = Paint.Style.STROKE
                strokeWidth = if (isSelected) 3.2f else 1.1f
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

    /**
     * Draws deduplicated canonical single-thickness masonry walls for a floor using [WallTopologyEngine].
     * Adjacent common room walls are drawn ONCE at uniform `innerWallInches`, and perimeter walls
     * sit flush inside the plot boundary at `outerWallInches` with clean door/window cutouts.
     */
    fun drawUniformWalls(
        canvas: Canvas,
        project: HouseProject,
        floorIndex: Int,
        ox: Float,
        oy: Float,
        scale: Float,
        wallColorArgb: Int,
        wallFillArgb: Int
    ) {
        val topology = WallTopologyEngine.build(project, floorIndex)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = wallFillArgb
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = wallColorArgb
            style = Paint.Style.STROKE
            strokeWidth = max(1.0f, scale * 0.055f)
        }
        for (wall in topology.walls) {
            val solids = WallTopologyEngine.subtractOpenings(wall, topology.openings)
            for ((s0, s1) in solids) {
                val r = if (wall.horizontal) {
                    RectF(
                        ox + s0 * scale,
                        oy + wall.bandStartFt * scale,
                        ox + s1 * scale,
                        oy + wall.bandEndFt * scale
                    )
                } else {
                    RectF(
                        ox + wall.bandStartFt * scale,
                        oy + s0 * scale,
                        ox + wall.bandEndFt * scale,
                        oy + s1 * scale
                    )
                }
                canvas.drawRect(r, fillPaint)
                canvas.drawRect(r, strokePaint)
            }
        }
    }

    /**
     * Draws door swing arcs and triple-line windows on top of deduplicated uniform walls.
     */
    fun drawBlockOpenings(
        canvas: Canvas,
        b: RoomBlock,
        ox: Float,
        oy: Float,
        scale: Float,
        dark: Boolean,
        innerWallInches: Float,
        outerWallInches: Float,
        plotW: Float,
        plotL: Float
    ) {
        val openType = b.type == "parking" || b.type == "gate" || b.type == "passage" || b.type == "ots" || b.type == "column"
        if (openType && b.window == BlockSide.NONE) return
        val left = ox + b.x * scale
        val top = oy + b.y * scale
        val bw = b.w * scale
        val bh = b.h * scale
        val maskBg = if (dark) Color.parseColor("#0A1F3D") else Color.parseColor("#F8FAFC")

        fun wallThickPx(side: BlockSide): Float {
            val isOuter = when (side) {
                BlockSide.TOP -> b.y <= 0.45f
                BlockSide.BOTTOM -> b.y + b.h >= plotL - 0.45f
                BlockSide.LEFT -> b.x <= 0.45f
                BlockSide.RIGHT -> b.x + b.w >= plotW - 0.45f
                BlockSide.NONE -> false
            }
            val inches = if (isOuter) outerWallInches else innerWallInches
            return max(2f, (inches / 12f) * scale)
        }

        if (b.door != BlockSide.NONE && !openType) {
            drawDoorSymbol(canvas, b, left, top, bw, bh, wallThickPx(b.door), scale, dark, maskBg)
        }
        if (b.window != BlockSide.NONE && b.type != "column") {
            drawWindowSymbol(canvas, b, left, top, bw, bh, wallThickPx(b.window), scale, dark, maskBg)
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
        val usableLen = sideLen - wtPx * 2.2f
        if (usableLen < 10f) return
        val dw = (b.doorWidthFt * scale).coerceIn(10f, usableLen)
        val ratio = b.doorOffsetRatio.coerceIn(0.12f, 0.88f)
        val freeTravel = max(0f, usableLen - dw)
        val normalizedPos = ((ratio - 0.12f) / 0.76f).coerceIn(0f, 1f)
        val startOffset = wtPx * 1.1f + freeTravel * normalizedPos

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

        val swingSign = if (b.doorSwingIn) 1f else -1f
        val dtype = b.doorType.lowercase()

        when (b.door) {
            BlockSide.BOTTOM -> {
                val x0 = left + startOffset
                val x1 = x0 + dw
                val yWallOut = top + bh
                val yWallIn = top + bh - wtPx
                val yHinge = if (b.doorSwingIn) yWallIn else yWallOut
                canvas.drawRect(x0, yWallIn - 1f, x1, yWallOut + 1f, maskPaint)
                when (dtype) {
                    "arch" -> {
                        canvas.drawLine(x0, yWallIn, x1, yWallIn, arcPaint)
                        canvas.drawLine(x0, yWallOut, x1, yWallOut, arcPaint)
                    }
                    "sliding" -> {
                        val ym = (yWallIn + yWallOut) / 2f
                        canvas.drawLine(x0, ym - 1.5f, x0 + dw * 0.62f, ym - 1.5f, leafPaint)
                        canvas.drawLine(x0 + dw * 0.38f, ym + 1.5f, x1, ym + 1.5f, leafPaint)
                    }
                    "double" -> {
                        val r = dw / 2f
                        val yTip = yHinge - r * swingSign
                        canvas.drawLine(x0, yHinge, x0, yTip, leafPaint)
                        canvas.drawLine(x1, yHinge, x1, yTip, leafPaint)
                        canvas.drawArc(RectF(x0 - r, yHinge - r, x0 + r, yHinge + r), if (b.doorSwingIn) 270f else 0f, 90f, false, arcPaint)
                        canvas.drawArc(RectF(x1 - r, yHinge - r, x1 + r, yHinge + r), if (b.doorSwingIn) 180f else 90f, 90f, false, arcPaint)
                    }
                    else -> {
                        val yTip = yHinge - dw * swingSign
                        val hX = if (b.doorMirrored) x1 else x0
                        val startDeg = when {
                            b.doorSwingIn && !b.doorMirrored -> 270f
                            b.doorSwingIn && b.doorMirrored -> 180f
                            !b.doorSwingIn && !b.doorMirrored -> 0f
                            else -> 90f
                        }
                        canvas.drawLine(hX, yHinge, hX, yTip, leafPaint)
                        canvas.drawArc(RectF(hX - dw, yHinge - dw, hX + dw, yHinge + dw), startDeg, 90f, false, arcPaint)
                    }
                }
            }
            BlockSide.TOP -> {
                val x0 = left + startOffset
                val x1 = x0 + dw
                val yWallOut = top
                val yWallIn = top + wtPx
                val yHinge = if (b.doorSwingIn) yWallIn else yWallOut
                canvas.drawRect(x0, yWallOut - 1f, x1, yWallIn + 1f, maskPaint)
                when (dtype) {
                    "arch" -> {
                        canvas.drawLine(x0, yWallIn, x1, yWallIn, arcPaint)
                        canvas.drawLine(x0, yWallOut, x1, yWallOut, arcPaint)
                    }
                    "sliding" -> {
                        val ym = (yWallIn + yWallOut) / 2f
                        canvas.drawLine(x0, ym - 1.5f, x0 + dw * 0.62f, ym - 1.5f, leafPaint)
                        canvas.drawLine(x0 + dw * 0.38f, ym + 1.5f, x1, ym + 1.5f, leafPaint)
                    }
                    "double" -> {
                        val r = dw / 2f
                        val yTip = yHinge + r * swingSign
                        canvas.drawLine(x0, yHinge, x0, yTip, leafPaint)
                        canvas.drawLine(x1, yHinge, x1, yTip, leafPaint)
                        canvas.drawArc(RectF(x0 - r, yHinge - r, x0 + r, yHinge + r), if (b.doorSwingIn) 0f else 270f, 90f, false, arcPaint)
                        canvas.drawArc(RectF(x1 - r, yHinge - r, x1 + r, yHinge + r), if (b.doorSwingIn) 90f else 180f, 90f, false, arcPaint)
                    }
                    else -> {
                        val yTip = yHinge + dw * swingSign
                        val hX = if (b.doorMirrored) x1 else x0
                        val startDeg = when {
                            b.doorSwingIn && !b.doorMirrored -> 0f
                            b.doorSwingIn && b.doorMirrored -> 90f
                            !b.doorSwingIn && !b.doorMirrored -> 270f
                            else -> 180f
                        }
                        canvas.drawLine(hX, yHinge, hX, yTip, leafPaint)
                        canvas.drawArc(RectF(hX - dw, yHinge - dw, hX + dw, yHinge + dw), startDeg, 90f, false, arcPaint)
                    }
                }
            }
            BlockSide.LEFT -> {
                val y0 = top + startOffset
                val y1 = y0 + dw
                val xWallOut = left
                val xWallIn = left + wtPx
                val xHinge = if (b.doorSwingIn) xWallIn else xWallOut
                canvas.drawRect(xWallOut - 1f, y0, xWallIn + 1f, y1, maskPaint)
                when (dtype) {
                    "arch" -> {
                        canvas.drawLine(xWallIn, y0, xWallIn, y1, arcPaint)
                        canvas.drawLine(xWallOut, y0, xWallOut, y1, arcPaint)
                    }
                    "sliding" -> {
                        val xm = (xWallIn + xWallOut) / 2f
                        canvas.drawLine(xm - 1.5f, y0, xm - 1.5f, y0 + dw * 0.62f, leafPaint)
                        canvas.drawLine(xm + 1.5f, y0 + dw * 0.38f, xm + 1.5f, y1, leafPaint)
                    }
                    "double" -> {
                        val r = dw / 2f
                        val xTip = xHinge + r * swingSign
                        canvas.drawLine(xHinge, y0, xTip, y0, leafPaint)
                        canvas.drawLine(xHinge, y1, xTip, y1, leafPaint)
                        canvas.drawArc(RectF(xHinge - r, y0 - r, xHinge + r, y0 + r), if (b.doorSwingIn) 0f else 90f, 90f, false, arcPaint)
                        canvas.drawArc(RectF(xHinge - r, y1 - r, xHinge + r, y1 + r), if (b.doorSwingIn) 270f else 180f, 90f, false, arcPaint)
                    }
                    else -> {
                        val xTip = xHinge + dw * swingSign
                        val hY = if (b.doorMirrored) y1 else y0
                        val startDeg = when {
                            b.doorSwingIn && !b.doorMirrored -> 0f
                            b.doorSwingIn && b.doorMirrored -> 270f
                            !b.doorSwingIn && !b.doorMirrored -> 90f
                            else -> 180f
                        }
                        canvas.drawLine(xHinge, hY, xTip, hY, leafPaint)
                        canvas.drawArc(RectF(xHinge - dw, hY - dw, xHinge + dw, hY + dw), startDeg, 90f, false, arcPaint)
                    }
                }
            }
            BlockSide.RIGHT -> {
                val y0 = top + startOffset
                val y1 = y0 + dw
                val xWallOut = left + bw
                val xWallIn = left + bw - wtPx
                val xHinge = if (b.doorSwingIn) xWallIn else xWallOut
                canvas.drawRect(xWallIn - 1f, y0, xWallOut + 1f, y1, maskPaint)
                when (dtype) {
                    "arch" -> {
                        canvas.drawLine(xWallIn, y0, xWallIn, y1, arcPaint)
                        canvas.drawLine(xWallOut, y0, xWallOut, y1, arcPaint)
                    }
                    "sliding" -> {
                        val xm = (xWallIn + xWallOut) / 2f
                        canvas.drawLine(xm - 1.5f, y0, xm - 1.5f, y0 + dw * 0.62f, leafPaint)
                        canvas.drawLine(xm + 1.5f, y0 + dw * 0.38f, xm + 1.5f, y1, leafPaint)
                    }
                    "double" -> {
                        val r = dw / 2f
                        val xTip = xHinge - r * swingSign
                        canvas.drawLine(xHinge, y0, xTip, y0, leafPaint)
                        canvas.drawLine(xHinge, y1, xTip, y1, leafPaint)
                        canvas.drawArc(RectF(xHinge - r, y0 - r, xHinge + r, y0 + r), if (b.doorSwingIn) 90f else 0f, 90f, false, arcPaint)
                        canvas.drawArc(RectF(xHinge - r, y1 - r, xHinge + r, y1 + r), if (b.doorSwingIn) 180f else 270f, 90f, false, arcPaint)
                    }
                    else -> {
                        val xTip = xHinge - dw * swingSign
                        val hY = if (b.doorMirrored) y1 else y0
                        val startDeg = when {
                            b.doorSwingIn && !b.doorMirrored -> 90f
                            b.doorSwingIn && b.doorMirrored -> 180f
                            !b.doorSwingIn && !b.doorMirrored -> 0f
                            else -> 270f
                        }
                        canvas.drawLine(xHinge, hY, xTip, hY, leafPaint)
                        canvas.drawArc(RectF(xHinge - dw, hY - dw, xHinge + dw, hY + dw), startDeg, 90f, false, arcPaint)
                    }
                }
            }
            BlockSide.NONE -> Unit
        }
    }

    /**
     * Draws architectural 1-way (straight) or 2-way (dog-legged / U-shape with mid-landing & return flight) staircase plan symbol.
     */
    fun drawStairPlanDetails(
        canvas: Canvas,
        b: RoomBlock,
        left: Float,
        top: Float,
        bw: Float,
        bh: Float,
        scale: Float,
        wallColorArgb: Int,
        accentArgb: Int
    ) {
        val treadP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, Color.red(wallColorArgb), Color.green(wallColorArgb), Color.blue(wallColorArgb))
            strokeWidth = max(1.0f, scale * 0.05f)
        }
        val arrowP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            strokeWidth = max(1.6f, scale * 0.09f)
            strokeCap = Paint.Cap.ROUND
        }
        val vertical = bh >= bw
        val isTwoWay = b.stairType.equals("two_way", ignoreCase = true)

        if (!isTwoWay) {
            val steps = max(4, (max(b.w, b.h) / 0.9f).toInt())
            if (vertical) {
                for (i in 1 until steps) {
                    val yy = top + (bh / steps) * i
                    canvas.drawLine(left, yy, left + bw, yy, treadP)
                }
                val mx = left + bw / 2f
                val ay0 = top + bh - min(bh * 0.12f, 0.8f * scale)
                val ay1 = top + min(bh * 0.12f, 0.8f * scale)
                canvas.drawLine(mx, ay0, mx, ay1, arrowP)
                val ah = max(4f, min(bw * 0.16f, 0.55f * scale))
                canvas.drawLine(mx, ay1, mx - ah, ay1 + ah, arrowP)
                canvas.drawLine(mx, ay1, mx + ah, ay1 + ah, arrowP)
            } else {
                for (i in 1 until steps) {
                    val xx = left + (bw / steps) * i
                    canvas.drawLine(xx, top, xx, top + bh, treadP)
                }
                val my = top + bh / 2f
                val ax0 = left + min(bw * 0.12f, 0.8f * scale)
                val ax1 = left + bw - min(bw * 0.12f, 0.8f * scale)
                canvas.drawLine(ax0, my, ax1, my, arrowP)
                val ah = max(4f, min(bh * 0.16f, 0.55f * scale))
                canvas.drawLine(ax1, my, ax1 - ah, my - ah, arrowP)
                canvas.drawLine(ax1, my, ax1 - ah, my + ah, arrowP)
            }
            return
        }

        // 2-Way Dog-Legged Staircase: opposing flights separated by spine line + mid-landing at far end
        val landingFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(40, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb))
            style = Paint.Style.FILL
        }
        if (vertical) {
            val landH = (bh * 0.25f).coerceIn(min(bh * 0.4f, 12f), max(12f, bh * 0.30f))
            val runH = max(8f, bh - landH)
            val midX = left + bw / 2f
            val landBottom = top + landH
            canvas.drawRect(left, top, left + bw, landBottom, landingFill)
            canvas.drawLine(left, landBottom, left + bw, landBottom, treadP)
            canvas.drawLine(midX, landBottom, midX, top + bh, arrowP)
            val steps = max(4, ((runH / max(1f, scale)) / 0.88f).toInt())
            for (i in 1 until steps) {
                val yy = landBottom + (runH / steps) * i
                canvas.drawLine(left, yy, left + bw, yy, treadP)
            }
            val ah = max(3.5f, min(bw * 0.10f, 0.45f * scale))
            // Flight 1 (left) UP toward mid-landing
            val f1x = left + bw * 0.25f
            val yBot = top + bh - min(runH * 0.12f, 0.6f * scale)
            val yTop = landBottom + min(runH * 0.12f, 0.6f * scale)
            canvas.drawLine(f1x, yBot, f1x, yTop, arrowP)
            canvas.drawLine(f1x, yTop, f1x - ah, yTop + ah, arrowP)
            canvas.drawLine(f1x, yTop, f1x + ah, yTop + ah, arrowP)
            // Flight 2 (right) return DOWN toward next floor
            val f2x = left + bw * 0.75f
            canvas.drawLine(f2x, yTop, f2x, yBot, arrowP)
            canvas.drawLine(f2x, yBot, f2x - ah, yBot - ah, arrowP)
            canvas.drawLine(f2x, yBot, f2x + ah, yBot - ah, arrowP)
        } else {
            val landW = (bw * 0.25f).coerceIn(min(bw * 0.4f, 12f), max(12f, bw * 0.30f))
            val runW = max(8f, bw - landW)
            val midY = top + bh / 2f
            val landLeft = left + runW
            canvas.drawRect(landLeft, top, left + bw, top + bh, landingFill)
            canvas.drawLine(landLeft, top, landLeft, top + bh, treadP)
            canvas.drawLine(left, midY, landLeft, midY, arrowP)
            val steps = max(4, ((runW / max(1f, scale)) / 0.88f).toInt())
            for (i in 1 until steps) {
                val xx = left + (runW / steps) * i
                canvas.drawLine(xx, top, xx, top + bh, treadP)
            }
            val ah = max(3.5f, min(bh * 0.10f, 0.45f * scale))
            // Flight 1 (top) RIGHT toward mid-landing
            val f1y = top + bh * 0.25f
            val xL = left + min(runW * 0.12f, 0.6f * scale)
            val xR = landLeft - min(runW * 0.12f, 0.6f * scale)
            canvas.drawLine(xL, f1y, xR, f1y, arrowP)
            canvas.drawLine(xR, f1y, xR - ah, f1y - ah, arrowP)
            canvas.drawLine(xR, f1y, xR - ah, f1y + ah, arrowP)
            // Flight 2 (bottom) return LEFT toward next floor
            val f2y = top + bh * 0.75f
            canvas.drawLine(xR, f2y, xL, f2y, arrowP)
            canvas.drawLine(xL, f2y, xL + ah, f2y - ah, arrowP)
            canvas.drawLine(xL, f2y, xL + ah, f2y + ah, arrowP)
        }
    }

    /**
     * Draws accurately positioned RCC Columns (C1..Cn) and optional X/Y centre-line grid axes & bubbles.
     * Reused identically by 2D Studio Canvas and the PDF "COLUMN MARKING" sheet.
     */
    fun drawColumnOverlay(
        canvas: Canvas,
        plan: ColumnMarkingPlan,
        ox: Float,
        oy: Float,
        plotW: Float,
        plotL: Float,
        scale: Float,
        dark: Boolean,
        showGrid: Boolean = true,
        showLabels: Boolean = true
    ) {
        val gridCol = if (dark) Color.argb(120, 248, 113, 113) else Color.argb(135, 220, 38, 38)
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gridCol
            strokeWidth = max(0.8f, scale * 0.045f)
            pathEffect = DashPathEffect(floatArrayOf(12f, 5f, 3f, 5f), 0f)
        }
        val bubbleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.parseColor("#F87171") else Color.parseColor("#DC2626")
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
        }
        val bubbleText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.parseColor("#FCA5A5") else Color.parseColor("#B91C1C")
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = (scale * 0.55f).coerceIn(7f, 13f)
        }

        if (showGrid) {
            val ext = max(14f, scale * 1.4f)
            val r = (scale * 0.56f).coerceIn(7f, 13f)
            plan.gridX.forEach { gx ->
                val sx = ox + gx.coordFt * scale
                canvas.drawLine(sx, oy - ext, sx, oy + plotL * scale + ext * 0.6f, gridPaint)
                canvas.drawCircle(sx, oy - ext - r, r, bubbleStroke)
                canvas.drawText(gx.label, sx, oy - ext - r + bubbleText.textSize * 0.34f, bubbleText)
            }
            plan.gridY.forEach { gy ->
                val sy = oy + gy.coordFt * scale
                canvas.drawLine(ox - ext, sy, ox + plotW * scale + ext * 0.6f, sy, gridPaint)
                canvas.drawCircle(ox - ext - r, sy, r, bubbleStroke)
                canvas.drawText(gy.label, ox - ext - r, sy + bubbleText.textSize * 0.34f, bubbleText)
            }
        }

        val colFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.parseColor("#EF4444") else Color.parseColor("#1E293B")
            style = Paint.Style.FILL
        }
        val colEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.WHITE else Color.parseColor("#DC2626")
            style = Paint.Style.STROKE
            strokeWidth = max(1.0f, scale * 0.06f)
        }
        val hatchP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.argb(185, 255, 255, 255) else Color.argb(190, 248, 113, 113)
            strokeWidth = 0.9f
        }
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.parseColor("#FEF08A") else Color.parseColor("#B91C1C")
            textSize = (scale * 0.45f).coerceIn(6f, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }

        val plotLeft = ox
        val plotTop = oy
        val plotRight = ox + plotW * scale
        val plotBottom = oy + plotL * scale

        for (col in plan.columns) {
            val cw = max(5f, (col.widthIn / 12f) * scale)
            val ch = max(5f, (col.depthIn / 12f) * scale)
            // Clamp every column strictly inside the plot boundary so perimeter columns sit flush inside!
            val left = (ox + col.x * scale - cw / 2f).coerceIn(plotLeft, max(plotLeft, plotRight - cw))
            val top = (oy + col.y * scale - ch / 2f).coerceIn(plotTop, max(plotTop, plotBottom - ch))
            val right = left + cw
            val bottom = top + ch
            canvas.drawRect(left, top, right, bottom, colFill)
            canvas.drawLine(left, top, right, bottom, hatchP)
            canvas.drawLine(right, top, left, bottom, hatchP)
            canvas.drawRect(left, top, right, bottom, colEdge)
            if (showLabels) {
                val tx = if (col.x > plotW - 2f) left - lblPaint.measureText(col.label) - 3f else right + 3f
                val ty = if (col.y < 1.5f) bottom + lblPaint.textSize * 0.9f else top - 2f
                canvas.drawText(col.label, tx, ty, lblPaint)
            }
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
