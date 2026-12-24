package com.office.suite.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WordAccent = Color(0xFF185ABD)

@Composable
fun WordScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    var activeRibbonTab by remember { mutableStateOf("Home") }
    var docTitle by remember { mutableStateOf(if (isRtl) "سند جدید" else "Document1") }
    var docText by remember {
        mutableStateOf(
            if (isRtl) "عنوان سند\n\nشروع به تایپ کنید..."
            else "Document Title\n\nStart typing here..."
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
    var lineHeightMultiplier by remember { mutableStateOf(1.6f) }
    var textAlign by remember { mutableStateOf(if (isRtl) TextAlign.Right else TextAlign.Left) }
    var paperMode by remember { mutableStateOf(if (palette.isDark) "dark" else "white") }
    var marginDp by remember { mutableStateOf(18) }
    var showRuler by remember { mutableStateOf(true) }
    var focusMode by remember { mutableStateOf(false) }
    var showHeader by remember { mutableStateOf(false) }
    var headerText by remember { mutableStateOf("Ali Office Document") }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var showFindDialog by remember { mutableStateOf(false) }

    val paperBg = when (paperMode) {
        "sepia" -> Color(0xFFFEFCE8)
        "gray" -> Color(0xFFF1F5F9)
        "dark" -> Color(0xFF0E0E11)
        else -> Color.White
    }
    val paperTextColor = if (paperMode == "dark") Color.White else Color(0xFF111827)

    val wordCount = remember(docText) {
        docText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }
    val charCount = docText.length
    val paragraphCount = remember(docText) {
        docText.split(Regex("\\n+")).count { it.isNotBlank() }
    }

    fun updateText(next: String) {
        if (next != docText) {
            if (undoStack.size > 40) undoStack.removeAt(0)
            undoStack.add(docText)
            redoStack.clear()
            docText = next
        }
    }

    fun doUndo() {
        if (undoStack.isNotEmpty()) {
            redoStack.add(docText)
            docText = undoStack.removeAt(undoStack.lastIndex)
        }
    }

    fun doRedo() {
        if (redoStack.isNotEmpty()) {
            undoStack.add(docText)
            docText = redoStack.removeAt(redoStack.lastIndex)
        }
    }

    fun saveDocument() {
        try {
            val safeName = docTitle.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Document" }
            val file = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safeName.txt")
            file.writeText(docText)
            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Quick Access Bar (Undo, Redo, Save, Focus)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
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
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(onClick = { doUndo() }, enabled = undoStack.isNotEmpty(), modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Undo,
                        contentDescription = "Undo",
                        tint = if (undoStack.isNotEmpty()) palette.text else palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { doRedo() }, enabled = redoStack.isNotEmpty(), modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty()) palette.text else palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { saveDocument() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Save,
                        contentDescription = "Save",
                        tint = WordAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { focusMode = !focusMode }, modifier = Modifier.size(34.dp)) {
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
            val tabs = listOf("Home", "Insert", "Layout", "Review", "View")
            val tabLabelsFa = mapOf(
                "Home" to "خانه",
                "Insert" to "درج",
                "Layout" to "چیدمان",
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
                    .border(width = 1.dp, color = palette.border)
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
                        WordActionChip("A-", palette) { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(11) }
                        Text("${fontSizeSp}pt", color = palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        WordActionChip("A+", palette) { fontSizeSp = (fontSizeSp + 2).coerceAtMost(32) }
                        WordDivider(palette)
                        WordToggleChip("R", textAlign == TextAlign.Right, palette) { textAlign = TextAlign.Right }
                        WordToggleChip("C", textAlign == TextAlign.Center, palette) { textAlign = TextAlign.Center }
                        WordToggleChip("L", textAlign == TextAlign.Left, palette) { textAlign = TextAlign.Left }
                        WordDivider(palette)
                        WordActionChip(if (isRtl) "جستجو" else "Find", palette) { showFindDialog = true }
                        WordActionChip(if (isRtl) "پاک‌سازی" else "Clear", palette) { updateText("") }
                    }

                    "Insert" -> {
                        WordActionChip(if (isRtl) "• لیست" else "• List", palette) {
                            updateText(docText + "\n• ")
                        }
                        WordActionChip(if (isRtl) "1. لیست" else "1. List", palette) {
                            updateText(docText + "\n1. ")
                        }
                        WordActionChip(if (isRtl) "جدول" else "Table", palette) {
                            updateText(docText + "\n| ستون ۱ | ستون ۲ | ستون ۳ |\n|---|---|---|\n| مقدار | مقدار | مقدار |\n")
                        }
                        WordActionChip(if (isRtl) "خط جداکننده" else "Divider", palette) {
                            updateText(docText + "\n────────────────────\n")
                        }
                        WordActionChip(if (isRtl) "تاریخ" else "Date", palette) {
                            val dateStr = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date())
                            updateText("$docText $dateStr")
                        }
                        WordActionChip(if (isRtl) "شکست صفحه" else "Page Break", palette) {
                            updateText(docText + "\n\n[ --- صفحه بعد --- ]\n\n")
                        }
                        WordToggleChip(if (isRtl) "سربرگ" else "Header", showHeader, palette) {
                            showHeader = !showHeader
                        }
                    }

                    "Layout" -> {
                        WordToggleChip(if (isRtl) "سفید" else "White", paperMode == "white", palette) { paperMode = "white" }
                        WordToggleChip(if (isRtl) "کرم" else "Sepia", paperMode == "sepia", palette) { paperMode = "sepia" }
                        WordToggleChip(if (isRtl) "خاکستری" else "Gray", paperMode == "gray", palette) { paperMode = "gray" }
                        WordToggleChip(if (isRtl) "مشکی" else "AMOLED", paperMode == "dark", palette) { paperMode = "dark" }
                        WordDivider(palette)
                        WordToggleChip(if (isRtl) "حاشیه کم" else "Narrow", marginDp == 10, palette) { marginDp = 10 }
                        WordToggleChip(if (isRtl) "حاشیه عادی" else "Normal", marginDp == 18, palette) { marginDp = 18 }
                        WordToggleChip(if (isRtl) "حاشیه زیاد" else "Wide", marginDp == 28, palette) { marginDp = 28 }
                        WordDivider(palette)
                        WordActionChip("1.15x", palette) { lineHeightMultiplier = 1.15f }
                        WordActionChip("1.6x", palette) { lineHeightMultiplier = 1.6f }
                        WordActionChip("2.0x", palette) { lineHeightMultiplier = 2.0f }
                    }

                    "Review" -> {
                        Text(
                            text = if (isRtl) {
                                "کلمات: $wordCount  |  کاراکتر: $charCount  |  پاراگراف: $paragraphCount"
                            } else {
                                "Words: $wordCount  |  Chars: $charCount  |  Paragraphs: $paragraphCount"
                            },
                            color = palette.text,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        WordDivider(palette)
                        WordActionChip(if (isRtl) "جستجو و جایگزینی" else "Find & Replace", palette) {
                            showFindDialog = true
                        }
                    }

                    "View" -> {
                        WordToggleChip(if (isRtl) "خط‌کش" else "Ruler", showRuler, palette) { showRuler = !showRuler }
                        WordToggleChip(if (isRtl) "حالت تمرکز" else "Focus", focusMode, palette) { focusMode = !focusMode }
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
                    Text(
                        text = tick.toString(),
                        fontSize = 9.sp,
                        color = palette.textMuted
                    )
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 560.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(paperBg)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .padding(marginDp.dp)
            ) {
                if (showHeader) {
                    BasicTextField(
                        value = headerText,
                        onValueChange = { headerText = it },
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
                    cursorBrush = SolidColor(WordAccent),
                    textStyle = TextStyle(
                        color = paperTextColor,
                        fontSize = fontSizeSp.sp,
                        fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = when {
                            isUnderline && isStrike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                            isUnderline -> TextDecoration.Underline
                            isStrike -> TextDecoration.LineThrough
                            else -> TextDecoration.None
                        },
                        textAlign = textAlign,
                        lineHeight = (fontSizeSp * lineHeightMultiplier).sp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 460.dp)
                )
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
                text = if (isRtl) "صفحه ۱  |  $wordCount کلمه  |  $charCount کاراکتر" else "Page 1  |  $wordCount words  |  $charCount chars",
                fontSize = 11.sp,
                color = palette.textMuted
            )
            Text(
                text = "Word",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = WordAccent
            )
        }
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
                    fontSize = 16.sp,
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
                ) {
                    Text(if (isRtl) "جایگزینی همه" else "Replace All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFindDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }
}

@Composable
private fun WordDivider(palette: AppPalette) {
    VerticalDivider(
        modifier = Modifier.height(22.dp),
        color = palette.border
    )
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
