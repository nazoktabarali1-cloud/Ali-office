package com.office.suite.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * نسبت تصویر اسلاید (16:9 یا 4:3)
 */
enum class SlideAspect(val label: String, val ratio: Float, val pdfW: Int, val pdfH: Int) {
    WIDE_16_9("16:9", 16f / 9f, 960, 540),
    STANDARD_4_3("4:3", 4f / 3f, 800, 600)
}

/**
 * طرح‌بندی‌های آماده اسلاید (Layout)
 */
enum class SlideLayoutType(val labelFa: String, val labelEn: String) {
    TITLE("عنوان", "Title"),
    TITLE_CONTENT("عنوان و محتوا", "Title & Content"),
    TWO_COLUMN("دو ستونه", "Two Columns"),
    BLANK("خالی", "Blank")
}

/**
 * تم‌های آماده حرفه‌ای اسلاید
 */
data class SlideThemePreset(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val bgHex: Long,
    val titleHex: Long,
    val bodyHex: Long,
    val accentHex: Long
) {
    val bgColor get() = Color(bgHex)
    val titleColor get() = Color(titleHex)
    val bodyColor get() = Color(bodyHex)
    val accentColor get() = Color(accentHex)
}

val DefaultSlideThemes = listOf(
    SlideThemePreset("amoled", "مشکی AMOLED", "AMOLED Dark", 0xFF0B0B0F, 0xFFFFFFFF, 0xFFD1D5DB, 0xFFC43E1C),
    SlideThemePreset("corporate", "آبی شرکتی", "Corporate Blue", 0xFF0F172A, 0xFFFFFFFF, 0xFFCBD5E1, 0xFF3B82F6),
    SlideThemePreset("emerald", "سبز مدرن", "Modern Emerald", 0xFF064E3B, 0xFFFFFFFF, 0xFFD1FAE5, 0xFF10B981),
    SlideThemePreset("clean", "سفید مینیمال", "Minimal Light", 0xFFFFFFFF, 0xFF111827, 0xFF374151, 0xFFC43E1C),
    SlideThemePreset("warm", "کرم کلاسیک", "Warm Classic", 0xFFFEFCE8, 0xFF422006, 0xFF713F12, 0xFFB45309)
)

/**
 * مدل یک اسلاید در فاز ۱
 */
data class ProSlide(
    val id: Long = System.nanoTime(),
    val title: String = "",
    val body: String = "",
    val speakerNotes: String = "",
    val layout: SlideLayoutType = SlideLayoutType.TITLE_CONTENT,
    val themeId: String = "amoled",
    val customBgHex: Long? = null,
    val showSlideNumber: Boolean = true,
    val headerText: String = "",
    val footerText: String = "",
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val fontSizeSp: Int = 16,
    val lineSpacing: Float = 1.4f,
    val textAlign: String = "start" // start | center | end
)

/**
 * نسخهٔ ذخیره‌شده در تاریخچه نسخه‌ها
 */
data class PresentationVersion(
    val id: Long = System.nanoTime(),
    val label: String,
    val timestamp: String,
    val jsonSnapshot: String
)

/**
 * مدل کامل یک ارائه (Presentation)
 */
data class ProPresentation(
    val title: String = "ارائه جدید",
    val aspect: SlideAspect = SlideAspect.WIDE_16_9,
    val slides: List<ProSlide> = listOf(
        ProSlide(
            title = "عنوان ارائه",
            body = "زیرعنوان یا نام ارائه‌دهنده",
            layout = SlideLayoutType.TITLE,
            themeId = "amoled"
        )
    ),
    val lastSavedAt: String = ""
)

/**
 * موتور ذخیرهٔ خودکار، بازیابی پس از کرش، تاریخچهٔ نسخه‌ها و خروجی PDF/تصویر
 */
object SlidesPhase1Engine {

    private const val AUTOSAVE_FILE = "ali_office_slides_autosave.json"
    private const val HISTORY_DIR = "slides_versions"

    private fun nowString(): String =
        SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault()).format(Date())

    fun themeById(id: String): SlideThemePreset =
        DefaultSlideThemes.firstOrNull { it.id == id } ?: DefaultSlideThemes.first()

    /**
     * تبدیل ارائه به JSON برای ذخیرهٔ خودکار و تاریخچه
     */
    fun toJson(pres: ProPresentation): String {
        val root = JSONObject().apply {
            put("title", pres.title)
            put("aspect", pres.aspect.name)
            put("lastSavedAt", nowString())
            val arr = JSONArray()
            pres.slides.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("body", s.body)
                    put("speakerNotes", s.speakerNotes)
                    put("layout", s.layout.name)
                    put("themeId", s.themeId)
                    if (s.customBgHex != null) put("customBgHex", s.customBgHex)
                    put("showSlideNumber", s.showSlideNumber)
                    put("headerText", s.headerText)
                    put("footerText", s.footerText)
                    put("isBold", s.isBold)
                    put("isItalic", s.isItalic)
                    put("isUnderline", s.isUnderline)
                    put("fontSizeSp", s.fontSizeSp)
                    put("lineSpacing", s.lineSpacing.toDouble())
                    put("textAlign", s.textAlign)
                })
            }
            put("slides", arr)
        }
        return root.toString()
    }

    /**
     * بازیابی ارائه از JSON
     */
    fun fromJson(raw: String): ProPresentation? = runCatching {
        val root = JSONObject(raw)
        val aspect = runCatching { SlideAspect.valueOf(root.optString("aspect")) }
            .getOrDefault(SlideAspect.WIDE_16_9)
        val arr = root.optJSONArray("slides") ?: JSONArray()
        val slides = mutableListOf<ProSlide>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val layout = runCatching { SlideLayoutType.valueOf(o.optString("layout")) }
                .getOrDefault(SlideLayoutType.TITLE_CONTENT)
            slides.add(
                ProSlide(
                    id = o.optLong("id", System.nanoTime() + i),
                    title = o.optString("title"),
                    body = o.optString("body"),
                    speakerNotes = o.optString("speakerNotes"),
                    layout = layout,
                    themeId = o.optString("themeId", "amoled"),
                    customBgHex = if (o.has("customBgHex")) o.optLong("customBgHex") else null,
                    showSlideNumber = o.optBoolean("showSlideNumber", true),
                    headerText = o.optString("headerText"),
                    footerText = o.optString("footerText"),
                    isBold = o.optBoolean("isBold", false),
                    isItalic = o.optBoolean("isItalic", false),
                    isUnderline = o.optBoolean("isUnderline", false),
                    fontSizeSp = o.optInt("fontSizeSp", 16),
                    lineSpacing = o.optDouble("lineSpacing", 1.4).toFloat(),
                    textAlign = o.optString("textAlign", "start")
                )
            )
        }
        ProPresentation(
            title = root.optString("title", "ارائه جدید"),
            aspect = aspect,
            slides = if (slides.isNotEmpty()) slides else listOf(ProSlide()),
            lastSavedAt = root.optString("lastSavedAt")
        )
    }.getOrNull()

    /**
     * ذخیره خودکار (Auto-save) و بازیابی پس از کرش
     */
    fun autoSave(context: Context, pres: ProPresentation) {
        runCatching {
            val file = File(context.filesDir, AUTOSAVE_FILE)
            file.writeText(toJson(pres))
        }
    }

    fun loadAutoSaved(context: Context): ProPresentation? {
        val file = File(context.filesDir, AUTOSAVE_FILE)
        if (!file.exists()) return null
        return fromJson(file.readText())
    }

    /**
     * ثبت یک نسخه جدید در تاریخچه نسخه‌ها
     */
    fun saveVersionSnapshot(context: Context, pres: ProPresentation, label: String): PresentationVersion {
        val dir = File(context.filesDir, HISTORY_DIR).apply { mkdirs() }
        val snap = toJson(pres)
        val ts = nowString()
        val id = System.currentTimeMillis()
        File(dir, "v_$id.json").writeText(
            JSONObject().apply {
                put("label", label)
                put("timestamp", ts)
                put("snapshot", snap)
            }.toString()
        )
        return PresentationVersion(id = id, label = label, timestamp = ts, jsonSnapshot = snap)
    }

    fun loadVersions(context: Context): List<PresentationVersion> {
        val dir = File(context.filesDir, HISTORY_DIR)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.name }
            ?.mapNotNull { file ->
                runCatching {
                    val o = JSONObject(file.readText())
                    PresentationVersion(
                        id = file.nameWithoutExtension.removePrefix("v_").toLongOrNull() ?: 0L,
                        label = o.optString("label", "نسخه"),
                        timestamp = o.optString("timestamp"),
                        jsonSnapshot = o.optString("snapshot")
                    )
                }.getOrNull()
            } ?: emptyList()
    }

    /**
     * عملیات مدیریت اسلاید: کپی، حذف و جابه‌جایی
     */
    fun duplicateSlide(list: MutableList<ProSlide>, index: Int): Int {
        if (index !in list.indices) return index
        val copy = list[index].copy(id = System.nanoTime())
        list.add(index + 1, copy)
        return index + 1
    }

    fun moveSlide(list: MutableList<ProSlide>, from: Int, to: Int): Int {
        if (from !in list.indices || to !in list.indices || from == to) return from
        val item = list.removeAt(from)
        list.add(to, item)
        return to
    }

    /**
     * خروجی واقعی کل ارائه به فایل PDF (با نسبت 16:9 یا 4:3)
     */
    fun exportPresentationToPdf(
        context: Context,
        pres: ProPresentation,
        isRtl: Boolean
    ): Result<File> = runCatching {
        val doc = PdfDocument()
        val w = pres.aspect.pdfW
        val h = pres.aspect.pdfH

        pres.slides.forEachIndexed { idx, slide ->
            val info = PdfDocument.PageInfo.Builder(w, h, idx + 1).create()
            val page = doc.startPage(info)
            val canvas: Canvas = page.canvas
            val theme = themeById(slide.themeId)

            val bgInt = slide.customBgHex?.let { Color(it).toArgb() } ?: theme.bgColor.toArgb()
            canvas.drawColor(bgInt)

            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor.toArgb() }
            canvas.drawRect(0f, 0f, w.toFloat(), 10f, accentPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.titleColor.toArgb()
                textSize = 36f
                isFakeBoldText = true
                textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.bodyColor.toArgb()
                textSize = (slide.fontSizeSp * 1.4f).coerceIn(18f, 34f)
                isFakeBoldText = slide.isBold
                textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.bodyColor.toArgb()
                alpha = 180
                textSize = 14f
                textAlign = Paint.Align.CENTER
            }

            val startX = if (isRtl) w - 56f else 56f
            if (slide.headerText.isNotBlank()) {
                canvas.drawText(slide.headerText, w / 2f, 34f, metaPaint)
            }
            canvas.drawText(slide.title, startX, 110f, titlePaint)

            var y = 175f
            val lineStep = bodyPaint.textSize * slide.lineSpacing
            slide.body.split("\n").forEach { line ->
                if (y < h - 60f) {
                    canvas.drawText(line, startX, y, bodyPaint)
                    y += lineStep
                }
            }

            val footer = listOfNotNull(
                slide.footerText.takeIf { it.isNotBlank() },
                if (slide.showSlideNumber) "${idx + 1} / ${pres.slides.size}" else null
            ).joinToString("  •  ")
            if (footer.isNotBlank()) {
                canvas.drawText(footer, w / 2f, h - 22f, metaPaint)
            }
            doc.finishPage(page)
        }

        val safe = pres.title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Presentation" }
        val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        outFile
    }.onSuccess {
        Toast.makeText(
            context,
            if (isRtl) "PDF ساخته شد: ${it.name}" else "PDF exported: ${it.name}",
            Toast.LENGTH_SHORT
        ).show()
    }.onFailure {
        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
    }

    /**
     * خروجی اسلاید فعلی به تصویر PNG یا JPG
     */
    fun exportSlideAsImage(
        context: Context,
        title: String,
        slide: ProSlide,
        slideIndex: Int,
        totalSlides: Int,
        aspect: SlideAspect,
        asPng: Boolean,
        isRtl: Boolean
    ): Result<File> = runCatching {
        val w = aspect.pdfW * 2
        val h = aspect.pdfH * 2
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val theme = themeById(slide.themeId)

        val bgInt = slide.customBgHex?.let { Color(it).toArgb() } ?: theme.bgColor.toArgb()
        canvas.drawColor(bgInt)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor.toArgb() }
        canvas.drawRect(0f, 0f, w.toFloat(), 18f, accentPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.titleColor.toArgb()
            textSize = 72f
            isFakeBoldText = true
            textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.bodyColor.toArgb()
            textSize = 44f
            textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
        }

        val startX = if (isRtl) w - 110f else 110f
        canvas.drawText(slide.title, startX, 220f, titlePaint)
        var y = 340f
        slide.body.split("\n").forEach { line ->
            if (y < h - 120f) {
                canvas.drawText(line, startX, y, bodyPaint)
                y += 66f
            }
        }
        if (slide.showSlideNumber) {
            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.bodyColor.toArgb()
                alpha = 180
                textSize = 28f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${slideIndex + 1} / $totalSlides", w / 2f, h - 48f, numPaint)
        }

        val safe = title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Slide" }
        val ext = if (asPng) "png" else "jpg"
        val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safe}_s${slideIndex + 1}.$ext")
        FileOutputStream(out).use {
            bmp.compress(if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)
        }
        bmp.recycle()
        out
    }.onSuccess {
        Toast.makeText(
            context,
            if (isRtl) "تصویر ذخیره شد: ${it.name}" else "Saved image: ${it.name}",
            Toast.LENGTH_SHORT
        ).show()
    }.onFailure {
        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
    }
}
