package com.office.suite.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import kotlin.math.abs

/**
 * مدل رنگ‌بندی شرطی (Conditional Formatting)
 */
data class ConditionalRule(
    val operator: String, // ">" | "<" | "="
    val threshold: Double,
    val bgColor: Color
) {
    fun matches(evaluatedValue: String): Boolean {
        val num = evaluatedValue.toDoubleOrNull() ?: return false
        return when (operator) {
            ">" -> num > threshold
            "<" -> num < threshold
            "=" -> num == threshold
            else -> false
        }
    }
}

/**
 * ابزارهای ردیف/ستون و جستجو برای شیت اکسل
 */
object ExcelDataTools {

    fun insertRowAt(
        raw: MutableMap<String, String>,
        rowIndex: Int,
        cols: Int,
        maxRows: Int
    ) {
        val snapshot = raw.toMap()
        raw.clear()
        snapshot.forEach { (key, value) ->
            val m = Regex("^([A-Z]+)(\\d+)$").find(key) ?: return@forEach
            val col = m.groupValues[1]
            val r = m.groupValues[2].toInt()
            if (r >= rowIndex && r + 1 <= maxRows) {
                raw["$col${r + 1}"] = value
            } else if (r < rowIndex) {
                raw[key] = value
            }
        }
    }

    fun deleteRowAt(
        raw: MutableMap<String, String>,
        rowIndex: Int
    ) {
        val snapshot = raw.toMap()
        raw.clear()
        snapshot.forEach { (key, value) ->
            val m = Regex("^([A-Z]+)(\\d+)$").find(key) ?: return@forEach
            val col = m.groupValues[1]
            val r = m.groupValues[2].toInt()
            if (r == rowIndex) return@forEach
            if (r > rowIndex) raw["$col${r - 1}"] = value else raw[key] = value
        }
    }

    fun findAndReplace(
        raw: MutableMap<String, String>,
        find: String,
        replace: String
    ): Int {
        if (find.isEmpty()) return 0
        var count = 0
        val keys = raw.keys.toList()
        keys.forEach { k ->
            val v = raw[k].orEmpty()
            if (v.contains(find, ignoreCase = true)) {
                raw[k] = v.replace(find, replace, ignoreCase = true)
                count++
            }
        }
        return count
    }
}

/**
 * دیالوگ رسم نمودارهای ستونی، خطی و دایره‌ای (Bar / Line / Pie)
 */
@Composable
fun ExcelChartDialog(
    title: String,
    data: List<Pair<String, Double>>,
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    var chartType by remember { mutableStateOf("bar") } // bar | line | pie
    val chartColors = listOf(
        Color(0xFF107C41),
        Color(0xFF2563EB),
        Color(0xFFD97706),
        Color(0xFFDC2626),
        Color(0xFF7C3AED),
        Color(0xFF0F766E)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(text = title, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "bar" to if (isRtl) "ستونی" else "Bar",
                        "line" to if (isRtl) "خطی" else "Line",
                        "pie" to if (isRtl) "دایره‌ای" else "Pie"
                    ).forEach { (id, label) ->
                        val active = chartType == id
                        Surface(
                            onClick = { chartType = id },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) Color(0xFF107C41).copy(alpha = 0.25f) else palette.surface,
                            modifier = Modifier.border(
                                1.dp,
                                if (active) Color(0xFF107C41) else palette.border,
                                RoundedCornerShape(6.dp)
                            )
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color(0xFF107C41) else palette.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                if (data.isEmpty()) {
                    Text(
                        text = if (isRtl) "در این ستون داده عددی وجود ندارد." else "No numeric data found in this column.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                } else {
                    val maxVal = data.maxOf { abs(it.second) }.coerceAtLeast(1.0)
                    val total = data.sumOf { abs(it.second) }.coerceAtLeast(1.0)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when (chartType) {
                            "bar" -> {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    data.take(8).forEachIndexed { idx, (label, value) ->
                                        val frac = (abs(value) / maxVal).toFloat().coerceIn(0.05f, 1f)
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Bottom,
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        ) {
                                            Text(
                                                text = if (value % 1.0 == 0.0) value.toLong().toString() else "%.1f".format(value),
                                                fontSize = 9.sp,
                                                color = palette.textMuted
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Box(
                                                modifier = Modifier
                                                    .width(22.dp)
                                                    .fillMaxHeight(frac * 0.78f)
                                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                                    .background(chartColors[idx % chartColors.size])
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = label.take(6),
                                                fontSize = 9.sp,
                                                color = palette.text,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            "line" -> {
                                val pts = data.take(10)
                                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                    if (pts.size >= 2) {
                                        val stepX = size.width / (pts.size - 1)
                                        val path = Path()
                                        pts.forEachIndexed { i, (_, v) ->
                                            val x = i * stepX
                                            val y = size.height - ((abs(v) / maxVal).toFloat() * size.height * 0.85f) - 10f
                                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                            drawCircle(
                                                color = Color(0xFF107C41),
                                                radius = 5.dp.toPx(),
                                                center = Offset(x, y)
                                            )
                                        }
                                        drawPath(
                                            path = path,
                                            color = Color(0xFF107C41),
                                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                    }
                                }
                            }

                            "pie" -> {
                                val pts = data.take(6)
                                Canvas(modifier = Modifier.size(145.dp)) {
                                    var startAngle = -90f
                                    pts.forEachIndexed { i, (_, v) ->
                                        val sweep = ((abs(v) / total) * 360.0).toFloat()
                                        drawArc(
                                            color = chartColors[i % chartColors.size],
                                            startAngle = startAngle,
                                            sweepAngle = sweep,
                                            useCenter = true,
                                            size = Size(size.width, size.height)
                                        )
                                        startAngle += sweep
                                    }
                                }
                            }
                        }
                    }

                    if (chartType == "pie") {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            data.take(6).forEachIndexed { i, (label, v) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(chartColors[i % chartColors.size], RoundedCornerShape(2.dp))
                                    )
                                    Text(
                                        text = "$label: $v (${"%.0f".format((abs(v) / total) * 100)}%)",
                                        fontSize = 11.sp,
                                        color = palette.text
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF107C41))
            ) {
                Text(if (isRtl) "بستن" else "Close")
            }
        }
    )
}

/**
 * دیالوگ رنگ‌بندی شرطی (Conditional Formatting)
 */
@Composable
fun ConditionalFormatDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (ConditionalRule) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var operator by remember { mutableStateOf(">") }
    var thresholdText by remember { mutableStateOf("100") }
    var selectedColor by remember { mutableStateOf(Color(0x4010B981)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "رنگ‌بندی شرطی سلول‌ها" else "Conditional Formatting",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(">", "<", "=").forEach { op ->
                        val active = operator == op
                        Surface(
                            onClick = { operator = op },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) Color(0xFF107C41).copy(alpha = 0.25f) else palette.surface,
                            modifier = Modifier.border(
                                1.dp,
                                if (active) Color(0xFF107C41) else palette.border,
                                RoundedCornerShape(6.dp)
                            )
                        ) {
                            Text(
                                text = op,
                                fontWeight = FontWeight.Bold,
                                color = palette.text,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it },
                    label = { Text(if (isRtl) "مقدار مقایسه" else "Value") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Color(0x4010B981), // Green
                        Color(0x40F59E0B), // Amber
                        Color(0x40EF4444), // Red
                        Color(0x403B82F6)  // Blue
                    ).forEach { c ->
                        Surface(
                            onClick = { selectedColor = c },
                            shape = RoundedCornerShape(6.dp),
                            color = c,
                            modifier = Modifier
                                .size(30.dp)
                                .border(
                                    if (selectedColor == c) 2.dp else 1.dp,
                                    if (selectedColor == c) Color.White else palette.border,
                                    RoundedCornerShape(6.dp)
                                )
                        ) {}
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = thresholdText.toDoubleOrNull() ?: return@Button
                    onApply(ConditionalRule(operator, v, selectedColor))
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF107C41))
            ) {
                Text(if (isRtl) "اعمال" else "Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = { onClear(); onDismiss() }) {
                Text(if (isRtl) "حذف قانون" else "Clear", color = palette.textMuted)
            }
        }
    )
}

/**
 * دیالوگ جستجو و جایگزینی در شیت فعال
 */
@Composable
fun ExcelFindReplaceDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onReplace: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var find by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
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
                    value = find,
                    onValueChange = { find = it },
                    label = { Text(if (isRtl) "مقدار مورد نظر" else "Find") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = replace,
                    onValueChange = { replace = it },
                    label = { Text(if (isRtl) "جایگزین شود با" else "Replace with") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (find.isNotEmpty()) onReplace(find, replace)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF107C41))
            ) {
                Text(if (isRtl) "جایگزینی همه" else "Replace All")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
            }
        }
    )
}
