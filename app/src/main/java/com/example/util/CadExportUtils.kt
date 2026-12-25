package com.example.util

import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.formatDimension
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin exporters producing industry-standard interchange files:
 * - Wavefront OBJ (`.obj`): imports directly into SketchUp (`File -> Import -> OBJ`) with named multi-floor groups, hollow room walls, slabs, stairs, passages, balconies, and roof parapet.
 * - AutoCAD R12 ASCII DXF (`AC1009`, `.dxf`): opens directly in AutoCAD, DraftSight, BricsCAD, LibreCAD, and DWG converters with named layers (`PLOT_BOUNDARY`, `WALLS`, `ROOMS`, `DOORS`, `WINDOWS`, `STAIRS`, `PASSAGES`, `DIMENSIONS`, `TEXT`).
 */
object CadExportUtils {

    private fun fmt(v: Float): String = String.format(Locale.US, "%.3f", v)

    private fun sanitizeName(raw: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9_]+"), "_").trim('_').ifEmpty { "Block" }

    /**
     * Generates a multi-floor Wavefront OBJ 3D model in feet (Y-up for SketchUp compatibility).
     */
    fun generateSketchUpObj(project: HouseProject): String {
        val sb = StringBuilder()
        sb.appendLine("# Aura design - 3D House Model Export (Wavefront OBJ)")
        sb.appendLine("# Plot: ${fmt(project.plotW)} ft x ${fmt(project.plotL)} ft | Facing: ${project.facing} | Floors: ${project.floors} (G+${project.floors - 1})")
        sb.appendLine("# Units: Feet (1 unit = 1 ft). In SketchUp: File -> Import -> choose OBJ (Units: Feet).")
        sb.appendLine()

        var vertexIndex = 1

        fun addBox(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float) {
            val minX = min(x0, x1)
            val maxX = max(x0, x1)
            val minY = min(y0, y1)
            val maxY = max(y0, y1)
            val minZ = min(z0, z1)
            val maxZ = max(z0, z1)
            if (maxX - minX < 0.01f || maxY - minY < 0.01f || maxZ - minZ < 0.01f) return

            val v = vertexIndex
            // Bottom 4
            sb.appendLine("v ${fmt(minX)} ${fmt(minY)} ${fmt(minZ)}") // v+0
            sb.appendLine("v ${fmt(maxX)} ${fmt(minY)} ${fmt(minZ)}") // v+1
            sb.appendLine("v ${fmt(maxX)} ${fmt(minY)} ${fmt(maxZ)}") // v+2
            sb.appendLine("v ${fmt(minX)} ${fmt(minY)} ${fmt(maxZ)}") // v+3
            // Top 4
            sb.appendLine("v ${fmt(minX)} ${fmt(maxY)} ${fmt(minZ)}") // v+4
            sb.appendLine("v ${fmt(maxX)} ${fmt(maxY)} ${fmt(minZ)}") // v+5
            sb.appendLine("v ${fmt(maxX)} ${fmt(maxY)} ${fmt(maxZ)}") // v+6
            sb.appendLine("v ${fmt(minX)} ${fmt(maxY)} ${fmt(maxZ)}") // v+7

            // Outward-facing quads (right-handed CCW)
            sb.appendLine("f ${v + 0} ${v + 1} ${v + 2} ${v + 3}") // bottom (-Y)
            sb.appendLine("f ${v + 4} ${v + 7} ${v + 6} ${v + 5}") // top (+Y)
            sb.appendLine("f ${v + 0} ${v + 4} ${v + 5} ${v + 1}") // back (-Z)
            sb.appendLine("f ${v + 3} ${v + 2} ${v + 6} ${v + 7}") // front (+Z)
            sb.appendLine("f ${v + 0} ${v + 3} ${v + 7} ${v + 4}") // left (-X)
            sb.appendLine("f ${v + 1} ${v + 5} ${v + 6} ${v + 2}") // right (+X)

            vertexIndex += 8
        }

        val floorH = 10.0f
        val slabT = 0.5f

        // Base plinth slab
        sb.appendLine("o Plinth_Base")
        addBox(-0.5f, 0f, -0.5f, project.plotW + 0.5f, 2.5f, project.plotL + 0.5f)
        sb.appendLine()

        val baseOffsetY = 2.5f

        for (f in 0 until project.floors) {
            val fy = baseOffsetY + f * floorH
            val floorTag = if (f == 0) "GF" else "F$f"

            // Floor slab
            sb.appendLine("o ${floorTag}_Slab")
            addBox(0f, fy, 0f, project.plotW, fy + slabT, project.plotL)
            sb.appendLine()

            val blocks = project.blocksForFloor(f)
            val wallTop = fy + floorH - slabT

            for ((idx, b) in blocks.withIndex()) {
                val objName = "${floorTag}_${sanitizeName(b.label)}_${idx + 1}"
                sb.appendLine("o $objName")

                when (b.type) {
                    "gate" -> {
                        // Gate pillars + slim gate panel
                        addBox(b.x - 0.5f, 0f, b.y, b.x, baseOffsetY + 4.5f, b.y + max(0.6f, b.h))
                        addBox(b.x + b.w, 0f, b.y, b.x + b.w + 0.5f, baseOffsetY + 4.5f, b.y + max(0.6f, b.h))
                        addBox(b.x, 0.2f, b.y + b.h * 0.35f, b.x + b.w, baseOffsetY + 3.8f, b.y + b.h * 0.65f)
                    }
                    "parking" -> {
                        // Open carport floor pad + corner structural columns
                        addBox(b.x, fy + slabT, b.y, b.x + b.w, fy + slabT + 0.15f, b.y + b.h)
                        val col = 0.75f
                        addBox(b.x, fy + slabT, b.y + b.h - col, b.x + col, wallTop, b.y + b.h)
                        addBox(b.x + b.w - col, fy + slabT, b.y + b.h - col, b.x + b.w, wallTop, b.y + b.h)
                    }
                    "passage" -> {
                        // Walkway floor finish + low side guide walls / curbs
                        addBox(b.x, fy + slabT, b.y, b.x + b.w, fy + slabT + 0.12f, b.y + b.h)
                        val t = 0.25f
                        if (b.h >= b.w) {
                            addBox(b.x, fy + slabT, b.y, b.x + t, fy + slabT + 0.6f, b.y + b.h)
                            addBox(b.x + b.w - t, fy + slabT, b.y, b.x + b.w, fy + slabT + 0.6f, b.y + b.h)
                        } else {
                            addBox(b.x, fy + slabT, b.y, b.x + b.w, fy + slabT + 0.6f, b.y + t)
                            addBox(b.x, fy + slabT, b.y + b.h - t, b.x + b.w, fy + slabT + 0.6f, b.y + b.h)
                        }
                    }
                    "balcony" -> {
                        // Balcony deck + 3.2 ft perimeter railing wall
                        addBox(b.x, fy + slabT, b.y, b.x + b.w, fy + slabT + 0.15f, b.y + b.h)
                        val rt = 0.25f
                        val rTop = fy + slabT + 3.2f
                        addBox(b.x, fy + slabT, b.y + b.h - rt, b.x + b.w, rTop, b.y + b.h)
                        addBox(b.x, fy + slabT, b.y, b.x + rt, rTop, b.y + b.h)
                        addBox(b.x + b.w - rt, fy + slabT, b.y, b.x + b.w, rTop, b.y + b.h)
                    }
                    "ots" -> {
                        // Low duct curb
                        val ct = 0.35f
                        val cTop = fy + slabT + 1.5f
                        addBox(b.x, fy + slabT, b.y, b.x + b.w, cTop, b.y + ct)
                        addBox(b.x, fy + slabT, b.y + b.h - ct, b.x + b.w, cTop, b.y + b.h)
                        addBox(b.x, fy + slabT, b.y, b.x + ct, cTop, b.y + b.h)
                        addBox(b.x + b.w - ct, fy + slabT, b.y, b.x + b.w, cTop, b.y + b.h)
                    }
                    "column" -> {
                        addBox(b.x, fy + slabT, b.y, b.x + b.w, wallTop, b.y + b.h)
                    }
                    "stair" -> {
                        // Stepped flight risers + side stringer walls
                        val steps = 12
                        val stepRise = (floorH - slabT) / steps
                        val wt = 0.38f
                        addBox(b.x, fy + slabT, b.y, b.x + wt, wallTop, b.y + b.h)
                        addBox(b.x + b.w - wt, fy + slabT, b.y, b.x + b.w, wallTop, b.y + b.h)
                        val innerX0 = b.x + wt
                        val innerX1 = max(innerX0 + 0.5f, b.x + b.w - wt)
                        val runStep = b.h / steps
                        for (s in 0 until steps) {
                            val sz0 = b.y + b.h - (s + 1) * runStep
                            val sz1 = b.y + b.h - s * runStep
                            val sy1 = fy + slabT + (s + 1) * stepRise
                            addBox(innerX0, fy + slabT, sz0, innerX1, sy1, sz1)
                        }
                    }
                    else -> {
                        // Hollow perimeter walls so rooms read accurately in SketchUp sections
                        val wt = b.wallThickness.coerceIn(0.32f, min(b.w, b.h) * 0.25f)
                        val yBot = fy + slabT
                        // Back (top / -Z)
                        addBox(b.x, yBot, b.y, b.x + b.w, wallTop, b.y + wt)
                        // Front (bottom / +Z)
                        addBox(b.x, yBot, b.y + b.h - wt, b.x + b.w, wallTop, b.y + b.h)
                        // Left (-X)
                        addBox(b.x, yBot, b.y + wt, b.x + wt, wallTop, b.y + b.h - wt)
                        // Right (+X)
                        addBox(b.x + b.w - wt, yBot, b.y + wt, b.x + b.w, wallTop, b.y + b.h - wt)
                    }
                }
                sb.appendLine()
            }
        }

        // Roof slab + parapet
        val roofY = baseOffsetY + project.floors * floorH
        sb.appendLine("o Roof_Slab_And_Parapet")
        addBox(-0.4f, roofY, -0.4f, project.plotW + 0.4f, roofY + slabT, project.plotL + 0.4f)
        val pt = 0.45f
        val pTop = roofY + slabT + 3.0f
        addBox(0f, roofY + slabT, 0f, project.plotW, pTop, pt)
        addBox(0f, roofY + slabT, project.plotL - pt, project.plotW, pTop, project.plotL)
        addBox(0f, roofY + slabT, 0f, pt, pTop, project.plotL)
        addBox(project.plotW - pt, roofY + slabT, 0f, project.plotW, pTop, project.plotL)

        // Staircase Mumty cabin on terrace
        val stair = project.blocksForFloor(0).firstOrNull { it.type == "stair" }
        if (stair != null) {
            sb.appendLine("o Roof_Mumty_Tower")
            val mTop = roofY + slabT + 7.5f
            val wt = 0.42f
            addBox(stair.x, roofY + slabT, stair.y, stair.x + stair.w, mTop, stair.y + wt)
            addBox(stair.x, roofY + slabT, stair.y + stair.h - wt, stair.x + stair.w, mTop, stair.y + stair.h)
            addBox(stair.x, roofY + slabT, stair.y, stair.x + wt, mTop, stair.y + stair.h)
            addBox(stair.x + stair.w - wt, roofY + slabT, stair.y, stair.x + stair.w, mTop, stair.y + stair.h)
            addBox(stair.x - 0.3f, mTop, stair.y - 0.3f, stair.x + stair.w + 0.3f, mTop + 0.4f, stair.y + stair.h + 0.3f)
        }

        return sb.toString()
    }

    /**
     * Generates an ASCII AutoCAD R12 DXF (`AC1009`) drawing with named architectural layers.
     * Opens directly in AutoCAD, DWG FastView, BricsCAD, LibreCAD, and DWG converters.
     */
    fun generateAutoCadDxf(project: HouseProject): String {
        val sb = StringBuilder()
        val floorBlocks = project.currentBlocks
        val plotW = project.plotW
        val plotL = project.plotL

        // Helper: DXF Y-axis goes UP (flip screen Y so rear is at y=plotL, front road at y=0)
        fun dy(screenY: Float): Float = plotL - screenY

        fun dxfLine(layer: String, x1: Float, y1: Float, x2: Float, y2: Float) {
            sb.appendLine("0\nLINE\n8\n$layer")
            sb.appendLine("10\n${fmt(x1)}\n20\n${fmt(y1)}\n30\n0.0")
            sb.appendLine("11\n${fmt(x2)}\n21\n${fmt(y2)}\n31\n0.0")
        }

        fun dxfRect(layer: String, x: Float, y: Float, w: Float, h: Float) {
            val y0 = dy(y + h)
            val y1 = dy(y)
            dxfLine(layer, x, y0, x + w, y0)
            dxfLine(layer, x + w, y0, x + w, y1)
            dxfLine(layer, x + w, y1, x, y1)
            dxfLine(layer, x, y1, x, y0)
        }

        fun dxfText(layer: String, x: Float, y: Float, height: Float, text: String) {
            val clean = text.replace("\n", " ").replace("\r", " ")
            sb.appendLine("0\nTEXT\n8\n$layer")
            sb.appendLine("10\n${fmt(x)}\n20\n${fmt(y)}\n30\n0.0")
            sb.appendLine("40\n${fmt(height)}")
            sb.appendLine("1\n$clean")
            sb.appendLine("72\n1")
            sb.appendLine("11\n${fmt(x)}\n21\n${fmt(y)}\n31\n0.0")
        }

        // HEADER section (AutoCAD R12 AC1009 — universally supported)
        sb.appendLine("0\nSECTION\n2\nHEADER")
        sb.appendLine("9\n\$ACADVER\n1\nAC1009")
        sb.appendLine("9\n\$INSUNITS\n70\n2") // Feet
        sb.appendLine("9\n\$EXTMIN\n10\n-5.0\n20\n-5.0\n30\n0.0")
        sb.appendLine("9\n\$EXTMAX\n10\n${fmt(plotW + 5f)}\n20\n${fmt(plotL + 6f)}\n30\n0.0")
        sb.appendLine("0\nENDSEC")

        // TABLES section with architectural layers
        val layers = listOf(
            "PLOT_BOUNDARY" to 3, // Green
            "WALLS" to 7,         // White/Black
            "ROOMS" to 5,         // Blue
            "DOORS" to 30,        // Amber/Orange
            "WINDOWS" to 4,       // Cyan
            "STAIRS" to 6,        // Magenta
            "PASSAGES" to 130,    // Teal
            "DIMENSIONS" to 2,    // Yellow
            "TEXT" to 7           // White/Black
        )
        sb.appendLine("0\nSECTION\n2\nTABLES")
        sb.appendLine("0\nTABLE\n2\nLAYER\n70\n${layers.size}")
        layers.forEach { (name, aciColor) ->
            sb.appendLine("0\nLAYER\n2\n$name\n70\n0\n62\n$aciColor\n6\nCONTINUOUS")
        }
        sb.appendLine("0\nENDTAB\n0\nENDSEC")

        // ENTITIES section
        sb.appendLine("0\nSECTION\n2\nENTITIES")

        // Plot boundary
        dxfRect("PLOT_BOUNDARY", 0f, 0f, plotW, plotL)

        // Header & road label
        val floorTitle = if (project.activeFloor == 0) "GROUND FLOOR" else "FLOOR ${project.activeFloor}"
        dxfText(
            "TEXT",
            plotW / 2f,
            plotL + 3.0f,
            1.1f,
            "AURA DESIGN - $floorTitle (${formatDimension(plotW, project.unit)} x ${formatDimension(plotL, project.unit)})"
        )
        dxfText(
            "TEXT",
            plotW / 2f,
            -2.6f,
            0.9f,
            "ROAD SIDE (${project.facing.uppercase()} FACING)"
        )

        // Outer dimension lines
        dxfLine("DIMENSIONS", 0f, -1.2f, plotW, -1.2f)
        dxfLine("DIMENSIONS", 0f, -1.6f, 0f, -0.8f)
        dxfLine("DIMENSIONS", plotW, -1.6f, plotW, -0.8f)
        dxfText("DIMENSIONS", plotW / 2f, -1.0f, 0.7f, formatDimension(plotW, project.unit))

        dxfLine("DIMENSIONS", -1.4f, 0f, -1.4f, plotL)
        dxfLine("DIMENSIONS", -1.8f, 0f, -1.0f, 0f)
        dxfLine("DIMENSIONS", -1.8f, plotL, -1.0f, plotL)
        dxfText("DIMENSIONS", -2.8f, plotL / 2f, 0.7f, formatDimension(plotL, project.unit))

        // Room blocks
        for (b in floorBlocks) {
            val layer = when (b.type) {
                "stair" -> "STAIRS"
                "passage" -> "PASSAGES"
                "column" -> "WALLS"
                else -> "ROOMS"
            }
            // Outer rectangle
            dxfRect(layer, b.x, b.y, b.w, b.h)

            // Inner wall offset for hollow representation
            if (b.wallThickness > 0.1f && b.w > 1.5f && b.h > 1.5f && b.type != "passage" && b.type != "column") {
                val wt = b.wallThickness
                dxfRect("WALLS", b.x + wt, b.y + wt, b.w - wt * 2f, b.h - wt * 2f)
            }

            // Stair treads
            if (b.type == "stair") {
                val steps = max(4, (max(b.w, b.h) / 0.9f).toInt())
                if (b.h >= b.w) {
                    for (i in 1 until steps) {
                        val yy = dy(b.y + (b.h / steps) * i)
                        dxfLine("STAIRS", b.x, yy, b.x + b.w, yy)
                    }
                } else {
                    for (i in 1 until steps) {
                        val xx = b.x + (b.w / steps) * i
                        dxfLine("STAIRS", xx, dy(b.y + b.h), xx, dy(b.y))
                    }
                }
            }

            // Passage centerline
            if (b.type == "passage") {
                if (b.h >= b.w) {
                    val mx = b.x + b.w / 2f
                    dxfLine("PASSAGES", mx, dy(b.y + b.h), mx, dy(b.y))
                } else {
                    val my = dy(b.y + b.h / 2f)
                    dxfLine("PASSAGES", b.x, my, b.x + b.w, my)
                }
            }

            // Door marker
            if (b.door != BlockSide.NONE) {
                val dw = min(2.6f, min(b.w, b.h) * 0.45f)
                when (b.door) {
                    BlockSide.BOTTOM -> dxfLine("DOORS", b.x + b.w / 2f - dw / 2f, dy(b.y + b.h), b.x + b.w / 2f + dw / 2f, dy(b.y + b.h))
                    BlockSide.TOP -> dxfLine("DOORS", b.x + b.w / 2f - dw / 2f, dy(b.y), b.x + b.w / 2f + dw / 2f, dy(b.y))
                    BlockSide.LEFT -> dxfLine("DOORS", b.x, dy(b.y + b.h / 2f - dw / 2f), b.x, dy(b.y + b.h / 2f + dw / 2f))
                    BlockSide.RIGHT -> dxfLine("DOORS", b.x + b.w, dy(b.y + b.h / 2f - dw / 2f), b.x + b.w, dy(b.y + b.h / 2f + dw / 2f))
                    BlockSide.NONE -> Unit
                }
            }

            // Window marker
            if (b.window != BlockSide.NONE) {
                val ww = min(3.2f, min(b.w, b.h) * 0.5f)
                when (b.window) {
                    BlockSide.BOTTOM -> dxfLine("WINDOWS", b.x + b.w / 2f - ww / 2f, dy(b.y + b.h), b.x + b.w / 2f + ww / 2f, dy(b.y + b.h))
                    BlockSide.TOP -> dxfLine("WINDOWS", b.x + b.w / 2f - ww / 2f, dy(b.y), b.x + b.w / 2f + ww / 2f, dy(b.y))
                    BlockSide.LEFT -> dxfLine("WINDOWS", b.x, dy(b.y + b.h / 2f - ww / 2f), b.x, dy(b.y + b.h / 2f + ww / 2f))
                    BlockSide.RIGHT -> dxfLine("WINDOWS", b.x + b.w, dy(b.y + b.h / 2f - ww / 2f), b.x + b.w, dy(b.y + b.h / 2f + ww / 2f))
                    BlockSide.NONE -> Unit
                }
            }

            // Room label and dimension text
            if (b.type != "column" && b.w >= 2f && b.h >= 2f) {
                val cx = b.x + b.w / 2f
                val cy = dy(b.y + b.h / 2f)
                val tH = min(0.75f, max(0.32f, min(b.w, b.h) * 0.14f))
                dxfText("TEXT", cx, cy + tH * 0.5f, tH, b.label.uppercase())
                dxfText(
                    "DIMENSIONS",
                    cx,
                    cy - tH * 0.9f,
                    tH * 0.78f,
                    "${formatDimension(b.w, project.unit)} x ${formatDimension(b.h, project.unit)}"
                )
            }
        }

        sb.appendLine("0\nENDSEC")
        sb.appendLine("0\nEOF")
        return sb.toString()
    }
}
