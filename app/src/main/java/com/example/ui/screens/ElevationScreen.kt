package com.example.ui.screens

import android.graphics.BitmapFactory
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ElevationViewMode
import com.example.model.HouseProject
import com.example.model.Palette3D
import com.example.model.RoomBlock
import com.example.ui.AuroUiState
import com.example.ui.AuroViewModel
import com.example.ui.components.SectionElevationRenderer
import com.example.util.ExportUtils

internal fun selectFrontElevationBlocks(project: HouseProject, floorIndex: Int): List<RoomBlock> =
    SectionElevationRenderer.selectSideBlocks(project, floorIndex, ElevationViewMode.FRONT)

@Composable
fun ElevationScreen(
    uiState: AuroUiState,
    viewModel: AuroViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val project = uiState.project
    val logoBitmap = remember(context) {
        runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.aura_logo) }.getOrNull()
    }
    val dusk = project.elevDusk
    val pal = project.elevPalette
    val activeMode = uiState.elevationViewMode

    Column(modifier = modifier.fillMaxSize()) {
        // View Mode Selector: Front, Rear, Left, Right, Section A-A, Section B-B
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ElevationViewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = activeMode == mode,
                        onClick = { viewModel.setElevationViewMode(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("elev_mode_${mode.key}")
                    )
                }
            }
        }

        // Toolbar: Lighting, Palette, Export PNG
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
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
                        val ok = ExportUtils.shareElevationPng(context, project, activeMode)
                        if (!ok) viewModel.notifyMessage("Unable to export PNG")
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

        // Centered Elevation / Section Stage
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
                    .aspectRatio(1.48f)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .testTag("elevation_canvas")
                ) {
                    drawIntoCanvas { canvas ->
                        SectionElevationRenderer.render(
                            canvas = canvas.nativeCanvas,
                            project = project,
                            mode = activeMode,
                            width = size.width,
                            height = size.height,
                            dusk = dusk,
                            includeFooter = true,
                            logo = logoBitmap
                        )
                    }
                }
            }
        }
    }
}
