package com.office.suite.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.core.content.FileProvider
import com.office.suite.AppPalette
import kotlinx.coroutines.launch
import java.io.File

private val WordAccent = Color(0xFF185ABD)

@Composable
fun WordScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // بازیابی خودکار از Auto-save
    val initialDoc = remember {
        WordPoiEngine.loadAutoSaved(context) ?: WordDocModel(
            title = if (isRtl) "سند جدید" else "New Document",
            blocks = listOf(
                WordBlock(
                    text = if (isRtl) "عنوان سند" else "Document Title",
                    type = WordBlockType.HEADING_1,
                    isBold = true,
                    fontSizeSp = 22
                ),
                WordBlock(
                    text = if (isRtl) "متن خود را اینجا بنویسید..." else "Start typing your document here...",
                    type = WordBlockType.PARAGRAPH,
                    fontSizeSp = 15
                )
            )
        )
    }

    var docTitle by remember { mutableStateOf(initialDoc.title) }
    var headerText by remember { mutableStateOf(initialDoc.headerText) }
    var footerText by remember { mutableStateOf(initialDoc.footerText) }
    var showPageNumber by remember { mutableStateOf(initialDoc.showPageNumber) }
    val blocks = remember { mutableStateListOf<WordBlock>().apply { addAll(initialDoc.blocks) } }
    var activeBlockIndex by remember { mutableIntStateOf(0) }
    var activeTab by remember { mutableStateOf("Home") }
    var busy by remember { mutableStateOf(false) }

    // Undo / Redo
    val undoStack = remember { mutableStateListOf<List<WordBlock>>() }
    val redoStack = remember { mutableStateListOf<List<WordBlock>>() }

    // Dialog states
    var showFindReplaceDialog by remember { mutableStateOf(false) }
    var showHeaderFooterDialog by remember { mutableStateOf(false) }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }

    val safeIndex = activeBlockIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
    val activeBlock = blocks[safeIndex]

    val currentModel = remember(docTitle, headerText, footerText, showPageNumber, blocks.toList()) {
        WordDocModel(
            title = docTitle,
            blocks = blocks.toList(),
            headerText = headerText,
            footerText = footerText,
            showPageNumber = showPageNumber
        )
    }

    // شمارش زنده کلمات و کاراکترها
    val wordCount by remember(blocks.toList()) {
        derivedStateOf {
            blocks.sumOf { b ->
                b.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            }
        }
    }
    val charCount by remember(blocks.toList()) {
        derivedStateOf { blocks.sumOf { it.text.length } }
    }

    // ذخیره خودکار (Auto-save)
    LaunchedEffect(currentModel) {
        WordPoiEngine.autoSave(context, currentModel)
    }

    fun pushUndo() {
        undoStack.add(blocks.toList())
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun updateActiveBlock(recordUndo: Boolean = false, transform: (WordBlock) -> WordBlock) {
        if (recordUndo) pushUndo()
        blocks[safeIndex] = transform(blocks[safeIndex])
    }

    fun shareExportedFile(file: File, mimeType: String) {
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { android.net.Uri.fromFile(file) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }

    // بازکردن فایل واقعی DOCX / DOC
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Imported.docx"
            busy = true
            scope.launch {
                WordPoiEngine.importWordDocument(context, uri, fileName)
                    .onSuccess { imported ->
                        pushUndo()
                        docTitle = imported.title
                        blocks.clear()
                        blocks.addAll(imported.blocks)
                        activeBlockIndex = 0
                        Toast.makeText(
                            context,
                            if (isRtl) "فایل باز شد (${imported.blocks.size} بلوک)"
                            else "Opened ${imported.blocks.size} blocks",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .onFailure {
                        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // نوار عنوان و دسترسی سریع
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
                cursorBrush = SolidColor(WordAccent),
                textStyle = TextStyle(color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "Open DOCX/DOC", tint = palette.text, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { showFindReplaceDialog = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.FindReplace, contentDescription = "Find & Replace", tint = palette.text, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        WordPoiEngine.saveSnapshot(
                            context,
                            currentModel,
                            if (isRtl) "نسخه دستی ($wordCount کلمه)" else "Snapshot ($wordCount words)"
                        )
                        Toast.makeText(context, if (isRtl) "نسخه ذخیره شد" else "Version saved", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = "Save Snapshot", tint = WordAccent, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = WordAccent)
        }

        // تب‌های ریبون
        val tabs = listOf("Home", "Format", "Insert", "Review", "Export")
        val tabsFa = mapOf(
            "Home" to "خانه",
            "Format" to "قالب‌بندی",
            "Insert" to "درج",
            "Review" to "بازبینی",
            "Export" to "خروجی"
        )
        ScrollableTabRow(
            selectedTabIndex = tabs.indexOf(activeTab).coerceAtLeast(0),
            containerColor = palette.surface,
            contentColor = WordAccent,
            edgePadding = 4.dp
        ) {
            tabs.forEach { tab ->
                val sel = activeTab == tab
                Tab(
                    selected = sel,
                    onClick = { activeTab = tab },
                    text = {
                        Text(
                            text = if (isRtl) tabsFa[tab] ?: tab else tab,
                            fontSize = 11.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) WordAccent else palette.textMuted
                        )
                    }
                )
            }
        }

        // نوار ابزار ریبون
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (activeTab) {
                "Home" -> {
                    WordChip("Undo", false, palette) {
                        if (undoStack.isNotEmpty()) {
                            redoStack.add(blocks.toList())
                            val prev = undoStack.removeAt(undoStack.lastIndex)
                            blocks.clear()
                            blocks.addAll(prev)
                            activeBlockIndex = activeBlockIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
                        }
                    }
                    WordChip("Redo", false, palette) {
                        if (redoStack.isNotEmpty()) {
                            undoStack.add(blocks.toList())
                            val next = redoStack.removeAt(redoStack.lastIndex)
                            blocks.clear()
                            blocks.addAll(next)
                            activeBlockIndex = activeBlockIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
                        }
                    }
                    WordChip("B", activeBlock.isBold, palette) {
                        updateActiveBlock(true) { it.copy(isBold = !it.isBold) }
                    }
                    WordChip("I", activeBlock.isItalic, palette) {
                        updateActiveBlock(true) { it.copy(isItalic = !it.isItalic) }
                    }
                    WordChip("U", activeBlock.isUnderline, palette) {
                        updateActiveBlock(true) { it.copy(isUnderline = !it.isUnderline) }
                    }
                    WordChip("A−", false, palette) {
                        updateActiveBlock(true) { it.copy(fontSizeSp = (it.fontSizeSp - 2).coerceAtLeast(10)) }
                    }
                    WordChip("A+", false, palette) {
                        updateActiveBlock(true) { it.copy(fontSizeSp = (it.fontSizeSp + 2).coerceAtMost(36)) }
                    }
                    WordChip(if (isRtl) "حذف پاراگراف" else "Delete Block", false, palette) {
                        if (blocks.size > 1) {
                            pushUndo()
                            blocks.removeAt(safeIndex)
                            activeBlockIndex = (safeIndex - 1).coerceAtLeast(0)
                        }
                    }
                }
                "Format" -> {
                    WordChip("H1", activeBlock.type == WordBlockType.HEADING_1, palette) {
                        updateActiveBlock(true) { it.copy(type = WordBlockType.HEADING_1, isBold = true, fontSizeSp = 22) }
                    }
                    WordChip("H2", activeBlock.type == WordBlockType.HEADING_2, palette) {
                        updateActiveBlock(true) { it.copy(type = WordBlockType.HEADING_2, isBold = true, fontSizeSp = 18) }
                    }
                    WordChip(if (isRtl) "معمولی" else "Body", activeBlock.type == WordBlockType.PARAGRAPH, palette) {
                        updateActiveBlock(true) { it.copy(type = WordBlockType.PARAGRAPH, isBold = false, fontSizeSp = 15) }
                    }
                    WordChip(if (isRtl) "بولت" else "Bullet", activeBlock.type == WordBlockType.BULLET, palette) {
                        updateActiveBlock(true) { it.copy(type = WordBlockType.BULLET) }
                    }
                    WordChip(if (isRtl) "نقل‌قول" else "Quote", activeBlock.type == WordBlockType.QUOTE, palette) {
                        updateActiveBlock(true) { it.copy(type = WordBlockType.QUOTE, isItalic = true) }
                    }
                    WordChip(if (isRtl) "راست/چپ" else "Start", activeBlock.align == WordAlign.START, palette) {
                        updateActiveBlock(true) { it.copy(align = WordAlign.START) }
                    }
                    WordChip(if (isRtl) "وسط" else "Center", activeBlock.align == WordAlign.CENTER, palette) {
                        updateActiveBlock(true) { it.copy(align = WordAlign.CENTER) }
                    }
                    WordChip(if (isRtl) "انتها" else "End", activeBlock.align == WordAlign.END, palette) {
                        updateActiveBlock(true) { it.copy(align = WordAlign.END) }
                    }
                    WordChip(if (isRtl) "فاصله خط +" else "Spacing +", false, palette) {
                        updateActiveBlock(true) {
                            val next = if (it.lineSpacing >= 2.0f) 1.2f else it.lineSpacing + 0.25f
                            it.copy(lineSpacing = next)
                        }
                    }
                }
                "Insert" -> {
                    WordChip(if (isRtl) "+ پاراگراف" else "+ Paragraph", true, palette) {
                        pushUndo()
                        blocks.add(safeIndex + 1, WordBlock(type = WordBlockType.PARAGRAPH))
                        activeBlockIndex = safeIndex + 1
                    }
                    WordChip(if (isRtl) "+ تیتر" else "+ Heading", false, palette) {
                        pushUndo()
                        blocks.add(safeIndex + 1, WordBlock(type = WordBlockType.HEADING_2, isBold = true, fontSizeSp = 18))
                        activeBlockIndex = safeIndex + 1
                    }
                    WordChip(if (isRtl) "+ بولت" else "+ Bullet", false, palette) {
                        pushUndo()
                        blocks.add(safeIndex + 1, WordBlock(type = WordBlockType.BULLET))
                        activeBlockIndex = safeIndex + 1
                    }
                    WordChip(if (isRtl) "سربرگ / پابرگ" else "Header / Footer", false, palette) {
                        showHeaderFooterDialog = true
                    }
                    WordChip(if (isRtl) "شماره صفحه" else "Page #", showPageNumber, palette) {
                        showPageNumber = !showPageNumber
                    }
                }
                "Review" -> {
                    WordChip(if (isRtl) "جستجو و جایگزینی" else "Find & Replace", true, palette) {
                        showFindReplaceDialog = true
                    }
                    WordChip(if (isRtl) "آمار کلمات" else "Word Count", false, palette) {
                        showStatsDialog = true
                    }
                    WordChip(if (isRtl) "تاریخچه نسخه‌ها" else "Versions", false, palette) {
                        showVersionsDialog = true
                    }
                }
                "Export" -> {
                    WordChip(if (isRtl) "بازکردن DOCX/DOC" else "Open DOCX/DOC", false, palette) {
                        importLauncher.launch(arrayOf("*/*"))
                    }
                    WordChip(if (isRtl) "ذخیره DOCX" else "Export DOCX", true, palette) {
                        busy = true
                        scope.launch {
                            WordPoiEngine.exportToDocx(context, currentModel)
                                .onSuccess { file ->
                                    Toast.makeText(
                                        context,
                                        if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    shareExportedFile(file, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                            busy = false
                        }
                    }
                    WordChip(if (isRtl) "ذخیره PDF" else "Export PDF", false, palette) {
                        busy = true
                        scope.launch {
                            WordPoiEngine.exportToPdf(context, currentModel, isRtl)
                                .onSuccess { file ->
                                    Toast.makeText(
                                        context,
                                        if (isRtl) "PDF ساخته شد: ${file.name}" else "PDF saved: ${file.name}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    shareExportedFile(file, "application/pdf")
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                            busy = false
                        }
                    }
                }
            }
        }

        // محیط اصلی ویرایش سند (پاراگراف‌ها)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (headerText.isNotBlank()) {
                item {
                    Text(
                        text = headerText,
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                    )
                }
            }

            itemsIndexed(blocks, key = { _, item -> item.id }) { idx, block ->
                val isActive = idx == safeIndex
                val prefix = when (block.type) {
                    WordBlockType.BULLET -> "• "
                    WordBlockType.QUOTE -> "▎ "
                    else -> ""
                }
                val textAlign = when (block.align) {
                    WordAlign.CENTER -> TextAlign.Center
                    WordAlign.END -> if (isRtl) TextAlign.Left else TextAlign.Right
                    WordAlign.JUSTIFY -> TextAlign.Justify
                    WordAlign.START -> if (isRtl) TextAlign.Right else TextAlign.Left
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isActive) WordAccent.copy(alpha = if (palette.isDark) 0.14f else 0.08f) else Color.Transparent)
                        .border(
                            width = if (isActive) 1.dp else 0.dp,
                            color = if (isActive) WordAccent.copy(alpha = 0.6f) else Color.Transparent,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { activeBlockIndex = idx }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (prefix.isNotEmpty()) {
                        Text(
                            text = prefix,
                            color = WordAccent,
                            fontSize = block.fontSizeSp.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                    BasicTextField(
                        value = block.text,
                        onValueChange = { newText ->
                            activeBlockIndex = idx
                            blocks[idx] = block.copy(text = newText)
                        },
                        cursorBrush = SolidColor(WordAccent),
                        textStyle = TextStyle(
                            color = palette.text,
                            fontSize = block.fontSizeSp.sp,
                            fontWeight = if (block.isBold || block.type == WordBlockType.HEADING_1 || block.type == WordBlockType.HEADING_2)
                                FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (block.isItalic || block.type == WordBlockType.QUOTE)
                                FontStyle.Italic else FontStyle.Normal,
                            textDecoration = if (block.isUnderline) TextDecoration.Underline else TextDecoration.None,
                            lineHeight = (block.fontSizeSp * block.lineSpacing).sp,
                            textAlign = textAlign
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (footerText.isNotBlank()) {
                item {
                    Text(
                        text = footerText,
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }
            }
        }

        // نوار وضعیت پایین (شمارش کلمات و کاراکترها)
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
                text = if (isRtl) "کلمات: $wordCount  •  کاراکتر: $charCount  •  بلوک: ${blocks.size}"
                else "Words: $wordCount  •  Chars: $charCount  •  Blocks: ${blocks.size}",
                color = palette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (isRtl) "ذخیره خودکار ✓" else "Auto-saved ✓",
                color = WordAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    // دیالوگ Find & Replace
    if (showFindReplaceDialog) {
        var findTxt by remember { mutableStateOf("") }
        var replaceTxt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFindReplaceDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "جستجو و جایگزینی" else "Find & Replace", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = findTxt,
                        onValueChange = { findTxt = it },
                        label = { Text(if (isRtl) "متن مورد جستجو" else "Find text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = replaceTxt,
                        onValueChange = { replaceTxt = it },
                        label = { Text(if (isRtl) "جایگزینی با" else "Replace with") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (findTxt.isNotEmpty()) {
                            pushUndo()
                            var count = 0
                            for (i in blocks.indices) {
                                if (blocks[i].text.contains(findTxt, ignoreCase = true)) {
                                    blocks[i] = blocks[i].copy(text = blocks[i].text.replace(findTxt, replaceTxt, ignoreCase = true))
                                    count++
                                }
                            }
                            Toast.makeText(
                                context,
                                if (isRtl) "$count پاراگراف جایگزین شد" else "Replaced in $count blocks",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        showFindReplaceDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WordAccent)
                ) { Text(if (isRtl) "جایگزینی همه" else "Replace All") }
            },
            dismissButton = {
                TextButton(onClick = { showFindReplaceDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }

    // دیالوگ سربرگ و پابرگ
    if (showHeaderFooterDialog) {
        var hdr by remember { mutableStateOf(headerText) }
        var ftr by remember { mutableStateOf(footerText) }
        AlertDialog(
            onDismissRequest = { showHeaderFooterDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "سربرگ و پابرگ سند" else "Header & Footer", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = hdr, onValueChange = { hdr = it }, label = { Text(if (isRtl) "سربرگ" else "Header") }, singleLine = true)
                    OutlinedTextField(value = ftr, onValueChange = { ftr = it }, label = { Text(if (isRtl) "پابرگ" else "Footer") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = { headerText = hdr; footerText = ftr; showHeaderFooterDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = WordAccent)
                ) { Text(if (isRtl) "اعمال" else "Apply") }
            }
        )
    }

    // دیالوگ آمار سند
    if (showStatsDialog) {
        val estReadMin = (wordCount / 200.0).coerceAtLeast(if (wordCount > 0) 0.5 else 0.0)
        AlertDialog(
            onDismissRequest = { showStatsDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "آمار سند" else "Document Statistics", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isRtl) "تعداد کلمات: $wordCount" else "Words: $wordCount", color = palette.text, fontSize = 13.sp)
                    Text(if (isRtl) "تعداد کاراکترها: $charCount" else "Characters: $charCount", color = palette.text, fontSize = 13.sp)
                    Text(if (isRtl) "تعداد پاراگراف‌ها/بلوک‌ها: ${blocks.size}" else "Paragraphs/Blocks: ${blocks.size}", color = palette.text, fontSize = 13.sp)
                    Text(
                        text = if (isRtl) "زمان تقریبی مطالعه: ~${String.format("%.1f", estReadMin)} دقیقه"
                        else "Est. reading time: ~${String.format("%.1f", estReadMin)} min",
                        color = WordAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showStatsDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    // دیالوگ تاریخچه نسخه‌ها
    if (showVersionsDialog) {
        val snaps = remember { WordPoiEngine.loadSnapshots(context) }
        AlertDialog(
            onDismissRequest = { showVersionsDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "تاریخچه نسخه‌ها" else "Version History", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                if (snaps.isEmpty()) {
                    Text(if (isRtl) "هنوز نسخه‌ای ذخیره نشده است." else "No snapshots saved yet.", color = palette.textMuted, fontSize = 12.sp)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(snaps) { s ->
                            Surface(
                                onClick = {
                                    WordPoiEngine.fromJson(s.jsonSnapshot)?.let { restored ->
                                        docTitle = restored.title
                                        headerText = restored.headerText
                                        footerText = restored.footerText
                                        showPageNumber = restored.showPageNumber
                                        blocks.clear()
                                        blocks.addAll(restored.blocks)
                                        activeBlockIndex = 0
                                    }
                                    showVersionsDialog = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surface,
                                modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(s.label, color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(s.timestamp, color = palette.textMuted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVersionsDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }
}

@Composable
private fun WordChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) WordAccent.copy(alpha = if (palette.isDark) 0.35f else 0.16f) else palette.card,
        modifier = Modifier.border(1.dp, if (active) WordAccent else palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = if (active) WordAccent else palette.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}
