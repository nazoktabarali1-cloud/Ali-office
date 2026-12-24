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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import kotlinx.coroutines.launch
import java.util.Locale

private val ExcelAccent = Color(0xFF107C41)

private data class CellSnapshot(val data: Map<String, String>)

private class ExcelHistoryStack {
    private val items = mutableListOf<CellSnapshot>()

    fun push(snapshot: Map<String, String>) {
        items.add(CellSnapshot(snapshot))
        if (items.size > 30) {
            items.removeAt(0)
        }
    }

    fun popOrNull(): Map<String, String>? {
        return if (items.isNotEmpty()) items.removeAt(items.size - 1).data else null
    }

    fun clear() {
        items.clear()
    }
}

@Composable
fun ExcelScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Phase 1: Auto-save restore
    val initialWb = remember {
        ExcelPhase1Engine.loadAutoSaved(context) ?: ExcelWorkbook(
            title = if (isRtl) "جدول جدید" else "Workbook1",
            sheets = listOf(ExcelWorksheet(name = if (isRtl) "شیت ۱" else "Sheet1"))
        )
    }

    var wbTitle by remember { mutableStateOf(initialWb.title) }
    val sheets = remember { mutableStateListOf<ExcelWorksheet>().apply { addAll(initialWb.sheets) } }
    var activeSheetIdx by remember { mutableIntStateOf(0) }
    var selectedCell by remember { mutableStateOf("A1") }
    var activeTab by remember { mutableStateOf("Home") }
    var stateTick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    // Undo / Redo stacks
    val undoStack = remember { ExcelHistoryStack() }
    val redoStack = remember { ExcelHistoryStack() }

    // Phase 4: Security
    var securityConfig by remember { mutableStateOf(ExcelSecurityConfig()) }

    // Dialog states
    var showDataToolsDialog by remember { mutableStateOf(false) }
    var showPivotDialog by remember { mutableStateOf(false) }
    var showChartsDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showPrintDialog by remember { mutableStateOf(false) }
    var showPhase5Dialog by remember { mutableStateOf(false) }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var showRenameSheetDialog by remember { mutableStateOf(false) }

    val visibleSheetIndices = sheets.indices.filter { !sheets[it].hidden }
    val safeSheetIdx = if (activeSheetIdx in visibleSheetIndices) activeSheetIdx
    else visibleSheetIndices.firstOrNull() ?: 0
    val currentSheet = sheets[safeSheetIdx]

    val currentWorkbook = remember(wbTitle, sheets.toList(), stateTick) {
        ExcelWorkbook(title = wbTitle, sheets = sheets.toList())
    }

    // Phase 1: Auto-save
    LaunchedEffect(wbTitle, sheets.toList(), stateTick) {
        ExcelPhase1Engine.autoSave(context, currentWorkbook)
    }

    fun pushUndo() {
        undoStack.push(currentSheet.cells.toMap())
        redoStack.clear()
    }

    fun setCellValue(ref: String, value: String) {
        if (securityConfig.readOnlyLock || currentSheet.protected) {
            Toast.makeText(
                context,
                if (isRtl) "شیت یا فایل محافظت شده است" else "Sheet is protected",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        pushUndo()
        if (value.isEmpty()) currentSheet.cells.remove(ref) else currentSheet.cells[ref] = value
        stateTick++
    }

    fun updateSelectedStyle(transform: (ExcelCellStyle) -> ExcelCellStyle) {
        val cur = currentSheet.styles[selectedCell] ?: ExcelCellStyle()
        currentSheet.styles[selectedCell] = transform(cur)
        stateTick++
    }

    // Import XLSX / XLS (Apache POI) or CSV / TXT
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Workbook"
            val lower = fileName.lowercase(Locale.US)
            busy = true
            scope.launch {
                if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
                    ExcelPoiEngine.importWorkbook(context, uri, fileName)
                        .onSuccess { importedWb ->
                            undoStack.clear()
                            redoStack.clear()
                            wbTitle = importedWb.title
                            sheets.clear()
                            sheets.addAll(importedWb.sheets)
                            activeSheetIdx = 0
                            selectedCell = "A1"
                            stateTick++
                            Toast.makeText(
                                context,
                                if (isRtl) "فایل باز شد (${importedWb.sheets.size} شیت)"
                                else "Opened ${importedWb.sheets.size} sheets",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        .onFailure {
                            Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                } else {
                    ExcelPhase5Engine.importCsvOrText(context, uri)
                        .onSuccess { importedCells ->
                            pushUndo()
                            currentSheet.cells.clear()
                            currentSheet.cells.putAll(importedCells)
                            stateTick++
                            Toast.makeText(
                                context,
                                if (isRtl) "وارد شد (${importedCells.size} سلول)"
                                else "Imported ${importedCells.size} cells",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        .onFailure {
                            Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                }
                busy = false
            }
        }
    }

    val selectedStyle = currentSheet.styles[selectedCell] ?: ExcelCellStyle()
    val rawSelectedValue = currentSheet.cells[selectedCell].orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Top Header + Quick Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicTextField(
                value = wbTitle,
                onValueChange = { if (!securityConfig.readOnlyLock) wbTitle = it },
                singleLine = true,
                cursorBrush = SolidColor(ExcelAccent),
                textStyle = TextStyle(color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Row {
                IconButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "Import", tint = palette.text, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        ExcelPhase1Engine.saveSnapshot(
                            context,
                            currentWorkbook,
                            if (isRtl) "نسخه ${currentSheet.name}" else "Snapshot ${currentSheet.name}"
                        )
                        Toast.makeText(context, if (isRtl) "نسخه ذخیره شد" else "Snapshot saved", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = "Snapshot", tint = ExcelAccent, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ExcelAccent)
        }

        // Ribbon Tabs
        val tabs = listOf("Home", "Formulas", "Data", "Charts", "Review", "Export")
        val tabsFa = mapOf(
            "Home" to "خانه",
            "Formulas" to "فرمول‌ها",
            "Data" to "داده",
            "Charts" to "نمودار",
            "Review" to "بازبینی",
            "Export" to "خروجی"
        )
        ScrollableTabRow(
            selectedTabIndex = tabs.indexOf(activeTab).coerceAtLeast(0),
            containerColor = palette.surface,
            contentColor = ExcelAccent,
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
                            color = if (sel) ExcelAccent else palette.textMuted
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
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (activeTab) {
                "Home" -> {
                    ExcelChip("Undo", false, palette) {
                        val prev = undoStack.popOrNull()
                        if (prev != null) {
                            redoStack.push(currentSheet.cells.toMap())
                            currentSheet.cells.clear()
                            currentSheet.cells.putAll(prev)
                            stateTick++
                        }
                    }
                    ExcelChip("Redo", false, palette) {
                        val next = redoStack.popOrNull()
                        if (next != null) {
                            undoStack.push(currentSheet.cells.toMap())
                            currentSheet.cells.clear()
                            currentSheet.cells.putAll(next)
                            stateTick++
                        }
                    }
                    ExcelChip(if (isRtl) "کپی" else "Copy", false, palette) {
                        ExcelPhase2Engine.copyCell(currentSheet.cells, selectedCell)
                    }
                    ExcelChip(if (isRtl) "برش" else "Cut", false, palette) {
                        pushUndo()
                        ExcelPhase2Engine.cutCell(currentSheet.cells, selectedCell)
                        stateTick++
                    }
                    ExcelChip(if (isRtl) "چسباندن" else "Paste", false, palette) {
                        pushUndo()
                        ExcelPhase2Engine.pasteCell(currentSheet.cells, selectedCell)
                        stateTick++
                    }
                    ExcelChip("B", selectedStyle.isBold, palette) { updateSelectedStyle { it.copy(isBold = !it.isBold) } }
                    ExcelChip("I", selectedStyle.isItalic, palette) { updateSelectedStyle { it.copy(isItalic = !it.isItalic) } }
                    ExcelChip("U", selectedStyle.isUnderline, palette) { updateSelectedStyle { it.copy(isUnderline = !it.isUnderline) } }
                    ExcelChip("%", selectedStyle.numberFormat == ExcelNumberFormat.PERCENT, palette) {
                        updateSelectedStyle {
                            it.copy(
                                numberFormat = if (it.numberFormat == ExcelNumberFormat.PERCENT)
                                    ExcelNumberFormat.GENERAL else ExcelNumberFormat.PERCENT
                            )
                        }
                    }
                    ExcelChip("$", selectedStyle.numberFormat == ExcelNumberFormat.CURRENCY, palette) {
                        updateSelectedStyle {
                            it.copy(
                                numberFormat = if (it.numberFormat == ExcelNumberFormat.CURRENCY)
                                    ExcelNumberFormat.GENERAL else ExcelNumberFormat.CURRENCY
                            )
                        }
                    }
                }
                "Formulas" -> {
                    listOf(
                        "=SUM(A1:A5)", "=AVERAGE(A1:A5)", "=MIN(A1:A5)", "=MAX(A1:A5)",
                        "=IF(A1>10,\"OK\",\"NO\")", "=AND(A1>0,B1>0)", "=OR(A1>0,B1>0)",
                        "=LEFT(A1,3)", "=RIGHT(A1,3)", "=TODAY()", "=NOW()"
                    ).forEach { formula ->
                        ExcelChip(formula, false, palette) { setCellValue(selectedCell, formula) }
                    }
                    ExcelChip(if (isRtl) "پرکردن خودکار ↓" else "AutoFill ↓", true, palette) {
                        pushUndo()
                        ExcelPhase2Engine.autoFillDown(currentSheet.cells, selectedCell, 5)
                        stateTick++
                    }
                }
                "Data" -> {
                    ExcelChip(if (isRtl) "مرتب‌سازی / حذف تکراری" else "Sort & Tools", true, palette) {
                        showDataToolsDialog = true
                    }
                    ExcelChip(if (isRtl) "جدول محوری (Pivot)" else "Pivot Table", false, palette) {
                        showPivotDialog = true
                    }
                }
                "Charts" -> {
                    ExcelChip(if (isRtl) "نمودار ستونی/خطی/دایره‌ای" else "Charts", true, palette) {
                        showChartsDialog = true
                    }
                    ExcelChip(if (isRtl) "قالب‌ها" else "Templates", false, palette) {
                        showTemplatesDialog = true
                    }
                }
                "Review" -> {
                    ExcelChip(if (isRtl) "تاریخچه نسخه‌ها" else "Versions", false, palette) { showVersionsDialog = true }
                    ExcelChip(if (isRtl) "امنیت / قفل" else "Security", securityConfig.readOnlyLock || securityConfig.hasPassword, palette) {
                        showSecurityDialog = true
                    }
                    ExcelChip(if (isRtl) "محافظت شیت" else "Protect Sheet", currentSheet.protected, palette) {
                        ExcelPhase1Engine.toggleSheetProtection(sheets, safeSheetIdx)
                        stateTick++
                    }
                }
                "Export" -> {
                    ExcelChip(if (isRtl) "بازکردن XLSX/XLS/CSV" else "Open XLSX/XLS/CSV", false, palette) {
                        importLauncher.launch(arrayOf("*/*"))
                    }
                    ExcelChip(if (isRtl) "ذخیره XLSX (POI)" else "Save XLSX", true, palette) {
                        busy = true
                        scope.launch {
                            ExcelPoiEngine.exportToXlsx(context, currentWorkbook)
                                .onSuccess { file ->
                                    Toast.makeText(
                                        context,
                                        if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    ExcelPhase5Engine.shareFile(
                                        context,
                                        file,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        file.name
                                    )
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                            busy = false
                        }
                    }
                    ExcelChip(if (isRtl) "ذخیره XLS (POI)" else "Save XLS", false, palette) {
                        busy = true
                        scope.launch {
                            ExcelPoiEngine.exportToXls(context, currentWorkbook)
                                .onSuccess { file ->
                                    Toast.makeText(
                                        context,
                                        if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    ExcelPhase5Engine.shareFile(
                                        context,
                                        file,
                                        "application/vnd.ms-excel",
                                        file.name
                                    )
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                            busy = false
                        }
                    }
                    ExcelChip(if (isRtl) "چاپ با تنظیمات" else "Print", false, palette) { showPrintDialog = true }
                    ExcelChip(if (isRtl) "خروجی CSV/PDF و همگام‌سازی" else "CSV/PDF & Sync", false, palette) {
                        showPhase5Dialog = true
                    }
                }
            }
        }

        // Formula Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(ExcelAccent.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(selectedCell, color = ExcelAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            BasicTextField(
                value = rawSelectedValue,
                onValueChange = { setCellValue(selectedCell, it) },
                singleLine = true,
                cursorBrush = SolidColor(ExcelAccent),
                textStyle = TextStyle(color = palette.text, fontSize = 13.sp),
                modifier = Modifier.weight(1f)
            )
        }

        // Spreadsheet Grid (A..H x 1..20)
        val cols = ('A'..'H').toList()
        val rows = (1..20).toList()
        val colWidth = 92.dp
        val rowHeight = 36.dp

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            // Header Row
            item {
                Row {
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = rowHeight)
                            .background(palette.surface)
                            .border(0.5.dp, palette.border),
                        contentAlignment = Alignment.Center
                    ) { Text("#", color = palette.textMuted, fontSize = 11.sp) }
                    cols.forEach { col ->
                        Box(
                            modifier = Modifier
                                .size(width = colWidth, height = rowHeight)
                                .background(palette.surface)
                                .border(0.5.dp, palette.border),
                            contentAlignment = Alignment.Center
                        ) { Text(col.toString(), color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            items(rows) { r ->
                Row {
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = rowHeight)
                            .background(palette.surface)
                            .border(0.5.dp, palette.border),
                        contentAlignment = Alignment.Center
                    ) { Text(r.toString(), color = palette.textMuted, fontSize = 11.sp) }

                    cols.forEach { col ->
                        val ref = "$col$r"
                        val isSel = ref == selectedCell
                        val raw = currentSheet.cells[ref].orEmpty()
                        val st = currentSheet.styles[ref] ?: ExcelCellStyle()

                        val evaluated = remember(raw, currentSheet.cells.toMap(), stateTick) {
                            if (securityConfig.hideFormulas && raw.startsWith("=")) "•••"
                            else if (raw.startsWith("=")) ExcelPhase2Engine.evaluateAdvanced(raw, currentSheet.cells)
                            else raw
                        }
                        val displayText = ExcelPhase1Engine.formatCellDisplay(evaluated, st.numberFormat)

                        Box(
                            modifier = Modifier
                                .size(width = colWidth, height = rowHeight)
                                .background(
                                    when {
                                        isSel -> ExcelAccent.copy(alpha = 0.16f)
                                        st.bgColorHex != null -> Color(st.bgColorHex)
                                        else -> palette.bg
                                    }
                                )
                                .border(
                                    width = if (isSel) 1.5.dp else 0.5.dp,
                                    color = if (isSel) ExcelAccent else palette.border
                                )
                                .clickable { selectedCell = ref }
                                .padding(horizontal = 5.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = displayText,
                                color = st.textColorHex?.let { Color(it) } ?: palette.text,
                                fontSize = st.fontSizeSp.sp,
                                fontWeight = if (st.isBold) FontWeight.Bold else FontWeight.Normal,
                                fontStyle = if (st.isItalic) FontStyle.Italic else FontStyle.Normal,
                                textDecoration = if (st.isUnderline) TextDecoration.Underline else TextDecoration.None,
                                textAlign = if (isRtl) TextAlign.Right else TextAlign.Left,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Bottom Sheet Tabs Bar
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                IconButton(
                    onClick = {
                        activeSheetIdx = ExcelPhase1Engine.addSheet(sheets, if (isRtl) "شیت " else "Sheet")
                        stateTick++
                    },
                    modifier = Modifier.size(30.dp)
                ) { Icon(Icons.Default.Add, contentDescription = "Add Sheet", tint = ExcelAccent) }
            }
            itemsIndexed(sheets) { idx, sh ->
                if (sh.hidden) return@itemsIndexed
                val sel = idx == safeSheetIdx
                Surface(
                    onClick = {
                        if (sel) showRenameSheetDialog = true else activeSheetIdx = idx
                    },
                    shape = RoundedCornerShape(6.dp),
                    color = if (sel) ExcelAccent else palette.card,
                    modifier = Modifier.border(1.dp, if (sel) ExcelAccent else palette.border, RoundedCornerShape(6.dp))
                ) {
                    Text(
                        text = sh.name + if (sh.protected) " 🔒" else "",
                        color = if (sel) Color.White else palette.text,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }

    // Dialogs (Phases 1..5)
    if (showDataToolsDialog) {
        ExcelDataToolsDialog(currentSheet.cells, palette, isRtl) { stateTick++; showDataToolsDialog = false }
    }
    if (showPivotDialog) {
        ExcelPivotTableDialog(currentSheet.cells, palette, isRtl) { showPivotDialog = false }
    }
    if (showChartsDialog) {
        ExcelChartsDialog(currentSheet.cells, palette, isRtl) { showChartsDialog = false }
    }
    if (showTemplatesDialog) {
        ExcelTemplatesDialog(
            currentCells = currentSheet.cells,
            palette = palette,
            isRtl = isRtl,
            onApplyTemplate = { tpl ->
                pushUndo()
                currentSheet.cells.clear()
                currentSheet.cells.putAll(tpl.cells)
                stateTick++
            },
            onDismiss = { showTemplatesDialog = false }
        )
    }
    if (showSecurityDialog) {
        ExcelSecurityDialog(securityConfig, palette, isRtl, onApply = { securityConfig = it }) { showSecurityDialog = false }
    }
    if (showPrintDialog) {
        ExcelPrintDialog(wbTitle, currentSheet.cells, palette, isRtl) { showPrintDialog = false }
    }
    if (showPhase5Dialog) {
        ExcelPhase5ExportSyncDialog(currentWorkbook, currentSheet.cells, palette, isRtl) { showPhase5Dialog = false }
    }
    if (showVersionsDialog) {
        val snaps = remember { ExcelPhase1Engine.loadSnapshots(context) }
        AlertDialog(
            onDismissRequest = { showVersionsDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "تاریخچه نسخه‌ها" else "Version History", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                if (snaps.isEmpty()) {
                    Text(if (isRtl) "نسخه‌ای ذخیره نشده است." else "No snapshots saved.", color = palette.textMuted, fontSize = 12.sp)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(snaps) { s ->
                            Surface(
                                onClick = {
                                    ExcelPhase1Engine.fromJson(s.jsonSnapshot)?.let { restored ->
                                        wbTitle = restored.title
                                        sheets.clear()
                                        sheets.addAll(restored.sheets)
                                        activeSheetIdx = 0
                                        stateTick++
                                    }
                                    showVersionsDialog = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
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
    if (showRenameSheetDialog) {
        var nameDraft by remember { mutableStateOf(currentSheet.name) }
        AlertDialog(
            onDismissRequest = { showRenameSheetDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "مدیریت شیت" else "Sheet Actions", color = palette.text) },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text(if (isRtl) "نام شیت" else "Sheet name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        ExcelPhase1Engine.renameSheet(sheets, safeSheetIdx, nameDraft)
                        stateTick++
                        showRenameSheetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExcelAccent)
                ) { Text(if (isRtl) "تغییر نام" else "Rename") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        activeSheetIdx = ExcelPhase1Engine.duplicateSheet(sheets, safeSheetIdx)
                        stateTick++
                        showRenameSheetDialog = false
                    }) { Text(if (isRtl) "کپی" else "Copy") }
                    TextButton(onClick = {
                        activeSheetIdx = ExcelPhase1Engine.deleteSheet(sheets, safeSheetIdx)
                        stateTick++
                        showRenameSheetDialog = false
                    }) { Text(if (isRtl) "حذف" else "Delete", color = Color(0xFFEF4444)) }
                }
            }
        )
    }
}

@Composable
private fun ExcelChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) ExcelAccent.copy(alpha = if (palette.isDark) 0.35f else 0.16f) else palette.card,
        modifier = Modifier.border(1.dp, if (active) ExcelAccent else palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = if (active) ExcelAccent else palette.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}
