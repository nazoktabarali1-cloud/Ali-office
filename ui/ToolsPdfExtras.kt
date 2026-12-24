package com.office.suite.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.io.File
import java.io.FileOutputStream

private val ToolsPdfAccent = Color(0xFFB91C1C)

enum class ToolsPdfAction(val titleFa: String, val titleEn: String) {
    MERGE("ادغام PDF", "Merge"),
    SPLIT("تقسیم PDF", "Split"),
    IMG_TO_PDF("عکس→PDF", "Img→PDF"),
    PDF_TO_IMG("PDF→عکس", "PDF→Img"),
    ROTATE("چرخش PDF", "Rotate"),
    WATERMARK("واترمارک", "Watermark"),
    CSV_TO_PDF("CSV→PDF", "CSV→PDF")
}

private fun safePdfOutputFile(context: Context, baseName: String, suffix: String = "pdf"): File {
    val clean = baseName.removeSuffix(".pdf")
        .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
        .ifBlank { "output" }
    val dir = context.getExternalFilesDir(null) ?: context.filesDir
    return File(dir, "$clean.$suffix")
}

private fun getPdfPageCount(context: Context, uri: Uri): Int {
    return try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        } ?: 0
    } catch (_: Exception) {
        0
    }
}

private fun displayNameFromUri(uri: Uri): String {
    return uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
}

/**
 * 1) ادغام چند فایل PDF در یک فایل واحد
 */
@Composable
fun PdfMergeToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    val selectedUris = remember { mutableStateListOf<Uri>() }
    var outName by remember { mutableStateOf("merged_document") }
    var statusText by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris.clear()
            selectedUris.addAll(uris)
            statusText = if (isRtl) "${uris.size} فایل انتخاب شد" else "${uris.size} file(s) selected"
        }
    }

    fun mergeNow() {
        if (selectedUris.size < 2) {
            Toast.makeText(
                context,
                if (isRtl) "حداقل ۲ فایل PDF انتخاب کنید" else "Select at least 2 PDF files",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        try {
            val outDoc = PdfDocument()
            var outPageNum = 1

            selectedUris.forEach { uri ->
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val bmp = Bitmap.createBitmap(
                                    (page.width * 2).coerceAtMost(1600),
                                    (page.height * 2).coerceAtMost(2200),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val info = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, outPageNum++).create()
                                val outPage = outDoc.startPage(info)
                                outPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                                outDoc.finishPage(outPage)
                                bmp.recycle()
                            }
                        }
                    }
                }
            }

            val outFile = safePdfOutputFile(context, outName)
            FileOutputStream(outFile).use { outDoc.writeTo(it) }
            outDoc.close()

            statusText = if (isRtl) "ذخیره شد: ${outFile.name} (${outPageNum - 1} صفحه)"
            else "Saved: ${outFile.name} (${outPageNum - 1} pages)"
            Toast.makeText(context, statusText, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            statusText = "Error: ${e.message}"
        }
    }

    PdfToolCard(
        title = if (isRtl) "ادغام چند فایل PDF" else "Merge PDF Files",
        subtitle = if (isRtl) "چند فایل PDF را انتخاب و در یک فایل ترکیب کنید" else "Combine multiple PDFs into one",
        palette = palette
    ) {
        PdfToolOutlineBtn(if (isRtl) "انتخاب فایل‌های PDF" else "Select PDF Files", palette) {
            picker.launch(arrayOf("application/pdf"))
        }
        if (selectedUris.isNotEmpty()) {
            selectedUris.forEachIndexed { i, uri ->
                Text(
                    text = "${i + 1}. ${displayNameFromUri(uri)}",
                    color = palette.textMuted,
                    fontSize = 11.5.sp
                )
            }
        }
        OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            singleLine = true,
            label = { Text(if (isRtl) "نام فایل خروجی" else "Output filename") },
            modifier = Modifier.fillMaxWidth()
        )
        PdfToolPrimaryBtn(if (isRtl) "ادغام و ذخیره PDF" else "Merge & Save PDF") { mergeNow() }
        if (statusText.isNotEmpty()) {
            Text(statusText, color = ToolsPdfAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * 2) تقسیم / استخراج بازه‌ای از صفحات PDF
 */
@Composable
fun PdfSplitToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var pdfUri by remember { mutableStateOf<Uri?>(null) }
    var totalPages by remember { mutableStateOf(0) }
    var fromPage by remember { mutableStateOf("1") }
    var toPage by remember { mutableStateOf("1") }
    var statusText by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pdfUri = uri
            totalPages = getPdfPageCount(context, uri)
            fromPage = "1"
            toPage = totalPages.coerceAtLeast(1).toString()
            statusText = if (isRtl) "تعداد صفحات: $totalPages" else "Total pages: $totalPages"
        }
    }

    PdfToolCard(
        title = if (isRtl) "تقسیم و استخراج صفحات PDF" else "Split / Extract PDF",
        subtitle = if (isRtl) "بازه دلخواه صفحات را به یک فایل PDF جدید تبدیل کنید" else "Extract a page range to a new PDF",
        palette = palette
    ) {
        PdfToolOutlineBtn(if (isRtl) "انتخاب فایل PDF" else "Select PDF", palette) {
            picker.launch(arrayOf("application/pdf"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = fromPage,
                onValueChange = { fromPage = it.filter(Char::isDigit) },
                label = { Text(if (isRtl) "از صفحه" else "From") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = toPage,
                onValueChange = { toPage = it.filter(Char::isDigit) },
                label = { Text(if (isRtl) "تا صفحه" else "To") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        PdfToolPrimaryBtn(if (isRtl) "استخراج و ذخیره" else "Extract & Save") {
            val uri = pdfUri ?: return@PdfToolPrimaryBtn
            val start = (fromPage.toIntOrNull() ?: 1).coerceIn(1, totalPages.coerceAtLeast(1))
            val end = (toPage.toIntOrNull() ?: start).coerceIn(start, totalPages.coerceAtLeast(1))
            PdfMergeSplitEngine.splitRangeToNewPdf(
                context = context,
                sourceUri = uri,
                outputBaseName = displayNameFromUri(uri),
                fromPage1Based = start,
                toPage1Based = end,
                isRtl = isRtl
            )
        }
        if (statusText.isNotEmpty()) {
            Text(statusText, color = ToolsPdfAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * 3) تبدیل چند تصویر به یک فایل PDF چندصفحه‌ای A4
 */
@Composable
fun ImagesToPdfToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    val imageUris = remember { mutableStateListOf<Uri>() }
    var outName by remember { mutableStateOf("images_scan") }
    var scanFilter by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            imageUris.clear()
            imageUris.addAll(uris)
            statusText = if (isRtl) "${uris.size} تصویر انتخاب شد" else "${uris.size} image(s) selected"
        }
    }

    PdfToolCard(
        title = if (isRtl) "تبدیل عکس‌ها به PDF" else "Images to PDF",
        subtitle = if (isRtl) "ساخت فایل PDF چندصفحه‌ای A4 همراه با فیلتر اسکن" else "Combine photos into an A4 PDF with scan filter",
        palette = palette
    ) {
        PdfToolOutlineBtn(if (isRtl) "انتخاب تصاویر" else "Select Images", palette) {
            picker.launch(arrayOf("image/*"))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = scanFilter,
                onCheckedChange = { scanFilter = it },
                colors = CheckboxDefaults.colors(checkedColor = ToolsPdfAccent)
            )
            Text(
                if (isRtl) "اعمال فیلتر اسکن سیاه‌وسفید" else "Apply B&W scan filter",
                color = palette.text,
                fontSize = 12.5.sp
            )
        }
        OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            singleLine = true,
            label = { Text(if (isRtl) "نام فایل PDF" else "PDF filename") },
            modifier = Modifier.fillMaxWidth()
        )
        PdfToolPrimaryBtn(if (isRtl) "ساخت PDF" else "Create PDF") {
            if (imageUris.isEmpty()) return@PdfToolPrimaryBtn
            val bitmaps = imageUris.mapNotNull { uri ->
                try {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                } catch (_: Exception) {
                    null
                }
            }
            PdfExportEngine.imagesToMultiPagePdf(
                context = context,
                outputName = outName,
                bitmaps = bitmaps,
                applyScanFilter = scanFilter,
                isRtl = isRtl
            )
            bitmaps.forEach { it.recycle() }
        }
        if (statusText.isNotEmpty()) {
            Text(statusText, color = ToolsPdfAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * 4) تبدیل صفحات PDF به تصاویر PNG
 */
@Composable
fun PdfToImagesToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var pdfUri by remember { mutableStateOf<Uri?>(null) }
    var totalPages by remember { mutableStateOf(0) }
    var maxPages by remember { mutableStateOf("5") }
    var statusText by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pdfUri = uri
            totalPages = getPdfPageCount(context, uri)
            maxPages = totalPages.coerceAtLeast(1).toString()
            statusText = if (isRtl) "تعداد صفحات: $totalPages" else "Total pages: $totalPages"
        }
    }

    PdfToolCard(
        title = if (isRtl) "تبدیل PDF به تصاویر PNG" else "PDF to PNG Images",
        subtitle = if (isRtl) "ذخیره صفحات PDF به‌صورت عکس‌های مجزا" else "Export PDF pages as PNG files",
        palette = palette
    ) {
        PdfToolOutlineBtn(if (isRtl) "انتخاب فایل PDF" else "Select PDF", palette) {
            picker.launch(arrayOf("application/pdf"))
        }
        OutlinedTextField(
            value = maxPages,
            onValueChange = { maxPages = it.filter(Char::isDigit) },
            singleLine = true,
            label = { Text(if (isRtl) "تعداد صفحات برای خروجی" else "Pages to export") },
            modifier = Modifier.fillMaxWidth()
        )
        PdfToolPrimaryBtn(if (isRtl) "تبدیل به PNG" else "Convert to PNG") {
            val uri = pdfUri ?: return@PdfToolPrimaryBtn
            try {
                val limit = (maxPages.toIntOrNull() ?: 1).coerceIn(1, totalPages.coerceAtLeast(1))
                val base = displayNameFromUri(uri).removeSuffix(".pdf")
                    .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
                    .ifBlank { "page" }
                val dir = context.getExternalFilesDir(null) ?: context.filesDir
                var savedCount = 0

                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (i in 0 until limit.coerceAtMost(renderer.pageCount)) {
                            renderer.openPage(i).use { page ->
                                val bmp = Bitmap.createBitmap(
                                    (page.width * 2).coerceAtMost(1800),
                                    (page.height * 2).coerceAtMost(2400),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val outFile = File(dir, "${base}_p${i + 1}.png")
                                FileOutputStream(outFile).use {
                                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                                }
                                bmp.recycle()
                                savedCount++
                            }
                        }
                    }
                }
                statusText = if (isRtl) "$savedCount تصویر PNG ذخیره شد." else "Saved $savedCount PNG image(s)."
                Toast.makeText(context, statusText, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                statusText = "Error: ${e.message}"
            }
        }
        if (statusText.isNotEmpty()) {
            Text(statusText, color = ToolsPdfAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * 5) چرخش تمام صفحات یک فایل PDF
 */
@Composable
fun PdfRotateToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var pdfUri by remember { mutableStateOf<Uri?>(null) }
    var angleDeg by remember { mutableStateOf(90f) }
    var statusText by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pdfUri = uri
            statusText = displayNameFromUri(uri)
        }
    }

    PdfToolCard(
        title = if (isRtl) "چرخش صفحات PDF" else "Rotate PDF Pages",
        subtitle = if (isRtl) "تمام صفحات را با زاویه دلخواه چرخانده و ذخیره کنید" else "Rotate all pages and save a new PDF",
        palette = palette
    ) {
        PdfToolOutlineBtn(if (isRtl) "انتخاب فایل PDF" else "Select PDF", palette) {
            picker.launch(arrayOf("application/pdf"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(90f, 180f, 270f).forEach { deg ->
                val active = angleDeg == deg
                Surface(
                    onClick = { angleDeg = deg },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) ToolsPdfAccent.copy(alpha = 0.25f) else palette.surface,
                    modifier = Modifier.border(
                        1.dp,
                        if (active) ToolsPdfAccent else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                ) {
                    Text(
                        text = "${deg.toInt()}°",
                        color = if (active) ToolsPdfAccent else palette.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
        PdfToolPrimaryBtn(if (isRtl) "اعمال چرخش و ذخیره" else "Rotate & Save") {
            val uri = pdfUri ?: return@PdfToolPrimaryBtn
            try {
                val outDoc = PdfDocument()
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val raw = Bitmap.createBitmap(
                                    (page.width * 2).coerceAtMost(1600),
                                    (page.height * 2).coerceAtMost(2200),
                                    Bitmap.Config.ARGB_8888
                                )
                                raw.eraseColor(android.graphics.Color.WHITE)
                                page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val matrix = Matrix().apply { postRotate(angleDeg) }
                                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                                if (rotated !== raw) raw.recycle()

                                val info = PdfDocument.PageInfo.Builder(rotated.width, rotated.height, i + 1).create()
                                val outPage = outDoc.startPage(info)
                                outPage.canvas.drawBitmap(rotated, 0f, 0f, null)
                                outDoc.finishPage(outPage)
                                rotated.recycle()
                            }
                        }
                    }
                }
                val outFile = safePdfOutputFile(context, displayNameFromUri(uri) + "_rot${angleDeg.toInt()}")
                FileOutputStream(outFile).use { outDoc.writeTo(it) }
                outDoc.close()
                statusText = if (isRtl) "ذخیره شد: ${outFile.name}" else "Saved: ${outFile.name}"
                Toast.makeText(context, statusText, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                statusText = "Error: ${e.message}"
            }
        }
        if (statusText.isNotEmpty()) {
            Text(statusText, color = ToolsPdfAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * 6) افزودن واترمارک متنی روی تمام صفحات PDF
 */
@Composable
fun PdfWatermarkToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var pdfUri by remember { mutableStateOf<Uri?>(null) }
    var wmText by remember { mutableStateOf(if (isRtl) "محرمانه" else "CONFIDENTIAL") }
    var alphaVal by remember { mutableStateOf(0.18f) }
    var statusText by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pdfUri = uri
            statusText = displayNameFromUri(uri)
        }
    }

    PdfToolCard(
        title = if (isRtl) "افزودن واترمارک به PDF" else "Add Watermark to PDF",
        subtitle = if (isRtl) "درج متن شفاف روی تمام صفحات فایل" else "Stamp a diagonal watermark on every page",
        palette = palette
    ) {
        PdfToolOutlineBtn(if (isRtl) "انتخاب فایل PDF" else "Select PDF", palette) {
            picker.launch(arrayOf("application/pdf"))
        }
        OutlinedTextField(
            value = wmText,
            onValueChange = { wmText = it },
            singleLine = true,
            label = { Text(if (isRtl) "متن واترمارک" else "Watermark text") },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = (if (isRtl) "شفافیت: " else "Opacity: ") + "${(alphaVal * 100).toInt()}%",
            color = palette.textMuted,
            fontSize = 12.sp
        )
        Slider(
            value = alphaVal,
            onValueChange = { alphaVal = it },
            valueRange = 0.05f..0.5f,
            colors = SliderDefaults.colors(thumbColor = ToolsPdfAccent, activeTrackColor = ToolsPdfAccent)
        )
        PdfToolPrimaryBtn(if (isRtl) "اعمال واترمارک و ذخیره" else "Apply & Save") {
            val uri = pdfUri ?: return@PdfToolPrimaryBtn
            if (wmText.isBlank()) return@PdfToolPrimaryBtn
            try {
                val outDoc = PdfDocument()
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val bmp = Bitmap.createBitmap(
                                    (page.width * 2).coerceAtMost(1600),
                                    (page.height * 2).coerceAtMost(2200),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val info = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, i + 1).create()
                                val outPage = outDoc.startPage(info)
                                val c: Canvas = outPage.canvas
                                c.drawBitmap(bmp, 0f, 0f, null)

                                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = android.graphics.Color.argb((alphaVal * 255).toInt(), 185, 28, 28)
                                    textSize = (bmp.width * 0.09f).coerceAtLeast(42f)
                                    textAlign = Paint.Align.CENTER
                                    isFakeBoldText = true
                                }
                                c.save()
                                c.rotate(-32f, bmp.width / 2f, bmp.height / 2f)
                                c.drawText(wmText.trim(), bmp.width / 2f, bmp.height / 2f, wmPaint)
                                c.restore()

                                outDoc.finishPage(outPage)
                                bmp.recycle()
                            }
                        }
                    }
                }
                val outFile = safePdfOutputFile(context, displayNameFromUri(uri) + "_wm")
                FileOutputStream(outFile).use { outDoc.writeTo(it) }
                outDoc.close()
                statusText = if (isRtl) "ذخیره شد: ${outFile.name}" else "Saved: ${outFile.name}"
                Toast.makeText(context, statusText, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                statusText = "Error: ${e.message}"
            }
        }
        if (statusText.isNotEmpty()) {
            Text(statusText, color = ToolsPdfAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * 7) تبدیل داده‌های CSV به جدول واقعی inside PDF
 */
@Composable
fun CsvToPdfToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var csv by remember { mutableStateOf("Item,Qty,Price\nLaptop,2,950\nMouse,5,25\nKeyboard,3,60") }
    var fileName by remember { mutableStateOf("table_report") }

    PdfToolCard(
        title = if (isRtl) "تبدیل CSV به جدول PDF" else "CSV to PDF Table",
        subtitle = if (isRtl) "ساخت فایل PDF جدولی از متن CSV" else "Generate a clean A4 table PDF from CSV",
        palette = palette
    ) {
        OutlinedTextField(
            value = fileName,
            onValueChange = { fileName = it },
            singleLine = true,
            label = { Text(if (isRtl) "نام فایل خروجی" else "Output filename") },
            modifier = Modifier.fillMaxWidth()
        )
        BasicTextField(
            value = csv,
            onValueChange = { csv = it },
            cursorBrush = SolidColor(ToolsPdfAccent),
            textStyle = TextStyle(color = palette.text, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 120.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                .padding(10.dp)
        )
        PdfToolPrimaryBtn(if (isRtl) "ساخت جدول PDF" else "Export Table PDF") {
            val rows = csv.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
                line.split(",").map { it.trim().removeSurrounding("\"") }
            }
            if (rows.isEmpty()) return@PdfToolPrimaryBtn
            try {
                val doc = PdfDocument()
                val pageW = 595
                val pageH = 842
                val margin = 32f
                val maxCols = rows.maxOf { it.size }.coerceAtLeast(1)
                val colW = (pageW - margin * 2) / maxCols
                val rowH = 26f

                val borderPaint = Paint().apply {
                    color = android.graphics.Color.LTGRAY
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
                val headerBgPaint = Paint().apply {
                    color = android.graphics.Color.rgb(243, 244, 246)
                    style = Paint.Style.FILL
                }
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.BLACK
                    textSize = 11f
                }

                var pageNum = 1
                var info = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                var page = doc.startPage(info)
                var canvas = page.canvas
                var y = 48f

                rows.forEachIndexed { rIdx, cols ->
                    if (y + rowH > pageH - 36f) {
                        doc.finishPage(page)
                        pageNum++
                        info = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                        page = doc.startPage(info)
                        canvas = page.canvas
                        y = 48f
                    }
                    textPaint.isFakeBoldText = rIdx == 0
                    for (cIdx in 0 until maxCols) {
                        val x = margin + cIdx * colW
                        if (rIdx == 0) canvas.drawRect(x, y, x + colW, y + rowH, headerBgPaint)
                        canvas.drawRect(x, y, x + colW, y + rowH, borderPaint)
                        val cellText = cols.getOrNull(cIdx).orEmpty().take(18)
                        canvas.drawText(cellText, x + 6f, y + 17f, textPaint)
                    }
                    y += rowH
                }
                doc.finishPage(page)
                val outFile = safePdfOutputFile(context, fileName)
                FileOutputStream(outFile).use { doc.writeTo(it) }
                doc.close()
                Toast.makeText(
                    context,
                    if (isRtl) "جدول PDF ذخیره شد: ${outFile.name}" else "Saved: ${outFile.name}",
                    Toast.LENGTH_SHORT
                ).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun PdfToolCard(
    title: String,
    subtitle: String,
    palette: AppPalette,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = palette.textMuted, fontSize = 11.5.sp)
        }
        content()
    }
}

@Composable
private fun PdfToolPrimaryBtn(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = ToolsPdfAccent),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun PdfToolOutlineBtn(label: String, palette: AppPalette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = palette.surface,
        modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(8.dp))
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
