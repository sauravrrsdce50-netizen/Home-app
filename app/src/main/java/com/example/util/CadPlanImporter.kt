package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.ProjectSerializer
import com.example.model.BLOCK_CATALOG
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.PlanGenerator
import com.example.model.RoomBlock
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Editable draft produced by DXF CAD import or offline Photo-to-Plan analysis
 * before committing to a full editable HouseProject (2D + 3D + Elevations + Structural + Walkthrough).
 */
data class ImportedDraftPlan(
    val sourceLabel: String,
    val plotW: Float,
    val plotL: Float,
    val detectedUnitNote: String,
    val rooms: List<RoomBlock>,
    val previewBitmap: Bitmap? = null
) {
    /**
     * Scales the detected normalized rooms proportionally to any user-edited plot width/length.
     */
    fun toHouseProject(
        baseProject: HouseProject,
        targetW: Float,
        targetL: Float,
        facing: String,
        floors: Int,
        editedRooms: List<RoomBlock> = rooms
    ): HouseProject {
        val sx = if (plotW > 0.1f) targetW / plotW else 1f
        val sy = if (plotL > 0.1f) targetL / plotL else 1f
        val outerFt = baseProject.outerWallInches / 12f
        val innerFt = baseProject.innerWallInches / 12f

        val scaled = editedRooms.map { b ->
            val nx = snap2(b.x * sx).coerceIn(0f, max(0f, targetW - 1f))
            val ny = snap2(b.y * sy).coerceIn(0f, max(0f, targetL - 1f))
            val nw = snap2(b.w * sx).coerceIn(1f, max(1f, targetW - nx))
            val nh = snap2(b.h * sy).coerceIn(1f, max(1f, targetL - ny))
            val isOpen = b.type == "parking" || b.type == "passage" || b.type == "ots" || b.type == "gate" || b.type == "balcony"
            val touchesOuter = nx <= 0.6f || ny <= 0.6f || nx + nw >= targetW - 0.6f || ny + nh >= targetL - 0.6f
            val wt = if (isOpen) 0f else if (touchesOuter || b.type == "shop") outerFt else innerFt
            val doorSide = if (isOpen && b.type != "balcony") BlockSide.NONE else BlockSide.BOTTOM
            val winSide = if (isOpen) BlockSide.NONE else if (touchesOuter) {
                when {
                    ny <= 0.6f -> BlockSide.TOP
                    ny + nh >= targetL - 0.6f -> BlockSide.BOTTOM
                    nx <= 0.6f -> BlockSide.LEFT
                    else -> BlockSide.RIGHT
                }
            } else BlockSide.TOP

            b.copy(
                id = "b_" + UUID.randomUUID().toString().take(8),
                x = nx,
                y = ny,
                w = nw,
                h = nh,
                wallThickness = wt,
                door = doorSide,
                window = winSide,
                doorWidthFt = when (b.type) {
                    "bath", "puja", "store" -> 2.5f
                    "living", "shop" -> 3.5f
                    else -> 3.0f
                },
                windowWidthFt = when (b.type) {
                    "bath", "puja", "store" -> 2.5f
                    "living", "shop" -> 5.0f
                    else -> 4.0f
                }
            )
        }

        val upper = PlanGenerator.copyForUpperFloor(scaled)
        val floorList = List(4) { idx ->
            when {
                idx == 0 -> scaled
                idx < floors -> upper.map { it.copy(id = "b_" + UUID.randomUUID().toString().take(8)) }
                else -> emptyList()
            }
        }

        return baseProject.copy(
            plotW = targetW.coerceIn(5f, 500f),
            plotL = targetL.coerceIn(5f, 500f),
            facing = facing,
            floors = floors.coerceIn(1, 4),
            activeFloor = 0,
            floorBlocks = floorList
        )
    }

    private fun snap2(v: Float): Float = round(v * 4f) / 4f
}

sealed interface CadImportResult {
    data class DraftReady(val draft: ImportedDraftPlan) : CadImportResult
    data class FullProjectJson(val project: HouseProject, val fileName: String) : CadImportResult
    data class BinaryDwgUnsupported(val versionHeader: String, val message: String) : CadImportResult
    data class Error(val message: String) : CadImportResult
}

/**
 * Real ASCII DXF CAD parser (+ Aura design JSON loader + honest binary DWG detector).
 * Extracts LINE, LWPOLYLINE, POLYLINE, TEXT, and MTEXT entities from ENTITIES section.
 */
object CadPlanImporter {

    private data class Seg(val x1: Float, val y1: Float, val x2: Float, val y2: Float)
    private data class Poly(val pts: List<Pair<Float, Float>>, val closed: Boolean)
    private data class CadText(val x: Float, val y: Float, val text: String)

    fun importFromUri(context: Context, uri: Uri, displayName: String): CadImportResult {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return CadImportResult.Error("Could not read selected file.")
            parseBytes(bytes, displayName)
        } catch (e: Exception) {
            CadImportResult.Error("Import failed: ${e.localizedMessage ?: "unreadable file"}")
        }
    }

    fun parseBytes(bytes: ByteArray, displayName: String): CadImportResult {
        if (bytes.isEmpty()) return CadImportResult.Error("The selected file is empty.")

        // 1. Detect binary AutoCAD DWG signature (AC10xx) honestly — no fake mock parsing!
        val headAscii = bytes.copyOfRange(0, min(bytes.size, 6)).toString(Charsets.US_ASCII)
        if (headAscii.startsWith("AC10") || displayName.lowercase(Locale.US).endsWith(".dwg")) {
            return CadImportResult.BinaryDwgUnsupported(
                versionHeader = headAscii.takeIf { it.startsWith("AC10") } ?: "Binary DWG",
                message = "Binary AutoCAD .DWG (${headAscii.ifBlank { "proprietary binary" }}) cannot be decoded directly offline. Open it in AutoCAD, LibreCAD, or DWG FastView, choose Save As → ASCII DXF (.dxf), and import that .dxf file here — OR upload a clear photo/screenshot of the plan below!"
            )
        }

        val text = bytes.toString(Charsets.UTF_8)
        val trimmed = text.trimStart()

        // 2. Support native Aura design JSON project files seamlessly
        if (trimmed.startsWith("{")) {
            val project = ProjectSerializer.fromJson(trimmed)
            return if (project != null) {
                CadImportResult.FullProjectJson(project, displayName)
            } else {
                CadImportResult.Error("Invalid Aura design JSON file.")
            }
        }

        // 3. Parse ASCII DXF ENTITIES section
        if (!text.contains("SECTION") && !text.contains("ENTITIES") && !text.contains("LWPOLYLINE") && !text.contains("LINE")) {
            return CadImportResult.Error("Unsupported file format. Please choose an ASCII .dxf CAD file, Aura .json file, or use Upload Plan Photo.")
        }

        return parseDxf(text, displayName)
    }

    private fun parseDxf(content: String, displayName: String): CadImportResult {
        val lines = content.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val pairs = ArrayList<Pair<Int, String>>(lines.size / 2)
        var idx = 0
        while (idx + 1 < lines.size) {
            val code = lines[idx].trim().toIntOrNull()
            val value = lines[idx + 1].trim()
            if (code != null) pairs.add(code to value)
            idx += 2
        }

        val segments = mutableListOf<Seg>()
        val polylines = mutableListOf<Poly>()
        val texts = mutableListOf<CadText>()

        var inEntities = false
        var i = 0
        while (i < pairs.size) {
            val (code, valStr) = pairs[i]
            if (code == 2 && valStr.equals("ENTITIES", ignoreCase = true)) {
                inEntities = true
                i++
                continue
            }
            if (inEntities && code == 0 && valStr.equals("ENDSEC", ignoreCase = true)) {
                break
            }
            if (!inEntities) {
                i++
                continue
            }

            if (code == 0) {
                when (valStr.uppercase(Locale.US)) {
                    "LINE" -> {
                        var x1: Float? = null; var y1: Float? = null
                        var x2: Float? = null; var y2: Float? = null
                        var j = i + 1
                        while (j < pairs.size && pairs[j].first != 0) {
                            when (pairs[j].first) {
                                10 -> x1 = pairs[j].second.toFloatOrNull()
                                20 -> y1 = pairs[j].second.toFloatOrNull()
                                11 -> x2 = pairs[j].second.toFloatOrNull()
                                21 -> y2 = pairs[j].second.toFloatOrNull()
                            }
                            j++
                        }
                        if (x1 != null && y1 != null && x2 != null && y2 != null) {
                            segments.add(Seg(x1, y1, x2, y2))
                        }
                        i = j
                        continue
                    }
                    "LWPOLYLINE" -> {
                        val pts = mutableListOf<Pair<Float, Float>>()
                        var curX: Float? = null
                        var closed = false
                        var j = i + 1
                        while (j < pairs.size && pairs[j].first != 0) {
                            when (pairs[j].first) {
                                70 -> {
                                    val flags = pairs[j].second.toIntOrNull() ?: 0
                                    if ((flags and 1) != 0) closed = true
                                }
                                10 -> curX = pairs[j].second.toFloatOrNull()
                                20 -> {
                                    val cy = pairs[j].second.toFloatOrNull()
                                    if (curX != null && cy != null) {
                                        pts.add(curX to cy)
                                        curX = null
                                    }
                                }
                            }
                            j++
                        }
                        if (pts.size >= 3) {
                            polylines.add(Poly(pts, closed))
                        }
                        i = j
                        continue
                    }
                    "POLYLINE" -> {
                        val pts = mutableListOf<Pair<Float, Float>>()
                        var closed = false
                        var j = i + 1
                        while (j < pairs.size && !(pairs[j].first == 0 && pairs[j].second.equals("SEQEND", true))) {
                            if (pairs[j].first == 70) {
                                val flags = pairs[j].second.toIntOrNull() ?: 0
                                if ((flags and 1) != 0) closed = true
                            }
                            if (pairs[j].first == 0 && pairs[j].second.equals("VERTEX", true)) {
                                var vx: Float? = null; var vy: Float? = null
                                var k = j + 1
                                while (k < pairs.size && pairs[k].first != 0) {
                                    when (pairs[k].first) {
                                        10 -> vx = pairs[k].second.toFloatOrNull()
                                        20 -> vy = pairs[k].second.toFloatOrNull()
                                    }
                                    k++
                                }
                                if (vx != null && vy != null) pts.add(vx to vy)
                                j = k
                                continue
                            }
                            j++
                        }
                        if (pts.size >= 3) polylines.add(Poly(pts, closed))
                        i = j + 1
                        continue
                    }
                    "TEXT", "MTEXT" -> {
                        var tx: Float? = null; var ty: Float? = null
                        val sb = StringBuilder()
                        var j = i + 1
                        while (j < pairs.size && pairs[j].first != 0) {
                            when (pairs[j].first) {
                                10 -> tx = pairs[j].second.toFloatOrNull()
                                20 -> ty = pairs[j].second.toFloatOrNull()
                                1, 3 -> sb.append(pairs[j].second)
                            }
                            j++
                        }
                        val clean = cleanMText(sb.toString())
                        if (tx != null && ty != null && clean.isNotBlank()) {
                            texts.add(CadText(tx, ty, clean))
                        }
                        i = j
                        continue
                    }
                }
            }
            i++
        }

        // Convert polyline edges into segments as fallback too
        for (p in polylines) {
            for (k in 0 until p.pts.size - 1) {
                segments.add(Seg(p.pts[k].first, p.pts[k].second, p.pts[k + 1].first, p.pts[k + 1].second))
            }
            if (p.closed && p.pts.size >= 3) {
                segments.add(Seg(p.pts.last().first, p.pts.last().second, p.pts.first().first, p.pts.first().second))
            }
        }

        if (segments.isEmpty() && polylines.isEmpty()) {
            return CadImportResult.Error("No LINE or POLYLINE geometry found in DXF ENTITIES section.")
        }

        // Compute world bounds
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (s in segments) {
            minX = min(minX, min(s.x1, s.x2))
            maxX = max(maxX, max(s.x1, s.x2))
            minY = min(minY, min(s.y1, s.y2))
            maxY = max(maxY, max(s.y1, s.y2))
        }
        val rawW = (maxX - minX).coerceAtLeast(1f)
        val rawH = (maxY - minY).coerceAtLeast(1f)
        val maxRaw = max(rawW, rawH)

        // Heuristic unit detection (mm / cm / inches / feet)
        val (scaleToFt, unitNote) = when {
            maxRaw > 2500f -> (1f / 304.8f) to "Auto-detected mm → ft"
            maxRaw > 180f -> (1f / 12f) to "Auto-detected inches → ft"
            else -> 1f to "Interpreted directly in ft"
        }

        val plotW = (rawW * scaleToFt).coerceIn(8f, 300f)
        val plotL = (rawH * scaleToFt).coerceIn(8f, 300f)

        // Helper mapping DXF Y-up to canvas Y-down (front/road at bottom)
        fun toFtX(dx: Float) = ((dx - minX) * scaleToFt).coerceIn(0f, plotW)
        fun toFtY(dy: Float) = ((maxY - dy) * scaleToFt).coerceIn(0f, plotL)

        // 1. Try closed polylines as rooms first
        val polyRects = polylines.filter { it.closed || it.pts.size >= 4 }.mapNotNull { poly ->
            val pMinX = poly.pts.minOf { toFtX(it.first) }
            val pMaxX = poly.pts.maxOf { toFtX(it.first) }
            val pMinY = poly.pts.minOf { toFtY(it.second) }
            val pMaxY = poly.pts.maxOf { toFtY(it.second) }
            val w = pMaxX - pMinX
            val h = pMaxY - pMinY
            val isOuterBoundary = w >= plotW * 0.94f && h >= plotL * 0.94f
            if (isOuterBoundary || w < 2.2f || h < 2.2f) null
            else floatArrayOf(pMinX, pMinY, w, h)
        }

        val candidateRects = if (polyRects.size >= 2) {
            deduplicateRects(polyRects)
        } else {
            sliceFromAxisSegments(segments, plotW, plotL, ::toFtX, ::toFtY)
        }

        if (candidateRects.isEmpty()) {
            return CadImportResult.Error("DXF loaded, but no clear room rectangles were detected. Try ensuring rooms are drawn with closed polylines or orthogonal wall lines.")
        }

        // Map TEXT/MTEXT entities into candidate rooms
        val mappedTexts = texts.map { CadText(toFtX(it.x), toFtY(it.y), it.text) }
        val rooms = candidateRects.mapIndexed { idx, r ->
            val rx = r[0]; val ry = r[1]; val rw = r[2]; val rh = r[3]
            val insideText = mappedTexts.firstOrNull { t ->
                t.x in (rx - 0.5f)..(rx + rw + 0.5f) && t.y in (ry - 0.5f)..(ry + rh + 0.5f)
            }?.text
            val (type, label) = classifyRoom(insideText, rx, ry, rw, rh, plotW, plotL, idx)
            val color = BLOCK_CATALOG.firstOrNull { it.type == type }?.colorHex ?: 0xFF3B82F6
            RoomBlock(
                type = type,
                label = label,
                colorHex = color,
                x = round(rx * 4f) / 4f,
                y = round(ry * 4f) / 4f,
                w = round(rw * 4f) / 4f,
                h = round(rh * 4f) / 4f
            )
        }

        return CadImportResult.DraftReady(
            ImportedDraftPlan(
                sourceLabel = "DXF: $displayName (${rooms.size} rooms)",
                plotW = round(plotW * 2f) / 2f,
                plotL = round(plotL * 2f) / 2f,
                detectedUnitNote = "$unitNote • ${segments.size} segments, ${texts.size} labels",
                rooms = rooms
            )
        )
    }

    private fun sliceFromAxisSegments(
        segments: List<Seg>,
        plotW: Float,
        plotL: Float,
        toFtX: (Float) -> Float,
        toFtY: (Float) -> Float
    ): List<FloatArray> {
        val xs = mutableListOf(0f, plotW)
        val ys = mutableListOf(0f, plotL)
        val minWallSpan = min(plotW, plotL) * 0.16f

        for (s in segments) {
            val x1 = toFtX(s.x1); val y1 = toFtY(s.y1)
            val x2 = toFtX(s.x2); val y2 = toFtY(s.y2)
            if (abs(x1 - x2) < 0.35f && abs(y2 - y1) >= minWallSpan) {
                xs.add((x1 + x2) / 2f)
            } else if (abs(y1 - y2) < 0.35f && abs(x2 - x1) >= minWallSpan) {
                ys.add((y1 + y2) / 2f)
            }
        }

        val gridX = clusterCoords(xs, max(1.6f, plotW * 0.08f))
        val gridY = clusterCoords(ys, max(1.6f, plotL * 0.08f))
        val out = mutableListOf<FloatArray>()
        for (yi in 0 until gridY.size - 1) {
            for (xi in 0 until gridX.size - 1) {
                val rw = gridX[xi + 1] - gridX[xi]
                val rh = gridY[yi + 1] - gridY[yi]
                if (rw >= 2.5f && rh >= 2.5f) {
                    out.add(floatArrayOf(gridX[xi], gridY[yi], rw, rh))
                }
            }
        }
        return out.take(18)
    }

    private fun clusterCoords(raw: List<Float>, minGap: Float): List<Float> {
        val sorted = raw.sorted()
        val result = mutableListOf<Float>()
        for (v in sorted) {
            if (result.isEmpty() || v - result.last() >= minGap) {
                result.add(v)
            } else {
                result[result.lastIndex] = (result.last() + v) / 2f
            }
        }
        return result
    }

    private fun deduplicateRects(rects: List<FloatArray>): List<FloatArray> {
        val unique = mutableListOf<FloatArray>()
        for (r in rects) {
            val dup = unique.any { u ->
                abs(u[0] - r[0]) < 1.2f && abs(u[1] - r[1]) < 1.2f &&
                    abs(u[2] - r[2]) < 1.5f && abs(u[3] - r[3]) < 1.5f
            }
            if (!dup) unique.add(r)
        }
        return unique.take(24)
    }

    private fun cleanMText(raw: String): String =
        raw.replace(Regex("""\\P"""), " ")
            .replace(Regex("""\\[a-zA-Z0-9]+;"""), "")
            .replace("{", "")
            .replace("}", "")
            .trim()
            .take(28)

    internal fun classifyRoom(
        labelText: String?,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        plotW: Float,
        plotL: Float,
        index: Int
    ): Pair<String, String> {
        val norm = labelText?.lowercase(Locale.US).orEmpty()
        if (norm.isNotBlank()) {
            val type = when {
                "master" in norm || "m.bed" in norm || "m bed" in norm -> "master"
                "bed" in norm || "room" in norm -> "bedroom"
                "kit" in norm -> "kitchen"
                "liv" in norm || "hall" in norm || "draw" in norm || "lounge" in norm -> "living"
                "din" in norm -> "dining"
                "bath" in norm || "wc" in norm || "toilet" in norm || "wash" in norm -> "bath"
                "stair" in norm || "up" in norm -> "stair"
                "park" in norm || "porch" in norm || "garage" in norm || "car" in norm -> "parking"
                "balc" in norm || "sit out" in norm || "verand" in norm -> "balcony"
                "puja" in norm || "pooja" in norm || "temple" in norm -> "puja"
                "pass" in norm || "corridor" in norm || "lobby" in norm -> "passage"
                "shop" in norm -> "shop"
                "off" in norm || "study" in norm -> "office"
                "store" in norm -> "store"
                "ots" in norm || "duct" in norm || "shaft" in norm -> "ots"
                else -> "bedroom"
            }
            return type to labelText!!.trim()
        }

        // Positional architectural fallback when DXF/photo has no text labels
        val cy = (y + h / 2f) / plotL.coerceAtLeast(1f)
        val cx = (x + w / 2f) / plotW.coerceAtLeast(1f)
        val area = w * h
        return when {
            area < 48f && min(w, h) <= 6.2f -> "bath" to "Bath / Toilet"
            min(w, h) <= 4.6f && max(w, h) >= 8f -> "passage" to "Passage"
            cy > 0.66f && cx > 0.5f -> "parking" to "Parking / Porch"
            cy > 0.60f && cx <= 0.5f -> "living" to "Living Hall"
            cy in 0.34f..0.66f && cx < 0.38f -> "kitchen" to "Kitchen"
            cy in 0.34f..0.66f && cx > 0.62f -> "stair" to "Staircase"
            cy in 0.34f..0.66f -> "dining" to "Dining Hall"
            cy < 0.34f && cx < 0.5f -> "master" to "Master Bed"
            else -> "bedroom" to "Bedroom ${index + 1}"
        }
    }
}
