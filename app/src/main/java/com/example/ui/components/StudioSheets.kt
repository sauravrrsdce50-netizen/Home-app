package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BLOCK_CATALOG
import com.example.model.BlockSide
import com.example.model.BlockTypeSpec
import com.example.model.COLOR_SWATCHES
import com.example.model.ColumnLayoutEngine
import com.example.model.HouseProject
import com.example.model.RoomBlock
import com.example.model.formatDimension

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlotAndBlocksSheet(
    project: HouseProject,
    onDismiss: () -> Unit,
    onSetPlotSize: (Float, Float) -> Unit,
    onSwapPlot: () -> Unit,
    onToggleUnit: () -> Unit,
    onSetFacing: (String) -> Unit,
    onSetFloors: (Int) -> Unit,
    onSetActiveFloor: (Int) -> Unit,
    onCopyGroundToCurrent: () -> Unit,
    onAddBlock: (BlockTypeSpec) -> Unit,
    onSaveJson: () -> Unit,
    onLoadJson: () -> Unit,
    onExportSketchUp: () -> Unit,
    onExportDxf: () -> Unit,
    onClearFloor: () -> Unit,
    onSetDefaultWalls: (Float, Float) -> Unit = { _, _ -> },
    onSetUniformInnerWalls: (Boolean) -> Unit = {},
    onApplyDefaultWallsToAll: () -> Unit = {},
    onSetColumnSize: (Float, Float) -> Unit = { _, _ -> },
    onAutoPlaceColumns: () -> Unit = {},
    onAddCustomColumn: () -> Unit = {},
    onUpdateCustomColumn: (String, Float, Float, Float?, Float?) -> Unit = { _, _, _, _, _ -> },
    onDeleteCustomColumn: (String) -> Unit = {},
    onUpdateOfficeInfo: (String, String) -> Unit = { _, _ -> }
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var wText by remember(project.plotW) { mutableStateOf(project.plotW.toString().removeSuffix(".0")) }
    var lText by remember(project.plotL) { mutableStateOf(project.plotL.toString().removeSuffix(".0")) }
    var outerInText by remember(project.outerWallInches) {
        mutableStateOf(String.format(java.util.Locale.US, "%.1f", project.outerWallInches).removeSuffix(".0"))
    }
    var innerInText by remember(project.innerWallInches) {
        mutableStateOf(String.format(java.util.Locale.US, "%.1f", project.innerWallInches).removeSuffix(".0"))
    }
    var colWText by remember(project.columnWidthIn) {
        mutableStateOf(String.format(java.util.Locale.US, "%.0f", project.columnWidthIn))
    }
    var colDText by remember(project.columnDepthIn) {
        mutableStateOf(String.format(java.util.Locale.US, "%.0f", project.columnDepthIn))
    }
    var officeAddrText by remember(project.officeAddress) { mutableStateOf(project.officeAddress) }
    var officeMobText by remember(project.officeMobile) { mutableStateOf(project.officeMobile) }
    val resolvedCols = remember(project) { ColumnLayoutEngine.resolve(project) }
    var editingColumn by remember { mutableStateOf<com.example.model.CustomColumn?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Plot Setup & Floor",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = wText,
                    onValueChange = {
                        wText = it
                        it.toFloatOrNull()?.let { v -> if (v >= 5f) onSetPlotSize(v, project.plotL) }
                    },
                    label = { Text("Width (${project.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("plot_width_input")
                )
                OutlinedTextField(
                    value = lText,
                    onValueChange = {
                        lText = it
                        it.toFloatOrNull()?.let { v -> if (v >= 5f) onSetPlotSize(project.plotW, v) }
                    },
                    label = { Text("Length (${project.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("plot_length_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSwapPlot,
                    modifier = Modifier.weight(1f).testTag("swap_wl_button")
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Swap W↔L")
                }
                OutlinedButton(
                    onClick = onToggleUnit,
                    modifier = Modifier.weight(1f).testTag("unit_toggle_button")
                ) {
                    Text("Unit: ${project.unit}")
                }
            }

            Text("Facing Direction", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("East", "North", "West", "South").forEach { dir ->
                    FilterChip(
                        selected = project.facing == dir,
                        onClick = { onSetFacing(dir) },
                        label = { Text(dir) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text("Total Floors", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(1 to "G", 2 to "G+1", 3 to "G+2", 4 to "G+3").forEach { (count, lbl) ->
                    FilterChip(
                        selected = project.floors == count,
                        onClick = { onSetFloors(count) },
                        label = { Text(lbl) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text("Edit Floor", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val floorLabels = listOf("Ground", "1st Flr", "2nd Flr", "3rd Flr")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (i in 0 until project.floors) {
                    FilterChip(
                        selected = project.activeFloor == i,
                        onClick = { onSetActiveFloor(i) },
                        label = { Text(floorLabels[i], maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = onCopyGroundToCurrent,
                modifier = Modifier.fillMaxWidth().testTag("copy_ground_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy Ground → Current Floor")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text(
                text = "Custom Wall Widths (Uniform Internal Walls)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Keep all internal walls same size",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = project.uniformInnerWalls,
                    onCheckedChange = onSetUniformInnerWalls,
                    modifier = Modifier.testTag("uniform_inner_walls_switch")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = outerInText,
                    onValueChange = { txt ->
                        outerInText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 2f..24f) onSetDefaultWalls(v, project.innerWallInches)
                        }
                    },
                    label = { Text("Outer Wall (in)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("default_outer_wall_input")
                )
                OutlinedTextField(
                    value = innerInText,
                    onValueChange = { txt ->
                        innerInText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 2f..18f) onSetDefaultWalls(project.outerWallInches, v)
                        }
                    },
                    label = { Text("Inner Wall (in)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("default_inner_wall_input")
                )
            }
            Text("Quick Internal Wall Size:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(4f to "4\"", 4.5f to "4.5\"", 5f to "5\"", 6f to "6\"", 9f to "9\"").forEach { (inches, lbl) ->
                    FilterChip(
                        selected = kotlin.math.abs(project.innerWallInches - inches) < 0.15f,
                        onClick = {
                            innerInText = lbl.removeSuffix("\"")
                            onSetDefaultWalls(project.outerWallInches, inches)
                        },
                        label = { Text(lbl) }
                    )
                }
            }
            OutlinedButton(
                onClick = onApplyDefaultWallsToAll,
                modifier = Modifier.fillMaxWidth().testTag("apply_walls_all_button")
            ) {
                Text("Apply Uniform Walls to All Rooms")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text(
                text = "RCC Columns — Column Marking (${resolvedCols.columns.size} Nos)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = colWText,
                    onValueChange = { txt ->
                        colWText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 6f..36f) onSetColumnSize(v, project.columnDepthIn)
                        }
                    },
                    label = { Text("Col Width (in)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("column_width_input")
                )
                OutlinedTextField(
                    value = colDText,
                    onValueChange = { txt ->
                        colDText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 6f..36f) onSetColumnSize(project.columnWidthIn, v)
                        }
                    },
                    label = { Text("Col Depth (in)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("column_depth_input")
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(9f to 9f, 9f to 12f, 9f to 15f, 12f to 12f, 12f to 15f, 12f to 18f).forEach { (cw, cd) ->
                    FilterChip(
                        selected = kotlin.math.abs(project.columnWidthIn - cw) < 0.2f && kotlin.math.abs(project.columnDepthIn - cd) < 0.2f,
                        onClick = {
                            colWText = cw.toInt().toString()
                            colDText = cd.toInt().toString()
                            onSetColumnSize(cw, cd)
                        },
                        label = { Text("${cw.toInt()}\"×${cd.toInt()}\"") }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAutoPlaceColumns,
                    modifier = Modifier.weight(1f).testTag("auto_place_columns_button")
                ) {
                    Text("Auto-Place", maxLines = 1)
                }
                Button(
                    onClick = onAddCustomColumn,
                    modifier = Modifier.weight(1f).testTag("add_column_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Col", maxLines = 1)
                }
            }
            Text(
                text = "Tip: Drag any column directly on the 2D plan when Cols is ON, or edit each column below.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                resolvedCols.columns.forEach { col ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${col.label}  (${String.format(java.util.Locale.US, "%.1f',%.1f'", col.x, col.y)}) • ${col.widthIn.toInt()}\"×${col.depthIn.toInt()}\"",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = { editingColumn = col },
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_col_${col.label.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit ${col.label}", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text("Edit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            Surface(
                                onClick = { onDeleteCustomColumn(col.id) },
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete ${col.label}", modifier = Modifier.size(16.dp).padding(2.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                "X-" to { onUpdateCustomColumn(col.id, col.x - 0.5f, col.y, null, null) },
                                "X+" to { onUpdateCustomColumn(col.id, col.x + 0.5f, col.y, null, null) },
                                "Y-" to { onUpdateCustomColumn(col.id, col.x, col.y - 0.5f, null, null) },
                                "Y+" to { onUpdateCustomColumn(col.id, col.x, col.y + 0.5f, null, null) },
                                "W-" to { onUpdateCustomColumn(col.id, col.x, col.y, col.widthIn - 1f, null) },
                                "W+" to { onUpdateCustomColumn(col.id, col.x, col.y, col.widthIn + 1f, null) },
                                "D-" to { onUpdateCustomColumn(col.id, col.x, col.y, null, col.depthIn - 1f) },
                                "D+" to { onUpdateCustomColumn(col.id, col.x, col.y, null, col.depthIn + 1f) }
                            ).forEach { (lbl, action) ->
                                Surface(
                                    onClick = action,
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(lbl, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }

            editingColumn?.let { col ->
                var cxText by remember(col.id) { mutableStateOf(String.format(java.util.Locale.US, "%.2f", col.x).trimEnd('0').trimEnd('.')) }
                var cyText by remember(col.id) { mutableStateOf(String.format(java.util.Locale.US, "%.2f", col.y).trimEnd('0').trimEnd('.')) }
                var cwText by remember(col.id) { mutableStateOf(col.widthIn.toInt().toString()) }
                var cdText by remember(col.id) { mutableStateOf(col.depthIn.toInt().toString()) }
                AlertDialog(
                    onDismissRequest = { editingColumn = null },
                    title = { Text("Edit Column ${col.label}") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = cxText,
                                    onValueChange = { cxText = it },
                                    label = { Text("X (ft)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = cyText,
                                    onValueChange = { cyText = it },
                                    label = { Text("Y (ft)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = cwText,
                                    onValueChange = { cwText = it },
                                    label = { Text("Width (in)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = cdText,
                                    onValueChange = { cdText = it },
                                    label = { Text("Depth (in)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(9f to 9f, 9f to 12f, 9f to 15f, 12f to 12f, 12f to 15f, 12f to 18f).forEach { (w, d) ->
                                    FilterChip(
                                        selected = cwText.toFloatOrNull() == w && cdText.toFloatOrNull() == d,
                                        onClick = {
                                            cwText = w.toInt().toString()
                                            cdText = d.toInt().toString()
                                        },
                                        label = { Text("${w.toInt()}×${d.toInt()}\"") }
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            val nx = cxText.toFloatOrNull() ?: col.x
                            val ny = cyText.toFloatOrNull() ?: col.y
                            val nw = cwText.toFloatOrNull() ?: col.widthIn
                            val nd = cdText.toFloatOrNull() ?: col.depthIn
                            onUpdateCustomColumn(col.id, nx, ny, nw, nd)
                            editingColumn = null
                        }) {
                            Text("Apply")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { editingColumn = null }) { Text("Cancel") }
                    }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text(
                text = "Title Block / Office Address",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            OutlinedTextField(
                value = officeAddrText,
                onValueChange = { officeAddrText = it },
                label = { Text("Studio Address") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("office_address_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = officeMobText,
                    onValueChange = { officeMobText = it },
                    label = { Text("Mobile No.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("office_mobile_input")
                )
                Button(
                    onClick = { onUpdateOfficeInfo(officeAddrText, officeMobText) },
                    modifier = Modifier.testTag("save_office_info_button")
                ) {
                    Text("Save")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text(
                text = "Tap to Add Room Block",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            // 2-column Block Catalog Grid
            BLOCK_CATALOG.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { spec ->
                        Surface(
                            onClick = {
                                onAddBlock(spec)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.weight(1f).testTag("add_block_${spec.type}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(spec.colorHex))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = spec.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${spec.defaultW.toInt()}×${spec.defaultH.toInt()} ft",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Add ${spec.label}",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text(
                text = "Project File",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSaveJson()
                    },
                    modifier = Modifier.weight(1f).testTag("save_json_button")
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save JSON")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onLoadJson()
                    },
                    modifier = Modifier.weight(1f).testTag("load_json_button")
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Load JSON")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onExportSketchUp()
                    },
                    modifier = Modifier.weight(1f).testTag("export_sketchup_button")
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("SketchUp (.obj)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onExportDxf()
                    },
                    modifier = Modifier.weight(1f).testTag("export_dxf_button")
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CAD/DWG (.dxf)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                text = "Import .obj directly into SketchUp. Open .dxf in AutoCAD or any DWG editor.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = {
                    onClearFloor()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                modifier = Modifier.fillMaxWidth().testTag("clear_floor_button")
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear Current Floor")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BlockInspectorSheet(
    project: HouseProject,
    selectedBlock: RoomBlock?,
    onDismiss: () -> Unit,
    onSelectBlock: (String) -> Unit,
    onUpdateBlock: (String, (RoomBlock, HouseProject) -> RoomBlock) -> Unit,
    onSwapWL: () -> Unit,
    onDuplicate: () -> Unit,
    onSplitV: () -> Unit,
    onSplitH: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Block Inspector",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            if (selectedBlock != null) {
                var nameText by remember(selectedBlock.id) { mutableStateOf(selectedBlock.label) }
                var xText by remember(selectedBlock.id) { mutableStateOf(selectedBlock.x.toString()) }
                var yText by remember(selectedBlock.id) { mutableStateOf(selectedBlock.y.toString()) }
                var wText by remember(selectedBlock.id) { mutableStateOf(selectedBlock.w.toString()) }
                var hText by remember(selectedBlock.id) { mutableStateOf(selectedBlock.h.toString()) }

                LaunchedEffect(selectedBlock.x, selectedBlock.y, selectedBlock.w, selectedBlock.h) {
                    xText = selectedBlock.x.toString().removeSuffix(".0")
                    yText = selectedBlock.y.toString().removeSuffix(".0")
                    wText = selectedBlock.w.toString().removeSuffix(".0")
                    hText = selectedBlock.h.toString().removeSuffix(".0")
                }

                OutlinedTextField(
                    value = nameText,
                    onValueChange = {
                        nameText = it
                        onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(label = it) }
                    },
                    label = { Text("Room / Block Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("inspector_label_input")
                )

                Text("Color Accent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    COLOR_SWATCHES.forEach { hex ->
                        val isChosen = selectedBlock.colorHex == hex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (isChosen) 3.dp else 1.dp,
                                    color = if (isChosen) Color.White else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable {
                                    onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(colorHex = hex) }
                                }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = xText,
                        onValueChange = {
                            xText = it
                            it.toFloatOrNull()?.let { v ->
                                onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(x = v) }
                            }
                        },
                        label = { Text("X (${project.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = yText,
                        onValueChange = {
                            yText = it
                            it.toFloatOrNull()?.let { v ->
                                onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(y = v) }
                            }
                        },
                        label = { Text("Y (${project.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wText,
                        onValueChange = {
                            wText = it
                            it.toFloatOrNull()?.let { v ->
                                if (v >= 0.5f) onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(w = v) }
                            }
                        },
                        label = { Text("Width (${project.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = hText,
                        onValueChange = {
                            hText = it
                            it.toFloatOrNull()?.let { v ->
                                if (v >= 0.5f) onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(h = v) }
                            }
                        },
                        label = { Text("Length (${project.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                val curWallIn = selectedBlock.wallThicknessInches
                var wallInText by remember(selectedBlock.id) {
                    mutableStateOf(String.format(java.util.Locale.US, "%.1f", curWallIn).removeSuffix(".0"))
                }
                var doorWText by remember(selectedBlock.id) {
                    mutableStateOf(String.format(java.util.Locale.US, "%.1f", selectedBlock.doorWidthFt).removeSuffix(".0"))
                }
                var winWText by remember(selectedBlock.id) {
                    mutableStateOf(String.format(java.util.Locale.US, "%.1f", selectedBlock.windowWidthFt).removeSuffix(".0"))
                }
                LaunchedEffect(selectedBlock.wallThickness) {
                    val formatted = String.format(java.util.Locale.US, "%.1f", selectedBlock.wallThicknessInches).removeSuffix(".0")
                    if (wallInText.toFloatOrNull() != selectedBlock.wallThicknessInches) wallInText = formatted
                }

                Text(
                    text = String.format(java.util.Locale.US, "Custom Wall Thickness: %.1f\" (%.2f ft)", curWallIn, selectedBlock.wallThickness),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = wallInText,
                        onValueChange = { txt ->
                            wallInText = txt
                            txt.toFloatOrNull()?.let { inches ->
                                if (inches in 0f..24f) {
                                    onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(wallThickness = inches / 12f) }
                                }
                            }
                        },
                        label = { Text("Inches") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.width(96.dp).testTag("inspector_wall_inches_input")
                    )
                    Slider(
                        value = curWallIn.coerceIn(0f, 24f),
                        onValueChange = { inches ->
                            val snapped = (kotlin.math.round(inches * 2f) / 2f)
                            onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(wallThickness = snapped / 12f) }
                        },
                        valueRange = 0f..24f,
                        modifier = Modifier.weight(1f).testTag("inspector_wall_slider")
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0f to "0\"", 4.5f to "4.5\"", 9f to "9\"", 10f to "10\"", 12f to "12\"", 15f to "15\"").forEach { (inches, lbl) ->
                        FilterChip(
                            selected = kotlin.math.abs(curWallIn - inches) < 0.25f,
                            onClick = { onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(wallThickness = inches / 12f) } },
                            label = { Text(lbl) }
                        )
                    }
                }

                var doorHText by remember(selectedBlock.id) {
                    mutableStateOf(String.format(java.util.Locale.US, "%.1f", selectedBlock.doorHeightFt).removeSuffix(".0"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = doorWText,
                        onValueChange = { txt ->
                            doorWText = txt
                            txt.toFloatOrNull()?.let { v ->
                                if (v in 1.5f..8f) onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(doorWidthFt = v) }
                            }
                        },
                        label = { Text("Door Width (ft)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("inspector_door_width_input")
                    )
                    OutlinedTextField(
                        value = doorHText,
                        onValueChange = { txt ->
                            doorHText = txt
                            txt.toFloatOrNull()?.let { v ->
                                if (v in 6.0f..8.5f) onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(doorHeightFt = v) }
                            }
                        },
                        label = { Text("Door Height (ft)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("inspector_door_height_input")
                    )
                }
                OutlinedTextField(
                    value = winWText,
                    onValueChange = { txt ->
                        winWText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 1.5f..10f) onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(windowWidthFt = v) }
                        }
                    },
                    label = { Text("Window Width (ft)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("inspector_window_width_input")
                )

                Text("Door Wall Side", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BlockSide.entries.forEach { side ->
                        FilterChip(
                            selected = selectedBlock.door == side,
                            onClick = { onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(door = side) } },
                            label = { Text(side.key.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                if (selectedBlock.door != BlockSide.NONE) {
                    Text(
                        text = "Door Position Along Wall (${(selectedBlock.doorOffsetRatio * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Slider(
                        value = selectedBlock.doorOffsetRatio.coerceIn(0.12f, 0.88f),
                        onValueChange = { r ->
                            onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(doorOffsetRatio = r) }
                        },
                        valueRange = 0.12f..0.88f,
                        modifier = Modifier.fillMaxWidth().testTag("inspector_door_offset_slider")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.12f to "Touch Start", 0.50f to "Center", 0.88f to "Touch End").forEach { (r, lbl) ->
                            FilterChip(
                                selected = kotlin.math.abs(selectedBlock.doorOffsetRatio - r) < 0.08f,
                                onClick = { onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(doorOffsetRatio = r) } },
                                label = { Text(lbl, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text("Door Type, Swing & Mirror (Open Against Wall)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("single" to "Single", "double" to "Double", "sliding" to "Sliding", "arch" to "Arch").forEach { (key, lbl) ->
                            FilterChip(
                                selected = selectedBlock.doorType.equals(key, ignoreCase = true),
                                onClick = { onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(doorType = key) } },
                                label = { Text(lbl) }
                            )
                        }
                        FilterChip(
                            selected = selectedBlock.doorSwingIn,
                            onClick = { onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(doorSwingIn = !b.doorSwingIn) } },
                            label = { Text(if (selectedBlock.doorSwingIn) "Swing In" else "Swing Out") }
                        )
                        FilterChip(
                            selected = selectedBlock.doorMirrored,
                            onClick = { onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(doorMirrored = !b.doorMirrored) } },
                            leadingIcon = { Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(if (selectedBlock.doorMirrored) "Mirrored (Wall)" else "Mirror Door") },
                            modifier = Modifier.testTag("inspector_door_mirror_chip")
                        )
                    }
                }

                if (selectedBlock.type == "stair") {
                    Text("Staircase Type (1-Way / 2-Way Dog-Legged)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("straight" to "1-Way (Straight)", "two_way" to "2-Way (Dog-Legged)").forEach { (key, lbl) ->
                            FilterChip(
                                selected = selectedBlock.stairType.equals(key, ignoreCase = true),
                                onClick = { onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(stairType = key) } },
                                label = { Text(lbl, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f).testTag("inspector_stair_$key")
                            )
                        }
                    }
                }

                Text("Window Side (Sky Blue Glazed)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BlockSide.entries.forEach { side ->
                        FilterChip(
                            selected = selectedBlock.window == side,
                            onClick = { onUpdateBlock(selectedBlock.id) { b, _ -> b.copy(window = side) } },
                            label = { Text(side.key.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSwapWL, modifier = Modifier.weight(1f).testTag("ins_swap_button")) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Swap W↔L")
                    }
                    OutlinedButton(onClick = onDuplicate, modifier = Modifier.weight(1f).testTag("ins_dup_button")) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Duplicate")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSplitV, modifier = Modifier.weight(1f).testTag("ins_split_v_button")) {
                        Icon(Icons.Default.ViewColumn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Split L/R")
                    }
                    OutlinedButton(onClick = onSplitH, modifier = Modifier.weight(1f).testTag("ins_split_h_button")) {
                        Icon(Icons.Default.ViewStream, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Split T/B")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onToggleLock, modifier = Modifier.weight(1f).testTag("ins_lock_button")) {
                        Icon(
                            if (selectedBlock.locked) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedBlock.locked) "Unlock" else "Lock")
                    }
                    Button(
                        onClick = {
                            onDelete()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.weight(1f).testTag("ins_delete_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            } else {
                Text(
                    text = "Tap any block on the 2D plan—or choose one below—to edit its label, coordinates, size, color, doors, windows, split, or duplicate.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "Blocks on Floor (${project.currentBlocks.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                project.currentBlocks.forEach { block ->
                    val isSelected = block.id == selectedBlock?.id
                    Surface(
                        onClick = { onSelectBlock(block.id) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(block.color)
                            )
                            Text(
                                text = if (block.locked) "${block.label} [L]" else block.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${formatDimension(block.w, project.unit)} × ${formatDimension(block.h, project.unit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
