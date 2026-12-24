package com.office.suite.ui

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private val ExcelAccent = Color(0xFF107C41)
private const val GRID_COLS = 8   // A..H
private const val GRID_ROWS = 25  // 1..25

private data class CellStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val align: TextAlign = TextAlign.Start,
    val numFmt: String = "general" // general | currency | percent
)

private class SheetState(
    var name: String,
    initialRaw: Map<String, String> = emptyMap(),
    initialStyles: Map<String, CellStyle> = emptyMap()
) {
    val raw = mutableStateMapOf<String, String>().apply { putAll(initialRaw) }
    val styles = mutableStateMapOf<String, CellStyle>().apply { putAll(initialStyles) }
}

private fun colLabel(index: Int): String = ('A' + index).toString()

private fun parseRef(ref: String): Pair<Int, Int>? {
    val match = Regex("^([A-Z]+)(\\d+)$").find(ref.uppercase(Locale.US)) ?: return null
    val colStr = match.groupValues[1]
    val row = match.groupValues[2].toIntOrNull() ?: return null
    val col = colStr.first().code - 'A'.code
    return Pair(col, row)
}

private fun evaluateCell(
    expr: String,
    rawMap: Map<String, String>,
    depth: Int = 0
): String {
    if (depth > 8 || expr.isBlank()) return ""
    val trimmed = expr.trim()
    if (!trimmed.startsWith("=")) return trimmed

    val body = trimmed.drop(1).trim().uppercase(Locale.US)
    return try {
        val rangeRegex = Regex("^(SUM|AVERAGE|MIN|MAX|COUNT)\\(([A-Z]+)(\\d+):([A-Z]+)(\\d+)\\)$")
        val rangeMatch = rangeRegex.find(body)
        if (rangeMatch != null) {
            val fn = rangeMatch.groupValues[1]
            val c1 = rangeMatch.groupValues[2].first().code - 'A'.code
            val r1 = rangeMatch.groupValues[3].toInt()
            val c2 = rangeMatch.groupValues[4].first().code - 'A'.code
            val r2 = rangeMatch.groupValues[5].toInt()

            val nums = mutableListOf<Double>()
            for (r in min(r1, r2)..max(r1, r2)) {
                for (c in min(c1, c2)..max(c1, c2)) {
                    val cellKey = "${colLabel(c)}$r"
                    val evaluated = evaluateCell(rawMap[cellKey].orEmpty(), rawMap, depth + 1)
                    evaluated.toDoubleOrNull()?.let { nums.add(it) }
                }
            }
            if (fn == "COUNT") return nums.size.toString()
            if (nums.isEmpty()) return "0"
            val result = when (fn) {
                "SUM" -> nums.sum()
                "AVERAGE" -> nums.average()
                "MIN" -> nums.minOrNull() ?: 0.0
                "MAX" -> nums.maxOrNull() ?: 0.0
                else -> 0.0
            }
            formatCleanNumber(result)
        } else {
            val replaced = Regex("[A-Z]+\\d+").replace(body) { m ->
                val refVal = evaluateCell(rawMap[m.value].orEmpty(), rawMap, depth + 1)
                refVal.toDoubleOrNull()?.toString() ?: "0"
            }
            val result = evalSimpleMath(replaced)
            if (result.isNaN() || result.isInfinite()) "#DIV/0" else formatCleanNumber(result)
        }
    } catch (_: Exception) {
        "#ERR"
    }
}

private fun formatCleanNumber(v: Double): String {
    return if (v % 1.0 == 0.0) v.toLong().toString()
    else String.format(Locale.US, "%.2f", v)
}

private fun evalSimpleMath(expression: String): Double {
    val clean = expression.replace(" ", "")
    if (clean.isEmpty()) return 0.0
    var pos = -1
    var ch = 0

    fun nextChar() {
        pos++
        ch = if (pos < clean.length) clean[pos].code else -1
    }

    fun eat(charToEat: Int): Boolean {
        while (ch == ' '.code) nextChar()
        if (ch == charToEat) {
            nextChar()
            return true
        }
        return false
    }

    fun parseExpression(): Double {
        var x = parseTerm()
        while (true) {
            when {
                eat('+'.code) -> x += parseTerm()
                eat('-'.code) -> x -= parseTerm()
                else -> return x
            }
        }
    }

    fun parseTerm(): Double {
        var x = parseFactor()
        while (true) {
            when {
                eat('*'.code) -> x *= parseFactor()
                eat('/'.code) -> x /= parseFactor()
                else -> return x
            }
        }
    }

    fun parseFactor(): Double {
        if (eat('+'.code)) return parseFactor()
        if (eat('-'.code)) return -parseFactor()
        var x: Double
        val startPos = pos
        if (eat('('.code)) {
            x = parseExpression()
            eat(')'.code)
        } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
            while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
            x = clean.substring(startPos, pos).toDouble()
        } else {
            throw IllegalArgumentException("Unexpected char")
        }
        return x
    }

    nextChar()
    return parseExpression()
}

private fun formatDisplay(value: String, fmt: String): String {
    if (value.isBlank()) return ""
    val num = value.toDoubleOrNull() ?: return value
    return when (fmt) {
        "currency" -> "$" + String.format(Locale.US, "%.2f", num)
        "percent" -> String.format(Locale.US, "%.1f%%", num * 100.0)
        else -> value
    }
}

@Composable
fun ExcelScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    var bookTitle by remember { mutableStateOf(if (isRtl) "کتاب‌کار۱" else "Book1") }
    var activeRibbonTab by remember { mutableStateOf("Home") }
    var showGridlines by remember { mutableStateOf(true) }
    var showFormulaBar by remember { mutableStateOf(true) }

    val sheets = remember {
        mutableStateListOf(
            SheetState(
                name = "Sheet1",
                initialRaw = mapOf(
                    "A1" to "Item", "B1" to "Qty", "C1" to "Price", "D1" to "Total",
                    "A2" to "Laptop", "B2" to "2", "C2" to "950", "D2" to "=B2*C2",
                    "A3" to "Mouse", "B3" to "5", "C3" to "25", "D3" to "=B3*C3",
                    "A4" to "Keyboard", "B4" to "3", "C4" to "60", "D4" to "=B4*C4",
                    "A5" to "Sum", "D5" to "=SUM(D2:D4)"
                ),
                initialStyles = mapOf(
                    "A1" to CellStyle(bold = true, align = TextAlign.Center),
                    "B1" to CellStyle(bold = true, align = TextAlign.Center),
                    "C1" to CellStyle(bold = true, align = TextAlign.Center),
                    "D1" to CellStyle(bold = true, align = TextAlign.Center),
                    "A5" to CellStyle(bold = true),
                    "D5" to CellStyle(bold = true)
                )
            ),
            SheetState(name = "Sheet2")
        )
    }

    var activeSheetIndex by remember { mutableStateOf(0) }
    val activeSheet = sheets[activeSheetIndex.coerceIn(0, sheets.lastIndex)]
    var selectedRef by remember { mutableStateOf("A1") }
    var formulaDraft by remember(activeSheetIndex, selectedRef) {
        mutableStateOf(activeSheet.raw[selectedRef].orEmpty())
    }

    val activeColIdx = parseRef(selectedRef)?.first ?: 0
    val activeRow = parseRef(selectedRef)?.second ?: 1
    val activeColLetter = colLabel(activeColIdx)

    val colStats = remember(activeSheet.raw.toMap(), activeColLetter) {
        val nums = (1..GRID_ROWS).mapNotNull { r ->
            evaluateCell(activeSheet.raw["$activeColLetter$r"].orEmpty(), activeSheet.raw).toDoubleOrNull()
        }
        if (nums.isEmpty()) ""
        else "Sum: ${formatCleanNumber(nums.sum())}  |  Avg: ${formatCleanNumber(nums.average())}  |  Count: ${nums.size}"
    }

    fun applyCellValue(value: String) {
        val cleaned = value.trim()
        if (cleaned.isEmpty()) activeSheet.raw.remove(selectedRef)
        else activeSheet.raw[selectedRef] = cleaned
    }

    fun updateStyle(transform: (CellStyle) -> CellStyle) {
        val current = activeSheet.styles[selectedRef] ?: CellStyle()
        activeSheet.styles[selectedRef] = transform(current)
    }

    fun insertQuickFormula(fn: String) {
        val endRow = (activeRow - 1).coerceAtLeast(1)
        val formula = "=$fn(${activeColLetter}1:${activeColLetter}$endRow)"
        formulaDraft = formula
        applyCellValue(formula)
    }

    fun sortActiveColumn(ascending: Boolean) {
        val rowsData = (2..GRID_ROWS).mapNotNull { r ->
            val values = (0 until GRID_COLS).map { c -> activeSheet.raw["${colLabel(c)}$r"].orEmpty() }
            if (values.any { it.isNotBlank() }) values else null
        }
        val sorted = rowsData.sortedWith { a, b ->
            val va = a[activeColIdx]
            val vb = b[activeColIdx]
            val na = va.toDoubleOrNull()
            val nb = vb.toDoubleOrNull()
            val cmp = if (na != null && nb != null) na.compareTo(nb) else va.compareTo(vb, ignoreCase = true)
            if (ascending) cmp else -cmp
        }
        for (r in 2..GRID_ROWS) {
            for (c in 0 until GRID_COLS) activeSheet.raw.remove("${colLabel(c)}$r")
        }
        sorted.forEachIndexed { idx, rowVals ->
            rowVals.forEachIndexed { c, v ->
                if (v.isNotBlank()) activeSheet.raw["${colLabel(c)}${idx + 2}"] = v
            }
        }
    }

    fun exportCsv() {
        try {
            val csv = buildString {
                for (r in 1..GRID_ROWS) {
                    val line = (0 until GRID_COLS).joinToString(",") { c ->
                        val v = evaluateCell(activeSheet.raw["${colLabel(c)}$r"].orEmpty(), activeSheet.raw)
                        "\"${v.replace("\"", "\"\"")}\""
                    }
                    appendLine(line)
                }
            }
            val safeName = bookTitle.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Book1" }
            val file = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safeName}_${activeSheet.name}.csv")
            file.writeText(csv)
            Toast.makeText(
                context,
                if (isRtl) "خروجی CSV ذخیره شد: ${file.name}" else "Exported CSV: ${file.name}",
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
                value = bookTitle,
                onValueChange = { bookTitle = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(ExcelAccent),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            IconButton(onClick = { exportCsv() }, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Default.Save,
                    contentDescription = "Export CSV",
                    tint = ExcelAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Ribbon Tabs
        val tabs = listOf("Home", "Insert", "Formulas", "Data", "View")
        val tabsFa = mapOf(
            "Home" to "خانه",
            "Insert" to "درج",
            "Formulas" to "فرمول‌ها",
            "Data" to "داده",
            "View" to "نما"
        )
        ScrollableTabRow(
            selectedTabIndex = tabs.indexOf(activeRibbonTab).coerceAtLeast(0),
            containerColor = palette.surface,
            contentColor = ExcelAccent,
            edgePadding = 6.dp
        ) {
            tabs.forEach { tab ->
                val selected = activeRibbonTab == tab
                Tab(
                    selected = selected,
                    onClick = { activeRibbonTab = tab },
                    text = {
                        Text(
                            text = if (isRtl) tabsFa[tab] ?: tab else tab,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) ExcelAccent else palette.textMuted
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
            val activeStyle = activeSheet.styles[selectedRef] ?: CellStyle()
            when (activeRibbonTab) {
                "Home" -> {
                    ExcelToggleChip("B", activeStyle.bold, palette) { updateStyle { it.copy(bold = !it.bold) } }
                    ExcelToggleChip("I", activeStyle.italic, palette) { updateStyle { it.copy(italic = !it.italic) } }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    ExcelToggleChip("L", activeStyle.align == TextAlign.Left, palette) { updateStyle { it.copy(align = TextAlign.Left) } }
                    ExcelToggleChip("C", activeStyle.align == TextAlign.Center, palette) { updateStyle { it.copy(align = TextAlign.Center) } }
                    ExcelToggleChip("R", activeStyle.align == TextAlign.Right, palette) { updateStyle { it.copy(align = TextAlign.Right) } }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    ExcelToggleChip("$", activeStyle.numFmt == "currency", palette) {
                        updateStyle { it.copy(numFmt = if (it.numFmt == "currency") "general" else "currency") }
                    }
                    ExcelToggleChip("%", activeStyle.numFmt == "percent", palette) {
                        updateStyle { it.copy(numFmt = if (it.numFmt == "percent") "general" else "percent") }
                    }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    ExcelActionChip(if (isRtl) "پاک‌کردن" else "Clear", palette) {
                        formulaDraft = ""
                        activeSheet.raw.remove(selectedRef)
                        activeSheet.styles.remove(selectedRef)
                    }
                }
                "Insert" -> {
                    ExcelActionChip(if (isRtl) "شیت جدید +" else "New Sheet +", palette) {
                        sheets.add(SheetState("Sheet${sheets.size + 1}"))
                        activeSheetIndex = sheets.lastIndex
                        selectedRef = "A1"
                    }
                }
                "Formulas" -> {
                    ExcelActionChip("∑ SUM", palette) { insertQuickFormula("SUM") }
                    ExcelActionChip("AVERAGE", palette) { insertQuickFormula("AVERAGE") }
                    ExcelActionChip("COUNT", palette) { insertQuickFormula("COUNT") }
                    ExcelActionChip("MIN", palette) { insertQuickFormula("MIN") }
                    ExcelActionChip("MAX", palette) { insertQuickFormula("MAX") }
                }
                "Data" -> {
                    ExcelActionChip(if (isRtl) "مرتب A→Z" else "Sort A→Z", palette) { sortActiveColumn(true) }
                    ExcelActionChip(if (isRtl) "مرتب Z→A" else "Sort Z→A", palette) { sortActiveColumn(false) }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    ExcelActionChip(if (isRtl) "خروجی CSV" else "Export CSV", palette) { exportCsv() }
                }
                "View" -> {
                    ExcelToggleChip(if (isRtl) "خطوط شبکه" else "Gridlines", showGridlines, palette) { showGridlines = !showGridlines }
                    ExcelToggleChip(if (isRtl) "نوار فرمول" else "Formula Bar", showFormulaBar, palette) { showFormulaBar = !showFormulaBar }
                }
            }
        }

        // Formula Bar
        if (showFormulaBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(1.dp, palette.border)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectedRef,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExcelAccent
                    )
                }
                Text(
                    text = "fx",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    color = palette.textMuted
                )
                BasicTextField(
                    value = formulaDraft,
                    onValueChange = { formulaDraft = it },
                    singleLine = true,
                    cursorBrush = SolidColor(ExcelAccent),
                    textStyle = TextStyle(color = palette.text, fontSize = 13.sp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
                IconButton(
                    onClick = { applyCellValue(formulaDraft) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Apply", tint = ExcelAccent, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Spreadsheet Grid
        val hScroll = rememberScrollState()
        val vScroll = rememberScrollState()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(palette.bg)
                .horizontalScroll(hScroll)
                .verticalScroll(vScroll)
        ) {
            Column {
                // Header Row
                Row {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(28.dp)
                            .background(palette.surface)
                            .border(0.5.dp, palette.border)
                    )
                    for (c in 0 until GRID_COLS) {
                        val isActiveCol = c == activeColIdx
                        Box(
                            modifier = Modifier
                                .width(88.dp)
                                .height(28.dp)
                                .background(if (isActiveCol) ExcelAccent.copy(alpha = 0.2f) else palette.surface)
                                .border(0.5.dp, palette.border),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = colLabel(c),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isActiveCol) ExcelAccent else palette.textMuted
                            )
                        }
                    }
                }

                // Data Rows
                for (r in 1..GRID_ROWS) {
                    val isActiveRow = r == activeRow
                    Row {
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(30.dp)
                                .background(if (isActiveRow) ExcelAccent.copy(alpha = 0.2f) else palette.surface)
                                .border(0.5.dp, palette.border),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = r.toString(),
                                fontSize = 11.5.sp,
                                fontWeight = if (isActiveRow) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActiveRow) ExcelAccent else palette.textMuted
                            )
                        }
                        for (c in 0 until GRID_COLS) {
                            val ref = "${colLabel(c)}$r"
                            val isSelected = ref == selectedRef
                            val st = activeSheet.styles[ref] ?: CellStyle()
                            val computed = evaluateCell(activeSheet.raw[ref].orEmpty(), activeSheet.raw)
                            val displayText = formatDisplay(computed, st.numFmt)

                            Box(
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(30.dp)
                                    .background(if (isSelected) ExcelAccent.copy(alpha = 0.14f) else palette.card)
                                    .border(
                                        width = if (isSelected) 1.5.dp else if (showGridlines) 0.5.dp else 0.dp,
                                        color = if (isSelected) ExcelAccent else if (showGridlines) palette.border else Color.Transparent
                                    )
                                    .clickable {
                                        selectedRef = ref
                                        formulaDraft = activeSheet.raw[ref].orEmpty()
                                    }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = when (st.align) {
                                    TextAlign.Center -> Alignment.Center
                                    TextAlign.Right -> Alignment.CenterEnd
                                    else -> Alignment.CenterStart
                                }
                            ) {
                                Text(
                                    text = displayText,
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    fontWeight = if (st.bold) FontWeight.Bold else FontWeight.Normal,
                                    fontStyle = if (st.italic) FontStyle.Italic else FontStyle.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sheet Tabs Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sheets.forEachIndexed { idx, sheet ->
                val active = idx == activeSheetIndex
                Surface(
                    onClick = {
                        activeSheetIndex = idx
                        selectedRef = "A1"
                        formulaDraft = sheet.raw["A1"].orEmpty()
                    },
                    shape = RoundedCornerShape(6.dp),
                    color = if (active) ExcelAccent.copy(alpha = if (palette.isDark) 0.28f else 0.14f) else Color.Transparent,
                    modifier = Modifier.border(
                        1.dp,
                        if (active) ExcelAccent else palette.border,
                        RoundedCornerShape(6.dp)
                    )
                ) {
                    Text(
                        text = sheet.name,
                        fontSize = 11.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) ExcelAccent else palette.textMuted,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
            Surface(
                onClick = {
                    sheets.add(SheetState("Sheet${sheets.size + 1}"))
                    activeSheetIndex = sheets.lastIndex
                    selectedRef = "A1"
                    formulaDraft = ""
                },
                shape = RoundedCornerShape(6.dp),
                color = palette.card,
                modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(6.dp))
            ) {
                Text(
                    text = "+",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ExcelAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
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
                text = "${activeSheet.name}  |  $selectedRef",
                fontSize = 11.sp,
                color = palette.textMuted
            )
            Text(
                text = colStats.ifEmpty { "Excel" },
                fontSize = 11.sp,
                fontWeight = if (colStats.isEmpty()) FontWeight.Bold else FontWeight.Normal,
                color = if (colStats.isEmpty()) ExcelAccent else palette.textMuted
            )
        }
    }
}

@Composable
private fun ExcelToggleChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) ExcelAccent.copy(alpha = if (palette.isDark) 0.38f else 0.16f) else palette.surface,
        modifier = Modifier.border(
            1.dp,
            if (active) ExcelAccent else palette.border,
            RoundedCornerShape(6.dp)
        )
    ) {
        Text(
            text = label,
            color = if (active) ExcelAccent else palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ExcelActionChip(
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
