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
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.StudioOfficeInfo
import com.example.ui.screens.ViewMode3D
import com.example.ui.screens.render3DScene
import com.example.util.FirstPersonWalkthroughRenderer.EyePose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Generates multi-minute downloadable H.264 MP4 **First-Person Eye-Level (~5.4 ft)**
 * architectural walkthrough videos directly on-device using universal **ByteBuffer YUV420**
 * MediaCodec + MediaMuxer encoding (zero external dependencies, compatible across Android encoders).
 *
 * Experience:
 *  - Clean Aura design logo intro card
 *  - Smooth human eye-level camera walking from outside the Gate -> Porch/Parking ->
 *    Living -> Dining -> Kitchen -> Passage -> every Bedroom -> Bath -> up the Staircase
 *    step-by-step -> every Upper Floor room -> Balcony
 *  - NO dimensions, NO plot bars, NO floating HUD text pills, NO mini key-plan map
 *  - Clean Aura design logo outro card
 */
object WalkthroughVideoExporter {

    private const val MIME_TYPE = "video/avc"
    private const val VIDEO_WIDTH = 800 // Divisible by 16
    private const val VIDEO_HEIGHT = 448 // Divisible by 16
    private const val BIT_RATE = 1_800_000
    private const val I_FRAME_INTERVAL = 2
    private const val PLINTH_Y = 2.5f
    private const val FLOOR_H = 10.0f
    private const val SLAB_T = 0.5f
    private const val EYE_HEIGHT = 5.4f
    private const val EXPECTED_YUV_SIZE = VIDEO_WIDTH * VIDEO_HEIGHT * 3 / 2
    private const val MIN_VALID_MP4_BYTES = 2_048L

    enum class WalkthroughDuration(val seconds: Int, val label: String, val fps: Int) {
        SEC_30(30, "30 sec", 15),
        MIN_1(60, "1 min", 15),
        MIN_2(120, "2 min", 15),
        MIN_3(180, "3 min", 15)
    }

    internal data class PathWaypoint(
        val x: Float,
        val y: Float,
        val z: Float,
        val yaw: Float,
        val pitch: Float,
        val floorIndex: Int,
        val label: String,
        val weight: Float = 1f,
        val panSweep: Float = 0f
    )

    internal data class EyeLevelPath(
        val waypoints: List<PathWaypoint>,
        val totalWeight: Float,
        val roomCount: Int
    )

    private fun roomOrderRank(b: RoomBlock): Int = when (b.type) {
        "gate" -> 0
        "parking" -> 1
        "living" -> 2
        "dining" -> 3
        "kitchen" -> 4
        "passage" -> 5
        "puja" -> 6
        "office" -> 7
        "bedroom" -> 8
        "master" -> 9
        "bath" -> 10
        "balcony" -> 11
        "stair" -> 12
        else -> 13
    }

    private fun floorName(f: Int): String = when (f) {
        0 -> "Ground Floor"
        1 -> "First Floor"
        2 -> "Second Floor"
        else -> "Floor $f"
    }

    private fun yawToward(fx: Float, fz: Float, tx: Float, tz: Float): Float {
        // In FirstPersonWalkthroughRenderer, yaw=0 looks along -Z, yaw=+PI/2 looks along +X.
        return atan2(tx - fx, fz - tz)
    }

    private fun shortestAngleDiff(from: Float, to: Float): Float {
        var diff = (to - from) % (2f * PI.toFloat())
        if (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
        if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return diff
    }

    /**
     * Builds a smooth human eye-level (~5.4 ft) walking route visiting every floor & room.
     */
    internal fun buildEyeLevelPath(project: HouseProject): EyeLevelPath {
        val pts = mutableListOf<PathWaypoint>()
        val plotW = project.plotW.coerceAtLeast(8f)
        val plotL = project.plotL.coerceAtLeast(8f)
        var visitedRooms = 0

        // Start outside front gate looking toward the house entrance
        val gate = project.blocksForFloor(0).firstOrNull { it.type == "gate" }
        val entryX = if (gate != null) gate.x + gate.w * 0.5f else plotW * 0.5f
        val startY = PLINTH_Y + EYE_HEIGHT
        pts.add(
            PathWaypoint(
                x = entryX,
                y = startY + 0.4f,
                z = plotL + 11.5f,
                yaw = 0f,
                pitch = 0.04f,
                floorIndex = 0,
                label = "Front Approach",
                weight = 1.4f,
                panSweep = 0.16f
            )
        )
        pts.add(
            PathWaypoint(
                x = entryX,
                y = startY,
                z = plotL + 1.8f,
                yaw = 0f,
                pitch = 0.02f,
                floorIndex = 0,
                label = "Main Entrance",
                weight = 1.0f
            )
        )

        for (f in 0 until project.floors) {
            val baseFloorY = PLINTH_Y + f * FLOOR_H + SLAB_T
            val eyeY = baseFloorY + EYE_HEIGHT
            val rooms = project.blocksForFloor(f)
                .filter { it.type != "column" && it.type != "gate" && it.type != "ots" && it.w >= 2f && it.h >= 2f }
                .sortedWith(compareBy<RoomBlock> { if (it.type == "stair") 99 else roomOrderRank(it) }.thenByDescending { it.y }.thenBy { it.x })

            val walkRooms = rooms.filter { it.type != "stair" }
            val stair = rooms.firstOrNull { it.type == "stair" }

            walkRooms.forEach { b ->
                visitedRooms++
                val cx = b.x + b.w * 0.5f
                val cz = b.y + b.h * 0.5f
                val prev = pts.last()
                val approachYaw = yawToward(prev.x, prev.z, cx, cz)
                val targetPitch = if (b.type == "bath" || b.type == "kitchen") -0.05f else 0.0f

                // Move smoothly to doorway / center of room
                pts.add(
                    PathWaypoint(
                        x = cx,
                        y = eyeY,
                        z = cz,
                        yaw = approachYaw,
                        pitch = targetPitch,
                        floorIndex = f,
                        label = "${floorName(f)} • ${b.label}",
                        weight = 1.25f,
                        panSweep = 0f
                    )
                )
                // Gentle human look-around inside the room so viewer sees bed, almira, table, spinning fan & LED lighting
                val dwellYaw = if (b.type == "balcony") PI.toFloat() else approachYaw + 0.65f
                pts.add(
                    PathWaypoint(
                        x = cx,
                        y = eyeY,
                        z = cz,
                        yaw = dwellYaw,
                        pitch = if (b.type == "living" || b.type == "master" || b.type == "bedroom" || b.type == "dining") 0.11f else 0.02f,
                        floorIndex = f,
                        label = "${floorName(f)} • ${b.label}",
                        weight = 1.65f,
                        panSweep = 0.85f
                    )
                )
            }

            // Climb staircase step-by-step if there is another floor above
            if (f < project.floors - 1) {
                val st = stair ?: project.blocksForFloor(0).firstOrNull { it.type == "stair" }
                val sx = if (st != null) st.x + st.w * 0.5f else plotW * 0.8f
                val szBot = if (st != null) st.y + st.h - 1.2f else plotL * 0.7f
                val szTop = if (st != null) st.y + 1.2f else plotL * 0.25f
                val nextFloorEyeY = PLINTH_Y + (f + 1) * FLOOR_H + SLAB_T + EYE_HEIGHT
                val climbYaw = yawToward(sx, szBot, sx, szTop)

                pts.add(
                    PathWaypoint(
                        x = sx, y = eyeY, z = szBot, yaw = climbYaw, pitch = 0.14f,
                        floorIndex = f, label = "Staircase to ${floorName(f + 1)}", weight = 0.9f
                    )
                )
                // Mid-flight stair step
                pts.add(
                    PathWaypoint(
                        x = sx, y = (eyeY + nextFloorEyeY) * 0.5f, z = (szBot + szTop) * 0.5f, yaw = climbYaw, pitch = 0.12f,
                        floorIndex = f + 1, label = "Climbing Stairs", weight = 0.9f
                    )
                )
                pts.add(
                    PathWaypoint(
                        x = sx, y = nextFloorEyeY, z = szTop, yaw = climbYaw, pitch = 0.0f,
                        floorIndex = f + 1, label = "${floorName(f + 1)} Landing", weight = 0.8f
                    )
                )
            }
        }

        // End on a clean exterior pull-back glance if only one waypoint exists
        if (pts.size < 2) {
            pts.add(
                PathWaypoint(
                    x = plotW * 0.5f, y = startY, z = plotL * 0.5f, yaw = 0f, pitch = 0f,
                    floorIndex = 0, label = "Interior View", weight = 1f
                )
            )
        }

        val totalW = pts.drop(1).sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
        return EyeLevelPath(pts, totalW, visitedRooms.coerceAtLeast(1))
    }

    /**
     * Samples a smooth, continuous human eye-level camera pose along the route for `t in 0..1`.
     */
    internal fun sampleEyeLevelPose(path: EyeLevelPath, t: Float): EyePose {
        val pts = path.waypoints
        if (pts.size < 2) {
            val p = pts.first()
            return EyePose(p.x, p.y, p.z, p.yaw, p.pitch, p.floorIndex, p.label)
        }
        val targetW = t.coerceIn(0f, 1f) * path.totalWeight
        var acc = 0f
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val segW = b.weight.coerceAtLeast(0.01f)
            if (targetW <= acc + segW || i == pts.size - 2) {
                val u = ((targetW - acc) / segW).coerceIn(0f, 1f)
                // Smoothstep easing for natural walking acceleration/deceleration
                val s = u * u * (3f - 2f * u)
                val distSq = (b.x - a.x) * (b.x - a.x) + (b.z - a.z) * (b.z - a.z)
                // Gentle walking head-bob only when actually moving across a floor
                val bob = if (distSq > 1.5f) sin(u * PI.toFloat() * 4f) * 0.08f else 0f
                val dYaw = shortestAngleDiff(a.yaw, b.yaw)
                val sweep = if (b.panSweep > 0f) sin(u * PI.toFloat()) * b.panSweep * 0.35f else 0f
                return EyePose(
                    x = a.x + (b.x - a.x) * s,
                    y = a.y + (b.y - a.y) * s + bob,
                    z = a.z + (b.z - a.z) * s,
                    yaw = a.yaw + dYaw * s + sweep,
                    pitch = a.pitch + (b.pitch - a.pitch) * s,
                    floorIndex = if (u < 0.5f) a.floorIndex else b.floorIndex,
                    roomLabel = if (u < 0.35f) a.label else b.label
                )
            }
            acc += segW
        }
        val last = pts.last()
        return EyePose(last.x, last.y, last.z, last.yaw, last.pitch, last.floorIndex, last.label)
    }

    private enum class FeedMode {
        BYTE_BUFFER_SEMI_PLANAR,
        BYTE_BUFFER_PLANAR,
        IMAGE_FLEXIBLE
    }

    private data class EncoderSelection(
        val codecName: String?,
        val colorFormat: Int,
        val feedMode: FeedMode
    )

    private fun selectAvcEncoderCandidates(): List<EncoderSelection> {
        val software = mutableListOf<EncoderSelection>()
        val hardware = mutableListOf<EncoderSelection>()
        val formatOrder = listOf(
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar to FeedMode.BYTE_BUFFER_SEMI_PLANAR,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar to FeedMode.BYTE_BUFFER_PLANAR,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible to FeedMode.IMAGE_FLEXIBLE
        )

        fun addForCodec(name: String, supportedFormats: IntArray, target: MutableList<EncoderSelection>) {
            for ((fmt, mode) in formatOrder) {
                if (supportedFormats.contains(fmt)) {
                    target += EncoderSelection(name, fmt, mode)
                }
            }
        }

        runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                if (info.supportedTypes.none { it.equals(MIME_TYPE, ignoreCase = true) }) continue
                val caps = runCatching { info.getCapabilitiesForType(MIME_TYPE) }.getOrNull() ?: continue
                val lower = info.name.lowercase(Locale.US)
                if (lower.startsWith("c2.android.") || lower.startsWith("omx.google.")) {
                    addForCodec(info.name, caps.colorFormats, software)
                } else {
                    addForCodec(info.name, caps.colorFormats, hardware)
                }
            }
        }

        val out = (software + hardware).toMutableList()
        if (out.isEmpty()) {
            out += EncoderSelection(null, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar, FeedMode.BYTE_BUFFER_SEMI_PLANAR)
            out += EncoderSelection(null, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar, FeedMode.BYTE_BUFFER_PLANAR)
            out += EncoderSelection(null, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible, FeedMode.IMAGE_FLEXIBLE)
        }
        return out.distinct()
    }

    /**
     * Fills an encoder input [Image] directly honoring each plane's exact `rowStride` and `pixelStride`
     * (works across NV12, NV21, I420, and padded COLOR_FormatYUV420Flexible buffers).
     * Never call `encoder.getInputBuffer(inIdx)` after acquiring this `Image`.
     */
    private fun fillYuvImageFromArgb(image: Image, argb: IntArray, width: Int, height: Int): Boolean {
        if (image.planes.size < 3) return false
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        if (yBuf.capacity() <= 0 || uBuf.capacity() <= 0 || vBuf.capacity() <= 0) return false

        yBuf.clear()
        uBuf.clear()
        vBuf.clear()

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        for (y in 0 until height) {
            val srcRow = y * width
            val yRowOffset = y * yRowStride
            val uvRow = y shr 1
            val uRowOffset = uvRow * uRowStride
            val vRowOffset = uvRow * vRowStride
            for (x in 0 until width) {
                val c = argb[srcRow + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val yy = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                val yIdx = yRowOffset + x * yPixelStride
                if (yIdx < yBuf.capacity()) yBuf.put(yIdx, yy.toByte())

                if ((y and 1) == 0 && (x and 1) == 0) {
                    val uvCol = x shr 1
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val uIdx = uRowOffset + uvCol * uPixelStride
                    val vIdx = vRowOffset + uvCol * vPixelStride
                    if (uIdx < uBuf.capacity()) uBuf.put(uIdx, u.toByte())
                    if (vIdx < vBuf.capacity()) vBuf.put(vIdx, v.toByte())
                }
            }
        }
        return true
    }

    /**
     * ByteBuffer YUV420 packer (NV12 / I420) honoring encoder `stride` and `sliceHeight`
     * with a reusable scratch array to avoid per-frame GC allocations.
     */
    private fun encodeArgbToYuv420(
        argb: IntArray,
        dst: ByteBuffer,
        width: Int,
        height: Int,
        stride: Int,
        sliceHeight: Int,
        semiPlanar: Boolean,
        scratch: ByteArray
    ): Int {
        dst.clear()
        val required = stride * sliceHeight * 3 / 2
        val buf = if (scratch.size >= max(dst.capacity(), required)) scratch else ByteArray(max(dst.capacity(), required))
        val ySize = stride * sliceHeight
        val chromaRowStride = if (semiPlanar) stride else stride / 2
        val uOffset = ySize
        val vOffset = if (semiPlanar) ySize + 1 else ySize + (stride / 2) * (sliceHeight / 2)

        for (y in 0 until height) {
            val srcRow = y * width
            val yRow = y * stride
            val uvRow = (y shr 1) * chromaRowStride
            for (x in 0 until width) {
                val c = argb[srcRow + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val yy = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                val yPos = yRow + x
                if (yPos < buf.size) buf[yPos] = yy.toByte()

                if ((y and 1) == 0 && (x and 1) == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    if (semiPlanar) {
                        val idx = uvRow + x
                        if (uOffset + idx < buf.size) buf[uOffset + idx] = u.toByte()
                        if (vOffset + idx < buf.size) buf[vOffset + idx] = v.toByte()
                    } else {
                        val idx = uvRow + (x shr 1)
                        if (uOffset + idx < buf.size) buf[uOffset + idx] = u.toByte()
                        if (vOffset + idx < buf.size) buf[vOffset + idx] = v.toByte()
                    }
                }
            }
        }
        val bytesToPut = min(dst.capacity(), min(required, buf.size))
        dst.put(buf, 0, bytesToPut)
        dst.flip()
        return bytesToPut
    }

    private fun feedFrameToEncoder(
        encoder: MediaCodec,
        inIdx: Int,
        feedMode: FeedMode,
        argbPixels: IntArray,
        stride: Int,
        sliceHeight: Int,
        ptsUs: Long,
        yuvScratch: ByteArray
    ): Boolean {
        return when (feedMode) {
            FeedMode.IMAGE_FLEXIBLE -> {
                val inputImage = runCatching { encoder.getInputImage(inIdx) }.getOrNull()
                if (inputImage != null) {
                    val filled = fillYuvImageFromArgb(inputImage, argbPixels, VIDEO_WIDTH, VIDEO_HEIGHT)
                    if (!filled) {
                        encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, 0)
                        return false
                    }
                    // Queue exact YUV420 frame size without calling getInputBuffer after getInputImage
                    encoder.queueInputBuffer(inIdx, 0, EXPECTED_YUV_SIZE, ptsUs, 0)
                    true
                } else {
                    val inBuf = runCatching { encoder.getInputBuffer(inIdx) }.getOrNull() ?: return false
                    val written = encodeArgbToYuv420(
                        argbPixels, inBuf, VIDEO_WIDTH, VIDEO_HEIGHT, stride, sliceHeight, semiPlanar = true, scratch = yuvScratch
                    )
                    encoder.queueInputBuffer(inIdx, 0, written, ptsUs, 0)
                    true
                }
            }
            FeedMode.BYTE_BUFFER_SEMI_PLANAR, FeedMode.BYTE_BUFFER_PLANAR -> {
                val inBuf = runCatching { encoder.getInputBuffer(inIdx) }.getOrNull() ?: return false
                val written = encodeArgbToYuv420(
                    argbPixels,
                    inBuf,
                    VIDEO_WIDTH,
                    VIDEO_HEIGHT,
                    stride,
                    sliceHeight,
                    semiPlanar = feedMode == FeedMode.BYTE_BUFFER_SEMI_PLANAR,
                    scratch = yuvScratch
                )
                encoder.queueInputBuffer(inIdx, 0, written, ptsUs, 0)
                true
            }
        }
    }

    private fun createConfiguredEncoder(selection: EncoderSelection, fps: Int): Triple<MediaCodec, Int, Int> {
        val format = MediaFormat.createVideoFormat(MIME_TYPE, VIDEO_WIDTH, VIDEO_HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, selection.colorFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
        }
        val encoder = if (selection.codecName != null) {
            MediaCodec.createByCodecName(selection.codecName)
        } else {
            MediaCodec.createEncoderByType(MIME_TYPE)
        }
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
        val inFmt = runCatching { encoder.inputFormat }.getOrNull()
        val stride = inFmt?.takeIf { it.containsKey(MediaFormat.KEY_STRIDE) }
            ?.getInteger(MediaFormat.KEY_STRIDE)?.coerceAtLeast(VIDEO_WIDTH) ?: VIDEO_WIDTH
        val sliceHeight = inFmt?.takeIf { it.containsKey(MediaFormat.KEY_SLICE_HEIGHT) }
            ?.getInteger(MediaFormat.KEY_SLICE_HEIGHT)?.coerceAtLeast(VIDEO_HEIGHT) ?: VIDEO_HEIGHT
        return Triple(encoder, stride, sliceHeight)
    }

    private fun isValidMp4File(file: File, minBytes: Long): Boolean {
        if (!file.exists() || file.length() < minBytes) return false
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            extractor.trackCount >= 1
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Runs a fast 6-frame dry-run test for [selection] before rendering the full walkthrough,
     * eliminating post-100% encoder failures and progress restarts from 0%.
     */
    private fun probeEncoderCandidate(
        cacheDir: File,
        selection: EncoderSelection,
        fps: Int,
        argbProbe: IntArray,
        yuvScratch: ByteArray
    ): Pair<EncoderSelection, Throwable?> {
        val probeFile = File(cacheDir, "aura_probe_${System.nanoTime()}.mp4")
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var writtenSamples = 0
        try {
            val (enc, stride, sliceHeight) = createConfiguredEncoder(selection, fps)
            encoder = enc
            muxer = MediaMuxer(probeFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var lastPtsUs = -1L
            var sawEos = false

            fun drain(waitForEos: Boolean) {
                val mx = muxer ?: return
                var idle = 0
                while (!sawEos) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, if (waitForEos) 15_000L else 4_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!waitForEos) break
                            if (++idle > 120) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = mx.addTrack(enc.outputFormat)
                                mx.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            idle = 0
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
                                    mx.writeSampleData(trackIndex, outBuf, bufferInfo)
                                    writtenSamples++
                                }
                            }
                            val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            enc.releaseOutputBuffer(outIdx, false)
                            if (isEos) sawEos = true
                        }
                    }
                }
            }

            val probeFrames = 6
            for (i in 0 until probeFrames) {
                val ptsUs = i.toLong() * 1_000_000L / fps
                var queued = false
                var tries = 0
                while (!queued && tries < 60) {
                    val inIdx = enc.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        queued = feedFrameToEncoder(enc, inIdx, selection.feedMode, argbProbe, stride, sliceHeight, ptsUs, yuvScratch)
                        if (!queued) error("Probe failed to feed input frame.")
                    } else {
                        drain(waitForEos = false)
                        tries++
                    }
                }
                if (!queued) error("Probe timed out waiting for input buffer.")
                drain(waitForEos = false)
            }

            var eosSent = false
            var eosTries = 0
            while (!eosSent && eosTries < 60) {
                val inIdx = enc.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    enc.queueInputBuffer(inIdx, 0, 0, probeFrames.toLong() * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    eosSent = true
                } else {
                    drain(waitForEos = false)
                    eosTries++
                }
            }
            drain(waitForEos = true)
            if (!muxerStarted || writtenSamples < 1) {
                error("Encoder produced no output samples.")
            }
            muxer.stop()
            muxer.release(); muxer = null; muxerStarted = false
            enc.stop(); enc.release(); encoder = null

            if (!isValidMp4File(probeFile, 512L)) {
                error("Probe MP4 was unreadable or empty (${probeFile.length()} bytes).")
            }
            return selection to null
        } catch (e: Exception) {
            return selection to e
        } finally {
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { probeFile.delete() }
        }
    }

    suspend fun exportToUri(
        context: Context,
        outputUri: Uri,
        project: HouseProject,
        logo: Bitmap?,
        duration: WalkthroughDuration = WalkthroughDuration.MIN_2,
        onProgress: (Float, String) -> Unit
    ): Result<String> = withContext(Dispatchers.Default) {
        val tempFile = File(context.cacheDir, "aura_eye_walkthrough_${duration.seconds}s_${System.currentTimeMillis()}.mp4")
        val path = buildEyeLevelPath(project)
        val fps = duration.fps
        val totalFrames = duration.seconds * fps
        val introFrames = min(5, max(2, (duration.seconds * 0.05f).toInt())) * fps
        val outroFrames = min(5, max(2, (duration.seconds * 0.05f).toInt())) * fps
        val bodyFrames = (totalFrames - introFrames - outroFrames).coerceAtLeast(fps * 8)

        val frameBitmap = Bitmap.createBitmap(VIDEO_WIDTH, VIDEO_HEIGHT, Bitmap.Config.ARGB_8888)
        val frameCanvas = Canvas(frameBitmap)
        val argbPixels = IntArray(VIDEO_WIDTH * VIDEO_HEIGHT)
        val yuvScratch = ByteArray(EXPECTED_YUV_SIZE * 2)

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            withContext(Dispatchers.Main.immediate) {
                onProgress(0.01f, "Checking video encoder...")
            }

            // Fill a single probe frame with a clean slate color gradient
            argbPixels.fill(Color.rgb(24, 38, 68))
            val candidates = selectAvcEncoderCandidates()
            var selected: EncoderSelection? = null
            var lastProbeErr: Throwable? = null
            for (candidate in candidates) {
                coroutineContext.ensureActive()
                val (tested, err) = probeEncoderCandidate(context.cacheDir, candidate, fps, argbPixels, yuvScratch)
                if (err == null) {
                    selected = tested
                    break
                } else {
                    lastProbeErr = err
                }
            }
            val working = selected
                ?: return@withContext Result.failure(
                    lastProbeErr ?: IllegalStateException("No working H.264 encoder available on this device.")
                )

            // Single guaranteed encoding pass — never resets back to 0% after rendering starts
            val (enc, stride, sliceHeight) = createConfiguredEncoder(working, fps)
            encoder = enc
            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var lastPtsUs = -1L
            var writtenSamples = 0
            var sawOutputEos = false

            fun drainOutput(waitForEos: Boolean) {
                val mx = muxer ?: return
                var idleRetries = 0
                while (!sawOutputEos) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, if (waitForEos) 15_000L else 4_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!waitForEos) break
                            idleRetries++
                            if (idleRetries > 250) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = mx.addTrack(enc.outputFormat)
                                mx.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            idleRetries = 0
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
                                    mx.writeSampleData(trackIndex, outBuf, bufferInfo)
                                    writtenSamples++
                                }
                            }
                            val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            enc.releaseOutputBuffer(outIdx, false)
                            if (isEos) {
                                sawOutputEos = true
                                break
                            }
                        }
                    }
                }
            }

            for (frameIdx in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val ptsUs = frameIdx.toLong() * 1_000_000L / fps
                val statusLabel: String = when {
                    frameIdx < introFrames -> {
                        val fade = (frameIdx.toFloat() / (fps * 0.7f)).coerceIn(0f, 1f)
                        drawCleanTitleCard(frameCanvas, VIDEO_WIDTH.toFloat(), VIDEO_HEIGHT.toFloat(), project, logo, isOutro = false, fadeAlpha = fade)
                        "Intro"
                    }
                    frameIdx >= introFrames + bodyFrames -> {
                        val outIdx = frameIdx - (introFrames + bodyFrames)
                        val fade = (outIdx.toFloat() / (fps * 0.5f)).coerceIn(0f, 1f)
                        drawCleanTitleCard(frameCanvas, VIDEO_WIDTH.toFloat(), VIDEO_HEIGHT.toFloat(), project, logo, isOutro = true, fadeAlpha = fade)
                        "Closing"
                    }
                    else -> {
                        val bodyIdx = frameIdx - introFrames
                        val bodyT = (bodyIdx.toFloat() / (bodyFrames - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
                        val fanRad = ((frameIdx * 0.42f) % (2f * PI.toFloat()))
                        when {
                            // Phase 1 (0%..20%): Full 360° All-4-Side Exterior Orbit (Front -> Right -> Rear -> Left)
                            bodyT < 0.20f -> {
                                val orbitT = (bodyT / 0.20f).coerceIn(0f, 1f)
                                val orbitYaw = orbitT * 2f * PI.toFloat()
                                runCatching {
                                    render3DScene(
                                        canvas = frameCanvas,
                                        width = VIDEO_WIDTH.toFloat(),
                                        height = VIDEO_HEIGHT.toFloat(),
                                        project = project,
                                        viewMode = ViewMode3D.RENDERED,
                                        dusk = false,
                                        yaw = orbitYaw,
                                        pitch = 0.36f,
                                        zoom = 1.0f,
                                        buildScaleY = 1f,
                                        cutawayFloor = project.floors.toFloat(),
                                        fanAngleRad = fanRad,
                                        includeFooter = false,
                                        logo = logo,
                                        showSpacingGuides = false
                                    )
                                }
                                "Exterior 360° View"
                            }
                            // Phase 2 (20%..36%): 3D Top-Down Bird's-Eye Cutaway (full layout, beds, almiras, tables, stairs from top)
                            bodyT < 0.36f -> {
                                val topT = ((bodyT - 0.20f) / 0.16f).coerceIn(0f, 1f)
                                val topFloor = (1f + topT * (project.floors - 1).coerceAtLeast(0)).coerceIn(1f, project.floors.toFloat())
                                runCatching {
                                    render3DScene(
                                        canvas = frameCanvas,
                                        width = VIDEO_WIDTH.toFloat(),
                                        height = VIDEO_HEIGHT.toFloat(),
                                        project = project,
                                        viewMode = ViewMode3D.CUTAWAY,
                                        dusk = false,
                                        yaw = (topT - 0.5f) * 0.55f,
                                        pitch = 1.18f + topT * 0.18f,
                                        zoom = 1.06f,
                                        buildScaleY = 1f,
                                        cutawayFloor = topFloor,
                                        fanAngleRad = fanRad,
                                        includeFooter = false,
                                        logo = logo,
                                        showSpacingGuides = false
                                    )
                                }
                                "3D Top-Down Overview"
                            }
                            // Phase 3 (36%..100%): Full Eye-Level Interior Walkthrough of every floor & room
                            else -> {
                                val walkT = ((bodyT - 0.36f) / 0.64f).coerceIn(0f, 1f)
                                val pose = sampleEyeLevelPose(path, walkT)
                                runCatching {
                                    FirstPersonWalkthroughRenderer.renderFrame(
                                        canvas = frameCanvas,
                                        width = VIDEO_WIDTH.toFloat(),
                                        height = VIDEO_HEIGHT.toFloat(),
                                        project = project,
                                        pose = pose,
                                        fanAngleRad = fanRad,
                                        warmLighting = true
                                    )
                                }
                                pose.roomLabel
                            }
                        }
                    }
                }

                frameBitmap.getPixels(argbPixels, 0, VIDEO_WIDTH, 0, 0, VIDEO_WIDTH, VIDEO_HEIGHT)

                var inputQueued = false
                var attempts = 0
                while (!inputQueued && attempts < 200) {
                    val inIdx = enc.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        inputQueued = feedFrameToEncoder(
                            enc, inIdx, working.feedMode, argbPixels, stride, sliceHeight, ptsUs, yuvScratch
                        )
                        if (!inputQueued) {
                            error("Encoder rejected input frame $frameIdx.")
                        }
                    } else {
                        drainOutput(waitForEos = false)
                        attempts++
                    }
                }
                drainOutput(waitForEos = false)

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    val clock = "${formatClock(frameIdx / fps)} / ${formatClock(duration.seconds)}"
                    val pct = 0.02f + 0.92f * ((frameIdx + 1).toFloat() / totalFrames)
                    withContext(Dispatchers.Main.immediate) {
                        onProgress(pct, "$clock • $statusLabel")
                    }
                }
            }

            withContext(Dispatchers.Main.immediate) {
                onProgress(0.96f, "Finalizing MP4 video...")
            }

            var eosSent = false
            var eosTries = 0
            while (!eosSent && eosTries < 200) {
                val inIdx = enc.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val endPts = totalFrames.toLong() * 1_000_000L / fps
                    enc.queueInputBuffer(inIdx, 0, 0, endPts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    eosSent = true
                } else {
                    drainOutput(waitForEos = false)
                    eosTries++
                }
            }
            drainOutput(waitForEos = true)

            if (!muxerStarted || writtenSamples < 1) {
                error("Encoder produced no output stream.")
            }
            muxer.stop()
            muxer.release(); muxer = null; muxerStarted = false
            enc.stop(); enc.release(); encoder = null

            if (!isValidMp4File(tempFile, MIN_VALID_MP4_BYTES)) {
                error("Exported video file was empty or invalid (${tempFile.length()} bytes).")
            }

            withContext(Dispatchers.Main.immediate) {
                onProgress(0.98f, "Saving MP4 file...")
            }

            var copiedBytes = 0L
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(outputUri, "wt")?.use { out ->
                    tempFile.inputStream().use { input ->
                        copiedBytes = input.copyTo(out)
                    }
                    out.flush()
                } ?: context.contentResolver.openOutputStream(outputUri)?.use { out ->
                    tempFile.inputStream().use { input ->
                        copiedBytes = input.copyTo(out)
                    }
                    out.flush()
                } ?: error("Unable to open output stream for MP4")
            }

            if (copiedBytes < MIN_VALID_MP4_BYTES) {
                error("Saved MP4 was incomplete ($copiedBytes bytes).")
            }

            withContext(Dispatchers.Main.immediate) {
                onProgress(1f, "Video saved!")
            }

            val sizeMb = copiedBytes / (1024f * 1024f)
            Result.success(
                String.format(
                    Locale.US,
                    "Saved %s eye-level walkthrough MP4 (%.1f MB, %d rooms)",
                    duration.label, sizeMb, path.roomCount
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { frameBitmap.recycle() }
            runCatching { tempFile.delete() }
        }
    }

    private fun drawCleanTitleCard(
        canvas: Canvas,
        width: Float,
        height: Float,
        project: HouseProject,
        logo: Bitmap?,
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
            strokeWidth = 2.6f
            color = Color.argb((210 * fadeAlpha).toInt().coerceIn(0, 255), 245, 158, 11)
        }
        canvas.drawRoundRect(RectF(22f, 22f, width - 22f, height - 22f), 16f, 16f, framePaint)

        val cx = width * 0.5f
        val logoSize = 98f
        val logoTop = height * 0.14f
        val badgeRect = RectF(cx - logoSize / 2f, logoTop, cx + logoSize / 2f, logoTop + logoSize)
        canvas.drawRoundRect(badgeRect, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F6F5F1") })
        if (logo != null && !logo.isRecycled) {
            val dest = RectF(badgeRect.left + 6f, badgeRect.top + 6f, badgeRect.right - 6f, badgeRect.bottom - 6f)
            canvas.drawBitmap(logo, null, dest, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 36f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B"); textSize = 14.5f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0"); textSize = 16.5f; textAlign = Paint.Align.CENTER
        }
        val addrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1"); textSize = 13.5f; textAlign = Paint.Align.CENTER
        }
        val mobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8"); textSize = 18.5f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText(StudioOfficeInfo.NAME, cx, logoTop + logoSize + 40f, titlePaint)
        canvas.drawText(StudioOfficeInfo.TAGLINE, cx, logoTop + logoSize + 62f, tagPaint)
        canvas.drawText(
            if (isOutro) "Thank You For Watching • Interior Walkthrough" else "First-Person Eye-Level Interior Walkthrough",
            cx,
            logoTop + logoSize + 98f,
            subPaint
        )
        canvas.drawText(project.officeAddress, cx, height - 70f, addrPaint)
        canvas.drawText("Mob: ${project.officeMobile}", cx, height - 42f, mobPaint)
    }

    private fun formatClock(totalSeconds: Int): String {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }
}
