package com.office.suite.ui

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.*
import org.apache.poi.ss.util.CellReference
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

object ExcelPoiEngine {

    private val dateFormatter = SimpleDateFormat("yyyy/MM/dd", Locale.US)

    /**
     * خواندن واقعی فایل‌های .xlsx و .xls با Apache POI
     */
    suspend fun importWorkbook(
        context: Context,
        uri: Uri,
        fileName: String
    ): Result<ExcelWorkbook> = withContext(Dispatchers.IO) {
        runCatching {
            val sheetsList = mutableListOf<ExcelWorksheet>()

            context.contentResolver.openInputStream(uri)?.use { stream ->
                WorkbookFactory.create(stream).use { poiWb ->
                    val dataFormatter = DataFormatter(Locale.US)

                    for (sIdx in 0 until poiWb.numberOfSheets) {
                        val poiSheet = poiWb.getSheetAt(sIdx)
                        val cellsMap = mutableMapOf<String, String>()
                        val stylesMap = mutableMapOf<String, ExcelCellStyle>()

                        for (row in poiSheet) {
                            for (cell in row) {
                                val ref = CellReference(row.rowNum, cell.columnIndex).formatAsString(false)
                                val rawVal = readCellValue(cell, dataFormatter)
                                if (rawVal.isNotEmpty()) {
                                    cellsMap[ref] = rawVal
                                }
                                readCellStyle(cell, poiWb)?.let { st ->
                                    stylesMap[ref] = st
                                }
                            }
                        }

                        sheetsList.add(
                            ExcelWorksheet(
                                name = poiSheet.sheetName.ifBlank { "Sheet${sIdx + 1}" },
                                hidden = poiWb.isSheetHidden(sIdx) || poiWb.isSheetVeryHidden(sIdx),
                                protected = poiSheet.protect,
                                cells = cellsMap,
                                styles = stylesMap
                            )
                        )
                    }
                }
            } ?: throw IllegalStateException("Cannot open Excel stream")

            val cleanTitle = fileName
                .removeSuffix(".xlsx")
                .removeSuffix(".xls")
                .ifBlank { "Workbook" }

            ExcelWorkbook(
                title = cleanTitle,
                sheets = if (sheetsList.isNotEmpty()) sheetsList else listOf(ExcelWorksheet(name = "Sheet1"))
            )
        }
    }

    /**
     * ذخیره واقعی Workbook به فرمت .xlsx (استاندارد مدرن اکسل)
     */
    suspend fun exportToXlsx(
        context: Context,
        workbook: ExcelWorkbook
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val poiWb = XSSFWorkbook()
            populatePoiWorkbook(poiWb, workbook)
            poiWb.forceFormulaRecalculation = true

            val safe = sanitizeFileName(workbook.title)
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.xlsx")
            FileOutputStream(outFile).use { poiWb.write(it) }
            poiWb.close()
            outFile
        }
    }

    /**
     * ذخیره واقعی Workbook به فرمت قدیمی .xls (Excel 97-2003)
     */
    suspend fun exportToXls(
        context: Context,
        workbook: ExcelWorkbook
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val poiWb = HSSFWorkbook()
            populatePoiWorkbook(poiWb, workbook)
            poiWb.forceFormulaRecalculation = true

            val safe = sanitizeFileName(workbook.title)
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.xls")
            FileOutputStream(outFile).use { poiWb.write(it) }
            poiWb.close()
            outFile
        }
    }

    private fun populatePoiWorkbook(poiWb: Workbook, model: ExcelWorkbook) {
        val dataFormat = poiWb.createDataFormat()

        model.sheets.forEachIndexed { sIdx, sh ->
            val safeSheetName = sanitizeSheetName(sh.name, sIdx)
            val poiSheet = poiWb.createSheet(safeSheetName)

            if (sh.hidden) poiWb.setSheetHidden(sIdx, true)
            if (sh.protected) poiSheet.protectSheet("alioffice")

            // گروه‌بندی سلول‌ها بر اساس شماره سطر
            val rowsMap = mutableMapOf<Int, MutableMap<Int, String>>()
            sh.cells.forEach { (ref, value) ->
                val cr = runCatching { CellReference(ref) }.getOrNull() ?: return@forEach
                if (cr.row >= 0 && cr.col >= 0) {
                    rowsMap.getOrPut(cr.row) { mutableMapOf() }[cr.col.toInt()] = value
                }
            }

            rowsMap.toSortedMap().forEach { (rowIdx, colMap) ->
                val poiRow = poiSheet.createRow(rowIdx)
                colMap.toSortedMap().forEach { (colIdx, rawValue) ->
                    val cell = poiRow.createCell(colIdx)
                    val ref = CellReference(rowIdx, colIdx).formatAsString(false)

                    writeCellValue(cell, rawValue)

                    sh.styles[ref]?.let { st ->
                        cell.cellStyle = buildPoiCellStyle(poiWb, dataFormat, st)
                    }
                }
            }
        }
    }

    private fun readCellValue(cell: Cell, formatter: DataFormatter): String {
        return when (cell.cellType) {
            CellType.FORMULA -> "=${cell.cellFormula}"
            CellType.NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) {
                    runCatching { dateFormatter.format(cell.dateCellValue) }.getOrDefault(formatter.formatCellValue(cell))
                } else {
                    val v = cell.numericCellValue
                    if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
                }
            }
            CellType.BOOLEAN -> if (cell.booleanCellValue) "TRUE" else "FALSE"
            CellType.STRING -> cell.stringCellValue.orEmpty()
            CellType.ERROR -> "#ERR"
            else -> ""
        }
    }

    private fun writeCellValue(cell: Cell, rawValue: String) {
        val trimmed = rawValue.trim()
        when {
            trimmed.startsWith("=") && trimmed.length > 1 -> {
                runCatching { cell.cellFormula = trimmed.drop(1) }
                    .onFailure { cell.setCellValue(trimmed) }
            }
            trimmed.equals("TRUE", ignoreCase = true) -> cell.setCellValue(true)
            trimmed.equals("FALSE", ignoreCase = true) -> cell.setCellValue(false)
            trimmed.toDoubleOrNull() != null -> cell.setCellValue(trimmed.toDouble())
            else -> cell.setCellValue(rawValue)
        }
    }

    private fun readCellStyle(cell: Cell, wb: Workbook): ExcelCellStyle? {
        val cs = cell.cellStyle ?: return null
        val font = wb.getFontAt(cs.fontIndex)
        val align = when (cs.alignment) {
            HorizontalAlignment.CENTER -> "center"
            HorizontalAlignment.RIGHT -> "end"
            else -> "start"
        }
        val fmtStr = cs.dataFormatString.orEmpty()
        val numFmt = when {
            fmtStr.contains("%") -> ExcelNumberFormat.PERCENT
            fmtStr.contains("$") || fmtStr.contains("€") || fmtStr.contains("IRR") -> ExcelNumberFormat.CURRENCY
            fmtStr.contains("yy", true) || fmtStr.contains("mm", true) -> ExcelNumberFormat.DATE
            fmtStr.contains("#,##0") -> ExcelNumberFormat.NUMBER
            else -> ExcelNumberFormat.GENERAL
        }
        return ExcelCellStyle(
            isBold = font.bold,
            isItalic = font.italic,
            isUnderline = font.underline != Font.U_NONE,
            fontSizeSp = font.fontHeightInPoints.toInt().coerceIn(9, 28),
            align = align,
            border = cs.borderBottom != BorderStyle.NONE,
            numberFormat = numFmt,
            rotationDeg = cs.rotation.toFloat(),
            hideFormula = cs.hidden,
            locked = cs.locked
        )
    }

    private fun buildPoiCellStyle(
        wb: Workbook,
        dataFormat: DataFormat,
        st: ExcelCellStyle
    ): CellStyle {
        val cs = wb.createCellStyle()
        val font = wb.createFont().apply {
            bold = st.isBold
            italic = st.isItalic
            underline = if (st.isUnderline) Font.U_SINGLE else Font.U_NONE
            fontHeightInPoints = st.fontSizeSp.coerceIn(8, 36).toShort()
        }
        cs.setFont(font)

        cs.alignment = when (st.align) {
            "center" -> HorizontalAlignment.CENTER
            "end" -> HorizontalAlignment.RIGHT
            else -> HorizontalAlignment.LEFT
        }
        if (st.border) {
            cs.borderTop = BorderStyle.THIN
            cs.borderBottom = BorderStyle.THIN
            cs.borderLeft = BorderStyle.THIN
            cs.borderRight = BorderStyle.THIN
        }
        cs.dataFormat = when (st.numberFormat) {
            ExcelNumberFormat.GENERAL -> dataFormat.getFormat("General")
            ExcelNumberFormat.NUMBER -> dataFormat.getFormat("#,##0.00")
            ExcelNumberFormat.CURRENCY -> dataFormat.getFormat("$#,##0.00")
            ExcelNumberFormat.PERCENT -> dataFormat.getFormat("0.0%")
            ExcelNumberFormat.DATE -> dataFormat.getFormat("yyyy/mm/dd")
        }
        cs.rotation = st.rotationDeg.toInt().coerceIn(-90, 90).toShort()
        cs.hidden = st.hideFormula
        cs.locked = st.locked
        return cs
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Workbook" }

    private fun sanitizeSheetName(name: String, index: Int): String =
        name.replace(Regex("[:\\\\/?*\\[\\]]"), "_")
            .take(31)
            .ifBlank { "Sheet${index + 1}" }
}
