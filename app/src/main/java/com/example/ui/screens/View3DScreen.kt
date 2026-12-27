package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.Palette3D
import com.example.model.StudioOfficeInfo
import com.example.ui.AuroUiState
import com.example.ui.AuroViewModel
import com.example.ui.components.ArchitecturalSymbols
import com.example.util.CadExportUtils
import com.example.util.ExportUtils
import com.example.util.FirstPersonWalkthroughRenderer
import com.example.util.WalkthroughVideoExporter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal enum class ViewMode3D(val label: String) {
    RENDERED("Rendered"),
    CUTAWAY("Cutaway Interior"),
    SKETCH("3D Sketch")
}

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class Quad3D(
    val p0: Vec3,
    val p1: Vec3,
    val p2: Vec3,
    val p3: Vec3,
    val fillArgb: Int,
    val strokeArgb: Int?,
    val depth: Float,
    val glowRadius: Float = 0f
)

private fun argbShade(argb: Int, factor: Float): Int {
    val a = android.graphics.Color.alpha(argb)
    val r = (android.graphics.Color.red(argb) * factor).toInt().coerceIn(0, 255)
    val g = (android.graphics.Color.green(argb) * factor).toInt().coerceIn(0, 255)
    val b = (android.graphics.Color.blue(argb) * factor).toInt().coerceIn(0, 255)
    return android.graphics.Color.argb(a, r, g, b)
}

private fun argbWithAlpha(argb: Int, alpha: Int): Int =
    android.graphics.Color.argb(
        alpha.coerceIn(0, 255),
        android.graphics.Color.red(argb),
        android.graphics.Color.green(argb),
        android.graphics.Color.blue(argb)
    )

@Composable
fun View3DScreen(
    uiState: AuroUiState,
    viewModel: AuroViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val project = uiState.project
    val pal = project.palette3d
    val dusk = project.dusk3d
    val scope = rememberCoroutineScope()

    val logoBitmap = remember(context) {
        runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.aura_logo) }.getOrNull()
    }

    var viewMode by remember {
        mutableStateOf(if (uiState.sketchMode3d) ViewMode3D.SKETCH else ViewMode3D.RENDERED)
    }
    var fansOn by remember { mutableStateOf(true) }

    val infiniteTransition = rememberInfiniteTransition(label = "fan_spin")
    val fanSpinDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fan_angle"
    )
    val effectiveFanRad = if (fansOn) Math.toRadians(fanSpinDeg.toDouble()).toFloat() else 0.4f

    var yaw by remember { mutableFloatStateOf(0.66f) }
    var pitch by remember { mutableFloatStateOf(0.48f) }
    var zoom by remember { mutableFloatStateOf(1.02f) }
    var focusX by remember { mutableFloatStateOf(0f) }
    var focusZ by remember { mutableFloatStateOf(0f) }
    var highlightBlockId by remember { mutableStateOf<String?>(null) }
    var showSpacingGuides by remember { mutableStateOf(false) }
    val animBuild = remember { Animatable(1f) }

    var selectedDuration by remember { mutableStateOf(WalkthroughVideoExporter.WalkthroughDuration.MIN_2) }
    var isWalkthroughPlaying by remember { mutableStateOf(false) }
    var walkthroughCaption by remember { mutableStateOf<String?>(null) }
    var isExportingVideo by remember { mutableStateOf(false) }
    var videoExportProgress by remember { mutableFloatStateOf(0f) }
    var videoExportStatus by remember { mutableStateOf("Preparing walkthrough...") }
    var exportVideoJob by remember { mutableStateOf<Job?>(null) }

    var walkthroughPose by remember { mutableStateOf<FirstPersonWalkthroughRenderer.EyePose?>(null) }

    // Smooth real-time First-Person Eye-Level Walkthrough preview (matches exported MP4!)
    LaunchedEffect(isWalkthroughPlaying, project) {
        if (!isWalkthroughPlaying) {
            walkthroughCaption = null
            walkthroughPose = null
            focusX = 0f
            focusZ = 0f
            highlightBlockId = null
            return@LaunchedEffect
        }
        showSpacingGuides = false
        val path = WalkthroughVideoExporter.buildEyeLevelPath(project)
        val startMs = System.currentTimeMillis()
        val loopMs = 28_000L
        while (isWalkthroughPlaying) {
            val t = ((System.currentTimeMillis() - startMs) % loopMs).toFloat() / loopMs.toFloat()
            val pose = WalkthroughVideoExporter.sampleEyeLevelPose(path, t)
            walkthroughPose = pose
            walkthroughCaption = pose.roomLabel
            delay(36L)
        }
    }

    val saveWalkthroughMp4Launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        if (uri != null) {
            exportVideoJob?.cancel()
            isWalkthroughPlaying = false
            isExportingVideo = true
            videoExportProgress = 0f
            videoExportStatus = "Starting ${selectedDuration.label} eye-level tour..."
            exportVideoJob = scope.launch {
                val res = WalkthroughVideoExporter.exportToUri(
                    context = context,
                    outputUri = uri,
                    project = project,
                    logo = logoBitmap,
                    duration = selectedDuration,
                    onProgress = { progress, status ->
                        videoExportProgress = progress
                        videoExportStatus = status
                    }
                )
                isExportingVideo = false
                res.onSuccess { msg -> viewModel.notifyMessage(msg) }
                    .onFailure { err ->
                        viewModel.notifyMessage("Video export failed: ${err.localizedMessage ?: "encoder unavailable"}")
                    }
            }
        }
    }

    val saveObjLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(CadExportUtils.generateSketchUpObj(project).toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Saved SketchUp 3D (.obj)! Save .mtl alongside it for full materials & lights.")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save 3D Sketch .obj file")
            }
        }
    }

    val saveMtlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(CadExportUtils.generateSketchUpMtl().toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Saved materials library (aura_design_3d_sketch.mtl) for SketchUp!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save .mtl material file")
            }
        }
    }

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
                // Row 1: View Mode + Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ViewMode3D.entries.forEach { m ->
                        FilterChip(
                            selected = viewMode == m,
                            onClick = {
                                viewMode = m
                                if (m == ViewMode3D.SKETCH && !uiState.sketchMode3d) {
                                    viewModel.toggleSketchMode3d()
                                } else if (m != ViewMode3D.SKETCH && uiState.sketchMode3d) {
                                    viewModel.toggleSketchMode3d()
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (m) {
                                        ViewMode3D.RENDERED -> Icons.Default.ViewInAr
                                        ViewMode3D.CUTAWAY -> Icons.Default.Layers
                                        ViewMode3D.SKETCH -> Icons.Default.Draw
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(m.label) },
                            modifier = Modifier.testTag("view3d_mode_${m.name.lowercase()}")
                        )
                    }

                    FilterChip(
                        selected = viewMode == ViewMode3D.CUTAWAY && pitch > 1.2f && !isWalkthroughPlaying,
                        onClick = {
                            isWalkthroughPlaying = false
                            viewMode = ViewMode3D.CUTAWAY
                            if (uiState.sketchMode3d) viewModel.toggleSketchMode3d()
                            pitch = 1.38f
                            yaw = 0f
                            zoom = 1.05f
                            focusX = 0f
                            focusZ = 0f
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Top 3D") },
                        modifier = Modifier.testTag("view3d_top_chip")
                    )

                    FilterChip(
                        selected = dusk && viewMode != ViewMode3D.SKETCH,
                        onClick = { viewModel.toggleLighting3D() },
                        leadingIcon = {
                            Icon(
                                if (dusk) Icons.Default.NightlightRound else Icons.Default.LightMode,
                                contentDescription = stringResource(R.string.cd_toggle_lighting),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (dusk) "Night LEDs" else "Daylight") },
                        modifier = Modifier.testTag("lighting_3d_chip")
                    )

                    FilterChip(
                        selected = fansOn,
                        onClick = { fansOn = !fansOn },
                        leadingIcon = {
                            Icon(Icons.Default.Air, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(if (fansOn) "Fans ON" else "Fans OFF") },
                        modifier = Modifier.testTag("fans_toggle_chip")
                    )

                    FilterChip(
                        selected = isWalkthroughPlaying,
                        onClick = { isWalkthroughPlaying = !isWalkthroughPlaying },
                        leadingIcon = {
                            Icon(
                                if (isWalkthroughPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (isWalkthroughPlaying) "Stop Tour" else "Walkthrough") },
                        modifier = Modifier.testTag("walkthrough_preview_chip")
                    )
                }

                // Row 2: Download Walkthrough MP4 + Render PNG + SketchUp .obj + .mtl + Palettes
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            saveWalkthroughMp4Launcher.launch("aura_design_walkthrough_${selectedDuration.seconds}s.mp4")
                        },
                        enabled = !isExportingVideo,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier.testTag("export_walkthrough_mp4_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (isExportingVideo) "Encoding..." else "Save ${selectedDuration.label} MP4")
                    }

                    Button(
                        onClick = {
                            val bmp = Bitmap.createBitmap(1600, 1080, Bitmap.Config.ARGB_8888)
                            val c = AndroidCanvas(bmp)
                            render3DScene(
                                canvas = c,
                                width = 1600f,
                                height = 1080f,
                                project = project,
                                viewMode = viewMode,
                                dusk = dusk,
                                yaw = yaw,
                                pitch = pitch,
                                zoom = zoom,
                                buildScaleY = 1f,
                                cutawayFloor = uiState.cutawayFloor,
                                fanAngleRad = effectiveFanRad,
                                includeFooter = true,
                                logo = logoBitmap
                            )
                            val ok = ExportUtils.share3DRenderPng(context, bmp)
                            if (!ok) viewModel.notifyMessage("Could not export rendered 3D PNG")
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("export_3d_render_png_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Render PNG")
                    }

                    OutlinedButton(
                        onClick = { saveObjLauncher.launch("aura_design_3d_sketch.obj") },
                        modifier = Modifier.testTag("save_3d_sketch_obj_button")
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save .obj")
                    }

                    OutlinedButton(
                        onClick = { saveMtlLauncher.launch("aura_design_3d_sketch.mtl") },
                        modifier = Modifier.testTag("save_3d_mtl_button")
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save .mtl")
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                animBuild.snapTo(0.05f)
                                animBuild.animateTo(
                                    1f,
                                    animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
                                )
                            }
                        },
                        modifier = Modifier.testTag("animate_build_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.cd_animate_build), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Build")
                    }

                    Palette3D.entries.forEach { p ->
                        FilterChip(
                            selected = pal == p,
                            onClick = { viewModel.setPalette3D(p) },
                            label = { Text(p.label.substringBefore(" &")) }
                        )
                    }
                }

                // Row 3: Walkthrough Duration Picker (30s / 1 min / 2 min / 3 min full spacing tour)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Tour Video:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    WalkthroughVideoExporter.WalkthroughDuration.entries.forEach { d ->
                        FilterChip(
                            selected = selectedDuration == d,
                            onClick = { selectedDuration = d },
                            enabled = !isExportingVideo,
                            label = { Text(d.label) },
                            modifier = Modifier.testTag("video_duration_${d.seconds}s_chip")
                        )
                    }
                    FilterChip(
                        selected = showSpacingGuides,
                        onClick = { showSpacingGuides = !showSpacingGuides },
                        label = { Text("Dims") },
                        modifier = Modifier.testTag("toggle_3d_dims_chip")
                    )
                }

                // Cutaway Floor Slider (available in Cutaway mode or multi-floor)
                if (project.floors > 1 || viewMode == ViewMode3D.CUTAWAY) {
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
                            value = uiState.cutawayFloor.coerceIn(0.6f, project.floors.toFloat()),
                            onValueChange = {
                                viewModel.setCutawayFloor(it)
                                if (it < project.floors - 0.1f && viewMode == ViewMode3D.RENDERED) {
                                    viewMode = ViewMode3D.CUTAWAY
                                }
                            },
                            valueRange = 0.6f..project.floors.toFloat(),
                            modifier = Modifier.weight(1f).testTag("cutaway_slider")
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f Flr", uiState.cutawayFloor),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Interactive 3D Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("model_3d_canvas")
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            yaw -= pan.x * 0.009f
                            pitch = (pitch + pan.y * 0.007f).coerceIn(0.18f, 1.38f)
                            zoom = (zoom * gestureZoom).coerceIn(0.55f, 2.6f)
                        }
                    }
            ) {
                drawIntoCanvas { canvas ->
                    val fpPose = walkthroughPose
                    if (isWalkthroughPlaying && fpPose != null) {
                        runCatching {
                            FirstPersonWalkthroughRenderer.renderFrame(
                                canvas = canvas.nativeCanvas,
                                width = size.width,
                                height = size.height,
                                project = project,
                                pose = fpPose,
                                fanAngleRad = effectiveFanRad,
                                warmLighting = true
                            )
                        }
                    } else {
                        render3DScene(
                            canvas = canvas.nativeCanvas,
                            width = size.width,
                            height = size.height,
                            project = project,
                            viewMode = viewMode,
                            dusk = dusk,
                            yaw = yaw,
                            pitch = pitch,
                            zoom = zoom,
                            buildScaleY = animBuild.value.coerceIn(0.04f, 1f),
                            cutawayFloor = uiState.cutawayFloor,
                            fanAngleRad = effectiveFanRad,
                            includeFooter = false,
                            logo = logoBitmap,
                            targetX = focusX,
                            targetZ = focusZ,
                            highlightBlockId = highlightBlockId,
                            showSpacingGuides = showSpacingGuides
                        )
                    }
                }
            }

            // Video encoding progress overlay
            if (isExportingVideo) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(12.dp)
                        .testTag("mp4_export_progress_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Encoding ${selectedDuration.label} Walkthrough (${(videoExportProgress * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = videoExportStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            TextButton(onClick = {
                                exportVideoJob?.cancel()
                                isExportingVideo = false
                                viewModel.notifyMessage("Video export cancelled")
                            }) {
                                Text("Cancel")
                            }
                        }
                        LinearProgressIndicator(
                            progress = { videoExportProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            // Hint overlay (hidden during eye-level walkthrough for clean uninterrupted view)
            if (!isWalkthroughPlaying) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                ) {
                    Text(
                        text = "${StudioOfficeInfo.NAME} • Drag orbit • Pinch zoom • Fans, LEDs & Furniture included",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * Shared 3D architectural renderer used by the interactive Compose viewport,
 * high-resolution Render PNG export, and downloadable MP4 walkthrough video encoder.
 */
internal fun render3DScene(
    canvas: AndroidCanvas,
    width: Float,
    height: Float,
    project: HouseProject,
    viewMode: ViewMode3D,
    dusk: Boolean,
    yaw: Float,
    pitch: Float,
    zoom: Float,
    buildScaleY: Float,
    cutawayFloor: Float,
    fanAngleRad: Float,
    includeFooter: Boolean,
    logo: Bitmap?,
    targetX: Float = 0f,
    targetZ: Float = 0f,
    highlightBlockId: String? = null,
    showSpacingGuides: Boolean = false
) {
    val sketch = viewMode == ViewMode3D.SKETCH
    val cutaway = viewMode == ViewMode3D.CUTAWAY
    val footerH = if (includeFooter) max(52f, height * 0.072f) else 0f
    val drawH = height - footerH

    // Background sky gradient
    val bgColors = when {
        sketch -> intArrayOf(android.graphics.Color.parseColor("#F8FAFC"), android.graphics.Color.parseColor("#E2E8F0"))
        dusk -> intArrayOf(android.graphics.Color.parseColor("#060D1F"), android.graphics.Color.parseColor("#13264B"), android.graphics.Color.parseColor("#1F3860"))
        else -> intArrayOf(android.graphics.Color.parseColor("#0EA5E9"), android.graphics.Color.parseColor("#7DD3FC"), android.graphics.Color.parseColor("#E0F2FE"))
    }
    canvas.drawRect(
        0f, 0f, width, drawH,
        Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, drawH, bgColors, null, Shader.TileMode.CLAMP)
        }
    )

    val plotW = project.plotW
    val plotL = project.plotL
    val maxDim = max(plotW, plotL)
    val floorH = 10f
    val totalH = project.floors * floorH
    val effectiveCut = if (cutaway) min(cutawayFloor, project.floors - 0.15f).coerceAtLeast(0.7f) else cutawayFloor
    val centerWorldY = (min(totalH, effectiveCut * floorH) * buildScaleY) * 0.42f

    val cosY = cos(yaw)
    val sinY = sin(yaw)
    val cosP = cos(pitch)
    val sinP = sin(pitch)
    val camDist = max(maxDim * 2.2f, totalH * 2.4f) + 26f
    val focal = min(width, drawH) * 1.15f * zoom

    fun toCam(v: Vec3): Vec3 {
        val lx = v.x - targetX
        val lz = v.z - targetZ
        val ty = (v.y * buildScaleY) - centerWorldY
        val rx = lx * cosY - lz * sinY
        val rz = lx * sinY + lz * cosY
        val ry = ty * cosP - rz * sinP
        val fz = ty * sinP + rz * cosP
        return Vec3(rx, ry, fz)
    }

    fun proj(camPt: Vec3): Pair<Float, Float> {
        val denom = max(6f, camDist + camPt.z)
        val sx = width / 2f + (camPt.x * focal) / denom
        val sy = drawH / 2f - (camPt.y * focal) / denom
        return sx to sy
    }

    val quads = mutableListOf<Quad3D>()

    fun pushFace(a: Vec3, b: Vec3, c: Vec3, d: Vec3, fillArgb: Int, strokeArgb: Int?, glowRadius: Float = 0f) {
        val ca = toCam(a); val cb = toCam(b); val cc = toCam(c); val cd = toCam(d)
        quads.add(Quad3D(ca, cb, cc, cd, fillArgb, strokeArgb, (ca.z + cb.z + cc.z + cd.z) / 4f, glowRadius))
    }

    fun addBox(
        cx: Float,
        cy: Float,
        cz: Float,
        bw: Float,
        bh: Float,
        bd: Float,
        baseArgb: Int,
        strokeArgb: Int? = android.graphics.Color.argb(55, 15, 23, 42),
        openTop: Boolean = false,
        glow: Boolean = false
    ) {
        val x0 = cx - bw / 2f; val x1 = cx + bw / 2f
        val y0 = cy - bh / 2f; val y1 = cy + bh / 2f
        val z0 = cz - bd / 2f; val z1 = cz + bd / 2f
        val v000 = Vec3(x0, y0, z0); val v100 = Vec3(x1, y0, z0); val v110 = Vec3(x1, y1, z0); val v010 = Vec3(x0, y1, z0)
        val v001 = Vec3(x0, y0, z1); val v101 = Vec3(x1, y0, z1); val v111 = Vec3(x1, y1, z1); val v011 = Vec3(x0, y1, z1)

        val topS = if (glow) 1.0f else if (dusk) 0.96f else 1.08f
        val frS = if (glow) 1.0f else if (dusk) 0.88f else 0.96f
        val rS = if (glow) 1.0f else if (dusk) 0.72f else 0.82f
        val lS = if (glow) 1.0f else if (dusk) 0.64f else 0.76f
        val bkS = if (glow) 1.0f else if (dusk) 0.58f else 0.70f
        val gr = if (glow && dusk && !sketch) 14f else 0f

        if (!openTop) pushFace(v010, v110, v111, v011, argbShade(baseArgb, topS), strokeArgb, gr)
        pushFace(v001, v101, v111, v011, argbShade(baseArgb, frS), strokeArgb, gr)
        pushFace(v100, v000, v010, v110, argbShade(baseArgb, bkS), strokeArgb)
        pushFace(v101, v100, v110, v111, argbShade(baseArgb, rS), strokeArgb)
        pushFace(v000, v001, v011, v010, argbShade(baseArgb, lS), strokeArgb)
    }

    fun addFan(cx: Float, yCeil: Float, cz: Float, bladeLen: Float) {
        val hubColor = android.graphics.Color.parseColor(if (sketch) "#64748B" else "#D97706")
        val bladeColor = android.graphics.Color.parseColor(if (sketch) "#334155" else "#5C4033")
        // Hub + downrod
        addBox(cx, yCeil - 0.55f, cz, 0.14f, 1.0f, 0.14f, android.graphics.Color.parseColor("#94A3B8"), null)
        addBox(cx, yCeil - 1.15f, cz, 0.72f, 0.24f, 0.72f, hubColor, android.graphics.Color.parseColor("#0F172A"))
        // 3 rotated blades
        val by = yCeil - 1.15f
        val hw = 0.22f
        for (i in 0 until 3) {
            val ang = fanAngleRad + (i * 2.0 * PI / 3.0).toFloat()
            val c = cos(ang); val s = sin(ang)
            fun p(lx: Float, lz: Float) = Vec3(cx + lx * c - lz * s, by, cz + lx * s + lz * c)
            pushFace(
                p(0.32f, -hw), p(0.32f + bladeLen, -hw),
                p(0.32f + bladeLen, hw), p(0.32f, hw),
                bladeColor, android.graphics.Color.argb(110, 15, 23, 42)
            )
        }
        // Subtle warm LED lamp beneath hub
        if (!sketch) {
            addBox(cx, by - 0.16f, cz, 0.42f, 0.12f, 0.42f, android.graphics.Color.parseColor("#FEF08A"), null, glow = true)
        }
    }

    // Ground plinth
    val pal = project.palette3d
    val plinthColor = when {
        sketch -> android.graphics.Color.parseColor("#F1F5F9")
        dusk -> android.graphics.Color.parseColor("#1E293B")
        else -> android.graphics.Color.parseColor("#64748B")
    }
    val edgeStroke = if (sketch) android.graphics.Color.parseColor("#0F172A") else android.graphics.Color.argb(60, 15, 23, 42)
    addBox(0f, -0.5f, 0f, plotW + 14f, 1.0f, plotL + 14f, plinthColor, edgeStroke)

    val trimCol = if (sketch) android.graphics.Color.parseColor("#CBD5E1") else pal.trimHex.toInt()
    val wallCol = if (sketch) android.graphics.Color.WHITE else pal.wallHex.toInt()
    val wallAltCol = if (sketch) android.graphics.Color.parseColor("#F1F5F9") else pal.wallDarkHex.toInt()
    val ledWarm = android.graphics.Color.parseColor("#FDE047")
    val woodCol = android.graphics.Color.parseColor("#8B5A2B")
    val woodDark = android.graphics.Color.parseColor("#4A2F1D")
    val sofaCol = android.graphics.Color.parseColor("#3B5998")
    val bedSheetCol = android.graphics.Color.parseColor("#C7DFF4")
    val pillowCol = android.graphics.Color.WHITE
    val graniteCol = android.graphics.Color.parseColor("#2B3038")
    val ceramicCol = android.graphics.Color.parseColor("#F8FAFC")
    val carBlue = android.graphics.Color.parseColor("#2563EB")
    val plantCol = android.graphics.Color.parseColor("#16A34A")

    for (f in 0 until project.floors) {
        if (f + 0.05f > effectiveCut) break
        val visH = min(floorH, (effectiveCut - f) * floorH)
        val isCutTopFloor = cutaway && (f + 1f >= effectiveCut - 0.05f)
        val yBase = f * floorH
        val yFloor = yBase + 0.5f
        val blocks = project.blocksForFloor(f)

        // Floor Slab + Warm Under-Chajja LED Strip
        addBox(0f, yBase + 0.25f, 0f, plotW + 0.8f, 0.5f, plotL + 0.8f, trimCol, edgeStroke)
        if (dusk && !sketch && f > 0) {
            addBox(0f, yBase - 0.05f, plotL / 2f + 0.45f, plotW, 0.22f, 0.16f, ledWarm, null, glow = true)
        }

        for (b in blocks) {
            val cx = b.x + b.w / 2f - plotW / 2f
            val cz = b.y + b.h / 2f - plotL / 2f
            val isOpen = b.type == "parking" || b.type == "balcony" || b.type == "ots" || b.type == "passage"

            if (b.type == "gate") {
                addBox(b.x - 0.25f - plotW / 2f, yBase + 2.4f, cz, 0.5f, 4.8f, max(0.7f, b.h), trimCol, edgeStroke)
                addBox(b.x + b.w + 0.25f - plotW / 2f, yBase + 2.4f, cz, 0.5f, 4.8f, max(0.7f, b.h), trimCol, edgeStroke)
                if (!sketch) {
                    addBox(b.x - 0.25f - plotW / 2f, yBase + 5.1f, cz, 0.4f, 0.6f, 0.4f, ledWarm, null, glow = true)
                    addBox(b.x + b.w + 0.25f - plotW / 2f, yBase + 5.1f, cz, 0.4f, 0.6f, 0.4f, ledWarm, null, glow = true)
                }
                addBox(cx, yBase + 2.0f, cz, b.w, 3.6f, 0.25f, android.graphics.Color.parseColor("#1E293B"), edgeStroke)
                continue
            }

            val bh = when (b.type) {
                "passage" -> min(visH, 0.55f)
                else -> if (isOpen) min(visH, 3.1f) else max(0.6f, visH - 0.5f)
            }
            val rColor = when {
                sketch -> if (b.type == "stair") android.graphics.Color.parseColor("#E2E8F0") else if (isOpen) android.graphics.Color.parseColor("#DBEAFE") else wallCol
                b.type == "stair" -> trimCol
                b.type == "balcony" -> argbWithAlpha(android.graphics.Color.parseColor("#38BDF8"), 135)
                b.type == "passage" -> android.graphics.Color.parseColor("#14B8A6")
                b.type == "ots" -> argbWithAlpha(android.graphics.Color.parseColor("#475569"), 100)
                b.type == "parking" -> android.graphics.Color.parseColor("#64748B")
                else -> if (f % 2 == 0) wallCol else wallAltCol
            }

            val isHighlighted = highlightBlockId != null && b.id == highlightBlockId
            val activeStroke = if (isHighlighted) android.graphics.Color.parseColor("#F59E0B") else edgeStroke
            val roomFloorColor = if (isHighlighted) android.graphics.Color.parseColor("#FEF3C7") else android.graphics.Color.parseColor("#E7E2D8")

            // Room shell (open top during Cutaway so interior furniture, ceiling fans & lights show clearly!)
            if (cutaway && !isOpen) {
                val wt = max(0.28f, b.wallThickness)
                val wH = if (isCutTopFloor) min(bh, 4.6f) else bh
                val wCy = yFloor + wH / 2f
                // Tile floor (highlighted warm ivory-gold when actively toured)
                addBox(cx, yFloor + 0.08f, cz, b.w - 0.1f, 0.16f, b.h - 0.1f, roomFloorColor, activeStroke)
                // Back, Left, Right low walls (keep front slightly cut for diorama clarity)
                addBox(cx, wCy, cz - b.h / 2f + wt / 2f, b.w, wH, wt, rColor, activeStroke)
                addBox(cx - b.w / 2f + wt / 2f, wCy, cz, wt, wH, b.h, rColor, activeStroke)
                addBox(cx + b.w / 2f - wt / 2f, wCy, cz, wt, wH, b.h, rColor, activeStroke)
                addBox(cx, yFloor + 0.65f, cz + b.h / 2f - wt / 2f, b.w, 1.3f, wt, rColor, activeStroke)
                // Subtle gold perimeter glow frame for the currently toured room
                if (isHighlighted && isCutTopFloor) {
                    val fY = yFloor + wH + 0.18f
                    addBox(cx, fY, cz - b.h / 2f + wt / 2f, b.w, 0.24f, wt + 0.14f, ledWarm, null, glow = true)
                    addBox(cx, fY, cz + b.h / 2f - wt / 2f, b.w, 0.24f, wt + 0.14f, ledWarm, null, glow = true)
                    addBox(cx - b.w / 2f + wt / 2f, fY, cz, wt + 0.14f, 0.24f, b.h, ledWarm, null, glow = true)
                    addBox(cx + b.w / 2f - wt / 2f, fY, cz, wt + 0.14f, 0.24f, b.h, ledWarm, null, glow = true)
                }
            } else {
                addBox(cx, yFloor + bh / 2f, cz, max(0.4f, b.w - 0.14f), bh, max(0.4f, b.h - 0.14f), if (isHighlighted) android.graphics.Color.parseColor("#FDE68A") else rColor, activeStroke, openTop = false)
            }

            // Hinged door & glowing window decals on Rendered/Sketch mode
            if (!cutaway && !isOpen && project.showDoorsWindows && bh > 4.5f) {
                val zFront = cz + b.h / 2f + 0.04f
                if (b.window == BlockSide.BOTTOM || (b.y + b.h >= plotL - 0.8f && b.window != BlockSide.NONE)) {
                    val ww = min(b.w * 0.56f, b.windowWidthFt)
                    val wh = min(4.2f, bh * 0.46f)
                    val wCol = if (sketch) android.graphics.Color.parseColor("#BAE6FD")
                    else if (dusk) android.graphics.Color.parseColor("#F59E0B")
                    else android.graphics.Color.parseColor("#38BDF8")
                    pushFace(
                        Vec3(cx - ww / 2f, yFloor + 2.8f, zFront),
                        Vec3(cx + ww / 2f, yFloor + 2.8f, zFront),
                        Vec3(cx + ww / 2f, yFloor + 2.8f + wh, zFront),
                        Vec3(cx - ww / 2f, yFloor + 2.8f + wh, zFront),
                        argbWithAlpha(wCol, if (dusk) 215 else 205),
                        android.graphics.Color.parseColor("#0F172A"),
                        if (dusk && !sketch) 10f else 0f
                    )
                }
                if (b.door == BlockSide.BOTTOM) {
                    val dw = min(b.w * 0.48f, b.doorWidthFt)
                    addBox(cx, yFloor + 3.4f, zFront, dw, 6.8f, 0.16f, woodCol, android.graphics.Color.parseColor("#0F172A"))
                }
            }

            // Rich 3D Furniture, Ceiling Fan & Downlights (visible in Cutaway mode & parking/balcony always!)
            if (project.showFurniture) {
                if (b.type == "parking" && b.w >= 7f && b.h >= 12f) {
                    val cw = min(5.2f, b.w * 0.55f); val cl = min(11.6f, b.h * 0.70f)
                    addBox(cx, yFloor + 1.4f, cz, cw, 1.5f, cl, carBlue, edgeStroke)
                    addBox(cx, yFloor + 2.9f, cz - cl * 0.05f, cw * 0.85f, 1.5f, cl * 0.48f, android.graphics.Color.parseColor("#93C5FD"), edgeStroke)
                    if (dusk && !sketch) {
                        addBox(cx - cw * 0.34f, yFloor + 1.6f, cz + cl / 2f + 0.05f, 0.7f, 0.35f, 0.12f, ledWarm, null, glow = true)
                        addBox(cx + cw * 0.34f, yFloor + 1.6f, cz + cl / 2f + 0.05f, 0.7f, 0.35f, 0.12f, ledWarm, null, glow = true)
                    }
                } else if (b.type == "balcony" && b.w > 4f) {
                    addBox(cx - b.w / 2f + 0.9f, yFloor + 1.4f, cz + b.h / 2f - 0.9f, 0.9f, 1.6f, 0.9f, plantCol, null)
                    addBox(cx + b.w / 2f - 0.9f, yFloor + 1.4f, cz + b.h / 2f - 0.9f, 0.9f, 1.6f, 0.9f, plantCol, null)
                } else if (cutaway && !isOpen) {
                    when (b.type) {
                        "bedroom", "master" -> {
                            val bw = min(b.w * 0.52f, 5.8f); val bl = min(b.h * 0.52f, 6.2f)
                            addBox(cx, yFloor + 0.65f, cz - 0.3f, bw, 1.2f, bl, woodDark, edgeStroke)
                            addBox(cx, yFloor + 1.4f, cz - 0.3f, bw - 0.2f, 0.5f, bl - 0.2f, bedSheetCol, edgeStroke)
                            addBox(cx - bw * 0.22f, yFloor + 1.75f, cz - bl * 0.34f, bw * 0.34f, 0.35f, 1.0f, pillowCol, edgeStroke)
                            addBox(cx + bw * 0.22f, yFloor + 1.75f, cz - bl * 0.34f, bw * 0.34f, 0.35f, 1.0f, pillowCol, edgeStroke)
                            // Nightstand lamps
                            addBox(cx - bw * 0.62f, yFloor + 1.8f, cz - bl * 0.34f, 0.5f, 0.6f, 0.5f, ledWarm, null, glow = true)
                            addBox(cx + bw * 0.62f, yFloor + 1.8f, cz - bl * 0.34f, 0.5f, 0.6f, 0.5f, ledWarm, null, glow = true)
                            // Wardrobe / Almira & Study table
                            if (b.w > 6f && b.h > 6f) {
                                addBox(cx + b.w * 0.36f, yFloor + 2.4f, cz + b.h * 0.16f, 1.5f, 4.6f, b.h * 0.36f, woodCol, edgeStroke)
                                addBox(cx - b.w * 0.36f, yFloor + 1.2f, cz + b.h * 0.22f, 1.5f, 2.3f, 2.4f, woodDark, edgeStroke)
                            }
                        }
                        "living" -> {
                            addBox(cx - b.w * 0.1f, yFloor + 0.8f, cz - b.h * 0.24f, b.w * 0.62f, 1.5f, 2.2f, sofaCol, edgeStroke)
                            addBox(cx, yFloor + 0.65f, cz + 0.6f, b.w * 0.34f, 1.1f, 2.0f, woodCol, edgeStroke)
                            addBox(cx + b.w * 0.36f, yFloor + 2.2f, cz, 0.35f, 2.2f, b.h * 0.38f, android.graphics.Color.parseColor("#0F172A"), null)
                            addBox(cx + b.w * 0.36f, yFloor + 2.4f, cz + b.h * 0.28f, 1.1f, 4.4f, 2.0f, woodCol, edgeStroke)
                        }
                        "dining" -> {
                            addBox(cx, yFloor + 2.3f, cz, b.w * 0.52f, 0.25f, b.h * 0.36f, woodCol, edgeStroke)
                            addBox(cx - b.w * 0.15f, yFloor + 1.1f, cz - b.h * 0.26f, 1.2f, 1.5f, 1.2f, sofaCol, edgeStroke)
                            addBox(cx + b.w * 0.15f, yFloor + 1.1f, cz - b.h * 0.26f, 1.2f, 1.5f, 1.2f, sofaCol, edgeStroke)
                            addBox(cx - b.w * 0.15f, yFloor + 1.1f, cz + b.h * 0.26f, 1.2f, 1.5f, 1.2f, sofaCol, edgeStroke)
                            addBox(cx + b.w * 0.15f, yFloor + 1.1f, cz + b.h * 0.26f, 1.2f, 1.5f, 1.2f, sofaCol, edgeStroke)
                        }
                        "kitchen" -> {
                            val cd = min(b.w, b.h) * 0.24f
                            addBox(cx, yFloor + 1.4f, cz - b.h / 2f + cd / 2f + 0.2f, b.w - 0.6f, 2.7f, cd, woodCol, edgeStroke)
                            addBox(cx, yFloor + 2.85f, cz - b.h / 2f + cd / 2f + 0.2f, b.w - 0.6f, 0.2f, cd + 0.1f, graniteCol, edgeStroke)
                            addBox(cx, yFloor + 5.2f, cz - b.h / 2f + cd / 2f + 0.2f, 1.8f, 0.6f, 1.2f, android.graphics.Color.parseColor("#CBD5E1"), edgeStroke)
                            addBox(cx + b.w * 0.34f, yFloor + 2.4f, cz + b.h * 0.28f, 1.6f, 4.6f, 1.6f, android.graphics.Color.parseColor("#E2E8F0"), edgeStroke)
                        }
                        "bath" -> {
                            addBox(cx + b.w * 0.25f, yFloor + 0.8f, cz - b.h * 0.22f, 1.2f, 1.4f, 1.8f, ceramicCol, edgeStroke)
                            addBox(cx - b.w * 0.24f, yFloor + 2.2f, cz, 1.2f, 0.6f, 1.4f, ceramicCol, edgeStroke)
                        }
                        "office" -> {
                            addBox(cx, yFloor + 1.3f, cz - 0.6f, b.w * 0.52f, 2.4f, 1.8f, woodCol, edgeStroke)
                            addBox(cx, yFloor + 3.0f, cz - 0.8f, 1.6f, 1.1f, 0.18f, android.graphics.Color.parseColor("#0F172A"), null)
                            addBox(cx + b.w * 0.34f, yFloor + 2.4f, cz + b.h * 0.1f, 1.2f, 4.6f, b.h * 0.38f, woodDark, edgeStroke)
                        }
                    }

                    // Spinning 3-blade ceiling fan + recessed warm LED downlights in Cutaway view
                    if (b.type in setOf("bedroom", "master", "living", "dining", "office", "shop")) {
                        val fanY = yFloor + (if (isCutTopFloor) 5.8f else floorH - 0.8f)
                        addFan(cx, fanY, cz, min(2.0f, min(b.w, b.h) * 0.24f))
                    }
                    // Corner ceiling LED glow points
                    val lOffX = b.w * 0.28f; val lOffZ = b.h * 0.28f
                    val lY = yFloor + (if (isCutTopFloor) 4.4f else floorH - 0.7f)
                    if (!sketch) {
                        addBox(cx - lOffX, lY, cz - lOffZ, 0.36f, 0.12f, 0.36f, ledWarm, null, glow = true)
                        addBox(cx + lOffX, lY, cz - lOffZ, 0.36f, 0.12f, 0.36f, ledWarm, null, glow = true)
                    }
                }
            }
        }
    }

    // Roof parapet + Mumty + Overhead Water Tank (Rendered & Sketch modes)
    if (!cutaway && effectiveCut >= project.floors - 0.05f) {
        val roofY = project.floors * floorH
        addBox(0f, roofY + 0.35f, 0f, plotW + 1.0f, 0.7f, plotL + 1.0f, trimCol, edgeStroke)
        if (dusk && !sketch) {
            addBox(0f, roofY - 0.05f, plotL / 2f + 0.55f, plotW, 0.22f, 0.18f, ledWarm, null, glow = true)
        }
        addBox(0f, roofY + 1.9f, -plotL / 2f + 0.25f, plotW, 2.5f, 0.5f, wallAltCol, edgeStroke)
        addBox(0f, roofY + 1.9f, plotL / 2f - 0.25f, plotW, 2.5f, 0.5f, wallAltCol, edgeStroke)
        val stair = project.blocksForFloor(0).firstOrNull { it.type == "stair" }
        if (stair != null) {
            val mx = stair.x + stair.w / 2f - plotW / 2f
            val mz = stair.y + stair.h / 2f - plotL / 2f
            addBox(mx, roofY + 4.0f, mz, stair.w, 6.8f, stair.h, wallAltCol, edgeStroke)
            addBox(mx, roofY + 9.1f, mz, min(stair.w * 0.5f, 3.4f), 3.4f, min(stair.h * 0.5f, 3.4f), if (sketch) android.graphics.Color.parseColor("#94A3B8") else android.graphics.Color.parseColor("#1E293B"), edgeStroke)
        }
    }

    // Painter's algorithm sort
    quads.sortByDescending { it.depth }
    val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = if (sketch) 1.5f else 1.0f }
    val glowP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val path = AndroidPath()

    for (q in quads) {
        val (x0, y0) = proj(q.p0)
        val (x1, y1) = proj(q.p1)
        val (x2, y2) = proj(q.p2)
        val (x3, y3) = proj(q.p3)
        if (q.glowRadius > 0f) {
            val cx = (x0 + x1 + x2 + x3) / 4f
            val cy = (y0 + y1 + y2 + y3) / 4f
            glowP.color = android.graphics.Color.argb(65, 253, 224, 71)
            canvas.drawCircle(cx, cy, q.glowRadius * zoom, glowP)
        }
        path.reset()
        path.moveTo(x0, y0); path.lineTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.close()
        fillP.color = q.fillArgb
        canvas.drawPath(path, fillP)
        if (q.strokeArgb != null) {
            strokeP.color = q.strokeArgb
            canvas.drawPath(path, strokeP)
        }
    }

    // Optional 3D plot dimension guides & room spacing labels (used in spacing walkthrough video & Dims toggle)
    if (showSpacingGuides) {
        val dimColor = if (sketch) android.graphics.Color.parseColor("#0F172A") else android.graphics.Color.parseColor("#FDE047")
        val dimLineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dimColor
            strokeWidth = 2.4f
            style = Paint.Style.STROKE
        }
        val tagBgP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(210, 15, 23, 42)
            style = Paint.Style.FILL
        }
        val tagBorderP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(200, 245, 158, 11)
            strokeWidth = 1.4f
            style = Paint.Style.STROKE
        }
        val tagTextP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = max(12f, min(width, drawH) * 0.021f)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        fun drawDimBar(a: Vec3, b: Vec3, label: String) {
            val ca = toCam(a); val cb = toCam(b)
            if (camDist + ca.z <= 4f || camDist + cb.z <= 4f) return
            val (ax, ay) = proj(ca); val (bx, by) = proj(cb)
            canvas.drawLine(ax, ay, bx, by, dimLineP)
            canvas.drawCircle(ax, ay, 4f, dimLineP.apply { style = Paint.Style.FILL })
            canvas.drawCircle(bx, by, 4f, dimLineP)
            dimLineP.style = Paint.Style.STROKE
            val mx = (ax + bx) / 2f; val my = (ay + by) / 2f
            val tw = tagTextP.measureText(label) + 16f
            val rect = RectF(mx - tw / 2f, my - 13f, mx + tw / 2f, my + 10f)
            canvas.drawRoundRect(rect, 7f, 7f, tagBgP)
            canvas.drawRoundRect(rect, 7f, 7f, tagBorderP)
            canvas.drawText(label, mx, my + 4f, tagTextP)
        }

        val off = 4.2f
        val yG = 0.2f
        drawDimBar(Vec3(-plotW / 2f, yG, plotL / 2f + off), Vec3(plotW / 2f, yG, plotL / 2f + off), String.format(Locale.US, "FRONT WIDTH: %.0f'-0\" (ROAD)", plotW))
        drawDimBar(Vec3(plotW / 2f + off, yG, -plotL / 2f), Vec3(plotW / 2f + off, yG, plotL / 2f), String.format(Locale.US, "LENGTH: %.0f'-0\"", plotL))
        drawDimBar(Vec3(-plotW / 2f, yG, -plotL / 2f - off), Vec3(plotW / 2f, yG, -plotL / 2f - off), String.format(Locale.US, "REAR: %.0f'-0\"", plotW))

        // In-room floating spacing labels on the top visible cutaway floor
        if (cutaway) {
            val activeFloorIdx = (effectiveCut - 0.1f).toInt().coerceIn(0, project.floors - 1)
            val floorY = activeFloorIdx * floorH + 5.1f
            val lblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = max(11f, min(width, drawH) * 0.019f)
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subLblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#FDE68A")
                textSize = max(9.5f, min(width, drawH) * 0.016f)
                textAlign = Paint.Align.CENTER
            }
            for (b in project.blocksForFloor(activeFloorIdx)) {
                if (b.type == "column" || b.type == "gate") continue
                val cx = b.x + b.w / 2f - plotW / 2f
                val cz = b.y + b.h / 2f - plotL / 2f
                val cp = toCam(Vec3(cx, floorY, cz))
                if (camDist + cp.z <= 4f) continue
                val (sx, sy) = proj(cp)
                if (sx < 10f || sx > width - 10f || sy < 10f || sy > drawH - 10f) continue
                val isActive = highlightBlockId != null && b.id == highlightBlockId
                val line1 = b.label.take(14)
                val line2 = String.format(Locale.US, "%.0f'×%.0f' (%.0f sf)", b.w, b.h, b.areaSqFt)
                val bw = max(lblP.measureText(line1), subLblP.measureText(line2)) + 16f
                val pill = RectF(sx - bw / 2f, sy - 16f, sx + bw / 2f, sy + 18f)
                val pBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isActive) android.graphics.Color.argb(235, 180, 83, 9) else android.graphics.Color.argb(192, 15, 23, 42)
                }
                val pBd = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = if (isActive) 2.2f else 1.1f
                    color = if (isActive) android.graphics.Color.parseColor("#FEF08A") else android.graphics.Color.argb(150, 148, 163, 184)
                }
                canvas.drawRoundRect(pill, 7f, 7f, pBg)
                canvas.drawRoundRect(pill, 7f, 7f, pBd)
                canvas.drawText(line1, sx, sy - 2f, lblP)
                canvas.drawText(line2, sx, sy + 12f, subLblP)
            }
        }
    }

    // Optional studio title footer with Aura design logo for Render PNG export
    if (includeFooter) {
        ArchitecturalSymbols.drawOfficeFooterStrip(canvas, project, width, height, footerH, dark = dusk, logo = logo)
    }
}
