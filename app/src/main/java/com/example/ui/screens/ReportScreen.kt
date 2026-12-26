package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.TableChart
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ReportCalculator
import com.example.model.StructuralInputs
import com.example.model.StructuralSummary
import com.example.model.StudioOfficeInfo
import com.example.model.formatDimension
import com.example.ui.AuroUiState
import com.example.ui.AuroViewModel
import com.example.ui.components.BeamScheduleAndSectionCard
import com.example.ui.theme.AuroAmberSoft
import com.example.ui.theme.AuroSuccess
import com.example.ui.theme.AuroSuccessSoft
import com.example.ui.theme.AuroSuccessText
import com.example.util.CompleteDrawingsExporter
import com.example.util.ReportExportUtils
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ReportScreen(
    uiState: AuroUiState,
    viewModel: AuroViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val logoBitmap = remember(context) {
        runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.aura_logo) }.getOrNull()
    }
    val project = uiState.project
    val inputs = uiState.structuralInputs
    val report = remember(project, inputs) { ReportCalculator.calculate(project, inputs) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                val bytes = ReportExportUtils.generatePdfBytes(project, report)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                viewModel.notifyMessage("Saved aura_design_report.pdf")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save PDF report")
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
                val bytes = ReportExportUtils.generateExcelXlsxBytes(project, report)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                viewModel.notifyMessage("Saved aura_design_structural.xlsx (4 sheets)")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save Excel (.xlsx) file")
            }
        }
    }

    val saveCompletePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                val bytes = CompleteDrawingsExporter.generateCompleteDrawingSetPdf(project, report, logoBitmap)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                viewModel.notifyMessage("Saved 10-sheet PDF (incl. Column Marking & 4-Side Sections) with Aura logo!")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save Complete Drawing Set PDF")
            }
        }
    }

    val saveCompleteDxfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                val dxf = CompleteDrawingsExporter.generateCompleteDrawingSetDxf(project, report)
                context.contentResolver.openOutputStream(uri)?.use { it.write(dxf.toByteArray(Charsets.UTF_8)) }
                viewModel.notifyMessage("Saved 7-sheet A3 layered CAD (.dxf) with Column Marking & 4 Sections! Open in AutoCAD / DWG FastView.")
            } catch (_: Exception) {
                viewModel.notifyMessage("Could not save Complete CAD .dxf file")
            }
        }
    }

    val onDownloadPdf = { savePdfLauncher.launch("aura_design_report.pdf") }
    val onDownloadExcel = { saveExcelLauncher.launch("aura_design_structural.xlsx") }
    val onDownloadCompletePdf = { saveCompletePdfLauncher.launch("aura_design_complete_drawings.pdf") }
    val onDownloadCompleteDxf = { saveCompleteDxfLauncher.launch("aura_design_complete_cad.dxf") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Export & Download Bar (Complete Drawing Set PDF + CAD/DWG + Report PDF + Excel)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Complete Drawing Set (Arch • Structural • Centre Line • Beams)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onDownloadCompletePdf,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_complete_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("10-Sheet PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = onDownloadCompleteDxf,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_complete_dxf_button")
                        ) {
                            Icon(Icons.Default.Architecture, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("A3 CAD (.dxf)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDownloadPdf,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Download PDF report", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("BOQ Report PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onDownloadExcel,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_excel_button")
                        ) {
                            Icon(Icons.Default.GridOn, contentDescription = "Download Excel spreadsheet", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Excel (.xlsx)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text(
                        text = "A3 Landscape layered .dxf (22 CAD layers) + Column Marking + 4-Side Sections + Aura Patna title block (${project.officeMobile}). Save as .dwg in AutoCAD / DWG FastView.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2x2 KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Plot Area",
                    value = String.format(Locale.US, "%.0f sq.ft", report.plotAreaSqFt),
                    subtitle = String.format(Locale.US, "%.1f Gaj", project.plotAreaGaj),
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Built-up (${project.floors} Flr)",
                    value = String.format(Locale.US, "%.0f sq.ft", report.builtUpSqFt),
                    subtitle = "${project.facing} Facing",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Estimated Cost",
                    value = String.format(Locale.US, "₹ %.2f L", report.totalCostLakhs),
                    subtitle = "@ ₹${project.ratePerSqft}/sq.ft",
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "RCC Columns",
                    value = "${report.rccColumns} Nos",
                    subtitle = "${report.structural.concreteGrade} • ${report.structural.steelGrade}",
                    modifier = Modifier.weight(1f)
                )
            }

            // Interactive Excel-Style Structural Sheet Card (Editable inputs + Live BOQ)
            StructuralExcelSheetCard(
                inputs = inputs,
                structural = report.structural,
                onUpdateInputs = viewModel::updateStructuralInputs,
                onResetInputs = viewModel::resetStructuralInputs,
                onDownloadPdf = onDownloadPdf,
                onDownloadExcel = onDownloadExcel
            )

            // Interactive Beam Checks, Longitudinal & Cross-Section Details + Beam Schedule
            BeamScheduleAndSectionCard(structural = report.structural)

            // IS 456:2000 Structural Design Table
            Is456StructuralTableCard(
                structural = report.structural,
                floors = project.floors
            )

            // Construction Cost Estimator
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Construction Cost Estimator (₹ Lakhs)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "Rate per Sq. Ft.", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "₹ ${project.ratePerSqft}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = project.ratePerSqft.toFloat(),
                        onValueChange = { viewModel.setCostRate((it / 50f).roundToInt() * 50) },
                        valueRange = 1100f..3200f,
                        modifier = Modifier.fillMaxWidth().testTag("cost_rate_slider")
                    )

                    Text(
                        text = "Basic: ₹1300  •  Standard: ₹1650  •  Premium: ₹2400+",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    report.costStages.forEach { stage ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${stage.name} (${stage.sharePercent}%)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = String.format(Locale.US, "₹ %.2f L", stage.costLakhs),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { stage.sharePercent / 100f },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }

            // RCC Structural & Material Takeoff
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Architecture, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "RCC Structural & Material Takeoff",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    report.materials.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = item.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = item.quantity,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (idx < report.materials.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }

            // Live Vastu Analyzer
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.GridView, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Live Vastu Analyzer",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (report.vastuChecks.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Add Kitchen, Master Bed, Puja, or Staircase blocks to inspect Vastu alignment.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        report.vastuChecks.forEach { check ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (check.isOk) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (check.isOk) AuroSuccess else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${check.label} • ${check.zone}",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            text = check.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (check.isOk) AuroSuccessSoft else AuroAmberSoft
                                    ) {
                                        Text(
                                            text = if (check.isOk) "OK" else "Review",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (check.isOk) AuroSuccessText else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Room Area Schedule
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.SquareFoot, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Room Area Schedule (Ground Floor)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (report.areaSchedule.isEmpty()) {
                        Text(
                            text = "No blocks added on Ground Floor yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        report.areaSchedule.forEachIndexed { idx, block ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(block.color)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = block.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1.3f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatDimension(block.w, project.unit)} × ${formatDimension(block.h, project.unit)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f sf", block.areaSqFt),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            if (idx < report.areaSchedule.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }

            // Studio Office Title Block Contact Card with Aura design Logo
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("studio_office_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.aura_logo),
                            contentDescription = "Aura design logo",
                            modifier = Modifier.size(56.dp).padding(3.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "${StudioOfficeInfo.NAME} • ${StudioOfficeInfo.TAGLINE}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Text(
                                text = project.officeAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Text(
                                text = "Mob: ${project.officeMobile}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StructuralExcelSheetCard(
    inputs: StructuralInputs,
    structural: StructuralSummary,
    onUpdateInputs: ((StructuralInputs) -> StructuralInputs) -> Unit,
    onResetInputs: () -> Unit,
    onDownloadPdf: () -> Unit,
    onDownloadExcel: () -> Unit
) {
    var selectedRowIdx by remember { mutableStateOf(0) }
    var sbcText by remember { mutableStateOf(inputs.sbcKnM2.toInt().toString()) }
    var llText by remember { mutableStateOf(String.format(Locale.US, "%.1f", inputs.liveLoadKnM2)) }
    var fhText by remember { mutableStateOf(String.format(Locale.US, "%.1f", inputs.floorHeightFt)) }
    var rateText by remember { mutableStateOf(inputs.steelRatePerKg.toInt().toString()) }

    LaunchedEffect(inputs.sbcKnM2, inputs.liveLoadKnM2, inputs.floorHeightFt, inputs.steelRatePerKg) {
        if (sbcText.toFloatOrNull() != inputs.sbcKnM2) sbcText = inputs.sbcKnM2.toInt().toString()
        if (llText.toFloatOrNull() != inputs.liveLoadKnM2) llText = String.format(Locale.US, "%.1f", inputs.liveLoadKnM2)
        if (fhText.toFloatOrNull() != inputs.floorHeightFt) fhText = String.format(Locale.US, "%.1f", inputs.floorHeightFt)
        if (rateText.toFloatOrNull() != inputs.steelRatePerKg) rateText = inputs.steelRatePerKg.toInt().toString()
    }

    val activeRow = structural.sheetRows.getOrNull(selectedRowIdx)
    val formulaText = if (activeRow != null) {
        "${activeRow.id} → ${activeRow.formulaNote}"
    } else {
        "=SUM(E2:E9) Concrete m³ | =SUM(G2:G9) Steel kg"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Color(0xFF15803D).copy(alpha = 0.65f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.testTag("structural_excel_sheet_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Title + Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.GridOn, contentDescription = null, tint = Color(0xFF22C55E))
                    Column {
                        Text(
                            text = "Structural Excel Sheet (Live BOQ)",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF4ADE80)
                        )
                        Text(
                            text = "Edit cells below to recalculate IS 456 sizing & steel qty",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onResetInputs,
                    modifier = Modifier.testTag("reset_excel_inputs_button")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset structural inputs")
                }
            }

            // Editable Input Cells Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = sbcText,
                    onValueChange = { txt ->
                        sbcText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 50f..500f) onUpdateInputs { it.copy(sbcKnM2 = v) }
                        }
                    },
                    label = { Text("SBC (kN/m²)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("excel_sbc_input")
                )
                OutlinedTextField(
                    value = llText,
                    onValueChange = { txt ->
                        llText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 1.5f..5f) onUpdateInputs { it.copy(liveLoadKnM2 = v) }
                        }
                    },
                    label = { Text("Live Load") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("excel_ll_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = fhText,
                    onValueChange = { txt ->
                        fhText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 8.5f..14f) onUpdateInputs { it.copy(floorHeightFt = v) }
                        }
                    },
                    label = { Text("Floor Ht (ft)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("excel_fh_input")
                )
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { txt ->
                        rateText = txt
                        txt.toFloatOrNull()?.let { v ->
                            if (v in 30f..150f) onUpdateInputs { it.copy(steelRatePerKg = v) }
                        }
                    },
                    label = { Text("Steel ₹/kg") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("excel_rate_input")
                )
            }

            Text(
                text = "Concrete Grade (IS 456 Mix) — tap to recalculate sizes, cement & rate",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Auto" to true, "M20" to false, "M25" to false, "M30" to false, "M35" to false, "M40" to false).forEach { (lbl, isAuto) ->
                    val selected = if (isAuto) inputs.autoConcreteGrade else (!inputs.autoConcreteGrade && inputs.concreteGrade == lbl)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdateInputs {
                                if (isAuto) it.copy(autoConcreteGrade = true)
                                else it.copy(autoConcreteGrade = false, concreteGrade = lbl)
                            }
                        },
                        label = { Text(lbl) },
                        modifier = Modifier.testTag("conc_grade_chip_${lbl.lowercase()}")
                    )
                }
            }

            Text(
                text = "Steel Grade (TMT Yield fy) — tap to recalculate Ast, steel kg & Ld",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Fe 415", "Fe 500", "Fe 550").forEach { sg ->
                    FilterChip(
                        selected = inputs.steelGrade == sg,
                        onClick = { onUpdateInputs { it.copy(steelGrade = sg) } },
                        label = { Text(sg) },
                        modifier = Modifier.testTag("steel_grade_chip_${sg.replace(" ", "").lowercase()}")
                    )
                }
            }

            // Live Grade Adjustment Impact Summary Strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("grade_impact_summary")
            ) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ParamChip("${structural.concreteGrade} (${structural.fckMpa} MPa)")
                    ParamChip("${structural.steelGrade} (${structural.fyMpa} MPa)")
                    ParamChip("τc,max: ${String.format(Locale.US, "%.1f", structural.tauCMaxMpa)} MPa")
                    ParamChip("Ld: ${structural.developmentLength}")
                    ParamChip("Conc: ₹${structural.concreteRatePerM3}/m³")
                    ParamChip("Cement: ${structural.cementBagsForRcc} bags")
                    ParamChip("Col Asc: ${String.format(Locale.US, "%.2f", structural.columnAscPct)}%")
                    ParamChip(
                        String.format(
                            Locale.US,
                            "RCC Cost: ₹%.2f L",
                            (structural.totalConcreteCostRs + structural.totalSteelCostRs) / 100_000f
                        )
                    )
                }
            }

            // Formula Bar (fx)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Functions,
                        contentDescription = null,
                        tint = Color(0xFF4ADE80),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = formulaText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Excel-Style Grid (Column letters A..G + Row numbers 1..10)
            val hScroll = rememberScrollState()
            val borderColor = MaterialTheme.colorScheme.outline
            val excelHeaderBg = Color(0xFF14532D)
            val colWidths = listOf(30.dp, 46.dp, 134.dp, 46.dp, 138.dp, 86.dp, 82.dp, 92.dp, 108.dp)
            val totalWidth = colWidths.fold(0.dp) { acc, w -> acc + w }

            Surface(
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, borderColor),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.horizontalScroll(hScroll)) {
                    // Column letter row (#, A, B, C, D, E, F, G, H)
                    Row(
                        modifier = Modifier
                            .background(Color(0xFF0F2F1F))
                            .border(0.5.dp, borderColor)
                    ) {
                        val letters = listOf("#", "A", "B", "C", "D", "E", "F", "G", "H")
                        letters.forEachIndexed { idx, letter ->
                            ExcelCell(
                                text = letter,
                                width = colWidths[idx],
                                bold = true,
                                align = TextAlign.Center,
                                textColor = Color(0xFF86EFAC),
                                borderColor = borderColor
                            )
                        }
                    }

                    // Row 1: Column titles
                    Row(modifier = Modifier.background(excelHeaderBg)) {
                        val heads = listOf("1", "ID", "Element", "Nos", "Dimensions (mm/m)", "Conc (m³)", "kg/m³", "Steel (kg)", "Cost (₹)")
                        heads.forEachIndexed { idx, title ->
                            ExcelCell(
                                text = title,
                                width = colWidths[idx],
                                bold = true,
                                align = if (idx >= 3 && idx != 4) TextAlign.End else TextAlign.Start,
                                textColor = Color.White,
                                borderColor = borderColor
                            )
                        }
                    }

                    // Data rows 2..N
                    structural.sheetRows.forEachIndexed { idx, r ->
                        val isSelected = idx == selectedRowIdx
                        val bg = when {
                            isSelected -> Color(0xFF14532D).copy(alpha = 0.35f)
                            idx % 2 == 0 -> MaterialTheme.colorScheme.surface
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        }
                        Row(
                            modifier = Modifier
                                .background(bg)
                                .clickable { selectedRowIdx = idx }
                        ) {
                            ExcelCell("${idx + 2}", colWidths[0], align = TextAlign.Center, textColor = MaterialTheme.colorScheme.onSurfaceVariant, borderColor = borderColor)
                            ExcelCell(r.id, colWidths[1], bold = true, textColor = MaterialTheme.colorScheme.primary, borderColor = borderColor)
                            ExcelCell(r.element, colWidths[2], borderColor = borderColor)
                            ExcelCell(r.count.toString(), colWidths[3], align = TextAlign.End, mono = true, borderColor = borderColor)
                            ExcelCell(r.dimensionLabel, colWidths[4], mono = true, borderColor = borderColor)
                            ExcelCell(String.format(Locale.US, "%.2f", r.concreteM3), colWidths[5], align = TextAlign.End, mono = true, borderColor = borderColor)
                            ExcelCell(String.format(Locale.US, "%.0f", r.steelKgPerM3), colWidths[6], align = TextAlign.End, mono = true, borderColor = borderColor)
                            ExcelCell(String.format(Locale.US, "%.0f", r.steelKg), colWidths[7], bold = true, align = TextAlign.End, mono = true, textColor = MaterialTheme.colorScheme.secondary, borderColor = borderColor)
                            ExcelCell(String.format(Locale.US, "₹%.0f", r.steelCostRs), colWidths[8], align = TextAlign.End, mono = true, borderColor = borderColor)
                        }
                    }

                    // TOTAL (=SUM) footer row
                    Row(modifier = Modifier.background(Color(0xFF1E3A2F))) {
                        val lastNum = structural.sheetRows.size + 2
                        ExcelCell("$lastNum", colWidths[0], align = TextAlign.Center, bold = true, textColor = Color(0xFF86EFAC), borderColor = borderColor)
                        ExcelCell("SUM", colWidths[1], bold = true, textColor = Color(0xFFFDE047), borderColor = borderColor)
                        ExcelCell("All RCC Members", colWidths[2], bold = true, textColor = Color.White, borderColor = borderColor)
                        ExcelCell(structural.sheetRows.sumOf { it.count }.toString(), colWidths[3], bold = true, align = TextAlign.End, mono = true, textColor = Color.White, borderColor = borderColor)
                        ExcelCell(String.format(Locale.US, "%.0f cft Conc.", structural.totalConcreteCft), colWidths[4], bold = true, mono = true, textColor = Color(0xFF86EFAC), borderColor = borderColor)
                        ExcelCell(String.format(Locale.US, "%.2f", structural.totalConcreteM3), colWidths[5], bold = true, align = TextAlign.End, mono = true, textColor = Color(0xFFFDE047), borderColor = borderColor)
                        ExcelCell("-", colWidths[6], align = TextAlign.Center, textColor = Color.White, borderColor = borderColor)
                        ExcelCell(String.format(Locale.US, "%.0f", structural.totalSteelKg), colWidths[7], bold = true, align = TextAlign.End, mono = true, textColor = Color(0xFFFDE047), borderColor = borderColor)
                        ExcelCell(String.format(Locale.US, "₹%.0f", structural.totalSteelCostRs), colWidths[8], bold = true, align = TextAlign.End, mono = true, textColor = Color(0xFFFDE047), borderColor = borderColor)
                    }
                    HorizontalDivider(color = borderColor, modifier = Modifier.width(totalWidth))
                }
            }

            // Summary strip + Direct Sheet Exports
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(Locale.US, "Concrete: %.2f m³ (%.0f cft)", structural.totalConcreteM3, structural.totalConcreteCft),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = String.format(Locale.US, "Steel: %.2f MT", structural.totalSteelMt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDownloadPdf,
                    modifier = Modifier.weight(1f).testTag("sheet_download_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save PDF")
                }
                OutlinedButton(
                    onClick = onDownloadExcel,
                    modifier = Modifier.weight(1f).testTag("sheet_download_excel_button")
                ) {
                    Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Excel")
                }
            }
        }
    }
}

@Composable
private fun ExcelCell(
    text: String,
    width: Dp,
    borderColor: Color,
    bold: Boolean = false,
    mono: Boolean = false,
    align: TextAlign = TextAlign.Start,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Box(
        modifier = Modifier
            .width(width)
            .border(0.5.dp, borderColor.copy(alpha = 0.7f))
            .padding(horizontal = 6.dp, vertical = 7.dp),
        contentAlignment = when (align) {
            TextAlign.End -> Alignment.CenterEnd
            TextAlign.Center -> Alignment.Center
            else -> Alignment.CenterStart
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Is456StructuralTableCard(
    structural: StructuralSummary,
    floors: Int
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.testTag("is456_structural_table_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.TableChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Column {
                    Text(
                        text = "Structural Design Table (IS 456:2000)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Limit State Method • G+${floors - 1} • Max Bay ${structural.maxSpanFt}'",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ParamChip("Concrete: ${structural.concreteGrade}")
                ParamChip("Steel: ${structural.steelGrade}")
                ParamChip("Exposure: ${structural.exposureClass}")
                ParamChip("SBC: ${structural.assumedSbcKnM2} kN/m²")
                ParamChip("Max W/C: ${structural.maxWcRatio}")
                ParamChip("Min Cement: ${structural.minCementKgM3} kg/m³")
                ParamChip("Est. Pu: ${structural.estColumnLoadKn} kN")
                ParamChip("Ld: ${structural.developmentLength}")
            }

            val hScroll = rememberScrollState()
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.horizontalScroll(hScroll)) {
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableCell("Member", 142.dp, isHeader = true)
                        TableCell("Size / Thick.", 144.dp, isHeader = true)
                        TableCell("Main Steel", 174.dp, isHeader = true)
                        TableCell("Stirrups / Dist.", 138.dp, isHeader = true)
                        TableCell("Cover • Clause", 136.dp, isHeader = true)
                    }

                    structural.rows.forEachIndexed { idx, row ->
                        val rowBg = if (idx % 2 == 0) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                        Row(
                            modifier = Modifier
                                .background(rowBg)
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableCell(row.member, 142.dp, isMember = true)
                            TableCell(row.sizeSpec, 144.dp)
                            TableCell(row.mainSteel, 174.dp)
                            TableCell(row.tiesOrDist, 138.dp)
                            TableCell(row.coverAndClause, 136.dp)
                        }
                        if (idx < structural.rows.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.width(754.dp)
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Swipe table horizontally to view all columns. Preliminary sizing per IS 456:2000 & IS 875; verify final drawings with a licensed structural engineer after soil SBC testing and IS 1893 seismic checks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ParamChip(label: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TableCell(
    text: String,
    width: Dp,
    isHeader: Boolean = false,
    isMember: Boolean = false
) {
    Text(
        text = text,
        style = when {
            isHeader -> MaterialTheme.typography.labelMedium
            isMember -> MaterialTheme.typography.labelLarge
            else -> MaterialTheme.typography.bodySmall
        },
        fontWeight = when {
            isHeader -> FontWeight.Bold
            isMember -> FontWeight.SemiBold
            else -> FontWeight.Normal
        },
        color = when {
            isHeader -> MaterialTheme.colorScheme.onSecondaryContainer
            isMember -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(end = 8.dp)
    )
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
