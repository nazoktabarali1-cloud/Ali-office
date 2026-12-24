package com.office.suite.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.itextpdf.kernel.colors.DeviceRgb
import com.itextpdf.kernel.font.PdfFontFactory
import com.itextpdf.kernel.pdf.EncryptionConstants
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.ReaderProperties
import com.itextpdf.kernel.pdf.WriterProperties
import com.itextpdf.kernel.pdf.canvas.PdfCanvas
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor
import com.itextpdf.kernel.utils.PdfMerger
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.Paragraph
import com.itextpdf.layout.properties.TextAlignment
import io.legere.pdfiumandroid.PdfiumCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * اطلاعات پایه یک فایل PDF
 */
data class PdfDocMetadata(
    val title: String,
    val author: String,
    val subject: String,
    val creator: String,
    val pageCount: Int,
    val isEncrypted: Boolean
)

/**
 * موتور سنگین رندر و پردازش PDF با ترکیب:
 * - PDFium (رندر فوق‌سریع بومی صفحات به Bitmap با کیفیت بالا)
 * - iText 8 (ادغام، تقسیم، رمزگذاری AES-256، چرخش، واترمارک، استخراج متن و ساخت PDF)
 */
object PdfHeavyEngine {

    private fun outputFile(context: Context, name: String): File {
        val safe = name.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "document" }
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        return File(dir, "$safe.pdf")
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, tag: String = "in"): File {
        val temp = File(context.cacheDir, "pdf_tmp_${tag}_${System.currentTimeMillis()}.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(temp).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Cannot open PDF stream")
        return temp
    }

    // -------------------------------------------------------------------------
    // ۱) رندر سریع بومی با PDFium
    // -------------------------------------------------------------------------

    /**
     * گرفتن تعداد صفحات فایل PDF با PDFium
     */
    suspend fun getPageCount(
        context: Context,
        uri: Uri,
        password: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val core = PdfiumCore(context)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val doc = core.newDocument(pfd, password)
                try {
                    core.getPageCount(doc)
                } finally {
                    core.closeDocument(doc)
                }
            } ?: throw IllegalStateException("Cannot open ParcelFileDescriptor")
        }
    }

    /**
     * رندر یک صفحهٔ مشخص به Bitmap با مقیاس دلخواه (مناسب برای زوم و پیش‌نمایش)
     */
    suspend fun renderPageToBitmap(
        context: Context,
        uri: Uri,
        pageIndex: Int,
        scale: Float = 2.0f,
        password: String? = null
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val core = PdfiumCore(context)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val doc = core.newDocument(pfd, password)
                try {
                    val count = core.getPageCount(doc)
                    if (count <= 0) throw IllegalStateException("PDF has no pages")
                    val safePage = pageIndex.coerceIn(0, count - 1)
                    core.openPage(doc, safePage)

                    val width = (core.getPageWidthPoint(doc, safePage) * scale).toInt().coerceIn(200, 4096)
                    val height = (core.getPageHeightPoint(doc, safePage) * scale).toInt().coerceIn(200, 4096)

                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    core.renderPageBitmap(
                        doc,
                        bitmap,
                        safePage,
                        0,
                        0,
                        width,
                        height,
                        true // renderAnnot: نمایش حاشیه‌نویسی‌ها و فرم‌ها
                    )
                    bitmap
                } finally {
                    core.closeDocument(doc)
                }
            } ?: throw IllegalStateException("Cannot open ParcelFileDescriptor")
        }
    }

    // -------------------------------------------------------------------------
    // ۲) خواندن متادیتا و استخراج متن با iText 8
    // -------------------------------------------------------------------------

    suspend fun readMetadata(
        context: Context,
        uri: Uri,
        password: String? = null
    ): Result<PdfDocMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTempFile(context, uri, "meta")
            try {
                val props = ReaderProperties().apply {
                    if (!password.isNullOrEmpty()) setPassword(password.toByteArray(Charsets.UTF_8))
                }
                PdfDocument(PdfReader(temp, props)).use { doc ->
                    val info = doc.documentInfo
                    PdfDocMetadata(
                        title = info.title.orEmpty(),
                        author = info.author.orEmpty(),
                        subject = info.subject.orEmpty(),
                        creator = info.creator.orEmpty(),
                        pageCount = doc.numberOfPages,
                        isEncrypted = doc.reader.isEncrypted
                    )
                }
            } finally {
                temp.delete()
            }
        }
    }

    suspend fun extractAllText(
        context: Context,
        uri: Uri,
        password: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTempFile(context, uri, "txt")
            try {
                val props = ReaderProperties().apply {
                    if (!password.isNullOrEmpty()) setPassword(password.toByteArray(Charsets.UTF_8))
                }
                PdfDocument(PdfReader(temp, props)).use { doc ->
                    val sb = StringBuilder()
                    for (i in 1..doc.numberOfPages) {
                        val pageText = PdfTextExtractor.getTextFromPage(doc.getPage(i))
                        sb.append("--- Page $i ---\n").append(pageText.trim()).append("\n\n")
                    }
                    sb.toString().trim()
                }
            } finally {
                temp.delete()
            }
        }
    }

    // -------------------------------------------------------------------------
    // ۳) ادغام، تقسیم و چرخش صفحات با iText 8
    // -------------------------------------------------------------------------

    suspend fun mergePdfs(
        context: Context,
        uris: List<Uri>,
        outputName: String = "Merged_Document"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (uris.size < 2) throw IllegalArgumentException("Select at least 2 PDF files")
            val outFile = outputFile(context, outputName)
            val tempFiles = mutableListOf<File>()
            try {
                PdfDocument(PdfWriter(outFile)).use { destDoc ->
                    val merger = PdfMerger(destDoc)
                    uris.forEachIndexed { idx, uri ->
                        val temp = copyUriToTempFile(context, uri, "m_$idx")
                        tempFiles.add(temp)
                        PdfDocument(PdfReader(temp)).use { srcDoc ->
                            merger.merge(srcDoc, 1, srcDoc.numberOfPages)
                        }
                    }
                }
                outFile
            } finally {
                tempFiles.forEach { it.delete() }
            }
        }
    }

    /**
     * استخراج یک بازه صفحه (۱-مبنا، شامل ابتدا و انتها)
     */
    suspend fun splitPdfRange(
        context: Context,
        uri: Uri,
        fromPage: Int,
        toPage: Int,
        outputName: String = "Split_Document"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTempFile(context, uri, "split")
            try {
                val outFile = outputFile(context, outputName)
                PdfDocument(PdfReader(temp)).use { srcDoc ->
                    val total = srcDoc.numberOfPages
                    val start = fromPage.coerceIn(1, total)
                    val end = toPage.coerceIn(start, total)
                    PdfDocument(PdfWriter(outFile)).use { destDoc ->
                        srcDoc.copyPagesTo(start, end, destDoc)
                    }
                }
                outFile
            } finally {
                temp.delete()
            }
        }
    }

    /**
     * چرخش تمام صفحات (مثلاً ۹۰، ۱۸۰ یا ۲۷۰ درجه)
     */
    suspend fun rotateAllPages(
        context: Context,
        uri: Uri,
        degrees: Int = 90,
        outputName: String = "Rotated_Document"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTempFile(context, uri, "rot")
            try {
                val outFile = outputFile(context, outputName)
                PdfDocument(PdfReader(temp), PdfWriter(outFile)).use { doc ->
                    for (i in 1..doc.numberOfPages) {
                        val page = doc.getPage(i)
                        page.rotation = (page.rotation + degrees) % 360
                    }
                }
                outFile
            } finally {
                temp.delete()
            }
        }
    }

    // -------------------------------------------------------------------------
    // ۴) امنیت (AES-256) و حذف رمز عبور با iText 8
    // -------------------------------------------------------------------------

    suspend fun encryptPdfAes256(
        context: Context,
        uri: Uri,
        userPassword: String,
        ownerPassword: String = userPassword,
        allowPrinting: Boolean = true,
        outputName: String = "Protected_Document"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (userPassword.isBlank()) throw IllegalArgumentException("Password cannot be empty")
            val temp = copyUriToTempFile(context, uri, "enc")
            try {
                val outFile = outputFile(context, outputName)
                val permissions = if (allowPrinting) EncryptionConstants.ALLOW_PRINTING else 0
                val writerProps = WriterProperties().setStandardEncryption(
                    userPassword.toByteArray(Charsets.UTF_8),
                    ownerPassword.toByteArray(Charsets.UTF_8),
                    permissions,
                    EncryptionConstants.ENCRYPTION_AES_256
                )
                PdfDocument(PdfReader(temp), PdfWriter(outFile, writerProps)).use { /* encrypted copy */ }
                outFile
            } finally {
                temp.delete()
            }
        }
    }

    suspend fun decryptPdf(
        context: Context,
        uri: Uri,
        password: String,
        outputName: String = "Unlocked_Document"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = copyUriToTempFile(context, uri, "dec")
            try {
                val outFile = outputFile(context, outputName)
                val readerProps = ReaderProperties().setPassword(password.toByteArray(Charsets.UTF_8))
                PdfDocument(PdfReader(temp, readerProps), PdfWriter(outFile)).use { /* decrypted copy */ }
                outFile
            } finally {
                temp.delete()
            }
        }
    }

    // -------------------------------------------------------------------------
    // ۵) افزودن واترمارک متنی و ساخت PDF جدید از متن
    // -------------------------------------------------------------------------

    suspend fun addTextWatermark(
        context: Context,
        uri: Uri,
        watermarkText: String,
        outputName: String = "Watermarked_Document"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (watermarkText.isBlank()) throw IllegalArgumentException("Watermark text is empty")
            val temp = copyUriToTempFile(context, uri, "wm")
            try {
                val outFile = outputFile(context, outputName)
                PdfDocument(PdfReader(temp), PdfWriter(outFile)).use { doc ->
                    val font = PdfFontFactory.createFont()
                    val color = DeviceRgb(180, 180, 180)
                    for (i in 1..doc.numberOfPages) {
                        val page = doc.getPage(i)
                        val size = page.pageSize
                        val canvas = PdfCanvas(page)
                        canvas.saveState()
                        canvas.beginText()
                            .setFontAndSize(font, 42f)
                            .setFillColor(color)
                            .setTextMatrix(
                                0.707f, 0.707f, -0.707f, 0.707f,
                                size.width * 0.25f,
                                size.height * 0.35f
                            )
                            .showText(watermarkText)
                            .endText()
                        canvas.restoreState()
                    }
                }
                outFile
            } finally {
                temp.delete()
            }
        }
    }

    suspend fun createPdfFromText(
        context: Context,
        title: String,
        body: String,
        outputName: String = title
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = outputFile(context, outputName)
            PdfDocument(PdfWriter(outFile)).use { pdfDoc ->
                Document(pdfDoc).use { doc ->
                    if (title.isNotBlank()) {
                        doc.add(
                            Paragraph(title)
                                .setFontSize(18f)
                                .setBold()
                                .setTextAlignment(TextAlignment.CENTER)
                        )
                    }
                    body.split("\n").forEach { line ->
                        doc.add(Paragraph(line.ifEmpty { " " }).setFontSize(12f))
                    }
                }
            }
            outFile
        }
    }
}
