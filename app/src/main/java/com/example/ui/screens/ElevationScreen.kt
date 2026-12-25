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
import com.example.model.Palette3D
import com.example.ui.AuroUiState
import com.example.ui.AuroViewModel
import com.example.util.ExportUtils
import kotlin.math.max
import kotlin.math.min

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
                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.cd_export_elevation), modifier = Modifier.size(16.dp))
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
                    .aspectRatio(1.66f)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .testTag("elevation_canvas")
                ) {
                    val w = size.width
                    val h = size.height

                    // Sky gradient
                    drawRect(
                        brush = Brush.verticalGradient(
                            if (dusk) listOf(Color(0xFF0B1530), Color(0xFF1E3A5F))
                            else listOf(Color(0xFF38BDF8), Color(0xFFE0F2FE))
                        )
                    )

                    // Ground & Road
                    val baseY = h * 0.87f
                    drawRect(
                        color = if (dusk) Color(0xFF1E293B) else Color(0xFF64748B),
                        topLeft = Offset(0f, baseY),
                        size = Size(w, h - baseY)
                    )
                    drawLine(
                        color = Color(0x99FBBF24),
                        start = Offset(0f, baseY + (h - baseY) / 2f),
                        end = Offset(w, baseY + (h - baseY) / 2f),
                        strokeWidth = 4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(26f, 20f), 0f)
                    )

                    val maxW = w * 0.78f
                    val bx = (w - maxW) / 2f
                    val fH = min(h * 0.22f, (h * 0.62f) / project.floors)
                    val scaleX = maxW / project.plotW
                    val trimColor = Color(pal.trimHex)

                    for (f in 0 until project.floors) {
                        val y = baseY - (f + 1) * fH
                        val wallColor = Color(if (f % 2 == 0) pal.wallHex else pal.wallDarkHex)

                        // Facade wall
                        drawRect(
                            color = wallColor,
                            topLeft = Offset(bx, y),
                            size = Size(maxW, fH)
                        )
                        drawRect(
                            color = trimColor,
                            topLeft = Offset(bx, y),
                            size = Size(maxW, fH),
                            style = Stroke(width = 2.5f)
                        )

                        // Chajja slab
                        drawRect(
                            color = trimColor,
                            topLeft = Offset(bx - 12f, y),
                            size = Size(maxW + 24f, 10f)
                        )
                        // Warm Dusk LED glow strip
                        if (dusk) {
                            drawRect(
                                color = Color(0x55FBBF24),
                                topLeft = Offset(bx - 14f, y + 8f),
                                size = Size(maxW + 28f, 12f)
                            )
                            drawRect(
                                color = Color(0xFFFBBF24),
                                topLeft = Offset(bx - 10f, y + 10f),
                                size = Size(maxW + 20f, 4f)
                            )
                        }

                        // Map front-edge rooms horizontally
                        val frontBlocks = project.blocksForFloor(f)
                            .filter { it.y + it.h >= project.plotL - 2f && it.type != "gate" }

                        for (b in frontBlocks) {
                            val rx = bx + b.x * scaleX
                            val rw = max(24f, b.w * scaleX)
                            when (b.type) {
                                "parking", "shop" -> {
                                    drawRect(
                                        color = Color(0xFF1E293B),
                                        topLeft = Offset(rx + 8f, y + 20f),
                                        size = Size(rw - 16f, fH - 20f)
                                    )
                                    drawRect(
                                        color = Color(0xFF94A3B8),
                                        topLeft = Offset(rx + 8f, y + 20f),
                                        size = Size(rw - 16f, fH - 20f),
                                        style = Stroke(width = 2f)
                                    )
                                    drawIntoCanvas { canvas ->
                                        titlePaint.color = Color(0xFFCBD5E1).toArgb()
                                        titlePaint.textSize = (rw * 0.13f).coerceIn(14f, 24f)
                                        canvas.nativeCanvas.drawText(
                                            b.label.uppercase(),
                                            rx + rw / 2f,
                                            y + fH * 0.65f,
                                            titlePaint
                                        )
                                    }
                                }
                                "stair" -> {
                                    drawRect(
                                        color = if (dusk) Color(0xFF0C4A6E) else Color(0xFF38BDF8),
                                        topLeft = Offset(rx + 10f, y + 16f),
                                        size = Size(rw - 20f, fH - 22f)
                                    )
                                    drawRect(
                                        color = Color(0xFFE2E8F0),
                                        topLeft = Offset(rx + 10f, y + 16f),
                                        size = Size(rw - 20f, fH - 22f),
                                        style = Stroke(width = 2f)
                                    )
                                    if (dusk) {
                                        drawRect(
                                            color = Color(0xFFFDE68A),
                                            topLeft = Offset(rx + rw / 2f - 3f, y + 16f),
                                            size = Size(6f, fH - 22f)
                                        )
                                    }
                                }
                                else -> {
                                    val ww = min(rw * 0.58f, 110f)
                                    drawRoundRect(
                                        color = if (dusk) Color(0xA6F59E0B) else Color(0xCC38BDF8),
                                        topLeft = Offset(rx + (rw - ww) / 2f, y + 22f),
                                        size = Size(ww, fH * 0.52f),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                    drawRoundRect(
                                        color = Color(0xFF0F172A),
                                        topLeft = Offset(rx + (rw - ww) / 2f, y + 22f),
                                        size = Size(ww, fH * 0.52f),
                                        cornerRadius = CornerRadius(4f, 4f),
                                        style = Stroke(width = 2f)
                                    )
                                }
                            }
                        }
                    }

                    // Roof parapet & glass accent
                    val topY = baseY - project.floors * fH
                    drawRect(
                        color = trimColor,
                        topLeft = Offset(bx - 12f, topY - 26f),
                        size = Size(maxW + 24f, 26f)
                    )
                    drawRect(
                        color = Color(0x7038BDF8),
                        topLeft = Offset(bx, topY - 16f),
                        size = Size(maxW, 12f)
                    )

                    // Header banner
                    drawIntoCanvas { canvas ->
                        titlePaint.color = (if (dusk) Color.White else Color(0xFF0F172A)).toArgb()
                        titlePaint.textSize = (w * 0.025f).coerceIn(18f, 28f)
                        canvas.nativeCanvas.drawText(
                            "AURO DESIGN — FRONT ELEVATION (${project.plotW.toInt()}' WIDE • G+${project.floors - 1})",
                            w / 2f,
                            h * 0.08f,
                            titlePaint
                        )
                    }
                }
            }
        }
    }
}
