package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.RoomBlock
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin First-Person Eye-Level (~5.4 ft) 3D interior & exterior walkthrough renderer.
 * Uses exact Sutherland-Hodgman near-plane clipping (`zNear = 0.25f`) so walking straight
 * through doorways, passages, stairs, and rooms produces smooth, distortion-free video frames.
 *
 * ZERO dimensions, ZERO plot bars, ZERO HUD overlays, ZERO mini key-plan map.
 */
object FirstPersonWalkthroughRenderer {

    private const val NEAR_Z = 0.25f
    private const val MAX_RENDER_DIST = 58f
    private const val FLOOR_H = 10.0f
    private const val SLAB_T = 0.5f
    private const val PLINTH_Y = 2.5f

    data class EyePose(
        val x: Float,
        val y: Float,
        val z: Float,
        val yaw: Float,
        val pitch: Float,
        val floorIndex: Int,
        val roomLabel: String
    )

    private data class V3(val x: Float, val y: Float, val z: Float)

    private data class CamQuad(
        val pts: List<V3>,
        val fillColor: Int,
        val strokeColor: Int,
        val depth: Float
    )

    /**
     * Renders a single crisp first-person eye-level frame of the entire house.
     */
    fun renderFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        project: HouseProject,
        pose: EyePose,
        fanAngleRad: Float,
        warmLighting: Boolean = true
    ) {
        val horizonShift = (pose.pitch * height * 0.85f).coerceIn(-height * 0.42f, height * 0.42f)
        val horizonY = height * 0.5f + horizonShift

        // Clean Sky & Exterior Ground backdrop
        val skyColors = if (warmLighting) {
            intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#7DD3FC"), Color.parseColor("#E0F2FE"))
        } else {
            intArrayOf(Color.parseColor("#0B1633"), Color.parseColor("#1E3A5F"), Color.parseColor("#33537D"))
        }
        canvas.drawRect(
            0f, 0f, width, max(0f, horizonY),
            Paint().apply { shader = LinearGradient(0f, 0f, 0f, max(1f, horizonY), skyColors, null, Shader.TileMode.CLAMP) }
        )
        canvas.drawRect(
            0f, max(0f, horizonY), width, height,
            Paint().apply {
                shader = LinearGradient(
                    0f, max(0f, horizonY), 0f, height,
                    intArrayOf(Color.parseColor("#64748B"), Color.parseColor("#334155")),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
        )

        // Camera basis: yaw=0 looks along -Z (from road into house)
        val cy = cos(pose.yaw)
        val sy = sin(pose.yaw)
        val cp = cos(pose.pitch)
        val sp = sin(pose.pitch)

        fun toCam(wx: Float, wy: Float, wz: Float): V3 {
            val dx = wx - pose.x
            val dy = wy - pose.y
            val dz = wz - pose.z
            // Rotate around Y (yaw)
            val rx = dx * cy + dz * sy
            val rz = -dx * sy + dz * cy
            // Forward is +fz in camera space (negate rz so yaw=0 looks toward -Z)
            val fz0 = -rz
            // Pitch rotation
            val ry = dy * cp - fz0 * sp
            val fz = dy * sp + fz0 * cp
            return V3(rx, ry, fz)
        }

        // Clip polygon against near plane z >= NEAR_Z
        fun clipNear(poly: List<V3>): List<V3> {
            if (poly.isEmpty()) return emptyList()
            val out = ArrayList<V3>(poly.size + 2)
            var prev = poly.last()
            var prevIn = prev.z >= NEAR_Z
            for (curr in poly) {
                val currIn = curr.z >= NEAR_Z
                if (currIn) {
                    if (!prevIn) {
                        val denom = curr.z - prev.z
                        val t = if (kotlin.math.abs(denom) > 1e-5f) ((NEAR_Z - prev.z) / denom).coerceIn(0f, 1f) else 0f
                        out.add(V3(prev.x + t * (curr.x - prev.x), prev.y + t * (curr.y - prev.y), NEAR_Z))
                    }
                    out.add(curr)
                } else if (prevIn) {
                    val denom = curr.z - prev.z
                    val t = if (kotlin.math.abs(denom) > 1e-5f) ((NEAR_Z - prev.z) / denom).coerceIn(0f, 1f) else 0f
                    out.add(V3(prev.x + t * (curr.x - prev.x), prev.y + t * (curr.y - prev.y), NEAR_Z))
                }
                prev = curr
                prevIn = currIn
            }
            return out
        }

        val quads = ArrayList<CamQuad>(900)
        val focal = width * 0.72f

        fun shade(argb: Int, factor: Float): Int {
            val a = Color.alpha(argb)
            val r = (Color.red(argb) * factor).toInt().coerceIn(0, 255)
            val g = (Color.green(argb) * factor).toInt().coerceIn(0, 255)
            val b = (Color.blue(argb) * factor).toInt().coerceIn(0, 255)
            return Color.argb(a, r, g, b)
        }

        fun pushPoly(w0: V3, w1: V3, w2: V3, w3: V3, color: Int, stroke: Int = 0, shadeF: Float = 1f) {
            val c0 = toCam(w0.x, w0.y, w0.z)
            val c1 = toCam(w1.x, w1.y, w1.z)
            val c2 = toCam(w2.x, w2.y, w2.z)
            val c3 = toCam(w3.x, w3.y, w3.z)
            if (c0.z < NEAR_Z && c1.z < NEAR_Z && c2.z < NEAR_Z && c3.z < NEAR_Z) return
            val avgZ = (c0.z + c1.z + c2.z + c3.z) * 0.25f
            if (avgZ > MAX_RENDER_DIST) return
            val clipped = clipNear(listOf(c0, c1, c2, c3))
            if (clipped.size < 3) return
            // Distance fog factor subtly softens far walls
            val distFade = (1f - (avgZ / MAX_RENDER_DIST) * 0.22f).coerceIn(0.72f, 1f)
            val finalDepth = clipped.sumOf { (it.x * it.x + it.y * it.y + it.z * it.z).toDouble() }.toFloat() / clipped.size
            quads.add(CamQuad(clipped, shade(color, shadeF * distFade), stroke, finalDepth))
        }

        fun addBox(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            baseColor: Int,
            strokeColor: Int = Color.argb(38, 15, 23, 42)
        ) {
            val minX = min(x0, x1); val maxX = max(x0, x1)
            val minY = min(y0, y1); val maxY = max(y0, y1)
            val minZ = min(z0, z1); val maxZ = max(z0, z1)
            if (maxX - minX < 0.02f || maxY - minY < 0.02f || maxZ - minZ < 0.02f) return
            // Distance cull whole box
            val cx = (minX + maxX) * 0.5f - pose.x
            val cz = (minZ + maxZ) * 0.5f - pose.z
            if (sqrt(cx * cx + cz * cz) > MAX_RENDER_DIST + 10f) return

            val v000 = V3(minX, minY, minZ); val v100 = V3(maxX, minY, minZ)
            val v101 = V3(maxX, minY, maxZ); val v001 = V3(minX, minY, maxZ)
            val v010 = V3(minX, maxY, minZ); val v110 = V3(maxX, maxY, minZ)
            val v111 = V3(maxX, maxY, maxZ); val v011 = V3(minX, maxY, maxZ)

            pushPoly(v001, v101, v111, v011, baseColor, strokeColor, 0.96f) // front
            pushPoly(v100, v000, v010, v110, baseColor, strokeColor, 0.80f) // back
            pushPoly(v101, v100, v110, v111, baseColor, strokeColor, 0.88f) // right
            pushPoly(v000, v001, v011, v010, baseColor, strokeColor, 0.84f) // left
            pushPoly(v010, v110, v111, v011, baseColor, strokeColor, 1.08f) // top
            pushPoly(v000, v100, v101, v001, baseColor, strokeColor, 0.68f) // bottom
        }

        // Architectural Interior Palette
        val wallCream = Color.parseColor("#F5F1E8")
        val wallAccent = Color.parseColor("#E5DED0")
        val skirtCol = Color.parseColor("#5C4033")
        val ceilCol = Color.parseColor("#FAF9F6")
        val tileA = Color.parseColor("#EAE5DB")
        val tileB = Color.parseColor("#DFD9CE")
        val bathTile = Color.parseColor("#CFE3EC")
        val kitTile = Color.parseColor("#E5E7EB")
        val woodDoor = Color.parseColor("#8B5A2B")
        val woodDark = Color.parseColor("#4A2F1D")
        val ledWarm = Color.parseColor("#FEF08A")
        val sofaCol = Color.parseColor("#2E4A7D")
        val bedSheet = Color.parseColor("#BFDBFE")
        val pillowCol = Color.WHITE
        val granite = Color.parseColor("#272B33")
        val metalCol = Color.parseColor("#94A3B8")
        val brassCol = Color.parseColor("#D97706")
        val glassCol = Color.argb(120, 125, 211, 252)
        val plantCol = Color.parseColor("#16A34A")
        val carBlue = Color.parseColor("#1D4ED8")
        val roadCol = Color.parseColor("#475569")
        val grassCol = Color.parseColor("#4D7C0F")

        // Exterior lawn & approach road outside front plot edge
        pushPoly(
            V3(-24f, 0f, project.plotL), V3(project.plotW + 24f, 0f, project.plotL),
            V3(project.plotW + 24f, 0f, project.plotL + 28f), V3(-24f, 0f, project.plotL + 28f),
            roadCol, 0, 0.92f
        )
        pushPoly(
            V3(-24f, 0f, -18f), V3(project.plotW + 24f, 0f, -18f),
            V3(project.plotW + 24f, 0f, project.plotL), V3(-24f, 0f, project.plotL),
            grassCol, 0, 0.88f
        )
        // Plinth base
        addBox(-0.6f, 0f, -0.6f, project.plotW + 0.6f, PLINTH_Y, project.plotL + 0.6f, Color.parseColor("#94A3B8"))

        // Render wall segment with realistic doorway/window cutout honoring doorOffsetRatio
        fun addWallSeg(
            alongX: Boolean,
            fixed0: Float,
            fixed1: Float,
            span0: Float,
            span1: Float,
            yBot: Float,
            yTop: Float,
            hasDoor: Boolean,
            doorW: Float,
            doorH: Float,
            doorOffsetRatio: Float,
            doorType: String,
            hasWindow: Boolean,
            winW: Float,
            wallColor: Int
        ) {
            val len = span1 - span0
            if (len < 0.1f) return
            fun segBox(s0: Float, s1: Float, yy0: Float, yy1: Float, col: Int = wallColor) {
                if (s1 - s0 < 0.04f || yy1 - yy0 < 0.04f) return
                if (alongX) addBox(s0, yy0, fixed0, s1, yy1, fixed1, col)
                else addBox(fixed0, yy0, s0, fixed1, yy1, s1, col)
            }

            if (hasDoor && len > 2.65f) {
                val maxOpen = (len - 0.6f).coerceAtLeast(1.8f)
                val openW = doorW.coerceIn(min(2.0f, maxOpen), maxOpen)
                val off = doorOffsetRatio.coerceIn(0.12f, 0.88f)
                val oMin = span0 + 0.15f
                val oMax = max(oMin, span1 - openW - 0.15f)
                val o0 = (span0 + (len - openW) * off).coerceIn(oMin, oMax)
                val o1 = min(span1 - 0.05f, o0 + openW)
                val dTopMax = max(yBot + 3.5f, yTop - 0.3f)
                val dTop = min(dTopMax, yBot + doorH.coerceIn(4.0f, 8.2f))
                segBox(span0, o0, yBot, yTop)
                segBox(o1, span1, yBot, yTop)
                segBox(o0, o1, dTop, yTop)
                // Dark timber door frame (always open passageway so camera sees straight into next room!)
                segBox(o0, o0 + 0.14f, yBot, dTop, woodDark)
                segBox(o1 - 0.14f, o1, yBot, dTop, woodDark)
                segBox(o0, o1, dTop - 0.14f, dTop, woodDark)
                if (doorType.lowercase() != "arch") {
                    // Half-open angled timber leaf tucked neatly at hinge side
                    val leafCol = if (doorType.lowercase() == "sliding") glassCol else woodDoor
                    val midF = (fixed0 + fixed1) * 0.5f
                    if (alongX) {
                        addBox(o0 + 0.14f, yBot + 0.05f, midF - 0.18f, o0 + 0.28f, dTop - 0.14f, midF - 1.55f, leafCol)
                    } else {
                        addBox(midF - 0.18f, yBot + 0.05f, o0 + 0.14f, midF - 1.55f, dTop - 0.14f, o0 + 0.28f, leafCol)
                    }
                }
                // Baseboard skirting
                segBox(span0, o0, yBot, yBot + 0.38f, skirtCol)
                segBox(o1, span1, yBot, yBot + 0.38f, skirtCol)
            } else if (hasWindow && len > 2.35f) {
                val maxOpen = (len - 0.6f).coerceAtLeast(1.4f)
                val openW = winW.coerceIn(min(1.6f, maxOpen), maxOpen)
                val o0 = span0 + (len - openW) * 0.5f
                val o1 = o0 + openW
                val sillY = yBot + 3.0f
                val lintelY = max(sillY + 1.0f, min(yTop - 0.4f, sillY + 4.0f))
                segBox(span0, o0, yBot, yTop)
                segBox(o1, span1, yBot, yTop)
                segBox(o0, o1, yBot, sillY)
                segBox(o0, o1, lintelY, yTop)
                segBox(o0, o1, sillY, lintelY, glassCol)
                // Window frame mullion
                val wm = (o0 + o1) * 0.5f
                segBox(wm - 0.05f, wm + 0.05f, sillY, lintelY, woodDark)
                segBox(span0, span1, yBot, yBot + 0.38f, skirtCol)
            } else {
                segBox(span0, span1, yBot, yTop)
                segBox(span0, span1, yBot, yBot + 0.38f, skirtCol)
            }
        }

        // Render active floor and adjacent floor for natural stair/exterior views
        for (f in 0 until project.floors) {
            val fy = PLINTH_Y + f * FLOOR_H
            val yFloor = fy + SLAB_T
            val yCeil = fy + FLOOR_H - SLAB_T
            val isNearViewerFloor = kotlin.math.abs(f - pose.floorIndex) <= 1
            if (!isNearViewerFloor) continue

            val blocks = project.blocksForFloor(f)
            for (b in blocks) {
                val cx = b.x + b.w * 0.5f
                val cz = b.y + b.h * 0.5f
                val dist = sqrt((cx - pose.x) * (cx - pose.x) + (cz - pose.z) * (cz - pose.z))
                if (dist > MAX_RENDER_DIST) continue

                val minDim = min(b.w, b.h)
                if (minDim < 0.3f) continue
                val maxWt = max(0.08f, minDim * 0.18f)
                val rawWt = if (b.wallThickness > 0.05f) b.wallThickness else project.innerWallInches / 12f
                val wt = rawWt.coerceIn(min(0.28f, maxWt), maxWt)

                when (b.type) {
                    "gate" -> {
                        addBox(b.x - 0.5f, 0f, b.y, b.x, PLINTH_Y + 5.2f, b.y + max(0.8f, b.h), Color.parseColor("#64748B"))
                        addBox(b.x + b.w, 0f, b.y, b.x + b.w + 0.5f, PLINTH_Y + 5.2f, b.y + max(0.8f, b.h), Color.parseColor("#64748B"))
                        addBox(b.x - 0.4f, PLINTH_Y + 5.2f, b.y + 0.2f, b.x - 0.1f, PLINTH_Y + 5.8f, b.y + 0.6f, ledWarm, 0)
                        addBox(b.x + b.w + 0.1f, PLINTH_Y + 5.2f, b.y + 0.2f, b.x + b.w + 0.4f, PLINTH_Y + 5.8f, b.y + 0.6f, ledWarm, 0)
                    }
                    "parking" -> {
                        pushPoly(V3(b.x, yFloor, b.y), V3(b.x + b.w, yFloor, b.y), V3(b.x + b.w, yFloor, b.y + b.h), V3(b.x, yFloor, b.y + b.h), Color.parseColor("#94A3B8"), Color.argb(40, 15, 23, 42))
                        // Overhead parking porch ceiling slab
                        pushPoly(V3(b.x, yCeil, b.y), V3(b.x + b.w, yCeil, b.y), V3(b.x + b.w, yCeil, b.y + b.h), V3(b.x, yCeil, b.y + b.h), ceilCol, 0, 0.90f)
                        if (b.w >= 7f && b.h >= 12f) {
                            val cw = min(5.2f, b.w * 0.52f)
                            val cl = min(11.6f, b.h * 0.68f)
                            val carX = b.x + (b.w - cw) * 0.5f
                            val carZ = b.y + (b.h - cl) * 0.5f
                            addBox(carX, yFloor + 0.6f, carZ, carX + cw, yFloor + 2.2f, carZ + cl, carBlue)
                            addBox(carX + 0.35f, yFloor + 2.2f, carZ + cl * 0.22f, carX + cw - 0.35f, yFloor + 3.9f, carZ + cl * 0.72f, glassCol)
                            addBox(carX + 0.4f, yFloor + 3.9f, carZ + cl * 0.26f, carX + cw - 0.4f, yFloor + 4.1f, carZ + cl * 0.68f, carBlue)
                        }
                    }
                    "passage" -> {
                        pushPoly(V3(b.x, yFloor, b.y), V3(b.x + b.w, yFloor, b.y), V3(b.x + b.w, yFloor, b.y + b.h), V3(b.x, yFloor, b.y + b.h), tileB, Color.argb(35, 15, 23, 42))
                        pushPoly(V3(b.x, yCeil, b.y), V3(b.x + b.w, yCeil, b.y), V3(b.x + b.w, yCeil, b.y + b.h), V3(b.x, yCeil, b.y + b.h), ceilCol, 0, 0.95f)
                        addBox(cx - 0.35f, yCeil - 0.1f, cz - 0.35f, cx + 0.35f, yCeil, cz + 0.35f, ledWarm, 0)
                    }
                    "balcony" -> {
                        pushPoly(V3(b.x, yFloor, b.y), V3(b.x + b.w, yFloor, b.y), V3(b.x + b.w, yFloor, b.y + b.h), V3(b.x, yFloor, b.y + b.h), tileA, Color.argb(35, 15, 23, 42))
                        addBox(b.x, yFloor, b.y + b.h - 0.14f, b.x + b.w, yFloor + 3.2f, b.y + b.h, glassCol)
                        addBox(b.x, yFloor + 3.2f, b.y + b.h - 0.22f, b.x + b.w, yFloor + 3.4f, b.y + b.h + 0.08f, metalCol)
                        if (b.w > 4f) {
                            addBox(b.x + 0.4f, yFloor, b.y + b.h - 1.4f, b.x + 1.5f, yFloor + 1.1f, b.y + b.h - 0.4f, Color.parseColor("#CBD5E1"))
                            addBox(b.x + 0.5f, yFloor + 1.1f, b.y + b.h - 1.3f, b.x + 1.4f, yFloor + 2.7f, b.y + b.h - 0.5f, plantCol)
                            addBox(b.x + b.w - 1.5f, yFloor, b.y + b.h - 1.4f, b.x + b.w - 0.4f, yFloor + 1.1f, b.y + b.h - 0.4f, Color.parseColor("#CBD5E1"))
                            addBox(b.x + b.w - 1.4f, yFloor + 1.1f, b.y + b.h - 1.3f, b.x + b.w - 0.5f, yFloor + 2.7f, b.y + b.h - 0.5f, plantCol)
                        }
                    }
                    "stair" -> {
                        val steps = 12
                        val stepRise = (FLOOR_H - SLAB_T) / steps
                        val runStep = b.h / steps
                        for (s in 0 until steps) {
                            val sz0 = b.y + b.h - (s + 1) * runStep
                            val sz1 = b.y + b.h - s * runStep
                            addBox(b.x + wt, yFloor, sz0, b.x + b.w - wt, yFloor + (s + 1) * stepRise, sz1, Color.parseColor("#D6D3D1"))
                        }
                        addBox(b.x, yFloor, b.y, b.x + wt, yCeil, b.y + b.h, wallAccent)
                        addBox(b.x + b.w - wt, yFloor, b.y, b.x + b.w, yCeil, b.y + b.h, wallAccent)
                    }
                    "ots" -> {
                        pushPoly(V3(b.x, yFloor, b.y), V3(b.x + b.w, yFloor, b.y), V3(b.x + b.w, yFloor, b.y + b.h), V3(b.x, yFloor, b.y + b.h), Color.parseColor("#CBD5E1"))
                    }
                    "column" -> addBox(b.x, yFloor, b.y, b.x + b.w, yCeil, b.y + b.h, Color.parseColor("#94A3B8"))
                    else -> {
                        // Tiled Floor (subtle checkerboard grout grid gives realistic eye-level depth)
                        val fColA = when (b.type) {
                            "bath" -> bathTile
                            "kitchen" -> kitTile
                            else -> tileA
                        }
                        val fColB = when (b.type) {
                            "bath" -> Color.parseColor("#BDD6E2")
                            "kitchen" -> Color.parseColor("#D1D5DB")
                            else -> tileB
                        }
                        val cols = (b.w / 3.2f).toInt().coerceIn(2, 5)
                        val rows = (b.h / 3.2f).toInt().coerceIn(2, 5)
                        val tw = b.w / cols
                        val th = b.h / rows
                        for (ix in 0 until cols) {
                            for (iz in 0 until rows) {
                                val x0 = b.x + ix * tw; val z0 = b.y + iz * th
                                val tc = if ((ix + iz) % 2 == 0) fColA else fColB
                                pushPoly(V3(x0, yFloor, z0), V3(x0 + tw, yFloor, z0), V3(x0 + tw, yFloor, z0 + th), V3(x0, yFloor, z0 + th), tc, Color.argb(26, 15, 23, 42))
                            }
                        }

                        // Ceiling plane
                        pushPoly(V3(b.x, yCeil, b.y), V3(b.x + b.w, yCeil, b.y), V3(b.x + b.w, yCeil, b.y + b.h), V3(b.x, yCeil, b.y + b.h), ceilCol, Color.argb(22, 100, 116, 139), 0.96f)

                        // All 4 walls with custom door/window cutouts
                        val wColor = if (b.type == "bath") Color.parseColor("#E0F2FE") else wallCream
                        addWallSeg(true, b.y, b.y + wt, b.x, b.x + b.w, yFloor, yCeil, b.door == BlockSide.TOP, b.doorWidthFt, b.doorHeightFt, b.doorOffsetRatio, b.doorType, b.window == BlockSide.TOP, b.windowWidthFt, wColor)
                        addWallSeg(true, b.y + b.h - wt, b.y + b.h, b.x, b.x + b.w, yFloor, yCeil, b.door == BlockSide.BOTTOM, b.doorWidthFt, b.doorHeightFt, b.doorOffsetRatio, b.doorType, b.window == BlockSide.BOTTOM, b.windowWidthFt, wColor)
                        addWallSeg(false, b.x, b.x + wt, b.y + wt, b.y + b.h - wt, yFloor, yCeil, b.door == BlockSide.LEFT, b.doorWidthFt, b.doorHeightFt, b.doorOffsetRatio, b.doorType, b.window == BlockSide.LEFT, b.windowWidthFt, wallAccent)
                        addWallSeg(false, b.x + b.w - wt, b.x + b.w, b.y + wt, b.y + b.h - wt, yFloor, yCeil, b.door == BlockSide.RIGHT, b.doorWidthFt, b.doorHeightFt, b.doorOffsetRatio, b.doorType, b.window == BlockSide.RIGHT, b.windowWidthFt, wallAccent)

                        // Recessed LED downlights + spinning ceiling fan
                        val ix0 = b.x + wt; val iz0 = b.y + wt
                        val iw = b.w - wt * 2f; val ih = b.h - wt * 2f
                        if (iw >= 4.5f && ih >= 4.5f) {
                            val ox = min(1.8f, iw * 0.24f)
                            val oz = min(1.8f, ih * 0.24f)
                            listOf(ix0 + ox, ix0 + iw - ox).forEach { lx ->
                                listOf(iz0 + oz, iz0 + ih - oz).forEach { lz ->
                                    addBox(lx - 0.26f, yCeil - 0.08f, lz - 0.26f, lx + 0.26f, yCeil, lz + 0.26f, ledWarm, 0)
                                }
                            }
                            if (b.type in setOf("bedroom", "master", "living", "dining", "office", "shop")) {
                                addBox(cx - 0.06f, yCeil - 1.15f, cz - 0.06f, cx + 0.06f, yCeil, cz + 0.06f, metalCol, 0)
                                addBox(cx - 0.36f, yCeil - 1.32f, cz - 0.36f, cx + 0.36f, yCeil - 1.12f, cz + 0.36f, brassCol, 0)
                                val bl = min(2.0f, min(iw, ih) * 0.24f)
                                val by = yCeil - 1.24f
                                for (i in 0 until 3) {
                                    val ang = fanAngleRad + (i * 2.0 * PI / 3.0).toFloat()
                                    val ca = cos(ang); val sa = sin(ang)
                                    fun bp(lx: Float, lz: Float) = V3(cx + lx * ca - lz * sa, by, cz + lx * sa + lz * ca)
                                    pushPoly(bp(0.32f, -0.17f), bp(0.32f + bl, -0.17f), bp(0.32f + bl, 0.17f), bp(0.32f, 0.17f), woodDark, 0)
                                }
                            }
                        }

                        // Room Interior Furniture
                        if (project.showFurniture && iw >= 3.2f && ih >= 3.2f) {
                            drawRoomFurniture(b, yFloor, wt, ::addBox, woodDoor, woodDark, sofaCol, bedSheet, pillowCol, granite, metalCol, ledWarm, glassCol)
                        }
                    }
                }
            }
        }

        // Painter's sort back-to-front
        quads.sortByDescending { it.depth }

        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.85f }
        val path = Path()
        val halfW = width * 0.5f
        val halfH = height * 0.5f

        for (q in quads) {
            path.reset()
            var valid = true
            q.pts.forEachIndexed { i, p ->
                val safeZ = max(NEAR_Z, p.z)
                val invZ = focal / safeZ
                val sx = halfW + p.x * invZ
                val sy = halfH - p.y * invZ
                if (!sx.isFinite() || !sy.isFinite()) {
                    valid = false
                    return@forEachIndexed
                }
                if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            if (!valid) continue
            path.close()
            fillP.color = q.fillColor
            canvas.drawPath(path, fillP)
            if (q.strokeColor != 0) {
                strokeP.color = q.strokeColor
                canvas.drawPath(path, strokeP)
            }
        }
    }

    private fun drawRoomFurniture(
        b: RoomBlock,
        yFloor: Float,
        wt: Float,
        addBox: (Float, Float, Float, Float, Float, Float, Int, Int) -> Unit,
        woodDoor: Int,
        woodDark: Int,
        sofaCol: Int,
        bedSheet: Int,
        pillowCol: Int,
        granite: Int,
        metalCol: Int,
        ledWarm: Int,
        glassCol: Int
    ) {
        val ix0 = b.x + wt
        val iz0 = b.y + wt
        val iw = b.w - wt * 2f
        val ih = b.h - wt * 2f
        val st = Color.argb(42, 15, 23, 42)
        when (b.type) {
            "bedroom", "master" -> {
                val bw = min(iw * 0.56f, 6.0f)
                val bl = min(ih * 0.52f, 6.4f)
                val bx = ix0 + (iw - bw) * 0.5f
                val bz = iz0 + 0.35f
                addBox(bx, yFloor, bz, bx + bw, yFloor + 0.9f, bz + bl, woodDark, st)
                addBox(bx + 0.1f, yFloor + 0.9f, bz + 0.15f, bx + bw - 0.1f, yFloor + 1.55f, bz + bl - 0.1f, bedSheet, st)
                addBox(bx + 0.1f, yFloor + 1.55f, bz + bl * 0.45f, bx + bw - 0.1f, yFloor + 1.66f, bz + bl - 0.1f, sofaCol, st)
                addBox(bx + bw * 0.12f, yFloor + 1.55f, bz + 0.35f, bx + bw * 0.46f, yFloor + 1.88f, bz + 1.25f, pillowCol, st)
                addBox(bx + bw * 0.54f, yFloor + 1.55f, bz + 0.35f, bx + bw * 0.88f, yFloor + 1.88f, bz + 1.25f, pillowCol, st)
                addBox(bx, yFloor + 0.9f, bz, bx + bw, yFloor + 3.4f, bz + 0.30f, woodDark, st)
                if (iw > 7f && ih > 7f) {
                    addBox(ix0 + iw - 1.9f, yFloor, iz0 + ih * 0.45f, ix0 + iw - 0.1f, yFloor + 7.2f, iz0 + ih - 0.4f, woodDoor, st)
                }
            }
            "living" -> {
                val d = min(iw, ih) * 0.22f
                addBox(ix0 + 0.4f, yFloor, iz0 + 0.4f, ix0 + iw * 0.72f, yFloor + 1.45f, iz0 + 0.4f + d, sofaCol, st)
                addBox(ix0 + 0.4f, yFloor + 1.45f, iz0 + 0.4f, ix0 + iw * 0.72f, yFloor + 2.8f, iz0 + 0.85f, sofaCol, st)
                addBox(ix0 + iw * 0.30f, yFloor, iz0 + ih * 0.36f, ix0 + iw * 0.62f, yFloor + 1.2f, iz0 + ih * 0.56f, woodDark, st)
                addBox(ix0 + iw - 1.3f, yFloor, iz0 + ih * 0.24f, ix0 + iw - 0.15f, yFloor + 1.6f, iz0 + ih * 0.68f, woodDark, st)
                addBox(ix0 + iw - 0.32f, yFloor + 2.9f, iz0 + ih * 0.30f, ix0 + iw - 0.15f, yFloor + 5.5f, iz0 + ih * 0.62f, Color.parseColor("#0F172A"), 0)
            }
            "dining" -> {
                val tw = min(iw * 0.55f, 5.8f)
                val tl = min(ih * 0.38f, 3.4f)
                val tx = ix0 + (iw - tw) * 0.5f
                val tz = iz0 + (ih - tl) * 0.5f
                addBox(tx, yFloor + 2.3f, tz, tx + tw, yFloor + 2.55f, tz + tl, woodDoor, st)
                addBox(tx + 0.2f, yFloor, tz + 0.2f, tx + 0.45f, yFloor + 2.3f, tz + 0.45f, woodDark, 0)
                addBox(tx + tw - 0.45f, yFloor, tz + 0.2f, tx + tw - 0.2f, yFloor + 2.3f, tz + 0.45f, woodDark, 0)
                addBox(tx + 0.2f, yFloor, tz + tl - 0.45f, tx + 0.45f, yFloor + 2.3f, tz + tl - 0.2f, woodDark, 0)
                addBox(tx + tw - 0.45f, yFloor, tz + tl - 0.45f, tx + tw - 0.2f, yFloor + 2.3f, tz + tl - 0.2f, woodDark, 0)
                listOf(0.28f, 0.72f).forEach { frac ->
                    val cx = tx + tw * frac
                    addBox(cx - 0.65f, yFloor, tz - 1.35f, cx + 0.65f, yFloor + 1.5f, tz - 0.2f, sofaCol, st)
                    addBox(cx - 0.65f, yFloor, tz + tl + 0.2f, cx + 0.65f, yFloor + 1.5f, tz + tl + 1.35f, sofaCol, st)
                }
            }
            "kitchen" -> {
                val cd = min(iw, ih) * 0.26f
                addBox(ix0, yFloor, iz0, ix0 + iw, yFloor + 2.75f, iz0 + cd, woodDoor, st)
                addBox(ix0, yFloor + 2.75f, iz0, ix0 + iw, yFloor + 2.92f, iz0 + cd + 0.08f, granite, 0)
                addBox(ix0, yFloor, iz0 + cd, ix0 + cd, yFloor + 2.75f, iz0 + ih * 0.76f, woodDoor, st)
                addBox(ix0, yFloor + 2.75f, iz0 + cd, ix0 + cd + 0.08f, yFloor + 2.92f, iz0 + ih * 0.76f, granite, 0)
                val hx = ix0 + iw * 0.55f
                addBox(hx - 1.1f, yFloor + 5.2f, iz0 + 0.1f, hx + 1.1f, yFloor + 5.8f, iz0 + cd, metalCol, st)
                addBox(hx - 0.45f, yFloor + 5.8f, iz0 + 0.1f, hx + 0.45f, yFloor + 8.6f, iz0 + 0.9f, metalCol, st)
            }
            "bath" -> {
                addBox(ix0 + iw - 1.7f, yFloor, iz0 + 0.3f, ix0 + iw - 0.4f, yFloor + 2.2f, iz0 + 1.0f, Color.WHITE, st)
                addBox(ix0 + iw - 1.55f, yFloor, iz0 + 1.0f, ix0 + iw - 0.55f, yFloor + 1.35f, iz0 + 2.2f, Color.WHITE, st)
                addBox(ix0 + 0.2f, yFloor + 2.2f, iz0 + ih * 0.42f, ix0 + 1.6f, yFloor + 2.85f, iz0 + ih * 0.42f + 1.8f, Color.WHITE, st)
                addBox(ix0 + 0.08f, yFloor + 3.3f, iz0 + ih * 0.44f, ix0 + 0.16f, yFloor + 5.8f, iz0 + ih * 0.44f + 1.6f, glassCol, 0)
            }
            "puja" -> {
                val mw = min(iw * 0.5f, 3.4f)
                val mx = ix0 + (iw - mw) * 0.5f
                addBox(mx, yFloor, iz0 + 0.3f, mx + mw, yFloor + 3.2f, iz0 + 1.6f, woodDoor, st)
                addBox(mx + mw * 0.35f, yFloor + 3.2f, iz0 + 0.6f, mx + mw * 0.65f, yFloor + 3.7f, iz0 + 1.1f, ledWarm, 0)
            }
        }
    }
}
