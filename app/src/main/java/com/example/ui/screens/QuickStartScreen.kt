package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppTab
import com.example.model.BLOCK_CATALOG
import com.example.model.PLOT_PRESETS
import com.example.model.ReportCalculator
import com.example.model.RoomBlock
import com.example.model.StairPosition
import com.example.ui.AuroUiState
import com.example.ui.AuroViewModel
import com.example.util.CadExportUtils
import com.example.util.CadImportResult
import com.example.util.CadPlanImporter
import com.example.util.CompleteDrawingsExporter
import com.example.util.ImportedDraftPlan
import com.example.util.PhotoPlanImporter
import com.example.util.ReportExportUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CYCLE_ROOM_TYPES = listOf(
    "living", "bedroom", "master", "kitchen", "dining",
    "bath", "stair", "parking", "puja", "passage",
    "balcony", "shop", "office", "store", "ots"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickStartScreen(
    uiState: AuroUiState,
    viewModel: AuroViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val project = uiState.project
    val isHindi = project.lang == "hi"

    val logoBitmap = remember(context) {
        runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.aura_logo) }.getOrNull()
    }

    // Importer state
    var isAnalyzing by remember { mutableStateOf(false) }
    var importWarning by remember { mutableStateOf<String?>(null) }
    var draftPlan by remember { mutableStateOf<ImportedDraftPlan?>(null) }
    var editedRooms by remember { mutableStateOf<List<RoomBlock>>(emptyList()) }
    var draftWText by remember { mutableStateOf(project.plotW.toInt().toString()) }
    var draftLText by remember { mutableStateOf(project.plotL.toInt().toString()) }
    var draftFacing by remember { mutableStateOf(project.facing) }
    var draftFloors by remember { mutableIntStateOf(project.floors) }
    var importedSuccessfully by remember { mutableStateOf(false) }

    // Offline generator state
    var reqText by rememberSaveable { mutableStateOf("") }
    var stairPos by remember { mutableStateOf(StairPosition.FRONT_RIGHT) }
    var beds by rememberSaveable { mutableIntStateOf(2) }

    fun loadDraft(draft: ImportedDraftPlan) {
        draftPlan = draft
        editedRooms = draft.rooms
        draftWText = draft.plotW.toInt().toString()
        draftLText = draft.plotL.toInt().toString()
        draftFacing = project.facing
        draftFloors = project.floors
        importWarning = null
        importedSuccessfully = false
    }

    // Zero-permission Android Photo Picker for floor plan images
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isAnalyzing = true
            importWarning = null
            scope.launch {
                val targetW = draftWText.toFloatOrNull() ?: project.plotW
                val targetL = draftLText.toFloatOrNull() ?: 0f
                val result = withContext(Dispatchers.Default) {
                    PhotoPlanImporter.analyzePlanPhoto(context, uri, targetW, targetL)
                }
                isAnalyzing = false
                result.onSuccess { draft ->
                    loadDraft(draft)
                    viewModel.notifyMessage("Analyzed photo: ${draft.rooms.size} rooms detected")
                }.onFailure { err ->
                    importWarning = err.localizedMessage ?: "Could not analyze this photo."
                }
            }
        }
    }

    // SAF OpenDocument for ASCII DXF / binary DWG / Aura JSON
    val cadFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isAnalyzing = true
            importWarning = null
            scope.launch {
                val displayName = queryDisplayName(context, uri) ?: "plan.dxf"
                val result = withContext(Dispatchers.IO) {
                    CadPlanImporter.importFromUri(context, uri, displayName)
                }
                isAnalyzing = false
                when (result) {
                    is CadImportResult.DraftReady -> {
                        loadDraft(result.draft)
                        viewModel.notifyMessage("Parsed ${result.draft.rooms.size} rooms from DXF")
                    }
                    is CadImportResult.FullProjectJson -> {
                        viewModel.importProjectFromPlan(
                            newProject = result.project,
                            bannerMessage = "Loaded full project from ${result.fileName}",
                            switchToStudio = false
                        )
                        draftPlan = null
                        importedSuccessfully = true
                    }
                    is CadImportResult.BinaryDwgUnsupported -> {
                        importWarning = result.message
                    }
                    is CadImportResult.Error -> {
                        importWarning = result.message
                    }
                }
            }
        }
    }

    // Quick Deliverable Exporters right from the Hub
    val savePdfSetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                val report = ReportCalculator.calculate(project, uiState.structuralInputs)
                val bytes = CompleteDrawingsExporter.generateCompleteDrawingSetPdf(project, report, logoBitmap)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                viewModel.notifyMessage("Saved 9-sheet PDF drawing set!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save PDF drawing set")
            }
        }
    }

    val saveDxfSetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                val report = ReportCalculator.calculate(project, uiState.structuralInputs)
                val dxf = CompleteDrawingsExporter.generateCompleteDrawingSetDxf(project, report)
                context.contentResolver.openOutputStream(uri)?.use { it.write(dxf.toByteArray(Charsets.UTF_8)) }
                viewModel.notifyMessage("Saved 5-sheet CAD / DWG (.dxf) set!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save CAD .dxf file")
            }
        }
    }

    val saveObjLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                val obj = CadExportUtils.generateSketchUpObj(project)
                context.contentResolver.openOutputStream(uri)?.use { it.write(obj.toByteArray(Charsets.UTF_8)) }
                viewModel.notifyMessage("Saved SketchUp 3D (.obj) with furniture, fans & lights!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save SketchUp .obj file")
            }
        }
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            try {
                val report = ReportCalculator.calculate(project, uiState.structuralInputs)
                val bytes = ReportExportUtils.generateExcelXlsxBytes(project, report)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                viewModel.notifyMessage("Saved 4-sheet structural Excel (.xlsx)!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save Excel workbook")
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                reqText = if (reqText.isBlank()) spoken else "$reqText, $spoken"
                viewModel.notifyMessage("Voice captured")
            }
        }
    }

    val quickChips = listOf(
        "External Staircase at Front Right" to "+ External Stair (FR)",
        "Front Commercial Shop" to "+ Front Shop",
        "Car Parking Porch" to "+ Car Parking",
        "Puja Room in North-East" to "+ Puja Room (NE)",
        "OTS Ventilation Duct" to "+ OTS Duct",
        "Front Balcony" to "+ Front Balcony"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Card 1: Import Any Plan (Photo / DXF / DWG / JSON) -> Full 2D + 3D + Drawings
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.DocumentScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "नक्शा फोटो / DXF / DWG इम्पोर्ट करें" else "Import Plan (Photo / DXF / DWG)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isHindi)
                                    "किसी भी प्लान की फोटो या CAD फाइल डालें — 2D, 3D, सेक्शन, स्ट्रक्चर और वीडियो तैयार!"
                                else
                                    "Upload any plan photo or CAD (.dxf) to unlock 2D, 3D, sections, BOQ & walkthrough",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isAnalyzing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_plan_photo_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Plan Photo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = {
                                cadFileLauncher.launch(arrayOf("*/*"))
                            },
                            enabled = !isAnalyzing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_cad_file_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("DXF / DWG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (isAnalyzing) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Detecting plot walls & rooms offline...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (importWarning != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = importWarning.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("fallback_photo_import_button")
                                ) {
                                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Upload Plan Photo Instead")
                                }
                            }
                        }
                    }

                    // Draft review & editable room mapping
                    val activeDraft = draftPlan
                    if (activeDraft != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeDraft.sourceLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = activeDraft.detectedUnitNote,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { draftPlan = null }) {
                                        Icon(Icons.Default.Close, contentDescription = "Dismiss draft", modifier = Modifier.size(18.dp))
                                    }
                                }

                                activeDraft.previewBitmap?.let { bmp ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(210.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Detected room grid overlay on uploaded floor plan",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = draftWText,
                                        onValueChange = { draftWText = it },
                                        label = { Text("Plot Width (ft)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("draft_plot_w_input")
                                    )
                                    OutlinedTextField(
                                        value = draftLText,
                                        onValueChange = { draftLText = it },
                                        label = { Text("Plot Length (ft)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("draft_plot_l_input")
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf("North", "South", "East", "West").forEach { f ->
                                        FilterChip(
                                            selected = draftFacing == f,
                                            onClick = { draftFacing = f },
                                            label = { Text(f) }
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    (1..4).forEach { fl ->
                                        FilterChip(
                                            selected = draftFloors == fl,
                                            onClick = { draftFloors = fl },
                                            label = { Text(if (fl == 1) "G Only" else "G+${fl - 1}") }
                                        )
                                    }
                                }

                                Text(
                                    text = "Tap any room chip below to cycle its type:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    editedRooms.forEachIndexed { idx, room ->
                                        FilterChip(
                                            selected = true,
                                            onClick = {
                                                val curPos = CYCLE_ROOM_TYPES.indexOf(room.type).coerceAtLeast(0)
                                                val nextType = CYCLE_ROOM_TYPES[(curPos + 1) % CYCLE_ROOM_TYPES.size]
                                                val spec = BLOCK_CATALOG.firstOrNull { it.type == nextType }
                                                editedRooms = editedRooms.toMutableList().also { list ->
                                                    list[idx] = room.copy(
                                                        type = nextType,
                                                        label = spec?.label ?: nextType,
                                                        colorHex = spec?.colorHex ?: room.colorHex
                                                    )
                                                }
                                            },
                                            label = { Text(room.label) }
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        val tw = draftWText.toFloatOrNull()?.coerceIn(8f, 300f) ?: activeDraft.plotW
                                        val tl = draftLText.toFloatOrNull()?.coerceIn(8f, 300f) ?: activeDraft.plotL
                                        val built = activeDraft.toHouseProject(
                                            baseProject = project,
                                            targetW = tw,
                                            targetL = tl,
                                            facing = draftFacing,
                                            floors = draftFloors,
                                            editedRooms = editedRooms
                                        )
                                        viewModel.importProjectFromPlan(
                                            newProject = built,
                                            bannerMessage = "Imported ${editedRooms.size} rooms (${tw.toInt()}×${tl.toInt()} ft, $draftFacing) — 2D, 3D, Elevations, BOQ & Walkthrough ready!",
                                            switchToStudio = false
                                        )
                                        draftPlan = null
                                        importedSuccessfully = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("build_full_project_button")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Build Full 2D + 3D + All Drawings")
                                }
                            }
                        }
                    }

                    if (importedSuccessfully) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "All drawings, furniture, 3D walkthrough, elevations, sections & IS 456 structural tables are ready below!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Complete Deliverables Pack (Jump & Export)
                    Text(
                        text = "Complete Output Package (${project.plotW.toInt()}×${project.plotL.toInt()} ft • ${project.facing})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SuggestionChip(
                            onClick = { viewModel.selectTab(AppTab.STUDIO) },
                            icon = { Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("2D Plan & Furniture") },
                            modifier = Modifier.testTag("quick_open_2d_chip")
                        )
                        SuggestionChip(
                            onClick = { viewModel.selectTab(AppTab.VIEW_3D) },
                            icon = { Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("3D & Walkthrough MP4") },
                            modifier = Modifier.testTag("quick_open_3d_chip")
                        )
                        SuggestionChip(
                            onClick = { viewModel.selectTab(AppTab.ELEVATION) },
                            icon = { Icon(Icons.Default.HomeWork, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Elevations & Sections") },
                            modifier = Modifier.testTag("quick_open_elev_chip")
                        )
                        SuggestionChip(
                            onClick = { viewModel.selectTab(AppTab.REPORT) },
                            icon = { Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("IS 456 Beams & BOQ") },
                            modifier = Modifier.testTag("quick_open_report_chip")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { savePdfSetLauncher.launch("aura_design_complete_drawings.pdf") },
                            modifier = Modifier.weight(1f).testTag("hub_export_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("9-Sheet PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { saveDxfSetLauncher.launch("aura_design_complete_cad.dxf") },
                            modifier = Modifier.weight(1f).testTag("hub_export_dxf_button")
                        ) {
                            Icon(Icons.Default.Architecture, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CAD (.dxf)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { saveObjLauncher.launch("aura_design_3d_sketch.obj") },
                            modifier = Modifier.weight(1f).testTag("hub_export_obj_button")
                        ) {
                            Icon(Icons.Default.ViewInAr, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SketchUp .obj", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { saveExcelLauncher.launch("aura_design_structural.xlsx") },
                            modifier = Modifier.weight(1f).testTag("hub_export_xlsx_button")
                        ) {
                            Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Excel .xlsx", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Note: Binary .dwg files should be saved as ASCII .dxf in AutoCAD / DWG FastView, or imported via Plan Photo.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Card 2: Smart Offline Plan Generator (No Internet Required)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.AutoFixHigh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "ऑफलाइन स्मार्ट प्लान जनरेटर" else "Offline Smart Plan Generator",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "100% offline • No API key or internet required",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "Staircase Position",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StairPosition.entries.forEach { pos ->
                            FilterChip(
                                selected = stairPos == pos,
                                onClick = { stairPos = pos },
                                label = { Text(pos.label) }
                            )
                        }
                    }

                    Text(
                        text = "Bedrooms",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (1..4).forEach { count ->
                            FilterChip(
                                selected = beds == count,
                                onClick = { beds = count },
                                label = { Text("$count BHK") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = reqText,
                        onValueChange = { reqText = it },
                        label = { Text("Describe plot size & rooms") },
                        placeholder = {
                            Text("e.g., 25x45, external staircase at front right, front shop, car parking, puja room...")
                        },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("requirements_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickChips.forEach { (value, label) ->
                            SuggestionChip(
                                onClick = {
                                    reqText = if (reqText.isBlank()) value else "$reqText, $value"
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { viewModel.generateFromRequirements(reqText, stairPos, beds) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("generate_blocks_button")
                        ) {
                            Text("Generate Plan")
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }

                        Button(
                            onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (isHindi) "hi-IN" else "en-IN")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your house plan requirements")
                                }
                                try {
                                    voiceLauncher.launch(intent)
                                } catch (_: Exception) {
                                    viewModel.notifyMessage("Voice input is unavailable on this device")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("voice_input_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.cd_voice_input), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Voice")
                        }
                    }
                }
            }

            // Card 3: Quick Presets & Blank Canvas
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.SpaceDashboard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isHindi) "क्विक प्रीसेट (किसी भी प्लॉट रेशियो के लिए)" else "Quick Presets (Any Plot Ratio)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    PLOT_PRESETS.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { preset ->
                                Surface(
                                    onClick = { viewModel.applyPreset(preset) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("preset_${preset.width.toInt()}x${preset.length.toInt()}")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = preset.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.startBlankCanvas() },
                        modifier = Modifier.fillMaxWidth().testTag("blank_canvas_button")
                    ) {
                        Icon(Icons.Default.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start with Blank Canvas")
                    }
                }
            }
        }
    }
}

private fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
