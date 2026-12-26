package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.model.HouseProject
import com.example.model.ProjectReport
import com.example.model.formatDimension
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin report exporters with zero external dependencies:
 * - [generatePdfBytes]: Generates a crisp multi-page A4 engineering report PDF using Android PdfDocument.
 * - [generateExcelXlsxBytes]: Generates a true 4-sheet Microsoft Excel `.xlsx` (ECMA-376 OpenXML) workbook
 *   containing real numeric cells, column widths, styled headers, and `=SUM(...)` formulas.
 */
object ReportExportUtils {

    private fun fmt2(v: Float): String = String.format(Locale.US, "%.2f", v)
    private fun fmt1(v: Float): String = String.format(Locale.US, "%.1f", v)
    private fun fmt0(v: Float): String = String.format(Locale.US, "%.0f", v)

    fun generatePdfBytes(project: HouseProject, report: ProjectReport): ByteArray {
        val doc = PdfDocument()
        val pageW = 595 // A4 width in pt (72 dpi)
        val pageH = 842 // A4 height in pt
        val margin = 32f
        val contentW = pageW - margin * 2f

        val headerBg = Paint().apply { color = Color.parseColor("#0F172A") }
        val accentPaint = Paint().apply { color = Color.parseColor("#F59E0B") }
        val subHeaderBg = Paint().apply { color = Color.parseColor("#E2E8F0") }
        val altRowBg = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#93C5FD")
            textSize = 9.5f
        }
        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 8.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 8f
        }
        val smallNotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 7.5f
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var c: Canvas = page.canvas
        var y = 0f

        fun drawFooter() {
            c.drawLine(margin, pageH - 28f, pageW - margin, pageH - 28f, borderPaint)
            c.drawText(
                "Aura design • Creative Building Design • Preliminary Engineering Report (Verify with Licensed Structural Engineer)",
                margin,
                pageH - 16f,
                smallNotePaint
            )
            val pText = "Page $pageNum"
            c.drawText(pText, pageW - margin - smallNotePaint.measureText(pText), pageH - 16f, smallNotePaint)
        }

        fun drawBanner(subtitle: String) {
            c.drawRect(0f, 0f, pageW.toFloat(), 66f, headerBg)
            c.drawRect(0f, 66f, pageW.toFloat(), 69f, accentPaint)
            c.drawText("AURA DESIGN — STRUCTURAL & ESTIMATE REPORT", margin, 30f, titlePaint)
            c.drawText(subtitle, margin, 48f, subtitlePaint)
            y = 86f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > pageH - 42f) {
                drawFooter()
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                c = page.canvas
                drawBanner("Continued • ${project.plotW.toInt()}×${project.plotL.toInt()} ft (${project.facing} Facing) • G+${project.floors - 1}")
            }
        }

        fun drawSectionTitle(title: String) {
            ensureSpace(34f)
            c.drawRect(margin, y, margin + 4f, y + 14f, accentPaint)
            c.drawText(title, margin + 10f, y + 11.5f, secPaint)
            y += 21f
        }

        fun drawTable(
            headers: List<String>,
            widths: List<Float>,
            rows: List<List<String>>
        ) {
            val rowH = 19f
            ensureSpace(rowH * 2f)
            // Header
            var x = margin
            c.drawRect(margin, y, margin + contentW, y + rowH, subHeaderBg)
            c.drawRect(margin, y, margin + contentW, y + rowH, borderPaint)
            headers.forEachIndexed { idx, h ->
                c.drawText(h, x + 4f, y + 12.5f, cellHeadPaint)
                x += widths[idx]
                if (idx < headers.lastIndex) {
                    c.drawLine(x, y, x, y + rowH, borderPaint)
                }
            }
            y += rowH

            rows.forEachIndexed { rIdx, r ->
                ensureSpace(rowH)
                if (rIdx % 2 == 1) {
                    c.drawRect(margin, y, margin + contentW, y + rowH, altRowBg)
                }
                c.drawRect(margin, y, margin + contentW, y + rowH, borderPaint)
                var rx = margin
                r.forEachIndexed { cIdx, valStr ->
                    val maxChars = (widths[cIdx] / 4.2f).toInt().coerceAtLeast(6)
                    val trimmed = if (valStr.length > maxChars) valStr.take(maxChars - 1) + "…" else valStr
                    val p = if (rIdx == rows.lastIndex && r.firstOrNull()?.startsWith("TOTAL") == true) cellHeadPaint else cellPaint
                    c.drawText(trimmed, rx + 4f, y + 12.5f, p)
                    rx += widths[cIdx]
                    if (cIdx < r.lastIndex) {
                        c.drawLine(rx, y, rx, y + rowH, borderPaint)
                    }
                }
                y += rowH
            }
            y += 12f
        }

        val st = report.structural
        drawBanner(
            "Plot: ${formatDimension(project.plotW, project.unit)} × ${formatDimension(project.plotL, project.unit)} (${fmt0(report.plotAreaSqFt)} sq.ft / ${fmt1(project.plotAreaGaj)} Gaj) • Facing: ${project.facing} • Floors: G+${project.floors - 1}"
        )

        // 1. Project Summary
        drawSectionTitle("1. Project & Structural Design Summary (IS 456:2000)")
        val summaryW = listOf(contentW * 0.25f, contentW * 0.25f, contentW * 0.25f, contentW * 0.25f)
        drawTable(
            headers = listOf("Parameter", "Value", "Parameter", "Value"),
            widths = summaryW,
            rows = listOf(
                listOf("Built-up Area", "${fmt0(report.builtUpSqFt)} sq.ft", "Est. Total Cost", "Rs. ${fmt2(report.totalCostLakhs)} Lakhs"),
                listOf("Concrete Grade", "${st.concreteGrade} (${st.exposureClass})", "Steel Grade", st.steelGrade),
                listOf("Assumed SBC", "${st.assumedSbcKnM2} kN/m²", "Live Load", "${fmt1(st.liveLoadKnM2)} kN/m²"),
                listOf("Max Bay Span", "${st.maxSpanFt} ft", "Floor Height", "${fmt1(st.floorHeightFt)} ft"),
                listOf("Total Columns", "${report.rccColumns} Nos", "Est. Axial Load Pu", "${st.estColumnLoadKn} kN"),
                listOf("Max W/C Ratio", st.maxWcRatio, "Min Cement", "${st.minCementKgM3} kg/m³")
            )
        )

        // 2. IS 456:2000 Structural Member Table
        drawSectionTitle("2. Structural Member Design Schedule (IS 456:2000 LSM)")
        drawTable(
            headers = listOf("Member", "Size / Thick.", "Main Reinforcement", "Stirrups / Dist.", "Cover • Clause"),
            widths = listOf(contentW * 0.21f, contentW * 0.19f, contentW * 0.25f, contentW * 0.18f, contentW * 0.17f),
            rows = st.rows.map { listOf(it.member, it.sizeSpec, it.mainSteel, it.tiesOrDist, it.coverAndClause) }
        )

        // 3. Excel-Style Structural Quantity & Steel Sheet (BOQ / BBS)
        drawSectionTitle("3. Structural BOQ / Excel Sheet (Concrete m³ & Steel Weight)")
        val sheetRowsPdf = st.sheetRows.map { r ->
            listOf(
                r.id,
                r.element,
                r.count.toString(),
                fmt2(r.concreteM3),
                fmt0(r.steelKgPerM3),
                fmt0(r.steelKg),
                "Rs ${fmt0(r.steelCostRs)}"
            )
        } + listOf(
            listOf(
                "TOTAL",
                "${fmt0(st.totalConcreteCft)} cft",
                "${report.rccColumns}",
                fmt2(st.totalConcreteM3),
                "-",
                "${fmt0(st.totalSteelKg)} kg",
                "Rs ${fmt0(st.totalSteelCostRs)}"
            )
        )
        drawTable(
            headers = listOf("ID", "Element", "Nos", "Conc (m³)", "kg/m³", "Steel (kg)", "Steel Cost"),
            widths = listOf(
                contentW * 0.08f, contentW * 0.25f, contentW * 0.08f,
                contentW * 0.13f, contentW * 0.10f, contentW * 0.16f, contentW * 0.20f
            ),
            rows = sheetRowsPdf
        )

        // 4. Construction Cost & Material Takeoff
        drawSectionTitle("4. Stage-wise Cost Breakdown (@ Rs. ${project.ratePerSqft}/sq.ft)")
        drawTable(
            headers = listOf("Construction Stage", "Share %", "Amount (Rs. Lakhs)"),
            widths = listOf(contentW * 0.56f, contentW * 0.18f, contentW * 0.26f),
            rows = report.costStages.map { listOf(it.name, "${it.sharePercent}%", fmt2(it.costLakhs)) } +
                listOf(listOf("TOTAL ESTIMATED COST", "100%", fmt2(report.totalCostLakhs)))
        )

        drawSectionTitle("5. Estimated Material Takeoff")
        drawTable(
            headers = listOf("Material Description", "Estimated Quantity"),
            widths = listOf(contentW * 0.62f, contentW * 0.38f),
            rows = report.materials.map { listOf(it.name, it.quantity) }
        )

        // 6. Room Area Schedule
        if (report.areaSchedule.isNotEmpty()) {
            drawSectionTitle("6. Room Area Schedule (Ground Floor)")
            drawTable(
                headers = listOf("Room / Block", "Type", "Width × Length", "Area (sq.ft)"),
                widths = listOf(contentW * 0.34f, contentW * 0.20f, contentW * 0.26f, contentW * 0.20f),
                rows = report.areaSchedule.map {
                    listOf(
                        it.label,
                        it.type.replaceFirstChar { ch -> ch.uppercase() },
                        "${formatDimension(it.w, project.unit)} × ${formatDimension(it.h, project.unit)}",
                        fmt1(it.areaSqFt)
                    )
                }
            )
        }

        // 7. Vastu Summary
        if (report.vastuChecks.isNotEmpty()) {
            drawSectionTitle("7. Vastu Placement Summary")
            drawTable(
                headers = listOf("Room", "Zone", "Status", "Remark"),
                widths = listOf(contentW * 0.22f, contentW * 0.18f, contentW * 0.14f, contentW * 0.46f),
                rows = report.vastuChecks.map {
                    listOf(it.label, it.zone, if (it.isOk) "OK" else "Review", it.note)
                }
            )
        }

        drawFooter()
        doc.finishPage(page)

        return ByteArrayOutputStream().use { out ->
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }
    }

    /**
     * Generates a true 4-sheet Microsoft Excel `.xlsx` workbook (OpenXML ZIP).
     * Opens directly in Excel, Google Sheets, WPS Office, and LibreOffice Calc with live SUM formulas.
     */
    fun generateExcelXlsxBytes(project: HouseProject, report: ProjectReport): ByteArray {
        val st = report.structural

        // Build Sheet 1: IS 456:2000 Structural Design
        val sheet1Rows = buildList<List<XlsxCell>> {
            add(listOf(XlsxCell.text("AURA DESIGN — IS 456:2000 STRUCTURAL DESIGN SCHEDULE", style = 1)))
            add(listOf(XlsxCell.text("Plot: ${fmt1(project.plotW)} x ${fmt1(project.plotL)} ft | Facing: ${project.facing} | Floors: G+${project.floors - 1} | Concrete: ${st.concreteGrade} | Steel: ${st.steelGrade}", style = 3)))
            add(emptyList())
            add(listOf(
                XlsxCell.text("Design Parameter", 2), XlsxCell.text("Value", 2),
                XlsxCell.text("Design Parameter", 2), XlsxCell.text("Value", 2)
            ))
            add(listOf(XlsxCell.text("Concrete Grade"), XlsxCell.text(st.concreteGrade), XlsxCell.text("Steel Grade"), XlsxCell.text(st.steelGrade)))
            add(listOf(XlsxCell.text("Exposure Class (Table 5)"), XlsxCell.text(st.exposureClass), XlsxCell.text("Assumed SBC (kN/m2)"), XlsxCell.num(st.assumedSbcKnM2.toDouble())))
            add(listOf(XlsxCell.text("Live Load (kN/m2)"), XlsxCell.num(st.liveLoadKnM2.toDouble()), XlsxCell.text("Floor Height (ft)"), XlsxCell.num(st.floorHeightFt.toDouble())))
            add(listOf(XlsxCell.text("Max Bay Span (ft)"), XlsxCell.num(st.maxSpanFt.toDouble()), XlsxCell.text("Est. Column Load Pu (kN)"), XlsxCell.num(st.estColumnLoadKn.toDouble())))
            add(listOf(XlsxCell.text("Max W/C Ratio"), XlsxCell.text(st.maxWcRatio), XlsxCell.text("Min Cement (kg/m3)"), XlsxCell.num(st.minCementKgM3.toDouble())))
            add(listOf(XlsxCell.text("Development Length (Ld)"), XlsxCell.text(st.developmentLength), XlsxCell.text("Total RCC Columns"), XlsxCell.num(report.rccColumns.toDouble())))
            add(emptyList())
            add(listOf(
                XlsxCell.text("Member", 2),
                XlsxCell.text("Size / Thickness", 2),
                XlsxCell.text("Main Reinforcement", 2),
                XlsxCell.text("Stirrups / Distribution", 2),
                XlsxCell.text("Cover & IS Clause", 2)
            ))
            st.rows.forEach { r ->
                add(listOf(
                    XlsxCell.text(r.member),
                    XlsxCell.text(r.sizeSpec),
                    XlsxCell.text(r.mainSteel),
                    XlsxCell.text(r.tiesOrDist),
                    XlsxCell.text(r.coverAndClause)
                ))
            }
            add(emptyList())
            add(listOf(XlsxCell.text("Disclaimer: Preliminary sizing per IS 456:2000 LSM. Verify final drawings with a licensed structural engineer after soil testing and IS 1893 seismic check.", 3)))
        }

        // Build Sheet 2: Structural Sheet & BOQ (with live Excel SUM formulas!)
        val dataStartRow = 5
        val dataEndRow = dataStartRow + st.sheetRows.size - 1
        val sheet2Rows = buildList<List<XlsxCell>> {
            add(listOf(XlsxCell.text("AURA DESIGN — STRUCTURAL QUANTITY SHEET (BOQ / STEEL ESTIMATE)", 1)))
            add(listOf(XlsxCell.text("All quantities update dynamically from your plan dimensions, floors, SBC, live load, and steel rate.", 3)))
            add(emptyList())
            add(listOf(
                XlsxCell.text("ID", 2),
                XlsxCell.text("Element", 2),
                XlsxCell.text("Nos", 2),
                XlsxCell.text("Dimensions", 2),
                XlsxCell.text("Concrete (m3)", 2),
                XlsxCell.text("Steel (kg/m3)", 2),
                XlsxCell.text("Total Steel (kg)", 2),
                XlsxCell.text("Steel Cost (Rs)", 2),
                XlsxCell.text("Formula Basis", 2)
            ))
            st.sheetRows.forEachIndexed { idx, r ->
                val xlRow = dataStartRow + idx
                add(listOf(
                    XlsxCell.text(r.id),
                    XlsxCell.text(r.element),
                    XlsxCell.num(r.count.toDouble()),
                    XlsxCell.text(r.dimensionLabel),
                    XlsxCell.num(r.concreteM3.toDouble()),
                    XlsxCell.num(r.steelKgPerM3.toDouble()),
                    XlsxCell.formula("ROUND(E$xlRow*F$xlRow,2)", r.steelKg.toDouble()),
                    XlsxCell.num(r.steelCostRs.toDouble()),
                    XlsxCell.text(r.formulaNote)
                ))
            }
            add(listOf(
                XlsxCell.text("TOTAL", 2),
                XlsxCell.text("All RCC Members", 2),
                XlsxCell.formula("SUM(C$dataStartRow:C$dataEndRow)", st.sheetRows.sumOf { it.count }.toDouble(), 2),
                XlsxCell.text("${fmt0(st.totalConcreteCft)} cft", 2),
                XlsxCell.formula("SUM(E$dataStartRow:E$dataEndRow)", st.totalConcreteM3.toDouble(), 2),
                XlsxCell.text("-", 2),
                XlsxCell.formula("SUM(G$dataStartRow:G$dataEndRow)", st.totalSteelKg.toDouble(), 2),
                XlsxCell.formula("SUM(H$dataStartRow:H$dataEndRow)", st.totalSteelCostRs.toDouble(), 2),
                XlsxCell.text("${fmt2(st.totalSteelMt)} MT Total Steel", 2)
            ))
        }

        // Build Sheet 3: Material & Cost Estimate
        val costStartRow = 5
        val costEndRow = costStartRow + report.costStages.size - 1
        val sheet3Rows = buildList<List<XlsxCell>> {
            add(listOf(XlsxCell.text("AURA DESIGN — CONSTRUCTION COST & MATERIAL TAKEOFF", 1)))
            add(listOf(XlsxCell.text("Rate: Rs ${project.ratePerSqft}/sq.ft | Built-up Area: ${fmt0(report.builtUpSqFt)} sq.ft", 3)))
            add(emptyList())
            add(listOf(XlsxCell.text("Construction Stage", 2), XlsxCell.text("Share %", 2), XlsxCell.text("Cost (Rs Lakhs)", 2)))
            report.costStages.forEach { s ->
                add(listOf(XlsxCell.text(s.name), XlsxCell.num(s.sharePercent.toDouble()), XlsxCell.num(s.costLakhs.toDouble())))
            }
            add(listOf(
                XlsxCell.text("TOTAL", 2),
                XlsxCell.formula("SUM(B$costStartRow:B$costEndRow)", 100.0, 2),
                XlsxCell.formula("SUM(C$costStartRow:C$costEndRow)", report.totalCostLakhs.toDouble(), 2)
            ))
            add(emptyList())
            add(listOf(XlsxCell.text("Material", 2), XlsxCell.text("Estimated Quantity", 2)))
            report.materials.forEach { m ->
                add(listOf(XlsxCell.text(m.name), XlsxCell.text(m.quantity)))
            }
        }

        // Build Sheet 4: Room Area Schedule
        val roomStartRow = 4
        val roomEndRow = roomStartRow + report.areaSchedule.size - 1
        val sheet4Rows = buildList<List<XlsxCell>> {
            add(listOf(XlsxCell.text("AURA DESIGN — ROOM AREA SCHEDULE (GROUND FLOOR)", 1)))
            add(emptyList())
            add(listOf(XlsxCell.text("Room Label", 2), XlsxCell.text("Type", 2), XlsxCell.text("Width (ft)", 2), XlsxCell.text("Length (ft)", 2), XlsxCell.text("Area (sq.ft)", 2)))
            if (report.areaSchedule.isEmpty()) {
                add(listOf(XlsxCell.text("No blocks on Ground Floor")))
            } else {
                report.areaSchedule.forEachIndexed { idx, b ->
                    val r = roomStartRow + idx
                    add(listOf(
                        XlsxCell.text(b.label),
                        XlsxCell.text(b.type),
                        XlsxCell.num(b.w.toDouble()),
                        XlsxCell.num(b.h.toDouble()),
                        XlsxCell.formula("ROUND(C$r*D$r,2)", b.areaSqFt.toDouble())
                    ))
                }
                add(listOf(
                    XlsxCell.text("TOTAL", 2),
                    XlsxCell.text("-", 2),
                    XlsxCell.text("-", 2),
                    XlsxCell.text("-", 2),
                    XlsxCell.formula("SUM(E$roomStartRow:E$roomEndRow)", report.areaSchedule.sumOf { it.areaSqFt.toDouble() }, 2)
                ))
            }
        }

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            fun put(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            put("[Content_Types].xml", CONTENT_TYPES_XML)
            put("_rels/.rels", ROOT_RELS_XML)
            put("xl/workbook.xml", WORKBOOK_XML)
            put("xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            put("xl/styles.xml", STYLES_XML)
            put("xl/worksheets/sheet1.xml", buildWorksheetXml(sheet1Rows, listOf(22, 22, 28, 24, 22)))
            put("xl/worksheets/sheet2.xml", buildWorksheetXml(sheet2Rows, listOf(8, 20, 8, 22, 14, 14, 16, 16, 36)))
            put("xl/worksheets/sheet3.xml", buildWorksheetXml(sheet3Rows, listOf(28, 18, 18)))
            put("xl/worksheets/sheet4.xml", buildWorksheetXml(sheet4Rows, listOf(22, 14, 12, 12, 14)))
        }
        return bos.toByteArray()
    }

    private sealed class XlsxCell(val style: Int) {
        class TextCell(val value: String, style: Int) : XlsxCell(style)
        class NumCell(val value: Double, style: Int) : XlsxCell(style)
        class FormulaCell(val formula: String, val cached: Double, style: Int) : XlsxCell(style)

        companion object {
            fun text(v: String, style: Int = 0) = TextCell(v, style)
            fun num(v: Double, style: Int = 0) = NumCell(v, style)
            fun formula(f: String, cached: Double, style: Int = 0) = FormulaCell(f, cached, style)
        }
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun colLetter(zeroBased: Int): String {
        var n = zeroBased
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun buildWorksheetXml(rows: List<List<XlsxCell>>, colWidths: List<Int>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        colWidths.forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols>")
        sb.append("<sheetData>")
        rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            sb.append("""<row r="$rNum">""")
            row.forEachIndexed { cIdx, cell ->
                val ref = "${colLetter(cIdx)}$rNum"
                when (cell) {
                    is XlsxCell.TextCell -> {
                        sb.append("""<c r="$ref" t="inlineStr" s="${cell.style}"><is><t>${escapeXml(cell.value)}</t></is></c>""")
                    }
                    is XlsxCell.NumCell -> {
                        sb.append("""<c r="$ref" s="${cell.style}"><v>${String.format(Locale.US, "%.2f", cell.value)}</v></c>""")
                    }
                    is XlsxCell.FormulaCell -> {
                        sb.append("""<c r="$ref" s="${cell.style}"><f>${escapeXml(cell.formula)}</f><v>${String.format(Locale.US, "%.2f", cell.cached)}</v></c>""")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet4.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="IS 456 Design" sheetId="1" r:id="rId1"/>
    <sheet name="Structural Sheet" sheetId="2" r:id="rId2"/>
    <sheet name="Material &amp; Cost" sheetId="3" r:id="rId3"/>
    <sheet name="Room Schedule" sheetId="4" r:id="rId4"/>
  </sheets>
</workbook>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet4.xml"/>
  <Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    // Style index: 0=Normal, 1=Title(Navy bold white), 2=Header(Slate bold), 3=Muted italic note
    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="10"/><name val="Calibri"/></font>
    <font><b/><sz val="12"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><i/><sz val="9"/><color rgb="FF475569"/><name val="Calibri"/></font>
  </fonts>
  <fills count="4">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F172A"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE2E8F0"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="4">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="3" fillId="0" borderId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
}
