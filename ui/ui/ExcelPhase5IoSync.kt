package com.office.suite.ui

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.office.suite.AppPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

private val ExcelPhase5Accent = Color(0xFF107C41)

object ExcelPhase5Engine {

    /**
     * وارد کردن داده از فایل CSV یا TXT به شیت
     */
    suspend fun importCsvOrText(
        context: Context,
        uri: Uri,
        delimiter: String = ","
    ): Result<MutableMap<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cells = mutableMapOf<String, String>()
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
                    lines.forEachIndexed { rowIdx, line ->
                        val parts = line.split(delimiter)
                        parts.forEachIndexed { colIdx, value ->
                            if (colIdx < 26 && value.isNotBlank()) {
                                val colLetter = ('A' + colIdx)
                                cells["$colLetter${rowIdx + 1}"] = value.trim().removeSurrounding("\"")
                            }
                        }
                    }
                }
            } ?: throw IllegalStateException("Cannot open file stream")
            cells
        }
    }

    /**
     * خواندن پایهٔ سلول‌ها و مقادیر از فایل XLSX (با پردازش ZIP/XML)
     */
    suspend fun importXlsxBasic(
        context: Context,
        uri: Uri
    ): Result<MutableMap<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val sharedStrings = mutableListOf<String>()
            var sheetXml: ByteArray? = null

            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name.lowercase()
                        when {
                            name == "xl/sharedstrings.xml" -> {
                                sharedStrings.addAll(parseSharedStrings(zip.readBytes()))
                            }
                            name == "xl/worksheets/sheet1.xml" -> {
                                sheetXml = zip.readBytes()
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Cannot open XLSX stream")

            val bytes = sheetXml ?: throw IllegalStateException("sheet1.xml not found")
            parseSheet1Cells(bytes, sharedStrings)
        }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals("t", ignoreCase = true)) {
                list.add(parser.nextText().orEmpty())
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheet1Cells(
        bytes: ByteArray,
        sharedStrings: List<String>
    ): MutableMap<String, String> {
        val cells = mutableMapOf<String, String>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentRef: String? = null
        var currentType: String? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.lowercase()) {
                        "c" -> {
                            currentRef = parser.getAttributeValue(null, "r")
                            currentType = parser.getAttributeValue(null, "t")
                        }
                        "v" -> {
                            val rawVal = parser.nextText().orEmpty()
                            if (currentRef != null) {
                                cells[currentRef] = if (currentType == "s") {
                                    val idx = rawVal.toIntOrNull()
                                    if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else rawVal
                                } else rawVal
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("c", ignoreCase = true)) {
                        currentRef = null
                        currentType = null
                    }
                }
            }
            event = parser.next()
        }
        return cells
    }

    /**
     * خروجی شیت فعلی به فایل CSV
     */
    fun exportToCsv(
        context: Context,
        title: String,
        cells: Map<String, String>,
        maxCols: Int = 10,
        maxRows: Int = 50
    ): Result<File> = runCatching {
        val sb = StringBuilder()
        for (r in 1..maxRows) {
            val rowVals = (0 until maxCols).map { c ->
                val key = "${('A' + c)}$r"
                val raw = cells[key].orEmpty()
                val shown = if (raw.startsWith("=")) ExcelPhase2Engine.evaluateAdvanced(raw, cells) else raw
                if (shown.contains(",") || shown.contains("\"")) "\"${shown.replace("\"", "\"\"")}\"" else shown
            }
            if (rowVals.any { it.isNotEmpty() }) {
                sb.append(rowVals.joinToString(",")).append("\n")
            }
        }
        val safe = title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Workbook" }
        val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.csv")
        out.writeText(sb.toString(), Charsets.UTF_8)
        out
    }

    /**
     * خروجی شیت فعلی به فایل PDF
     */
    fun exportToPdf(
        context: Context,
        title: String,
        cells: Map<String, String>,
        maxCols: Int = 6,
        maxRows: Int = 25
    ): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageW = 842
        val pageH = 595
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
        val canvas: Canvas = page.canvas
        canvas.drawColor(android.graphics.Color.WHITE)

        val margin = 28f
        val cellW = (pageW - margin * 2) / maxCols
        val cellH = ((pageH - margin * 2 - 24f) / maxRows).coerceIn(16f, 26f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textSize = 14f
            isFakeBoldText = true
        }
        val gridPaint = Paint().apply {
            color = android.graphics.Color.LTGRAY
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.DKGRAY
            textSize = 9.5f
        }

        canvas.drawText(title, margin, margin - 6f, titlePaint)
        for (r in 0 until maxRows) {
            for (c in 0 until maxCols) {
                val left = margin + c * cellW
                val top = margin + 8f + r * cellH
                canvas.drawRect(left, top, left + cellW, top + cellH, gridPaint)
                val key = "${('A' + c)}${r + 1}"
                val raw = cells[key].orEmpty()
                if (raw.isNotEmpty()) {
                    val shown = if (raw.startsWith("=")) ExcelPhase2Engine.evaluateAdvanced(raw, cells) else raw
                    canvas.drawText(shown.take(18), left + 4f, top + cellH * 0.68f, textPaint)
                }
            }
        }
        doc.finishPage(page)

        val safe = title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Workbook" }
        val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.pdf")
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
        out
    }

    /**
     * همگام‌سازی سبک Workbook با سرور ابری
     */
    suspend fun syncWorkbookToServer(
        endpointUrl: String,
        wb: ExcelWorkbook
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            conn.outputStream.use {
                it.write(ExcelPhase1Engine.toJson(wb).toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) "Synced ($code)" else throw IllegalStateException("HTTP $code")
        }
    }

    /**
     * اشتراک‌گذاری ایمن فایل با FileProvider
     */
    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}

/**
 * دیالوگ خروجی CSV/PDF و همگام‌سازی ابری اکسل (فاز ۵)
 */
@Composable
fun ExcelPhase5ExportSyncDialog(
    workbook: ExcelWorkbook,
    activeCells: Map<String, String>,
    palette: AppPalette,
    isRtl: Boolean,
    defaultSyncUrl: String = "https://ali-office.onrender.com/api/excel/sync",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var syncUrl by remember { mutableStateOf(defaultSyncUrl) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "خروجی CSV/PDF و همگام‌سازی" else "Export & Sync (Phase 5)",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !busy,
                    onClick = {
                        ExcelPhase5Engine.exportToCsv(context, workbook.title, activeCells)
                            .onSuccess { f ->
                                status = if (isRtl) "CSV ساخته شد: ${f.name}" else "Exported: ${f.name}"
                                ExcelPhase5Engine.shareFile(context, f, "text/csv", if (isRtl) "اشتراک‌گذاری CSV" else "Share CSV")
                            }
                            .onFailure { status = "Error: ${it.message}" }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExcelPhase5Accent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isRtl) "خروجی و اشتراک‌گذاری CSV" else "Export & Share CSV") }

                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        ExcelPhase5Engine.exportToPdf(context, workbook.title, activeCells)
                            .onSuccess { f ->
                                status = if (isRtl) "PDF ساخته شد: ${f.name}" else "Exported: ${f.name}"
                                ExcelPhase5Engine.shareFile(context, f, "application/pdf", if (isRtl) "اشتراک‌گذاری PDF" else "Share PDF")
                            }
                            .onFailure { status = "Error: ${it.message}" }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isRtl) "خروجی و اشتراک‌گذاری PDF" else "Export & Share PDF", color = palette.text) }

                HorizontalDivider(color = palette.border)

                OutlinedTextField(
                    value = syncUrl,
                    onValueChange = { syncUrl = it },
                    label = { Text(if (isRtl) "آدرس سرور همگام‌سازی" else "Sync Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = !busy && syncUrl.isNotBlank(),
                    onClick = {
                        busy = true
                        status = if (isRtl) "در حال همگام‌سازی..." else "Syncing..."
                        scope.launch {
                            ExcelPhase5Engine.syncWorkbookToServer(syncUrl.trim(), workbook)
                                .onSuccess {
                                    status = it
                                    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { status = "Error: ${it.message}" }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isRtl) "همگام‌سازی با سرور" else "Sync Now", color = palette.text) }

                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ExcelPhase5Accent)
                if (status.isNotBlank()) Text(status, color = palette.textMuted, fontSize = 11.5.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
            }
        }
    )
}
