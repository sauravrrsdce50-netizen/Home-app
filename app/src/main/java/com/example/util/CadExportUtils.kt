package com.example.util

import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.StudioOfficeInfo
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Kotlin exporters producing industry-standard CAD & 3D interchange files:
 * - Wavefront MTL (`.mtl`): companion PBR-style material library for SketchUp / Blender import.
 * - Wavefront OBJ (`.obj`): imports directly into SketchUp (`File -> Import -> OBJ`) with exact custom
 *   wall widths, door & window cutouts + hinged wood doors + handles, rich 3D furniture, ceiling fans,
 *   recessed LED downlights, chandeliers, under-chajja LED strips, car, planters, stairs, mumty, and tank.
 * - AutoCAD R12 ASCII DXF (`AC1009`, `.dxf`): delegates to [CompleteDrawingsExporter].
 */
object CadExportUtils {

    private fun fmt(v: Float): String = String.format(Locale.US, "%.3f", v)

    private fun sanitizeName(raw: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9_]+"), "_").trim('_').ifEmpty { "Block" }

    /**
     * Generates the companion Wavefront Material Library (`.mtl`) file referenced by `aura_design_3d_sketch.obj`.
     */
    fun generateSketchUpMtl(): String = """
        # ${StudioOfficeInfo.NAME} - ${StudioOfficeInfo.TAGLINE}
        # Wavefront MTL Material Library for SketchUp / Blender

        newmtl mat_wall
        Ka 0.25 0.25 0.25
        Kd 0.96 0.95 0.92
        Ks 0.08 0.08 0.08
        Ns 12.0
        d 1.0

        newmtl mat_wall_alt
        Ka 0.22 0.22 0.24
        Kd 0.89 0.91 0.93
        Ks 0.08 0.08 0.08
        Ns 12.0
        d 1.0

        newmtl mat_slab
        Ka 0.20 0.20 0.22
        Kd 0.56 0.61 0.67
        Ks 0.10 0.10 0.10
        Ns 10.0
        d 1.0

        newmtl mat_floor_tile
        Ka 0.20 0.20 0.20
        Kd 0.86 0.84 0.80
        Ks 0.35 0.35 0.35
        Ns 45.0
        d 1.0

        newmtl mat_wood_door
        Ka 0.18 0.10 0.05
        Kd 0.52 0.31 0.16
        Ks 0.22 0.18 0.14
        Ns 28.0
        d 1.0

        newmtl mat_wood_dark
        Ka 0.12 0.07 0.04
        Kd 0.28 0.17 0.10
        Ks 0.20 0.15 0.12
        Ns 32.0
        d 1.0

        newmtl mat_glass
        Ka 0.10 0.20 0.30
        Kd 0.38 0.74 0.92
        Ks 0.85 0.90 0.95
        Ns 110.0
        d 0.42

        newmtl mat_metal
        Ka 0.18 0.18 0.20
        Kd 0.72 0.75 0.78
        Ks 0.80 0.80 0.82
        Ns 90.0
        d 1.0

        newmtl mat_brass
        Ka 0.25 0.20 0.06
        Kd 0.88 0.70 0.22
        Ks 0.85 0.72 0.30
        Ns 95.0
        d 1.0

        newmtl mat_fan_blade
        Ka 0.15 0.12 0.10
        Kd 0.34 0.24 0.16
        Ks 0.35 0.30 0.25
        Ns 40.0
        d 1.0

        newmtl mat_led_warm
        Ka 0.95 0.82 0.38
        Kd 1.00 0.91 0.55
        Ke 1.00 0.86 0.38
        Ks 0.40 0.35 0.20
        Ns 60.0
        d 1.0

        newmtl mat_sofa
        Ka 0.12 0.14 0.20
        Kd 0.24 0.35 0.48
        Ks 0.08 0.08 0.10
        Ns 8.0
        d 1.0

        newmtl mat_bed_sheet
        Ka 0.20 0.24 0.30
        Kd 0.78 0.87 0.95
        Ks 0.06 0.06 0.06
        Ns 6.0
        d 1.0

        newmtl mat_pillow
        Ka 0.25 0.25 0.25
        Kd 0.98 0.98 0.98
        Ks 0.05 0.05 0.05
        Ns 5.0
        d 1.0

        newmtl mat_granite
        Ka 0.06 0.06 0.07
        Kd 0.16 0.18 0.21
        Ks 0.65 0.65 0.68
        Ns 78.0
        d 1.0

        newmtl mat_ceramic
        Ka 0.25 0.25 0.26
        Kd 0.95 0.97 0.98
        Ks 0.70 0.70 0.72
        Ns 85.0
        d 1.0

        newmtl mat_car_body
        Ka 0.08 0.12 0.22
        Kd 0.14 0.32 0.68
        Ks 0.85 0.85 0.90
        Ns 96.0
        d 1.0

        newmtl mat_tire
        Ka 0.03 0.03 0.03
        Kd 0.10 0.10 0.11
        Ks 0.10 0.10 0.10
        Ns 10.0
        d 1.0

        newmtl mat_plant
        Ka 0.06 0.16 0.08
        Kd 0.16 0.56 0.24
        Ks 0.12 0.16 0.10
        Ns 14.0
        d 1.0

        newmtl mat_roof_tank
        Ka 0.06 0.08 0.10
        Kd 0.16 0.20 0.26
        Ks 0.28 0.30 0.32
        Ns 25.0
        d 1.0
    """.trimIndent() + "\n"

    /**
     * Generates a rich, fully textured multi-floor Wavefront OBJ 3D model in feet (Y-up for SketchUp).
     * Keep `aura_design_3d_sketch.mtl` in the same folder when importing for full materials, glass, and lighting!
     */
    fun generateSketchUpObj(project: HouseProject): String {
        val sb = StringBuilder()
        sb.appendLine("# ${StudioOfficeInfo.NAME} - ${StudioOfficeInfo.TAGLINE}")
        sb.appendLine("# Address: ${project.officeAddress}")
        sb.appendLine("# Mobile: ${project.officeMobile}")
        sb.appendLine("# Plot: ${fmt(project.plotW)} ft x ${fmt(project.plotL)} ft | Facing: ${project.facing} | Floors: ${project.floors} (G+${project.floors - 1})")
        sb.appendLine("# Outer Wall: ${project.outerWallInches}\" | Inner Wall: ${project.innerWallInches}\"")
        sb.appendLine("# Includes: Furniture, Hinged Doors, Windows, Ceiling Fans, Recessed LED Lights, Kitchen Chimney, Car & Planters")
        sb.appendLine("# Units: Feet (1 unit = 1 ft). Keep aura_design_3d_sketch.mtl in same folder.")
        sb.appendLine("mtllib aura_design_3d_sketch.mtl")
        sb.appendLine()

        var vertexIndex = 1
        var currentMtl = ""

        fun useMtl(mtl: String) {
            if (currentMtl != mtl) {
                sb.appendLine("usemtl $mtl")
                currentMtl = mtl
            }
        }

        fun addBox(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, mtl: String? = null) {
            if (mtl != null) useMtl(mtl)
            val minX = min(x0, x1)
            val maxX = max(x0, x1)
            val minY = min(y0, y1)
            val maxY = max(y0, y1)
            val minZ = min(z0, z1)
            val maxZ = max(z0, z1)
            if (maxX - minX < 0.01f || maxY - minY < 0.01f || maxZ - minZ < 0.01f) return

            val v = vertexIndex
            sb.appendLine("v ${fmt(minX)} ${fmt(minY)} ${fmt(minZ)}")
            sb.appendLine("v ${fmt(maxX)} ${fmt(minY)} ${fmt(minZ)}")
            sb.appendLine("v ${fmt(maxX)} ${fmt(minY)} ${fmt(maxZ)}")
            sb.appendLine("v ${fmt(minX)} ${fmt(minY)} ${fmt(maxZ)}")
            sb.appendLine("v ${fmt(minX)} ${fmt(maxY)} ${fmt(minZ)}")
            sb.appendLine("v ${fmt(maxX)} ${fmt(maxY)} ${fmt(minZ)}")
            sb.appendLine("v ${fmt(maxX)} ${fmt(maxY)} ${fmt(maxZ)}")
            sb.appendLine("v ${fmt(minX)} ${fmt(maxY)} ${fmt(maxZ)}")

            sb.appendLine("f ${v + 0} ${v + 1} ${v + 2} ${v + 3}")
            sb.appendLine("f ${v + 4} ${v + 7} ${v + 6} ${v + 5}")
            sb.appendLine("f ${v + 0} ${v + 4} ${v + 5} ${v + 1}")
            sb.appendLine("f ${v + 3} ${v + 2} ${v + 6} ${v + 7}")
            sb.appendLine("f ${v + 0} ${v + 3} ${v + 7} ${v + 4}")
            sb.appendLine("f ${v + 1} ${v + 5} ${v + 6} ${v + 2}")
            vertexIndex += 8
        }

        /** Adds an angled blade box rotated around Y at (cx, y, cz). */
        fun addFanBlade(cx: Float, y: Float, cz: Float, len: Float, width: Float, angleRad: Float) {
            useMtl("mat_fan_blade")
            val thick = 0.06f
            val r0 = 0.32f
            val r1 = r0 + len
            val hw = width / 2f
            val c = cos(angleRad)
            val s = sin(angleRad)
            fun rot(lx: Float, ly: Float, lz: Float) {
                val wx = cx + lx * c - lz * s
                val wz = cz + lx * s + lz * c
                sb.appendLine("v ${fmt(wx)} ${fmt(y + ly)} ${fmt(wz)}")
            }
            val v = vertexIndex
            rot(r0, 0f, -hw); rot(r1, 0f, -hw); rot(r1, 0f, hw); rot(r0, 0f, hw)
            rot(r0, thick, -hw); rot(r1, thick, -hw); rot(r1, thick, hw); rot(r0, thick, hw)
            sb.appendLine("f ${v + 0} ${v + 1} ${v + 2} ${v + 3}")
            sb.appendLine("f ${v + 4} ${v + 7} ${v + 6} ${v + 5}")
            sb.appendLine("f ${v + 0} ${v + 4} ${v + 5} ${v + 1}")
            sb.appendLine("f ${v + 3} ${v + 2} ${v + 6} ${v + 7}")
            sb.appendLine("f ${v + 0} ${v + 3} ${v + 7} ${v + 4}")
            sb.appendLine("f ${v + 1} ${v + 5} ${v + 6} ${v + 2}")
            vertexIndex += 8
        }

        fun addCeilingFanAndLights(b: RoomBlock, yCeil: Float, wt: Float) {
            val ix0 = b.x + wt
            val iz0 = b.y + wt
            val iw = b.w - wt * 2f
            val ih = b.h - wt * 2f
            if (iw < 4.5f || ih < 4.5f) return
            val cx = ix0 + iw / 2f
            val cz = iz0 + ih / 2f

            // Ceiling fan for habitable rooms
            if (b.type in setOf("bedroom", "master", "living", "dining", "office", "shop")) {
                val bladeLen = min(2.0f, min(iw, ih) * 0.24f)
                // Canopy + downrod + motor hub
                addBox(cx - 0.18f, yCeil - 0.12f, cz - 0.18f, cx + 0.18f, yCeil, cz + 0.18f, "mat_metal")
                addBox(cx - 0.05f, yCeil - 1.15f, cz - 0.05f, cx + 0.05f, yCeil - 0.12f, cz + 0.05f, "mat_metal")
                addBox(cx - 0.34f, yCeil - 1.32f, cz - 0.34f, cx + 0.34f, yCeil - 1.12f, cz + 0.34f, "mat_brass")
                // 3 swept blades spaced at 120 degrees
                for (i in 0 until 3) {
                    addFanBlade(cx, yCeil - 1.24f, cz, bladeLen, 0.34f, (i * 2.0 * PI / 3.0).toFloat())
                }
                // Warm LED ring under fan hub
                addBox(cx - 0.22f, yCeil - 1.36f, cz - 0.22f, cx + 0.22f, yCeil - 1.32f, cz + 0.22f, "mat_led_warm")
            }

            // 4 recessed ceiling LED downlights near corners
            val ox = min(1.8f, iw * 0.24f)
            val oz = min(1.8f, ih * 0.24f)
            val lxList = listOf(ix0 + ox, ix0 + iw - ox)
            val lzList = listOf(iz0 + oz, iz0 + ih - oz)
            for (lx in lxList) {
                for (lz in lzList) {
                    addBox(lx - 0.22f, yCeil - 0.08f, lz - 0.22f, lx + 0.22f, yCeil, lz + 0.22f, "mat_led_warm")
                }
            }
        }

        fun addWallSegment(
            alongX: Boolean,
            fixedStart: Float,
            fixedEnd: Float,
            spanStart: Float,
            spanEnd: Float,
            yBot: Float,
            yTop: Float,
            hasDoor: Boolean,
            doorW: Float,
            hasWindow: Boolean,
            winW: Float,
            wallMtl: String,
            doorOffsetRatio: Float = 0.5f,
            doorH: Float = 7.0f,
            doorType: String = "single",
            doorMirrored: Boolean = false
        ) {
            val len = spanEnd - spanStart
            if (len < 0.05f) return

            fun boxOnAxis(s0: Float, s1: Float, yy0: Float, yy1: Float, mtl: String = wallMtl) {
                if (alongX) addBox(s0, yy0, fixedStart, s1, yy1, fixedEnd, mtl)
                else addBox(fixedStart, yy0, s0, fixedEnd, yy1, s1, mtl)
            }

            val midF = (fixedStart + fixedEnd) / 2f
            if (hasDoor && len > 2.4f) {
                val maxOpen = max(1.6f, len - 0.5f)
                val openW = doorW.coerceIn(min(1.8f, maxOpen), maxOpen)
                val off = doorOffsetRatio.coerceIn(0.12f, 0.88f)
                val oMin = spanStart + 0.12f
                val oMax = max(oMin, spanEnd - openW - 0.12f)
                val o0 = (spanStart + (len - openW) * off).coerceIn(oMin, oMax)
                val o1 = min(spanEnd - 0.04f, o0 + openW)
                val dTopMax = max(yBot + 3.5f, yTop - 0.3f)
                val doorTop = min(dTopMax, yBot + doorH.coerceIn(4.0f, 9.0f))
                boxOnAxis(spanStart, o0, yBot, yTop)
                boxOnAxis(o1, spanEnd, yBot, yTop)
                boxOnAxis(o0, o1, doorTop, yTop)
                // Timber door frame + customized leaf (single / double / sliding / arch)
                boxOnAxis(o0, o0 + 0.14f, yBot, doorTop, "mat_wood_dark")
                boxOnAxis(o1 - 0.14f, o1, yBot, doorTop, "mat_wood_dark")
                boxOnAxis(o0, o1, doorTop - 0.14f, doorTop, "mat_wood_dark")
                when (doorType.lowercase(Locale.US)) {
                    "arch" -> Unit // Open framed cased opening
                    "sliding" -> {
                        val halfW = (o1 - o0 - 0.28f) * 0.55f
                        if (alongX) {
                            addBox(o0 + 0.14f, yBot + 0.04f, midF - 0.12f, o0 + 0.14f + halfW, doorTop - 0.14f, midF - 0.02f, "mat_glass")
                            addBox(o1 - 0.14f - halfW, yBot + 0.04f, midF + 0.02f, o1 - 0.14f, doorTop - 0.14f, midF + 0.12f, "mat_glass")
                        } else {
                            addBox(midF - 0.12f, yBot + 0.04f, o0 + 0.14f, midF - 0.02f, doorTop - 0.14f, o0 + 0.14f + halfW, "mat_glass")
                            addBox(midF + 0.02f, yBot + 0.04f, o1 - 0.14f - halfW, midF + 0.12f, doorTop - 0.14f, o1 - 0.14f, "mat_glass")
                        }
                    }
                    "double" -> {
                        val midO = (o0 + o1) / 2f
                        if (alongX) {
                            addBox(o0 + 0.14f, yBot + 0.04f, midF - 0.09f, midO - 0.02f, doorTop - 0.14f, midF + 0.09f, "mat_wood_door")
                            addBox(midO + 0.02f, yBot + 0.04f, midF - 0.09f, o1 - 0.14f, doorTop - 0.14f, midF + 0.09f, "mat_wood_door")
                            addBox(midO - 0.18f, yBot + 3.2f, midF - 0.18f, midO - 0.06f, yBot + 3.55f, midF + 0.18f, "mat_brass")
                            addBox(midO + 0.06f, yBot + 3.2f, midF - 0.18f, midO + 0.18f, yBot + 3.55f, midF + 0.18f, "mat_brass")
                        } else {
                            addBox(midF - 0.09f, yBot + 0.04f, o0 + 0.14f, midF + 0.09f, doorTop - 0.14f, midO - 0.02f, "mat_wood_door")
                            addBox(midF - 0.09f, yBot + 0.04f, midO + 0.02f, midF + 0.09f, doorTop - 0.14f, o1 - 0.14f, "mat_wood_door")
                            addBox(midF - 0.18f, yBot + 3.2f, midO - 0.18f, midF + 0.18f, yBot + 3.55f, midO - 0.06f, "mat_brass")
                            addBox(midF - 0.18f, yBot + 3.2f, midO + 0.06f, midF + 0.18f, yBot + 3.55f, midO + 0.18f, "mat_brass")
                        }
                    }
                    else -> {
                        val hPos = if (doorMirrored) o0 + 0.28f else o1 - 0.42f
                        val hEnd = if (doorMirrored) o0 + 0.42f else o1 - 0.28f
                        if (alongX) {
                            addBox(o0 + 0.14f, yBot + 0.04f, midF - 0.09f, o1 - 0.14f, doorTop - 0.14f, midF + 0.09f, "mat_wood_door")
                            addBox(hPos, yBot + 3.2f, midF - 0.18f, hEnd, yBot + 3.55f, midF + 0.18f, "mat_brass")
                        } else {
                            addBox(midF - 0.09f, yBot + 0.04f, o0 + 0.14f, midF + 0.09f, doorTop - 0.14f, o1 - 0.14f, "mat_wood_door")
                            addBox(midF - 0.18f, yBot + 3.2f, hPos, midF + 0.18f, yBot + 3.55f, hEnd, "mat_brass")
                        }
                    }
                }
            } else if (hasWindow && len > 2.25f) {
                val maxOpen = max(1.3f, len - 0.6f)
                val openW = winW.coerceIn(min(1.5f, maxOpen), maxOpen)
                val o0 = spanStart + (len - openW) / 2f
                val o1 = o0 + openW
                val sillTop = min(yTop - 1.5f, yBot + 3.0f)
                val lintelBot = min(yTop - 0.3f, sillTop + 4.0f)
                boxOnAxis(spanStart, o0, yBot, yTop)
                boxOnAxis(o1, spanEnd, yBot, yTop)
                boxOnAxis(o0, o1, yBot, sillTop)
                boxOnAxis(o0, o1, lintelBot, yTop)
                // Window frame + mullion + recessed glazing
                val gt = 0.04f
                val midSpan = (o0 + o1) / 2f
                if (alongX) {
                    addBox(o0, sillTop, midF - gt, o1, lintelBot, midF + gt, "mat_glass")
                    addBox(midSpan - 0.06f, sillTop, midF - 0.10f, midSpan + 0.06f, lintelBot, midF + 0.10f, "mat_wood_dark")
                    addBox(o0, sillTop - 0.10f, fixedStart - 0.18f, o1, sillTop + 0.04f, fixedEnd + 0.18f, "mat_granite")
                } else {
                    addBox(midF - gt, sillTop, o0, midF + gt, lintelBot, o1, "mat_glass")
                    addBox(midF - 0.10f, sillTop, midSpan - 0.06f, midF + 0.10f, lintelBot, midSpan + 0.06f, "mat_wood_dark")
                    addBox(fixedStart - 0.18f, sillTop - 0.10f, o0, fixedEnd + 0.18f, sillTop + 0.04f, o1, "mat_granite")
                }
            } else {
                boxOnAxis(spanStart, spanEnd, yBot, yTop)
            }
        }

        fun addRoomFurnitureObj(b: RoomBlock, yFloor: Float, wt: Float) {
            val ix0 = b.x + wt
            val iz0 = b.y + wt
            val iw = b.w - wt * 2f
            val ih = b.h - wt * 2f
            if (iw < 3f || ih < 3f) return
            when (b.type) {
                "bedroom", "master" -> {
                    val bedW = min(iw * 0.56f, 6.0f)
                    val bedL = min(ih * 0.54f, 6.5f)
                    val bx = ix0 + (iw - bedW) / 2f
                    val bz = iz0 + 0.4f
                    // Bed frame + mattress + folded blanket + 2 pillows + headboard
                    addBox(bx - 0.1f, yFloor, bz, bx + bedW + 0.1f, yFloor + 0.85f, bz + bedL + 0.1f, "mat_wood_dark")
                    addBox(bx, yFloor + 0.85f, bz + 0.15f, bx + bedW, yFloor + 1.55f, bz + bedL, "mat_bed_sheet")
                    addBox(bx, yFloor + 1.55f, bz + bedL * 0.45f, bx + bedW, yFloor + 1.66f, bz + bedL, "mat_sofa")
                    val pw = bedW * 0.36f
                    addBox(bx + bedW * 0.09f, yFloor + 1.55f, bz + 0.35f, bx + bedW * 0.09f + pw, yFloor + 1.85f, bz + 1.2f, "mat_pillow")
                    addBox(bx + bedW * 0.55f, yFloor + 1.55f, bz + 0.35f, bx + bedW * 0.55f + pw, yFloor + 1.85f, bz + 1.2f, "mat_pillow")
                    addBox(bx - 0.1f, yFloor + 0.85f, bz, bx + bedW + 0.1f, yFloor + 3.4f, bz + 0.32f, "mat_wood_dark")
                    // Nightstands + glowing bedside lamps
                    if (bx - ix0 > 1.5f) {
                        addBox(bx - 1.45f, yFloor, bz + 0.2f, bx - 0.25f, yFloor + 1.6f, bz + 1.3f, "mat_wood_door")
                        addBox(bx - 1.05f, yFloor + 1.6f, bz + 0.55f, bx - 0.65f, yFloor + 2.35f, bz + 0.95f, "mat_led_warm")
                    }
                    if ((ix0 + iw) - (bx + bedW) > 1.5f) {
                        addBox(bx + bedW + 0.25f, yFloor, bz + 0.2f, bx + bedW + 1.45f, yFloor + 1.6f, bz + 1.3f, "mat_wood_door")
                        addBox(bx + bedW + 0.65f, yFloor + 1.6f, bz + 0.55f, bx + bedW + 1.05f, yFloor + 2.35f, bz + 0.95f, "mat_led_warm")
                    }
                    // Full-height wardrobe along right wall
                    if (iw > 7f && ih > 7f) {
                        addBox(ix0 + iw - 1.9f, yFloor, iz0 + ih * 0.45f, ix0 + iw - 0.1f, yFloor + 7.2f, iz0 + ih - 0.4f, "mat_wood_door")
                    }
                }
                "living" -> {
                    val d = min(iw, ih) * 0.22f
                    // L-sofa base + backrest + cushions
                    addBox(ix0 + 0.4f, yFloor, iz0 + 0.4f, ix0 + iw * 0.72f, yFloor + 1.45f, iz0 + 0.4f + d, "mat_sofa")
                    addBox(ix0 + 0.4f, yFloor + 1.45f, iz0 + 0.4f, ix0 + iw * 0.72f, yFloor + 2.75f, iz0 + 0.85f, "mat_sofa")
                    addBox(ix0 + 0.4f, yFloor, iz0 + 0.4f + d, ix0 + 0.4f + d, yFloor + 1.45f, iz0 + ih * 0.62f, "mat_sofa")
                    addBox(ix0 + 0.4f, yFloor + 1.45f, iz0 + 0.4f + d, ix0 + 0.85f, yFloor + 2.75f, iz0 + ih * 0.62f, "mat_sofa")
                    // Rug + Coffee table
                    addBox(ix0 + iw * 0.25f, yFloor, iz0 + ih * 0.28f, ix0 + iw * 0.68f, yFloor + 0.05f, iz0 + ih * 0.58f, "mat_pillow")
                    addBox(ix0 + iw * 0.32f, yFloor + 0.05f, iz0 + ih * 0.35f, ix0 + iw * 0.62f, yFloor + 1.25f, iz0 + ih * 0.52f, "mat_wood_dark")
                    // TV console + wall flat screen
                    addBox(ix0 + iw - 1.4f, yFloor, iz0 + ih * 0.24f, ix0 + iw - 0.15f, yFloor + 1.6f, iz0 + ih * 0.68f, "mat_wood_dark")
                    addBox(ix0 + iw - 0.32f, yFloor + 3.0f, iz0 + ih * 0.30f, ix0 + iw - 0.15f, yFloor + 5.6f, iz0 + ih * 0.62f, "mat_roof_tank")
                }
                "dining" -> {
                    val tw = min(iw * 0.58f, 6.0f)
                    val tl = min(ih * 0.40f, 3.5f)
                    val tx = ix0 + (iw - tw) / 2f
                    val tz = iz0 + (ih - tl) / 2f
                    addBox(tx, yFloor + 2.3f, tz, tx + tw, yFloor + 2.55f, tz + tl, "mat_wood_door")
                    addBox(tx + 0.2f, yFloor, tz + 0.2f, tx + 0.45f, yFloor + 2.3f, tz + 0.45f, "mat_wood_dark")
                    addBox(tx + tw - 0.45f, yFloor, tz + 0.2f, tx + tw - 0.2f, yFloor + 2.3f, tz + 0.45f, "mat_wood_dark")
                    addBox(tx + 0.2f, yFloor, tz + tl - 0.45f, tx + 0.45f, yFloor + 2.3f, tz + tl - 0.2f, "mat_wood_dark")
                    addBox(tx + tw - 0.45f, yFloor, tz + tl - 0.45f, tx + tw - 0.2f, yFloor + 2.3f, tz + tl - 0.2f, "mat_wood_dark")
                    // 4 dining chairs with backrests
                    listOf(0.28f, 0.72f).forEach { frac ->
                        val chx = tx + tw * frac
                        addBox(chx - 0.65f, yFloor, tz - 1.45f, chx + 0.65f, yFloor + 1.5f, tz - 0.2f, "mat_sofa")
                        addBox(chx - 0.65f, yFloor + 1.5f, tz - 1.45f, chx + 0.65f, yFloor + 3.0f, tz - 1.25f, "mat_wood_dark")
                        addBox(chx - 0.65f, yFloor, tz + tl + 0.2f, chx + 0.65f, yFloor + 1.5f, tz + tl + 1.45f, "mat_sofa")
                        addBox(chx - 0.65f, yFloor + 1.5f, tz + tl + 1.25f, chx + 0.65f, yFloor + 3.0f, tz + tl + 1.45f, "mat_wood_dark")
                    }
                }
                "kitchen" -> {
                    val cd = min(iw, ih) * 0.26f
                    // L-counter + granite top
                    addBox(ix0, yFloor, iz0, ix0 + iw, yFloor + 2.75f, iz0 + cd, "mat_wood_door")
                    addBox(ix0, yFloor + 2.75f, iz0, ix0 + iw, yFloor + 2.90f, iz0 + cd + 0.08f, "mat_granite")
                    addBox(ix0, yFloor, iz0 + cd, ix0 + cd, yFloor + 2.75f, iz0 + ih * 0.78f, "mat_wood_door")
                    addBox(ix0, yFloor + 2.75f, iz0 + cd, ix0 + cd + 0.08f, yFloor + 2.90f, iz0 + ih * 0.78f, "mat_granite")
                    // Gas hob + Chimney hood + overhead cabinets
                    val hx = ix0 + iw * 0.55f
                    addBox(hx - 1.0f, yFloor + 2.90f, iz0 + 0.35f, hx + 1.0f, yFloor + 3.02f, iz0 + cd - 0.3f, "mat_roof_tank")
                    addBox(hx - 1.1f, yFloor + 5.2f, iz0 + 0.1f, hx + 1.1f, yFloor + 5.8f, iz0 + cd - 0.1f, "mat_metal")
                    addBox(hx - 0.45f, yFloor + 5.8f, iz0 + 0.1f, hx + 0.45f, yFloor + 8.8f, iz0 + 0.9f, "mat_metal")
                    addBox(ix0, yFloor + 5.4f, iz0, ix0 + iw * 0.38f, yFloor + 7.6f, iz0 + 1.1f, "mat_wood_dark")
                }
                "bath" -> {
                    // WC cistern & bowl
                    addBox(ix0 + iw - 1.8f, yFloor, iz0 + 0.3f, ix0 + iw - 0.4f, yFloor + 2.3f, iz0 + 1.0f, "mat_ceramic")
                    addBox(ix0 + iw - 1.65f, yFloor, iz0 + 1.0f, ix0 + iw - 0.55f, yFloor + 1.35f, iz0 + 2.35f, "mat_ceramic")
                    // Vanity basin + mirror
                    addBox(ix0 + 0.2f, yFloor + 2.2f, iz0 + ih * 0.45f, ix0 + 1.6f, yFloor + 2.85f, iz0 + ih * 0.45f + 1.8f, "mat_ceramic")
                    addBox(ix0 + 0.08f, yFloor + 3.3f, iz0 + ih * 0.46f, ix0 + 0.16f, yFloor + 5.8f, iz0 + ih * 0.46f + 1.7f, "mat_glass")
                }
                "office" -> {
                    val dw = min(iw * 0.56f, 4.5f)
                    val dx = ix0 + (iw - dw) / 2f
                    addBox(dx, yFloor, iz0 + 0.5f, dx + dw, yFloor + 2.5f, iz0 + 2.5f, "mat_wood_door")
                    addBox(dx + dw * 0.32f, yFloor + 2.5f, iz0 + 1.0f, dx + dw * 0.68f, yFloor + 3.9f, iz0 + 1.18f, "mat_roof_tank")
                    addBox(ix0 + iw / 2f - 0.8f, yFloor, iz0 + 2.9f, ix0 + iw / 2f + 0.8f, yFloor + 1.55f, iz0 + 4.3f, "mat_sofa")
                }
                "puja" -> {
                    val mw = min(iw * 0.52f, 3.6f)
                    val mx = ix0 + (iw - mw) / 2f
                    addBox(mx, yFloor, iz0 + 0.3f, mx + mw, yFloor + 3.2f, iz0 + 1.8f, "mat_wood_door")
                    addBox(mx + mw * 0.35f, yFloor + 3.2f, iz0 + 0.7f, mx + mw * 0.65f, yFloor + 3.7f, iz0 + 1.2f, "mat_led_warm")
                }
            }
        }

        val floorH = 10.0f
        val slabT = 0.5f
        val baseOffsetY = 2.5f

        sb.appendLine("o Plinth_Base")
        addBox(-0.5f, 0f, -0.5f, project.plotW + 0.5f, baseOffsetY, project.plotL + 0.5f, "mat_slab")
        sb.appendLine()

        for (f in 0 until project.floors) {
            val fy = baseOffsetY + f * floorH
            val floorTag = if (f == 0) "GF" else "F$f"
            val yBot = fy + slabT
            val wallTop = fy + floorH - slabT
            val wallMtl = if (f % 2 == 0) "mat_wall" else "mat_wall_alt"

            sb.appendLine("o ${floorTag}_Slab")
            addBox(0f, fy, 0f, project.plotW, yBot, project.plotL, "mat_floor_tile")
            // Exterior under-chajja warm LED strip on upper floors
            if (f > 0) {
                addBox(0.3f, fy - 0.14f, project.plotL + 0.02f, project.plotW - 0.3f, fy - 0.02f, project.plotL + 0.16f, "mat_led_warm")
            }
            sb.appendLine()

            val blocks = project.blocksForFloor(f)
            for ((idx, b) in blocks.withIndex()) {
                val objName = "${floorTag}_${sanitizeName(b.label)}_${idx + 1}"
                sb.appendLine("o $objName")

                when (b.type) {
                    "gate" -> {
                        addBox(b.x - 0.5f, 0f, b.y, b.x, baseOffsetY + 4.8f, b.y + max(0.7f, b.h), "mat_slab")
                        addBox(b.x + b.w, 0f, b.y, b.x + b.w + 0.5f, baseOffsetY + 4.8f, b.y + max(0.7f, b.h), "mat_slab")
                        // Pillar lamps
                        addBox(b.x - 0.4f, baseOffsetY + 4.8f, b.y + 0.15f, b.x - 0.1f, baseOffsetY + 5.35f, b.y + 0.55f, "mat_led_warm")
                        addBox(b.x + b.w + 0.1f, baseOffsetY + 4.8f, b.y + 0.15f, b.x + b.w + 0.4f, baseOffsetY + 5.35f, b.y + 0.55f, "mat_led_warm")
                        addBox(b.x, 0.2f, b.y + b.h * 0.35f, b.x + b.w, baseOffsetY + 3.8f, b.y + b.h * 0.65f, "mat_metal")
                    }
                    "parking" -> {
                        addBox(b.x, yBot, b.y, b.x + b.w, yBot + 0.12f, b.y + b.h, "mat_slab")
                        val col = 0.75f
                        addBox(b.x, yBot, b.y + b.h - col, b.x + col, wallTop, b.y + b.h, "mat_slab")
                        addBox(b.x + b.w - col, yBot, b.y + b.h - col, b.x + b.w, wallTop, b.y + b.h, "mat_slab")
                        // 3D Parked Car (chassis + cabin + 4 tires + headlights)
                        if (project.showFurniture && b.w >= 7f && b.h >= 12f) {
                            val cw = min(5.4f, b.w * 0.58f)
                            val cl = min(12.2f, b.h * 0.72f)
                            val cx = b.x + (b.w - cw) / 2f
                            val cz = b.y + (b.h - cl) / 2f
                            addBox(cx, yBot + 0.8f, cz, cx + cw, yBot + 2.4f, cz + cl, "mat_car_body")
                            addBox(cx + 0.35f, yBot + 2.4f, cz + cl * 0.25f, cx + cw - 0.35f, yBot + 4.1f, cz + cl * 0.72f, "mat_glass")
                            addBox(cx + 0.4f, yBot + 4.1f, cz + cl * 0.30f, cx + cw - 0.4f, yBot + 4.25f, cz + cl * 0.68f, "mat_car_body")
                            // Wheels
                            listOf(cx - 0.15f, cx + cw - 0.35f).forEach { wx ->
                                listOf(cz + 1.4f, cz + cl - 2.6f).forEach { wz ->
                                    addBox(wx, yBot + 0.12f, wz, wx + 0.5f, yBot + 1.5f, wz + 1.5f, "mat_tire")
                                }
                            }
                            addBox(cx + 0.4f, yBot + 1.4f, cz + cl - 0.12f, cx + 1.3f, yBot + 1.85f, cz + cl + 0.06f, "mat_led_warm")
                            addBox(cx + cw - 1.3f, yBot + 1.4f, cz + cl - 0.12f, cx + cw - 0.4f, yBot + 1.85f, cz + cl + 0.06f, "mat_led_warm")
                        }
                    }
                    "passage" -> {
                        addBox(b.x, yBot, b.y, b.x + b.w, yBot + 0.10f, b.y + b.h, "mat_floor_tile")
                        val px = b.x + b.w / 2f
                        val pz = b.y + b.h / 2f
                        addBox(px - 0.2f, wallTop - 0.08f, pz - 0.2f, px + 0.2f, wallTop, pz + 0.2f, "mat_led_warm")
                    }
                    "balcony" -> {
                        addBox(b.x, yBot, b.y, b.x + b.w, yBot + 0.14f, b.y + b.h, "mat_floor_tile")
                        val rt = 0.16f
                        val rTop = yBot + 3.2f
                        addBox(b.x, yBot, b.y + b.h - rt, b.x + b.w, rTop, b.y + b.h, "mat_glass")
                        addBox(b.x, rTop, b.y + b.h - rt - 0.08f, b.x + b.w, rTop + 0.16f, b.y + b.h + 0.08f, "mat_metal")
                        // Corner planters with greenery
                        if (project.showFurniture && b.w > 4f) {
                            addBox(b.x + 0.35f, yBot + 0.14f, b.y + b.h - 1.4f, b.x + 1.45f, yBot + 1.2f, b.y + b.h - 0.35f, "mat_slab")
                            addBox(b.x + 0.45f, yBot + 1.2f, b.y + b.h - 1.3f, b.x + 1.35f, yBot + 2.6f, b.y + b.h - 0.45f, "mat_plant")
                            addBox(b.x + b.w - 1.45f, yBot + 0.14f, b.y + b.h - 1.4f, b.x + b.w - 0.35f, yBot + 1.2f, b.y + b.h - 0.35f, "mat_slab")
                            addBox(b.x + b.w - 1.35f, yBot + 1.2f, b.y + b.h - 1.3f, b.x + b.w - 0.45f, yBot + 2.6f, b.y + b.h - 0.45f, "mat_plant")
                        }
                    }
                    "ots" -> {
                        val ct = 0.35f
                        val cTop = yBot + 1.5f
                        addBox(b.x, yBot, b.y, b.x + b.w, cTop, b.y + ct, "mat_slab")
                        addBox(b.x, yBot, b.y + b.h - ct, b.x + b.w, cTop, b.y + b.h, "mat_slab")
                        addBox(b.x, yBot, b.y, b.x + ct, cTop, b.y + b.h, "mat_slab")
                        addBox(b.x + b.w - ct, yBot, b.y, b.x + b.w, cTop, b.y + b.h, "mat_slab")
                    }
                    "column" -> addBox(b.x, yBot, b.y, b.x + b.w, wallTop, b.y + b.h, "mat_slab")
                    "stair" -> {
                        val wt = max(0.38f, b.wallThickness.coerceAtMost(0.75f))
                        addBox(b.x, yBot, b.y, b.x + wt, wallTop, b.y + b.h, wallMtl)
                        addBox(b.x + b.w - wt, yBot, b.y, b.x + b.w, wallTop, b.y + b.h, wallMtl)
                        val innerX0 = b.x + wt
                        val innerX1 = max(innerX0 + 0.8f, b.x + b.w - wt)
                        if (b.stairType.equals("two_way", ignoreCase = true)) {
                            val halfRise = (floorH - slabT) * 0.5f
                            val midY = yBot + halfRise
                            val landD = max(1.8f, b.h * 0.25f)
                            val runD = max(2.0f, b.h - landD)
                            val midX = (innerX0 + innerX1) * 0.5f
                            // Flight 1 (left side going UP to mid-landing)
                            val steps = 7
                            val stepRise = halfRise / steps
                            val runStep = runD / steps
                            for (s in 0 until steps) {
                                val sz0 = b.y + b.h - (s + 1) * runStep
                                val sz1 = b.y + b.h - s * runStep
                                addBox(innerX0, yBot, sz0, midX - 0.06f, yBot + (s + 1) * stepRise, sz1, "mat_slab")
                            }
                            // Mid-landing slab
                            addBox(innerX0, midY - 0.42f, b.y, innerX1, midY, b.y + landD, "mat_slab")
                            // Flight 2 (right side returning UP to next floor)
                            for (s in 0 until steps) {
                                val sz0 = b.y + landD + s * runStep
                                val sz1 = b.y + landD + (s + 1) * runStep
                                addBox(midX + 0.06f, midY, sz0, innerX1, midY + (s + 1) * stepRise, sz1, "mat_slab")
                            }
                            // Center handrail
                            addBox(midX - 0.05f, yBot, b.y + landD, midX + 0.05f, wallTop, b.y + b.h, "mat_metal")
                        } else {
                            val steps = 12
                            val stepRise = (floorH - slabT) / steps
                            val runStep = b.h / steps
                            for (s in 0 until steps) {
                                val sz0 = b.y + b.h - (s + 1) * runStep
                                val sz1 = b.y + b.h - s * runStep
                                addBox(innerX0, yBot, sz0, innerX1, yBot + (s + 1) * stepRise, sz1, "mat_slab")
                            }
                        }
                    }
                    else -> {
                        val maxWt = max(0.08f, min(b.w, b.h) * 0.22f)
                        val rawWt = if (b.wallThickness > 0.05f) b.wallThickness else project.innerWallInches / 12f
                        val wt = rawWt.coerceIn(min(0.25f, maxWt), maxWt)
                        val dOn = project.showDoorsWindows
                        addWallSegment(
                            alongX = true, fixedStart = b.y, fixedEnd = b.y + wt,
                            spanStart = b.x, spanEnd = b.x + b.w, yBot = yBot, yTop = wallTop,
                            hasDoor = dOn && b.door == BlockSide.TOP, doorW = b.doorWidthFt,
                            hasWindow = dOn && b.window == BlockSide.TOP, winW = b.windowWidthFt,
                            wallMtl = wallMtl,
                            doorOffsetRatio = b.doorOffsetRatio, doorH = b.doorHeightFt, doorType = b.doorType, doorMirrored = b.doorMirrored
                        )
                        addWallSegment(
                            alongX = true, fixedStart = b.y + b.h - wt, fixedEnd = b.y + b.h,
                            spanStart = b.x, spanEnd = b.x + b.w, yBot = yBot, yTop = wallTop,
                            hasDoor = dOn && b.door == BlockSide.BOTTOM, doorW = b.doorWidthFt,
                            hasWindow = dOn && b.window == BlockSide.BOTTOM, winW = b.windowWidthFt,
                            wallMtl = wallMtl,
                            doorOffsetRatio = b.doorOffsetRatio, doorH = b.doorHeightFt, doorType = b.doorType, doorMirrored = b.doorMirrored
                        )
                        addWallSegment(
                            alongX = false, fixedStart = b.x, fixedEnd = b.x + wt,
                            spanStart = b.y + wt, spanEnd = b.y + b.h - wt, yBot = yBot, yTop = wallTop,
                            hasDoor = dOn && b.door == BlockSide.LEFT, doorW = b.doorWidthFt,
                            hasWindow = dOn && b.window == BlockSide.LEFT, winW = b.windowWidthFt,
                            wallMtl = wallMtl,
                            doorOffsetRatio = b.doorOffsetRatio, doorH = b.doorHeightFt, doorType = b.doorType, doorMirrored = b.doorMirrored
                        )
                        addWallSegment(
                            alongX = false, fixedStart = b.x + b.w - wt, fixedEnd = b.x + b.w,
                            spanStart = b.y + wt, spanEnd = b.y + b.h - wt, yBot = yBot, yTop = wallTop,
                            hasDoor = dOn && b.door == BlockSide.RIGHT, doorW = b.doorWidthFt,
                            hasWindow = dOn && b.window == BlockSide.RIGHT, winW = b.windowWidthFt,
                            wallMtl = wallMtl,
                            doorOffsetRatio = b.doorOffsetRatio, doorH = b.doorHeightFt, doorType = b.doorType, doorMirrored = b.doorMirrored
                        )
                        if (project.showFurniture) {
                            sb.appendLine("o ${objName}_Furniture")
                            addRoomFurnitureObj(b, yBot, wt)
                        }
                        sb.appendLine("o ${objName}_Fan_And_Lights")
                        addCeilingFanAndLights(b, wallTop, wt)
                    }
                }
                sb.appendLine()
            }
        }

        // Roof slab + parapet + warm LED edge
        val roofY = baseOffsetY + project.floors * floorH
        sb.appendLine("o Roof_Slab_And_Parapet")
        addBox(-0.4f, roofY, -0.4f, project.plotW + 0.4f, roofY + slabT, project.plotL + 0.4f, "mat_slab")
        addBox(0f, roofY - 0.14f, project.plotL + 0.02f, project.plotW, roofY, project.plotL + 0.18f, "mat_led_warm")
        val pt = max(0.38f, project.outerWallInches / 24f)
        val pTop = roofY + slabT + 3.0f
        addBox(0f, roofY + slabT, 0f, project.plotW, pTop, pt, "mat_wall_alt")
        addBox(0f, roofY + slabT, project.plotL - pt, project.plotW, pTop, project.plotL, "mat_wall_alt")
        addBox(0f, roofY + slabT, 0f, pt, pTop, project.plotL, "mat_wall_alt")
        addBox(project.plotW - pt, roofY + slabT, 0f, project.plotW, pTop, project.plotL, "mat_wall_alt")

        // Staircase Mumty + Overhead Water Tank
        val stair = project.blocksForFloor(0).firstOrNull { it.type == "stair" }
        if (stair != null) {
            sb.appendLine("o Roof_Mumty_And_Tank")
            val mTop = roofY + slabT + 7.5f
            val wt = 0.42f
            addBox(stair.x, roofY + slabT, stair.y, stair.x + stair.w, mTop, stair.y + wt, "mat_wall_alt")
            addBox(stair.x, roofY + slabT, stair.y + stair.h - wt, stair.x + stair.w, mTop, stair.y + stair.h, "mat_wall_alt")
            addBox(stair.x, roofY + slabT, stair.y, stair.x + wt, mTop, stair.y + stair.h, "mat_wall_alt")
            addBox(stair.x + stair.w - wt, roofY + slabT, stair.y, stair.x + stair.w, mTop, stair.y + stair.h, "mat_wall_alt")
            addBox(stair.x - 0.3f, mTop, stair.y - 0.3f, stair.x + stair.w + 0.3f, mTop + 0.4f, stair.y + stair.h + 0.3f, "mat_slab")
            val tw = min(stair.w * 0.5f, 3.5f)
            val tx = stair.x + (stair.w - tw) / 2f
            val tz = stair.y + (stair.h - tw) / 2f
            addBox(tx, mTop + 0.4f, tz, tx + tw, mTop + 4.0f, tz + tw, "mat_roof_tank")
        }

        return sb.toString()
    }

    /**
     * Generates a complete multi-sheet AutoCAD R12 DXF (`AC1009`) drawing set.
     */
    fun generateAutoCadDxf(project: HouseProject): String {
        val report = com.example.model.ReportCalculator.calculate(project)
        return CompleteDrawingsExporter.generateCompleteDrawingSetDxf(project, report)
    }
}
