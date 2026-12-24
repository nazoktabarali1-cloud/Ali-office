package com.office.suite.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.itextpdf.html2pdf.ConverterProperties
import com.itextpdf.html2pdf.HtmlConverter
import com.itextpdf.io.image.ImageDataFactory
import com.itextpdf.kernel.geom.PageSize
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.Image
import com.itextpdf.layout.element.Paragraph
import io.legere.pdfiumandroid.PdfiumCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.hslf.usermodel.HSLFSlideShow
import org.apache.poi.hslf.usermodel.HSLFTextShape
import org.apache.poi.hwpf.HWPFDocument
import org.apache.poi.hwpf.extractor.WordExtractor
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xslf.usermodel.XMLSlideShow
import org.apache.poi.xslf.usermodel.XSLFTextShape
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.Locale

/**
 * موتور سنگین تبدیل فایل‌های Ali Office:
 * - Apache POI (Word / Excel / PowerPoint)
 * - iText 8 + pdfHTML (HTML/CSS/Markdown/Office -> PDF)
 * - PDFium (PDF -> High-Res PNG/JPG)
 * - CommonMark + GFM Tables (Markdown -> HTML/PDF)
 */
object ConverterHeavyEngine {

    private fun outDir(context: Context): File =
        (context.getExternalFilesDir(null) ?: context.filesDir).apply { mkdirs() }

    private fun outFile(context: Context, baseName: String, ext: String): File {
        val safe = baseName
            .substringBeforeLast('.')
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .ifBlank { "converted" }
        return File(outDir(context), "$safe.$ext")
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun wrapHtmlPage(
        title: String,
        bodyHtml: String,
        isRtl: Boolean = true,
        extraCss: String = ""
    ): String {
        val dir = if (isRtl) "rtl" else "ltr"
        val align = if (isRtl) "right" else "left"
        return """
            <!DOCTYPE html>
            <html dir="$dir">
            <head>
              <meta charset="UTF-8" />
              <title>${escapeHtml(title)}</title>
              <style>
                body {
                  font-family: sans-serif;
                  direction: $dir;
                  text-align: $align;
                  color: #111827;
                  font-size: 12pt;
                  line-height: 1.6;
                  margin: 24px;
                }
                h1 { font-size: 20pt; margin: 12px 0 8px; color: #0f172a; }
                h2 { font-size: 15pt; margin: 10px 0 6px; color: #1e293b; }
                p { margin: 4px 0 8px; }
                table {
                  width: 100%;
                  border-collapse: collapse;
                  margin: 12px 0;
                  font-size: 10pt;
                }
                th, td {
                  border: 1px solid #cbd5e1;
                  padding: 6px 8px;
                  text-align: $align;
                  vertical-align: top;
                }
                th { background-color: #f1f5f9; font-weight: bold; }
                .slide-card {
                  border: 1px solid #cbd5e1;
                  border-radius: 8px;
                  padding: 20px 24px;
                  margin-bottom: 16px;
                  page-break-after: always;
                }
                .slide-num {
                  font-size: 9pt;
                  color: #64748b;
                  margin-top: 12px;
                }
                $extraCss
              </style>
            </head>
            <body>
              $bodyHtml
            </body>
            </html>
        """.trimIndent()
    }

    // -------------------------------------------------------------------------
    // ۱) HTML / Markdown / TXT -> PDF (iText 8 pdfHTML)
    // -------------------------------------------------------------------------

    suspend fun htmlToPdf(
        context: Context,
        htmlContent: String,
        outputName: String = "Html_Document"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = outFile(context, outputName, "pdf")
            val props = ConverterProperties()
            FileOutputStream(target).use { fos ->
                HtmlConverter.convertToPdf(htmlContent, fos, props)
            }
            target
        }
    }

    suspend fun markdownToHtmlFile(
        context: Context,
        markdown: String,
        outputName: String = "Markdown_Doc",
        isRtl: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val extensions = listOf(TablesExtension.create())
            val parser = Parser.builder().extensions(extensions).build()
            val renderer = HtmlRenderer.builder().extensions(extensions).build()
            val bodyHtml = renderer.render(parser.parse(markdown))
            val fullHtml = wrapHtmlPage(outputName, bodyHtml, isRtl)
            val target = outFile(context, outputName, "html")
            target.writeText(fullHtml, Charsets.UTF_8)
            target
        }
    }

    suspend fun markdownToPdf(
        context: Context,
        markdown: String,
        outputName: String = "Markdown_Doc",
        isRtl: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val extensions = listOf(TablesExtension.create())
            val parser = Parser.builder().extensions(extensions).build()
            val renderer = HtmlRenderer.builder().extensions(extensions).build()
            val bodyHtml = renderer.render(parser.parse(markdown))
            val fullHtml = wrapHtmlPage(outputName, bodyHtml, isRtl)
            val target = outFile(context, outputName, "pdf")
            FileOutputStream(target).use { fos ->
                HtmlConverter.convertToPdf(fullHtml, fos, ConverterProperties())
            }
            target
        }
    }

    suspend fun textUriToPdf(
        context: Context,
        uri: Uri,
        outputName: String = "Text_Document"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: throw IllegalStateException("Cannot read text file")

            val target = outFile(context, outputName, "pdf")
            PdfDocument(PdfWriter(target)).use { pdfDoc ->
                Document(pdfDoc).use { doc ->
                    text.split("\n").forEach { line ->
                        doc.add(Paragraph(line.ifEmpty { " " }).setFontSize(11.5f))
                    }
                }
            }
            target
        }
    }

    // -------------------------------------------------------------------------
    // ۲) Word (DOCX / DOC) -> PDF
    // -------------------------------------------------------------------------

    suspend fun wordToPdf(
        context: Context,
        uri: Uri,
        fileName: String,
        isRtl: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val isLegacyDoc = fileName.lowercase(Locale.US).endsWith(".doc") &&
                !fileName.lowercase(Locale.US).endsWith(".docx")

            val sb = StringBuilder()
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (isLegacyDoc) {
                    HWPFDocument(stream).use { doc ->
                        WordExtractor(doc).paragraphText.forEach { raw ->
                            val line = raw.replace("\r", "").trim()
                            if (line.isNotEmpty()) sb.append("<p>").append(escapeHtml(line)).append("</p>\n")
                        }
                    }
                } else {
                    XWPFDocument(stream).use { doc ->
                        doc.paragraphs.forEach { p ->
                            val txt = p.text.orEmpty().trim()
                            if (txt.isEmpty()) return@forEach
                            val style = p.style?.lowercase(Locale.US).orEmpty()
                            when {
                                style.contains("heading1") || style.contains("heading 1") ->
                                    sb.append("<h1>").append(escapeHtml(txt)).append("</h1>\n")
                                style.contains("heading2") || style.contains("heading 2") ->
                                    sb.append("<h2>").append(escapeHtml(txt)).append("</h2>\n")
                                p.numID != null ->
                                    sb.append("<p>• ").append(escapeHtml(txt)).append("</p>\n")
                                else ->
                                    sb.append("<p>").append(escapeHtml(txt)).append("</p>\n")
                            }
                        }

                        doc.tables.forEach { table ->
                            sb.append("<table>")
                            table.rows.forEachIndexed { rIdx, row ->
                                sb.append("<tr>")
                                val tag = if (rIdx == 0) "th" else "td"
                                row.tableCells.forEach { cell ->
                                    sb.append("<$tag>").append(escapeHtml(cell.text.trim())).append("</$tag>")
                                }
                                sb.append("</tr>")
                            }
                            sb.append("</table>")
                        }
                    }
                }
            } ?: throw IllegalStateException("Cannot open Word file")

            val html = wrapHtmlPage(fileName, sb.toString(), isRtl)
            val target = outFile(context, fileName, "pdf")
            FileOutputStream(target).use { fos ->
                HtmlConverter.convertToPdf(html, fos, ConverterProperties())
            }
            target
        }
    }

    // -------------------------------------------------------------------------
    // ۳) Excel (XLSX / XLS) -> PDF & CSV, and CSV -> XLSX
    // -------------------------------------------------------------------------

    suspend fun excelToPdf(
        context: Context,
        uri: Uri,
        fileName: String,
        isRtl: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val sb = StringBuilder()
            val formatter = DataFormatter(Locale.US)

            context.contentResolver.openInputStream(uri)?.use { stream ->
                WorkbookFactory.create(stream).use { wb ->
                    for (sIdx in 0 until wb.numberOfSheets) {
                        val sheet = wb.getSheetAt(sIdx)
                        sb.append("<h2>").append(escapeHtml(sheet.sheetName)).append("</h2>\n")
                        sb.append("<table>")
                        sheet.forEachIndexed { rIdx, row ->
                            val lastCol = row.lastCellNum.toInt().coerceAtLeast(0)
                            if (lastCol == 0) return@forEachIndexed
                            sb.append("<tr>")
                            val tag = if (rIdx == 0) "th" else "td"
                            for (c in 0 until lastCol) {
                                val cell = row.getCell(c)
                                val valStr = if (cell != null) formatter.formatCellValue(cell) else ""
                                sb.append("<$tag>").append(escapeHtml(valStr)).append("</$tag>")
                            }
                            sb.append("</tr>")
                        }
                        sb.append("</table>\n")
                    }
                }
            } ?: throw IllegalStateException("Cannot open Excel file")

            val html = wrapHtmlPage(
                fileName,
                sb.toString(),
                isRtl,
                extraCss = "@page { size: A4 landscape; margin: 16px; }"
            )
            val target = outFile(context, fileName, "pdf")
            FileOutputStream(target).use { fos ->
                HtmlConverter.convertToPdf(html, fos, ConverterProperties())
            }
            target
        }
    }

    suspend fun excelToCsv(
        context: Context,
        uri: Uri,
        fileName: String,
        sheetIndex: Int = 0
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val sb = StringBuilder()
            // UTF-8 BOM برای نمایش صحیح حروف فارسی در Microsoft Excel
            sb.append('\uFEFF')
            val formatter = DataFormatter(Locale.US)

            context.contentResolver.openInputStream(uri)?.use { stream ->
                WorkbookFactory.create(stream).use { wb ->
                    val safeIdx = sheetIndex.coerceIn(0, (wb.numberOfSheets - 1).coerceAtLeast(0))
                    val sheet = wb.getSheetAt(safeIdx)
                    for (row in sheet) {
                        val lastCol = row.lastCellNum.toInt().coerceAtLeast(0)
                        val values = (0 until lastCol).map { c ->
                            val raw = row.getCell(c)?.let { formatter.formatCellValue(it) }.orEmpty()
                            if (raw.contains(",") || raw.contains("\"") || raw.contains("\n")) {
                                "\"${raw.replace("\"", "\"\"")}\""
                            } else raw
                        }
                        sb.append(values.joinToString(",")).append("\n")
                    }
                }
            } ?: throw IllegalStateException("Cannot open Excel file")

            val target = outFile(context, fileName, "csv")
            target.writeText(sb.toString(), Charsets.UTF_8)
            target
        }
    }

    suspend fun csvToXlsx(
        context: Context,
        uri: Uri,
        fileName: String,
        delimiter: String = ","
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val wb = XSSFWorkbook()
            val sheet = wb.createSheet("Sheet1")

            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
                    lines.forEachIndexed { rowIdx, rawLine ->
                        val line = rawLine.removePrefix("\uFEFF")
                        val row = sheet.createRow(rowIdx)
                        val cols = parseCsvLine(line, delimiter.firstOrNull() ?: ',')
                        cols.forEachIndexed { colIdx, value ->
                            val cell = row.createCell(colIdx)
                            val num = value.toDoubleOrNull()
                            if (num != null) cell.setCellValue(num) else cell.setCellValue(value)
                        }
                    }
                }
            } ?: throw IllegalStateException("Cannot open CSV file")

            val target = outFile(context, fileName, "xlsx")
            FileOutputStream(target).use { wb.write(it) }
            wb.close()
            target
        }
    }

    private fun parseCsvLine(line: String, delim: Char): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else inQuotes = !inQuotes
                }
                ch == delim && !inQuotes -> {
                    result.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString().trim())
        return result
    }

    // -------------------------------------------------------------------------
    // ۴) PowerPoint (PPTX / PPT) -> PDF
    // -------------------------------------------------------------------------

    suspend fun slidesToPdf(
        context: Context,
        uri: Uri,
        fileName: String,
        isRtl: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val isLegacyPpt = fileName.lowercase(Locale.US).endsWith(".ppt") &&
                !fileName.lowercase(Locale.US).endsWith(".pptx")

            val sb = StringBuilder()
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (isLegacyPpt) {
                    HSLFSlideShow(stream).use { ppt ->
                        ppt.slides.forEachIndexed { idx, slide ->
                            sb.append("<div class=\"slide-card\">")
                            val texts = slide.shapes.filterIsInstance<HSLFTextShape>()
                                .mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
                            val title = texts.firstOrNull() ?: "Slide ${idx + 1}"
                            sb.append("<h1>").append(escapeHtml(title)).append("</h1>")
                            texts.drop(1).forEach { t ->
                                sb.append("<p>").append(escapeHtml(t).replace("\n", "<br/>")).append("</p>")
                            }
                            sb.append("<div class=\"slide-num\">${idx + 1} / ${ppt.slides.size}</div></div>")
                        }
                    }
                } else {
                    XMLSlideShow(stream).use { pptx ->
                        pptx.slides.forEachIndexed { idx, slide ->
                            sb.append("<div class=\"slide-card\">")
                            val texts = slide.shapes.filterIsInstance<XSLFTextShape>()
                                .mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
                            val title = texts.firstOrNull() ?: "Slide ${idx + 1}"
                            sb.append("<h1>").append(escapeHtml(title)).append("</h1>")
                            texts.drop(1).forEach { t ->
                                sb.append("<p>").append(escapeHtml(t).replace("\n", "<br/>")).append("</p>")
                            }
                            sb.append("<div class=\"slide-num\">${idx + 1} / ${pptx.slides.size}</div></div>")
                        }
                    }
                }
            } ?: throw IllegalStateException("Cannot open PowerPoint file")

            val html = wrapHtmlPage(
                fileName,
                sb.toString(),
                isRtl,
                extraCss = "@page { size: A4 landscape; margin: 18px; }"
            )
            val target = outFile(context, fileName, "pdf")
            FileOutputStream(target).use { fos ->
                HtmlConverter.convertToPdf(html, fos, ConverterProperties())
            }
            target
        }
    }

    // -------------------------------------------------------------------------
    // ۵) تصاویر ↔ PDF و PDF -> TXT
    // -------------------------------------------------------------------------

    suspend fun imagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        outputName: String = "Images_Merged"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (imageUris.isEmpty()) throw IllegalArgumentException("No images selected")
            val target = outFile(context, outputName, "pdf")
            PdfDocument(PdfWriter(target)).use { pdfDoc ->
                Document(pdfDoc, PageSize.A4).use { doc ->
                    doc.setMargins(18f, 18f, 18f, 18f)
                    imageUris.forEachIndexed { idx, uri ->
                        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                            val buffer = ByteArrayOutputStream()
                            input.copyTo(buffer)
                            buffer.toByteArray()
                        } ?: return@forEachIndexed

                        val img = Image(ImageDataFactory.create(bytes)).apply {
                            setAutoScale(true)
                        }
                        if (idx > 0) doc.add(com.itextpdf.layout.element.AreaBreak())
                        doc.add(img)
                    }
                }
            }
            target
        }
    }

    suspend fun pdfToImages(
        context: Context,
        uri: Uri,
        baseName: String = "PdfPage",
        asPng: Boolean = true,
        scale: Float = 2.0f,
        maxPages: Int = 20
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            val core = PdfiumCore(context)
            val outputs = mutableListOf<File>()
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val doc = core.newDocument(pfd)
                try {
                    val count = core.getPageCount(doc).coerceAtMost(maxPages)
                    for (i in 0 until count) {
                        core.openPage(doc, i)
                        val w = (core.getPageWidthPoint(doc, i) * scale).toInt().coerceIn(200, 3600)
                        val h = (core.getPageHeightPoint(doc, i) * scale).toInt().coerceIn(200, 3600)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        core.renderPageBitmap(doc, bmp, i, 0, 0, w, h, true)

                        val ext = if (asPng) "png" else "jpg"
                        val file = outFile(context, "${baseName}_p${i + 1}", ext)
                        FileOutputStream(file).use { fos ->
                            val fmt = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                            bmp.compress(fmt, if (asPng) 100 else 92, fos)
                        }
                        bmp.recycle()
                        outputs.add(file)
                    }
                } finally {
                    core.closeDocument(doc)
                }
            } ?: throw IllegalStateException("Cannot open PDF file")
            outputs
        }
    }

    suspend fun pdfToTextFile(
        context: Context,
        uri: Uri,
        outputName: String = "Extracted_Text"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = File(context.cacheDir, "conv_pdf_${System.currentTimeMillis()}.pdf")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Cannot open PDF file")

            try {
                val sb = StringBuilder()
                PdfDocument(PdfReader(temp)).use { doc ->
                    for (i in 1..doc.numberOfPages) {
                        sb.append("--- Page $i ---\n")
                            .append(PdfTextExtractor.getTextFromPage(doc.getPage(i)).trim())
                            .append("\n\n")
                    }
                }
                val target = outFile(context, outputName, "txt")
                target.writeText(sb.toString().trim(), Charsets.UTF_8)
                target
            } finally {
                temp.delete()
            }
        }
    }

    /**
     * اشتراک‌گذاری ایمن فایل خروجی با FileProvider
     */
    fun shareFile(context: Context, file: File, mimeType: String) {
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }
}
