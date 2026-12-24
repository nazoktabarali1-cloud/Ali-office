package com.office.suite.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * قالب‌بندی عددی سلول
 */
enum class ExcelNumberFormat(val labelFa: String, val labelEn: String) {
    GENERAL("عمومی", "General"),
    NUMBER("عددی", "Number"),
    CURRENCY("ارزی (تومان/$)", "Currency"),
    PERCENT("درصد (%)", "Percent"),
    DATE("تاریخ", "Date")
}

/**
 * استایل کامل یک سلول
 */
data class ExcelCellStyle(
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val fontSizeSp: Int = 13,
    val textColorHex: Long? = null,
    val bgColorHex: Long? = null,
    val align: String = "start", // start | center | end
    val border: Boolean = true,
    val numberFormat: ExcelNumberFormat = ExcelNumberFormat.GENERAL,
    val rotationDeg: Float = 0f,
    val hideFormula: Boolean = false,
    val locked: Boolean = false
)

/**
 * مدل یک شیت (Worksheet)
 */
data class ExcelWorksheet(
    val id: Long = System.nanoTime(),
    val name: String,
    val tabColorHex: Long = 0xFF107C41,
    val hidden: Boolean = false,
    val protected: Boolean = false,
    val cells: MutableMap<String, String> = mutableMapOf(),
    val styles: MutableMap<String, ExcelCellStyle> = mutableMapOf()
)

/**
 * مدل یک نسخه در تاریخچه نسخه‌ها
 */
data class ExcelVersionSnapshot(
    val id: Long = System.nanoTime(),
    val label: String,
    val timestamp: String,
    val jsonSnapshot: String
)

/**
 * مدل کامل یک Workbook شامل چند شیت
 */
data class ExcelWorkbook(
    val title: String = "Workbook1",
    val sheets: List<ExcelWorksheet> = listOf(ExcelWorksheet(name = "Sheet1")),
    val lastSavedAt: String = ""
)

/**
 * هستهٔ فاز ۱ اکسل: مدیریت شیت‌ها، Undo/Redo، ذخیرهٔ خودکار، بازیابی کرش و تاریخچه
 */
object ExcelPhase1Engine {

    private const val AUTOSAVE_FILE = "ali_office_excel_autosave.json"
    private const val HISTORY_DIR = "excel_versions"

    private fun nowString(): String =
        SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault()).format(Date())

    // --- قالب‌بندی عددی برای نمایش در سلول ---
    fun formatCellDisplay(evaluatedValue: String, format: ExcelNumberFormat): String {
        val num = evaluatedValue.toDoubleOrNull() ?: return evaluatedValue
        return when (format) {
            ExcelNumberFormat.GENERAL -> evaluatedValue
            ExcelNumberFormat.NUMBER -> String.format(Locale.US, "%,.2f", num)
            ExcelNumberFormat.CURRENCY -> String.format(Locale.US, "$%,.2f", num)
            ExcelNumberFormat.PERCENT -> String.format(Locale.US, "%.1f%%", num * 100.0)
            ExcelNumberFormat.DATE -> evaluatedValue
        }
    }

    // --- عملیات مدیریت شیت‌ها ---
    fun addSheet(sheets: MutableList<ExcelWorksheet>, baseName: String = "Sheet"): Int {
        val name = "$baseName${sheets.size + 1}"
        sheets.add(ExcelWorksheet(name = name))
        return sheets.lastIndex
    }

    fun duplicateSheet(sheets: MutableList<ExcelWorksheet>, index: Int): Int {
        if (index !in sheets.indices) return index
        val src = sheets[index]
        val copy = ExcelWorksheet(
            name = "${src.name} (Copy)",
            tabColorHex = src.tabColorHex,
            hidden = false,
            protected = false,
            cells = src.cells.toMutableMap(),
            styles = src.styles.toMutableMap()
        )
        sheets.add(index + 1, copy)
        return index + 1
    }

    fun deleteSheet(sheets: MutableList<ExcelWorksheet>, index: Int): Int {
        if (sheets.size <= 1 || index !in sheets.indices) return index
        sheets.removeAt(index)
        return (index - 1).coerceAtLeast(0)
    }

    fun renameSheet(sheets: MutableList<ExcelWorksheet>, index: Int, newName: String) {
        if (index !in sheets.indices || newName.isBlank()) return
        sheets[index] = sheets[index].copy(name = newName.trim())
    }

    fun moveSheet(sheets: MutableList<ExcelWorksheet>, from: Int, to: Int): Int {
        if (from !in sheets.indices || to !in sheets.indices || from == to) return from
        val item = sheets.removeAt(from)
        sheets.add(to, item)
        return to
    }

    fun toggleSheetHidden(sheets: MutableList<ExcelWorksheet>, index: Int) {
        if (index !in sheets.indices) return
        if (!sheets[index].hidden && sheets.count { !it.hidden } <= 1) return
        sheets[index] = sheets[index].copy(hidden = !sheets[index].hidden)
    }

    fun setSheetTabColor(sheets: MutableList<ExcelWorksheet>, index: Int, color: Color) {
        if (index !in sheets.indices) return
        sheets[index] = sheets[index].copy(tabColorHex = color.value.toLong())
    }

    fun toggleSheetProtection(sheets: MutableList<ExcelWorksheet>, index: Int) {
        if (index !in sheets.indices) return
        sheets[index] = sheets[index].copy(protected = !sheets[index].protected)
    }

    // --- سریال‌سازی JSON برای Auto-save و تاریخچه ---
    fun toJson(wb: ExcelWorkbook): String {
        val root = JSONObject().apply {
            put("title", wb.title)
            put("lastSavedAt", nowString())
            val sheetsArr = JSONArray()
            wb.sheets.forEach { sh ->
                val cellsObj = JSONObject().apply {
                    sh.cells.forEach { (k, v) -> put(k, v) }
                }
                val stylesObj = JSONObject().apply {
                    sh.styles.forEach { (k, st) ->
                        put(k, JSONObject().apply {
                            put("b", st.isBold)
                            put("i", st.isItalic)
                            put("u", st.isUnderline)
                            put("fs", st.fontSizeSp)
                            if (st.textColorHex != null) put("tc", st.textColorHex)
                            if (st.bgColorHex != null) put("bc", st.bgColorHex)
                            put("al", st.align)
                            put("br", st.border)
                            put("nf", st.numberFormat.name)
                            put("rot", st.rotationDeg.toDouble())
                            put("hf", st.hideFormula)
                            put("lk", st.locked)
                        })
                    }
                }
                sheetsArr.put(JSONObject().apply {
                    put("id", sh.id)
                    put("name", sh.name)
                    put("tabColor", sh.tabColorHex)
                    put("hidden", sh.hidden)
                    put("protected", sh.protected)
                    put("cells", cellsObj)
                    put("styles", stylesObj)
                })
            }
            put("sheets", sheetsArr)
        }
        return root.toString()
    }

    fun fromJson(raw: String): ExcelWorkbook? = runCatching {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("sheets") ?: JSONArray()
        val sheets = mutableListOf<ExcelWorksheet>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val cells = mutableMapOf<String, String>()
            val cObj = o.optJSONObject("cells")
            cObj?.keys()?.forEach { key -> cells[key] = cObj.optString(key) }

            val styles = mutableMapOf<String, ExcelCellStyle>()
            val sObj = o.optJSONObject("styles")
            sObj?.keys()?.forEach { key ->
                val so = sObj.optJSONObject(key) ?: return@forEach
                val nf = runCatching { ExcelNumberFormat.valueOf(so.optString("nf")) }
                    .getOrDefault(ExcelNumberFormat.GENERAL)
                styles[key] = ExcelCellStyle(
                    isBold = so.optBoolean("b", false),
                    isItalic = so.optBoolean("i", false),
                    isUnderline = so.optBoolean("u", false),
                    fontSizeSp = so.optInt("fs", 13),
                    textColorHex = if (so.has("tc")) so.optLong("tc") else null,
                    bgColorHex = if (so.has("bc")) so.optLong("bc") else null,
                    align = so.optString("al", "start"),
                    border = so.optBoolean("br", true),
                    numberFormat = nf,
                    rotationDeg = so.optDouble("rot", 0.0).toFloat(),
                    hideFormula = so.optBoolean("hf", false),
                    locked = so.optBoolean("lk", false)
                )
            }
            sheets.add(
                ExcelWorksheet(
                    id = o.optLong("id", System.nanoTime() + i),
                    name = o.optString("name", "Sheet${i + 1}"),
                    tabColorHex = o.optLong("tabColor", 0xFF107C41),
                    hidden = o.optBoolean("hidden", false),
                    protected = o.optBoolean("protected", false),
                    cells = cells,
                    styles = styles
                )
            )
        }
        ExcelWorkbook(
            title = root.optString("title", "Workbook1"),
            sheets = if (sheets.isNotEmpty()) sheets else listOf(ExcelWorksheet(name = "Sheet1")),
            lastSavedAt = root.optString("lastSavedAt")
        )
    }.getOrNull()

    fun autoSave(context: Context, wb: ExcelWorkbook) {
        runCatching {
            File(context.filesDir, AUTOSAVE_FILE).writeText(toJson(wb))
        }
    }

    fun loadAutoSaved(context: Context): ExcelWorkbook? {
        val file = File(context.filesDir, AUTOSAVE_FILE)
        if (!file.exists()) return null
        return fromJson(file.readText())
    }

    fun saveSnapshot(context: Context, wb: ExcelWorkbook, label: String): ExcelVersionSnapshot {
        val dir = File(context.filesDir, HISTORY_DIR).apply { mkdirs() }
        val snap = toJson(wb)
        val ts = nowString()
        val id = System.currentTimeMillis()
        File(dir, "v_$id.json").writeText(
            JSONObject().apply {
                put("label", label)
                put("timestamp", ts)
                put("snapshot", snap)
            }.toString()
        )
        return ExcelVersionSnapshot(id = id, label = label, timestamp = ts, jsonSnapshot = snap)
    }

    fun loadSnapshots(context: Context): List<ExcelVersionSnapshot> {
        val dir = File(context.filesDir, HISTORY_DIR)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.name }
            ?.mapNotNull { file ->
                runCatching {
                    val o = JSONObject(file.readText())
                    ExcelVersionSnapshot(
                        id = file.nameWithoutExtension.removePrefix("v_").toLongOrNull() ?: 0L,
                        label = o.optString("label", "Snapshot"),
                        timestamp = o.optString("timestamp"),
                        jsonSnapshot = o.optString("snapshot")
                    )
                }.getOrNull()
            } ?: emptyList()
    }
}
