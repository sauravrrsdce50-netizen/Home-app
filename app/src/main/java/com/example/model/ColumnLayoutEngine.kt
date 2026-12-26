package com.example.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

data class GridAxis(
    val label: String,
    val coordFt: Float
)

data class ColumnMarkingPlan(
    val columns: List<CustomColumn>,
    val gridX: List<GridAxis>,
    val gridY: List<GridAxis>,
    val widthIn: Float,
    val depthIn: Float
)

/**
 * Computes structural RCC column positions snapped cleanly to plot corners,
 * outer wall junctions, and interior wall intersections — avoiding floating columns
 * inside rooms or across doorways — aligned to labeled X/Y centre-line grids (A,B,C / 1,2,3).
 */
object ColumnLayoutEngine {

    private fun r2(v: Float): Float = round(v * 100f) / 100f

    fun resolve(project: HouseProject): ColumnMarkingPlan {
        val baseCols = if (project.customColumns.isNotEmpty()) {
            project.customColumns.mapIndexed { idx, col ->
                col.copy(
                    label = col.label.ifBlank { "C${idx + 1}" },
                    x = col.x.coerceIn(0f, project.plotW),
                    y = col.y.coerceIn(0f, project.plotL),
                    widthIn = col.widthIn.coerceIn(6f, 36f),
                    depthIn = col.depthIn.coerceIn(6f, 36f)
                )
            }
        } else {
            generateAutoColumns(project)
        }

        val gridX = buildGridAxes(baseCols.map { it.x }, project.plotW, isX = true)
        val gridY = buildGridAxes(baseCols.map { it.y }, project.plotL, isX = false)

        return ColumnMarkingPlan(
            columns = baseCols,
            gridX = gridX,
            gridY = gridY,
            widthIn = project.columnWidthIn.coerceIn(6f, 36f),
            depthIn = project.columnDepthIn.coerceIn(6f, 36f)
        )
    }

    fun generateAutoColumns(project: HouseProject): List<CustomColumn> {
        val plotW = project.plotW.coerceAtLeast(5f)
        val plotL = project.plotL.coerceAtLeast(5f)
        val blocks = project.blocksForFloor(0)
            .filter { it.type != "gate" && it.type != "column" }

        // If user explicitly placed standalone column blocks on the plan, include those first
        val manualBlocks = project.blocksForFloor(0).filter { it.type == "column" }
        val candidates = mutableListOf<Pair<Float, Float>>()

        // 1. Always include the 4 outer plot corners
        candidates += 0f to 0f
        candidates += plotW to 0f
        candidates += 0f to plotL
        candidates += plotW to plotL

        // 2. Collect X and Y wall lines from Ground Floor blocks
        val rawXs = mutableListOf(0f, plotW)
        val rawYs = mutableListOf(0f, plotL)
        for (b in blocks) {
            rawXs += b.x
            rawXs += b.x + b.w
            rawYs += b.y
            rawYs += b.y + b.h
        }

        // Cluster nearby wall lines within 1.5 ft so slightly offset rooms share a clean structural grid
        val xLines = clusterCoords(rawXs, tol = 1.6f, maxSpan = plotW)
        val yLines = clusterCoords(rawYs, tol = 1.6f, maxSpan = plotL)

        // Subdivide oversized structural bays (> 14.5 ft) with intermediate grid lines
        val finalXs = subdivideLargeBays(xLines, maxBay = 14.5f)
        val finalYs = subdivideLargeBays(yLines, maxBay = 14.5f)

        // 3. Place columns on structural wall corners / intersections (preferring real wall junctions)
        for (gy in finalYs) {
            for (gx in finalXs) {
                val isCorner = (gx <= 0.6f || gx >= plotW - 0.6f) && (gy <= 0.6f || gy >= plotL - 0.6f)
                val isPerimeter = gx <= 0.6f || gx >= plotW - 0.6f || gy <= 0.6f || gy >= plotL - 0.6f

                // Count how many room corners touch this intersection
                var cornerHits = 0
                for (b in blocks) {
                    val onX = abs(b.x - gx) <= 1.8f || abs(b.x + b.w - gx) <= 1.8f
                    val onY = abs(b.y - gy) <= 1.8f || abs(b.y + b.h - gy) <= 1.8f
                    if (onX && onY) cornerHits++
                }

                // Skip interior points that fall cleanly inside an open room (avoid floating columns)
                val insideOpenRoom = blocks.any { b ->
                    val insideX = gx > b.x + 1.4f && gx < b.x + b.w - 1.4f
                    val insideY = gy > b.y + 1.4f && gy < b.y + b.h - 1.4f
                    insideX && insideY
                }

                // Also skip points sitting dead-on a block's doorway opening
                val blocksDoor = blocks.any { b ->
                    b.door != BlockSide.NONE && b.type != "passage" && b.type != "parking" &&
                        isPointNearDoor(b, gx, gy)
                }

                val shouldPlace = when {
                    isCorner -> true
                    manualBlocks.any { abs(it.x + it.w / 2f - gx) < 2f && abs(it.y + it.h / 2f - gy) < 2f } -> true
                    insideOpenRoom || blocksDoor -> false
                    isPerimeter && (cornerHits >= 1 || hasLargeGapNearby(gx, gy, finalXs, finalYs)) -> true
                    !isPerimeter && cornerHits >= 2 -> true
                    !isPerimeter && cornerHits >= 1 && plotW >= 18f && plotL >= 24f && hasLargeGapNearby(gx, gy, finalXs, finalYs) -> true
                    else -> false
                }

                if (shouldPlace) {
                    candidates += r2(gx) to r2(gy)
                }
            }
        }

        // Include any explicit user-dropped RCC column blocks
        manualBlocks.forEach { mb ->
            candidates += r2(mb.x + mb.w / 2f) to r2(mb.y + mb.h / 2f)
        }

        // 4. Deduplicate candidates closer than 3.2 ft (keep corners first)
        val merged = mutableListOf<Pair<Float, Float>>()
        for (pt in candidates) {
            if (merged.none { abs(it.first - pt.first) < 3.2f && abs(it.second - pt.second) < 3.2f }) {
                merged += pt
            }
        }

        // Sort top-to-bottom (Y asc), left-to-right (X asc) so C1..Cn read like an engineering drawing
        val sorted = merged.sortedWith(
            compareBy<Pair<Float, Float>> { (it.second / 2.5f).toInt() }.thenBy { it.first }
        )

        return sorted.mapIndexed { idx, (cx, cy) ->
            CustomColumn(
                id = "col_${idx + 1}",
                label = "C${idx + 1}",
                x = r2(cx.coerceIn(0f, plotW)),
                y = r2(cy.coerceIn(0f, plotL)),
                widthIn = project.columnWidthIn.coerceIn(6f, 36f),
                depthIn = project.columnDepthIn.coerceIn(6f, 36f),
                isCustom = false
            )
        }
    }

    private fun isPointNearDoor(b: RoomBlock, px: Float, py: Float): Boolean {
        val ratio = b.doorOffsetRatio.coerceIn(0.12f, 0.88f)
        val dw = b.doorWidthFt
        val tol = 0.7f
        return when (b.door) {
            BlockSide.TOP -> {
                val center = b.x + b.w * ratio
                abs(py - b.y) <= tol && px in (center - dw / 2f - 0.3f)..(center + dw / 2f + 0.3f)
            }
            BlockSide.BOTTOM -> {
                val center = b.x + b.w * ratio
                abs(py - (b.y + b.h)) <= tol && px in (center - dw / 2f - 0.3f)..(center + dw / 2f + 0.3f)
            }
            BlockSide.LEFT -> {
                val center = b.y + b.h * ratio
                abs(px - b.x) <= tol && py in (center - dw / 2f - 0.3f)..(center + dw / 2f + 0.3f)
            }
            BlockSide.RIGHT -> {
                val center = b.y + b.h * ratio
                abs(px - (b.x + b.w)) <= tol && py in (center - dw / 2f - 0.3f)..(center + dw / 2f + 0.3f)
            }
            BlockSide.NONE -> false
        }
    }

    private fun hasLargeGapNearby(gx: Float, gy: Float, xs: List<Float>, ys: List<Float>): Boolean {
        val xIdx = xs.indexOfFirst { abs(it - gx) < 0.2f }
        val yIdx = ys.indexOfFirst { abs(it - gy) < 0.2f }
        val xGap = max(
            if (xIdx > 0) gx - xs[xIdx - 1] else 0f,
            if (xIdx >= 0 && xIdx < xs.lastIndex) xs[xIdx + 1] - gx else 0f
        )
        val yGap = max(
            if (yIdx > 0) gy - ys[yIdx - 1] else 0f,
            if (yIdx >= 0 && yIdx < ys.lastIndex) ys[yIdx + 1] - gy else 0f
        )
        return xGap >= 9f || yGap >= 9f
    }

    private fun clusterCoords(raw: List<Float>, tol: Float, maxSpan: Float): List<Float> {
        val sorted = raw.map { it.coerceIn(0f, maxSpan) }.sorted()
        val clusters = mutableListOf<MutableList<Float>>()
        for (v in sorted) {
            val last = clusters.lastOrNull()
            if (last == null || v - last.average().toFloat() > tol) {
                clusters += mutableListOf(v)
            } else {
                last += v
            }
        }
        return clusters.mapIndexed { idx, grp ->
            when {
                idx == 0 -> 0f
                idx == clusters.lastIndex -> maxSpan
                else -> r2(grp.average().toFloat())
            }
        }.distinct()
    }

    private fun subdivideLargeBays(lines: List<Float>, maxBay: Float): List<Float> {
        if (lines.size < 2) return lines
        val out = mutableListOf<Float>()
        for (i in 0 until lines.lastIndex) {
            val a = lines[i]
            val b = lines[i + 1]
            out += a
            val span = b - a
            if (span > maxBay) {
                val segs = kotlin.math.ceil(span / maxBay).toInt().coerceAtLeast(2)
                for (k in 1 until segs) {
                    out += r2(a + span * (k.toFloat() / segs))
                }
            }
        }
        out += lines.last()
        return out
    }

    private fun buildGridAxes(coords: List<Float>, maxSpan: Float, isX: Boolean): List<GridAxis> {
        val merged = clusterCoords(coords + listOf(0f, maxSpan), tol = 1.4f, maxSpan = maxSpan)
        return merged.mapIndexed { idx, c ->
            val label = if (isX) {
                if (idx < 26) "${'A' + idx}" else "A${idx - 25}"
            } else {
                "${idx + 1}"
            }
            GridAxis(label = label, coordFt = r2(c))
        }
    }
}
