package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Palette3D
import com.example.ui.AuroUiState
import com.example.ui.AuroViewModel
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class Quad3D(
    val p0: Vec3,
    val p1: Vec3,
    val p2: Vec3,
    val p3: Vec3,
    val fill: Color,
    val stroke: Color?,
    val depth: Float
)

private fun shadeColor(color: Color, factor: Float): Color =
    Color(
        red = (color.red * factor).coerceIn(0f, 1f),
        green = (color.green * factor).coerceIn(0f, 1f),
        blue = (color.blue * factor).coerceIn(0f, 1f),
        alpha = color.alpha
    )

@Composable
fun View3DScreen(
    uiState: AuroUiState,
    viewModel: AuroViewModel,
    modifier: Modifier = Modifier
) {
    val project = uiState.project
    val pal = project.palette3d
    val dusk = project.dusk3d
    val scope = rememberCoroutineScope()

    var yaw by remember { mutableFloatStateOf(0.68f) }
    var pitch by remember { mutableFloatStateOf(0.46f) }
    var zoom by remember { mutableFloatStateOf(1.0f) }
    val animBuild = remember { Animatable(1f) }

    Column(modifier = modifier.fillMaxSize()) {
        // Controls Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                animBuild.snapTo(0.04f)
                                animBuild.animateTo(
                                    1f,
                                    animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("animate_build_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.cd_animate_build), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Animate Build")
                    }

                    FilterChip(
                        selected = dusk,
                        onClick = { viewModel.toggleLighting3D() },
                        leadingIcon = {
                            Icon(
                                if (dusk) Icons.Default.NightlightRound else Icons.Default.LightMode,
                                contentDescription = stringResource(R.string.cd_toggle_lighting),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (dusk) "Warm Dusk LED" else "Daylight") },
                        modifier = Modifier.testTag("lighting_3d_chip")
                    )

                    Palette3D.entries.forEach { p ->
                        FilterChip(
                            selected = pal == p,
                            onClick = { viewModel.setPalette3D(p) },
                            label = { Text(p.label.substringBefore(" &")) }
                        )
                    }
                }

                if (project.floors > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Cutaway:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = uiState.cutawayFloor.coerceIn(1f, project.floors.toFloat()),
                            onValueChange = { viewModel.setCutawayFloor(it) },
                            valueRange = 1f..project.floors.toFloat(),
                            modifier = Modifier.weight(1f).testTag("cutaway_slider")
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%.1f Flr", uiState.cutawayFloor),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Interactive 3D Canvas Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        if (dusk) listOf(Color(0xFF070F22), Color(0xFF132548))
                        else listOf(Color(0xFF7DD3FC), Color(0xFFE0F2FE))
                    )
                )
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("model_3d_canvas")
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            yaw -= pan.x * 0.009f
                            pitch = (pitch + pan.y * 0.007f).coerceIn(0.18f, 1.32f)
                            zoom = (zoom * gestureZoom).coerceIn(0.55f, 2.4f)
                        }
                    }
            ) {
                val plotW = project.plotW
                val plotL = project.plotL
                val maxDim = max(plotW, plotL)
                val floorH = 10f
                val totalH = project.floors * floorH
                val buildScaleY = animBuild.value.coerceIn(0.03f, 1f)
                val centerWorldY = (totalH * buildScaleY) * 0.42f

                val cosY = cos(yaw)
                val sinY = sin(yaw)
                val cosP = cos(pitch)
                val sinP = sin(pitch)
                val camDist = max(maxDim * 2.2f, totalH * 2.4f) + 28f
                val focal = min(size.width, size.height) * 1.15f * zoom

                fun toCameraSpace(v: Vec3): Vec3 {
                    val tx = v.x
                    val ty = (v.y * buildScaleY) - centerWorldY
                    val tz = v.z
                    // Rotate around Y (yaw)
                    val rx = tx * cosY - tz * sinY
                    val rz = tx * sinY + tz * cosY
                    // Rotate around X (pitch)
                    val ry = ty * cosP - rz * sinP
                    val fz = ty * sinP + rz * cosP
                    return Vec3(rx, ry, fz)
                }

                fun project(camPt: Vec3): Offset {
                    val denom = max(6f, camDist + camPt.z)
                    val sx = size.width / 2f + (camPt.x * focal) / denom
                    val sy = size.height / 2f - (camPt.y * focal) / denom
                    return Offset(sx, sy)
                }

                val quads = mutableListOf<Quad3D>()

                fun addBox(
                    cx: Float,
                    cy: Float,
                    cz: Float,
                    bw: Float,
                    bh: Float,
                    bd: Float,
                    baseColor: Color,
                    strokeColor: Color? = Color(0x350F172A),
                    frontWindow: Boolean = false,
                    frontLed: Boolean = false
                ) {
                    val x0 = cx - bw / 2f
                    val x1 = cx + bw / 2f
                    val y0 = cy - bh / 2f
                    val y1 = cy + bh / 2f
                    val z0 = cz - bd / 2f
                    val z1 = cz + bd / 2f

                    val v000 = Vec3(x0, y0, z0)
                    val v100 = Vec3(x1, y0, z0)
                    val v110 = Vec3(x1, y1, z0)
                    val v010 = Vec3(x0, y1, z0)
                    val v001 = Vec3(x0, y0, z1)
                    val v101 = Vec3(x1, y0, z1)
                    val v111 = Vec3(x1, y1, z1)
                    val v011 = Vec3(x0, y1, z1)

                    fun pushFace(a: Vec3, b: Vec3, c: Vec3, d: Vec3, shade: Float, colorOverride: Color? = null, sc: Color? = strokeColor) {
                        val ca = toCameraSpace(a)
                        val cb = toCameraSpace(b)
                        val cc = toCameraSpace(c)
                        val cd = toCameraSpace(d)
                        val avgDepth = (ca.z + cb.z + cc.z + cd.z) / 4f
                        quads.add(Quad3D(ca, cb, cc, cd, colorOverride ?: shadeColor(baseColor, shade), sc, avgDepth))
                    }

                    val topShade = if (dusk) 0.92f else 1.08f
                    val frontShade = if (dusk) 0.88f else 0.96f
                    val rightShade = if (dusk) 0.72f else 0.82f
                    val leftShade = if (dusk) 0.62f else 0.76f
                    val backShade = if (dusk) 0.56f else 0.70f

                    // Top
                    pushFace(v010, v110, v111, v011, topShade)
                    // Front (+Z)
                    pushFace(v001, v101, v111, v011, frontShade)
                    // Back (-Z)
                    pushFace(v100, v000, v010, v110, backShade)
                    // Right (+X)
                    pushFace(v101, v100, v110, v111, rightShade)
                    // Left (-X)
                    pushFace(v000, v001, v011, v010, leftShade)

                    if (frontWindow && bh > 4f && bw > 1.8f) {
                        val ww = max(1.0f, bw * 0.56f)
                        val wh = min(4.2f, bh * 0.48f)
                        val wy0 = cy - wh / 2f + 0.3f
                        val wy1 = wy0 + wh
                        val wz = z1 + 0.12f
                        val winColor = if (dusk) Color(0xFFF59E0B) else Color(0xFF38BDF8)
                        pushFace(
                            Vec3(cx - ww / 2f, wy0, wz),
                            Vec3(cx + ww / 2f, wy0, wz),
                            Vec3(cx + ww / 2f, wy1, wz),
                            Vec3(cx - ww / 2f, wy1, wz),
                            1f,
                            colorOverride = winColor.copy(alpha = if (dusk) 0.82f else 0.78f),
                            sc = Color(0xFF0F172A)
                        )
                    }

                    if (frontLed) {
                        val lz = z1 + 0.18f
                        pushFace(
                            Vec3(x0, y0 - 0.18f, lz),
                            Vec3(x1, y0 - 0.18f, lz),
                            Vec3(x1, y0 + 0.14f, lz),
                            Vec3(x0, y0 + 0.14f, lz),
                            1f,
                            colorOverride = Color(0xFFFBBF24),
                            sc = null
                        )
                    }
                }

                // Ground plinth
                addBox(
                    cx = 0f, cy = -0.5f, cz = 0f,
                    bw = plotW + 14f, bh = 1.0f, bd = plotL + 14f,
                    baseColor = if (dusk) Color(0xFF1E293B) else Color(0xFF64748B),
                    strokeColor = Color(0x400F172A)
                )

                val trimColor = Color(pal.trimHex)
                val wallColor = Color(pal.wallHex)
                val wallAltColor = Color(pal.wallDarkHex)
                val cut = uiState.cutawayFloor

                for (f in 0 until project.floors) {
                    if (f + 0.05f > cut) break
                    val visH = min(floorH, (cut - f) * floorH)
                    val yBase = f * floorH
                    val blocks = project.blocksForFloor(f)

                    // Floor Slab
                    addBox(
                        cx = 0f, cy = yBase + 0.25f, cz = 0f,
                        bw = plotW + 0.6f, bh = 0.5f, bd = plotL + 0.6f,
                        baseColor = trimColor,
                        frontLed = dusk && f > 0
                    )

                    // Rooms extruded
                    for (b in blocks) {
                        if (b.type == "gate") continue
                        val cx = b.x + b.w / 2f - plotW / 2f
                        val cz = b.y + b.h / 2f - plotL / 2f
                        val isOpen = b.type == "parking" || b.type == "balcony" || b.type == "ots" || b.type == "passage"
                        val bh = when (b.type) {
                            "passage" -> min(visH, 0.75f)
                            else -> if (isOpen) min(visH, 3.1f) else max(0.6f, visH - 0.55f)
                        }
                        val roomColor = when (b.type) {
                            "stair" -> trimColor
                            "balcony" -> Color(0x9038BDF8)
                            "passage" -> Color(0xCC14B8A6)
                            "ots" -> Color(0x66475569)
                            "parking" -> Color(0xCC64748B)
                            else -> if (f % 2 == 0) wallColor else wallAltColor
                        }
                        val isFront = b.y + b.h >= plotL - 0.8f && !isOpen
                        addBox(
                            cx = cx,
                            cy = yBase + 0.5f + bh / 2f,
                            cz = cz,
                            bw = max(0.4f, b.w - 0.14f),
                            bh = bh,
                            bd = max(0.4f, b.h - 0.14f),
                            baseColor = roomColor,
                            frontWindow = isFront && visH > 5f
                        )
                    }
                }

                // Roof parapet
                if (cut >= project.floors - 0.05f) {
                    addBox(
                        cx = 0f, cy = project.floors * floorH + 0.35f, cz = 0f,
                        bw = plotW + 1.0f, bh = 0.7f, bd = plotL + 1.0f,
                        baseColor = trimColor,
                        frontLed = dusk
                    )
                }

                // Sort back-to-front (painter's algorithm)
                quads.sortByDescending { it.depth }

                val path = Path()
                for (q in quads) {
                    val o0 = project(q.p0)
                    val o1 = project(q.p1)
                    val o2 = project(q.p2)
                    val o3 = project(q.p3)
                    path.reset()
                    path.moveTo(o0.x, o0.y)
                    path.lineTo(o1.x, o1.y)
                    path.lineTo(o2.x, o2.y)
                    path.lineTo(o3.x, o3.y)
                    path.close()
                    drawPath(path = path, color = q.fill)
                    if (q.stroke != null) {
                        drawPath(path = path, color = q.stroke, style = Stroke(width = 1.1f))
                    }
                }
            }

            // Hint Overlay
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
            ) {
                Text(
                    text = "Drag to orbit • Pinch to zoom • G+${project.floors - 1} (${project.plotW.toInt()}' × ${project.plotL.toInt()}')",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}
