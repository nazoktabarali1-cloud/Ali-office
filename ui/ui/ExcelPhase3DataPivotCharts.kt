package com.office.suite.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.util.Locale

private val ExcelAccent = Color(0xFF107C41)

/**
 * انواع نمودارهای اکسل (فاز ۳)
 */
enum class ExcelChartType(val labelFa: String, val labelEn: String) {
    BAR("ستونی", "Bar"),
    LINE("خطی", "Line"),
    PIE("دایره‌ای", "Pie"),
    SCATTER("پراکندگی", "Scatter")
}

/**
 * مدل یک سطر خلاصه‌شده در جدول محوری (Pivot Table)
 */
data class PivotRowResult(
    val key: String,
    val count: Int,
    val sum: Double,
    val avg: Double,
    val min: Double,
    val max: Double
)

/**
 * موتور تحلیل و مدیریت داده اکسل (فاز ۳)
 */
object ExcelPhase3Engine {

    /**
     * مرتب‌سازی صعودی یا نزولی یک ستون در محدوده سطرهای دارای داده
     */
    fun sortColumn(
        cells: MutableMap<String, String>,
        colLetter: String,
        ascending: Boolean,
        startRow: Int = 2,
        endRow: Int = 50
    ) {
        val col = colLetter.uppercase(Locale.US)
        val values = (startRow..endRow)
            .mapNotNull { r -> cells["$col$r"]?.takeIf { it.isNotBlank() } }
        val sorted = if (ascending) {
            values.sortedWith(compareBy<String> { it.toDoubleOrNull() ?: Double.MAX_VALUE }.thenBy { it })
        } else {
            values.sortedWith(compareByDescending<String> { it.toDoubleOrNull() ?: Double.MIN_VALUE }.thenByDescending { it })
        }
        for (r in startRow..endRow) cells.remove("$col$r")
        sorted.forEachIndexed { idx, v -> cells["$col${startRow + idx}"] = v }
    }

    /**
     * حذف مقادیر تکراری از یک ستون (Remove Duplicates)
     */
    fun removeDuplicates(
        cells: MutableMap<String, String>,
        colLetter: String,
        startRow: Int = 1,
        endRow: Int = 100
    ): Int {
        val col = colLetter.uppercase(Locale.US)
        val seen = linkedSetOf<String>()
        var removed = 0
        for (r in startRow..endRow) {
            val v = cells["$col$r"] ?: continue
            if (v.isBlank()) continue
            if (!seen.add(v.trim())) removed++
        }
        for (r in startRow..endRow) cells.remove("$col$r")
        seen.forEachIndexed { idx, v -> cells["$col${startRow + idx}"] = v }
        return removed
    }

    /**
     * استخراج مقادیر یکتای یک ستون
     */
    fun uniqueValues(
        cells: Map<String, String>,
        colLetter: String,
        startRow: Int = 2,
        endRow: Int = 100
    ): List<String> {
        val col = colLetter.uppercase(Locale.US)
        return (startRow..endRow)
            .mapNotNull { r -> cells["$col$r"]?.trim()?.takeIf { it.isNotBlank() } }
            .distinct()
    }

    /**
     * تقسیم متن یک ستون به ستون‌های مجاور (Text to Columns)
     */
    fun textToColumns(
        cells: MutableMap<String, String>,
        sourceCol: String,
        delimiter: String = ",",
        startRow: Int = 1,
        endRow: Int = 50
    ) {
        val srcIdx = sourceCol.uppercase(Locale.US).first().code - 'A'.code
        for (r in startRow..endRow) {
            val key = "${('A' + srcIdx)}$r"
            val raw = cells[key] ?: continue
            if (!raw.contains(delimiter)) continue
            val parts = raw.split(delimiter).map { it.trim() }
            parts.forEachIndexed { offset, part ->
                val targetCol = ('A' + (srcIdx + offset))
                if (targetCol <= 'Z') cells["$targetCol$r"] = part
            }
        }
    }

    /**
     * جستجو و جایگزینی در تمام سلول‌های شیت
     */
    fun findAndReplace(
        cells: MutableMap<String, String>,
        findText: String,
        replaceText: String
    ): Int {
        if (findText.isEmpty()) return 0
        var count = 0
        cells.keys.toList().forEach { k ->
            val old = cells[k].orEmpty()
            if (old.contains(findText, ignoreCase = true)) {
                cells[k] = old.replace(findText, replaceText, ignoreCase = true)
                count++
            }
        }
        return count
    }

    /**
     * ساخت جدول محوری (Pivot Table) روی دو ستون: کلید دسته‌بندی + مقدار عددی
     */
    fun buildPivotTable(
        cells: Map<String, String>,
        groupCol: String,
        valueCol: String,
        startRow: Int = 2,
        endRow: Int = 100
    ): List<PivotRowResult> {
        val gCol = groupCol.uppercase(Locale.US)
        val vCol = valueCol.uppercase(Locale.US)
        val groups = linkedMapOf<String, MutableList<Double>>()

        for (r in startRow..endRow) {
            val key = cells["$gCol$r"]?.trim().orEmpty()
            if (key.isEmpty()) continue
            val num = cells["$vCol$r"]?.toDoubleOrNull() ?: 0.0
            groups.getOrPut(key) { mutableListOf() }.add(num)
        }

        return groups.map { (k, vals) ->
            val sum = vals.sum()
            PivotRowResult(
                key = k,
                count = vals.size,
                sum = sum,
                avg = if (vals.isNotEmpty()) sum / vals.size else 0.0,
                min = vals.minOrNull() ?: 0.0,
                max = vals.maxOrNull() ?: 0.0
            )
        }
    }
}

/**
 * 1) دیالوگ مدیریت داده: Sort، حذف تکراری‌ها، تقسیم متن و Find/Replace
 */
@Composable
fun ExcelDataToolsDialog(
    cells: MutableMap<String, String>,
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    var col by remember { mutableStateOf("A") }
    var delim by remember { mutableStateOf(",") }
    var findTxt by remember { mutableStateOf("") }
    var replaceTxt by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "مدیریت و پاک‌سازی داده" else "Data Tools",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = col,
                    onValueChange = { col = it.take(1).uppercase(Locale.US) },
                    label = { Text(if (isRtl) "ستون هدف (مثل A)" else "Target Column (e.g. A)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            ExcelPhase3Engine.sortColumn(cells, col, true)
                            status = if (isRtl) "ستون $col صعودی مرتب شد." else "Sorted $col ascending."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExcelAccent),
                        modifier = Modifier.weight(1f)
                    ) { Text(if (isRtl) "مرتب صعودی" else "Sort A→Z", fontSize = 11.sp) }

                    OutlinedButton(
                        onClick = {
                            ExcelPhase3Engine.sortColumn(cells, col, false)
                            status = if (isRtl) "ستون $col نزولی مرتب شد." else "Sorted $col descending."
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (isRtl) "مرتب نزولی" else "Sort Z→A", fontSize = 11.sp, color = palette.text) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            val removed = ExcelPhase3Engine.removeDuplicates(cells, col)
                            status = if (isRtl) "$removed مورد تکراری حذف شد." else "Removed $removed duplicates."
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (isRtl) "حذف تکراری‌ها" else "Deduplicate", fontSize = 11.sp, color = palette.text) }

                    OutlinedButton(
                        onClick = {
                            ExcelPhase3Engine.textToColumns(cells, col, delim)
                            status = if (isRtl) "ستون $col تقسیم شد." else "Split column $col."
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (isRtl) "تقسیم به ستون" else "Text→Cols", fontSize = 11.sp, color = palette.text) }
                }

                HorizontalDivider(color = palette.border)

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = findTxt,
                        onValueChange = { findTxt = it },
                        label = { Text(if (isRtl) "جستجو" else "Find") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = replaceTxt,
                        onValueChange = { replaceTxt = it },
                        label = { Text(if (isRtl) "جایگزینی" else "Replace") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        val n = ExcelPhase3Engine.findAndReplace(cells, findTxt, replaceTxt)
                        status = if (isRtl) "$n سلول جایگزین شد." else "Replaced $n cells."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExcelAccent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isRtl) "جایگزینی همه" else "Replace All") }

                if (status.isNotBlank()) {
                    Text(status, color = ExcelAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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
 * 2) دیالوگ جدول محوری (Pivot Table)
 */
@Composable
fun ExcelPivotTableDialog(
    cells: Map<String, String>,
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    var groupCol by remember { mutableStateOf("A") }
    var valueCol by remember { mutableStateOf("B") }
    val rows = remember(groupCol, valueCol, cells.size) {
        ExcelPhase3Engine.buildPivotTable(cells, groupCol, valueCol)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "جدول محوری (Pivot Table)" else "Pivot Table",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = groupCol,
                        onValueChange = { groupCol = it.take(1).uppercase(Locale.US) },
                        label = { Text(if (isRtl) "ستون دسته" else "Group Col") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = valueCol,
                        onValueChange = { valueCol = it.take(1).uppercase(Locale.US) },
                        label = { Text(if (isRtl) "ستون عدد" else "Value Col") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rows.isEmpty()) {
                    Text(
                        text = if (isRtl) "داده‌ای برای تحلیل یافت نشد." else "No data found.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(rows) { r ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = palette.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${r.key} (${r.count})", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = String.format(Locale.US, "Σ %.1f  |  μ %.1f", r.sum, r.avg),
                                        color = ExcelAccent,
                                        fontSize = 11.5.sp
                                    )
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

/**
 * 3) دیالوگ نمودارهای ستونی، خطی، دایره‌ای و پراکندگی (Charts)
 */
@Composable
fun ExcelChartsDialog(
    cells: Map<String, String>,
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    var chartType by remember { mutableStateOf(ExcelChartType.BAR) }
    var valueCol by remember { mutableStateOf("B") }
    var title by remember { mutableStateOf(if (isRtl) "نمودار داده‌ها" else "Data Chart") }

    val values = remember(valueCol, cells.size) {
        (1..30)
            .mapNotNull { r -> cells["${valueCol.uppercase(Locale.US)}$r"]?.toFloatOrNull() }
            .ifEmpty { listOf(25f, 60f, 45f, 80f, 55f) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "نمودارهای حرفه‌ای" else "Excel Charts",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isRtl) "عنوان نمودار" else "Chart Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExcelChartType.entries.forEach { t ->
                        FilterChip(
                            selected = chartType == t,
                            onClick = { chartType = t },
                            label = { Text(if (isRtl) t.labelFa else t.labelEn, fontSize = 11.sp) }
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .padding(14.dp)
                ) {
                    val maxV = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
                    val pieColors = listOf(
                        Color(0xFF107C41), Color(0xFF2563EB), Color(0xFFF59E0B),
                        Color(0xFFEF4444), Color(0xFF8B5CF6), Color(0xFF14B8A6)
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        when (chartType) {
                            ExcelChartType.BAR -> {
                                val slotW = size.width / values.size
                                values.forEachIndexed { i, v ->
                                    val bh = (v / maxV) * size.height * 0.9f
                                    drawRect(
                                        color = ExcelAccent,
                                        topLeft = Offset(i * slotW + slotW * 0.18f, size.height - bh),
                                        size = Size(slotW * 0.64f, bh)
                                    )
                                }
                            }
                            ExcelChartType.LINE -> {
                                val stepX = if (values.size > 1) size.width / (values.size - 1) else size.width
                                val path = Path()
                                values.forEachIndexed { i, v ->
                                    val x = i * stepX
                                    val y = size.height - (v / maxV) * size.height * 0.85f
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    drawCircle(color = ExcelAccent, radius = 5f, center = Offset(x, y))
                                }
                                drawPath(path = path, color = ExcelAccent, style = Stroke(width = 4f))
                            }
                            ExcelChartType.PIE -> {
                                val total = values.sum().coerceAtLeast(1f)
                                val d = minOf(size.width, size.height) * 0.9f
                                val tl = Offset((size.width - d) / 2f, (size.height - d) / 2f)
                                var start = 0f
                                values.forEachIndexed { i, v ->
                                    val sweep = (v / total) * 360f
                                    drawArc(
                                        color = pieColors[i % pieColors.size],
                                        startAngle = start,
                                        sweepAngle = sweep,
                                        useCenter = true,
                                        topLeft = tl,
                                        size = Size(d, d)
                                    )
                                    start += sweep
                                }
                            }
                            ExcelChartType.SCATTER -> {
                                val stepX = if (values.size > 1) size.width / (values.size - 1) else size.width
                                values.forEachIndexed { i, v ->
                                    val x = i * stepX
                                    val y = size.height - (v / maxV) * size.height * 0.85f
                                    drawCircle(color = Color(0xFF3B82F6), radius = 8f, center = Offset(x, y))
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
