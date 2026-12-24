package com.office.suite.ui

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.util.Locale

private val ExcelMobAccent = Color(0xFF107C41)

/**
 * تنظیمات نمایش بهینه‌شده برای صفحه‌نمایش گوشی
 */
data class ExcelMobileDisplayConfig(
    val density: String = "normal", // compact | normal | comfort
    val fontSizeSp: Float = 12f,
    val cellWidthDp: Int = 92,
    val freezeRow1: Boolean = true,
    val showGridlines: Boolean = true,
    val cardsViewMode: Boolean = false
) {
    val rowHeightDp: Int
        get() = when (density) {
            "compact" -> 28
            "comfort" -> 40
            else -> 34
        }
}

/**
 * مدل قالب آمادهٔ جدول اکسل
 */
data class ExcelTemplate(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val descFa: String,
    val descEn: String,
    val cellsFa: Map<String, String>,
    val cellsEn: Map<String, String>
)

object ExcelMobileTemplates {
    val all = listOf(
        ExcelTemplate(
            id = "budget",
            nameFa = "بودجه ماهانه",
            nameEn = "Monthly Budget",
            descFa = "درآمد، هزینه و مانده حساب",
            descEn = "Income, expenses & balance",
            cellsFa = mapOf(
                "A1" to "شرح", "B1" to "بودجه", "C1" to "هزینه واقعی", "D1" to "اختلاف",
                "A2" to "خوراک", "B2" to "8000", "C2" to "7200", "D2" to "=B2-C2",
                "A3" to "رفت‌وآمد", "B3" to "2000", "C3" to "2400", "D3" to "=B3-C3",
                "A4" to "قبض و اینترنت", "B4" to "1500", "C4" to "1350", "D4" to "=B4-C4",
                "A5" to "جمع کل", "B5" to "=SUM(B2:B4)", "C5" to "=SUM(C2:C4)", "D5" to "=SUM(D2:D4)"
            ),
            cellsEn = mapOf(
                "A1" to "Category", "B1" to "Budget", "C1" to "Actual", "D1" to "Diff",
                "A2" to "Groceries", "B2" to "400", "C2" to "360", "D2" to "=B2-C2",
                "A3" to "Transport", "B3" to "120", "C3" to "145", "D3" to "=B3-C3",
                "A4" to "Utilities", "B4" to "150", "C4" to "135", "D4" to "=B4-C4",
                "A5" to "Total", "B5" to "=SUM(B2:B4)", "C5" to "=SUM(C2:C4)", "D5" to "=SUM(D2:D4)"
            )
        ),
        ExcelTemplate(
            id = "invoice",
            nameFa = "فاکتور فروش",
            nameEn = "Sales Invoice",
            descFa = "تعداد، قیمت واحد و جمع کل",
            descEn = "Qty, unit price & total",
            cellsFa = mapOf(
                "A1" to "کالا / خدمت", "B1" to "تعداد", "C1" to "قیمت واحد", "D1" to "مبلغ کل",
                "A2" to "محصول اول", "B2" to "2", "C2" to "450", "D2" to "=B2*C2",
                "A3" to "محصول دوم", "B3" to "5", "C3" to "120", "D3" to "=B3*C3",
                "A4" to "پشتیبانی", "B4" to "1", "C4" to "300", "D4" to "=B4*C4",
                "A5" to "جمع نهایی", "D5" to "=SUM(D2:D4)"
            ),
            cellsEn = mapOf(
                "A1" to "Item", "B1" to "Qty", "C1" to "Unit Price", "D1" to "Total",
                "A2" to "Product A", "B2" to "2", "C2" to "450", "D2" to "=B2*C2",
                "A3" to "Product B", "B3" to "5", "C3" to "120", "D3" to "=B3*C3",
                "A4" to "Support", "B4" to "1", "C4" to "300", "D4" to "=B4*C4",
                "A5" to "Grand Total", "D5" to "=SUM(D2:D4)"
            )
        ),
        ExcelTemplate(
            id = "grades",
            nameFa = "لیست نمرات",
            nameEn = "Grade Sheet",
            descFa = "میانگین و وضعیت قبولی",
            descEn = "Average & pass/fail status",
            cellsFa = mapOf(
                "A1" to "نام دانشجو", "B1" to "میان‌ترم", "C1" to "پایان‌ترم", "D1" to "میانگین", "E1" to "وضعیت",
                "A2" to "علی", "B2" to "17", "C2" to "19", "D2" to "=AVERAGE(B2:C2)", "E2" to "=IF(D2>=10,\"قبول\",\"مردود\")",
                "A3" to "سارا", "B3" to "15", "C3" to "16", "D3" to "=AVERAGE(B3:C3)", "E3" to "=IF(D3>=10,\"قبول\",\"مردود\")",
                "A4" to "رضا", "B4" to "9", "C4" to "8", "D4" to "=AVERAGE(B4:C4)", "E4" to "=IF(D4>=10,\"قبول\",\"مردود\")"
            ),
            cellsEn = mapOf(
                "A1" to "Student", "B1" to "Midterm", "C1" to "Final", "D1" to "Average", "E1" to "Status",
                "A2" to "Ali", "B2" to "85", "C2" to "92", "D2" to "=AVERAGE(B2:C2)", "E2" to "=IF(D2>=60,\"Pass\",\"Fail\")",
                "A3" to "Sara", "B3" to "78", "C3" to "84", "D3" to "=AVERAGE(B3:C3)", "E3" to "=IF(D3>=60,\"Pass\",\"Fail\")",
                "A4" to "Reza", "B4" to "52", "C4" to "58", "D4" to "=AVERAGE(B4:C4)", "E4" to "=IF(D4>=60,\"Pass\",\"Fail\")"
            )
        ),
        ExcelTemplate(
            id = "inventory",
            nameFa = "انبارداری",
            nameEn = "Inventory",
            descFa = "موجودی، حداقل مجاز و هشدار",
            descEn = "Stock count & reorder alert",
            cellsFa = mapOf(
                "A1" to "نام کالا", "B1" to "موجودی", "C1" to "حد سفارش", "D1" to "وضعیت",
                "A2" to "کابل USB", "B2" to "4", "C2" to "10", "D2" to "=IF(B2<C2,\"سفارش\",\"کافی\")",
                "A3" to "ماوس", "B3" to "25", "C3" to "10", "D3" to "=IF(B3<C3,\"سفارش\",\"کافی\")",
                "A4" to "کیبورد", "B4" to "8", "C4" to "10", "D4" to "=IF(B4<C4,\"سفارش\",\"کافی\")"
            ),
            cellsEn = mapOf(
                "A1" to "Item", "B1" to "Stock", "C1" to "Min", "D1" to "Status",
                "A2" to "USB Cable", "B2" to "4", "C2" to "10", "D2" to "=IF(B2<C2,\"Reorder\",\"OK\")",
                "A3" to "Mouse", "B3" to "25", "C3" to "10", "D3" to "=IF(B3<C3,\"Reorder\",\"OK\")",
                "A4" to "Keyboard", "B4" to "8", "C4" to "10", "D4" to "=IF(B4<C4,\"Reorder\",\"OK\")"
            )
        )
    )
}

/**
 * 1) نوار فیلتر سریع ردیف‌ها (مناسب جستجو روی صفحه کوچک)
 */
@Composable
fun ExcelQuickFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    palette: AppPalette,
    isRtl: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .border(1.dp, palette.border)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            Icons.Default.Search,
            contentDescription = null,
            tint = ExcelMobAccent,
            modifier = Modifier.size(16.dp)
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            cursorBrush = SolidColor(ExcelMobAccent),
            textStyle = TextStyle(color = palette.text, fontSize = 12.5.sp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text(
                        text = if (isRtl) "فیلتر سریع ردیف‌ها..." else "Quick filter rows...",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                }
                inner()
            },
            modifier = Modifier.weight(1f)
        )
        if (query.isNotEmpty()) {
            Text(
                text = "✕",
                color = palette.textMuted,
                fontSize = 13.sp,
                modifier = Modifier
                    .clickable { onQueryChange("") }
                    .padding(horizontal = 4.dp)
            )
        }
    }
}

/**
 * 2) نمای کارتی ردیف‌ها (Cards View) — بسیار خوانا روی گوشی
 */
@Composable
fun ExcelMobileCardsView(
    rawMap: Map<String, String>,
    cols: Int,
    rows: Int,
    filterQuery: String,
    palette: AppPalette,
    isRtl: Boolean,
    onSelectCell: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val headers = remember(rawMap, cols) {
        (0 until cols).map { c ->
            val colChar = ('A' + c).toString()
            rawMap["${colChar}1"]?.takeIf { it.isNotBlank() } ?: colChar
        }
    }

    val visibleRows = remember(rawMap, cols, rows, filterQuery) {
        (2..rows).mapNotNull { r ->
            val entries = (0 until cols).mapNotNull { c ->
                val ref = "${('A' + c)}$r"
                val raw = rawMap[ref].orEmpty()
                if (raw.isBlank()) null
                else Triple(ref, headers[c], ExcelFormulas.evaluate(raw, rawMap))
            }
            if (entries.isEmpty()) return@mapNotNull null
            if (filterQuery.isNotBlank() &&
                entries.none { it.third.contains(filterQuery, ignoreCase = true) }
            ) return@mapNotNull null
            r to entries
        }
    }

    if (visibleRows.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isRtl) "ردیفی برای نمایش وجود ندارد." else "No rows to display.",
                color = palette.textMuted,
                fontSize = 13.sp
            )
        }
    } else {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .background(palette.bg)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(visibleRows, key = { it.first }) { (rowNum, fields) ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = fields.firstOrNull()?.third ?: (if (isRtl) "ردیف $rowNum" else "Row $rowNum"),
                            color = palette.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ExcelMobAccent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "#$rowNum",
                                color = ExcelMobAccent,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = palette.border)

                    fields.forEach { (ref, header, value) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSelectCell(ref) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$header ($ref)",
                                color = palette.textMuted,
                                fontSize = 12.sp
                            )
                            Text(
                                text = value,
                                color = palette.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3) نوار آمار زنده ستون فعال (فشرده و مناسب موبایل)
 */
@Composable
fun ExcelMobileSummaryStrip(
    colLetter: String,
    rawMap: Map<String, String>,
    maxRows: Int,
    palette: AppPalette
) {
    val nums = remember(colLetter, rawMap, maxRows) {
        (1..maxRows).mapNotNull { r ->
            ExcelFormulas.evaluate(rawMap["$colLetter$r"].orEmpty(), rawMap).toDoubleOrNull()
        }
    }
    if (nums.isEmpty()) return

    val items = listOf(
        "Sum" to formatStat(nums.sum()),
        "Avg" to formatStat(nums.average()),
        "Min" to formatStat(nums.minOrNull() ?: 0.0),
        "Max" to formatStat(nums.maxOrNull() ?: 0.0),
        "Count" to nums.size.toString()
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .border(1.dp, palette.border)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$colLetter:",
            color = ExcelMobAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
        items.forEach { (label, value) ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("$label=", color = palette.textMuted, fontSize = 11.sp)
                Text(value, color = palette.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun formatStat(v: Double): String {
    return if (v % 1.0 == 0.0) v.toLong().toString()
    else String.format(Locale.US, "%.2f", v)
}

/**
 * 4) نوار کمکی فرمول و جهت‌یابی لمسی برای گوشی (Formula Quick Chips + D-Pad)
 */
@Composable
fun ExcelMobileCellEditorBar(
    palette: AppPalette,
    onAppendToken: (String) -> Unit,
    onMoveCell: (dCol: Int, dRow: Int) -> Unit
) {
    val tokens = listOf("=", "SUM(", "AVERAGE(", "IF(", "COUNT(", ":", "+", "-", "*", "/", "(", ")")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.card)
            .border(1.dp, palette.border)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Directional quick buttons
        listOf(
            "←" to (-1 to 0),
            "↑" to (0 to -1),
            "↓" to (0 to 1),
            "→" to (1 to 0)
        ).forEach { (arrow, delta) ->
            Surface(
                onClick = { onMoveCell(delta.first, delta.second) },
                shape = RoundedCornerShape(6.dp),
                color = ExcelMobAccent.copy(alpha = if (palette.isDark) 0.25f else 0.12f),
                modifier = Modifier.border(1.dp, ExcelMobAccent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            ) {
                Text(
                    text = arrow,
                    color = ExcelMobAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        VerticalDivider(modifier = Modifier.height(20.dp), color = palette.border)

        tokens.forEach { token ->
            Surface(
                onClick = { onAppendToken(token) },
                shape = RoundedCornerShape(6.dp),
                color = palette.surface,
                modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(6.dp))
            ) {
                Text(
                    text = token,
                    color = palette.text,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * 5) دیالوگ تنظیمات نمایش اکسل در گوشی
 */
@Composable
fun ExcelDisplaySettingsDialog(
    current: ExcelMobileDisplayConfig,
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (ExcelMobileDisplayConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var config by remember { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "تنظیمات نمایش در گوشی" else "Mobile Display Settings",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isRtl) "تراکم ردیف‌ها:" else "Row Density:", color = palette.textMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "compact" to if (isRtl) "فشرده" else "Compact",
                        "normal" to if (isRtl) "عادی" else "Normal",
                        "comfort" to if (isRtl) "بزرگ" else "Comfort"
                    ).forEach { (id, label) ->
                        val active = config.density == id
                        Surface(
                            onClick = { config = config.copy(density = id) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) ExcelMobAccent.copy(alpha = 0.25f) else palette.surface,
                            modifier = Modifier.border(
                                1.dp,
                                if (active) ExcelMobAccent else palette.border,
                                RoundedCornerShape(6.dp)
                            )
                        ) {
                            Text(
                                text = label,
                                color = if (active) ExcelMobAccent else palette.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Text(
                    text = (if (isRtl) "اندازه فونت: " else "Font Size: ") + "${config.fontSizeSp.toInt()}sp",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = config.fontSizeSp,
                    onValueChange = { config = config.copy(fontSizeSp = it) },
                    valueRange = 10f..18f,
                    colors = SliderDefaults.colors(thumbColor = ExcelMobAccent, activeTrackColor = ExcelMobAccent)
                )

                Text(
                    text = (if (isRtl) "عرض ستون‌ها: " else "Column Width: ") + "${config.cellWidthDp}dp",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = config.cellWidthDp.toFloat(),
                    onValueChange = { config = config.copy(cellWidthDp = it.toInt()) },
                    valueRange = 68f..150f,
                    colors = SliderDefaults.colors(thumbColor = ExcelMobAccent, activeTrackColor = ExcelMobAccent)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = config.cardsViewMode,
                        onCheckedChange = { config = config.copy(cardsViewMode = it) },
                        colors = CheckboxDefaults.colors(checkedColor = ExcelMobAccent)
                    )
                    Text(if (isRtl) "نمای کارتی (خوانا روی گوشی)" else "Cards View (Mobile friendly)", color = palette.text, fontSize = 12.5.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = config.freezeRow1,
                        onCheckedChange = { config = config.copy(freezeRow1 = it) },
                        colors = CheckboxDefaults.colors(checkedColor = ExcelMobAccent)
                    )
                    Text(if (isRtl) "ثابت نگه‌داشتن ردیف اول" else "Freeze row 1", color = palette.text, fontSize = 12.5.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = config.showGridlines,
                        onCheckedChange = { config = config.copy(showGridlines = it) },
                        colors = CheckboxDefaults.colors(checkedColor = ExcelMobAccent)
                    )
                    Text(if (isRtl) "نمایش خطوط شبکه" else "Show gridlines", color = palette.text, fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(config); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = ExcelMobAccent)
            ) {
                Text(if (isRtl) "اعمال" else "Apply")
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
 * 6) دیالوگ قالب‌های آماده اکسل
 */
@Composable
fun ExcelTemplatesDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onSelect: (ExcelTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "قالب‌های آماده اکسل" else "Excel Templates",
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
                modifier = Modifier.height(220.dp)
            ) {
                items(ExcelMobileTemplates.all) { tpl ->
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
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(ExcelMobAccent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("X", color = ExcelMobAccent, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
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
                            text = if (isRtl) tpl.descFa else tpl.descEn,
                            color = palette.textMuted,
                            fontSize = 10.sp,
                            maxLines = 2,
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
