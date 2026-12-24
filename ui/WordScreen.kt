package com.office.suite.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private val WordAccent = Color(0xFF185ABD)

private data class WordComment(
    val id: Long = System.nanoTime(),
    val text: String,
    val time: String
)

@Composable
fun WordScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ali_office_word_prefs", Context.MODE_PRIVATE) }

    var activeRibbonTab by remember { mutableStateOf("Home") }
    var docTitle by remember {
        mutableStateOf(
            prefs.getString("title", null) ?: if (isRtl) "سند جدید" else "Document1"
        )
    }
    var docText by remember {
        mutableStateOf(
            prefs.getString("text", null)
                ?: if (isRtl) "# عنوان سند\n\nشروع به تایپ کنید. برای ساخت فهرست مطالب خودکار از # و ## در ابتدای تیترها استفاده کنید."
                else "# Document Title\n\nStart typing here. Use # and ## at the start of headings for auto Table of Contents."
        )
    }

    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }

    // Formatting states
    var isBold by remember { mutableStateOf(false) }
    var isItalic by remember { mutableStateOf(false) }
    var isUnderline by remember { mutableStateOf(false) }
    var isStrike by remember { mutableStateOf(false) }
    var fontSizeSp by remember { mutableStateOf(15) }
    var zoomPercent by remember { mutableStateOf(100) }
    var fontFamilyKey by remember { mutableStateOf("sans") } // sans | serif | mono
    var textColorKey by remember { mutableStateOf("auto") } // auto | blue | red | green | amber | purple
    var lineHeightMultiplier by remember { mutableStateOf(1.65f) }
    var textAlign by remember { mutableStateOf(if (isRtl) TextAlign.Right else TextAlign.Left) }

    // Layout & Page states
    var paperMode by remember { mutableStateOf(if (palette.isDark) "dark" else "white") }
    var marginDp by remember { mutableStateOf(18) }
    var showRuler by remember { mutableStateOf(true) }
    var showOutline by remember { mutableStateOf(false) }
    var showCommentsPane by remember { mutableStateOf(false) }
    var focusMode by remember { mutableStateOf(false) }
    var readOnly by remember { mutableStateOf(false) }
    var showHeader by remember { mutableStateOf(prefs.getBoolean("show_hdr", false)) }
    var headerText by remember { mutableStateOf(prefs.getString("hdr_text", "Ali Office Document") ?: "Ali Office Document") }
    var showFooter by remember { mutableStateOf(prefs.getBoolean("show_ftr", true)) }
    var footerText by remember { mutableStateOf(prefs.getString("ftr_text", "Ali Office") ?: "Ali Office") }
    var watermarkText by remember { mutableStateOf(prefs.getString("watermark", "") ?: "") }

    // References & Review states
    val footnotes = remember {
        mutableStateListOf<String>().apply {
            val raw = prefs.getString("footnotes", "[]") ?: "[]"
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) add(arr.getString(i))
            } catch (_: Exception) { }
        }
    }
    val comments = remember {
        mutableStateListOf<WordComment>().apply {
            val raw = prefs.getString("comments", "[]") ?: "[]"
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(WordComment(text = obj.optString("text"), time = obj.optString("time")))
                }
            } catch (_: Exception) { }
        }
    }

    // Dialog states
    var showFindDialog by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var showExportDialog by remember { mutableStateOf(false) }
    var showFootnoteDialog by remember { mutableStateOf(false) }
    var footnoteDraft by remember { mutableStateOf("") }
    var showCommentDialog by remember { mutableStateOf(false) }
    var commentDraft by remember { mutableStateOf("") }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var watermarkDraft by remember { mutableStateOf(watermarkText) }
    var showStatsDialog by remember { mutableStateOf(false) }

    // Auto-save to SharedPreferences
    LaunchedEffect(
        docTitle, docText, headerText, footerText,
        showHeader, showFooter, watermarkText, footnotes.size, comments.size
    ) {
        val fnArr = JSONArray().apply { footnotes.forEach { put(it) } }
        val cmArr = JSONArray().apply {
            comments.forEach { c ->
                put(org.json.JSONObject().apply {
                    put("text", c.text)
                    put("time", c.time)
                })
            }
        }
        prefs.edit()
            .putString("title", docTitle)
            .putString("text", docText)
            .putString("hdr_text", headerText)
            .putString("ftr_text", footerText)
            .putBoolean("show_hdr", showHeader)
            .putBoolean("show_ftr", showFooter)
            .putString("watermark", watermarkText)
            .putString("footnotes", fnArr.toString())
            .putString("comments", cmArr.toString())
            .apply()
    }

    val paperBg = when (paperMode) {
        "sepia" -> Color(0xFFFEFCE8)
        "gray" -> Color(0xFFF1F5F9)
        "dark" -> Color(0xFF0E0E11)
        else -> Color.White
    }
    val defaultPaperText = if (paperMode == "dark") Color.White else Color(0xFF111827)
    val effectiveTextColor = when (textColorKey) {
        "blue" -> Color(0xFF1D4ED8)
        "red" -> Color(0xFFDC2626)
        "green" -> Color(0xFF15803D)
        "amber" -> Color(0xFFB45309)
        "purple" -> Color(0xFF7E22CE)
        else -> defaultPaperText
    }
    val effectiveFontFamily = when (fontFamilyKey) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }

    val wordCount = remember(docText) {
        docText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }
    val charCount = docText.length
    val charNoSpaces = remember(docText) { docText.count { !it.isWhitespace() } }
    val paragraphCount = remember(docText) {
        docText.split(Regex("\\n+")).count { it.isNotBlank() }
    }
    val readingMinutes = remember(wordCount) {
        ceil(wordCount / 200.0).toInt().coerceAtLeast(1)
    }
    val outlineHeadings = remember(docText) {
        docText.lines().mapNotNull { line ->
            val t = line.trim()
            when {
                t.startsWith("## ") -> Pair(2, t.removePrefix("## ").trim())
                t.startsWith("# ") -> Pair(1, t.removePrefix("# ").trim())
                else -> null
            }
        }
    }

    fun updateText(next: String) {
        if (readOnly) {
            Toast.makeText(
                context,
                if (isRtl) "سند در حالت فقط‌خواندنی است" else "Document is read-only",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (next != docText) {
            if (undoStack.size > 50) undoStack.removeAt(0)
            undoStack.add(docText)
            redoStack.clear()
            docText = next
        }
    }

    fun doUndo() {
        if (undoStack.isNotEmpty() && !readOnly) {
            redoStack.add(docText)
            docText = undoStack.removeAt(undoStack.lastIndex)
        }
    }

    fun doRedo() {
        if (redoStack.isNotEmpty() && !readOnly) {
            undoStack.add(docText)
            docText = redoStack.removeAt(redoStack.lastIndex)
        }
    }

    fun copyAll() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(docTitle, docText))
        Toast.makeText(context, if (isRtl) "کل متن کپی شد" else "Copied all text", Toast.LENGTH_SHORT).show()
    }

    fun shareDocument() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, docTitle)
            putExtra(Intent.EXTRA_TEXT, docText)
        }
        context.startActivity(Intent.createChooser(intent, if (isRtl) "اشتراک‌گذاری سند" else "Share Document"))
    }

    fun saveAsFile(ext: String) {
        try {
            val safeName = docTitle.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Document" }
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val file = File(dir, "$safeName.$ext")
            if (ext == "html") {
                val htmlBody = docText
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\n", "<br/>")
                val fnHtml = if (footnotes.isNotEmpty()) {
                    "<hr/><ol>${footnotes.joinToString("") { "<li>$it</li>" }}</ol>"
                } else ""
                val dirAttr = if (isRtl) "rtl" else "ltr"
                file.writeText("<!DOCTYPE html><html dir=\"$dirAttr\"><head><meta charset=\"utf-8\"><title>$docTitle</title></head><body>$htmlBody$fnHtml</body></html>")
            } else {
                val full = buildString {
                    append(docText)
                    if (footnotes.isNotEmpty()) {
                        append("\n\n---\n")
                        footnotes.forEachIndexed { idx, fn -> appendLine("[${idx + 1}] $fn") }
                    }
                }
                file.writeText(full)
            }
            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportPdf() {
        try {
            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val marginX = 44f
            val lineHeight = 20f
            val maxY = 785f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.BLACK
                textSize = 13f
            }
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(32, 24, 90, 189)
                textSize = 46f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }

            val allLines = buildList {
                if (showHeader && headerText.isNotBlank()) {
                    add(headerText)
                    add("────────────────────────────")
                }
                addAll(docText.split("\n"))
                if (footnotes.isNotEmpty()) {
                    add("")
                    add("────────────────────────────")
                    footnotes.forEachIndexed { idx, fn -> add("[${idx + 1}] $fn") }
                }
            }

            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            var page = document.startPage(pageInfo)
            var canvas: Canvas = page.canvas

            fun drawWatermark(c: Canvas) {
                if (watermarkText.isNotBlank()) {
                    c.save()
                    c.rotate(-32f, pageWidth / 2f, pageHeight / 2f)
                    c.drawText(watermarkText, pageWidth / 2f, pageHeight / 2f, wmPaint)
                    c.restore()
                }
            }

            drawWatermark(canvas)
            var y = 60f

            for (rawLine in allLines) {
                if (rawLine.contains("[ --- صفحه بعد --- ]") || rawLine.contains("[ --- Page Break --- ]")) {
                    document.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    page = document.startPage(pageInfo)
                    canvas = page.canvas
                    drawWatermark(canvas)
                    y = 60f
                    continue
                }
                if (y > maxY) {
                    document.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    page = document.startPage(pageInfo)
                    canvas = page.canvas
                    drawWatermark(canvas)
                    y = 60f
                }
                canvas.drawText(rawLine, marginX, y, paint)
                y += lineHeight
            }
            document.finishPage(page)

            val safeName = docTitle.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Document" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safeName.pdf")
            FileOutputStream(outFile).use { document.writeTo(it) }
            document.close()

            Toast.makeText(
                context,
                if (isRtl) "فایل PDF ساخته شد: ${outFile.name}" else "PDF exported: ${outFile.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun insertTableOfContents() {
        val toc = if (outlineHeadings.isEmpty()) {
            if (isRtl) "فهرست مطالب:\n(ابتدا تیترهایی با # یا ## اضافه کنید)"
            else "Table of Contents:\n(Add headings starting with # or ## first)"
        } else {
            buildString {
                appendLine(if (isRtl) "=== فهرست مطالب ===" else "=== Table of Contents ===")
                outlineHeadings.forEach { (level, title) ->
                    val prefix = if (level == 2) "   • " else "• "
                    appendLine("$prefix$title")
                }
                appendLine("====================")
            }
        }
        updateText("$toc\n$docText")
    }

    fun normalizePersianText() {
        val fixed = docText
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace(Regex("\\s+([،.؛:؟!])"), "$1")
            .replace(Regex("[ \\t]{2,}"), " ")
        updateText(fixed)
        Toast.makeText(context, if (isRtl) "متن فارسی اصلاح شد" else "Persian text normalized", Toast.LENGTH_SHORT).show()
    }

    fun convertDigits(toPersian: Boolean) {
        val fa = "۰۱۲۳۴۵۶۷۸۹"
        val ar = "٠١٢٣٤٥٦٧٨٩"
        val converted = docText.map { ch ->
            if (toPersian) {
                if (ch in '0'..'9') fa[ch - '0'] else ch
            } else {
                val fi = fa.indexOf(ch)
                val ai = ar.indexOf(ch)
                when {
                    fi >= 0 -> ('0' + fi)
                    ai >= 0 -> ('0' + ai)
                    else -> ch
                }
            }
        }.joinToString("")
        updateText(converted)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Quick Access Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicTextField(
                value = docTitle,
                onValueChange = { docTitle = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(WordAccent),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { doUndo() },
                    enabled = undoStack.isNotEmpty() && !readOnly,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Undo,
                        contentDescription = "Undo",
                        tint = if (undoStack.isNotEmpty() && !readOnly) palette.text else palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { doRedo() },
                    enabled = redoStack.isNotEmpty() && !readOnly,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty() && !readOnly) palette.text else palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { shareDocument() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = "Share",
                        tint = palette.text,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(onClick = { showExportDialog = true }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Save,
                        contentDescription = "Save / Export",
                        tint = WordAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { focusMode = !focusMode }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (focusMode) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = "Focus",
                        tint = palette.text,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (!focusMode) {
            // Microsoft Word Ribbon Tabs
            val tabs = listOf("Home", "Insert", "Layout", "References", "Review", "View")
            val tabLabelsFa = mapOf(
                "Home" to "خانه",
                "Insert" to "درج",
                "Layout" to "چیدمان",
                "References" to "مراجع",
                "Review" to "بازبینی",
                "View" to "نما"
            )
            ScrollableTabRow(
                selectedTabIndex = tabs.indexOf(activeRibbonTab).coerceAtLeast(0),
                containerColor = palette.surface,
                contentColor = WordAccent,
                edgePadding = 6.dp
            ) {
                tabs.forEach { tab ->
                    val selected = activeRibbonTab == tab
                    Tab(
                        selected = selected,
                        onClick = { activeRibbonTab = tab },
                        text = {
                            Text(
                                text = if (isRtl) tabLabelsFa[tab] ?: tab else tab,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) WordAccent else palette.textMuted
                            )
                        }
                    )
                }
            }

            // Ribbon Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.card)
                    .border(1.dp, palette.border)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (activeRibbonTab) {
                    "Home" -> {
                        WordToggleChip("B", isBold, palette) { isBold = !isBold }
                        WordToggleChip("I", isItalic, palette) { isItalic = !isItalic }
                        WordToggleChip("U", isUnderline, palette) { isUnderline = !isUnderline }
                        WordToggleChip("S", isStrike, palette) { isStrike = !isStrike }
                        WordDivider(palette)
                        WordActionChip("A-", palette) { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(10) }
                        Text("${fontSizeSp}pt", color = palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        WordActionChip("A+", palette) { fontSizeSp = (fontSizeSp + 2).coerceAtMost(36) }
                        WordDivider(palette)
                        WordToggleChip("Sans", fontFamilyKey == "sans", palette) { fontFamilyKey = "sans" }
                        WordToggleChip("Serif", fontFamilyKey == "serif", palette) { fontFamilyKey = "serif" }
                        WordToggleChip("Mono", fontFamilyKey == "mono", palette) { fontFamilyKey = "mono" }
                        WordDivider(palette)
                        WordColorDot(defaultPaperText, textColorKey == "auto") { textColorKey = "auto" }
                        WordColorDot(Color(0xFF1D4ED8), textColorKey == "blue") { textColorKey = "blue" }
                        WordColorDot(Color(0xFFDC2626), textColorKey == "red") { textColorKey = "red" }
                        WordColorDot(Color(0xFF15803D), textColorKey == "green") { textColorKey = "green" }
                        WordColorDot(Color(0xFFB45309), textColorKey == "amber") { textColorKey = "amber" }
                        WordColorDot(Color(0xFF7E22CE), textColorKey == "purple") { textColorKey = "purple" }
                        WordDivider(palette)
                        WordToggleChip("R", textAlign == TextAlign.Right, palette) { textAlign = TextAlign.Right }
                        WordToggleChip("C", textAlign == TextAlign.Center, palette) { textAlign = TextAlign.Center }
                        WordToggleChip("L", textAlign == TextAlign.Left, palette) { textAlign = TextAlign.Left }
                        WordDivider(palette)
                        WordActionChip("H1", palette) { updateText("$docText\n# ") }
                        WordActionChip("H2", palette) { updateText("$docText\n## ") }
                        WordActionChip(if (isRtl) "جستجو" else "Find", palette) { showFindDialog = true }
                        WordActionChip(if (isRtl) "کپی کل" else "Copy All", palette) { copyAll() }
                        WordActionChip(if (isRtl) "پاک‌کردن" else "Clear", palette) { updateText("") }
                    }

                    "Insert" -> {
                        WordActionChip(if (isRtl) "• لیست" else "• List", palette) { updateText("$docText\n• ") }
                        WordActionChip(if (isRtl) "1. لیست" else "1. List", palette) { updateText("$docText\n1. ") }
                        WordActionChip(if (isRtl) "☐ چک‌باکس" else "☐ Task", palette) { updateText("$docText\n☐ ") }
                        WordActionChip(if (isRtl) "جدول" else "Table", palette) {
                            updateText("$docText\n| ستون ۱ | ستون ۲ | ستون ۳ |\n|---|---|---|\n| مقدار | مقدار | مقدار |\n")
                        }
                        WordActionChip(if (isRtl) "باکس نکته" else "Callout", palette) {
                            updateText("$docText\n┌── نکته مهم ──┐\n│ متن یادآوری... │\n└───────────────┘\n")
                        }
                        WordActionChip(if (isRtl) "نقل‌قول" else "Quote", palette) {
                            updateText("$docText\n« متن نقل‌قول »\n")
                        }
                        WordActionChip(if (isRtl) "خط جداکننده" else "Divider", palette) {
                            updateText("$docText\n────────────────────\n")
                        }
                        WordActionChip(if (isRtl) "تاریخ" else "Date", palette) {
                            val dateStr = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date())
                            updateText("$docText $dateStr")
                        }
                        WordActionChip(if (isRtl) "شکست صفحه" else "Page Break", palette) {
                            updateText("$docText\n\n[ --- صفحه بعد --- ]\n\n")
                        }
                        WordToggleChip(if (isRtl) "سربرگ" else "Header", showHeader, palette) { showHeader = !showHeader }
                        WordToggleChip(if (isRtl) "پاورقی صفحه" else "Footer", showFooter, palette) { showFooter = !showFooter }
                    }

                    "Layout" -> {
                        WordToggleChip(if (isRtl) "سفید" else "White", paperMode == "white", palette) { paperMode = "white" }
                        WordToggleChip(if (isRtl) "کرم" else "Sepia", paperMode == "sepia", palette) { paperMode = "sepia" }
                        WordToggleChip(if (isRtl) "خاکستری" else "Gray", paperMode == "gray", palette) { paperMode = "gray" }
                        WordToggleChip(if (isRtl) "مشکی" else "AMOLED", paperMode == "dark", palette) { paperMode = "dark" }
                        WordDivider(palette)
                        WordToggleChip(if (isRtl) "حاشیه کم" else "Narrow", marginDp == 10, palette) { marginDp = 10 }
                        WordToggleChip(if (isRtl) "عادی" else "Normal", marginDp == 18, palette) { marginDp = 18 }
                        WordToggleChip(if (isRtl) "حاشیه زیاد" else "Wide", marginDp == 28, palette) { marginDp = 28 }
                        WordDivider(palette)
                        WordToggleChip("1.15x", lineHeightMultiplier == 1.15f, palette) { lineHeightMultiplier = 1.15f }
                        WordToggleChip("1.65x", lineHeightMultiplier == 1.65f, palette) { lineHeightMultiplier = 1.65f }
                        WordToggleChip("2.0x", lineHeightMultiplier == 2.0f, palette) { lineHeightMultiplier = 2.0f }
                        WordDivider(palette)
                        WordActionChip(if (isRtl) "واترمارک" else "Watermark", palette) {
                            watermarkDraft = watermarkText
                            showWatermarkDialog = true
                        }
                    }

                    "References" -> {
                        WordActionChip(if (isRtl) "فهرست مطالب (TOC)" else "Insert TOC", palette) {
                            insertTableOfContents()
                        }
                        WordActionChip(if (isRtl) "درج پاورقی" else "Add Footnote", palette) {
                            showFootnoteDialog = true
                        }
                        if (footnotes.isNotEmpty()) {
                            WordActionChip(if (isRtl) "پاک‌کردن پاورقی‌ها" else "Clear Footnotes", palette) {
                                footnotes.clear()
                            }
                        }
                        WordToggleChip(if (isRtl) "فهرست تیترها" else "Outline", showOutline, palette) {
                            showOutline = !showOutline
                        }
                    }

                    "Review" -> {
                        WordActionChip(if (isRtl) "آمار کامل" else "Word Count", palette) { showStatsDialog = true }
                        WordActionChip(if (isRtl) "کامنت جدید +" else "New Comment", palette) { showCommentDialog = true }
                        WordToggleChip(
                            label = if (isRtl) "کامنت‌ها (${comments.size})" else "Comments (${comments.size})",
                            active = showCommentsPane,
                            palette = palette
                        ) { showCommentsPane = !showCommentsPane }
                        WordDivider(palette)
                        WordActionChip(if (isRtl) "جستجو/جایگزینی" else "Find & Replace", palette) { showFindDialog = true }
                        WordActionChip(if (isRtl) "اصلاح ي/ك" else "Fix FA Text", palette) { normalizePersianText() }
                        WordActionChip(if (isRtl) "اعداد فارسی" else "FA Digits", palette) { convertDigits(true) }
                        WordActionChip(if (isRtl) "اعداد انگلیسی" else "EN Digits", palette) { convertDigits(false) }
                        WordDivider(palette)
                        WordToggleChip(
                            label = if (isRtl) "قفل ویرایش" else "Read Only",
                            active = readOnly,
                            palette = palette
                        ) { readOnly = !readOnly }
                    }

                    "View" -> {
                        WordToggleChip(if (isRtl) "خط‌کش" else "Ruler", showRuler, palette) { showRuler = !showRuler }
                        WordToggleChip(if (isRtl) "فهرست تیترها" else "Outline", showOutline, palette) { showOutline = !showOutline }
                        WordToggleChip(if (isRtl) "کامنت‌ها" else "Comments", showCommentsPane, palette) { showCommentsPane = !showCommentsPane }
                        WordToggleChip(if (isRtl) "تمرکز" else "Focus", focusMode, palette) { focusMode = !focusMode }
                        WordDivider(palette)
                        WordActionChip("−", palette) { zoomPercent = (zoomPercent - 10).coerceAtLeast(80) }
                        Text("$zoomPercent%", color = palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        WordActionChip("+", palette) { zoomPercent = (zoomPercent + 10).coerceAtMost(150) }
                        WordActionChip("100%", palette) { zoomPercent = 100 }
                    }
                }
            }
        }

        // Ruler
        if (showRuler && !focusMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .padding(horizontal = 18.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                (0..10).forEach { tick ->
                    Text(text = tick.toString(), fontSize = 9.sp, color = palette.textMuted)
                }
            }
        }

        // Navigation Outline Strip
        if (showOutline && !focusMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(1.dp, palette.border)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (outlineHeadings.isEmpty()) {
                    Text(
                        text = if (isRtl) "تیترهایی با # یا ## اضافه کنید تا اینجا نمایش داده شوند."
                        else "Add headings with # or ## to see outline.",
                        fontSize = 11.sp,
                        color = palette.textMuted
                    )
                } else {
                    outlineHeadings.forEach { (level, title) ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = WordAccent.copy(alpha = if (palette.isDark) 0.25f else 0.12f)
                        ) {
                            Text(
                                text = (if (level == 1) "H1: " else "H2: ") + title,
                                fontSize = 11.sp,
                                color = WordAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Paper Workspace
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(palette.bg)
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            val scaledFontSp = (fontSizeSp * (zoomPercent / 100f)).coerceIn(10f, 44f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 560.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(paperBg)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            ) {
                if (watermarkText.isNotBlank()) {
                    Text(
                        text = watermarkText,
                        color = WordAccent.copy(alpha = 0.11f),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .rotate(-30f)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 560.dp)
                        .padding(marginDp.dp)
                ) {
                    if (showHeader) {
                        BasicTextField(
                            value = headerText,
                            onValueChange = { if (!readOnly) headerText = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color(0xFF6B7280),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        )
                        HorizontalDivider(color = Color(0xFFD1D5DB))
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    BasicTextField(
                        value = docText,
                        onValueChange = { updateText(it) },
                        readOnly = readOnly,
                        cursorBrush = SolidColor(WordAccent),
                        textStyle = TextStyle(
                            color = effectiveTextColor,
                            fontSize = scaledFontSp.sp,
                            fontFamily = effectiveFontFamily,
                            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
                            textDecoration = when {
                                isUnderline && isStrike -> TextDecoration.combine(
                                    listOf(TextDecoration.Underline, TextDecoration.LineThrough)
                                )
                                isUnderline -> TextDecoration.Underline
                                isStrike -> TextDecoration.LineThrough
                                else -> TextDecoration.None
                            },
                            textAlign = textAlign,
                            lineHeight = (scaledFontSp * lineHeightMultiplier).sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 410.dp)
                    )

                    if (footnotes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Color(0xFF9CA3AF))
                        Spacer(modifier = Modifier.height(6.dp))
                        footnotes.forEachIndexed { idx, fn ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "[${idx + 1}] $fn",
                                    color = Color(0xFF6B7280),
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "✕",
                                    color = Color(0xFFDC2626),
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clickable { footnotes.removeAt(idx) }
                                        .padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }

                    if (showFooter) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = Color(0xFFE5E7EB))
                        Spacer(modifier = Modifier.height(6.dp))
                        BasicTextField(
                            value = footerText,
                            onValueChange = { if (!readOnly) footerText = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color(0xFF6B7280),
                                fontSize = 10.5.sp,
                                textAlign = TextAlign.Center
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Comments Strip
        if (showCommentsPane && !focusMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(1.dp, palette.border)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isRtl) "کامنت‌ها (${comments.size})" else "Comments (${comments.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.text
                    )
                    Text(
                        text = if (isRtl) "+ افزودن" else "+ Add",
                        fontSize = 11.5.sp,
                        color = WordAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showCommentDialog = true }
                    )
                }
                if (comments.isEmpty()) {
                    Text(
                        text = if (isRtl) "هنوز کامنتی ثبت نشده است." else "No comments yet.",
                        fontSize = 11.sp,
                        color = palette.textMuted
                    )
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        comments.forEachIndexed { idx, c ->
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 220.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFFEF9C3))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(c.text, color = Color(0xFF713F12), fontSize = 11.5.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(c.time, color = Color(0xFFA16207), fontSize = 9.5.sp)
                                    Text(
                                        "✕",
                                        color = Color(0xFFB91C1C),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { comments.removeAt(idx) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isRtl) {
                    "$wordCount کلمه  |  $paragraphCount پاراگراف  |  $zoomPercent%" +
                            if (readOnly) "  |  قفل" else ""
                } else {
                    "$wordCount words  |  $paragraphCount paras  |  $zoomPercent%" +
                            if (readOnly) "  |  Read-only" else ""
                },
                fontSize = 11.sp,
                color = palette.textMuted
            )
            Text(text = "Word", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = WordAccent)
        }
    }

    // Export Dialog
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    if (isRtl) "ذخیره و خروجی سند" else "Save & Export",
                    color = palette.text,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportPdf(); showExportDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (isRtl) "خروجی PDF واقعی (A4)" else "Export Real PDF (A4)") }
                    Button(
                        onClick = { saveAsFile("html"); showExportDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = WordAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (isRtl) "ذخیره HTML (قابل باز شدن در Word)" else "Save as HTML (Word-ready)") }
                    OutlinedButton(
                        onClick = { saveAsFile("txt"); showExportDialog = false },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (isRtl) "ذخیره متن ساده (.txt)" else "Save as Plain Text (.txt)", color = palette.text) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }

    // Find & Replace Dialog
    if (showFindDialog) {
        AlertDialog(
            onDismissRequest = { showFindDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    if (isRtl) "جستجو و جایگزینی" else "Find & Replace",
                    color = palette.text,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = { findQuery = it },
                        label = { Text(if (isRtl) "متن مورد نظر" else "Find") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        label = { Text(if (isRtl) "جایگزین شود با" else "Replace with") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (findQuery.isNotEmpty()) {
                            updateText(docText.replace(findQuery, replaceQuery))
                        }
                        showFindDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WordAccent)
                ) { Text(if (isRtl) "جایگزینی همه" else "Replace All") }
            },
            dismissButton = {
                TextButton(onClick = { showFindDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }

    // Footnote Dialog
    if (showFootnoteDialog) {
        AlertDialog(
            onDismissRequest = { showFootnoteDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "درج پاورقی" else "Add Footnote", color = palette.text) },
            text = {
                OutlinedTextField(
                    value = footnoteDraft,
                    onValueChange = { footnoteDraft = it },
                    label = { Text(if (isRtl) "متن پاورقی یا منبع" else "Footnote / citation") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (footnoteDraft.isNotBlank()) {
                            val idx = footnotes.size + 1
                            footnotes.add(footnoteDraft.trim())
                            updateText("$docText [$idx]")
                        }
                        footnoteDraft = ""
                        showFootnoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WordAccent)
                ) { Text(if (isRtl) "درج" else "Insert") }
            },
            dismissButton = {
                TextButton(onClick = { showFootnoteDialog = false }) {
                    Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted)
                }
            }
        )
    }

    // Comment Dialog
    if (showCommentDialog) {
        AlertDialog(
            onDismissRequest = { showCommentDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "کامنت جدید" else "New Comment", color = palette.text) },
            text = {
                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = { commentDraft = it },
                    label = { Text(if (isRtl) "یادداشت بازبینی" else "Review note") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (commentDraft.isNotBlank()) {
                            val ts = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                            comments.add(WordComment(text = commentDraft.trim(), time = ts))
                            showCommentsPane = true
                        }
                        commentDraft = ""
                        showCommentDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WordAccent)
                ) { Text(if (isRtl) "ثبت" else "Add") }
            },
            dismissButton = {
                TextButton(onClick = { showCommentDialog = false }) {
                    Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted)
                }
            }
        )
    }

    // Watermark Dialog
    if (showWatermarkDialog) {
        AlertDialog(
            onDismissRequest = { showWatermarkDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "واترمارک صفحه" else "Page Watermark", color = palette.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = watermarkDraft,
                        onValueChange = { watermarkDraft = it },
                        label = { Text(if (isRtl) "مثلاً: محرمانه" else "e.g. CONFIDENTIAL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("محرمانه", "پیش‌نویس", "DRAFT").forEach { preset ->
                            WordActionChip(preset, palette) { watermarkDraft = preset }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        watermarkText = watermarkDraft.trim()
                        showWatermarkDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WordAccent)
                ) { Text(if (isRtl) "اعمال" else "Apply") }
            },
            dismissButton = {
                TextButton(onClick = {
                    watermarkText = ""
                    showWatermarkDialog = false
                }) { Text(if (isRtl) "حذف" else "Clear", color = palette.textMuted) }
            }
        )
    }

    // Word Stats Dialog
    if (showStatsDialog) {
        AlertDialog(
            onDismissRequest = { showStatsDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "آمار سند" else "Document Statistics", color = palette.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatRow(if (isRtl) "تعداد کلمات" else "Words", wordCount.toString(), palette)
                    StatRow(if (isRtl) "کاراکتر (با فاصله)" else "Characters (with spaces)", charCount.toString(), palette)
                    StatRow(if (isRtl) "کاراکتر (بدون فاصله)" else "Characters (no spaces)", charNoSpaces.toString(), palette)
                    StatRow(if (isRtl) "پاراگراف‌ها" else "Paragraphs", paragraphCount.toString(), palette)
                    StatRow(if (isRtl) "پاورقی‌ها" else "Footnotes", footnotes.size.toString(), palette)
                    StatRow(if (isRtl) "کامنت‌ها" else "Comments", comments.size.toString(), palette)
                    StatRow(if (isRtl) "زمان مطالعه تقریبی" else "Est. reading time", "~$readingMinutes min", palette)
                }
            },
            confirmButton = {
                Button(
                    onClick = { showStatsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = WordAccent)
                ) { Text(if (isRtl) "بستن" else "Close") }
            }
        )
    }
}

@Composable
private fun StatRow(label: String, value: String, palette: AppPalette) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = palette.textMuted, fontSize = 13.sp)
        Text(text = value, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WordDivider(palette: AppPalette) {
    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
}

@Composable
private fun WordToggleChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) WordAccent.copy(alpha = if (palette.isDark) 0.38f else 0.16f) else palette.surface,
        modifier = Modifier.border(
            1.dp,
            if (active) WordAccent else palette.border,
            RoundedCornerShape(6.dp)
        )
    ) {
        Text(
            text = label,
            color = if (active) WordAccent else palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun WordActionChip(
    label: String,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = palette.surface,
        modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun WordColorDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) WordAccent else Color.Gray.copy(alpha = 0.6f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}
