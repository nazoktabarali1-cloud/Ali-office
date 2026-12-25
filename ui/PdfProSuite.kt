package com.office.suite.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import com.itextpdf.forms.PdfAcroForm
import com.itextpdf.forms.fields.TextFormFieldBuilder
import com.itextpdf.html2pdf.ConverterProperties
import com.itextpdf.html2pdf.HtmlConverter
import com.itextpdf.io.font.constants.StandardFonts
import com.itextpdf.io.image.ImageDataFactory
import com.itextpdf.kernel.colors.DeviceRgb
import com.itextpdf.kernel.font.PdfFontFactory
import com.itextpdf.kernel.geom.PageSize
import com.itextpdf.kernel.geom.Rectangle
import com.itextpdf.kernel.pdf.CompressionConstants
import com.itextpdf.kernel.pdf.EncryptionConstants
import com.itextpdf.kernel.pdf.PdfArray
import com.itextpdf.kernel.pdf.PdfDictionary
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfName
import com.itextpdf.kernel.pdf.PdfNumber
import com.itextpdf.kernel.pdf.PdfOutline
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.PdfStream
import com.itextpdf.kernel.pdf.PdfString
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.ReaderProperties
import com.itextpdf.kernel.pdf.WriterProperties
import com.itextpdf.kernel.pdf.action.PdfAction
import com.itextpdf.kernel.pdf.annot.PdfLinkAnnotation
import com.itextpdf.kernel.pdf.annot.PdfTextAnnotation
import com.itextpdf.kernel.pdf.canvas.PdfCanvas
import com.itextpdf.kernel.pdf.canvas.PdfCanvasConstants
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor
import com.itextpdf.kernel.pdf.extgstate.PdfExtGState
import com.itextpdf.kernel.pdf.layer.PdfLayer
import com.itextpdf.kernel.pdf.navigation.PdfExplicitDestination
import com.itextpdf.kernel.pdf.xobject.PdfImageXObject
import com.itextpdf.kernel.utils.PdfMerger
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.AreaBreak
import com.itextpdf.layout.element.Image
import com.itextpdf.layout.element.Paragraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xslf.usermodel.XMLSlideShow
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class PdfCompareReport(
    val sameText: Boolean,
    val pageCountA: Int,
    val pageCountB: Int,
    val textDiffSummary: String,
    val diffPdfFile: File
)

data class PdfExtractedAssets(
    val images: List<File>,
    val fonts: List<File>,
    val links: List<String>,
    val textFile: File
)

data class PdfBookmarkEntry(
    val title: String,
    val pageNumber: Int
)

object PdfProSuiteEngine {

    private fun outDir(context: Context): File =
        (context.getExternalFilesDir(null) ?: context.filesDir).apply { mkdirs() }

    private fun outFile(context: Context, name: String, ext: String): File {
        val safe = name.substringBeforeLast('.')
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .ifBlank { "ali_office" }
        return File(outDir(context), "${safe}_${System.currentTimeMillis() % 100000}.$ext")
    }

    private fun copyUriToTemp(context: Context, uri: Uri, ext: String = "pdf"): File {
        val f = File(context.cacheDir, "pro_${System.nanoTime()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(f).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Cannot open input stream")
        return f
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun escapeRtf(s: String): String {
        val sb = StringBuilder()
        for (ch in s) {
            when {
                ch == '\\' || ch == '{' || ch == '}' -> sb.append('\\').append(ch)
                ch == '\n' -> sb.append("\\par\n")
                ch.code < 128 -> sb.append(ch)
                else -> sb.append("\\u").append(ch.code.toShort().toInt()).append('?')
            }
        }
        return sb.toString()
    }

    private fun extractPagesText(file: File, password: String? = null): List<String> {
        val props = ReaderProperties()
        if (!password.isNullOrEmpty()) props.setPassword(password.toByteArray(Charsets.UTF_8))
        val pages = mutableListOf<String>()
        PdfDocument(PdfReader(file.absolutePath, props)).use { doc ->
            for (i in 1..doc.numberOfPages) {
                pages.add(PdfTextExtractor.getTextFromPage(doc.getPage(i)).orEmpty().trim())
            }
        }
        return pages
    }

    private fun renderBitmapsFromFile(
        context: Context,
        pdfFile: File,
        scale: Float = 1.8f,
        maxPages: Int = 30
    ): List<Bitmap> {
        val list = mutableListOf<Bitmap>()
        val uri = Uri.fromFile(pdfFile)
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Cannot open ParcelFileDescriptor")
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(maxPages)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val w = (page.width * scale).toInt().coerceIn(200, 3200)
                        val h = (page.height * scale).toInt().coerceIn(200, 3200)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        list.add(bmp)
                    }
                }
            }
        }
        return list
    }

    // =========================================================================
    // 1) انکودرهای واقعی BMP / TIFF / GIF89a (خالص Kotlin)
    // =========================================================================

    private fun writeBitmapAsBmp(bmp: Bitmap, target: File) {
        val w = bmp.width
        val h = bmp.height
        val rowPad = (4 - (w * 3) % 4) % 4
        val dataSize = (w * 3 + rowPad) * h
        val fileSize = 54 + dataSize
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        val out = ByteArray(fileSize)
        out[0] = 'B'.code.toByte()
        out[1] = 'M'.code.toByte()
        writeIntLE(out, 2, fileSize)
        writeIntLE(out, 10, 54)
        writeIntLE(out, 14, 40)
        writeIntLE(out, 18, w)
        writeIntLE(out, 22, h)
        writeShortLE(out, 26, 1)
        writeShortLE(out, 28, 24)
        writeIntLE(out, 34, dataSize)
        writeIntLE(out, 38, 2835)
        writeIntLE(out, 42, 2835)

        var pos = 54
        for (y in h - 1 downTo 0) {
            val rowOff = y * w
            for (x in 0 until w) {
                val c = pixels[rowOff + x]
                out[pos++] = (c and 0xFF).toByte()
                out[pos++] = ((c shr 8) and 0xFF).toByte()
                out[pos++] = ((c shr 16) and 0xFF).toByte()
            }
            pos += rowPad
        }
        target.writeBytes(out)
    }

    private fun writeBitmapAsTiff(bmp: Bitmap, target: File) {
        val w = bmp.width
        val h = bmp.height
        val stripBytes = w * h * 3
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        val headerSize = 8 + 2 + (10 * 12) + 4 + 6 // 140
        val out = ByteArray(headerSize + stripBytes)
        out[0] = 'I'.code.toByte()
        out[1] = 'I'.code.toByte()
        writeShortLE(out, 2, 42)
        writeIntLE(out, 4, 8)
        writeShortLE(out, 8, 10)

        var p = 10
        fun putIfd(tag: Int, type: Int, count: Int, value: Int) {
            writeShortLE(out, p, tag); p += 2
            writeShortLE(out, p, type); p += 2
            writeIntLE(out, p, count); p += 4
            writeIntLE(out, p, value); p += 4
        }
        putIfd(256, 4, 1, w)             // ImageWidth
        putIfd(257, 4, 1, h)             // ImageLength
        putIfd(258, 3, 3, 134)           // BitsPerSample offset
        putIfd(259, 3, 1, 1)             // Compression = None
        putIfd(262, 3, 1, 2)             // Photometric = RGB
        putIfd(273, 4, 1, headerSize)    // StripOffsets
        putIfd(277, 3, 1, 3)             // SamplesPerPixel
        putIfd(278, 4, 1, h)             // RowsPerStrip
        putIfd(279, 4, 1, stripBytes)    // StripByteCounts
        putIfd(296, 3, 1, 1)             // ResolutionUnit
        writeIntLE(out, 130, 0)          // Next IFD = 0
        writeShortLE(out, 134, 8)
        writeShortLE(out, 136, 8)
        writeShortLE(out, 138, 8)

        var dst = headerSize
        for (c in pixels) {
            out[dst++] = ((c shr 16) and 0xFF).toByte()
            out[dst++] = ((c shr 8) and 0xFF).toByte()
            out[dst++] = (c and 0xFF).toByte()
        }
        target.writeBytes(out)
    }

    private fun writeBitmapsAsGif89a(bitmaps: List<Bitmap>, target: File, delayCs: Int = 100) {
        if (bitmaps.isEmpty()) return
        val w = bitmaps[0].width.coerceAtMost(1280)
        val h = bitmaps[0].height.coerceAtMost(1280)
        val bos = ByteArrayOutputStream()

        bos.write("GIF89a".toByteArray(Charsets.US_ASCII))
        bos.write(w and 0xFF); bos.write((w shr 8) and 0xFF)
        bos.write(h and 0xFF); bos.write((h shr 8) and 0xFF)
        bos.write(0xF7) // Global Color Table 256 colors
        bos.write(0x00)
        bos.write(0x00)

        // 3-3-2 RGB global palette
        for (i in 0 until 256) {
            val r = ((i shr 5) and 0x07) * 255 / 7
            val g = ((i shr 2) and 0x07) * 255 / 7
            val b = (i and 0x03) * 255 / 3
            bos.write(r); bos.write(g); bos.write(b)
        }

        if (bitmaps.size > 1) {
            bos.write(0x21); bos.write(0xFF); bos.write(0x0B)
            bos.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            bos.write(0x03); bos.write(0x01); bos.write(0x00); bos.write(0x00); bos.write(0x00)
        }

        for (raw in bitmaps) {
            val bmp = if (raw.width == w && raw.height == h) raw
            else Bitmap.createScaledBitmap(raw, w, h, true)

            bos.write(0x21); bos.write(0xF9); bos.write(0x04); bos.write(0x00)
            bos.write(delayCs and 0xFF); bos.write((delayCs shr 8) and 0xFF)
            bos.write(0x00); bos.write(0x00)

            bos.write(0x2C)
            bos.write(0); bos.write(0); bos.write(0); bos.write(0)
            bos.write(w and 0xFF); bos.write((w shr 8) and 0xFF)
            bos.write(h and 0xFF); bos.write((h shr 8) and 0xFF)
            bos.write(0x00)

            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            val indexed = ByteArray(pixels.size)
            for (i in pixels.indices) {
                val c = pixels[i]
                val r = ((c shr 16) and 0xFF) shr 5
                val g = ((c shr 8) and 0xFF) shr 5
                val b = (c and 0xFF) shr 6
                indexed[i] = ((r shl 5) or (g shl 2) or b).toByte()
            }
            if (bmp !== raw) bmp.recycle()

            // LZW با کد ثابت ۹-بیتی و Clear Code برای جلوگیری از سرریز دیکشنری
            bos.write(8)
            val subBuf = ByteArrayOutputStream()
            var bitAcc = 0
            var bitCount = 0
            fun emit9(code: Int) {
                bitAcc = bitAcc or (code shl bitCount)
                bitCount += 9
                while (bitCount >= 8) {
                    subBuf.write(bitAcc and 0xFF)
                    bitAcc = bitAcc shr 8
                    bitCount -= 8
                }
            }
            emit9(256) // Clear
            var runCount = 0
            for (b in indexed) {
                emit9(b.toInt() and 0xFF)
                runCount++
                if (runCount >= 240) {
                    emit9(256)
                    runCount = 0
                }
            }
            emit9(257) // EOI
            if (bitCount > 0) subBuf.write(bitAcc and 0xFF)

            val lzwBytes = subBuf.toByteArray()
            var off = 0
            while (off < lzwBytes.size) {
                val chunk = (lzwBytes.size - off).coerceAtMost(255)
                bos.write(chunk)
                bos.write(lzwBytes, off, chunk)
                off += chunk
            }
            bos.write(0x00)
        }
        bos.write(0x3B)
        target.writeBytes(bos.toByteArray())
    }

    private fun writeShortLE(arr: ByteArray, off: Int, value: Int) {
        arr[off] = (value and 0xFF).toByte()
        arr[off + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun writeIntLE(arr: ByteArray, off: Int, value: Int) {
        arr[off] = (value and 0xFF).toByte()
        arr[off + 1] = ((value shr 8) and 0xFF).toByte()
        arr[off + 2] = ((value shr 16) and 0xFF).toByte()
        arr[off + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private fun addStoredZipEntry(zos: ZipOutputStream, name: String, data: ByteArray) {
        val crc = CRC32().apply { update(data) }
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = data.size.toLong()
            this.crc = crc.value
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    private fun addZipText(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    // =========================================================================
    // دسته ۱) PDF به فرمت‌های دیگر (آفلاین واقعی)
    // =========================================================================

    suspend fun pdfToImagesFormat(
        context: Context,
        uri: Uri,
        format: String, // "jpg", "png", "bmp", "tiff", "gif"
        baseName: String = "PdfExport",
        scale: Float = 1.8f,
        maxPages: Int = 25
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            try {
                val fmt = format.lowercase(Locale.US)
                val bmps = renderBitmapsFromFile(context, temp, scale, maxPages)
                val outputs = mutableListOf<File>()
                if (fmt == "gif") {
                    val f = outFile(context, baseName, "gif")
                    writeBitmapsAsGif89a(bmps, f)
                    outputs.add(f)
                } else {
                    bmps.forEachIndexed { idx, bmp ->
                        val ext = if (fmt == "jpeg") "jpg" else fmt
                        val f = outFile(context, "${baseName}_p${idx + 1}", ext)
                        when (ext) {
                            "png" -> FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            "bmp" -> writeBitmapAsBmp(bmp, f)
                            "tiff", "tif" -> writeBitmapAsTiff(bmp, f)
                            else -> FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        }
                        outputs.add(f)
                    }
                }
                bmps.forEach { it.recycle() }
                outputs
            } finally {
                temp.delete()
            }
        }
    }

    suspend fun pdfToTxt(context: Context, uri: Uri, name: String = "doc"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val pages = extractPagesText(temp)
                    val out = outFile(context, name, "txt")
                    val sb = StringBuilder()
                    pages.forEachIndexed { i, t ->
                        sb.append("--- Page ${i + 1} ---\n").append(t).append("\n\n")
                    }
                    out.writeText(sb.toString().trim(), Charsets.UTF_8)
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToHtml(context: Context, uri: Uri, name: String = "doc", isRtl: Boolean = true): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val pages = extractPagesText(temp)
                    val dir = if (isRtl) "rtl" else "ltr"
                    val body = buildString {
                        pages.forEachIndexed { idx, txt ->
                            append("<section style='page-break-after:always;padding:16px;border:1px solid #ddd;margin:12px 0'>")
                            append("<h3>Page ${idx + 1}</h3>")
                            txt.split("\n").forEach { line ->
                                if (line.isNotBlank()) append("<p>").append(escapeXml(line)).append("</p>")
                            }
                            append("</section>")
                        }
                    }
                    val html = "<!DOCTYPE html><html dir=\"$dir\"><head><meta charset=\"UTF-8\"><title>${escapeXml(name)}</title></head><body>$body</body></html>"
                    val out = outFile(context, name, "html")
                    out.writeText(html, Charsets.UTF_8)
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToRtf(context: Context, uri: Uri, name: String = "doc"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val pages = extractPagesText(temp)
                    val body = buildString {
                        append("{\\rtf1\\ansi\\ansicpg1256\\uc1\\deff0\n")
                        pages.forEachIndexed { i, txt ->
                            append("{\\b Page ${i + 1}}\\par\n")
                            append(escapeRtf(txt)).append("\\page\n")
                        }
                        append("}")
                    }
                    val out = outFile(context, name, "rtf")
                    out.writeText(body, Charsets.US_ASCII)
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToCsv(context: Context, uri: Uri, name: String = "doc"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val pages = extractPagesText(temp)
                    val sb = StringBuilder("\uFEFFPage,Line,Content\n")
                    pages.forEachIndexed { pIdx, txt ->
                        txt.split("\n").forEachIndexed { lIdx, line ->
                            val clean = line.trim().replace("\"", "\"\"")
                            if (clean.isNotEmpty()) sb.append("${pIdx + 1},${lIdx + 1},\"$clean\"\n")
                        }
                    }
                    val out = outFile(context, name, "csv")
                    out.writeText(sb.toString(), Charsets.UTF_8)
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToXml(context: Context, uri: Uri, name: String = "doc"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val pages = extractPagesText(temp)
                    val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<document name=\"${escapeXml(name)}\">\n")
                    pages.forEachIndexed { i, txt ->
                        sb.append("  <page number=\"${i + 1}\">\n")
                        txt.split("\n").forEach { line ->
                            if (line.isNotBlank()) sb.append("    <line>").append(escapeXml(line.trim())).append("</line>\n")
                        }
                        sb.append("  </page>\n")
                    }
                    sb.append("</document>")
                    val out = outFile(context, name, "xml")
                    out.writeText(sb.toString(), Charsets.UTF_8)
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToSvg(context: Context, uri: Uri, name: String = "doc"): Result<List<File>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val bmps = renderBitmapsFromFile(context, temp, 1.5f, 20)
                    val files = mutableListOf<File>()
                    bmps.forEachIndexed { idx, bmp ->
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
                        val b64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
                        val svg = """
                            <?xml version="1.0" encoding="UTF-8"?>
                            <svg xmlns="http://www.w3.org/2000/svg" width="${bmp.width}" height="${bmp.height}" viewBox="0 0 ${bmp.width} ${bmp.height}">
                              <image href="data:image/png;base64,$b64" width="${bmp.width}" height="${bmp.height}" />
                            </svg>
                        """.trimIndent()
                        val out = outFile(context, "${name}_p${idx + 1}", "svg")
                        out.writeText(svg, Charsets.UTF_8)
                        files.add(out)
                        bmp.recycle()
                    }
                    files
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToEpub(context: Context, uri: Uri, title: String = "AliBook"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val pages = extractPagesText(temp)
                    val out = outFile(context, title, "epub")
                    ZipOutputStream(FileOutputStream(out)).use { zos ->
                        addStoredZipEntry(zos, "mimetype", "application/epub+zip".toByteArray(Charsets.US_ASCII))
                        addZipText(
                            zos,
                            "META-INF/container.xml",
                            """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
                        )
                        val manifest = StringBuilder()
                        val spine = StringBuilder()
                        val navPoints = StringBuilder()
                        pages.forEachIndexed { idx, txt ->
                            val n = idx + 1
                            manifest.append("<item id=\"p$n\" href=\"page_$n.xhtml\" media-type=\"application/xhtml+xml\"/>\n")
                            spine.append("<itemref idref=\"p$n\"/>\n")
                            navPoints.append("<navPoint id=\"n$n\" playOrder=\"$n\"><navLabel><text>Page $n</text></navLabel><content src=\"page_$n.xhtml\"/></navPoint>\n")
                            val paras = txt.split("\n").joinToString("\n") { line ->
                                "<p>${escapeXml(line.ifBlank { " " })}</p>"
                            }
                            addZipText(
                                zos,
                                "OEBPS/page_$n.xhtml",
                                """<?xml version="1.0" encoding="utf-8"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title>Page $n</title></head><body><h2>Page $n</h2>$paras</body></html>"""
                            )
                        }
                        addZipText(
                            zos,
                            "OEBPS/toc.ncx",
                            """<?xml version="1.0" encoding="UTF-8"?><ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><head/><docTitle><text>${escapeXml(title)}</text></docTitle><navMap>$navPoints</navMap></ncx>"""
                        )
                        addZipText(
                            zos,
                            "OEBPS/content.opf",
                            """<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>${escapeXml(title)}</dc:title><dc:language>fa</dc:language><dc:identifier id="uid">urn:uuid:ali-office-${System.currentTimeMillis()}</dc:identifier></metadata><manifest><item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>$manifest</manifest><spine toc="ncx">$spine</spine></package>"""
                        )
                    }
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToDocx(context: Context, uri: Uri, name: String = "doc"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val pages = extractPagesText(temp)
                    val out = outFile(context, name, "docx")
                    val doc = XWPFDocument()
                    pages.forEachIndexed { i, txt ->
                        val h = doc.createParagraph()
                        val hr = h.createRun()
                        hr.isBold = true
                        hr.fontSize = 14
                        hr.setText("Page ${i + 1}")
                        txt.split("\n").forEach { line ->
                            val p = doc.createParagraph()
                            p.createRun().setText(line)
                        }
                        if (i < pages.lastIndex) doc.createParagraph().isPageBreak = true
                    }
                    FileOutputStream(out).use { doc.write(it) }
                    doc.close()
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToXlsx(context: Context, uri: Uri, name: String = "doc"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val pages = extractPagesText(temp)
                    val out = outFile(context, name, "xlsx")
                    val wb = XSSFWorkbook()
                    pages.forEachIndexed { pIdx, txt ->
                        val sheet = wb.createSheet("Page_${pIdx + 1}")
                        txt.split("\n").forEachIndexed { rIdx, line ->
                            val row = sheet.createRow(rIdx)
                            val cols = line.split(Regex("\\s{2,}|\\t"))
                            cols.forEachIndexed { cIdx, v ->
                                row.createCell(cIdx).setCellValue(v.trim())
                            }
                        }
                    }
                    FileOutputStream(out).use { wb.write(it) }
                    wb.close()
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToPptx(context: Context, uri: Uri, name: String = "slides"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val bmps = renderBitmapsFromFile(context, temp, 1.5f, 30)
                    val out = outFile(context, name, "pptx")
                    val pptx = XMLSlideShow()
                    bmps.forEach { bmp ->
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
                        val pic = pptx.addPicture(baos.toByteArray(), org.apache.poi.sl.usermodel.PictureData.PictureType.PNG)
                        val slide = pptx.createSlide()
                        slide.createPicture(pic)
                        bmp.recycle()
                    }
                    FileOutputStream(out).use { pptx.write(it) }
                    pptx.close()
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun pdfToOpenDoc(
        context: Context,
        uri: Uri,
        ext: String, // "odt", "ods", "odp"
        name: String = "doc"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            try {
                val pages = extractPagesText(temp)
                val targetExt = ext.lowercase(Locale.US)
                val mime = when (targetExt) {
                    "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
                    "odp" -> "application/vnd.oasis.opendocument.presentation"
                    else -> "application/vnd.oasis.opendocument.text"
                }
                val contentBody = when (targetExt) {
                    "ods" -> buildString {
                        append("<office:spreadsheet><table:table table:name=\"PDF\">")
                        pages.forEachIndexed { pi, txt ->
                            txt.split("\n").forEach { line ->
                                if (line.isNotBlank()) {
                                    append("<table:table-row><table:table-cell office:value-type=\"string\"><text:p>P${pi + 1}</text:p></table:table-cell>")
                                    append("<table:table-cell office:value-type=\"string\"><text:p>${escapeXml(line)}</text:p></table:table-cell></table:table-row>")
                                }
                            }
                        }
                        append("</table:table></office:spreadsheet>")
                    }
                    "odp" -> buildString {
                        append("<office:presentation>")
                        pages.forEachIndexed { pi, txt ->
                            append("<draw:page draw:name=\"Slide${pi + 1}\"><draw:frame><draw:text-box>")
                            txt.split("\n").forEach { append("<text:p>${escapeXml(it)}</text:p>") }
                            append("</draw:text-box></draw:frame></draw:page>")
                        }
                        append("</office:presentation>")
                    }
                    else -> buildString {
                        append("<office:text>")
                        pages.forEachIndexed { pi, txt ->
                            append("<text:p>--- Page ${pi + 1} ---</text:p>")
                            txt.split("\n").forEach { append("<text:p>${escapeXml(it)}</text:p>") }
                        }
                        append("</office:text>")
                    }
                }
                val contentXml = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0" office:version="1.2">
  <office:body>$contentBody</office:body>
</office:document-content>"""
                val manifestXml = """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">
  <manifest:file-entry manifest:full-path="/" manifest:media-type="$mime"/>
  <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
</manifest:manifest>"""
                val out = outFile(context, name, targetExt)
                ZipOutputStream(FileOutputStream(out)).use { zos ->
                    addStoredZipEntry(zos, "mimetype", mime.toByteArray(Charsets.US_ASCII))
                    addZipText(zos, "META-INF/manifest.xml", manifestXml)
                    addZipText(zos, "content.xml", contentXml)
                }
                out
            } finally { temp.delete() }
        }
    }

    // =========================================================================
    // دسته ۲) فرمت‌های دیگر به PDF (شامل URL و EPUB و SVG و Scan Enhance)
    // =========================================================================

    suspend fun urlToPdf(context: Context, urlString: String, name: String = "WebPage"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("User-Agent", "Mozilla/5.0 AliOffice")
                }
                val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()
                val out = outFile(context, name, "pdf")
                FileOutputStream(out).use { fos ->
                    HtmlConverter.convertToPdf(html, fos, ConverterProperties())
                }
                out
            }
        }

    suspend fun epubOrOpenDocToPdf(context: Context, uri: Uri, name: String = "Doc", isRtl: Boolean = true): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri, "zip")
                try {
                    val sb = StringBuilder()
                    ZipInputStream(FileInputStream(temp)).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            val lower = entry.name.lowercase(Locale.US)
                            if (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith("content.xml")) {
                                val raw = zis.bufferedReader(Charsets.UTF_8).readText()
                                val stripped = raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                                if (stripped.isNotEmpty()) sb.append("<p>").append(escapeXml(stripped)).append("</p>\n")
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                    val dir = if (isRtl) "rtl" else "ltr"
                    val html = "<!DOCTYPE html><html dir=\"$dir\"><head><meta charset=\"UTF-8\"></head><body>$sb</body></html>"
                    val out = outFile(context, name, "pdf")
                    FileOutputStream(out).use { HtmlConverter.convertToPdf(html, it, ConverterProperties()) }
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun svgUriToPdf(context: Context, uri: Uri, name: String = "Vector"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val svg = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("Cannot read SVG")
                val html = "<!DOCTYPE html><html><body style='margin:0'>$svg</body></html>"
                val out = outFile(context, name, "pdf")
                FileOutputStream(out).use { HtmlConverter.convertToPdf(html, it, ConverterProperties()) }
                out
            }
        }

    suspend fun rtfOrXmlOrCsvToPdf(context: Context, uri: Uri, name: String = "File", isRtl: Boolean = true): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("Cannot read file")
                val cleaned = if (raw.trimStart().startsWith("{\\rtf")) {
                    raw.replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
                        .replace("{", "").replace("}", "")
                } else raw
                val dir = if (isRtl) "rtl" else "ltr"
                val html = "<!DOCTYPE html><html dir=\"$dir\"><head><meta charset=\"UTF-8\"></head><body><pre style='white-space:pre-wrap;font-family:sans-serif'>${escapeXml(cleaned)}</pre></body></html>"
                val out = outFile(context, name, "pdf")
                FileOutputStream(out).use { HtmlConverter.convertToPdf(html, it, ConverterProperties()) }
                out
            }
        }

    suspend fun imagesOrScanToPdf(
        context: Context,
        uris: List<Uri>,
        outputName: String = "Scanned",
        scanEnhanceGrayscale: Boolean = false,
        jpegQuality: Int = 88
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val out = outFile(context, outputName, "pdf")
            PdfDocument(PdfWriter(out.absolutePath)).use { pdfDoc ->
                Document(pdfDoc, PageSize.A4).use { doc ->
                    doc.setMargins(12f, 12f, 12f, 12f)
                    uris.forEachIndexed { idx, uri ->
                        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                            ?: return@forEachIndexed
                        val processed = if (scanEnhanceGrayscale) toScanGrayscale(bmp, contrast = 1.35f) else bmp
                        val baos = ByteArrayOutputStream()
                        processed.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(30, 100), baos)
                        if (processed !== bmp) processed.recycle()
                        bmp.recycle()
                        if (idx > 0) doc.add(AreaBreak())
                        doc.add(Image(ImageDataFactory.create(baos.toByteArray())).setAutoScale(true))
                    }
                }
            }
            out
        }
    }

    private fun toScanGrayscale(src: Bitmap, contrast: Float = 1.0f): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val contrastMat = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastMat)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        c.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    // =========================================================================
    // دسته ۳ و ۴) عملیات درون‌PDF و ابزارهای تخصصی
    // =========================================================================

    suspend fun deletePages(context: Context, uri: Uri, pagesToDelete1Based: Set<Int>, name: String = "Deleted"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                val out = outFile(context, name, "pdf")
                try {
                    PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                        val sorted = pagesToDelete1Based.filter { it in 1..doc.numberOfPages }.sortedDescending()
                        sorted.forEach { doc.removePage(it) }
                    }
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun reorderPages(context: Context, uri: Uri, newOrder1Based: List<Int>, name: String = "Reordered"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                val out = outFile(context, name, "pdf")
                try {
                    PdfDocument(PdfReader(temp.absolutePath)).use { src ->
                        PdfDocument(PdfWriter(out.absolutePath)).use { dst ->
                            newOrder1Based.forEach { p ->
                                if (p in 1..src.numberOfPages) src.copyPagesTo(p, p, dst)
                            }
                        }
                    }
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun cropPages(
        context: Context,
        uri: Uri,
        marginLeftPt: Float,
        marginBottomPt: Float,
        marginRightPt: Float,
        marginTopPt: Float,
        name: String = "Cropped"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    for (i in 1..doc.numberOfPages) {
                        val page = doc.getPage(i)
                        val r = page.pageSize
                        val w = (r.width - marginLeftPt - marginRightPt).coerceAtLeast(36f)
                        val h = (r.height - marginTopPt - marginBottomPt).coerceAtLeast(36f)
                        page.cropBox = Rectangle(r.left + marginLeftPt, r.bottom + marginBottomPt, w, h)
                    }
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun resizeOrOrientPages(
        context: Context,
        uri: Uri,
        targetSize: PageSize = PageSize.A4,
        landscape: Boolean = false,
        marginPt: Float = 0f,
        name: String = "Resized"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            val finalSize = if (landscape) targetSize.rotate() else targetSize
            try {
                PdfDocument(PdfReader(temp.absolutePath)).use { src ->
                    PdfDocument(PdfWriter(out.absolutePath)).use { dst ->
                        for (i in 1..src.numberOfPages) {
                            val srcPage = src.getPage(i)
                            val dstPage = dst.addNewPage(finalSize)
                            val xObj = srcPage.copyAsFormXObject(dst)
                            val availW = (finalSize.width - marginPt * 2).coerceAtLeast(20f)
                            val availH = (finalSize.height - marginPt * 2).coerceAtLeast(20f)
                            val sx = availW / srcPage.pageSize.width
                            val sy = availH / srcPage.pageSize.height
                            val s = minOf(sx, sy)
                            val ox = marginPt + (availW - srcPage.pageSize.width * s) / 2f
                            val oy = marginPt + (availH - srcPage.pageSize.height * s) / 2f
                            PdfCanvas(dstPage).addXObjectWithTransformationMatrix(xObj, s, 0f, 0f, s, ox, oy)
                        }
                    }
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun compressAndOptimize(
        context: Context,
        uri: Uri,
        rasterQuality: Int? = null, // null = بدون رستر (فشرده‌سازی جریان PDF)، یا 30..90 برای کاهش حجم تصویر
        name: String = "Compressed"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            try {
                if (rasterQuality == null) {
                    val wp = WriterProperties()
                        .setFullCompressionMode(true)
                        .setCompressionLevel(CompressionConstants.BEST_COMPRESSION)
                    val doc = PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath, wp))
                    doc.close()
                } else {
                    val bmps = renderBitmapsFromFile(context, temp, 1.3f, 60)
                    PdfDocument(PdfWriter(out.absolutePath)).use { pdfDoc ->
                        Document(pdfDoc, PageSize.A4).use { doc ->
                            doc.setMargins(0f, 0f, 0f, 0f)
                            bmps.forEachIndexed { idx, bmp ->
                                val baos = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.JPEG, rasterQuality.coerceIn(25, 95), baos)
                                bmp.recycle()
                                if (idx > 0) doc.add(AreaBreak())
                                doc.add(Image(ImageDataFactory.create(baos.toByteArray())).setAutoScale(true))
                            }
                        }
                    }
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun convertToGrayscale(context: Context, uri: Uri, quality: Int = 85, name: String = "Grayscale"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                val out = outFile(context, name, "pdf")
                try {
                    val bmps = renderBitmapsFromFile(context, temp, 1.6f, 60)
                    PdfDocument(PdfWriter(out.absolutePath)).use { pdfDoc ->
                        Document(pdfDoc, PageSize.A4).use { doc ->
                            doc.setMargins(0f, 0f, 0f, 0f)
                            bmps.forEachIndexed { idx, bmp ->
                                val gray = toScanGrayscale(bmp, 1.0f)
                                val baos = ByteArrayOutputStream()
                                gray.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(30, 100), baos)
                                gray.recycle()
                                bmp.recycle()
                                if (idx > 0) doc.add(AreaBreak())
                                doc.add(Image(ImageDataFactory.create(baos.toByteArray())).setAutoScale(true))
                            }
                        }
                    }
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun addHeaderFooterAndPageNumbers(
        context: Context,
        uri: Uri,
        headerText: String = "",
        footerText: String = "",
        showPageNumbers: Boolean = true,
        name: String = "Numbered"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    val font = PdfFontFactory.createFont(StandardFonts.HELVETICA)
                    val total = doc.numberOfPages
                    for (i in 1..total) {
                        val page = doc.getPage(i)
                        val r = page.pageSize
                        val c = PdfCanvas(page)
                        c.beginText().setFontAndSize(font, 9f).setFillColor(DeviceRgb(90, 90, 90))
                        if (headerText.isNotBlank()) {
                            c.setTextMatrix(r.left + 28f, r.top - 22f).showText(headerText)
                        }
                        val bottomLine = buildString {
                            if (footerText.isNotBlank()) append(footerText)
                            if (showPageNumbers) {
                                if (isNotEmpty()) append("   |   ")
                                append("Page $i / $total")
                            }
                        }
                        if (bottomLine.isNotBlank()) {
                            c.setTextMatrix(r.left + 28f, r.bottom + 14f).showText(bottomLine)
                        }
                        c.endText()
                    }
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun applyLetterhead(context: Context, contentUri: Uri, letterheadUri: Uri, name: String = "Letterhead"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cTemp = copyUriToTemp(context, contentUri)
                val lTemp = copyUriToTemp(context, letterheadUri)
                val out = outFile(context, name, "pdf")
                try {
                    PdfDocument(PdfReader(cTemp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                        PdfDocument(PdfReader(lTemp.absolutePath)).use { lhDoc ->
                            val lhObj = lhDoc.getPage(1).copyAsFormXObject(doc)
                            for (i in 1..doc.numberOfPages) {
                                val page = doc.getPage(i)
                                PdfCanvas(page.newContentStreamBefore(), page.resources, doc)
                                    .addXObjectAt(lhObj, 0f, 0f)
                            }
                        }
                    }
                    out
                } finally { cTemp.delete(); lTemp.delete() }
            }
        }

    suspend fun addBookmark(context: Context, uri: Uri, title: String, page1Based: Int, name: String = "Bookmarked"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                val out = outFile(context, name, "pdf")
                try {
                    PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                        val p = page1Based.coerceIn(1, doc.numberOfPages)
                        val outline = doc.getOutlines(false).addOutline(title)
                        outline.addDestination(PdfExplicitDestination.createFit(doc.getPage(p)))
                    }
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun splitByBookmarks(context: Context, uri: Uri, baseName: String = "Chapter"): Result<List<File>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val entries = mutableListOf<PdfBookmarkEntry>()
                    val total: Int
                    PdfDocument(PdfReader(temp.absolutePath)).use { doc ->
                        total = doc.numberOfPages
                        val root = doc.getOutlines(true)
                        if (root != null) {
                            fun walk(o: PdfOutline) {
                                val dest = o.destination?.pdfObject
                                if (dest is PdfArray && dest.size() > 0) {
                                    val dict = dest.getAsDictionary(0)
                                    if (dict != null) {
                                        val pn = doc.getPageNumber(dict)
                                        if (pn in 1..total) entries.add(PdfBookmarkEntry(o.title.orEmpty(), pn))
                                    }
                                }
                                o.allChildren?.forEach { walk(it) }
                            }
                            root.allChildren?.forEach { walk(it) }
                        }
                    }
                    val starts = entries.map { it.pageNumber }.distinct().sorted()
                    if (starts.isEmpty()) throw IllegalStateException("No bookmarks found in PDF")
                    val files = mutableListOf<File>()
                    PdfDocument(PdfReader(temp.absolutePath)).use { src ->
                        starts.forEachIndexed { idx, startPage ->
                            val endPage = if (idx < starts.lastIndex) starts[idx + 1] - 1 else total
                            if (startPage <= endPage) {
                                val f = outFile(context, "${baseName}_${idx + 1}", "pdf")
                                PdfDocument(PdfWriter(f.absolutePath)).use { dst ->
                                    src.copyPagesTo(startPage, endPage, dst)
                                }
                                files.add(f)
                            }
                        }
                    }
                    files
                } finally { temp.delete() }
            }
        }

    suspend fun splitByMaxSizeBytes(context: Context, uri: Uri, maxBytes: Long, baseName: String = "Part"): Result<List<File>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                try {
                    val total = PdfDocument(PdfReader(temp.absolutePath)).use { it.numberOfPages }
                    val outputs = mutableListOf<File>()
                    var start = 1
                    var part = 1
                    while (start <= total) {
                        var end = start
                        var bestFile: File? = null
                        while (end <= total) {
                            val candidate = File(context.cacheDir, "sz_${System.nanoTime()}.pdf")
                            PdfDocument(PdfReader(temp.absolutePath)).use { src ->
                                PdfDocument(PdfWriter(candidate.absolutePath)).use { dst ->
                                    src.copyPagesTo(start, end, dst)
                                }
                            }
                            if (candidate.length() <= maxBytes || end == start) {
                                bestFile?.delete()
                                bestFile = candidate
                                if (candidate.length() > maxBytes) break
                                end++
                            } else {
                                candidate.delete()
                                break
                            }
                        }
                        val finalOut = outFile(context, "${baseName}_$part", "pdf")
                        bestFile?.copyTo(finalOut, overwrite = true)
                        bestFile?.delete()
                        outputs.add(finalOut)
                        start = end.coerceAtLeast(start + 1)
                        part++
                    }
                    outputs
                } finally { temp.delete() }
            }
        }

    suspend fun addLinkCommentOrHighlight(
        context: Context,
        uri: Uri,
        page1Based: Int,
        rect: Rectangle,
        linkUrl: String? = null,
        commentText: String? = null,
        highlight: Boolean = false,
        name: String = "Annotated"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    val page = doc.getPage(page1Based.coerceIn(1, doc.numberOfPages))
                    if (!linkUrl.isNullOrBlank()) {
                        val link = PdfLinkAnnotation(rect).setAction(PdfAction.createURI(linkUrl))
                        page.addAnnotation(link)
                    }
                    if (!commentText.isNullOrBlank()) {
                        val note = PdfTextAnnotation(rect)
                            .setTitle(PdfString("Ali Office"))
                            .setContents(PdfString(commentText))
                        page.addAnnotation(note)
                    }
                    if (highlight) {
                        val annots = page.pdfObject.getAsArray(PdfName.Annots) ?: PdfArray().also {
                            page.pdfObject.put(PdfName.Annots, it)
                        }
                        val dict = PdfDictionary().apply {
                            put(PdfName.Type, PdfName.Annot)
                            put(PdfName.Subtype, PdfName.Highlight)
                            put(PdfName.Rect, PdfArray(floatArrayOf(rect.left, rect.bottom, rect.right, rect.top)))
                            put(
                                PdfName.QuadPoints,
                                PdfArray(
                                    floatArrayOf(
                                        rect.left, rect.top,
                                        rect.right, rect.top,
                                        rect.left, rect.bottom,
                                        rect.right, rect.bottom
                                    )
                                )
                            )
                            put(PdfName.C, PdfArray(floatArrayOf(1f, 0.94f, 0.2f)))
                            put(PdfName.CA, PdfNumber(0.42))
                        }
                        annots.add(dict)
                    }
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun createFillableField(
        context: Context,
        uri: Uri,
        fieldName: String,
        defaultValue: String,
        page1Based: Int,
        rect: Rectangle,
        name: String = "Form"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    val form = PdfAcroForm.getAcroForm(doc, true)
                    val field = TextFormFieldBuilder(doc, fieldName)
                        .setWidgetRectangle(rect)
                        .createText()
                    field.setValue(defaultValue)
                    form.addField(field, doc.getPage(page1Based.coerceIn(1, doc.numberOfPages)))
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun fillOrExtractForm(
        context: Context,
        uri: Uri,
        valuesToFill: Map<String, String> = emptyMap(),
        flatten: Boolean = false,
        name: String = "FilledForm"
    ): Result<Pair, File>> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            val extracted = mutableMapOf<String, String>()
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    val form = PdfAcroForm.getAcroForm(doc, false)
                    if (form != null) {
                        valuesToFill.forEach { (k, v) ->
                            form.getField(k)?.setValue(v)
                        }
                        form.allFormFields.forEach { (k, field) ->
                            extracted[k] = field.valueAsString.orEmpty()
                        }
                        if (flatten) form.flattenFields()
                    }
                }
                extracted to out
            } finally { temp.delete() }
        }
    }

    suspend fun removeDigitalSignatures(context: Context, uri: Uri, name: String = "Unsigned"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                val out = outFile(context, name, "pdf")
                try {
                    PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                        val acro = doc.catalog.pdfObject.getAsDictionary(PdfName.AcroForm)
                        val fields = acro?.getAsArray(PdfName.Fields)
                        if (fields != null) {
                            for (i in fields.size() - 1 downTo 0) {
                                val f = fields.getAsDictionary(i)
                                if (f != null && PdfName.Sig == f.getAsName(PdfName.FT)) {
                                    fields.remove(i)
                                }
                            }
                        }
                        for (p in 1..doc.numberOfPages) {
                            val annots = doc.getPage(p).pdfObject.getAsArray(PdfName.Annots) ?: continue
                            for (i in annots.size() - 1 downTo 0) {
                                val a = annots.getAsDictionary(i)
                                if (a != null && PdfName.Sig == a.getAsName(PdfName.FT)) {
                                    annots.remove(i)
                                }
                            }
                        }
                    }
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun visualRedactAndScrubMetadata(
        context: Context,
        uri: Uri,
        page1Based: Int,
        rects: List<Rectangle>,
        name: String = "Redacted"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    val page = doc.getPage(page1Based.coerceIn(1, doc.numberOfPages))
                    val c = PdfCanvas(page)
                    c.saveState()
                    c.setFillColor(DeviceRgb(0, 0, 0))
                    rects.forEach { r ->
                        c.rectangle(r.left.toDouble(), r.bottom.toDouble(), r.width.toDouble(), r.height.toDouble())
                    }
                    c.fill()
                    c.restoreState()
                    doc.documentInfo.apply {
                        title = ""; author = ""; subject = ""; keywords = ""; creator = ""
                    }
                    doc.catalog.pdfObject.remove(PdfName.Metadata)
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun editOrClearMetadata(
        context: Context,
        uri: Uri,
        title: String? = null,
        author: String? = null,
        subject: String? = null,
        keywords: String? = null,
        clearAll: Boolean = false,
        name: String = "MetadataUpdated"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    val info = doc.documentInfo
                    if (clearAll) {
                        info.title = ""; info.author = ""; info.subject = ""; info.keywords = ""; info.creator = ""
                        doc.catalog.pdfObject.remove(PdfName.Metadata)
                    } else {
                        if (title != null) info.title = title
                        if (author != null) info.author = author
                        if (subject != null) info.subject = subject
                        if (keywords != null) info.keywords = keywords
                    }
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun addEmbeddedAttachment(
        context: Context,
        pdfUri: Uri,
        attachmentUri: Uri,
        attachmentName: String,
        name: String = "WithAttachment"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, pdfUri)
            val out = outFile(context, name, "pdf")
            val bytes = context.contentResolver.openInputStream(attachmentUri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Cannot read attachment")
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    val stream = PdfStream(bytes).apply {
                        put(PdfName.Type, PdfName.EmbeddedFile)
                    }
                    stream.makeIndirect(doc)
                    val efDict = PdfDictionary().apply { put(PdfName.F, stream) }
                    val fileSpec = PdfDictionary().apply {
                        put(PdfName.Type, PdfName.Filespec)
                        put(PdfName.F, PdfString(attachmentName))
                        put(PdfName.UF, PdfString(attachmentName))
                        put(PdfName.EF, efDict)
                    }
                    fileSpec.makeIndirect(doc)

                    val catalog = doc.catalog.pdfObject
                    val namesDict = catalog.getAsDictionary(PdfName.Names) ?: PdfDictionary().also {
                        catalog.put(PdfName.Names, it)
                    }
                    val embeddedDict = namesDict.getAsDictionary(PdfName.EmbeddedFiles) ?: PdfDictionary().also {
                        namesDict.put(PdfName.EmbeddedFiles, it)
                    }
                    val arr = embeddedDict.getAsArray(PdfName.Names) ?: PdfArray().also {
                        embeddedDict.put(PdfName.Names, it)
                    }
                    arr.add(PdfString(attachmentName))
                    arr.add(fileSpec)
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun removeAllAttachments(context: Context, uri: Uri, name: String = "NoAttachments"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                val out = outFile(context, name, "pdf")
                try {
                    PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                        doc.catalog.pdfObject.getAsDictionary(PdfName.Names)?.remove(PdfName.EmbeddedFiles)
                    }
                    out
                } finally { temp.delete() }
            }
        }

    suspend fun addOrRemoveLayer(
        context: Context,
        uri: Uri,
        layerName: String = "AliLayer",
        overlayText: String = "",
        removeLayers: Boolean = false,
        name: String = "Layered"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTemp(context, uri)
            val out = outFile(context, name, "pdf")
            try {
                PdfDocument(PdfReader(temp.absolutePath), PdfWriter(out.absolutePath)).use { doc ->
                    if (removeLayers) {
                        doc.catalog.pdfObject.remove(PdfName.OCProperties)
                    } else {
                        val layer = PdfLayer(layerName, doc)
                        val font = PdfFontFactory.createFont(StandardFonts.HELVETICA)
                        val page = doc.getPage(1)
                        val c = PdfCanvas(page)
                        c.beginLayer(layer)
                        if (overlayText.isNotBlank()) {
                            c.beginText().setFontAndSize(font, 14f)
                                .setFillColor(DeviceRgb(24, 90, 189))
                                .setTextMatrix(32f, page.pageSize.top - 40f)
                                .showText(overlayText)
                                .endText()
                        }
                        c.endLayer()
                    }
                }
                out
            } finally { temp.delete() }
        }
    }

    suspend fun extractAllAssets(context: Context, uri: Uri, name: String = "Assets"): Result<PdfExtractedAssets> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = copyUriToTemp(context, uri)
                val images = mutableListOf<File>()
                val fonts = mutableListOf<File>()
                val links = mutableListOf<String>()
                val textSb = StringBuilder()
                try {
                    PdfDocument(PdfReader(temp.absolutePath)).use { doc ->
                        for (i in 1..doc.numberOfPages) {
                            val page = doc.getPage(i)
                            textSb.append("--- Page $i ---\n")
                                .append(PdfTextExtractor.getTextFromPage(page)).append("\n\n")

                            // Links
                            val annots = page.pdfObject.getAsArray(PdfName.Annots)
                            if (annots != null) {
                                for (aIdx in 0 until annots.size()) {
                                    val a = annots.getAsDictionary(aIdx) ?: continue
                                    if (PdfName.Link == a.getAsName(PdfName.Subtype)) {
                                        val act = a.getAsDictionary(PdfName.A)
                                        val u = act?.getAsString(PdfName.URI)?.value
                                        if (!u.isNullOrBlank()) links.add(u)
                                    }
                                }
                            }

                            // Images
                            val xObjs = page.resources.getResource(PdfName.XObject)
                            if (xObjs != null) {
                                xObjs.keySet().forEach { key ->
                                    val stream = xObjs.getAsStream(key) ?: return@forEach
                                    if (PdfName.Image == stream.getAsName(PdfName.Subtype)) {
                                        runCatching {
                                            val imgObj = PdfImageXObject(stream)
                                            val ext = imgObj.identifyImageFileExtension().ifBlank { "bin" }
                                            val f = outFile(context, "${name}_img_p${i}_${key.value}", ext)
                                            f.writeBytes(imgObj.imageBytes)
                                            images.add(f)
                                        }
                                    }
                                }
                            }

                            // Embedded Fonts
                            val fDict = page.resources.getResource(PdfName.Font)
                            if (fDict != null) {
                                fDict.keySet().forEach { key ->
                                    val fd = fDict.getAsDictionary(key) ?: return@forEach
                                    val desc = fd.getAsDictionary(PdfName.FontDescriptor) ?: return@forEach
                                    val fName = fd.getAsName(PdfName.BaseFont)?.value ?: key.value
                                    val f2 = desc.getAsStream(PdfName.FontFile2)
                                    val f3 = desc.getAsStream(PdfName.FontFile3)
                                    val raw = f2?.getBytes(true) ?: f3?.getBytes(true) ?: return@forEach
                                    val ext = if (f2 != null) "ttf" else "cff"
                                    val outFont = outFile(context, "${name}_font_$fName", ext)
                                    outFont.writeBytes(raw)
                                    fonts.add(outFont)
                                }
                            }
                        }
                    }
                    val txtFile = outFile(context, "${name}_text", "txt")
                    txtFile.writeText(textSb.toString(), Charsets.UTF_8)
                    PdfExtractedAssets(images, fonts, links.distinct(), txtFile)
                } finally { temp.delete() }
            }
        }

    suspend fun compareTwoPdfs(context: Context, uriA: Uri, uriB: Uri): Result<PdfCompareReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fA = copyUriToTemp(context, uriA)
                val fB = copyUriToTemp(context, uriB)
                try {
                    val textA = extractPagesText(fA)
                    val textB = extractPagesText(fB)
                    val diffSb = StringBuilder()
                    val maxP = maxOf(textA.size, textB.size)
                    for (i in 0 until maxP) {
                        val a = textA.getOrElse(i) { "" }
                        val b = textB.getOrElse(i) { "" }
                        if (a != b) diffSb.append("Page ${i + 1}: متن متفاوت است\n")
                    }
                    val bA = renderBitmapsFromFile(context, fA, 1.0f, 10)
                    val bB = renderBitmapsFromFile(context, fB, 1.0f, 10)
                    val outDiff = outFile(context, "CompareDiff", "pdf")
                    PdfDocument(PdfWriter(outDiff.absolutePath)).use { pdfDoc ->
                        Document(pdfDoc, PageSize.A4).use { doc ->
                            for (i in 0 until minOf(bA.size, bB.size)) {
                                val a = bA[i]
                                val b = Bitmap.createScaledBitmap(bB[i], a.width, a.height, true)
                                val diffBmp = Bitmap.createBitmap(a.width, a.height, Bitmap.Config.ARGB_8888)
                                val pA = IntArray(a.width * a.height)
                                val pB = IntArray(a.width * a.height)
                                val pD = IntArray(a.width * a.height)
                                a.getPixels(pA, 0, a.width, 0, 0, a.width, a.height)
                                b.getPixels(pB, 0, a.width, 0, 0, a.width, a.height)
                                for (k in pA.indices) {
                                    pD[k] = if (pA[k] == pB[k]) pA[k] else android.graphics.Color.RED
                                }
                                diffBmp.setPixels(pD, 0, a.width, 0, 0, a.width, a.height)
                                val baos = ByteArrayOutputStream()
                                diffBmp.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                                diffBmp.recycle(); b.recycle()
                                if (i > 0) doc.add(AreaBreak())
                                doc.add(Paragraph("Diff Page ${i + 1}").setBold())
                                doc.add(Image(ImageDataFactory.create(baos.toByteArray())).setAutoScale(true))
                            }
                        }
                    }
                    bA.forEach { it.recycle() }; bB.forEach { it.recycle() }
                    PdfCompareReport(
                        sameText = diffSb.isEmpty(),
                        pageCountA = textA.size,
                        pageCountB = textB.size,
                        textDiffSummary = if (diffSb.isEmpty()) "متن هر دو فایل یکسان است." else diffSb.toString(),
                        diffPdfFile = outDiff
                    )
                } finally { fA.delete(); fB.delete() }
            }
        }

    // =========================================================================
    // دسته ۵) تبدیل‌های ترکیبی (Hybrid)
    // =========================================================================

    suspend fun multiFormatMergeToPdf(context: Context, urisAndNames: List<Pair<Uri, String>>, outName: String = "MergedAll"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val intermediatePdfs = mutableListOf<File>()
                try {
                    urisAndNames.forEach { (uri, name) ->
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                        val pdf = when (ext) {
                            "pdf" -> copyUriToTemp(context, uri, "pdf")
                            "docx", "doc" -> ConverterHeavyEngine.wordToPdf(context, uri, name).getOrThrow()
                            "xlsx", "xls" -> ConverterHeavyEngine.excelToPdf(context, uri, name).getOrThrow()
                            "pptx", "ppt" -> ConverterHeavyEngine.slidesToPdf(context, uri, name).getOrThrow()
                            "jpg", "jpeg", "png", "bmp", "gif", "webp" -> imagesOrScanToPdf(context, listOf(uri), name).getOrThrow()
                            "html", "htm" -> {
                                val h = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                                ConverterHeavyEngine.htmlToPdf(context, h, name).getOrThrow()
                            }
                            "md" -> {
                                val m = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                                ConverterHeavyEngine.markdownToPdf(context, m, name).getOrThrow()
                            }
                            "svg" -> svgUriToPdf(context, uri, name).getOrThrow()
                            "epub", "odt", "ods", "odp" -> epubOrOpenDocToPdf(context, uri, name).getOrThrow()
                            else -> rtfOrXmlOrCsvToPdf(context, uri, name).getOrThrow()
                        }
                        intermediatePdfs.add(pdf)
                    }
                    val out = outFile(context, outName, "pdf")
                    PdfDocument(PdfWriter(out.absolutePath)).use { dest ->
                        val merger = PdfMerger(dest)
                        intermediatePdfs.forEach { f ->
                            PdfDocument(PdfReader(f.absolutePath)).use { src ->
                                merger.merge(src, 1, src.numberOfPages)
                            }
                        }
                    }
                    out
                } finally {
                    intermediatePdfs.forEach { it.delete() }
                }
            }
        }

    // =========================================================================
    // دسته ۶) OCR آفلاین با Tesseract (نیازمند <filesDir>/tessdata/fas.traineddata و eng.traineddata)
    // =========================================================================

    fun hasTessData(context: Context, lang: String = "eng"): Boolean {
        val f = File(context.filesDir, "tessdata/$lang.traineddata")
        return f.exists() && f.length() > 10_000L
    }

    suspend fun runOcrToSearchablePdf(
        context: Context,
        uri: Uri,
        isPdfInput: Boolean,
        lang: String = "eng", // یا "fas+eng" وقتی هر دو traineddata موجودند
        outName: String = "Searchable_OCR"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val requiredLangs = lang.split("+").filter { it.isNotBlank() }
            requiredLangs.forEach { l ->
                if (!hasTessData(context, l)) {
                    throw IllegalStateException("فایل tessdata/$l.traineddata موجود نیست. آن را داخل حافظهٔ اپ کپی کنید یا از سرور ابری استفاده کنید.")
                }
            }
            val bmps = if (isPdfInput) {
                val temp = copyUriToTemp(context, uri)
                try { renderBitmapsFromFile(context, temp, 2.0f, 30) } finally { temp.delete() }
            } else {
                listOf(
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                        ?: throw IllegalStateException("Cannot decode image")
                )
            }

            val tess = TessBaseAPI()
            if (!tess.init(context.filesDir.absolutePath, lang)) {
                tess.recycle()
                throw IllegalStateException("TessBaseAPI init failed")
            }

            val out = outFile(context, outName, "pdf")
            try {
                val font = PdfFontFactory.createFont(StandardFonts.HELVETICA)
                PdfDocument(PdfWriter(out.absolutePath)).use { doc ->
                    bmps.forEach { bmp ->
                        val wPt = bmp.width * 0.5f
                        val hPt = bmp.height * 0.5f
                        val page = doc.addNewPage(PageSize(wPt, hPt))
                        val canvas = PdfCanvas(page)
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                        canvas.addImageFittedIntoRectangle(ImageDataFactory.create(baos.toByteArray()), Rectangle(0f, 0f, wPt, hPt), false)

                        tess.setImage(bmp)
                        val hocr = tess.getHOCRText(0).orEmpty()
                        val boxRegex = Regex("""title="bbox (\d+) (\d+) (\d+) (\d+)[^"]*">([^<]+)<""")
                        val sx = wPt / bmp.width.toFloat()
                        val sy = hPt / bmp.height.toFloat()

                        canvas.saveState()
                        canvas.setTextRenderingMode(PdfCanvasConstants.TextRenderingMode.INVISIBLE)
                        boxRegex.findAll(hocr).forEach { m ->
                            val x1 = m.groupValues[1].toFloat() * sx
                            val y2 = hPt - m.groupValues[4].toFloat() * sy
                            val hBox = ((m.groupValues[4].toFloat() - m.groupValues[2].toFloat()) * sy).coerceIn(6f, 48f)
                            val word = m.groupValues[5].trim()
                            if (word.isNotEmpty()) {
                                canvas.beginText().setFontAndSize(font, hBox).setTextMatrix(x1, y2).showText(word).endText()
                            }
                        }
                        canvas.restoreState()
                        bmp.recycle()
                    }
                }
                out
            } finally {
                tess.recycle()
            }
        }
    }

    // =========================================================================
    // دسته ۷) پوشهٔ نظارتی محلی (Watch Folder)
    // =========================================================================

    suspend fun processWatchFolderOnce(context: Context): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            val root = File(outDir(context), "AliOfficeWatch")
            val inDir = File(root, "in").apply { mkdirs() }
            val outFolder = File(root, "out").apply { mkdirs() }
            val doneDir = File(root, "done").apply { mkdirs() }
            val generated = mutableListOf<File>()

            inDir.listFiles()?.filter { it.isFile }?.forEach { file ->
                val uri = Uri.fromFile(file)
                val ext = file.extension.lowercase(Locale.US)
                val resultFile: File? = when (ext) {
                    "docx", "doc" -> ConverterHeavyEngine.wordToPdf(context, uri, file.name).getOrNull()
                    "xlsx", "xls" -> ConverterHeavyEngine.excelToPdf(context, uri, file.name).getOrNull()
                    "pptx", "ppt" -> ConverterHeavyEngine.slidesToPdf(context, uri, file.name).getOrNull()
                    "jpg", "jpeg", "png", "bmp" -> imagesOrScanToPdf(context, listOf(uri), file.nameWithoutExtension).getOrNull()
                    "md" -> ConverterHeavyEngine.markdownToPdf(context, file.readText(), file.nameWithoutExtension).getOrNull()
                    "txt" -> ConverterHeavyEngine.textUriToPdf(context, uri, file.nameWithoutExtension).getOrNull()
                    "pdf" -> pdfToTxt(context, uri, file.nameWithoutExtension).getOrNull()
                    else -> null
                }
                if (resultFile != null && resultFile.exists()) {
                    val dest = File(outFolder, resultFile.name)
                    resultFile.copyTo(dest, overwrite = true)
                    resultFile.delete()
                    generated.add(dest)
                    file.renameTo(File(doneDir, file.name))
                }
            }
            generated
        }
    }
}
