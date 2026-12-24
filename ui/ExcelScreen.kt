package com.office.suite.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.io.File

private val ExcelAccent = Color(0xFF107C41)

@Composable
fun ExcelScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    val maxCols = 8
    val maxRows = 25

    val sheetNames = remember { mutableStateListOf("Sheet1", "Sheet2") }
    var activeSheetIndex by remember { mutableStateOf(0) }
    val sheetsData = remember {
        mutableStateListOf<MutableMap<String, String>>(
            mutableStateMapOf(
                "A1" to if (isRtl) "شرح" else "Item",
                "B1" to if (isRtl) "تعداد" else "Qty",
                "C1" to if (isRtl) "قیمت" else "Price",
                "D1" to if (isRtl) "جمع" else "Total",
                "A2" to if (isRtl) "محصول ۱" else "Product A",
                "B2" to "3",
                "C2" to "150",
                "D2" to "=B2*C2",
                "A3" to if (isRtl) "محصول ۲" else "Product B",
                "B3" to "5",
                "C3" to "80",
                "D3" to "=B3*C3",
                "A4" to if (isRtl) "جمع کل" else "Grand Total",
                "D4" to "=SUM(D2:D3)"
            ),
            mutableStateMapOf()
        )
    }

    val rawMap = sheetsData[activeSheetIndex]
    var selectedRef by remember { mutableStateOf("A1") }
    var formulaDraft by remember(selectedRef, activeSheetIndex) {
        mutableStateOf(rawMap[selectedRef].orEmpty())
    }
    var filterQuery by remember { mutableStateOf("") }
    var displayConfig by remember { mutableStateOf(ExcelMobileDisplayConfig()) }
    var condRule by remember { mutableStateOf<ConditionalRule?>(null) }

    var showChartDialog by remember { mutableStateOf(false) }
    var showCondDialog by remember { mutableStateOf(false) }
    var showFindDialog by remember { mutableStateOf(false) }
    var showDisplayDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }

    val selectedColLetter = remember(selectedRef) {
        selectedRef.takeWhile { it.isLetter() }.ifBlank { "A" }
    }
    val selectedRowNum = remember(selectedRef) {
        selectedRef.dropWhile { it.isLetter() }.toIntOrNull() ?: 1
    }

    fun moveCell(dCol: Int, dRow: Int) {
        val cIdx = (selectedColLetter.first().code - 'A'.code + dCol).coerceIn(0, maxCols - 1)
        val rIdx = (selectedRowNum + dRow).coerceIn(1, maxRows)
        selectedRef = "${('A' + cIdx)}$rIdx"
    }

    fun exportCsv() {
        try {
            val sb = StringBuilder()
            for (r in 1..maxRows) {
                val vals = (0 until maxCols).map { c ->
                    val ref = "${('A' + c)}$r"
                    ExcelFormulas.evaluate(rawMap[ref].orEmpty(), rawMap).replace("\"", "\"\"")
                }
                if (vals.any { it.isNotBlank() }) {
                    sb.appendLine(vals.joinToString(",") { "\"$it\"" })
                }
            }
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val file = File(dir, "${sheetNames[activeSheetIndex]}.csv")
            file.writeText(sb.toString())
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
        // Top Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExcelActionChip(
                label = if (displayConfig.cardsViewMode) (if (isRtl) "نمای جدول" else "Grid View")
                else (if (isRtl) "نمای کارتی" else "Cards View"),
                active = displayConfig.cardsViewMode,
                palette = palette
            ) { displayConfig = displayConfig.copy(cardsViewMode = !displayConfig.cardsViewMode) }

            ExcelActionChip(if (isRtl) "نمودار" else "Chart", false, palette) { showChartDialog = true }
            ExcelActionChip(if (isRtl) "رنگ شرطی" else "Format", condRule != null, palette) { showCondDialog = true }
            ExcelActionChip(if (isRtl) "جستجو" else "Find", false, palette) { showFindDialog = true }
            ExcelActionChip(if (isRtl) "قالب‌ها" else "Templates", false, palette) { showTemplatesDialog = true }
            ExcelActionChip(if (isRtl) "نمایش" else "Display", false, palette) { showDisplayDialog = true }
            ExcelActionChip(if (isRtl) "+ ردیف" else "+ Row", false, palette) {
                ExcelDataTools.insertRowAt(rawMap, selectedRowNum, maxCols, maxRows)
            }
            ExcelActionChip(if (isRtl) "حذف ردیف" else "Del Row", false, palette) {
                ExcelDataTools.deleteRowAt(rawMap, selectedRowNum)
            }
            ExcelActionChip("CSV", false, palette) { exportCsv() }
        }

        // Formula Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card)
                .border(1.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ExcelAccent.copy(alpha = 0.16f)
            ) {
                Text(
                    text = selectedRef,
                    color = ExcelAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
            Text("fx", color = ExcelAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            BasicTextField(
                value = formulaDraft,
                onValueChange = {
                    formulaDraft = it
                    rawMap[selectedRef] = it
                },
                singleLine = true,
                cursorBrush = SolidColor(ExcelAccent),
                textStyle = TextStyle(color = palette.text, fontSize = 13.sp),
                modifier = Modifier
                    .weight(1f)
                    .background(palette.surface, RoundedCornerShape(6.dp))
                    .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        // Quick Filter + Mobile D-Pad/Formula Bar
        ExcelQuickFilterBar(
            query = filterQuery,
            onQueryChange = { filterQuery = it },
            palette = palette,
            isRtl = isRtl
        )

        ExcelMobileCellEditorBar(
            palette = palette,
            onAppendToken = { tok ->
                formulaDraft += tok
                rawMap[selectedRef] = formulaDraft
            },
            onMoveCell = { dc, dr -> moveCell(dc, dr) }
        )

        // Main Workspace: Cards View or Grid View
        if (displayConfig.cardsViewMode) {
            ExcelMobileCardsView(
                rawMap = rawMap,
                cols = maxCols,
                rows = maxRows,
                filterQuery = filterQuery,
                palette = palette,
                isRtl = isRtl,
                onSelectCell = { ref -> selectedRef = ref },
                modifier = Modifier.weight(1f)
            )
        } else {
            val hScroll = rememberScrollState()
            val rowNums = remember(rawMap.size, filterQuery) {
                val base = (if (displayConfig.freezeRow1) 2 else 1)..maxRows
                if (filterQuery.isBlank()) base.toList()
                else base.filter { r ->
                    (0 until maxCols).any { c ->
                        val ref = "${('A' + c)}$r"
                        ExcelFormulas.evaluate(rawMap[ref].orEmpty(), rawMap)
                            .contains(filterQuery, ignoreCase = true)
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                // Column Headers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .horizontalScroll(hScroll)
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(28.dp)
                            .border(0.5.dp, palette.border),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("", fontSize = 10.sp)
                    }
                    for (c in 0 until maxCols) {
                        val letter = ('A' + c).toString()
                        Box(
                            modifier = Modifier
                                .width(displayConfig.cellWidthDp.dp)
                                .height(28.dp)
                                .background(
                                    if (letter == selectedColLetter) ExcelAccent.copy(alpha = 0.18f)
                                    else palette.surface
                                )
                                .border(0.5.dp, palette.border),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter,
                                color = if (letter == selectedColLetter) ExcelAccent else palette.textMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Frozen Row 1
                if (displayConfig.freezeRow1) {
                    ExcelGridRow(
                        rowNum = 1,
                        maxCols = maxCols,
                        rawMap = rawMap,
                        selectedRef = selectedRef,
                        displayConfig = displayConfig,
                        condRule = condRule,
                        palette = palette,
                        hScroll = hScroll,
                        isHeaderRow = true,
                        onSelectCell = { selectedRef = it }
                    )
                }

                // Scrollable Rows
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(rowNums.size) { i ->
                        ExcelGridRow(
                            rowNum = rowNums[i],
                            maxCols = maxCols,
                            rawMap = rawMap,
                            selectedRef = selectedRef,
                            displayConfig = displayConfig,
                            condRule = condRule,
                            palette = palette,
                            hScroll = hScroll,
                            isHeaderRow = false,
                            onSelectCell = { selectedRef = it }
                        )
                    }
                }
            }
        }

        // Live Column Summary
        ExcelMobileSummaryStrip(
            colLetter = selectedColLetter,
            rawMap = rawMap,
            maxRows = maxRows,
            palette = palette
        )

        // Sheet Tabs Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            sheetNames.forEachIndexed { idx, name ->
                ExcelActionChip(name, idx == activeSheetIndex, palette) {
                    activeSheetIndex = idx
                }
            }
            ExcelActionChip("+", false, palette) {
                sheetNames.add("Sheet${sheetNames.size + 1}")
                sheetsData.add(mutableStateMapOf())
                activeSheetIndex = sheetNames.lastIndex
            }
        }
    }

    if (showChartDialog) {
        val chartData = (2..maxRows).mapNotNull { r ->
            val v = ExcelFormulas.evaluate(rawMap["$selectedColLetter$r"].orEmpty(), rawMap).toDoubleOrNull()
                ?: return@mapNotNull null
            val lbl = rawMap["A$r"]?.takeIf { it.isNotBlank() } ?: "R$r"
            lbl to v
        }
        ExcelChartDialog(
            title = if (isRtl) "نمودار ستون $selectedColLetter" else "Chart for Column $selectedColLetter",
            data = chartData,
            palette = palette,
            isRtl = isRtl,
            onDismiss = { showChartDialog = false }
        )
    }

    if (showCondDialog) {
        ConditionalFormatDialog(
            palette = palette,
            isRtl = isRtl,
            onApply = { condRule = it },
            onClear = { condRule = null },
            onDismiss = { showCondDialog = false }
        )
    }

    if (showFindDialog) {
        ExcelFindReplaceDialog(
            palette = palette,
            isRtl = isRtl,
            onReplace = { f, r ->
                val count = ExcelDataTools.findAndReplace(rawMap, f, r)
                formulaDraft = rawMap[selectedRef].orEmpty()
                Toast.makeText(
                    context,
                    if (isRtl) "$count سلول جایگزین شد" else "Replaced $count cell(s)",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showFindDialog = false }
        )
    }

    if (showDisplayDialog) {
        ExcelDisplaySettingsDialog(
            current = displayConfig,
            palette = palette,
            isRtl = isRtl,
            onApply = { displayConfig = it },
            onDismiss = { showDisplayDialog = false }
        )
    }

    if (showTemplatesDialog) {
        ExcelTemplatesDialog(
            palette = palette,
            isRtl = isRtl,
            onSelect = { tpl ->
                rawMap.clear()
                rawMap.putAll(if (isRtl) tpl.cellsFa else tpl.cellsEn)
                formulaDraft = rawMap[selectedRef].orEmpty()
            },
            onDismiss = { showTemplatesDialog = false }
        )
    }
}

@Composable
private fun ExcelGridRow(
    rowNum: Int,
    maxCols: Int,
    rawMap: Map<String, String>,
    selectedRef: String,
    displayConfig: ExcelMobileDisplayConfig,
    condRule: ConditionalRule?,
    palette: AppPalette,
    hScroll: androidx.compose.foundation.ScrollState,
    isHeaderRow: Boolean,
    onSelectCell: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(hScroll)
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(displayConfig.rowHeightDp.dp)
                .background(palette.surface)
                .border(0.5.dp, palette.border),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rowNum.toString(),
                color = palette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        for (c in 0 until maxCols) {
            val ref = "${('A' + c)}$rowNum"
            val isSelected = ref == selectedRef
            val evaluated = ExcelFormulas.evaluate(rawMap[ref].orEmpty(), rawMap)
            val condBg = if (!isHeaderRow && condRule?.matches(evaluated) == true) condRule.bgColor else Color.Transparent

            Box(
                modifier = Modifier
                    .width(displayConfig.cellWidthDp.dp)
                    .height(displayConfig.rowHeightDp.dp)
                    .background(
                        when {
                            isSelected -> ExcelAccent.copy(alpha = 0.22f)
                            condBg != Color.Transparent -> condBg
                            isHeaderRow -> palette.surface
                            else -> palette.card
                        }
                    )
                    .border(
                        width = if (isSelected) 1.5.dp else if (displayConfig.showGridlines) 0.5.dp else 0.dp,
                        color = if (isSelected) ExcelAccent else palette.border
                    )
                    .clickable { onSelectCell(ref) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = evaluated,
                    color = palette.text,
                    fontSize = displayConfig.fontSizeSp.sp,
                    fontWeight = if (isHeaderRow) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExcelActionChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) ExcelAccent.copy(alpha = if (palette.isDark) 0.34f else 0.16f) else palette.card,
        modifier = Modifier.border(
            1.dp,
            if (active) ExcelAccent else palette.border,
            RoundedCornerShape(6.dp)
        )
    ) {
        Text(
            text = label,
            color = if (active) ExcelAccent else palette.text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
