package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.formatDimension
import com.example.model.snapValue
import com.example.ui.theme.AuroAmber
import com.example.ui.theme.AuroBlueprintBg
import com.example.ui.theme.AuroPaperBg
import com.example.ui.theme.AuroSky
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private enum class DragMode { NONE, PAN, MOVE, RESIZE, COLUMN }

@Composable
fun CadPlanCanvas(
    project: HouseProject,
    selectedBlockId: String?,
    fitTrigger: Int,
    onSelectBlock: (String?) -> Unit,
    onBeginEdit: () -> Unit,
    onUpdateBlock: (String, (RoomBlock, HouseProject) -> RoomBlock) -> Unit,
    onUpdateCustomColumn: (String, Float, Float) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var activeColumnId by remember { mutableStateOf<String?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(10f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val latestProject by rememberUpdatedState(project)
    val latestSelectedId by rememberUpdatedState(selectedBlockId)

    fun fitToViewport(size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        val pad = max(project.plotW, project.plotL) * 0.16f + 2f
        val sx = size.width / (project.plotW + pad * 2f)
        val sy = size.height / (project.plotL + pad * 2f)
        val newScale = min(sx, sy).coerceIn(1f, 80f)
        scale = newScale
        offset = Offset(
            x = (size.width - project.plotW * newScale) / 2f,
            y = (size.height - project.plotL * newScale) / 2f
        )
    }

    LaunchedEffect(fitTrigger, project.plotW, project.plotL, canvasSize) {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            fitToViewport(canvasSize)
        }
    }

    val dark = project.blueprint
    val bgColor = if (dark) AuroBlueprintBg else AuroPaperBg
    val gridColor = if (dark) Color(0x2838BDF8) else Color(0x160F172A)
    val majorGridColor = if (dark) Color(0x4538BDF8) else Color(0x280F172A)
    val wallColor = if (dark) AuroSky else Color(0xFF0F172A)
    val labelTextArgb = (if (dark) Color(0xFFE0F2FE) else Color(0xFF0F172A)).toArgb()
    val dimTextArgb = (if (dark) Color(0xFF93C5FD) else Color(0xFF475569)).toArgb()
    val roadTextArgb = (if (dark) Color(0xFFFBBF24) else Color(0xFF334155)).toArgb()
    val vastuTextArgb = Color(0x90F59E0B).toArgb()

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val subPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .testTag("cad_plan_canvas")
            .onSizeChanged { newSize ->
                if (canvasSize == IntSize.Zero && newSize.width > 0) {
                    canvasSize = newSize
                    fitToViewport(newSize)
                } else {
                    canvasSize = newSize
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val proj = latestProject
                    val curScale = scale
                    val curOffset = offset

                    fun screenToWorld(pt: Offset): Offset =
                        Offset((pt.x - curOffset.x) / curScale, (pt.y - curOffset.y) / curScale)

                    val startWorld = screenToWorld(down.position)
                    val handleHitPx = 30.dp.toPx()

                    var dragMode = DragMode.NONE
                    var activeHandle = ""
                    var activeBlock: RoomBlock? = null
                    var startOrig: RoomBlock? = null
                    var activeColDragId: String? = null
                    var startColPos: Offset? = null
                    var editedHistory = false

                    // 0. Check RCC columns first when Column Marking overlay is ON (lets user drag columns directly!)
                    if (proj.showColumns) {
                        val colHitPx = 22.dp.toPx()
                        val colPlan = com.example.model.ColumnLayoutEngine.resolve(proj)
                        val hitCol = colPlan.columns.minByOrNull { col ->
                            val sPt = Offset(col.x * curScale + curOffset.x, col.y * curScale + curOffset.y)
                            hypot(sPt.x - down.position.x, sPt.y - down.position.y)
                        }
                        if (hitCol != null) {
                            val sPt = Offset(hitCol.x * curScale + curOffset.x, hitCol.y * curScale + curOffset.y)
                            if (hypot(sPt.x - down.position.x, sPt.y - down.position.y) <= colHitPx) {
                                dragMode = DragMode.COLUMN
                                activeColDragId = hitCol.id
                                startColPos = Offset(hitCol.x, hitCol.y)
                                activeColumnId = hitCol.id
                            }
                        }
                    }

                    // 1. Check 8 resize handles on currently selected block next
                    val selBlock = latestSelectedId?.let { id ->
                        proj.currentBlocks.firstOrNull { it.id == id }
                    }
                    if (dragMode == DragMode.NONE && selBlock != null && !selBlock.locked) {
                        val handles = listOf(
                            "nw" to Offset(selBlock.x, selBlock.y),
                            "n" to Offset(selBlock.x + selBlock.w / 2f, selBlock.y),
                            "ne" to Offset(selBlock.x + selBlock.w, selBlock.y),
                            "w" to Offset(selBlock.x, selBlock.y + selBlock.h / 2f),
                            "e" to Offset(selBlock.x + selBlock.w, selBlock.y + selBlock.h / 2f),
                            "sw" to Offset(selBlock.x, selBlock.y + selBlock.h),
                            "s" to Offset(selBlock.x + selBlock.w / 2f, selBlock.y + selBlock.h),
                            "se" to Offset(selBlock.x + selBlock.w, selBlock.y + selBlock.h)
                        )
                        val hit = handles.minByOrNull { (_, wPt) ->
                            val sPt = Offset(wPt.x * curScale + curOffset.x, wPt.y * curScale + curOffset.y)
                            hypot(sPt.x - down.position.x, sPt.y - down.position.y)
                        }
                        if (hit != null) {
                            val sPt = Offset(hit.second.x * curScale + curOffset.x, hit.second.y * curScale + curOffset.y)
                            if (hypot(sPt.x - down.position.x, sPt.y - down.position.y) <= handleHitPx) {
                                dragMode = DragMode.RESIZE
                                activeHandle = hit.first
                                activeBlock = selBlock
                                startOrig = selBlock
                            }
                        }
                    }

                    // 2. Hit test block body (topmost first)
                    if (dragMode == DragMode.NONE) {
                        val hitBlock = proj.currentBlocks.asReversed().firstOrNull { b ->
                            startWorld.x >= b.x && startWorld.x <= b.x + b.w &&
                                startWorld.y >= b.y && startWorld.y <= b.y + b.h
                        }
                        if (hitBlock != null) {
                            onSelectBlock(hitBlock.id)
                            activeColumnId = null
                            if (!hitBlock.locked) {
                                dragMode = DragMode.MOVE
                                activeBlock = hitBlock
                                startOrig = hitBlock
                            }
                        } else {
                            dragMode = DragMode.PAN
                        }
                    }

                    var totalMove = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) {
                            if (dragMode == DragMode.PAN && totalMove < 10f) {
                                onSelectBlock(null)
                                activeColumnId = null
                            }
                            if (dragMode == DragMode.COLUMN) {
                                activeColumnId = null
                            }
                            break
                        }

                        if (pressedChanges.size >= 2) {
                            // Two-finger pinch zoom & pan always overrides single drag
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val nextScale = (scale * zoomChange).coerceIn(2f, 65f)
                                val actualZoom = nextScale / scale
                                offset = (offset - centroid) * actualZoom + centroid + panChange
                                scale = nextScale
                                totalMove += panChange.getDistance() + 10f
                                pressedChanges.forEach { it.consume() }
                            }
                            dragMode = DragMode.PAN
                            continue
                        }

                        val change = pressedChanges.first()
                        val delta = change.position - change.previousPosition
                        totalMove += delta.getDistance()

                        if (dragMode == DragMode.PAN) {
                            if (change.positionChanged()) {
                                offset += delta
                                change.consume()
                            }
                        } else if (dragMode == DragMode.COLUMN && activeColDragId != null && startColPos != null && totalMove > 3f) {
                            val curWorld = Offset((change.position.x - offset.x) / scale, (change.position.y - offset.y) / scale)
                            val snapStep = latestProject.snap
                            val nx = snapValue(startColPos.x + (curWorld.x - startWorld.x), snapStep).coerceIn(0f, latestProject.plotW)
                            val ny = snapValue(startColPos.y + (curWorld.y - startWorld.y), snapStep).coerceIn(0f, latestProject.plotL)
                            onUpdateCustomColumn(activeColDragId, nx, ny)
                            change.consume()
                        } else if ((dragMode == DragMode.MOVE || dragMode == DragMode.RESIZE) &&
                            activeBlock != null && startOrig != null && totalMove > 4f
                        ) {
                            if (!editedHistory) {
                                onBeginEdit()
                                editedHistory = true
                            }
                            val curWorld = Offset((change.position.x - offset.x) / scale, (change.position.y - offset.y) / scale)
                            val dx = curWorld.x - startWorld.x
                            val dy = curWorld.y - startWorld.y
                            val snapStep = latestProject.snap
                            val orig = startOrig
                            val bid = activeBlock.id

                            if (dragMode == DragMode.MOVE) {
                                onUpdateBlock(bid) { b, p ->
                                    b.copy(
                                        x = snapValue(orig.x + dx, snapStep).coerceIn(0f, max(0f, p.plotW - b.w)),
                                        y = snapValue(orig.y + dy, snapStep).coerceIn(0f, max(0f, p.plotL - b.h))
                                    )
                                }
                            } else {
                                onUpdateBlock(bid) { b, p ->
                                    var nx = orig.x
                                    var ny = orig.y
                                    var nw = orig.w
                                    var nh = orig.h
                                    if ('e' in activeHandle) {
                                        nw = max(0.5f, snapValue(orig.w + dx, snapStep))
                                    }
                                    if ('s' in activeHandle) {
                                        nh = max(0.5f, snapValue(orig.h + dy, snapStep))
                                    }
                                    if ('w' in activeHandle) {
                                        val sx = snapValue(orig.x + dx, snapStep).coerceAtLeast(0f)
                                        if (orig.x + orig.w - sx >= 0.5f) {
                                            nx = sx
                                            nw = orig.x + orig.w - sx
                                        }
                                    }
                                    if ('n' in activeHandle) {
                                        val sy = snapValue(orig.y + dy, snapStep).coerceAtLeast(0f)
                                        if (orig.y + orig.h - sy >= 0.5f) {
                                            ny = sy
                                            nh = orig.y + orig.h - sy
                                        }
                                    }
                                    b.copy(
                                        x = nx.coerceAtLeast(0f),
                                        y = ny.coerceAtLeast(0f),
                                        w = min(p.plotW - nx.coerceAtLeast(0f), nw).coerceAtLeast(0.5f),
                                        h = min(p.plotL - ny.coerceAtLeast(0f), nh).coerceAtLeast(0.5f)
                                    )
                                }
                            }
                            change.consume()
                        }
                    }
                }
            }
    ) {
        val s = scale
        val ox = offset.x
        val oy = offset.y
        val w = project.plotW
        val l = project.plotL

        // Background grid (1ft minor / 5ft major)
        val minWorldX = floor(-ox / s) - 2f
        val maxWorldX = floor((size.width - ox) / s) + 2f
        val minWorldY = floor(-oy / s) - 2f
        val maxWorldY = floor((size.height - oy) / s) + 2f

        var gx = minWorldX
        while (gx <= maxWorldX) {
            val sx = ox + gx * s
            val isMajor = (gx.toInt() % 5 == 0)
            drawLine(
                color = if (isMajor) majorGridColor else gridColor,
                start = Offset(sx, 0f),
                end = Offset(sx, size.height),
                strokeWidth = if (isMajor) 1.5f else 0.8f
            )
            gx += 1f
        }
        var gy = minWorldY
        while (gy <= maxWorldY) {
            val sy = oy + gy * s
            val isMajor = (gy.toInt() % 5 == 0)
            drawLine(
                color = if (isMajor) majorGridColor else gridColor,
                start = Offset(0f, sy),
                end = Offset(size.width, sy),
                strokeWidth = if (isMajor) 1.5f else 0.8f
            )
            gy += 1f
        }

        // Plot Boundary
        drawRect(
            color = if (dark) Color(0x160EA5E9) else Color.White,
            topLeft = Offset(ox, oy),
            size = Size(w * s, l * s)
        )
        drawRect(
            color = wallColor,
            topLeft = Offset(ox, oy),
            size = Size(w * s, l * s),
            style = Stroke(width = max(2.5f, 0.25f * s))
        )

        // Outer dimensions and road label
        drawIntoCanvas { canvas ->
            val dimSize = (min(w, l) * 0.045f * s).coerceIn(18f, 34f)
            labelPaint.color = labelTextArgb
            labelPaint.textSize = dimSize
            canvas.nativeCanvas.drawText(
                formatDimension(w, project.unit),
                ox + (w * s) / 2f,
                oy - dimSize * 0.45f,
                labelPaint
            )
            canvas.nativeCanvas.save()
            canvas.nativeCanvas.rotate(-90f, ox - dimSize * 0.8f, oy + (l * s) / 2f)
            canvas.nativeCanvas.drawText(
                formatDimension(l, project.unit),
                ox - dimSize * 0.8f,
                oy + (l * s) / 2f,
                labelPaint
            )
            canvas.nativeCanvas.restore()

            labelPaint.color = roadTextArgb
            labelPaint.textSize = dimSize * 0.88f
            canvas.nativeCanvas.drawText(
                "ROAD SIDE (${project.facing.uppercase()} FACING) • ${formatDimension(w, project.unit)} × ${formatDimension(l, project.unit)}",
                ox + (w * s) / 2f,
                oy + l * s + dimSize * 1.4f,
                labelPaint
            )
        }

        // Vastu 3x3 Overlay
        if (project.showVastu) {
            val zones = listOf(listOf("NW", "N", "NE"), listOf("W", "Center", "E"), listOf("SW", "S", "SE"))
            val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            for (r in 0..2) {
                for (c in 0..2) {
                    val rx = ox + (c * w / 3f) * s
                    val ry = oy + (r * l / 3f) * s
                    drawRect(
                        color = AuroAmber,
                        topLeft = Offset(rx, ry),
                        size = Size((w / 3f) * s, (l / 3f) * s),
                        style = Stroke(width = 2f, pathEffect = dash)
                    )
                    drawIntoCanvas { canvas ->
                        labelPaint.color = vastuTextArgb
                        labelPaint.textSize = (min(w, l) * 0.055f * s).coerceIn(18f, 36f)
                        canvas.nativeCanvas.drawText(
                            zones[r][c],
                            rx + (w / 6f) * s,
                            ry + (l / 6f) * s + labelPaint.textSize * 0.3f,
                            labelPaint
                        )
                    }
                }
            }
        }

        // Blocks with true wall thickness, furniture, door arcs, and triple-line windows
        val wallFillArgb = (if (dark) Color(0x991E3A5F) else Color(0xFFCBD5E1)).toArgb()
        val wallColorArgb = wallColor.toArgb()
        val amberArgb = AuroAmber.toArgb()

        // Pass 1: Room floor fills & furniture (walls drawn once below via WallTopologyEngine)
        for (b in project.currentBlocks) {
            val isSel = b.id == selectedBlockId
            drawIntoCanvas { canvas ->
                ArchitecturalSymbols.drawRoomWallAndDetails(
                    canvas = canvas.nativeCanvas,
                    b = b,
                    ox = ox,
                    oy = oy,
                    scale = s,
                    dark = dark,
                    isSelected = isSel,
                    showFurniture = project.showFurniture,
                    showDoorsWindows = false,
                    wallColorArgb = wallColorArgb,
                    wallFillArgb = wallFillArgb,
                    accentArgb = amberArgb,
                    drawRoomWalls = false
                )
            }
        }

        // Pass 2: Deduplicated single-thickness shared common room walls & outer perimeter walls
        drawIntoCanvas { canvas ->
            ArchitecturalSymbols.drawUniformWalls(
                canvas = canvas.nativeCanvas,
                project = project,
                floorIndex = project.activeFloor,
                ox = ox,
                oy = oy,
                scale = s,
                wallColorArgb = wallColorArgb,
                wallFillArgb = wallFillArgb
            )
        }

        // Pass 3: Customizable door swings, triple-line windows, stairs, passage markers, labels & selection handles
        for (b in project.currentBlocks) {
            val isSel = b.id == selectedBlockId
            val left = ox + b.x * s
            val top = oy + b.y * s
            val bw = b.w * s
            val bh = b.h * s

            if (project.showDoorsWindows) {
                drawIntoCanvas { canvas ->
                    ArchitecturalSymbols.drawBlockOpenings(
                        canvas = canvas.nativeCanvas,
                        b = b,
                        ox = ox,
                        oy = oy,
                        scale = s,
                        dark = dark,
                        innerWallInches = project.innerWallInches,
                        outerWallInches = project.outerWallInches,
                        plotW = w,
                        plotL = l
                    )
                }
            }

            // Staircase treads (supports 1-Way straight and 2-Way dog-legged with mid-landing)
            if (b.type == "stair") {
                drawIntoCanvas { canvas ->
                    ArchitecturalSymbols.drawStairPlanDetails(
                        canvas = canvas.nativeCanvas,
                        b = b,
                        left = left,
                        top = top,
                        bw = bw,
                        bh = bh,
                        scale = s,
                        wallColorArgb = wallColorArgb,
                        accentArgb = amberArgb
                    )
                }
            }

            // Passage / Corridor dashed walkway centerline + open-end hint
            if (b.type == "passage") {
                val dashPath = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                val lineColor = if (dark) Color(0xCC5EEAD4) else Color(0xCC0F766E)
                if (b.h >= b.w) {
                    val mx = left + bw / 2f
                    drawLine(
                        color = lineColor,
                        start = Offset(mx, top + 6f),
                        end = Offset(mx, top + bh - 6f),
                        strokeWidth = 2.2f,
                        pathEffect = dashPath
                    )
                    drawLine(lineColor.copy(alpha = 0.45f), Offset(left + 4f, top), Offset(left + 4f, top + bh), 1.2f)
                    drawLine(lineColor.copy(alpha = 0.45f), Offset(left + bw - 4f, top), Offset(left + bw - 4f, top + bh), 1.2f)
                } else {
                    val my = top + bh / 2f
                    drawLine(
                        color = lineColor,
                        start = Offset(left + 6f, my),
                        end = Offset(left + bw - 6f, my),
                        strokeWidth = 2.2f,
                        pathEffect = dashPath
                    )
                    drawLine(lineColor.copy(alpha = 0.45f), Offset(left, top + 4f), Offset(left + bw, top + 4f), 1.2f)
                    drawLine(lineColor.copy(alpha = 0.45f), Offset(left, top + bh - 4f), Offset(left + bw, top + bh - 4f), 1.2f)
                }
            }

            // Column solid fill with diagonal X hatch
            if (b.type == "column") {
                drawRect(
                    color = Color(0xFFEF4444),
                    topLeft = Offset(left, top),
                    size = Size(bw, bh)
                )
                drawLine(Color.White.copy(alpha = 0.7f), Offset(left, top), Offset(left + bw, top + bh), 1.2f)
                drawLine(Color.White.copy(alpha = 0.7f), Offset(left + bw, top), Offset(left, top + bh), 1.2f)
            }

            // Labels & dimensions
            if (b.type != "column" && bw > 22f && bh > 14f) {
                val lbl = if (b.locked) "${b.label} [L]" else b.label
                val fontSize = min(bw / (lbl.length * 0.62f + 0.8f), min(bh * 0.28f, 30f)).coerceAtLeast(13f)
                drawIntoCanvas { canvas ->
                    labelPaint.color = labelTextArgb
                    labelPaint.textSize = fontSize
                    canvas.nativeCanvas.drawText(lbl, left + bw / 2f, top + bh / 2f - (if (bh > 38f) fontSize * 0.15f else -fontSize * 0.3f), labelPaint)
                    if (bh > 38f) {
                        subPaint.color = dimTextArgb
                        subPaint.textSize = (fontSize * 0.78f).coerceAtLeast(11f)
                        canvas.nativeCanvas.drawText(
                            "${formatDimension(b.w, project.unit)} × ${formatDimension(b.h, project.unit)}",
                            left + bw / 2f,
                            top + bh / 2f + fontSize * 1.0f,
                            subPaint
                        )
                    }
                }
            }

            // 8 Resize Handles when selected & unlocked
            if (isSel && !b.locked) {
                val hs = 11.dp.toPx()
                val pts = listOf(
                    Offset(left, top), Offset(left + bw / 2f, top), Offset(left + bw, top),
                    Offset(left, top + bh / 2f), Offset(left + bw, top + bh / 2f),
                    Offset(left, top + bh), Offset(left + bw / 2f, top + bh), Offset(left + bw, top + bh)
                )
                for (pt in pts) {
                    drawRect(
                        color = AuroAmber,
                        topLeft = Offset(pt.x - hs / 2f, pt.y - hs / 2f),
                        size = Size(hs, hs)
                    )
                    drawRect(
                        color = Color(0xFF0F172A),
                        topLeft = Offset(pt.x - hs / 2f, pt.y - hs / 2f),
                        size = Size(hs, hs),
                        style = Stroke(width = 2.5f)
                    )
                }
            }
        }

        // Live RCC Column Marking Overlay (snapped to wall intersections & plot corners)
        if (project.showColumns) {
            val colPlan = com.example.model.ColumnLayoutEngine.resolve(project)
            drawIntoCanvas { canvas ->
                ArchitecturalSymbols.drawColumnOverlay(
                    canvas = canvas.nativeCanvas,
                    plan = colPlan,
                    ox = ox,
                    oy = oy,
                    plotW = w,
                    plotL = l,
                    scale = s,
                    dark = dark,
                    showGrid = true,
                    showLabels = true
                )
            }
            activeColumnId?.let { cid ->
                colPlan.columns.firstOrNull { it.id == cid }?.let { col ->
                    val cx = ox + col.x * s
                    val cy = oy + col.y * s
                    drawCircle(
                        color = AuroAmber,
                        radius = max(14f, s * 0.9f),
                        center = Offset(cx, cy),
                        style = Stroke(width = 3.2f)
                    )
                }
            }
        }
    }
}
