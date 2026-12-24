package com.office.suite.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL

data class PdfSearchHit(
    val pageNumber1Based: Int,
    val snippet: String
)

data class PdfOutlineEntry(
    val title: String,
    val pageIndex0Based: Int,
    val level: Int
)

data class PdfAcroFieldInfo(
    val name: String,
    val type: String, // text | checkbox | dropdown
    val value: String,
    val options: List<String> = emptyList()
)

object PdfHeavyEngine {

    private fun outputFile(context: Context, name: String, ext: String = "pdf"): File {
        val safe = name.removeSuffix(".pdf")
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .ifBlank { "document" }
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        return File(dir, "$safe.$ext")
    }

    /**
     * 1) استخراج کل متن واقعی داخل فایل PDF (با پشتیبانی از رمز عبور)
     */
    suspend fun extractAllText(
        context: Context,
        uri: Uri,
        password: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val doc = if (password.isNotEmpty()) {
                    PDDocument.load(input, password)
                } else {
                    PDDocument.load(input)
                }
                doc.use {
                    val stripper = PDFTextStripper().apply { sortByPosition = true }
                    stripper.getText(it)
                }
            } ?: throw IllegalStateException("Cannot open PDF stream")
        }
    }

    /**
     * 2) جستجوی واقعی عبارت داخل متن تمام صفحات PDF
     */
    suspend fun searchText(
        context: Context,
        uri: Uri,
        query: String,
        password: String = ""
    ): List<PdfSearchHit> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val hits = mutableListOf<PdfSearchHit>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val doc = if (password.isNotEmpty()) PDDocument.load(input, password) else PDDocument.load(input)
                doc.use {
                    val stripper = PDFTextStripper().apply { sortByPosition = true }
                    for (p in 1..it.numberOfPages) {
                        stripper.startPage = p
                        stripper.endPage = p
                        val pageText = stripper.getText(it)
                        val idx = pageText.indexOf(query, ignoreCase = true)
                        if (idx >= 0) {
                            val start = (idx - 25).coerceAtLeast(0)
                            val end = (idx + query.length + 35).coerceAtMost(pageText.length)
                            val snippet = pageText.substring(start, end).replace("\n", " ").trim()
                            hits.add(PdfSearchHit(p, "…$snippet…"))
                        }
                    }
                }
            }
        }
        hits
    }

    /**
     * 3) رمزگذاری واقعی فایل PDF (AES-128) + محدودکردن چاپ، کپی و ویرایش
     */
    suspend fun encryptPdf(
        context: Context,
        uri: Uri,
        baseName: String,
        userPassword: String,
        ownerPassword: String,
        allowPrint: Boolean,
        allowCopy: Boolean,
        allowEdit: Boolean
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                PDDocument.load(input).use { doc ->
                    val ap = AccessPermission().apply {
                        setCanPrint(allowPrint)
                        setCanExtractContent(allowCopy)
                        setCanModify(allowEdit)
                        setCanModifyAnnotations(allowEdit)
                        setCanFillInForm(allowEdit)
                    }
                    val policy = StandardProtectionPolicy(ownerPassword, userPassword, ap).apply {
                        encryptionKeyLength = 128
                        permissions = ap
                    }
                    doc.protect(policy)
                    val out = outputFile(context, "${baseName}_encrypted")
                    FileOutputStream(out).use { doc.save(it) }
                    out
                }
            } ?: throw IllegalStateException("Cannot open PDF stream")
        }
    }

    /**
     * 4) حذف رمز عبور از فایل PDF رمزگذاری‌شده و ذخیره نسخه بدون رمز
     */
    suspend fun decryptPdf(
        context: Context,
        uri: Uri,
        baseName: String,
        currentPassword: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                PDDocument.load(input, currentPassword).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    val out = outputFile(context, "${baseName}_unlocked")
                    FileOutputStream(out).use { doc.save(it) }
                    out
                }
            } ?: throw IllegalStateException("Cannot open PDF stream")
        }
    }

    /**
     * 5) استخراج فهرست مطالب و نشانک‌های داخلی (Bookmarks / Outline)
     */
    suspend fun readOutline(
        context: Context,
        uri: Uri,
        password: String = ""
    ): List<PdfOutlineEntry> = withContext(Dispatchers.IO) {
        val result = mutableListOf<PdfOutlineEntry>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val doc = if (password.isNotEmpty()) PDDocument.load(input, password) else PDDocument.load(input)
                doc.use {
                    val outline = it.documentCatalog.documentOutline ?: return@use
                    fun walk(node: PDOutlineItem?, level: Int) {
                        var cur = node
                        while (cur != null) {
                            val pageObj = runCatching { cur.findDestinationPage(it) }.getOrNull()
                            val pIdx = if (pageObj != null) it.pages.indexOf(pageObj) else 0
                            result.add(
                                PdfOutlineEntry(
                                    title = cur.title ?: "Bookmark",
                                    pageIndex0Based = pIdx.coerceAtLeast(0),
                                    level = level
                                )
                            )
                            if (cur.firstChild != null) walk(cur.firstChild, level + 1)
                            cur = cur.nextSibling
                        }
                    }
                    walk(outline.firstChild, 0)
                }
            }
        }
        result
    }

    /**
     * 6) خواندن فیلدهای فرم استاندارد (AcroForm)
     */
    suspend fun readAcroFormFields(
        context: Context,
        uri: Uri,
        password: String = ""
    ): List<PdfAcroFieldInfo> = withContext(Dispatchers.IO) {
        val list = mutableListOf<PdfAcroFieldInfo>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val doc = if (password.isNotEmpty()) PDDocument.load(input, password) else PDDocument.load(input)
                doc.use {
                    val form = it.documentCatalog.acroForm ?: return@use
                    form.fieldIterator.forEachRemaining { f ->
                        when (f) {
                            is PDTextField -> list.add(
                                PdfAcroFieldInfo(f.fullyQualifiedName, "text", f.value.orEmpty())
                            )
                            is PDCheckBox -> list.add(
                                PdfAcroFieldInfo(f.fullyQualifiedName, "checkbox", f.isChecked.toString())
                            )
                            is PDComboBox -> list.add(
                                PdfAcroFieldInfo(
                                    f.fullyQualifiedName,
                                    "dropdown",
                                    f.value.orEmpty().joinToString(","),
                                    f.options.orEmpty()
                                )
                            )
                        }
                    }
                }
            }
        }
        list
    }

    /**
     * 7) ذخیره مقادیر جدید داخل فیلدهای AcroForm
     */
    suspend fun fillAndSaveAcroForm(
        context: Context,
        uri: Uri,
        baseName: String,
        values: Map<String, String>,
        password: String = ""
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val doc = if (password.isNotEmpty()) PDDocument.load(input, password) else PDDocument.load(input)
                doc.use {
                    val form = it.documentCatalog.acroForm ?: throw IllegalStateException("No AcroForm found")
                    values.forEach { (name, value) ->
                        val field = form.getField(name)
                        when (field) {
                            is PDTextField -> field.value = value
                            is PDCheckBox -> if (value.equals("true", true)) field.check() else field.unCheck()
                            is PDComboBox -> field.setValue(value)
                        }
                    }
                    val out = outputFile(context, "${baseName}_filled")
                    FileOutputStream(out).use { doc.save(it) }
                    out
                }
            } ?: throw IllegalStateException("Cannot open PDF stream")
        }
    }

    /**
     * 8) تبدیل واقعی PDF به فایل TXT یا HTML
     */
    suspend fun exportPdfToTextOrHtml(
        context: Context,
        uri: Uri,
        baseName: String,
        asHtml: Boolean,
        password: String = ""
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val text = extractAllText(context, uri, password).getOrThrow()
            val out = outputFile(context, baseName, if (asHtml) "html" else "txt")
            if (asHtml) {
                val safe = text
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\n", "<br/>")
                out.writeText(
                    """<!DOCTYPE html><html dir="auto"><head><meta charset="utf-8"><title>$baseName</title></head><body style="font-family:sans-serif;line-height:1.7;padding:24px;">$safe</body></html>"""
                )
            } else {
                out.writeText(text)
            }
            out
        }
    }

    /**
     * 9) آماده‌سازی فایل زبان فارسی/انگلیسی برای OCR آفلاین (Tesseract)
     * یک بار در filesDir/tessdata دانلود می‌شود و بعد از آن کاملاً آفلاین است.
     */
    suspend fun ensureTessData(
        context: Context,
        lang: String = "fas" // "fas" برای فارسی، "eng" برای انگلیسی
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val tessDir = File(context.filesDir, "tessdata").apply { mkdirs() }
            val trainedFile = File(tessDir, "$lang.traineddata")
            if (!trainedFile.exists() || trainedFile.length() < 10_000L) {
                val url = URL("https://github.com/tesseract-ocr/tessdata_fast/raw/main/$lang.traineddata")
                url.openStream().use { input ->
                    FileOutputStream(trainedFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            context.filesDir
        }
    }

    /**
     * 10) استخراج متن (OCR) فارسی یا فارسی+انگلیسی از یک صفحه تصویری PDF
     */
    suspend fun runOcrOnBitmap(
        context: Context,
        bitmap: Bitmap,
        languages: String = "fas+eng"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val langList = languages.split("+").filter { it.isNotBlank() }
            langList.forEach { ensureTessData(context, it).getOrThrow() }

            val tess = TessBaseAPI()
            val ok = tess.init(context.filesDir.absolutePath, languages)
            if (!ok) {
                tess.recycle()
                throw IllegalStateException("Tesseract init failed for $languages")
            }
            try {
                tess.setImage(bitmap)
                tess.utF8Text.orEmpty().trim()
            } finally {
                tess.recycle()
            }
        }
    }
}
