package com.office.suite.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.hwpf.HWPFDocument
import org.apache.poi.hwpf.extractor.WordExtractor
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.UnderlinePatterns
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WordBlockType {
    HEADING_1, HEADING_2, PARAGRAPH, BULLET, NUMBERED, QUOTE
}

enum class WordAlign {
    START, CENTER, END, JUSTIFY
}

/**
 * مدل یک پاراگراف یا بلوک متنی با استایل کامل
 */
data class WordBlock(
    val id: Long = System.nanoTime(),
    val text: String = "",
    val type: WordBlockType = WordBlockType.PARAGRAPH,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val fontSizeSp: Int = 15,
    val colorHex: String = "111827",
    val align: WordAlign = WordAlign.START,
    val lineSpacing: Float = 1.45f
)

/**
 * مدل کامل سند ورد
 */
data class WordDocModel(
    val title: String = "سند جدید",
    val blocks: List<WordBlock> = listOf(WordBlock(text = "")),
    val headerText: String = "",
    val footerText: String = "",
    val showPageNumber: Boolean = true,
    val lastSavedAt: String = ""
)

data class WordVersionSnapshot(
    val id: Long = System.nanoTime(),
    val label: String,
    val timestamp: String,
    val jsonSnapshot: String
)

object WordPoiEngine {

    private const val AUTOSAVE_FILE = "ali_office_word_autosave.json"
    private const val HISTORY_DIR = "word_versions"

    private fun nowString(): String =
        SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault()).format(Date())

    /**
     * خواندن واقعی فایل‌های .docx و .doc با Apache POI
     */
    suspend fun importWordDocument(
        context: Context,
        uri: Uri,
        fileName: String
    ): Result<WordDocModel> = withContext(Dispatchers.IO) {
        runCatching {
            val isLegacyDoc = fileName.lowercase(Locale.US).endsWith(".doc") &&
                !fileName.lowercase(Locale.US).endsWith(".docx")

            val blocks = mutableListOf<WordBlock>()

            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (isLegacyDoc) {
                    HWPFDocument(stream).use { doc ->
                        val extractor = WordExtractor(doc)
                        extractor.paragraphText.forEach { raw ->
                            val clean = raw.replace("\r", "").trimEnd('\n')
                            if (clean.isNotBlank()) {
                                blocks.add(WordBlock(text = clean))
                            }
                        }
                    }
                } else {
                    XWPFDocument(stream).use { doc ->
                        doc.paragraphs.forEach { p ->
                            val text = p.text.orEmpty()
                            val firstRun = p.runs.firstOrNull()
                            val styleName = p.style?.lowercase(Locale.US).orEmpty()

                            val type = when {
                                styleName.contains("heading1") || styleName.contains("heading 1") -> WordBlockType.HEADING_1
                                styleName.contains("heading2") || styleName.contains("heading 2") -> WordBlockType.HEADING_2
                                p.numID != null -> WordBlockType.BULLET
                                else -> WordBlockType.PARAGRAPH
                            }

                            val align = when (p.alignment) {
                                ParagraphAlignment.CENTER -> WordAlign.CENTER
                                ParagraphAlignment.RIGHT -> WordAlign.END
                                ParagraphAlignment.BOTH -> WordAlign.JUSTIFY
                                else -> WordAlign.START
                            }

                            val fontSize = firstRun?.fontSize?.takeIf { it > 0 } ?: when (type) {
                                WordBlockType.HEADING_1 -> 22
                                WordBlockType.HEADING_2 -> 18
                                else -> 15
                            }

                            blocks.add(
                                WordBlock(
                                    text = text,
                                    type = type,
                                    isBold = firstRun?.isBold ?: (type == WordBlockType.HEADING_1 || type == WordBlockType.HEADING_2),
                                    isItalic = firstRun?.isItalic ?: false,
                                    isUnderline = (firstRun?.underline ?: UnderlinePatterns.NONE) != UnderlinePatterns.NONE,
                                    fontSizeSp = fontSize,
                                    colorHex = firstRun?.color ?: "111827",
                                    align = align
                                )
                            )
                        }

                        // استخراج متن جداول درون سند DOCX
                        doc.tables.forEach { table ->
                            table.rows.forEach { row ->
                                val rowLine = row.tableCells.joinToString("  |  ") { it.text.trim() }
                                if (rowLine.isNotBlank()) {
                                    blocks.add(WordBlock(text = rowLine, type = WordBlockType.PARAGRAPH))
                                }
                            }
                        }
                    }
                }
            } ?: throw IllegalStateException("Cannot open Word document stream")

            WordDocModel(
                title = fileName.removeSuffix(".docx").removeSuffix(".doc").ifBlank { "Imported Doc" },
                blocks = if (blocks.isNotEmpty()) blocks else listOf(WordBlock(text = "")),
                lastSavedAt = nowString()
            )
        }
    }

    /**
     * ساخت و ذخیرهٔ واقعی فایل .docx با حفظ استایل‌ها و پاراگراف‌ها
     */
    suspend fun exportToDocx(
        context: Context,
        model: WordDocModel
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = XWPFDocument()

            model.blocks.forEach { block ->
                val p = doc.createParagraph()
                p.alignment = when (block.align) {
                    WordAlign.CENTER -> ParagraphAlignment.CENTER
                    WordAlign.END -> ParagraphAlignment.RIGHT
                    WordAlign.JUSTIFY -> ParagraphAlignment.BOTH
                    WordAlign.START -> ParagraphAlignment.LEFT
                }

                val run = p.createRun()
                val prefix = when (block.type) {
                    WordBlockType.BULLET -> "• "
                    WordBlockType.QUOTE -> "▎ "
                    else -> ""
                }
                run.setText(prefix + block.text)
                run.isBold = block.isBold || block.type == WordBlockType.HEADING_1 || block.type == WordBlockType.HEADING_2
                run.isItalic = block.isItalic || block.type == WordBlockType.QUOTE
                if (block.isUnderline) run.underline = UnderlinePatterns.SINGLE
                run.fontSize = when (block.type) {
                    WordBlockType.HEADING_1 -> 20
                    WordBlockType.HEADING_2 -> 16
                    else -> block.fontSizeSp.coerceIn(8, 72)
                }
                val cleanHex = block.colorHex.removePrefix("#").take(6)
                if (cleanHex.length == 6) run.color = cleanHex
            }

            val safe = model.title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Document" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.docx")
            FileOutputStream(outFile).use { doc.write(it) }
            doc.close()
            outFile
        }
    }

    /**
     * خروجی سند ورد به فایل PDF چندصفحه‌ای با پشتیبانی از راست‌به‌چپ (RTL)
     */
    suspend fun exportToPdf(
        context: Context,
        model: WordDocModel,
        isRtl: Boolean
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val pdf = PdfDocument()
            val pageW = 595
            val pageH = 842
            val margin = 44f
            val contentW = (pageW - margin * 2).toInt()

            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            var canvas: Canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)

            var y = margin + 12f

            fun newPage() {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(android.graphics.Color.WHITE)
                y = margin + 12f
            }

            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.GRAY
                textSize = 9.5f
                textAlign = Paint.Align.CENTER
            }

            model.blocks.forEach { block ->
                val text = when (block.type) {
                    WordBlockType.BULLET -> "• ${block.text}"
                    WordBlockType.QUOTE -> "▎ ${block.text}"
                    else -> block.text
                }.ifEmpty { " " }

                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.BLACK
                    textSize = when (block.type) {
                        WordBlockType.HEADING_1 -> 18f
                        WordBlockType.HEADING_2 -> 15f
                        else -> block.fontSizeSp.coerceIn(9, 28).toFloat()
                    } * 0.85f
                    isFakeBoldText = block.isBold || block.type == WordBlockType.HEADING_1 || block.type == WordBlockType.HEADING_2
                    textSkewX = if (block.isItalic) -0.2f else 0f
                    isUnderlineText = block.isUnderline
                }

                val alignment = when {
                    block.align == WordAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                    isRtl && block.align == WordAlign.START -> Layout.Alignment.ALIGN_OPPOSITE
                    !isRtl && block.align == WordAlign.END -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                }

                val layout = StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, contentW)
                    .setAlignment(alignment)
                    .setLineSpacing(0f, block.lineSpacing)
                    .build()

                if (y + layout.height > pageH - margin - 18f) {
                    if (model.showPageNumber) {
                        canvas.drawText("${pageNum}", pageW / 2f, pageH - 20f, metaPaint)
                    }
                    newPage()
                }

                canvas.save()
                canvas.translate(margin, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 8f
            }

            if (model.showPageNumber) {
                canvas.drawText("${pageNum}", pageW / 2f, pageH - 20f, metaPaint)
            }
            pdf.finishPage(page)

            val safe = model.title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Document" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.pdf")
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            pdf.close()
            outFile
        }
    }

    // --- Auto-save و تاریخچهٔ نسخه‌ها ---
    fun toJson(model: WordDocModel): String = JSONObject().apply {
        put("title", model.title)
        put("headerText", model.headerText)
        put("footerText", model.footerText)
        put("showPageNumber", model.showPageNumber)
        put("lastSavedAt", nowString())
        val arr = JSONArray()
        model.blocks.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("text", b.text)
                put("type", b.type.name)
                put("b", b.isBold)
                put("i", b.isItalic)
                put("u", b.isUnderline)
                put("fs", b.fontSizeSp)
                put("c", b.colorHex)
                put("al", b.align.name)
                put("ls", b.lineSpacing.toDouble())
            })
        }
        put("blocks", arr)
    }.toString()

    fun fromJson(raw: String): WordDocModel? = runCatching {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("blocks") ?: JSONArray()
        val list = mutableListOf<WordBlock>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                WordBlock(
                    id = o.optLong("id", System.nanoTime() + i),
                    text = o.optString("text"),
                    type = runCatching { WordBlockType.valueOf(o.optString("type")) }.getOrDefault(WordBlockType.PARAGRAPH),
                    isBold = o.optBoolean("b", false),
                    isItalic = o.optBoolean("i", false),
                    isUnderline = o.optBoolean("u", false),
                    fontSizeSp = o.optInt("fs", 15),
                    colorHex = o.optString("c", "111827"),
                    align = runCatching { WordAlign.valueOf(o.optString("al")) }.getOrDefault(WordAlign.START),
                    lineSpacing = o.optDouble("ls", 1.45).toFloat()
                )
            )
        }
        WordDocModel(
            title = root.optString("title", "سند جدید"),
            blocks = if (list.isNotEmpty()) list else listOf(WordBlock(text = "")),
            headerText = root.optString("headerText"),
            footerText = root.optString("footerText"),
            showPageNumber = root.optBoolean("showPageNumber", true),
            lastSavedAt = root.optString("lastSavedAt")
        )
    }.getOrNull()

    fun autoSave(context: Context, model: WordDocModel) {
        runCatching {
            File(context.filesDir, AUTOSAVE_FILE).writeText(toJson(model))
        }
    }

    fun loadAutoSaved(context: Context): WordDocModel? {
        val file = File(context.filesDir, AUTOSAVE_FILE)
        if (!file.exists()) return null
        return fromJson(file.readText())
    }

    fun saveSnapshot(context: Context, model: WordDocModel, label: String): WordVersionSnapshot {
        val dir = File(context.filesDir, HISTORY_DIR).apply { mkdirs() }
        val snap = toJson(model)
        val ts = nowString()
        val id = System.currentTimeMillis()
        File(dir, "w_$id.json").writeText(
            JSONObject().apply {
                put("label", label)
                put("timestamp", ts)
                put("snapshot", snap)
            }.toString()
        )
        return WordVersionSnapshot(id = id, label = label, timestamp = ts, jsonSnapshot = snap)
    }

    fun loadSnapshots(context: Context): List<WordVersionSnapshot> {
        val dir = File(context.filesDir, HISTORY_DIR)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.name }
            ?.mapNotNull { file ->
                runCatching {
                    val o = JSONObject(file.readText())
                    WordVersionSnapshot(
                        id = file.nameWithoutExtension.removePrefix("w_").toLongOrNull() ?: 0L,
                        label = o.optString("label", "Snapshot"),
                        timestamp = o.optString("timestamp"),
                        jsonSnapshot = o.optString("snapshot")
                    )
                }.getOrNull()
            } ?: emptyList()
    }
}
