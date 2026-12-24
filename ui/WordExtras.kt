package com.office.suite.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WordExtraAccent = Color(0xFF185ABD)

/**
 * مدل یک قالب آمادهٔ سند
 */
data class WordTemplate(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val titleFa: String,
    val titleEn: String,
    val bodyFa: String,
    val bodyEn: String
)

/**
 * مدل یک نسخهٔ ذخیره‌شده در تاریخچه (Snapshot)
 */
data class WordSnapshot(
    val id: Long = System.nanoTime(),
    val label: String,
    val timestamp: String,
    val content: String
)

object WordTemplates {
    val all = listOf(
        WordTemplate(
            id = "letter",
            nameFa = "نامه رسمی",
            nameEn = "Official Letter",
            titleFa = "نامه رسمی",
            titleEn = "Official Letter",
            bodyFa = """
                # موضوع: [عنوان درخواست]
                تاریخ: ۱۴۰۵/۱۰/۰۳
                شماره: ۱۴۰۵/۱۲۴

                با سلام و احترام،

                بدین‌وسیله به استحضار می‌رساند که [شرح مختصر موضوع و درخواست].

                خواهشمند است دستور فرمایید اقدامات لازم در این خصوص انجام پذیرد.

                با تشکر و احترام
                [نام و نام خانوادگی]
                [سمت / اطلاعات تماس]
            """.trimIndent(),
            bodyEn = """
                # Subject: [Request Title]
                Date: December 24, 2026

                Dear [Recipient Name],

                I am writing to formally request [brief description of your request].

                Thank you for your time and consideration.

                Sincerely,
                [Your Name]
                [Title / Contact Information]
            """.trimIndent()
        ),
        WordTemplate(
            id = "resume",
            nameFa = "رزومه (CV)",
            nameEn = "Resume / CV",
            titleFa = "رزومه",
            titleEn = "Resume",
            bodyFa = """
                # نام و نام خانوادگی
                عنوان شغلی | ایمیل | شماره تماس | لینک گیت‌هاب

                ## درباره من
                خلاصه‌ای دو تا سه خطی از تخصص‌ها، دستاوردها و اهداف شغلی شما.

                ## سوابق کاری
                • عنوان شغلی — نام شرکت (سال شروع تا اکنون)
                  شرح دستاوردها و مسئولیت‌های کلیدی.

                ## تحصیلات
                • مقطع و رشته — نام دانشگاه (سال فارغ‌التحصیلی)

                ## مهارت‌ها
                • فنی: [مهارت ۱]، [مهارت ۲]، [مهارت ۳]
                • نرم: مدیریت زمان، کار تیمی، حل مسئله
            """.trimIndent(),
            bodyEn = """
                # Full Name
                Job Title | Email | Phone | GitHub

                ## Summary
                A concise 2-3 sentence overview of your expertise, achievements, and career goals.

                ## Experience
                • Role Title — Company Name (Start – Present)
                  Key responsibilities and measurable impact.

                ## Education
                • Degree & Major — University Name (Year)

                ## Skills
                • Technical: [Skill 1], [Skill 2], [Skill 3]
                • Soft Skills: Communication, Leadership, Problem Solving
            """.trimIndent()
        ),
        WordTemplate(
            id = "minutes",
            nameFa = "صورتجلسه",
            nameEn = "Meeting Minutes",
            titleFa = "صورتجلسه",
            titleEn = "Meeting Minutes",
            bodyFa = """
                # صورتجلسه: [موضوع جلسه]
                تاریخ: ۱۴۰۵/۱۰/۰۳ | ساعت: ۱۰:۰۰ | مکان: [حضوری/آنلاین]

                ## حاضران
                • [نام نفر اول]
                • [نام نفر دوم]

                ## دستور جلسه و موارد مطرح‌شده
                ۱. [مورد اول]
                ۲. [مورد دوم]

                ## مصوبات و پیگیری‌ها
                | ردیف | اقدام | مسئول | مهلت |
                |---|---|---|---|
                | ۱ | [شرح کار] | [نام] | [تاریخ] |
                | ۲ | [شرح کار] | [نام] | [تاریخ] |
            """.trimIndent(),
            bodyEn = """
                # Meeting Minutes: [Topic]
                Date: Dec 24, 2026 | Time: 10:00 | Location: [Room/Online]

                ## Attendees
                • [Person 1]
                • [Person 2]

                ## Agenda & Notes
                1. [Discussion point 1]
                2. [Discussion point 2]

                ## Action Items
                | # | Task | Owner | Due Date |
                |---|---|---|---|
                | 1 | [Description] | [Name] | [Date] |
                | 2 | [Description] | [Name] | [Date] |
            """.trimIndent()
        ),
        WordTemplate(
            id = "report",
            nameFa = "گزارش پروژه",
            nameEn = "Project Report",
            titleFa = "گزارش پروژه",
            titleEn = "Project Report",
            bodyFa = """
                # گزارش پیشرفت پروژه [نام پروژه]
                تهیه‌کننده: [نام] | دوره گزارش: [بازه زمانی]

                ## خلاصه مدیریتی
                مرور کوتاه بر وضعیت کلی، دستاوردها و چالش‌های اصلی.

                ## کارهای انجام‌شده
                • [مورد ۱]
                • [مورد ۲]

                ## ریسک‌ها و موانع
                • [مورد و راهکار پیشنهادی]

                ## برنامه دوره بعد
                ۱. [اولویت اول]
                ۲. [اولویت دوم]
            """.trimIndent(),
            bodyEn = """
                # Project Progress Report: [Project Name]
                Author: [Name] | Reporting Period: [Dates]

                ## Executive Summary
                Brief overview of overall status, key wins, and blockers.

                ## Completed Milestones
                • [Milestone 1]
                • [Milestone 2]

                ## Risks & Issues
                • [Risk and mitigation plan]

                ## Next Steps
                1. [Priority 1]
                2. [Priority 2]
            """.trimIndent()
        ),
        WordTemplate(
            id = "contract",
            nameFa = "توافق‌نامه ساده",
            nameEn = "Simple Agreement",
            titleFa = "توافق‌نامه",
            titleEn = "Simple Agreement",
            bodyFa = """
                # توافق‌نامه همکاری / خدمات
                تاریخ تنظیم: ۱۴۰۵/۱۰/۰۳

                ## طرفین قرارداد
                • طرف اول: [نام کامل / شرکت]
                • طرف دوم: [نام کامل / شرکت]

                ## موضوع توافق
                [شرح دقیق خدمات یا تعهدات طرفین]

                ## مبلغ و نحوه پرداخت
                مبلغ کل: [مبلغ] | نحوه پرداخت: [شرایط]

                ## مدت اعتبار
                از تاریخ [شروع] تا تاریخ [پایان]

                امضای طرف اول: _______________     امضای طرف دوم: _______________
            """.trimIndent(),
            bodyEn = """
                # Service Agreement
                Date: December 24, 2026

                ## Parties
                • Party A: [Full Name / Company]
                • Party B: [Full Name / Company]

                ## Scope of Work
                [Clear description of deliverables and responsibilities]

                ## Compensation
                Total Fee: [Amount] | Payment Terms: [Schedule]

                ## Duration
                Effective from [Start Date] until [End Date]

                Party A Signature: _____________     Party B Signature: _____________
            """.trimIndent()
        ),
        WordTemplate(
            id = "paper",
            nameFa = "مقاله دانشگاهی",
            nameEn = "Academic Paper",
            titleFa = "مقاله",
            titleEn = "Academic Paper",
            bodyFa = """
                # عنوان مقاله
                نویسنده: [نام و نام خانوادگی] | دانشگاه: [نام دانشگاه]

                ## چکیده
                خلاصه هدف، روش تحقیق و نتایج کلیدی مقاله در یک پاراگراف.

                ## ۱. مقدمه
                بیان مسئله و اهمیت موضوع.

                ## ۲. روش‌شناسی
                شرح داده‌ها، ابزارها و مراحل انجام پژوهش.

                ## ۳. یافته‌ها و تحلیل
                ارائه نتایج اصلی و مقایسه آن‌ها.

                ## ۴. نتیجه‌گیری و منابع
                جمع‌بندی نهایی و فهرست مراجع.
            """.trimIndent(),
            bodyEn = """
                # Paper Title
                Author: [Full Name] | Affiliation: [University]

                ## Abstract
                A brief summary of objectives, methodology, and main findings.

                ## 1. Introduction
                Problem statement and significance of the study.

                ## 2. Methodology
                Data sources, tools, and research workflow.

                ## 3. Results & Discussion
                Key findings and interpretation.

                ## 4. Conclusion & References
                Final takeaways and cited sources.
            """.trimIndent()
        )
    )
}

/**
 * ابزارهای کمکی پردازش متن و خروجی پیشرفته ورد
 */
object WordExportEngine {

    fun countOccurrences(text: String, query: String, ignoreCase: Boolean = true): Int {
        if (query.isEmpty()) return 0
        var count = 0
        var idx = 0
        while (true) {
            val found = text.indexOf(query, startIndex = idx, ignoreCase = ignoreCase)
            if (found < 0) break
            count++
            idx = found + query.length
        }
        return count
    }

    fun exportStyledHtml(
        context: Context,
        title: String,
        bodyText: String,
        headerText: String,
        footerText: String,
        watermarkText: String,
        footnotes: List<String>,
        isRtl: Boolean
    ) {
        try {
            val dirAttr = if (isRtl) "rtl" else "ltr"
            val alignAttr = if (isRtl) "right" else "left"

            val formattedBody = bodyText.lines().joinToString("\n") { raw ->
                val escaped = raw
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                when {
                    escaped.startsWith("## ") -> "<h2>${escaped.removePrefix("## ")}</h2>"
                    escaped.startsWith("# ") -> "<h1>${escaped.removePrefix("# ")}</h1>"
                    escaped.startsWith("• ") -> "<li>${escaped.removePrefix("• ")}</li>"
                    escaped.isBlank() -> "<br/>"
                    else -> "<p>$escaped</p>"
                }
            }

            val fnHtml = if (footnotes.isNotEmpty()) {
                "<hr/><ol class='footnotes'>" + footnotes.joinToString("") { "<li>$it</li>" } + "</ol>"
            } else ""

            val wmHtml = if (watermarkText.isNotBlank()) {
                "<div class='wm'>$watermarkText</div>"
            } else ""

            val html = """
                <!DOCTYPE html>
                <html dir="$dirAttr">
                <head>
                  <meta charset="utf-8" />
                  <title>$title</title>
                  <style>
                    body { font-family: Tahoma, "Segoe UI", Arial, sans-serif; margin: 40px auto; max-width: 794px; padding: 36px 48px; line-height: 1.8; color: #111827; text-align: $alignAttr; position: relative; }
                    h1 { color: #185abd; border-bottom: 1px solid #e5e7eb; padding-bottom: 6px; font-size: 22px; }
                    h2 { color: #1e40af; font-size: 17px; margin-top: 18px; }
                    p { margin: 6px 0; }
                    header, footer { font-size: 11px; color: #6b7280; text-align: center; padding: 8px 0; }
                    header { border-bottom: 1px dashed #d1d5db; margin-bottom: 18px; }
                    footer { border-top: 1px dashed #d1d5db; margin-top: 24px; }
                    .footnotes { font-size: 12px; color: #4b5563; }
                    .wm { position: fixed; top: 42%; left: 0; right: 0; text-align: center; font-size: 56px; font-weight: 800; color: rgba(24,90,189,0.08); transform: rotate(-30deg); pointer-events: none; }
                  </style>
                </head>
                <body>
                  $wmHtml
                  ${if (headerText.isNotBlank()) "<header>$headerText</header>" else ""}
                  $formattedBody
                  $fnHtml
                  ${if (footerText.isNotBlank()) "<footer>$footerText</footer>" else ""}
                </body>
                </html>
            """.trimIndent()

            val safeName = title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Document" }
            val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safeName}_styled.html")
            out.writeText(html)

            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${out.name}" else "Saved: ${out.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportMarkdown(
        context: Context,
        title: String,
        bodyText: String,
        footnotes: List<String>,
        isRtl: Boolean
    ) {
        try {
            val md = buildString {
                append(bodyText)
                if (footnotes.isNotEmpty()) {
                    append("\n\n---\n")
                    footnotes.forEachIndexed { idx, fn ->
                        appendLine("[^${idx + 1}]: $fn")
                    }
                }
            }
            val safeName = title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Document" }
            val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safeName.md")
            out.writeText(md)
            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${out.name}" else "Saved: ${out.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun runMailMerge(template: String, csvData: String): List<String> {
        val lines = csvData.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 2) return emptyList()
        val headers = lines[0].split(",").map { it.trim().removeSurrounding("\"") }
        return lines.drop(1).map { line ->
            val cols = line.split(",").map { it.trim().removeSurrounding("\"") }
            var merged = template
            headers.forEachIndexed { idx, key ->
                merged = merged.replace("{{$key}}", cols.getOrNull(idx).orEmpty())
            }
            merged
        }
    }
}

/**
 * 1) گالری قالب‌های آماده اسناد
 */
@Composable
fun WordTemplatesDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onSelect: (WordTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "قالب‌های آماده ورد" else "Document Templates",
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
                    .height(270.dp)
            ) {
                items(WordTemplates.all) { tpl ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .clickable {
                                onSelect(tpl)
                                onDismiss()
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(WordExtraAccent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("W", color = WordExtraAccent, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                        Text(
                            text = if (isRtl) tpl.nameFa else tpl.nameEn,
                            color = palette.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = (if (isRtl) tpl.bodyFa else tpl.bodyEn).lines().firstOrNull().orEmpty(),
                            color = palette.textMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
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
 * 2) سازندهٔ جدول سفارشی (Markdown / Unicode)
 */
@Composable
fun WordTableBuilderDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onInsert: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var rows by remember { mutableStateOf(3) }
    var cols by remember { mutableStateOf(3) }
    var useMarkdown by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "ساخت جدول سفارشی" else "Custom Table Builder",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "تعداد ردیف‌ها: $rows" else "Rows: $rows", color = palette.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { if (rows > 1) rows-- }) { Text("−") }
                        OutlinedButton(onClick = { if (rows < 12) rows++ }) { Text("+") }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "تعداد ستون‌ها: $cols" else "Columns: $cols", color = palette.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { if (cols > 1) cols-- }) { Text("−") }
                        OutlinedButton(onClick = { if (cols < 8) cols++ }) { Text("+") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = useMarkdown,
                        onClick = { useMarkdown = true },
                        label = { Text("Markdown") }
                    )
                    FilterChip(
                        selected = !useMarkdown,
                        onClick = { useMarkdown = false },
                        label = { Text(if (isRtl) "کادربندی‌شده" else "Boxed") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tableText = if (useMarkdown) {
                        buildString {
                            append("| ")
                            append((1..cols).joinToString(" | ") { if (isRtl) "ستون $it" else "Col $it" })
                            appendLine(" |")
                            append("|")
                            append((1..cols).joinToString("|") { "---" })
                            appendLine("|")
                            repeat(rows) {
                                append("| ")
                                append((1..cols).joinToString(" | ") { " " })
                                appendLine(" |")
                            }
                        }
                    } else {
                        val cell = "────────"
                        val top = "┌" + (1..cols).joinToString("┬") { cell } + "┐"
                        val mid = "├" + (1..cols).joinToString("┼") { cell } + "┤"
                        val bot = "└" + (1..cols).joinToString("┴") { cell } + "┘"
                        val rowLine = "│" + (1..cols).joinToString("│") { "        " } + "│"
                        buildString {
                            appendLine(top)
                            for (r in 1..rows) {
                                appendLine(rowLine)
                                if (r < rows) appendLine(mid)
                            }
                            appendLine(bot)
                        }
                    }
                    onInsert("\n$tableText\n")
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = WordExtraAccent)
            ) {
                Text(if (isRtl) "درج جدول" else "Insert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "انصراف" else "Cancel", color = palette.textMuted)
            }
        }
    )
}

/**
 * 3) گالری نمادها و علائم پرکاربرد
 */
@Composable
fun WordSymbolsDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onInsert: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val symbols = listOf(
        "«", "»", "،", "؛", "؟", "٪", "—", "…",
        "±", "×", "÷", "≈", "≠", "≤", "≥", "∞",
        "∑", "√", "π", "α", "β", "Δ", "→", "←",
        "✓", "✕", "★", "●", "©", "®", "™", "€",
        "$", "£", "°", "½", "¼", "¾", "☐", "☑"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "درج نماد و کاراکتر خاص" else "Insert Symbol",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.height(230.dp)
            ) {
                items(symbols) { sym ->
                    Surface(
                        onClick = {
                            onInsert(sym)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(6.dp),
                        color = palette.surface,
                        modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(6.dp))
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        ) {
                            Text(text = sym, color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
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
 * 4) ابزار ترکیب نامه (Mail Merge) با ورودی CSV
 */
@Composable
fun WordMailMergeDialog(
    currentTemplate: String,
    palette: AppPalette,
    isRtl: Boolean,
    onApplyMerged: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var csvData by remember {
        mutableStateOf("name,role\nعلی رضایی,مدیر پروژه\nسارا محمدی,طراح رابط کاربری")
    }
    var previewCount by remember { mutableStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "ترکیب نامه (Mail Merge)" else "Mail Merge",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isRtl) {
                        "در متن سند از متغیرهایی مثل {{name}} و {{role}} استفاده کنید و لیست CSV را پایین وارد نمایید:"
                    } else {
                        "Use placeholders like {{name}} and {{role}} in your doc, then enter CSV rows below:"
                    },
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = csvData,
                    onValueChange = { csvData = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                )
                if (previewCount > 0) {
                    Text(
                        text = if (isRtl) "$previewCount نسخه تولید شد." else "$previewCount copies generated.",
                        color = WordExtraAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val results = WordExportEngine.runMailMerge(currentTemplate, csvData)
                    previewCount = results.size
                    if (results.isNotEmpty()) {
                        onApplyMerged(results.joinToString("\n\n[ --- صفحه بعد --- ]\n\n"))
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = WordExtraAccent)
            ) {
                Text(if (isRtl) "تولید و درج" else "Merge & Insert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted)
            }
        }
    )
}

/**
 * 5) تاریخچهٔ نسخه‌های ذخیره‌شده (Version History / Snapshots)
 */
@Composable
fun WordHistoryDialog(
    snapshots: MutableList<WordSnapshot>,
    currentText: String,
    palette: AppPalette,
    isRtl: Boolean,
    onRestore: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "تاریخچه نسخه‌های سند" else "Version History",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                        val num = snapshots.size + 1
                        snapshots.add(
                            0,
                            WordSnapshot(
                                label = if (isRtl) "نسخه $num" else "Version $num",
                                timestamp = ts,
                                content = currentText
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WordExtraAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isRtl) "+ ثبت نسخه فعلی" else "+ Save Current Snapshot")
                }

                if (snapshots.isEmpty()) {
                    Text(
                        text = if (isRtl) "هنوز نسخه‌ای ذخیره نشده است." else "No snapshots saved yet.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(max = 210.dp)
                    ) {
                        items(snapshots, key = { it.id }) { snap ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surface)
                                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snap.label, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                    Text(
                                        "${snap.timestamp} • ${snap.content.length} chars",
                                        color = palette.textMuted,
                                        fontSize = 10.5.sp
                                    )
                                }
                                TextButton(onClick = {
                                    onRestore(snap.content)
                                    onDismiss()
                                }) {
                                    Text(if (isRtl) "بازیابی" else "Restore", color = WordExtraAccent, fontSize = 12.sp)
                                }
                            }
                        }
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
