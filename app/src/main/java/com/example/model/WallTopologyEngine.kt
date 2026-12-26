package com.example.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Canonical deduplicated architectural wall segment in plot feet coordinates.
 * Every shared boundary between two adjacent rooms is emitted **ONCE** at exact uniform
 * thickness (`innerWallInches`), and every perimeter edge is placed flush inside the plot
 * boundary at `outerWallInches`.
 */
data class WallSegment(
    val horizontal: Boolean,
    /** Center/reference coordinate (Y for horizontal walls, X for vertical walls). */
    val coordFt: Float,
    /** Start span along wall axis (X0 for horizontal, Y0 for vertical). */
    val startFt: Float,
    /** End span along wall axis (X1 for horizontal, Y1 for vertical). */
    val endFt: Float,
    /** Wall thickness in feet. */
    val thicknessFt: Float,
    /** True if wall lies along the outer plot perimeter. */
    val isOuter: Boolean,
    /** Actual band start perpendicular to wall axis (Y0 for horizontal, X0 for vertical). */
    val bandStartFt: Float,
    /** Actual band end perpendicular to wall axis (Y1 for horizontal, X1 for vertical). */
    val bandEndFt: Float
)

data class WallOpening(
    val horizontal: Boolean,
    val coordFt: Float,
    val startFt: Float,
    val endFt: Float,
    val isDoor: Boolean,
    val doorType: String = "single",
    val doorSwingIn: Boolean = true,
    val blockSide: BlockSide = BlockSide.NONE
)

data class FloorWallTopology(
    val walls: List<WallSegment>,
    val openings: List<WallOpening>,
    val outerThickFt: Float,
    val innerThickFt: Float
)

/**
 * Merges collinear room edges into shared single-thickness walls and tracks door/window openings
 * so adjacent common room walls are NEVER drawn double-thick.
 */
object WallTopologyEngine {

    private val NON_WALLED_TYPES = setOf("parking", "gate", "passage", "ots", "column")
    private const val COORD_TOL_FT = 0.45f
    private const val MERGE_GAP_FT = 0.15f

    private data class RawEdge(
        val horizontal: Boolean,
        val coord: Float,
        val s0: Float,
        val s1: Float,
        val isOuter: Boolean,
        val isLowSideOuter: Boolean
    )

    fun build(project: HouseProject, floorIndex: Int): FloorWallTopology {
        val plotW = project.plotW.coerceAtLeast(1f)
        val plotL = project.plotL.coerceAtLeast(1f)
        val outerT = (project.outerWallInches / 12f).coerceIn(0.25f, 1.8f)
        val innerT = (project.innerWallInches / 12f).coerceIn(0.18f, 1.2f)

        val blocks = project.blocksForFloor(floorIndex).filter { it.type !in NON_WALLED_TYPES && it.w >= 0.4f && it.h >= 0.4f }
        val rawEdges = mutableListOf<RawEdge>()
        val openings = mutableListOf<WallOpening>()

        for (b in blocks) {
            val x0 = b.x
            val y0 = b.y
            val x1 = b.x + b.w
            val y1 = b.y + b.h

            // Horizontal edges (Top, Bottom)
            val topOuter = abs(y0) <= COORD_TOL_FT
            val botOuter = abs(y1 - plotL) <= COORD_TOL_FT
            rawEdges += RawEdge(true, if (topOuter) 0f else y0, x0, x1, topOuter, topOuter)
            rawEdges += RawEdge(true, if (botOuter) plotL else y1, x0, x1, botOuter, false)

            // Vertical edges (Left, Right)
            val leftOuter = abs(x0) <= COORD_TOL_FT
            val rightOuter = abs(x1 - plotW) <= COORD_TOL_FT
            rawEdges += RawEdge(false, if (leftOuter) 0f else x0, y0, y1, leftOuter, leftOuter)
            rawEdges += RawEdge(false, if (rightOuter) plotW else x1, y0, y1, rightOuter, false)

            if (project.showDoorsWindows) {
                addOpeningIfValid(b, b.door, isDoor = true, plotW = plotW, plotL = plotL, out = openings)
                addOpeningIfValid(b, b.window, isDoor = false, plotW = plotW, plotL = plotL, out = openings)
            }
        }

        val hWalls = mergeEdges(rawEdges.filter { it.horizontal }, plotL, outerT, innerT, horizontal = true)
        val vWalls = mergeEdges(rawEdges.filter { !it.horizontal }, plotW, outerT, innerT, horizontal = false)

        return FloorWallTopology(
            walls = hWalls + vWalls,
            openings = openings,
            outerThickFt = outerT,
            innerThickFt = innerT
        )
    }

    private fun addOpeningIfValid(
        b: RoomBlock,
        side: BlockSide,
        isDoor: Boolean,
        plotW: Float,
        plotL: Float,
        out: MutableList<WallOpening>
    ) {
        if (side == BlockSide.NONE) return
        val horizontal = side == BlockSide.TOP || side == BlockSide.BOTTOM
        val spanStart = if (horizontal) b.x else b.y
        val spanLen = if (horizontal) b.w else b.h
        if (spanLen < 1.8f) return

        val desiredW = if (isDoor) b.doorWidthFt else b.windowWidthFt
        val maxW = max(1.2f, spanLen - 0.5f)
        val openW = desiredW.coerceIn(min(1.4f, maxW), maxW)

        val oStart = if (isDoor) {
            val ratio = b.doorOffsetRatio.coerceIn(0.12f, 0.88f)
            val norm = ((ratio - 0.12f) / 0.76f).coerceIn(0f, 1f)
            spanStart + 0.25f + max(0f, spanLen - 0.5f - openW) * norm
        } else {
            spanStart + (spanLen - openW) * 0.5f
        }
        val oEnd = min(spanStart + spanLen - 0.15f, oStart + openW)
        if (oEnd - oStart < 0.8f) return

        val rawCoord = when (side) {
            BlockSide.TOP -> if (abs(b.y) <= COORD_TOL_FT) 0f else b.y
            BlockSide.BOTTOM -> if (abs(b.y + b.h - plotL) <= COORD_TOL_FT) plotL else b.y + b.h
            BlockSide.LEFT -> if (abs(b.x) <= COORD_TOL_FT) 0f else b.x
            BlockSide.RIGHT -> if (abs(b.x + b.w - plotW) <= COORD_TOL_FT) plotW else b.x + b.w
            BlockSide.NONE -> return
        }

        out += WallOpening(
            horizontal = horizontal,
            coordFt = rawCoord,
            startFt = oStart,
            endFt = oEnd,
            isDoor = isDoor,
            doorType = b.doorType.lowercase(Locale.US),
            doorSwingIn = b.doorSwingIn,
            blockSide = side
        )
    }

    private fun mergeEdges(
        edges: List<RawEdge>,
        axisMax: Float,
        outerT: Float,
        innerT: Float,
        horizontal: Boolean
    ): List<WallSegment> {
        if (edges.isEmpty()) return emptyList()
        val sorted = edges.sortedBy { it.coord }
        val clusters = mutableListOf<MutableList<RawEdge>>()
        for (e in sorted) {
            val last = clusters.lastOrNull()
            if (last == null || abs(e.coord - last.first().coord) > COORD_TOL_FT || e.isOuter != last.first().isOuter) {
                clusters += mutableListOf(e)
            } else {
                last += e
            }
        }

        val out = mutableListOf<WallSegment>()
        for (grp in clusters) {
            val isOuter = grp.any { it.isOuter }
            val avgCoord = grp.map { it.coord }.average().toFloat()
            val snappedCoord = when {
                isOuter && avgCoord <= COORD_TOL_FT -> 0f
                isOuter && abs(avgCoord - axisMax) <= COORD_TOL_FT -> axisMax
                else -> avgCoord
            }
            val thick = if (isOuter) outerT else innerT
            val (bandStart, bandEnd) = when {
                isOuter && snappedCoord <= COORD_TOL_FT -> 0f to thick
                isOuter && abs(snappedCoord - axisMax) <= COORD_TOL_FT -> (axisMax - thick).coerceAtLeast(0f) to axisMax
                else -> (snappedCoord - thick / 2f).coerceAtLeast(0f) to min(axisMax, snappedCoord + thick / 2f)
            }

            // Merge overlapping collinear spans so shared adjacent common room walls are drawn ONCE
            val spans = grp.map { min(it.s0, it.s1) to max(it.s0, it.s1) }.sortedBy { it.first }
            var curS = spans.first().first
            var curE = spans.first().second
            for (i in 1 until spans.size) {
                val (ns, ne) = spans[i]
                if (ns <= curE + MERGE_GAP_FT) {
                    curE = max(curE, ne)
                } else {
                    if (curE - curS >= 0.25f) {
                        out += WallSegment(horizontal, snappedCoord, curS, curE, bandEnd - bandStart, isOuter, bandStart, bandEnd)
                    }
                    curS = ns
                    curE = ne
                }
            }
            if (curE - curS >= 0.25f) {
                out += WallSegment(horizontal, snappedCoord, curS, curE, bandEnd - bandStart, isOuter, bandStart, bandEnd)
            }
        }
        return out
    }

    /**
     * Splits a wall segment into solid sub-spans by subtracting any collinear door/window openings.
     */
    fun subtractOpenings(wall: WallSegment, openings: List<WallOpening>): List<Pair<Float, Float>> {
        val cuts = openings.filter { op ->
            op.horizontal == wall.horizontal &&
                abs(op.coordFt - wall.coordFt) <= COORD_TOL_FT &&
                op.endFt > wall.startFt + 0.05f &&
                op.startFt < wall.endFt - 0.05f
        }.map { op ->
            max(wall.startFt, op.startFt) to min(wall.endFt, op.endFt)
        }.sortedBy { it.first }

        if (cuts.isEmpty()) return listOf(wall.startFt to wall.endFt)

        val solids = mutableListOf<Pair<Float, Float>>()
        var cursor = wall.startFt
        for ((cs, ce) in cuts) {
            if (cs - cursor >= 0.12f) {
                solids += cursor to cs
            }
            cursor = max(cursor, ce)
        }
        if (wall.endFt - cursor >= 0.12f) {
            solids += cursor to wall.endFt
        }
        return solids
    }
}
