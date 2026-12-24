package com.office.suite.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

private val ExcelPhase4Accent = Color(0xFF107C41)

/**
 * قالب آماده یا سفارشی اکسل
 */
data class ExcelTemplateItem(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val category: String, // invoice | budget | list | custom
    val cells: Map<String, String>
)

/**
 * تنظیمات امنیتی Workbook اکسل
 */
data class ExcelSecurityConfig(
    val passwordHash: String = "",
    val readOnlyLock: Boolean = false,
    val hideFormulas: Boolean = false,
    val signerName: String = ""
) {
    val hasPassword: Boolean get() = passwordHash.isNotBlank()
}

/**
 * تنظیمات چاپ صفحه‌گسترده
 */
data class ExcelPrintOptions(
    val landscape: Boolean = true,
    val maxCols: Int = 6,
    val maxRows: Int = 20,
    val showGridlines: Boolean = true
)

/**
 * موتور قالب‌ها، امنیت و چاپ اکسل (فاز ۴)
 */
object ExcelPhase4Engine {

    private const val TEMPLATES_DIR = "excel_custom_templates"

    fun builtInTemplates(isRtl: Boolean): List<ExcelTemplateItem> = listOf(
        ExcelTemplateItem(
            id = "invoice",
            nameFa = "فاکتور فروش",
            nameEn = "Sales Invoice",
            category = "invoice",
            cells = mapOf(
                "A1" to if (isRtl) "شرح کالا" else "Item",
                "B1" to if (isRtl) "تعداد" else "Qty",
                "C1" to if (isRtl) "قیمت واحد" else "Unit Price",
                "D1" to if (isRtl) "جمع" else "Total",
                "A2" to if (isRtl) "کالای شماره ۱" else "Product 1",
                "B2" to "2",
                "C2" to "150000",
                "D2" to "=B2*C2",
                "A3" to if (isRtl) "کالای شماره ۲" else "Product 2",
                "B3" to "1",
                "C3" to "320000",
                "D3" to "=B3*C3",
                "A4" to if (isRtl) "جمع کل" else "Grand Total",
                "D4" to "=SUM(D2:D3)"
            )
        ),
        ExcelTemplateItem(
            id = "budget",
            nameFa = "بودجه ماهانه",
            nameEn = "Monthly Budget",
            category = "budget",
            cells = mapOf(
                "A1" to if (isRtl) "دسته‌بندی" else "Category",
                "B1" to if (isRtl) "بودجه" else "Planned",
                "C1" to if (isRtl) "هزینه واقعی" else "Actual",
                "D1" to if (isRtl) "اختلاف" else "Diff",
                "A2" to if (isRtl) "مسکن" else "Housing",
                "B2" to "5000",
                "C2" to "5000",
                "D2" to "=B2-C2",
                "A3" to if (isRtl) "خوراک" else "Food",
                "B3" to "2000",
                "C3" to "1850",
                "D3" to "=B3-C3",
                "A4" to if (isRtl) "حمل‌ونقل" else "Transport",
                "B4" to "800",
                "C4" to "920",
                "D4" to "=B4-C4",
                "A5" to if (isRtl) "مجموع" else "Total",
                "B5" to "=SUM(B2:B4)",
                "C5" to "=SUM(C2:C4)",
                "D5" to "=SUM(D2:D4)"
            )
        ),
        ExcelTemplateItem(
            id = "task_list",
            nameFa = "لیست کارها / پروژه",
            nameEn = "Task Tracker",
            category = "list",
            cells = mapOf(
                "A1" to if (isRtl) "عنوان کار" else "Task",
                "B1" to if (isRtl) "مسئول" else "Owner",
                "C1" to if (isRtl) "وضعیت" else "Status",
                "D1" to if (isRtl) "درصد پیشرفت" else "Progress",
                "A2" to if (isRtl) "طراحی رابط کاربری" else "UI Design",
                "B2" to if (isRtl) "علی" else "Ali",
                "C2" to if (isRtl) "انجام شد" else "Done",
                "D2" to "100%",
                "A3" to if (isRtl) "تست نهایی" else "QA Testing",
                "B3" to if (isRtl) "تیم فنی" else "Dev Team",
                "C3" to if (isRtl) "در حال انجام" else "In Progress",
                "D3" to "65%"
            )
        )
    )

    fun saveCustomTemplate(
        context: Context,
        name: String,
        cells: Map<String, String>,
        isRtl: Boolean
    ) {
        val dir = File(context.filesDir, TEMPLATES_DIR).apply { mkdirs() }
        val id = "custom_${System.currentTimeMillis()}"
        val cObj = JSONObject().apply {
            cells.forEach { (k, v) -> put(k, v) }
        }
        val root = JSONObject().apply {
            put("id", id)
            put("name", name.ifBlank { if (isRtl) "قالب سفارشی" else "Custom Template" })
            put("cells", cObj)
        }
        File(dir, "$id.json").writeText(root.toString())
        Toast.makeText(
            context,
            if (isRtl) "قالب ذخیره شد: $name" else "Template saved: $name",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun loadCustomTemplates(context: Context): List<ExcelTemplateItem> {
        val dir = File(context.filesDir, TEMPLATES_DIR)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.name }
            ?.mapNotNull { file ->
                runCatching {
                    val o = JSONObject(file.readText())
                    val cObj = o.optJSONObject("cells") ?: JSONObject()
                    val map = mutableMapOf<String, String>()
                    cObj.keys().forEach { k -> map[k] = cObj.optString(k) }
                    val n = o.optString("name", "Custom")
                    ExcelTemplateItem(
                        id = o.optString("id", file.nameWithoutExtension),
                        nameFa = n,
                        nameEn = n,
                        category = "custom",
                        cells = map
                    )
                }.getOrNull()
            } ?: emptyList()
    }

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * چاپ صفحه‌گسترده با تنظیم جهت صفحه، خطوط شبکه و محدوده سطر/ستون
     */
    fun printSheet(
        context: Context,
        title: String,
        cells: Map<String, String>,
        options: ExcelPrintOptions
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: android.os.Bundle?
            ) {
                val info = PrintDocumentInfo.Builder(title.ifBlank { "Spreadsheet" })
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    val doc = PdfDocument()
                    val pageW = if (options.landscape) 842 else 595
                    val pageH = if (options.landscape) 595 else 842
                    val info = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
                    val page = doc.startPage(info)
                    val canvas: Canvas = page.canvas
                    canvas.drawColor(android.graphics.Color.WHITE)

                    val margin = 28f
                    val cols = options.maxCols.coerceIn(1, 12)
                    val rows = options.maxRows.coerceIn(1, 40)
                    val cellW = (pageW - margin * 2) / cols
                    val cellH = ((pageH - margin * 2 - 24f) / rows).coerceIn(18f, 32f)

                    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.BLACK
                        textSize = 13f
                        isFakeBoldText = true
                    }
                    canvas.drawText(title, margin, margin - 6f, headerPaint)

                    val linePaint = Paint().apply {
                        color = android.graphics.Color.LTGRAY
                        strokeWidth = 0.8f
                        style = Paint.Style.STROKE
                    }
                    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.DKGRAY
                        textSize = 10f
                    }

                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val left = margin + c * cellW
                            val top = margin + 8f + r * cellH
                            if (options.showGridlines) {
                                canvas.drawRect(left, top, left + cellW, top + cellH, linePaint)
                            }
                            val key = "${('A' + c)}${r + 1}"
                            val raw = cells[key].orEmpty()
                            if (raw.isNotEmpty()) {
                                val shown = if (raw.startsWith("=")) {
                                    ExcelPhase2Engine.evaluateAdvanced(raw, cells)
                                } else raw
                                canvas.drawText(shown.take(18), left + 4f, top + cellH * 0.68f, textPaint)
                            }
                        }
                    }

                    doc.finishPage(page)
                    FileOutputStream(destination?.fileDescriptor).use { doc.writeTo(it) }
                    doc.close()
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(
                if (options.landscape) PrintAttributes.MediaSize.ISO_A4.asLandscape()
                else PrintAttributes.MediaSize.ISO_A4.asPortrait()
            )
            .build()
        printManager.print("AliOffice-Excel-$title", adapter, attrs)
    }
}

/**
 * 1) دیالوگ قالب‌های آماده (فاکتور، بودجه، لیست) و ذخیره قالب سفارشی
 */
@Composable
fun ExcelTemplatesDialog(
    currentCells: Map<String, String>,
    palette: AppPalette,
    isRtl: Boolean,
    onApplyTemplate: (ExcelTemplateItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var nameInput by remember { mutableStateOf("") }
    var customList by remember { mutableStateOf(ExcelPhase4Engine.loadCustomTemplates(context)) }
    val allTemplates = remember(customList, isRtl) {
        customList + ExcelPhase4Engine.builtInTemplates(isRtl)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "قالب‌های اکسل" else "Excel Templates",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(if (isRtl) "نام قالب جدید..." else "New template name...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            ExcelPhase4Engine.saveCustomTemplate(context, nameInput.trim(), currentCells, isRtl)
                            nameInput = ""
                            customList = ExcelPhase4Engine.loadCustomTemplates(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExcelPhase4Accent)
                    ) { Text(if (isRtl) "ذخیره" else "Save") }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 250.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(allTemplates) { tpl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                .clickable { onApplyTemplate(tpl); onDismiss() }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isRtl) tpl.nameFa else tpl.nameEn,
                                    color = palette.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${tpl.cells.size} " + (if (isRtl) "سلول" else "cells") + " • ${tpl.category}",
                                    color = palette.textMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Text(if (isRtl) "اعمال" else "Use", color = ExcelPhase4Accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
        }
    )
}

/**
 * 2) دیالوگ امنیت اکسل: رمز، قفل ویرایش، پنهان‌کردن فرمول‌ها و امضای دیجیتال
 */
@Composable
fun ExcelSecurityDialog(
    current: ExcelSecurityConfig,
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (ExcelSecurityConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var pwd by remember { mutableStateOf("") }
    var readOnly by remember { mutableStateOf(current.readOnlyLock) }
    var hideFormulas by remember { mutableStateOf(current.hideFormulas) }
    var signer by remember { mutableStateOf(current.signerName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "امنیت و محافظت اکسل" else "Workbook Security",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = {
                        Text(
                            if (current.hasPassword) {
                                if (isRtl) "رمز جدید (خالی = بدون تغییر)" else "New password (blank = keep)"
                            } else {
                                if (isRtl) "رمز عبور محافظت" else "Set password"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = signer,
                    onValueChange = { signer = it },
                    label = { Text(if (isRtl) "نام امضاکننده دیجیتال" else "Digital signature name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "قفل در برابر ویرایش" else "Read-only Lock", color = palette.text, fontSize = 12.5.sp)
                    Switch(checked = readOnly, onCheckedChange = { readOnly = it }, colors = SwitchDefaults.colors(checkedTrackColor = ExcelPhase4Accent))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "پنهان‌کردن فرمول‌ها" else "Hide Formulas", color = palette.text, fontSize = 12.5.sp)
                    Switch(checked = hideFormulas, onCheckedChange = { hideFormulas = it }, colors = SwitchDefaults.colors(checkedTrackColor = ExcelPhase4Accent))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hash = if (pwd.isNotBlank()) ExcelPhase4Engine.sha256(pwd) else current.passwordHash
                    onApply(ExcelSecurityConfig(hash, readOnly, hideFormulas, signer.trim()))
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ExcelPhase4Accent)
            ) { Text(if (isRtl) "ذخیره" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = { onApply(ExcelSecurityConfig()); onDismiss() }) {
                Text(if (isRtl) "حذف قفل" else "Clear Lock", color = palette.textMuted)
            }
        }
    )
}

/**
 * 3) دیالوگ تنظیمات چاپ صفحه‌گسترده
 */
@Composable
fun ExcelPrintDialog(
    title: String,
    cells: Map<String, String>,
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var landscape by remember { mutableStateOf(true) }
    var showGrid by remember { mutableStateOf(true) }
    var maxCols by remember { mutableStateOf(6f) }
    var maxRows by remember { mutableStateOf(20f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "تنظیمات چاپ صفحه‌گسترده" else "Print Settings",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "جهت افقی (Landscape)" else "Landscape", color = palette.text, fontSize = 12.5.sp)
                    Switch(checked = landscape, onCheckedChange = { landscape = it }, colors = SwitchDefaults.colors(checkedTrackColor = ExcelPhase4Accent))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "نمایش خطوط شبکه" else "Show Gridlines", color = palette.text, fontSize = 12.5.sp)
                    Switch(checked = showGrid, onCheckedChange = { showGrid = it }, colors = SwitchDefaults.colors(checkedTrackColor = ExcelPhase4Accent))
                }
                Text((if (isRtl) "تعداد ستون: " else "Columns: ") + maxCols.toInt(), color = palette.textMuted, fontSize = 11.5.sp)
                Slider(value = maxCols, onValueChange = { maxCols = it }, valueRange = 2f..12f, colors = SliderDefaults.colors(thumbColor = ExcelPhase4Accent, activeTrackColor = ExcelPhase4Accent))

                Text((if (isRtl) "تعداد سطر: " else "Rows: ") + maxRows.toInt(), color = palette.textMuted, fontSize = 11.5.sp)
                Slider(value = maxRows, onValueChange = { maxRows = it }, valueRange = 5f..40f, colors = SliderDefaults.colors(thumbColor = ExcelPhase4Accent, activeTrackColor = ExcelPhase4Accent))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    ExcelPhase4Engine.printSheet(
                        context = context,
                        title = title,
                        cells = cells,
                        options = ExcelPrintOptions(landscape, maxCols.toInt(), maxRows.toInt(), showGrid)
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ExcelPhase4Accent)
            ) { Text(if (isRtl) "چاپ" else "Print") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
        }
    )
}
