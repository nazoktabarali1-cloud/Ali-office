package com.office.suite.ui

import android.content.Context
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.office.suite.AppPalette
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private val SlidesExtraAccent = Color(0xFFC43E1C)

/**
 * مدل یک خط یا هایلایت آزاد روی اسلاید
 */
data class SlideInkStroke(
    val color: Color,
    val width: Float,
    val isHighlighter: Boolean = false,
    val points: List<Offset>
)

/**
 * مدل دادهٔ قالب آماده برای افزودن سریع اسلاید
 */
data class SlideTemplate(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val titleFa: String,
    val titleEn: String,
    val bodyFa: String,
    val bodyEn: String,
    val body2Fa: String = "",
    val body2En: String = "",
    val layout: String = "content",
    val bgHex: String = "#FFFFFF",
    val textHex: String = "#111827"
)

/**
 * مدل انتقال اطلاعات اسلاید برای خروجی PDF / JSON و Presenter View
 */
data class SlideExportModel(
    val title: String,
    val body: String,
    val body2: String = "",
    val layout: String = "content",
    val notes: String = "",
    val bgHex: String = "#FFFFFF",
    val textHex: String = "#111827",
    val transition: String = "fade"
)

object SlidesTemplates {
    val all = listOf(
        SlideTemplate(
            id = "hero",
            nameFa = "اسلاید عنوان",
            nameEn = "Title Slide",
            titleFa = "عنوان اصلی ارائه",
            titleEn = "Main Presentation Title",
            bodyFa = "زیرعنوان • نام ارائه‌دهنده • تاریخ",
            bodyEn = "Subtitle • Presenter Name • Date",
            layout = "title",
            bgHex = "#1E293B",
            textHex = "#F8FAFC"
        ),
        SlideTemplate(
            id = "agenda",
            nameFa = "فهرست مطالب",
            nameEn = "Agenda",
            titleFa = "فهرست مطالب",
            titleEn = "Agenda",
            bodyFa = "۱. معرفی و هدف\n۲. تحلیل وضعیت موجود\n۳. راهکار پیشنهادی\n۴. جمع‌بندی و زمان‌بندی",
            bodyEn = "1. Introduction & Goal\n2. Current State\n3. Proposed Solution\n4. Summary & Timeline",
            layout = "content",
            bgHex = "#FFFFFF",
            textHex = "#111827"
        ),
        SlideTemplate(
            id = "compare",
            nameFa = "مقایسه دو ستونه",
            nameEn = "Comparison",
            titleFa = "مقایسه گزینه‌ها",
            titleEn = "Options Comparison",
            bodyFa = "گزینه اول:\n• هزینه کمتر\n• اجرای سریع\n• نیاز به منابع محدود",
            bodyEn = "Option A:\n• Lower cost\n• Faster rollout\n• Minimal resources",
            body2Fa = "گزینه دوم:\n• مقیاس‌پذیری بالا\n• امکانات پیشرفته\n• پایداری بلندمدت",
            body2En = "Option B:\n• High scalability\n• Advanced features\n• Long-term stability",
            layout = "twocol",
            bgHex = "#F8FAFC",
            textHex = "#0F172A"
        ),
        SlideTemplate(
            id = "kpi",
            nameFa = "شاخص‌های کلیدی",
            nameEn = "Key Metrics",
            titleFa = "نتایج و شاخص‌های کلیدی",
            titleEn = "Key Results & Metrics",
            bodyFa = "رشد فروش: +۴۲٪\nرضایت مشتریان: ۹۴٪",
            bodyEn = "Revenue Growth: +42%\nCustomer Satisfaction: 94%",
            body2Fa = "کاهش هزینه: -۱۸٪\nکاربران فعال: ۱۲,۵۰۰+",
            body2En = "Cost Reduction: -18%\nActive Users: 12,500+",
            layout = "twocol",
            bgHex = "#EFF6FF",
            textHex = "#1E3A8A"
        ),
        SlideTemplate(
            id = "quote",
            nameFa = "نقل‌قول",
            nameEn = "Quote",
            titleFa = "نکته کلیدی",
            titleEn = "Key Takeaway",
            bodyFa = "«سادگی در طراحی، پیچیدگی را از کاربر پنهان می‌کند.»",
            bodyEn = "“Simplicity in design hides complexity from the user.”",
            layout = "title",
            bgHex = "#FEF3C7",
            textHex = "#78350F"
        ),
        SlideTemplate(
            id = "thanks",
            nameFa = "پایان و سپاس",
            nameEn = "Thank You",
            titleFa = "سپاس از توجه شما",
            titleEn = "Thank You!",
            bodyFa = "پرسش و پاسخ • راه‌های ارتباطی",
            bodyEn = "Questions & Answers • Contact Info",
            layout = "title",
            bgHex = "#000000",
            textHex = "#FFFFFF"
        )
    )
}

/**
 * لایهٔ رسم قلم آزاد و هایلایتر روی بوم اسلاید
 */
@Composable
fun SlideDrawingOverlay(
    strokes: MutableList<SlideInkStroke>,
    enabled: Boolean,
    color: Color,
    strokeWidth: Float,
    isHighlighter: Boolean,
    modifier: Modifier = Modifier
) {
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (enabled) {
                    Modifier.pointerInput(color, strokeWidth, isHighlighter) {
                        detectDragGestures(
                            onDragStart = { start -> activePoints = listOf(start) },
                            onDrag = { change, _ ->
                                change.consume()
                                activePoints = activePoints + change.position
                            },
                            onDragEnd = {
                                if (activePoints.size > 1) {
                                    strokes.add(
                                        SlideInkStroke(
                                            color = if (isHighlighter) color.copy(alpha = 0.38f) else color,
                                            width = if (isHighlighter) 26f else strokeWidth,
                                            isHighlighter = isHighlighter,
                                            points = activePoints
                                        )
                                    )
                                }
                                activePoints = emptyList()
                            }
                        )
                    }
                } else Modifier
            )
    ) {
        strokes.forEach { st ->
            if (st.points.size >= 2) {
                val path = Path().apply {
                    moveTo(st.points.first().x, st.points.first().y)
                    st.points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = path,
                    color = st.color,
                    style = Stroke(
                        width = st.width,
                        cap = if (st.isHighlighter) StrokeCap.Square else StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
        if (activePoints.size >= 2) {
            val path = Path().apply {
                moveTo(activePoints.first().x, activePoints.first().y)
                activePoints.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                path = path,
                color = if (isHighlighter) color.copy(alpha = 0.38f) else color,
                style = Stroke(
                    width = if (isHighlighter) 26f else strokeWidth,
                    cap = if (isHighlighter) StrokeCap.Square else StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

/**
 * ابزارهای خروجی واقعی PDF افقی ۱۶:۹ و JSON برای ارائه
 */
object SlidesExportTools {

    fun exportSlidesToPdf(
        context: Context,
        deckTitle: String,
        slides: List<SlideExportModel>,
        isRtl: Boolean
    ) {
        try {
            val doc = PdfDocument()
            val pageW = 842 // A4 Landscape
            val pageH = 474 // 16:9 ratio matching pageW

            slides.forEachIndexed { index, slide ->
                val info = PdfDocument.PageInfo.Builder(pageW, pageH, index + 1).create()
                val page = doc.startPage(info)
                val canvas: AndroidCanvas = page.canvas

                val bgInt = try {
                    android.graphics.Color.parseColor(slide.bgHex)
                } catch (_: Exception) {
                    android.graphics.Color.WHITE
                }
                val fgInt = try {
                    android.graphics.Color.parseColor(slide.textHex)
                } catch (_: Exception) {
                    android.graphics.Color.BLACK
                }

                canvas.drawColor(bgInt)

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fgInt
                    textSize = 28f
                    isFakeBoldText = true
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fgInt
                    textSize = 16f
                }
                val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fgInt
                    alpha = 140
                    textSize = 11f
                }

                val startX = 54f
                if (slide.layout != "blank") {
                    canvas.drawText(slide.title, startX, 90f, titlePaint)
                }

                if (slide.layout == "twocol") {
                    var y1 = 150f
                    slide.body.lines().forEach { line ->
                        canvas.drawText(line, startX, y1, bodyPaint)
                        y1 += 24f
                    }
                    var y2 = 150f
                    slide.body2.lines().forEach { line ->
                        canvas.drawText(line, pageW / 2f + 16f, y2, bodyPaint)
                        y2 += 24f
                    }
                } else {
                    var y = if (slide.layout == "title") 220f else 150f
                    slide.body.lines().forEach { line ->
                        canvas.drawText(line, startX, y, bodyPaint)
                        y += 26f
                        if (y > pageH - 40f) return@forEach
                    }
                }

                canvas.drawText("${index + 1} / ${slides.size}", pageW - 64f, pageH - 22f, numPaint)
                doc.finishPage(page)
            }

            val safeName = deckTitle.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Presentation" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safeName.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(
                context,
                if (isRtl) "فایل PDF ساخته شد: ${outFile.name}" else "PDF exported: ${outFile.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportDeckToJson(
        context: Context,
        deckTitle: String,
        slides: List<SlideExportModel>,
        isRtl: Boolean
    ) {
        try {
            val arr = JSONArray()
            slides.forEach { s ->
                arr.put(
                    JSONObject().apply {
                        put("title", s.title)
                        put("body", s.body)
                        put("body2", s.body2)
                        put("layout", s.layout)
                        put("notes", s.notes)
                        put("bgHex", s.bgHex)
                        put("textHex", s.textHex)
                        put("transition", s.transition)
                    }
                )
            }
            val safeName = deckTitle.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Presentation" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safeName.json")
            outFile.writeText(arr.toString(2))
            Toast.makeText(
                context,
                if (isRtl) "پروژه ذخیره شد: ${outFile.name}" else "Saved: ${outFile.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * دیالوگ انتخاب قالب آماده (Templates Gallery)
 */
@Composable
fun SlidesTemplatesDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onSelect: (SlideTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "قالب‌های آماده اسلاید" else "Slide Templates",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
            ) {
                items(SlidesTemplates.all) { tpl ->
                    val bg = try { Color(android.graphics.Color.parseColor(tpl.bgHex)) } catch (_: Exception) { Color.White }
                    val fg = try { Color(android.graphics.Color.parseColor(tpl.textHex)) } catch (_: Exception) { Color.Black }
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            .clickable {
                                onSelect(tpl)
                                onDismiss()
                            }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isRtl) tpl.nameFa else tpl.nameEn,
                            color = fg,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isRtl) tpl.titleFa else tpl.titleEn,
                            color = fg.copy(alpha = 0.78f),
                            fontSize = 9.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
            }
        }
    )
}

/**
 * حالت ارائهٔ حرفه‌ای (Presenter View) همراه با تایمر، پیش‌نمایش اسلاید بعدی و یادداشت سخنران
 */
@Composable
fun SlidesPresenterViewDialog(
    slides: List<SlideExportModel>,
    startIndex: Int,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    var index by remember { mutableStateOf(startIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))) }
    var elapsedSeconds by remember { mutableStateOf(0) }
    var timerRunning by remember { mutableStateOf(true) }

    LaunchedEffect(timerRunning) {
        while (timerRunning) {
            delay(1000)
            elapsedSeconds++
        }
    }

    val mins = elapsedSeconds / 60
    val secs = elapsedSeconds % 60
    val timerText = "%02d:%02d".format(mins, secs)

    val current = slides.getOrNull(index)
    val nextSlide = slides.getOrNull(index + 1)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0A0C))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Presenter Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = timerText,
                        color = Color(0xFFFDE047),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { timerRunning = !timerRunning }) {
                        Text(
                            if (timerRunning) (if (isRtl) "توقف" else "Pause") else (if (isRtl) "ادامه" else "Resume"),
                            color = Color.White,
                            fontSize = 12.sp
                        )
                    }
                    TextButton(onClick = { elapsedSeconds = 0 }) {
                        Text(if (isRtl) "صفر" else "Reset", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                    }
                }
                Text(
                    text = "${index + 1} / ${slides.size}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = onDismiss) {
                    Text(if (isRtl) "خروج" else "Exit", color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold)
                }
            }

            // Current Slide Preview
            if (current != null) {
                val bg = try { Color(android.graphics.Color.parseColor(current.bgHex)) } catch (_: Exception) { Color.White }
                val fg = try { Color(android.graphics.Color.parseColor(current.textHex)) } catch (_: Exception) { Color.Black }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(2.dp, SlidesExtraAccent, RoundedCornerShape(10.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    if (current.layout != "blank") {
                        Text(current.title, color = fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(current.body, color = fg.copy(alpha = 0.9f), fontSize = 13.5.sp, lineHeight = 20.sp)
                }
            }

            // Speaker Notes
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141418))
                    .border(1.dp, Color(0xFF26262C), RoundedCornerShape(10.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isRtl) "یادداشت سخنران" else "Speaker Notes",
                    color = Color(0xFF9CA3AF),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = current?.notes?.ifBlank {
                        if (isRtl) "یادداشتی برای این اسلاید ثبت نشده است." else "No notes for this slide."
                    }.orEmpty(),
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )
            }

            // Next Slide Preview + Navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRtl) "اسلاید بعدی:" else "Next Slide:",
                        color = Color(0xFF9CA3AF),
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = nextSlide?.title ?: if (isRtl) "(پایان ارائه)" else "(End of deck)",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { if (index > 0) index-- },
                        enabled = index > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF26262C))
                    ) { Text(if (isRtl) "قبلی" else "Prev") }
                    Button(
                        onClick = { if (index < slides.lastIndex) index++ },
                        enabled = index < slides.lastIndex,
                        colors = ButtonDefaults.buttonColors(containerColor = SlidesExtraAccent)
                    ) { Text(if (isRtl) "بعدی" else "Next") }
                }
            }
        }
    }
}

/**
 * دیالوگ رنگ پس‌زمینه و اعمال روی اسلاید جاری یا همه اسلایدها
 */
@Composable
fun SlidesBackgroundDialog(
    palette: AppPalette,
    isRtl: Boolean,
    currentBgHex: String,
    onApply: (bgHex: String, textHex: String, applyAll: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf(
        "#FFFFFF" to "#111827",
        "#F8FAFC" to "#0F172A",
        "#EFF6FF" to "#1E3A8A",
        "#FEF3C7" to "#78350F",
        "#ECFDF5" to "#065F46",
        "#1E293B" to "#F8FAFC",
        "#000000" to "#FFFFFF",
        "#450A0A" to "#FEE2E2"
    )
    var selectedPair by remember { mutableStateOf(presets.find { it.first.equals(currentBgHex, true) } ?: presets[0]) }
    var applyAll by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "پس‌زمینه اسلاید" else "Slide Background",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { pair ->
                        val bg = Color(android.graphics.Color.parseColor(pair.first))
                        val isSel = pair.first == selectedPair.first
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(bg)
                                .border(
                                    width = if (isSel) 2.5.dp else 1.dp,
                                    color = if (isSel) SlidesExtraAccent else palette.border,
                                    shape = CircleShape
                                )
                                .clickable { selectedPair = pair }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = applyAll,
                        onCheckedChange = { applyAll = it },
                        colors = CheckboxDefaults.colors(checkedColor = SlidesExtraAccent)
                    )
                    Text(
                        text = if (isRtl) "اعمال روی همه اسلایدها" else "Apply to all slides",
                        color = palette.text,
                        fontSize = 12.5.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(selectedPair.first, selectedPair.second, applyAll)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = SlidesExtraAccent)
            ) {
                Text(if (isRtl) "اعمال" else "Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted)
            }
        }
    )
}
