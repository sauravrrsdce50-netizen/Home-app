package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.view.Surface
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.StudioOfficeInfo
import com.example.ui.screens.ViewMode3D
import com.example.ui.screens.render3DScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * Generates multi-minute downloadable H.264 MP4 architectural walkthrough videos directly
 * on-device using MediaCodec + MediaMuxer (no external libraries required).
 *
 * Includes complete building spacing coverage:
 *  - Intro title card with Aura design logo & Patna contact details
 *  - Full 360° Daylight 4-side exterior spacing orbit (Front -> Right -> Rear -> Left) with 3D plot dimension bars
 *  - Warm Dusk LED facade showcase
 *  - Floor-by-floor bird's-eye cutaway spacing overview
 *  - Smooth room-by-room guided interior walkthrough visiting every room on every floor
 *    with active room gold highlight, 2D mini key-plan map, and exact spacing/dimension HUD
 *  - Outro summary card with total plot/built-up area and room count
 */
object WalkthroughVideoExporter {

    private const val MIME_TYPE = "video/avc"
    private const val VIDEO_WIDTH = 960
    private const val VIDEO_HEIGHT = 544 // Divisible by 16 for universal H.264 encoder compatibility
    private const val BIT_RATE = 1_850_000
    private const val I_FRAME_INTERVAL = 2

    enum class WalkthroughDuration(val seconds: Int, val label: String, val fps: Int) {
        SEC_30(30, "30 sec", 15),
        MIN_1(60, "1 min", 15),
        MIN_2(120, "2 min", 15),
        MIN_3(180, "3 min", 15)
    }

    internal data class CameraState(
        val viewMode: ViewMode3D,
        val dusk: Boolean,
        val yaw: Float,
        val pitch: Float,
        val zoom: Float,
        val cutawayFloor: Float,
        val targetX: Float,
        val targetZ: Float,
        val highlightBlockId: String?,
        val showSpacingGuides: Boolean,
        val activeFloorIndex: Int,
        val chapterTag: String,
        val title: String,
        val roomDims: String,
        val roomExtra: String
    )

    internal data class TourStop(
        val startT: Float,
        val endT: Float,
        val floorIndex: Int,
        val block: RoomBlock?,
        val stateStart: CameraState,
        val stateEnd: CameraState
    )

    internal data class TourPlan(
        val duration: WalkthroughDuration,
        val stops: List<TourStop>,
        val totalTourableRooms: Int
    )

    private fun floorLabel(f: Int): String = when (f) {
        0 -> "Ground Floor"
        1 -> "First Floor"
        2 -> "Second Floor"
        else -> "Floor $f"
    }

    /**
     * Builds a smooth, continuous camera itinerary visiting all 4 exterior sides,
     * dusk LED pass, each floor's full spacing cutaway, and EVERY room on EVERY floor.
     */
    internal fun buildTourTimeline(project: HouseProject, duration: WalkthroughDuration): TourPlan {
        val stops = mutableListOf<TourStop>()
        val plotW = project.plotW
        val plotL = project.plotL

        val tourRooms = mutableListOf<Pair<Int, RoomBlock>>()
        for (f in 0 until project.floors) {
            val blocks = project.blocksForFloor(f)
                .filter { it.type != "column" && it.type != "gate" && it.w >= 2f && it.h >= 2f }
                // Order front-to-back, left-to-right so walking path feels natural
                .sortedWith(compareByDescending<RoomBlock> { it.y }.thenBy { it.x })
            blocks.forEach { tourRooms.add(f to it) }
        }
        val totalRooms = tourRooms.size.coerceAtLeast(1)

        // Weighted timeline fractions across the active 3D video body (0.0 -> 1.0)
        val extStart = 0.00f; val extEnd = 0.24f
        val duskStart = 0.24f; val duskEnd = 0.34f
        val overviewStart = 0.34f; val overviewEnd = 0.48f
        val roomsStart = 0.48f; val roomsEnd = 1.00f

        // Chapter 1: 4-Side Exterior Spacing Orbit (Daylight, with Front/Rear/Side plot dimensions)
        val extSides = listOf(
            "FRONT FACADE • ${plotW.toInt()}' Width" to 0.0f,
            "RIGHT SIDE ELEVATION • ${plotL.toInt()}' Length" to (PI.toFloat() * 0.5f),
            "REAR ELEVATION • ${plotW.toInt()}' Width" to PI.toFloat(),
            "LEFT SIDE ELEVATION • ${plotL.toInt()}' Length" to (PI.toFloat() * 1.5f)
        )
        val extSeg = (extEnd - extStart) / extSides.size
        extSides.forEachIndexed { idx, (label, startYaw) ->
            val sT = extStart + idx * extSeg
            val eT = sT + extSeg
            val endYaw = startYaw + PI.toFloat() * 0.5f
            stops.add(
                TourStop(
                    startT = sT, endT = eT, floorIndex = 0, block = null,
                    stateStart = CameraState(
                        viewMode = ViewMode3D.RENDERED, dusk = false,
                        yaw = startYaw, pitch = 0.34f, zoom = 0.94f,
                        cutawayFloor = project.floors.toFloat(),
                        targetX = 0f, targetZ = 0f, highlightBlockId = null,
                        showSpacingGuides = true, activeFloorIndex = 0,
                        chapterTag = "SITE & EXTERIOR SPACING",
                        title = label,
                        roomDims = String.format(Locale.US, "Plot %.0f'×%.0f' (%.0f sq.ft)", plotW, plotL, project.plotAreaSqFt),
                        roomExtra = "${project.facing} Facing • G+${project.floors - 1} • Full 4-Side View"
                    ),
                    stateEnd = CameraState(
                        viewMode = ViewMode3D.RENDERED, dusk = false,
                        yaw = endYaw, pitch = 0.40f, zoom = 0.98f,
                        cutawayFloor = project.floors.toFloat(),
                        targetX = 0f, targetZ = 0f, highlightBlockId = null,
                        showSpacingGuides = true, activeFloorIndex = 0,
                        chapterTag = "SITE & EXTERIOR SPACING",
                        title = label,
                        roomDims = String.format(Locale.US, "Plot %.0f'×%.0f' (%.0f sq.ft)", plotW, plotL, project.plotAreaSqFt),
                        roomExtra = "${project.facing} Facing • G+${project.floors - 1} • Full 4-Side View"
                    )
                )
            )
        }

        // Chapter 2: Warm Dusk LED Lighting Exterior Pass
        stops.add(
            TourStop(
                startT = duskStart, endT = duskEnd, floorIndex = 0, block = null,
                stateStart = CameraState(
                    viewMode = ViewMode3D.RENDERED, dusk = true,
                    yaw = -0.35f, pitch = 0.34f, zoom = 1.02f,
                    cutawayFloor = project.floors.toFloat(),
                    targetX = 0f, targetZ = 0f, highlightBlockId = null,
                    showSpacingGuides = true, activeFloorIndex = 0,
                    chapterTag = "EVENING LIGHTING VIEW",
                    title = "Warm Dusk LED Facade & Elevation",
                    roomDims = "${project.floors} Floors • Illuminated Windows & Chajja LEDs",
                    roomExtra = "Exterior & Balcony Night Ambience"
                ),
                stateEnd = CameraState(
                    viewMode = ViewMode3D.RENDERED, dusk = true,
                    yaw = 1.35f, pitch = 0.48f, zoom = 1.06f,
                    cutawayFloor = project.floors.toFloat(),
                    targetX = 0f, targetZ = 0f, highlightBlockId = null,
                    showSpacingGuides = true, activeFloorIndex = 0,
                    chapterTag = "EVENING LIGHTING VIEW",
                    title = "Warm Dusk LED Facade & Elevation",
                    roomDims = "${project.floors} Floors • Illuminated Windows & Chajja LEDs",
                    roomExtra = "Exterior & Balcony Night Ambience"
                )
            )
        )

        // Chapter 3: Floor-by-Floor Complete Spacing Cutaway Overview
        val activeFloors = (0 until project.floors).toList()
        val ovSeg = (overviewEnd - overviewStart) / activeFloors.size.coerceAtLeast(1)
        activeFloors.forEachIndexed { idx, f ->
            val sT = overviewStart + idx * ovSeg
            val eT = sT + ovSeg
            val floorRooms = project.blocksForFloor(f).filter { it.type != "column" && it.type != "gate" }
            val builtArea = floorRooms.sumOf { it.areaSqFt.toDouble() }.toFloat()
            stops.add(
                TourStop(
                    startT = sT, endT = eT, floorIndex = f, block = null,
                    stateStart = CameraState(
                        viewMode = ViewMode3D.CUTAWAY, dusk = false,
                        yaw = 0.20f, pitch = 0.92f, zoom = 0.98f,
                        cutawayFloor = (f + 1).toFloat(),
                        targetX = 0f, targetZ = 0f, highlightBlockId = null,
                        showSpacingGuides = true, activeFloorIndex = f,
                        chapterTag = "COMPLETE FLOOR SPACING",
                        title = "${floorLabel(f)} — Full Layout Overview",
                        roomDims = String.format(Locale.US, "%d Spaces • %.0f sq.ft Planned Area", floorRooms.size, builtArea),
                        roomExtra = "All rooms, passages, furniture & openings"
                    ),
                    stateEnd = CameraState(
                        viewMode = ViewMode3D.CUTAWAY, dusk = false,
                        yaw = 0.85f, pitch = 0.84f, zoom = 1.05f,
                        cutawayFloor = (f + 1).toFloat(),
                        targetX = 0f, targetZ = 0f, highlightBlockId = null,
                        showSpacingGuides = true, activeFloorIndex = f,
                        chapterTag = "COMPLETE FLOOR SPACING",
                        title = "${floorLabel(f)} — Full Layout Overview",
                        roomDims = String.format(Locale.US, "%d Spaces • %.0f sq.ft Planned Area", floorRooms.size, builtArea),
                        roomExtra = "All rooms, passages, furniture & openings"
                    )
                )
            )
        }

        // Chapter 4: Guided Room-by-Room Interior Walkthrough (EVERY room on EVERY floor!)
        if (tourRooms.isNotEmpty()) {
            val rSeg = (roomsEnd - roomsStart) / tourRooms.size
            var prevX = 0f
            var prevZ = 0f
            var prevYaw = 0.45f
            tourRooms.forEachIndexed { idx, (f, room) ->
                val sT = roomsStart + idx * rSeg
                val eT = sT + rSeg
                val tx = room.x + room.w / 2f - plotW / 2f
                val tz = room.y + room.h / 2f - plotL / 2f
                val span = max(room.w, room.h).coerceAtLeast(5f)
                val targetZoom = (max(plotW, plotL) / (span * 2.15f)).coerceIn(1.18f, 1.95f)
                val startYaw = prevYaw
                val endYaw = prevYaw + 0.55f
                val wallIn = (room.wallThickness * 12f).toInt()
                val dwParts = buildList {
                    if (room.door != BlockSide.NONE) add("Door ${room.doorWidthFt}'")
                    if (room.window != BlockSide.NONE) add("Win ${room.windowWidthFt}'")
                    if (wallIn > 0) add("${wallIn}\" Wall")
                }
                val extra = dwParts.joinToString(" • ").ifBlank { "Open circulation space" }
                val dims = String.format(
                    Locale.US,
                    "%.1f' × %.1f'  •  %.0f sq.ft  (Space %d of %d)",
                    room.w, room.h, room.areaSqFt, idx + 1, totalRooms
                )
                stops.add(
                    TourStop(
                        startT = sT, endT = eT, floorIndex = f, block = room,
                        stateStart = CameraState(
                            viewMode = ViewMode3D.CUTAWAY, dusk = true,
                            yaw = startYaw, pitch = 0.72f, zoom = (targetZoom - 0.12f).coerceAtLeast(1.08f),
                            cutawayFloor = (f + 1).toFloat(),
                            targetX = prevX, targetZ = prevZ, highlightBlockId = room.id,
                            showSpacingGuides = true, activeFloorIndex = f,
                            chapterTag = "${floorLabel(f).uppercase(Locale.US)} • ROOM TOUR",
                            title = room.label,
                            roomDims = dims,
                            roomExtra = extra
                        ),
                        stateEnd = CameraState(
                            viewMode = ViewMode3D.CUTAWAY, dusk = true,
                            yaw = endYaw, pitch = 0.80f, zoom = targetZoom,
                            cutawayFloor = (f + 1).toFloat(),
                            targetX = tx, targetZ = tz, highlightBlockId = room.id,
                            showSpacingGuides = true, activeFloorIndex = f,
                            chapterTag = "${floorLabel(f).uppercase(Locale.US)} • ROOM TOUR",
                            title = room.label,
                            roomDims = dims,
                            roomExtra = extra
                        )
                    )
                )
                prevX = tx
                prevZ = tz
                prevYaw = endYaw
            }
        }

        return TourPlan(duration, stops, tourRooms.size)
    }

    internal fun sampleTimeline(plan: TourPlan, t: Float, floors: Int): CameraState {
        val u = t.coerceIn(0f, 1f)
        val stop = plan.stops.firstOrNull { u >= it.startT && u <= it.endT } ?: plan.stops.lastOrNull()
            ?: return CameraState(
                ViewMode3D.RENDERED, false, 0.5f, 0.45f, 1f, floors.toFloat(),
                0f, 0f, null, true, 0, "OVERVIEW", "Building Exterior", "", ""
            )
        val localRaw = ((u - stop.startT) / (stop.endT - stop.startT).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
        // Smoothstep easing for glide-in / steady inspection feel
        val s = if (stop.block != null) {
            // Arrive in first 35% of room dwell, then slowly orbit over the room for remaining 65%
            val arrive = (localRaw / 0.35f).coerceIn(0f, 1f)
            arrive * arrive * (3f - 2f * arrive)
        } else {
            localRaw
        }
        val a = stop.stateStart
        val b = stop.stateEnd
        return a.copy(
            yaw = a.yaw + (b.yaw - a.yaw) * localRaw,
            pitch = a.pitch + (b.pitch - a.pitch) * s,
            zoom = a.zoom + (b.zoom - a.zoom) * s,
            targetX = a.targetX + (b.targetX - a.targetX) * s,
            targetZ = a.targetZ + (b.targetZ - a.targetZ) * s
        )
    }

    suspend fun exportToUri(
        context: Context,
        outputUri: Uri,
        project: HouseProject,
        logo: Bitmap?,
        duration: WalkthroughDuration = WalkthroughDuration.MIN_2,
        onProgress: (Float, String) -> Unit
    ): Result<String> = withContext(Dispatchers.Default) {
        val tempFile = File(context.cacheDir, "aura_walkthrough_${duration.seconds}s_${System.currentTimeMillis()}.mp4")
        val plan = buildTourTimeline(project, duration)
        val fps = duration.fps
        val totalFrames = duration.seconds * fps
        val introFrames = (min(6, max(3, (duration.seconds * 0.055f).toInt()))) * fps
        val outroFrames = (min(6, max(3, (duration.seconds * 0.055f).toInt()))) * fps
        val bodyFrames = (totalFrames - introFrames - outroFrames).coerceAtLeast(fps * 10)

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: Surface? = null
        var muxerStarted = false

        try {
            val format = MediaFormat.createVideoFormat(MIME_TYPE, VIDEO_WIDTH, VIDEO_HEIGHT).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
            }

            encoder = MediaCodec.createEncoderByType(MIME_TYPE).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = createInputSurface()
                start()
            }

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var lastPtsUs = -1L

            fun drainEncoder(endOfStream: Boolean) {
                val enc = encoder ?: return
                val mux = muxer ?: return
                if (endOfStream) enc.signalEndOfInputStream()
                var retries = 0
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            retries++
                            if (retries > 160) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = mux.addTrack(enc.outputFormat)
                                mux.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = enc.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                    bufferInfo.size = 0
                                }
                                if (bufferInfo.size > 0 && muxerStarted) {
                                    if (bufferInfo.presentationTimeUs <= lastPtsUs) {
                                        bufferInfo.presentationTimeUs = lastPtsUs + (1_000_000L / fps)
                                    }
                                    lastPtsUs = bufferInfo.presentationTimeUs
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    mux.writeSampleData(trackIndex, outBuf, bufferInfo)
                                }
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val surface = inputSurface ?: error("Could not create video encoder surface")
            for (frameIdx in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val elapsedSec = frameIdx / fps
                val statusLabel: String

                val canvas = surface.lockCanvas(null)
                try {
                    statusLabel = drawVideoFrame(
                        canvas = canvas,
                        project = project,
                        plan = plan,
                        logo = logo,
                        frameIdx = frameIdx,
                        introFrames = introFrames,
                        bodyFrames = bodyFrames,
                        totalFrames = totalFrames,
                        fps = fps
                    )
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)
                if (frameIdx % 3 == 0 || frameIdx == totalFrames - 1) {
                    val timeTxt = "${formatClock(elapsedSec)} / ${formatClock(duration.seconds)}"
                    onProgress((frameIdx + 1).toFloat() / totalFrames, "$timeTxt • $statusLabel")
                }
            }

            drainEncoder(endOfStream = true)

            if (muxerStarted) muxer.stop()
            muxer.release(); muxer = null
            encoder.stop(); encoder.release(); encoder = null
            inputSurface?.release(); inputSurface = null

            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(outputUri)?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Unable to open output stream for MP4")
            }

            val sizeMb = tempFile.length() / (1024f * 1024f)
            Result.success(
                String.format(
                    Locale.US,
                    "Saved %s full spacing walkthrough MP4 (%.1f MB, %d rooms)",
                    duration.label, sizeMb, plan.totalTourableRooms
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { inputSurface?.release() }
            runCatching { tempFile.delete() }
        }
    }

    private fun drawVideoFrame(
        canvas: Canvas,
        project: HouseProject,
        plan: TourPlan,
        logo: Bitmap?,
        frameIdx: Int,
        introFrames: Int,
        bodyFrames: Int,
        totalFrames: Int,
        fps: Int
    ): String {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        return when {
            frameIdx < introFrames -> {
                val fade = (frameIdx.toFloat() / (fps * 0.8f)).coerceIn(0f, 1f)
                drawTitleCard(canvas, w, h, project, logo, plan.totalTourableRooms, isOutro = false, fadeAlpha = fade)
                "Intro Card"
            }
            frameIdx >= introFrames + bodyFrames -> {
                val outIdx = frameIdx - (introFrames + bodyFrames)
                val fade = (outIdx.toFloat() / (fps * 0.6f)).coerceIn(0f, 1f)
                drawTitleCard(canvas, w, h, project, logo, plan.totalTourableRooms, isOutro = true, fadeAlpha = fade)
                "Closing Summary"
            }
            else -> {
                val bodyT = ((frameIdx - introFrames).toFloat() / (bodyFrames - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
                val cam = sampleTimeline(plan, bodyT, project.floors)
                val fanAngle = ((frameIdx * 0.45f) % (2f * PI.toFloat()))
                render3DScene(
                    canvas = canvas,
                    width = w,
                    height = h,
                    project = project,
                    viewMode = cam.viewMode,
                    dusk = cam.dusk,
                    yaw = cam.yaw,
                    pitch = cam.pitch,
                    zoom = cam.zoom,
                    buildScaleY = 1f,
                    cutawayFloor = cam.cutawayFloor,
                    fanAngleRad = fanAngle,
                    includeFooter = true,
                    logo = logo,
                    targetX = cam.targetX,
                    targetZ = cam.targetZ,
                    highlightBlockId = cam.highlightBlockId,
                    showSpacingGuides = cam.showSpacingGuides
                )
                drawRoomHudCard(canvas, cam)
                drawMiniKeyPlan(canvas, w, project, cam.activeFloorIndex, cam.highlightBlockId)
                drawProgressBarStrip(canvas, w, h - max(52f, h * 0.072f), bodyT)
                cam.title
            }
        }
    }

    private fun drawRoomHudCard(canvas: Canvas, cam: CameraState) {
        val padX = 20f
        val padY = 18f
        val tagP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dimP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val extraP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 12.5f
        }

        val maxW = maxOf(
            tagP.measureText(cam.chapterTag),
            titleP.measureText(cam.title),
            dimP.measureText(cam.roomDims),
            extraP.measureText(cam.roomExtra)
        )
        val rect = RectF(padX, padY, min(650f, padX + maxW + 36f), padY + 90f)
        canvas.drawRoundRect(
            rect, 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 11, 17, 32) }
        )
        canvas.drawRoundRect(
            rect, 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                color = Color.argb(190, 245, 158, 11)
            }
        )
        canvas.drawText(cam.chapterTag, rect.left + 16f, rect.top + 19f, tagP)
        canvas.drawText(cam.title, rect.left + 16f, rect.top + 43f, titleP)
        canvas.drawText(cam.roomDims, rect.left + 16f, rect.top + 63f, dimP)
        canvas.drawText(cam.roomExtra, rect.left + 16f, rect.top + 80f, extraP)
    }

    /**
     * Top-right 2D mini key-plan map showing complete floor spacing and highlighting the active room.
     */
    private fun drawMiniKeyPlan(
        canvas: Canvas,
        width: Float,
        project: HouseProject,
        floorIndex: Int,
        highlightBlockId: String?
    ) {
        val boxW = 148f
        val boxH = 152f
        val left = width - boxW - 20f
        val top = 18f
        val card = RectF(left, top, left + boxW, top + boxH)

        canvas.drawRoundRect(
            card, 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(218, 11, 17, 32) }
        )
        canvas.drawRoundRect(
            card, 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = Color.argb(180, 56, 189, 248)
            }
        )

        val headP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 10.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("KEY PLAN • ${floorLabel(floorIndex).uppercase(Locale.US)}", card.centerX(), top + 16f, headP)

        val pad = 12f
        val availW = boxW - pad * 2f
        val availH = boxH - 36f
        val scale = min(availW / project.plotW.coerceAtLeast(1f), availH / project.plotL.coerceAtLeast(1f))
        val drawW = project.plotW * scale
        val drawH = project.plotL * scale
        val ox = left + (boxW - drawW) / 2f
        val oy = top + 24f + (availH - drawH) / 2f

        val plotRect = RectF(ox, oy, ox + drawW, oy + drawH)
        canvas.drawRect(plotRect, Paint().apply { color = Color.argb(255, 30, 41, 59) })

        val rFill = Paint(Paint.ANTI_ALIAS_FLAG)
        val rStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (b in project.blocksForFloor(floorIndex)) {
            if (b.type == "column" || b.type == "gate") continue
            val r = RectF(ox + b.x * scale, oy + b.y * scale, ox + (b.x + b.w) * scale, oy + (b.y + b.h) * scale)
            val active = highlightBlockId != null && b.id == highlightBlockId
            val baseCol = b.colorHex.toInt()
            rFill.color = if (active) Color.parseColor("#F59E0B")
            else Color.argb(120, Color.red(baseCol), Color.green(baseCol), Color.blue(baseCol))
            rStroke.color = if (active) Color.parseColor("#FEF08A") else Color.argb(165, 226, 232, 240)
            rStroke.strokeWidth = if (active) 2.2f else 0.9f
            canvas.drawRect(r, rFill)
            canvas.drawRect(r, rStroke)
        }
        canvas.drawRect(
            plotRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
                color = Color.parseColor("#94A3B8")
            }
        )
    }

    private fun drawProgressBarStrip(canvas: Canvas, width: Float, bottomY: Float, t: Float) {
        val track = RectF(0f, bottomY - 4f, width, bottomY)
        canvas.drawRect(track, Paint().apply { color = Color.argb(140, 15, 23, 42) })
        val fill = RectF(0f, bottomY - 4f, width * t.coerceIn(0f, 1f), bottomY)
        canvas.drawRect(fill, Paint().apply { color = Color.parseColor("#F59E0B") })
    }

    private fun drawTitleCard(
        canvas: Canvas,
        width: Float,
        height: Float,
        project: HouseProject,
        logo: Bitmap?,
        totalRooms: Int,
        isOutro: Boolean,
        fadeAlpha: Float
    ) {
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width, height,
                intArrayOf(
                    Color.parseColor("#0B1120"),
                    Color.parseColor("#172554"),
                    Color.parseColor("#0F172A")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb((210 * fadeAlpha).toInt().coerceIn(0, 255), 245, 158, 11)
        }
        canvas.drawRoundRect(RectF(26f, 26f, width - 26f, height - 26f), 20f, 20f, framePaint)

        val cx = width / 2f
        val logoSize = 122f
        val logoTop = height * 0.12f
        val badgeRect = RectF(cx - logoSize / 2f, logoTop, cx + logoSize / 2f, logoTop + logoSize)
        canvas.drawRoundRect(
            badgeRect, 20f, 20f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F6F5F1") }
        )
        if (logo != null) {
            val dest = RectF(badgeRect.left + 8f, badgeRect.top + 8f, badgeRect.right - 8f, badgeRect.bottom - 8f)
            canvas.drawBitmap(logo, null, dest, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 42f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            textSize = 17f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 19f
            textAlign = Paint.Align.CENTER
        }
        val statPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            textSize = 16.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val addrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 16.5f
            textAlign = Paint.Align.CENTER
        }
        val mobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 22f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText(StudioOfficeInfo.NAME, cx, logoTop + logoSize + 48f, titlePaint)
        canvas.drawText(StudioOfficeInfo.TAGLINE, cx, logoTop + logoSize + 76f, tagPaint)

        val subtitle = if (isOutro) {
            "Complete Building Spacing Walkthrough • 2D • 3D • Structural • CAD"
        } else {
            "Complete Building Spacing & Room-by-Room 3D Walkthrough"
        }
        canvas.drawText(subtitle, cx, logoTop + logoSize + 120f, bodyPaint)

        val stats = String.format(
            Locale.US,
            "Plot: %.0f'×%.0f' (%.0f sq.ft / %.1f Gaj)  •  %s Facing  •  G+%d  •  %d Spaces",
            project.plotW, project.plotL, project.plotAreaSqFt, project.plotAreaGaj,
            project.facing, project.floors - 1, totalRooms
        )
        canvas.drawText(stats, cx, logoTop + logoSize + 154f, statPaint)
        canvas.drawText(project.officeAddress, cx, height - 88f, addrPaint)
        canvas.drawText("Mob: ${project.officeMobile}", cx, height - 54f, mobPaint)
    }

    private fun formatClock(totalSeconds: Int): String {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }
}
