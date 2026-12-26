package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.BeamDesignCheck
import com.example.model.StructuralSummary
import com.example.ui.theme.AuroAmberSoft
import com.example.ui.theme.AuroSuccess
import com.example.ui.theme.AuroSuccessSoft
import com.example.ui.theme.AuroSuccessText
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BeamScheduleAndSectionCard(
    structural: StructuralSummary,
    modifier: Modifier = Modifier
) {
    val beams = structural.beams
    if (beams.isEmpty()) return

    var selectedBeamId by remember { mutableStateOf("FB1") }
    val selectedBeam = beams.firstOrNull { it.id == selectedBeamId } ?: beams.first()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth().testTag("beam_schedule_section_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.ViewAgenda,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Beam Design Checks & Section Details",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "IS 456:2000 LSM • ${structural.concreteGrade} / ${structural.steelGrade} • τc,max = ${String.format(Locale.US, "%.1f", structural.tauCMaxMpa)} MPa",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Beam Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                beams.forEach { bm ->
                    FilterChip(
                        selected = bm.id == selectedBeam.id,
                        onClick = { selectedBeamId = bm.id },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (bm.allOk) AuroSuccess else MaterialTheme.colorScheme.primary)
                            )
                        },
                        label = { Text("${bm.id} (${bm.widthMm}×${bm.depthMm})") },
                        modifier = Modifier.testTag("beam_chip_${bm.id}")
                    )
                }
            }

            // Selected Beam Live Check Summary
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedBeam.id} — ${selectedBeam.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Size: ${selectedBeam.widthMm}×${selectedBeam.depthMm} mm (d=${selectedBeam.effDepthMm} mm) • Span: ${String.format(Locale.US, "%.1f", selectedBeam.spanFt)} ft",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selectedBeam.allOk) AuroSuccessSoft else AuroAmberSoft
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (selectedBeam.allOk) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (selectedBeam.allOk) AuroSuccessText else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = selectedBeam.statusNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedBeam.allOk) AuroSuccessText else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BeamCheckPill("Mu: ${String.format(Locale.US, "%.1f / %.1f kNm", selectedBeam.muKnM, selectedBeam.muLimKnM)}", selectedBeam.momentOk)
                        BeamCheckPill("Vu: ${String.format(Locale.US, "%.1f kN", selectedBeam.vuKn)}", selectedBeam.shearOk)
                        BeamCheckPill("τv: ${String.format(Locale.US, "%.2f / %.1f MPa", selectedBeam.tauV, selectedBeam.tauCMax)}", selectedBeam.shearOk)
                        BeamCheckPill("L/d: ${String.format(Locale.US, "%.1f ≤ %.0f", selectedBeam.actualSpanToDepth, selectedBeam.maxSpanToDepth)}", selectedBeam.deflectionOk)
                        BeamCheckPill("Ast: ${selectedBeam.astReqMm2} / ${selectedBeam.astProvMm2} mm²", selectedBeam.astProvMm2 >= selectedBeam.astReqMm2)
                    }
                }
            }

            // Interactive Longitudinal + Cross-Section Diagrams
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "REINFORCEMENT SECTION — ${selectedBeam.id} (LONGITUDINAL + SUPPORT A-A + MIDSPAN B-B)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(265.dp)
                            .testTag("beam_section_canvas")
                    ) {
                        drawBeamSectionDiagrams(selectedBeam)
                    }
                }
            }

            // Complete Horizontally Scrollable Beam Design Schedule Table
            Text(
                text = "Beam Design Schedule (Tap any row to view its section)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
            val hScroll = rememberScrollState()
            Surface(
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.horizontalScroll(hScroll)) {
                    Row(
                        modifier = Modifier
                            .background(Color(0xFF0F172A))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BeamTableCell("ID", 46.dp, header = true)
                        BeamTableCell("Size (mm)", 92.dp, header = true)
                        BeamTableCell("Span", 52.dp, header = true)
                        BeamTableCell("Mu / Mu,lim", 104.dp, header = true)
                        BeamTableCell("Vu (kN)", 62.dp, header = true)
                        BeamTableCell("τv / τc,max", 92.dp, header = true)
                        BeamTableCell("L/d", 72.dp, header = true)
                        BeamTableCell("Top Steel", 118.dp, header = true)
                        BeamTableCell("Bot Steel", 82.dp, header = true)
                        BeamTableCell("Stirrups", 128.dp, header = true)
                        BeamTableCell("Status", 66.dp, header = true)
                    }
                    beams.forEachIndexed { idx, bm ->
                        val isSel = bm.id == selectedBeam.id
                        val bg = when {
                            isSel -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            idx % 2 == 0 -> MaterialTheme.colorScheme.surface
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        }
                        Row(
                            modifier = Modifier
                                .background(bg)
                                .clickable { selectedBeamId = bm.id }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BeamTableCell(bm.id, 46.dp, bold = true, color = MaterialTheme.colorScheme.primary)
                            BeamTableCell("${bm.widthMm}×${bm.depthMm}", 92.dp, mono = true)
                            BeamTableCell(String.format(Locale.US, "%.1f'", bm.spanFt), 52.dp, mono = true)
                            BeamTableCell(String.format(Locale.US, "%.1f/%.1f", bm.muKnM, bm.muLimKnM), 104.dp, mono = true)
                            BeamTableCell(String.format(Locale.US, "%.0f", bm.vuKn), 62.dp, mono = true)
                            BeamTableCell(String.format(Locale.US, "%.2f/%.1f", bm.tauV, bm.tauCMax), 92.dp, mono = true)
                            BeamTableCell(String.format(Locale.US, "%.1f/%.0f", bm.actualSpanToDepth, bm.maxSpanToDepth), 72.dp, mono = true)
                            BeamTableCell(bm.topSteelLabel, 118.dp, mono = true)
                            BeamTableCell(bm.botSteelLabel, 82.dp, mono = true)
                            BeamTableCell(bm.stirrupLabel, 128.dp, mono = true)
                            BeamTableCell(
                                if (bm.allOk) "PASS" else "CHECK",
                                66.dp,
                                bold = true,
                                color = if (bm.allOk) AuroSuccessText else MaterialTheme.colorScheme.primary
                            )
                        }
                        if (idx < beams.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.width(930.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BeamCheckPill(text: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (ok) AuroSuccessSoft else AuroAmberSoft,
        border = BorderStroke(0.5.dp, if (ok) AuroSuccess else MaterialTheme.colorScheme.primary)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = if (ok) AuroSuccessText else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun BeamTableCell(
    text: String,
    width: Dp,
    header: Boolean = false,
    bold: Boolean = false,
    mono: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            fontWeight = if (header || bold) FontWeight.Bold else FontWeight.Normal
        ),
        color = if (header) Color.White else color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(width).padding(end = 6.dp)
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBeamSectionDiagrams(bm: BeamDesignCheck) {
    val w = size.width
    val h = size.height
    val ink = Color(0xFF0F172A)
    val concrete = Color(0xFFE2E8F0)
    val beamBg = Color(0xFFF1F5F9)
    val rebarRed = Color(0xFFDC2626)
    val extraAmber = Color(0xFFD97706)
    val stirrupBlue = Color(0xFF0284C7)

    val native = drawContext.canvas.nativeCanvas
    val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0F172A")
        textSize = (w * 0.025f).coerceIn(18f, 24f)
        textAlign = android.graphics.Paint.Align.CENTER
    }
    val smallPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#334155")
        textSize = (w * 0.022f).coerceIn(16f, 21f)
        textAlign = android.graphics.Paint.Align.CENTER
    }

    // ---- 1) LONGITUDINAL SECTION (Top Half) ----
    val padX = w * 0.045f
    val colW = (w * 0.055f).coerceIn(22f, 44f)
    val lY0 = h * 0.14f
    val lBeamH = h * 0.24f
    val lY1 = lY0 + lBeamH
    val lX0 = padX
    val lX1 = w - padX
    val innerX0 = lX0 + colW
    val innerX1 = lX1 - colW
    val clearSpan = innerX1 - innerX0

    // Support columns
    drawRect(concrete, Offset(lX0, lY0 - 12f), Size(colW, lBeamH + 28f))
    drawRect(ink, Offset(lX0, lY0 - 12f), Size(colW, lBeamH + 28f), style = Stroke(2f))
    drawRect(concrete, Offset(innerX1, lY0 - 12f), Size(colW, lBeamH + 28f))
    drawRect(ink, Offset(innerX1, lY0 - 12f), Size(colW, lBeamH + 28f), style = Stroke(2f))

    // Beam body
    drawRect(beamBg, Offset(innerX0, lY0), Size(clearSpan, lBeamH))
    drawRect(ink, Offset(innerX0, lY0), Size(clearSpan, lBeamH), style = Stroke(2.2f))

    // Stirrups: tighter at L/4 support zones, wider at midspan
    val qtr = clearSpan * 0.25f
    var sx = innerX0 + 10f
    while (sx < innerX1 - 8f) {
        drawLine(stirrupBlue, Offset(sx, lY0 + 8f), Offset(sx, lY1 - 8f), strokeWidth = 1.6f)
        val inSupport = (sx - innerX0) < qtr || (innerX1 - sx) < qtr
        sx += if (inSupport) maxOf(10f, clearSpan * 0.032f) else maxOf(18f, clearSpan * 0.06f)
    }

    // Main Top & Bottom longitudinal bars + L-bends into columns
    drawLine(rebarRed, Offset(lX0 + 10f, lY0 + 10f), Offset(lX1 - 10f, lY0 + 10f), strokeWidth = 4f)
    drawLine(rebarRed, Offset(lX0 + 10f, lY0 + 10f), Offset(lX0 + 10f, lY0 + 34f), strokeWidth = 3.5f)
    drawLine(rebarRed, Offset(lX1 - 10f, lY0 + 10f), Offset(lX1 - 10f, lY0 + 34f), strokeWidth = 3.5f)

    drawLine(rebarRed, Offset(lX0 + 10f, lY1 - 10f), Offset(lX1 - 10f, lY1 - 10f), strokeWidth = 4.5f)
    drawLine(rebarRed, Offset(lX0 + 10f, lY1 - 10f), Offset(lX0 + 10f, lY1 - 34f), strokeWidth = 3.5f)
    drawLine(rebarRed, Offset(lX1 - 10f, lY1 - 10f), Offset(lX1 - 10f, lY1 - 34f), strokeWidth = 3.5f)

    // Extra top support bars (negative moment zones)
    if (bm.topExtraBars > 0) {
        drawLine(extraAmber, Offset(lX0 + 12f, lY0 + 21f), Offset(innerX0 + clearSpan * 0.30f, lY0 + 21f), strokeWidth = 3.5f)
        drawLine(extraAmber, Offset(innerX1 - clearSpan * 0.30f, lY0 + 21f), Offset(lX1 - 12f, lY0 + 21f), strokeWidth = 3.5f)
    }

    // Section markers & labels
    native.drawText("A-A (Support)", innerX0 + clearSpan * 0.16f, lY0 - 12f, smallPaint)
    native.drawText("B-B (Midspan)", (innerX0 + innerX1) / 2f, lY0 - 12f, smallPaint)
    native.drawText(
        "L/4: @${bm.stirrupSupportMm}",
        innerX0 + qtr * 0.5f,
        lY1 + 26f,
        smallPaint
    )
    native.drawText(
        "MID: @${bm.stirrupMidMm}",
        (innerX0 + innerX1) / 2f,
        lY1 + 26f,
        smallPaint
    )
    native.drawText(
        "L/4: @${bm.stirrupSupportMm}",
        innerX1 - qtr * 0.5f,
        lY1 + 26f,
        smallPaint
    )

    // ---- 2) CROSS-SECTIONS A-A (Support) & B-B (Midspan) (Bottom Half) ----
    val secTop = h * 0.59f
    val secH = (h * 0.28f).coerceIn(62f, 160f)
    val secW = (secH * (bm.widthMm.toFloat() / bm.depthMm.toFloat())).coerceIn(secH * 0.48f, secH * 0.92f)
    val cov = (secW * 0.13f).coerceAtLeast(8f)

    fun drawCrossSection(cx: Float, title: String, showExtraTop: Boolean) {
        val x0 = cx - secW / 2f
        val y0 = secTop
        native.drawText(title, cx, y0 - 12f, textPaint.apply { isFakeBoldText = true })
        drawRect(beamBg, Offset(x0, y0), Size(secW, secH))
        drawRect(ink, Offset(x0, y0), Size(secW, secH), style = Stroke(2.4f))

        // Closed stirrup loop + 135° seismic hooks
        drawRect(stirrupBlue, Offset(x0 + cov, y0 + cov), Size(secW - cov * 2f, secH - cov * 2f), style = Stroke(2.6f))
        drawLine(stirrupBlue, Offset(x0 + cov, y0 + cov), Offset(x0 + cov + 12f, y0 + cov + 12f), strokeWidth = 2.4f)

        // Top bars (hanger + extra at support)
        val topCount = if (showExtraTop) bm.topBarCount + bm.topExtraBars else bm.topBarCount
        for (i in 0 until topCount) {
            val frac = if (topCount == 1) 0.5f else i.toFloat() / (topCount - 1)
            val bx = x0 + cov + 6f + frac * (secW - cov * 2f - 12f)
            val isExtra = showExtraTop && i >= 1 && i < topCount - 1
            drawCircle(
                color = if (isExtra) extraAmber else rebarRed,
                radius = 5.5f,
                center = Offset(bx, y0 + cov + 6f)
            )
        }

        // Bottom main bars
        for (i in 0 until bm.botBarCount) {
            val frac = if (bm.botBarCount == 1) 0.5f else i.toFloat() / (bm.botBarCount - 1)
            val bx = x0 + cov + 6f + frac * (secW - cov * 2f - 12f)
            drawCircle(
                color = rebarRed,
                radius = 6.2f,
                center = Offset(bx, y0 + secH - cov - 6f)
            )
        }

        native.drawText("${bm.widthMm}×${bm.depthMm} mm", cx, y0 + secH + 26f, smallPaint)
        native.drawText(
            if (showExtraTop) bm.topSteelLabel else bm.botSteelLabel,
            cx,
            y0 + secH + 46f,
            smallPaint
        )
    }

    drawCrossSection(w * 0.28f, "SEC A-A (SUPPORT)", showExtraTop = true)
    drawCrossSection(w * 0.72f, "SEC B-B (MIDSPAN)", showExtraTop = false)
}
