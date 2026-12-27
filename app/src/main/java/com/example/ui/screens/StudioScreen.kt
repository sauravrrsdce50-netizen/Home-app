package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Grid4x4
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ReportCalculator
import com.example.model.formatDimension
import com.example.ui.AuroUiState
import com.example.ui.AuroViewModel
import com.example.ui.components.BlockInspectorSheet
import com.example.ui.components.CadPlanCanvas
import com.example.ui.components.PlotAndBlocksSheet
import com.example.util.CadExportUtils
import com.example.util.CompleteDrawingsExporter
import com.example.util.ExportUtils
import java.util.Locale

@Composable
fun StudioScreen(
    uiState: AuroUiState,
    viewModel: AuroViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val logoBitmap = remember(context) {
        runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.aura_logo) }.getOrNull()
    }
    val project = uiState.project
    var showBlocksSheet by remember { mutableStateOf(false) }
    var showInspectorSheet by remember { mutableStateOf(false) }
    var showSnapMenu by remember { mutableStateOf(false) }

    var showExportMenu by remember { mutableStateOf(false) }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportProjectJson().toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Saved aura_design_project.json")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save JSON file")
            }
        }
    }

    val saveSketchUpLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(CadExportUtils.generateSketchUpObj(project).toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Saved SketchUp 3D model (.obj). Save .mtl too for full materials!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save SketchUp .obj file")
            }
        }
    }

    val saveSketchUpMtlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(CadExportUtils.generateSketchUpMtl().toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Saved SketchUp materials (aura_design_3d_sketch.mtl)!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save .mtl materials file")
            }
        }
    }

    val saveDxfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                val report = ReportCalculator.calculate(project, uiState.structuralInputs)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(CompleteDrawingsExporter.generateCompleteDrawingSetDxf(project, report).toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Saved 7-sheet A3 layered CAD/DWG (.dxf) set with Column Marking & 4-Side Sections!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save CAD .dxf file")
            }
        }
    }

    val saveDrawingSetPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                val report = ReportCalculator.calculate(project, uiState.structuralInputs)
                val bytes = CompleteDrawingsExporter.generateCompleteDrawingSetPdf(project, report, logoBitmap)
                context.contentResolver.openOutputStream(uri)?.use { out -> out.write(bytes) }
                viewModel.notifyMessage("Saved 10-sheet PDF set (incl. Column Marking & 4-Side Sections)!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save Drawing Set PDF")
            }
        }
    }

    val loadJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (text != null) viewModel.importProjectJson(text)
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not read JSON file")
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Scrollable CAD Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { showBlocksSheet = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("open_blocks_button")
                ) {
                    Icon(Icons.Default.AddBox, contentDescription = stringResource(R.string.cd_open_blocks), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (project.lang == "hi") "+ ब्लॉक" else "+ Blocks")
                }

                Button(
                    onClick = { showInspectorSheet = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("open_inspector_button")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.cd_open_inspector), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (project.lang == "hi") "एडिट" else "Edit")
                }

                IconButton(
                    onClick = { viewModel.undo() },
                    enabled = uiState.canUndo,
                    modifier = Modifier.testTag("undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.cd_undo))
                }
                IconButton(
                    onClick = { viewModel.redo() },
                    enabled = uiState.canRedo,
                    modifier = Modifier.testTag("redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = stringResource(R.string.cd_redo))
                }

                Box {
                    FilterChip(
                        selected = project.snap > 0f,
                        onClick = { showSnapMenu = true },
                        label = {
                            val lbl = if (project.snap == 0f) "Free" else "Snap ${project.snap}'"
                            Text(lbl)
                        },
                        modifier = Modifier.testTag("snap_chip")
                    )
                    DropdownMenu(
                        expanded = showSnapMenu,
                        onDismissRequest = { showSnapMenu = false }
                    ) {
                        listOf(0.5f to "Snap 0.5 ft", 1f to "Snap 1 ft", 0.25f to "Snap 0.25 ft", 0f to "Free Snap").forEach { (v, txt) ->
                            DropdownMenuItem(
                                text = { Text(txt) },
                                onClick = {
                                    viewModel.setSnap(v)
                                    showSnapMenu = false
                                }
                            )
                        }
                    }
                }

                FilterChip(
                    selected = project.blueprint,
                    onClick = { viewModel.toggleBlueprint() },
                    leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Blueprint") },
                    modifier = Modifier.testTag("blueprint_chip")
                )

                FilterChip(
                    selected = project.showVastu,
                    onClick = { viewModel.toggleVastuGrid() },
                    leadingIcon = { Icon(Icons.Default.Grid4x4, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Vastu") },
                    modifier = Modifier.testTag("vastu_chip")
                )

                FilterChip(
                    selected = project.showFurniture,
                    onClick = { viewModel.toggleFurniture() },
                    leadingIcon = { Icon(Icons.Default.Chair, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Furniture") },
                    modifier = Modifier.testTag("furniture_chip")
                )

                FilterChip(
                    selected = project.showDoorsWindows,
                    onClick = { viewModel.toggleDoorsWindows() },
                    leadingIcon = { Icon(Icons.Default.DoorFront, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("D/W") },
                    modifier = Modifier.testTag("doors_windows_chip")
                )

                FilterChip(
                    selected = project.showColumns,
                    onClick = { viewModel.toggleShowColumns() },
                    label = { Text("Cols") },
                    modifier = Modifier.testTag("columns_overlay_chip")
                )

                IconButton(
                    onClick = { viewModel.triggerFitView() },
                    modifier = Modifier.testTag("fit_view_button")
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = stringResource(R.string.cd_fit_view))
                }

                Box {
                    IconButton(
                        onClick = { showExportMenu = true },
                        modifier = Modifier.testTag("export_plan_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.cd_export_plan))
                    }
                    DropdownMenu(
                        expanded = showExportMenu,
                        onDismissRequest = { showExportMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Share 2D Plan (PNG)") },
                            onClick = {
                                showExportMenu = false
                                val ok = ExportUtils.sharePlanPng(context, project)
                                if (!ok) viewModel.notifyMessage("Unable to export PNG")
                            },
                            modifier = Modifier.testTag("export_png_menu_item")
                        )
                        DropdownMenuItem(
                            text = { Text("Save for SketchUp (.obj)") },
                            onClick = {
                                showExportMenu = false
                                saveSketchUpLauncher.launch("aura_design_3d_sketch.obj")
                            },
                            modifier = Modifier.testTag("export_sketchup_menu_item")
                        )
                        DropdownMenuItem(
                            text = { Text("Save Materials (.mtl)") },
                            onClick = {
                                showExportMenu = false
                                saveSketchUpMtlLauncher.launch("aura_design_3d_sketch.mtl")
                            },
                            modifier = Modifier.testTag("export_sketchup_mtl_menu_item")
                        )
                        DropdownMenuItem(
                            text = { Text("Save Complete Set (10-Sheet PDF)") },
                            onClick = {
                                showExportMenu = false
                                saveDrawingSetPdfLauncher.launch("aura_design_complete_drawings.pdf")
                            },
                            modifier = Modifier.testTag("export_complete_pdf_menu_item")
                        )
                        DropdownMenuItem(
                            text = { Text("Save A3 Layered CAD/DWG (.dxf)") },
                            onClick = {
                                showExportMenu = false
                                saveDxfLauncher.launch("aura_design_a3_layered_cad.dxf")
                            },
                            modifier = Modifier.testTag("export_dxf_menu_item")
                        )
                    }
                }
            }
        }

        // Main 2D CAD Canvas with Floor Pill Overlay
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            CadPlanCanvas(
                project = project,
                selectedBlockId = uiState.selectedBlockId,
                fitTrigger = uiState.fitTrigger,
                onSelectBlock = { viewModel.selectBlock(it) },
                onBeginEdit = { viewModel.beginGestureEdit() },
                onUpdateBlock = { id, transform ->
                    viewModel.updateBlockById(id, recordUndo = false, transform = transform)
                },
                onUpdateCustomColumn = { id, x, y ->
                    viewModel.updateCustomColumn(id, x, y)
                }
            )

            // Compact Floor Indicator Badge at top-right of canvas
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                onClick = {
                    val next = (project.activeFloor + 1) % project.floors
                    viewModel.setActiveFloor(next)
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .testTag("floor_badge_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    val floorName = if (project.activeFloor == 0) "Ground" else "Floor ${project.activeFloor}"
                    Text(
                        text = "$floorName / G+${project.floors - 1}",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            // Dismissible summary banner when a plan was imported from DXF/photo
            val importBanner = uiState.lastImportBanner
            if (importBanner != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.DocumentScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = importBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.dismissImportBanner() }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Dismiss summary",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Status Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val plotInfo = String.format(
                    Locale.US,
                    "%s×%s (%.0f sq.ft / %.1f Gaj)",
                    formatDimension(project.plotW, project.unit),
                    formatDimension(project.plotL, project.unit),
                    project.plotAreaSqFt,
                    project.plotAreaGaj
                )
                Text(
                    text = plotInfo,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val sel = uiState.selectedBlock
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (sel != null) {
                        String.format(Locale.US, "%s • %.0f sq.ft", sel.label, sel.areaSqFt)
                    } else {
                        "Tap to drag / resize"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (sel != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showBlocksSheet) {
        PlotAndBlocksSheet(
            project = project,
            onDismiss = { showBlocksSheet = false },
            onSetPlotSize = viewModel::setPlotSize,
            onSwapPlot = viewModel::swapPlotDimensions,
            onToggleUnit = viewModel::toggleUnit,
            onSetFacing = viewModel::setFacing,
            onSetFloors = viewModel::setFloors,
            onSetActiveFloor = viewModel::setActiveFloor,
            onCopyGroundToCurrent = viewModel::copyGroundToCurrentFloor,
            onAddBlock = viewModel::addBlock,
            onSaveJson = { saveJsonLauncher.launch("aura_design_project.json") },
            onLoadJson = { loadJsonLauncher.launch(arrayOf("application/json", "*/*")) },
            onExportSketchUp = { saveSketchUpLauncher.launch("aura_design_3d_sketch.obj") },
            onExportDxf = { saveDxfLauncher.launch("aura_design_a3_layered_cad.dxf") },
            onClearFloor = viewModel::clearCurrentFloor,
            onSetDefaultWalls = viewModel::setDefaultWalls,
            onSetUniformInnerWalls = viewModel::setUniformInnerWalls,
            onApplyDefaultWallsToAll = viewModel::applyDefaultWallsToExisting,
            onSetColumnSize = viewModel::setColumnSize,
            onAutoPlaceColumns = viewModel::autoPlaceColumns,
            onAddCustomColumn = { viewModel.addCustomColumn() },
            onUpdateCustomColumn = { id, x, y, wIn, dIn -> viewModel.updateCustomColumn(id, x, y, wIn, dIn) },
            onDeleteCustomColumn = viewModel::deleteCustomColumn,
            onUpdateOfficeInfo = viewModel::updateOfficeInfo
        )
    }

    if (showInspectorSheet) {
        BlockInspectorSheet(
            project = project,
            selectedBlock = uiState.selectedBlock,
            onDismiss = { showInspectorSheet = false },
            onSelectBlock = viewModel::selectBlock,
            onUpdateBlock = { id, transform ->
                viewModel.updateBlockById(id, recordUndo = false, transform = transform)
            },
            onSwapWL = viewModel::swapSelectedBlockDimensions,
            onDuplicate = viewModel::duplicateSelectedBlock,
            onSplitV = viewModel::splitSelectedBlockVertical,
            onSplitH = viewModel::splitSelectedBlockHorizontal,
            onToggleLock = viewModel::toggleLockSelectedBlock,
            onDelete = viewModel::deleteSelectedBlock
        )
    }
}
