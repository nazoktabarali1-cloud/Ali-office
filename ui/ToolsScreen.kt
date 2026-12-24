package com.office.suite.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PictureAsPdf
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom

private val ToolsAccent = Color(0xFF0F766E)

private enum class ToolCategory(val titleFa: String, val titleEn: String) {
    PERSIAN("فارسی", "Persian"),
    TEXT("متن و آمار", "Text"),
    JSON("JSON", "JSON"),
    CSV_MD("CSV→MD", "CSV→MD"),
    BASE64("Base64", "Base64"),
    PASSWORD("رمزساز", "Password"),
    TXT_PDF("متن→PDF", "Text→PDF")
}

@Composable
fun ToolsScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    var activeTool by remember { mutableStateOf(ToolCategory.PERSIAN) }

    fun copyToClipboard(text: String) {
        if (text.isEmpty()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Ali Office", text))
        Toast.makeText(context, if (isRtl) "کپی شد" else "Copied", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Tool Tabs Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolCategory.entries.forEach { tool ->
                val selected = tool == activeTool
                Surface(
                    onClick = { activeTool = tool },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) ToolsAccent.copy(alpha = if (palette.isDark) 0.34f else 0.14f) else palette.card,
                    modifier = Modifier.border(
                        1.dp,
                        if (selected) ToolsAccent else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                ) {
                    Text(
                        text = if (isRtl) tool.titleFa else tool.titleEn,
                        color = if (selected) ToolsAccent else palette.text,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Active Tool Content
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTool) {
                ToolCategory.PERSIAN -> PersianToolsCard(palette, isRtl, ::copyToClipboard)
                ToolCategory.TEXT -> TextToolsCard(palette, isRtl, ::copyToClipboard)
                ToolCategory.JSON -> JsonToolsCard(palette, isRtl, ::copyToClipboard)
                ToolCategory.CSV_MD -> CsvToMarkdownCard(palette, isRtl, ::copyToClipboard)
                ToolCategory.BASE64 -> Base64ToolsCard(palette, isRtl, ::copyToClipboard)
                ToolCategory.PASSWORD -> PasswordGeneratorCard(palette, isRtl, ::copyToClipboard)
                ToolCategory.TXT_PDF -> TextToPdfCard(palette, isRtl, context)
            }
        }

        // Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isRtl) "همه تبدیل‌ها به‌صورت کاملاً آفلاین انجام می‌شوند" else "All tools run completely offline",
                fontSize = 11.sp,
                color = palette.textMuted
            )
            Text(
                text = if (isRtl) activeTool.titleFa else activeTool.titleEn,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = ToolsAccent
            )
        }
    }
}

@Composable
private fun PersianToolsCard(
    palette: AppPalette,
    isRtl: Boolean,
    onCopy: (String) -> Unit
) {
    var input by remember { mutableStateOf("متن عربي و كيبورد يا اعداد 123456 را اينجا وارد كنيد.") }

    ToolCardContainer(
        title = if (isRtl) "اصلاح متن فارسی و تبدیل اعداد" else "Persian Text Fix & Digit Converter",
        subtitle = if (isRtl) "تبدیل ي/ك/ة عربی به فارسی و تبدیل اعداد فارسی ↔ انگلیسی" else "Normalize Arabic ي/ك/ة and convert digits",
        palette = palette
    ) {
        ToolEditorBox(value = input, onValueChange = { input = it }, palette = palette, minHeightDp = 150)

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ToolPrimaryButton(if (isRtl) "اصلاح ي/ك و فاصله" else "Fix ي/ك") {
                input = input
                    .replace('ي', 'ی')
                    .replace('ك', 'ک')
                    .replace('ة', 'ه')
                    .replace(Regex("\\s+([،.؛:؟!])"), "$1")
            }
            ToolOutlineButton(if (isRtl) "اعداد به فارسی" else "To FA Digits", palette) {
                val fa = "۰۱۲۳۴۵۶۷۸۹"
                input = input.map { ch ->
                    if (ch in '0'..'9') fa[ch - '0'] else ch
                }.joinToString("")
            }
            ToolOutlineButton(if (isRtl) "اعداد به انگلیسی" else "To EN Digits", palette) {
                val fa = "۰۱۲۳۴۵۶۷۸۹"
                val ar = "٠١٢٣٤٥٦٧٨٩"
                input = input.map { ch ->
                    val fi = fa.indexOf(ch)
                    val ai = ar.indexOf(ch)
                    when {
                        fi >= 0 -> ('0' + fi)
                        ai >= 0 -> ('0' + ai)
                        else -> ch
                    }
                }.joinToString("")
            }
        }

        CopyClearRow(
            palette = palette,
            isRtl = isRtl,
            onCopy = { onCopy(input) },
            onClear = { input = "" }
        )
    }
}

@Composable
private fun TextToolsCard(
    palette: AppPalette,
    isRtl: Boolean,
    onCopy: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    val wordCount = remember(input) { input.trim().split(Regex("\\s+")).count { it.isNotBlank() } }
    val lineCount = remember(input) { if (input.isEmpty()) 0 else input.lines().size }

    ToolCardContainer(
        title = if (isRtl) "ابزارهای متن و آمار" else "Text Utilities & Stats",
        subtitle = if (isRtl) "کلمات: $wordCount  |  کاراکتر: ${input.length}  |  خطوط: $lineCount"
        else "Words: $wordCount  |  Chars: ${input.length}  |  Lines: $lineCount",
        palette = palette
    ) {
        ToolEditorBox(value = input, onValueChange = { input = it }, palette = palette, minHeightDp = 160)

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ToolOutlineButton("UPPER", palette) { input = input.uppercase() }
            ToolOutlineButton("lower", palette) { input = input.lowercase() }
            ToolOutlineButton(if (isRtl) "حذف فاصله اضافه" else "Trim", palette) {
                input = input.replace(Regex("[ \\t]+"), " ").trim()
            }
            ToolOutlineButton(if (isRtl) "حذف خطوط خالی" else "No Empty", palette) {
                input = input.lines().filter { it.isNotBlank() }.joinToString("\n")
            }
            ToolOutlineButton(if (isRtl) "حذف تکراری" else "Deduplicate", palette) {
                input = input.lines().distinct().joinToString("\n")
            }
            ToolOutlineButton(if (isRtl) "مرتب A→Z" else "Sort A→Z", palette) {
                input = input.lines().sorted().joinToString("\n")
            }
            ToolOutlineButton(if (isRtl) "شماره‌گذاری" else "Number Lines", palette) {
                input = input.lines().mapIndexed { i, line -> "${i + 1}. $line" }.joinToString("\n")
            }
        }

        CopyClearRow(
            palette = palette,
            isRtl = isRtl,
            onCopy = { onCopy(input) },
            onClear = { input = "" }
        )
    }
}

@Composable
private fun JsonToolsCard(
    palette: AppPalette,
    isRtl: Boolean,
    onCopy: (String) -> Unit
) {
    var input by remember { mutableStateOf("{\"app\":\"Ali Office\",\"modules\":[\"Word\",\"Excel\",\"Slides\",\"PDF\",\"Tools\"]}") }
    var status by remember { mutableStateOf(if (isRtl) "آماده بررسی" else "Ready to validate") }
    var isError by remember { mutableStateOf(false) }

    fun formatJson(indent: Int) {
        try {
            val trimmed = input.trim()
            input = if (trimmed.startsWith("[")) {
                JSONArray(trimmed).toString(indent)
            } else {
                JSONObject(trimmed).toString(indent)
            }
            status = if (isRtl) "ساختار JSON معتبر است ✓" else "Valid JSON ✓"
            isError = false
        } catch (e: Exception) {
            status = (if (isRtl) "خطا: " else "Error: ") + (e.message ?: "Invalid JSON")
            isError = true
        }
    }

    ToolCardContainer(
        title = if (isRtl) "فرمت و اعتبارسنجی JSON" else "JSON Formatter & Validator",
        subtitle = status,
        subtitleColor = if (isError) Color(0xFFEF4444) else ToolsAccent,
        palette = palette
    ) {
        ToolEditorBox(
            value = input,
            onValueChange = { input = it },
            palette = palette,
            minHeightDp = 170,
            monospace = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolPrimaryButton(if (isRtl) "مرتب‌سازی (Pretty)" else "Pretty") { formatJson(2) }
            ToolOutlineButton(if (isRtl) "فشرده‌سازی (Minify)" else "Minify", palette) { formatJson(0) }
        }
        CopyClearRow(
            palette = palette,
            isRtl = isRtl,
            onCopy = { onCopy(input) },
            onClear = { input = "" }
        )
    }
}

@Composable
private fun CsvToMarkdownCard(
    palette: AppPalette,
    isRtl: Boolean,
    onCopy: (String) -> Unit
) {
    var csv by remember { mutableStateOf("نام,نقش,وضعیت\nورد,ویرایشگر,آماده\nاکسل,جدول,آماده") }
    var output by remember { mutableStateOf("") }

    ToolCardContainer(
        title = if (isRtl) "تبدیل CSV به جدول Markdown" else "CSV to Markdown Table",
        subtitle = if (isRtl) "مناسب برای مستندات و GitHub README" else "Great for docs & GitHub README",
        palette = palette
    ) {
        ToolEditorBox(value = csv, onValueChange = { csv = it }, palette = palette, minHeightDp = 110, monospace = true)
        ToolPrimaryButton(if (isRtl) "تبدیل به جدول" else "Convert") {
            val lines = csv.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isNotEmpty()) {
                val rows = lines.map { line -> line.split(",").map { it.trim() } }
                val header = "| ${rows[0].joinToString(" | ")} |"
                val sep = "| ${rows[0].joinToString(" | ") { "---" }} |"
                val body = rows.drop(1).map { "| ${it.joinToString(" | ")} |" }
                output = (listOf(header, sep) + body).joinToString("\n")
            }
        }
        ToolEditorBox(value = output, onValueChange = { output = it }, palette = palette, minHeightDp = 110, monospace = true)
        CopyClearRow(
            palette = palette,
            isRtl = isRtl,
            onCopy = { onCopy(output) },
            onClear = { output = "" }
        )
    }
}

@Composable
private fun Base64ToolsCard(
    palette: AppPalette,
    isRtl: Boolean,
    onCopy: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }

    ToolCardContainer(
        title = if (isRtl) "کدگذاری و رمزگشایی Base64" else "Base64 Encode / Decode",
        subtitle = if (isRtl) "پشتیبانی کامل از متن فارسی (UTF-8)" else "Full UTF-8 support",
        palette = palette
    ) {
        ToolEditorBox(value = input, onValueChange = { input = it }, palette = palette, minHeightDp = 100)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolPrimaryButton("Encode → Base64") {
                output = Base64.encodeToString(input.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            }
            ToolOutlineButton("Decode ← Base64", palette) {
                output = try {
                    String(Base64.decode(input.trim(), Base64.DEFAULT), Charsets.UTF_8)
                } catch (_: Exception) {
                    if (isRtl) "خطا: رشته Base64 معتبر نیست" else "Invalid Base64 input"
                }
            }
        }
        ToolEditorBox(value = output, onValueChange = { output = it }, palette = palette, minHeightDp = 100, monospace = true)
        CopyClearRow(
            palette = palette,
            isRtl = isRtl,
            onCopy = { onCopy(output) },
            onClear = {
                input = ""
                output = ""
            }
        )
    }
}

@Composable
private fun PasswordGeneratorCard(
    palette: AppPalette,
    isRtl: Boolean,
    onCopy: (String) -> Unit
) {
    var length by remember { mutableStateOf(16f) }
    var includeNumbers by remember { mutableStateOf(true) }
    var includeSymbols by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }

    fun generate() {
        var pool = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ"
        if (includeNumbers) pool += "0123456789"
        if (includeSymbols) pool += "!@#$%^&*()-_=+[]{}"
        val rng = SecureRandom()
        password = (1..length.toInt()).map { pool[rng.nextInt(pool.length)] }.joinToString("")
    }

    LaunchedEffect(Unit) { generate() }

    ToolCardContainer(
        title = if (isRtl) "تولید رمز عبور قوی" else "Strong Password Generator",
        subtitle = if (isRtl) "طول رمز: ${length.toInt()} کاراکتر" else "Length: ${length.toInt()} chars",
        palette = palette
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surface)
                .border(1.dp, ToolsAccent.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = password,
                color = palette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        Slider(
            value = length,
            onValueChange = { length = it },
            valueRange = 8f..40f,
            colors = SliderDefaults.colors(thumbColor = ToolsAccent, activeTrackColor = ToolsAccent)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = includeNumbers,
                    onCheckedChange = { includeNumbers = it },
                    colors = CheckboxDefaults.colors(checkedColor = ToolsAccent)
                )
                Text(if (isRtl) "اعداد" else "Numbers", color = palette.text, fontSize = 12.5.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = includeSymbols,
                    onCheckedChange = { includeSymbols = it },
                    colors = CheckboxDefaults.colors(checkedColor = ToolsAccent)
                )
                Text(if (isRtl) "نمادها (!@#)" else "Symbols", color = palette.text, fontSize = 12.5.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolPrimaryButton(if (isRtl) "تولید رمز جدید" else "Generate") { generate() }
            ToolOutlineButton(if (isRtl) "کپی رمز" else "Copy", palette) { onCopy(password) }
        }
    }
}

@Composable
private fun TextToPdfCard(
    palette: AppPalette,
    isRtl: Boolean,
    context: Context
) {
    var fileName by remember { mutableStateOf("note_export") }
    var text by remember {
        mutableStateOf(
            if (isRtl) "عنوان فایل\n\nاین متن به‌صورت مستقیم به یک فایل PDF واقعی تبدیل می‌شود."
            else "Document Title\n\nThis text will be exported directly to a real A4 PDF file."
        )
    }

    fun createPdf() {
        try {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.BLACK
                textSize = 14f
            }
            var y = 60f
            text.lines().forEach { line ->
                canvas.drawText(line, 40f, y, paint)
                y += 22f
                if (y > 800f) return@forEach
            }
            doc.finishPage(page)

            val safeName = fileName.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "export" }
            val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safeName.pdf")
            FileOutputStream(out).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${out.name}" else "Saved: ${out.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    ToolCardContainer(
        title = if (isRtl) "تبدیل سریع متن به PDF" else "Quick Text to PDF",
        subtitle = if (isRtl) "ساخت فایل واقعی A4 در حافظه برنامه" else "Exports a real A4 .pdf file locally",
        palette = palette
    ) {
        OutlinedTextField(
            value = fileName,
            onValueChange = { fileName = it },
            singleLine = true,
            label = { Text(if (isRtl) "نام فایل (بدون پسوند)" else "File name") },
            modifier = Modifier.fillMaxWidth()
        )
        ToolEditorBox(value = text, onValueChange = { text = it }, palette = palette, minHeightDp = 160)
        Button(
            onClick = { createPdf() },
            colors = ButtonDefaults.buttonColors(containerColor = ToolsAccent),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isRtl) "ساخت و ذخیره PDF" else "Export PDF")
        }
    }
}

@Composable
private fun ToolCardContainer(
    title: String,
    subtitle: String,
    palette: AppPalette,
    subtitleColor: Color = palette.textMuted,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(text = title, color = palette.text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = subtitleColor, fontSize = 12.sp)
        }
        content()
    }
}

@Composable
private fun ToolEditorBox(
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    minHeightDp: Int = 120,
    monospace: Boolean = false
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        cursorBrush = SolidColor(ToolsAccent),
        textStyle = TextStyle(
            color = palette.text,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
        ),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minHeightDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .padding(12.dp)
    )
}

@Composable
private fun ToolPrimaryButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = ToolsAccent),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun ToolOutlineButton(label: String, palette: AppPalette, onClick: () -> Unit) {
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

@Composable
private fun CopyClearRow(
    palette: AppPalette,
    isRtl: Boolean,
    onCopy: () -> Unit,
    onClear: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onCopy, shape = RoundedCornerShape(8.dp)) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = ToolsAccent)
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isRtl) "کپی" else "Copy", fontSize = 12.sp, color = palette.text)
        }
        OutlinedButton(onClick = onClear, shape = RoundedCornerShape(8.dp)) {
            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.textMuted)
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isRtl) "پاک‌کردن" else "Clear", fontSize = 12.sp, color = palette.textMuted)
        }
    }
}
