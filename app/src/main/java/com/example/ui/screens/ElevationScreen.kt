package com.example.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.HouseProject
import com.example.model.Palette3D
import com.example.model.RoomBlock
import com.example.model.formatDimension
import com.example.ui.AuroUiState
import com.example.ui.AuroViewModel
import com.example.util.ExportUtils
import kotlin.math.max
import kotlin.math.min

internal fun selectFrontElevationBlocks(project: HouseProject, floorIndex: Int): List<RoomBlock> {
    val floorBlocks = project.blocksForFloor(floorIndex)
        .filter { it.type != "gate" && it.type != "column" }
    val threshold = floorBlocks.filter { it.y + it.h >= project.plotL - 3.5f }
    if (threshold.isNotEmpty()) return threshold.sortedBy { it.x }
    // Fallback: pick frontmost blocks closest to the road edge
    val maxFrontY = floorBlocks.maxOfOrNull { it.y + it.h } ?: return emptyList()
    return floorBlocks
        .filter { it.y + it.h >= maxFrontY - 6f }
        .sortedBy { it.x }
}

@Composable
fun ElevationScreen(
    uiState: AuroUiState,
    viewModel: AuroViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val project = uiState.project
    val dusk = project.elevDusk
    val pal = project.elevPalette

    val titlePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val dimPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = dusk,
                    onClick = { viewModel.toggleElevationLighting() },
                    leadingIcon = {
                        Icon(
                            if (dusk) Icons.Default.NightlightRound else Icons.Default.LightMode,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (dusk) "Warm Dusk LED" else "Daylight") },
                    modifier = Modifier.testTag("elev_mode_chip")
                )

                Palette3D.entries.take(3).forEach { p ->
                    FilterChip(
                        selected = pal == p,
                        onClick = { viewModel.setElevationPalette(p) },
                        label = { Text(p.label.substringBefore(" &")) }
                    )
                }

                Button(
                    onClick = {
                        val ok = ExportUtils.shareElevationPng(context, project)
                        if (!ok) viewModel.notifyMessage("Unable to export elevation PNG")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("export_elevation_button")
                ) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = stringResource(R.string.cd_export_elevation),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Export PNG")
                }
            }
        }

        // Centered Elevation Stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.56f)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .testTag("elevation_canvas")
                ) {
                    val w = size.width
                    val h = size.height

                    // 1. Sky gradient
                    drawRect(
                        brush = Brush.verticalGradient(
                            if (dusk) listOf(Color(0xFF071026), Color(0xFF142B4F), Color(0xFF28436A))
                            else listOf(Color(0xFF0EA5E9), Color(0xFF7DD3FC), Color(0xFFE0F2FE))
                        )
                    )

                    // Subtle dusk moon / stars or daylight sun glow
                    if (dusk) {
                        drawCircle(
                            color = Color(0x33FDE68A),
                            radius = w * 0.055f,
                            center = Offset(w * 0.14f, h * 0.21f)
                        )
                        drawCircle(
                            color = Color(0xFFFEF3C7),
                            radius = w * 0.022f,
                            center = Offset(w * 0.14f, h * 0.21f)
                        )
                        val stars = listOf(0.24f to 0.16f, 0.34f to 0.12f, 0.68f to 0.14f, 0.80f to 0.19f, 0.90f to 0.13f, 0.08f to 0.14f)
                        stars.forEach { (sx, sy) ->
                            drawCircle(Color(0x99FFFFFF), radius = 2.2f, center = Offset(w * sx, h * sy))
                        }
                    } else {
                        drawCircle(
                            color = Color(0x44FEF08A),
                            radius = w * 0.085f,
                            center = Offset(w * 0.85f, h * 0.19f)
                        )
                        drawCircle(
                            color = Color(0xFFFEF9C3),
                            radius = w * 0.032f,
                            center = Offset(w * 0.85f, h * 0.19f)
                        )
                    }

                    // 2. Ground, curb & road
                    val groundY = h * 0.81f
                    val curbH = h * 0.022f
                    drawRect(
                        color = if (dusk) Color(0xFF152033) else Color(0xFF94A3B8),
                        topLeft = Offset(0f, groundY),
                        size = Size(w, curbH)
                    )
                    drawRect(
                        color = if (dusk) Color(0xFF1E293B) else Color(0xFF475569),
                        topLeft = Offset(0f, groundY + curbH),
                        size = Size(w, h - (groundY + curbH))
                    )
                    val roadMidY = groundY + curbH + (h - (groundY + curbH)) * 0.50f
                    drawLine(
                        color = Color(0xBBFBBF24),
                        start = Offset(0f, roadMidY),
                        end = Offset(w, roadMidY),
                        strokeWidth = 3.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(24f, 18f), 0f)
                    )

                    // 3. Building envelope geometry
                    val maxW = w * 0.70f
                    val bx = w * 0.11f
                    val plinthH = h * 0.042f
                    val floorBaseY = groundY - plinthH
                    val maxStackH = h * 0.50f
                    val fH = min(h * 0.21f, maxStackH / project.floors)
                    val scaleX = maxW / project.plotW
                    val trimColor = Color(pal.trimHex)
                    val darkAccent = Color(0xFF0F172A)
                    val woodColor = Color(0xFF92400E)
                    val woodLight = Color(0xFFB45309)

                    // Side landscaping shrubs (left and right of plot)
                    val shrubColor1 = if (dusk) Color(0xFF14532D) else Color(0xFF16A34A)
                    val shrubColor2 = if (dusk) Color(0xFF166534) else Color(0xFF22C55E)
                    listOf(bx - w * 0.042f, bx + maxW + w * 0.018f).forEach { sx ->
                        drawCircle(shrubColor1, radius = w * 0.025f, center = Offset(sx + w * 0.012f, groundY - w * 0.016f))
                        drawCircle(shrubColor2, radius = w * 0.018f, center = Offset(sx + w * 0.002f, groundY - w * 0.012f))
                        drawCircle(shrubColor2, radius = w * 0.016f, center = Offset(sx + w * 0.026f, groundY - w * 0.011f))
                    }

                    // 4. Plinth level (+2'-6")
                    drawRect(
                        color = if (dusk) Color(0xFF334155) else Color(0xFF64748B),
                        topLeft = Offset(bx - 6f, floorBaseY),
                        size = Size(maxW + 12f, plinthH)
                    )
                    drawRect(
                        color = trimColor,
                        topLeft = Offset(bx - 8f, floorBaseY),
                        size = Size(maxW + 16f, 5f)
                    )
                    // Subtle plinth ashlar stone lines
                    val stoneStep = maxW / 10f
                    var stx = bx + stoneStep
                    while (stx < bx + maxW) {
                        drawLine(
                            color = darkAccent.copy(alpha = 0.25f),
                            start = Offset(stx, floorBaseY + 5f),
                            end = Offset(stx, groundY),
                            strokeWidth = 1.2f
                        )
                        stx += stoneStep
                    }

                    // 5. Floors from Ground to Top
                    var mumtyBlock: RoomBlock? = null
                    for (f in 0 until project.floors) {
                        val y = floorBaseY - (f + 1) * fH
                        val wallColor = Color(if (f % 2 == 0) pal.wallHex else pal.wallDarkHex)

                        // Main facade massing
                        drawRect(
                            color = wallColor,
                            topLeft = Offset(bx, y),
                            size = Size(maxW, fH)
                        )
                        drawRect(
                            color = trimColor,
                            topLeft = Offset(bx, y),
                            size = Size(maxW, fH),
                            style = Stroke(width = 2.2f)
                        )

                        // Vertical wood cladding accent strip on left pier
                        val cladW = min(maxW * 0.07f, 26f)
                        drawRect(color = woodColor, topLeft = Offset(bx + 2f, y + 10f), size = Size(cladW, fH - 12f))
                        var cx = bx + 6f
                        while (cx < bx + cladW) {
                            drawLine(
                                color = woodLight,
                                start = Offset(cx, y + 10f),
                                end = Offset(cx, y + fH - 2f),
                                strokeWidth = 1.4f
                            )
                            cx += 5f
                        }

                        // Slab overhang / Chajja projection
                        drawRect(
                            color = trimColor,
                            topLeft = Offset(bx - 12f, y - 2f),
                            size = Size(maxW + 24f, 11f)
                        )
                        // Subtle shadow under chajja
                        drawRect(
                            color = Color(0x40000000),
                            topLeft = Offset(bx, y + 9f),
                            size = Size(maxW, 6f)
                        )

                        // Warm dusk LED strip under chajja
                        if (dusk) {
                            drawRect(
                                color = Color(0x48FBBF24),
                                topLeft = Offset(bx - 12f, y + 8f),
                                size = Size(maxW + 24f, 12f)
                            )
                            drawRect(
                                color = Color(0xFFFDE047),
                                topLeft = Offset(bx - 10f, y + 9f),
                                size = Size(maxW + 20f, 3.5f)
                            )
                        }

                        val frontBlocks = selectFrontElevationBlocks(project, f)
                        for (b in frontBlocks) {
                            val rx = bx + b.x * scaleX
                            val rw = max(24f, b.w * scaleX)
                            if (b.type == "stair") {
                                mumtyBlock = b
                            }

                            when (b.type) {
                                "parking" -> {
                                    // Recessed carport bay with pillars & ceiling downlights
                                    drawRect(
                                        color = if (dusk) Color(0xFF0F172A) else Color(0xFF334155),
                                        topLeft = Offset(rx + 6f, y + 14f),
                                        size = Size(rw - 12f, fH - 14f)
                                    )
                                    // Side structural columns
                                    drawRect(color = trimColor, topLeft = Offset(rx + 2f, y + 12f), size = Size(8f, fH - 12f))
                                    drawRect(color = trimColor, topLeft = Offset(rx + rw - 10f, y + 12f), size = Size(8f, fH - 12f))
                                    // Carport soffit glow lights
                                    if (dusk) {
                                        listOf(0.32f, 0.68f).forEach { frac ->
                                            val lx = rx + rw * frac
                                            val beam = Path().apply {
                                                moveTo(lx - 4f, y + 16f)
                                                lineTo(lx + 4f, y + 16f)
                                                lineTo(lx + 18f, y + fH)
                                                lineTo(lx - 18f, y + fH)
                                                close()
                                            }
                                            drawPath(beam, color = Color(0x28FDE68A))
                                            drawCircle(Color(0xFFFEF08A), radius = 4f, center = Offset(lx, y + 17f))
                                        }
                                    }
                                    drawIntoCanvas { canvas ->
                                        titlePaint.color = Color(0xCCCBD5E1).toArgb()
                                        titlePaint.textSize = (rw * 0.11f).coerceIn(11f, 18f)
                                        canvas.nativeCanvas.drawText("PARKING", rx + rw / 2f, y + fH * 0.62f, titlePaint)
                                    }
                                }
                                "shop" -> {
                                    // Signboard fascia + rolling shutter slats
                                    val fasciaH = fH * 0.22f
                                    drawRect(
                                        color = if (dusk) Color(0xFF1E3A8A) else Color(0xFF0F172A),
                                        topLeft = Offset(rx + 6f, y + 12f),
                                        size = Size(rw - 12f, fasciaH)
                                    )
                                    drawRect(
                                        color = Color(0xFFF59E0B),
                                        topLeft = Offset(rx + 6f, y + 12f),
                                        size = Size(rw - 12f, fasciaH),
                                        style = Stroke(width = 1.6f)
                                    )
                                    val shTop = y + 12f + fasciaH + 3f
                                    val shH = max(16f, fH - (shTop - y))
                                    drawRect(color = Color(0xFF64748B), topLeft = Offset(rx + 8f, shTop), size = Size(rw - 16f, shH))
                                    var sy = shTop + 6f
                                    while (sy < shTop + shH) {
                                        drawLine(Color(0xFF334155), Offset(rx + 8f, sy), Offset(rx + rw - 8f, sy), 1.4f)
                                        sy += 6f
                                    }
                                    drawIntoCanvas { canvas ->
                                        titlePaint.color = Color(0xFFFEF08A).toArgb()
                                        titlePaint.textSize = (rw * 0.12f).coerceIn(11f, 17f)
                                        canvas.nativeCanvas.drawText(b.label.uppercase(), rx + rw / 2f, y + 12f + fasciaH * 0.68f, titlePaint)
                                    }
                                }
                                "passage" -> {
                                    // Open recessed breeze corridor with vertical louver slats
                                    val px = rx + 6f
                                    val pw = max(14f, rw - 12f)
                                    drawRect(
                                        color = if (dusk) Color(0xFF0D2E35) else Color(0xFF134E4A),
                                        topLeft = Offset(px, y + 15f),
                                        size = Size(pw, fH - 15f)
                                    )
                                    // Top lintel arch accent
                                    drawRect(
                                        color = Color(0xFF14B8A6),
                                        topLeft = Offset(px, y + 15f),
                                        size = Size(pw, 6f)
                                    )
                                    // Louver fins
                                    val count = max(3, (pw / 9f).toInt())
                                    for (i in 1 until count) {
                                        val lx = px + (pw / count) * i
                                        drawLine(
                                            color = Color(0xFF99F6E4).copy(alpha = 0.5f),
                                            start = Offset(lx, y + 21f),
                                            end = Offset(lx, y + fH),
                                            strokeWidth = 1.4f
                                        )
                                    }
                                    drawRect(
                                        color = trimColor,
                                        topLeft = Offset(px, y + 15f),
                                        size = Size(pw, fH - 15f),
                                        style = Stroke(width = 1.8f)
                                    )
                                }
                                "stair" -> {
                                    // Glazed stairwell tower with aluminum mullions
                                    val sx = rx + 8f
                                    val sw = max(16f, rw - 16f)
                                    val sh = fH - 18f
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            if (dusk) listOf(Color(0xFF0C4A6E), Color(0xFF1E3A5F))
                                            else listOf(Color(0xFF38BDF8), Color(0xFFBAE6FD))
                                        ),
                                        topLeft = Offset(sx, y + 14f),
                                        size = Size(sw, sh)
                                    )
                                    if (dusk) {
                                        // Warm stairwell vertical LED strip
                                        drawRect(
                                            color = Color(0xCCFDE68A),
                                            topLeft = Offset(sx + sw / 2f - 2.5f, y + 14f),
                                            size = Size(5f, sh)
                                        )
                                    }
                                    // Mullions
                                    drawLine(Color(0xFFE2E8F0), Offset(sx + sw / 2f, y + 14f), Offset(sx + sw / 2f, y + 14f + sh), 1.8f)
                                    for (k in 1..2) {
                                        val my = y + 14f + (sh / 3f) * k
                                        drawLine(Color(0xFFE2E8F0), Offset(sx, my), Offset(sx + sw, my), 1.5f)
                                    }
                                    drawRect(
                                        color = Color(0xFFE2E8F0),
                                        topLeft = Offset(sx, y + 14f),
                                        size = Size(sw, sh),
                                        style = Stroke(width = 2.2f)
                                    )
                                }
                                "balcony" -> {
                                    // Recessed balcony opening + glass railing + handrail + planters
                                    val railH = fH * 0.36f
                                    val railTop = y + fH - railH
                                    drawRect(
                                        color = if (dusk) Color(0x551E293B) else Color(0x44475569),
                                        topLeft = Offset(rx + 4f, y + 12f),
                                        size = Size(rw - 8f, fH - 12f)
                                    )
                                    // Glass panel
                                    drawRect(
                                        color = Color(0x887DD3FC),
                                        topLeft = Offset(rx + 4f, railTop),
                                        size = Size(rw - 8f, railH - 2f)
                                    )
                                    // Stainless top handrail
                                    drawLine(Color(0xFFE2E8F0), Offset(rx + 2f, railTop), Offset(rx + rw - 2f, railTop), 3f)
                                    // Railing posts
                                    val posts = max(2, (rw / 36f).toInt())
                                    for (i in 0..posts) {
                                        val px = rx + 4f + ((rw - 8f) / posts) * i
                                        drawLine(Color(0xFFE2E8F0), Offset(px, railTop), Offset(px, y + fH), 1.8f)
                                    }
                                    // Planter greenery ledge
                                    val pCount = max(2, (rw / 45f).toInt())
                                    for (i in 0 until pCount) {
                                        val gx = rx + 14f + i * ((rw - 28f) / max(1, pCount - 1).toFloat())
                                        drawCircle(shrubColor2, radius = 6f, center = Offset(gx.coerceIn(rx + 10f, rx + rw - 10f), railTop + 5f))
                                    }
                                }
                                else -> {
                                    // Framed recessed residential window with lintel, sill, panes & dusk wall sconce
                                    val ww = min(rw * 0.56f, 96f)
                                    val wh = fH * 0.48f
                                    val wx = rx + (rw - ww) / 2f
                                    val wy = y + fH * 0.25f

                                    // Lintel projection
                                    drawRect(color = trimColor, topLeft = Offset(wx - 6f, wy - 5f), size = Size(ww + 12f, 5f))
                                    // Window glass
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            if (dusk) listOf(Color(0xD9F59E0B), Color(0x99FDE68A))
                                            else listOf(Color(0xFF0284C7), Color(0xFFBAE6FD))
                                        ),
                                        topLeft = Offset(wx, wy),
                                        size = Size(ww, wh),
                                        cornerRadius = CornerRadius(3f, 3f)
                                    )
                                    // Mullion cross
                                    drawLine(darkAccent, Offset(wx + ww / 2f, wy), Offset(wx + ww / 2f, wy + wh), 2f)
                                    drawLine(darkAccent, Offset(wx, wy + wh * 0.52f), Offset(wx + ww, wy + wh * 0.52f), 1.8f)
                                    drawRoundRect(
                                        color = darkAccent,
                                        topLeft = Offset(wx, wy),
                                        size = Size(ww, wh),
                                        cornerRadius = CornerRadius(3f, 3f),
                                        style = Stroke(width = 2.4f)
                                    )
                                    // Sill projection
                                    drawRect(color = trimColor, topLeft = Offset(wx - 5f, wy + wh), size = Size(ww + 10f, 5f))

                                    // Warm dusk up/down wall sconce next to window
                                    if (dusk && rw > ww + 22f) {
                                        val sconceX = wx + ww + 9f
                                        val sconceY = wy + wh * 0.35f
                                        drawCircle(Color(0x40FDE68A), radius = 11f, center = Offset(sconceX, sconceY - 6f))
                                        drawCircle(Color(0x40FDE68A), radius = 11f, center = Offset(sconceX, sconceY + 8f))
                                        drawRect(Color(0xFFFDE047), topLeft = Offset(sconceX - 2f, sconceY - 4f), size = Size(4f, 9f))
                                    }
                                }
                            }
                        }

                        // Right-side elevation floor height label
                        drawIntoCanvas { canvas ->
                            val markerX = bx + maxW + 18f
                            dimPaint.color = (if (dusk) Color(0xFF93C5FD) else Color(0xFF0F172A)).toArgb()
                            dimPaint.textSize = (w * 0.017f).coerceIn(11f, 16f)
                            val lbl = if (f == 0) "GF +10'-0\"" else "F$f +${(f + 1) * 10}'-0\""
                            canvas.nativeCanvas.drawText(lbl, markerX + 10f, y + fH * 0.54f, dimPaint)
                        }
                        drawLine(
                            color = (if (dusk) Color(0x8838BDF8) else Color(0x880F172A)),
                            start = Offset(bx + maxW + 12f, y),
                            end = Offset(bx + maxW + 24f, y),
                            strokeWidth = 1.6f
                        )
                    }

                    // 6. Main Gate & compound pillars at plinth/ground level
                    val gateBlock = project.blocksForFloor(0).firstOrNull { it.type == "gate" }
                    val gateW = if (gateBlock != null) max(36f, gateBlock.w * scaleX) else maxW * 0.34f
                    val gateX = if (gateBlock != null) bx + gateBlock.x * scaleX else bx + (maxW - gateW) / 2f
                    val gateH = plinthH + fH * 0.34f
                    val gateTop = groundY - gateH
                    // Compound low boundary wall & twin pillars
                    drawRect(color = trimColor, topLeft = Offset(gateX - 10f, gateTop - 4f), size = Size(10f, gateH + 4f))
                    drawRect(color = trimColor, topLeft = Offset(gateX + gateW, gateTop - 4f), size = Size(10f, gateH + 4f))
                    drawRect(color = Color(0xFFF59E0B), topLeft = Offset(gateX - 12f, gateTop - 7f), size = Size(14f, 4f))
                    drawRect(color = Color(0xFFF59E0B), topLeft = Offset(gateX + gateW - 2f, gateTop - 7f), size = Size(14f, 4f))
                    // Wrought-iron gate frame & bars
                    drawRect(color = Color(0xFF0F172A).copy(alpha = 0.85f), topLeft = Offset(gateX, gateTop), size = Size(gateW, gateH))
                    val barCount = max(4, (gateW / 9f).toInt())
                    for (i in 1 until barCount) {
                        val barX = gateX + (gateW / barCount) * i
                        drawLine(Color(0xFFFBBF24).copy(alpha = 0.72f), Offset(barX, gateTop + 3f), Offset(barX, groundY), 1.4f)
                    }
                    drawRect(Color(0xFFFBBF24), Offset(gateX, gateTop), Size(gateW, gateH), style = Stroke(width = 1.8f))

                    // 7. Roof parapet, glass railing & Mumty Stair Tower + Overhead Water Tank
                    val topY = floorBaseY - project.floors * fH
                    val paraH = h * 0.044f
                    drawRect(
                        color = trimColor,
                        topLeft = Offset(bx - 12f, topY - paraH),
                        size = Size(maxW + 24f, paraH)
                    )
                    drawRect(
                        color = Color(0x8838BDF8),
                        topLeft = Offset(bx + 10f, topY - paraH * 0.65f),
                        size = Size(maxW - 20f, paraH * 0.44f)
                    )

                    // Staircase Mumty cabin & water tank
                    val mx = if (mumtyBlock != null) bx + mumtyBlock.x * scaleX else bx + maxW - min(maxW * 0.28f, 90f)
                    val mw = if (mumtyBlock != null) max(42f, mumtyBlock.w * scaleX) else min(maxW * 0.28f, 90f)
                    val mh = min(h * 0.11f, fH * 0.68f)
                    val mumtyTop = topY - paraH - mh
                    drawRect(color = Color(pal.wallDarkHex), topLeft = Offset(mx, mumtyTop), size = Size(mw, mh))
                    drawRect(color = trimColor, topLeft = Offset(mx - 6f, mumtyTop - 6f), size = Size(mw + 12f, 8f))
                    drawRect(color = trimColor, topLeft = Offset(mx, mumtyTop), size = Size(mw, mh), style = Stroke(width = 1.8f))
                    // Small mumty vent/glass window
                    drawRect(
                        color = if (dusk) Color(0xBBFDE68A) else Color(0xCC38BDF8),
                        topLeft = Offset(mx + mw * 0.25f, mumtyTop + mh * 0.22f),
                        size = Size(mw * 0.50f, mh * 0.40f)
                    )
                    // Overhead cylindrical water tank above mumty
                    val tankW = min(mw * 0.58f, 34f)
                    val tankH = mh * 0.42f
                    val tankX = mx + (mw - tankW) / 2f
                    val tankTop = mumtyTop - 6f - tankH
                    drawRoundRect(
                        color = Color(0xFF0F172A),
                        topLeft = Offset(tankX, tankTop),
                        size = Size(tankW, tankH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawLine(Color(0xFF475569), Offset(tankX + 2f, tankTop + tankH * 0.33f), Offset(tankX + tankW - 2f, tankTop + tankH * 0.33f), 1.4f)
                    drawLine(Color(0xFF475569), Offset(tankX + 2f, tankTop + tankH * 0.66f), Offset(tankX + tankW - 2f, tankTop + tankH * 0.66f), 1.4f)

                    // Right-side vertical dimension spine
                    val spineX = bx + maxW + 18f
                    val lineCol = if (dusk) Color(0x8838BDF8) else Color(0x880F172A)
                    drawLine(lineCol, Offset(spineX, topY - paraH), Offset(spineX, groundY), 1.6f)
                    drawLine(lineCol, Offset(spineX - 6f, groundY), Offset(spineX + 6f, groundY), 1.6f)
                    drawLine(lineCol, Offset(spineX - 6f, floorBaseY), Offset(spineX + 6f, floorBaseY), 1.6f)
                    drawLine(lineCol, Offset(spineX - 6f, topY - paraH), Offset(spineX + 6f, topY - paraH), 1.6f)
                    drawIntoCanvas { canvas ->
                        dimPaint.color = (if (dusk) Color(0xFFFDE68A) else Color(0xFF0F172A)).toArgb()
                        dimPaint.textSize = (w * 0.016f).coerceIn(10f, 15f)
                        canvas.nativeCanvas.drawText("PL +2'-6\"", spineX + 10f, floorBaseY + 4f, dimPaint)
                        canvas.nativeCanvas.drawText("GL ±0'-0\"", spineX + 10f, groundY + 4f, dimPaint)
                        canvas.nativeCanvas.drawText("PARAPET", spineX + 10f, topY - paraH + 4f, dimPaint)
                    }

                    // 8. Bottom horizontal width dimension bar
                    val dimY = groundY + curbH + h * 0.055f
                    drawLine(Color(0xFFFBBF24), Offset(bx, dimY), Offset(bx + maxW, dimY), 2f)
                    drawLine(Color(0xFFFBBF24), Offset(bx, dimY - 7f), Offset(bx, dimY + 7f), 2f)
                    drawLine(Color(0xFFFBBF24), Offset(bx + maxW, dimY - 7f), Offset(bx + maxW, dimY + 7f), 2f)
                    drawIntoCanvas { canvas ->
                        titlePaint.color = Color(0xFFFEF08A).toArgb()
                        titlePaint.textSize = (w * 0.020f).coerceIn(13f, 20f)
                        canvas.nativeCanvas.drawText(
                            "PLOT WIDTH: ${formatDimension(project.plotW, project.unit)} (${project.facing.uppercase()} FACING)",
                            bx + maxW / 2f,
                            dimY - 6f,
                            titlePaint
                        )
                    }

                    // 9. Header banner
                    drawIntoCanvas { canvas ->
                        titlePaint.color = (if (dusk) Color.White else Color(0xFF0F172A)).toArgb()
                        titlePaint.textSize = (w * 0.024f).coerceIn(16f, 26f)
                        canvas.nativeCanvas.drawText(
                            "AURA DESIGN — FRONT ELEVATION (${project.plotW.toInt()}' WIDE • G+${project.floors - 1})",
                            w / 2f,
                            h * 0.072f,
                            titlePaint
                        )
                    }
                }
            }
        }
    }
}
