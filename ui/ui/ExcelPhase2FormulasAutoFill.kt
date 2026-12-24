package com.office.suite.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * ابزارهای فاز ۲ اکسل:
 * - فرمول‌های پیشرفته (AND, OR, LEFT, RIGHT, VLOOKUP, HLOOKUP, INDEX, MATCH, TODAY, NOW, CONCATENATE)
 * - کپی / برش / چسباندن محدوده (Copy / Cut / Paste)
 * - پرکردن خودکار (AutoFill)
 */
object ExcelPhase2Engine {

    /**
     * ارزیابی فرمول‌های پیشرفته؛ اگر فرمول در این لیست نبود به ExcelFormulas.evaluate ارجاع می‌دهد.
     */
    fun evaluateAdvanced(
        expr: String,
        rawMap: Map<String, String>,
        depth: Int = 0
    ): String {
        if (depth > 10 || expr.isBlank()) return ""
        val trimmed = expr.trim()
        if (!trimmed.startsWith("=")) return trimmed

        val body = trimmed.drop(1).trim()
        val upper = body.uppercase(Locale.US)

        return try {
            when {
                // 1) TODAY() و NOW()
                upper == "TODAY()" -> SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date())
                upper == "NOW()" -> SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date())

                // 2) AND(cond1, cond2, ...) و OR(cond1, cond2, ...)
                (upper.startsWith("AND(") || upper.startsWith("OR(")) && body.endsWith(")") -> {
                    val isAnd = upper.startsWith("AND(")
                    val inner = body.substring(if (isAnd) 4 else 3, body.length - 1)
                    val args = splitArgs(inner)
                    val results = args.map { evalSimpleTruth(it, rawMap, depth + 1) }
                    val finalBool = if (isAnd) results.all { it } else results.any { it }
                    if (finalBool) "TRUE" else "FALSE"
                }

                // 3) LEFT(text, n) و RIGHT(text, n)
                (upper.startsWith("LEFT(") || upper.startsWith("RIGHT(")) && body.endsWith(")") -> {
                    val isLeft = upper.startsWith("LEFT(")
                    val inner = body.substring(if (isLeft) 5 else 6, body.length - 1)
                    val args = splitArgs(inner)
                    val str = evalValue(args.getOrNull(0).orEmpty(), rawMap, depth + 1)
                    val n = evalValue(args.getOrNull(1) ?: "1", rawMap, depth + 1).toIntOrNull()?.coerceAtLeast(0) ?: 1
                    if (isLeft) str.take(n) else str.takeLast(n)
                }

                // 4) CONCATENATE(a, b, ...)
                upper.startsWith("CONCATENATE(") && body.endsWith(")") -> {
                    val inner = body.substring(12, body.length - 1)
                    splitArgs(inner).joinToString("") { evalValue(it, rawMap, depth + 1) }
                }

                // 5) VLOOKUP(lookupVal, A1:C10, colIndex)
                upper.startsWith("VLOOKUP(") && body.endsWith(")") -> {
                    val args = splitArgs(body.substring(8, body.length - 1))
                    if (args.size < 3) return "#VALUE!"
                    val lookup = evalValue(args[0], rawMap, depth + 1)
                    val table = expandRange2D(args[1], rawMap, depth + 1)
                    val colIdx = (evalValue(args[2], rawMap, depth + 1).toIntOrNull() ?: 1) - 1
                    if (table.isEmpty() || colIdx !in table.first().indices) return "#REF!"
                    val foundRow = table.firstOrNull { row ->
                        row.firstOrNull().equals(lookup, ignoreCase = true)
                    } ?: return "#N/A"
                    foundRow.getOrElse(colIdx) { "#N/A" }
                }

                // 6) HLOOKUP(lookupVal, A1:E3, rowIndex)
                upper.startsWith("HLOOKUP(") && body.endsWith(")") -> {
                    val args = splitArgs(body.substring(8, body.length - 1))
                    if (args.size < 3) return "#VALUE!"
                    val lookup = evalValue(args[0], rawMap, depth + 1)
                    val table = expandRange2D(args[1], rawMap, depth + 1)
                    val rowIdx = (evalValue(args[2], rawMap, depth + 1).toIntOrNull() ?: 1) - 1
                    if (table.isEmpty() || rowIdx !in table.indices) return "#REF!"
                    val colIdx = table.first().indexOfFirst { it.equals(lookup, ignoreCase = true) }
                    if (colIdx < 0) return "#N/A"
                    table[rowIdx].getOrElse(colIdx) { "#N/A" }
                }

                // 7) INDEX(A1:C10, rowNum, colNum)
                upper.startsWith("INDEX(") && body.endsWith(")") -> {
                    val args = splitArgs(body.substring(6, body.length - 1))
                    if (args.size < 2) return "#VALUE!"
                    val table = expandRange2D(args[0], rawMap, depth + 1)
                    val rIdx = (evalValue(args[1], rawMap, depth + 1).toIntOrNull() ?: 1) - 1
                    val cIdx = (args.getOrNull(2)?.let { evalValue(it, rawMap, depth + 1).toIntOrNull() } ?: 1) - 1
                    table.getOrNull(rIdx)?.getOrNull(cIdx) ?: "#REF!"
                }

                // 8) MATCH(lookupVal, A1:A10)
                upper.startsWith("MATCH(") && body.endsWith(")") -> {
                    val args = splitArgs(body.substring(6, body.length - 1))
                    if (args.size < 2) return "#VALUE!"
                    val lookup = evalValue(args[0], rawMap, depth + 1)
                    val list = expandRange2D(args[1], rawMap, depth + 1).flatten()
                    val pos = list.indexOfFirst { it.equals(lookup, ignoreCase = true) }
                    if (pos >= 0) (pos + 1).toString() else "#N/A"
                }

                else -> ExcelFormulas.evaluate(trimmed, rawMap, depth)
            }
        } catch (_: Exception) {
            "#ERR"
        }
    }

    /**
     * کپی / برش / چسباندن سلول یا محدوده
     */
    private var clipboardBuffer: String = ""

    fun copyCell(rawMap: Map<String, String>, cellRef: String): String {
        clipboardBuffer = rawMap[cellRef].orEmpty()
        return clipboardBuffer
    }

    fun cutCell(rawMap: MutableMap<String, String>, cellRef: String): String {
        clipboardBuffer = rawMap.remove(cellRef).orEmpty()
        return clipboardBuffer
    }

    fun pasteCell(rawMap: MutableMap<String, String>, targetRef: String) {
        if (clipboardBuffer.isNotEmpty()) {
            rawMap[targetRef] = clipboardBuffer
        }
    }

    /**
     * پرکردن خودکار (AutoFill) به سمت پایین در یک ستون
     * اگر مقدار عددی باشد با گام مشخص (پیش‌فرض +1) اضافه می‌شود، در غیر این صورت تکرار می‌شود.
     */
    fun autoFillDown(
        rawMap: MutableMap<String, String>,
        startRef: String,
        count: Int
    ) {
        val m = Regex("^([A-Z]+)(\\d+)$", RegexOption.IGNORE_CASE).find(startRef.trim()) ?: return
        val col = m.groupValues[1].uppercase(Locale.US)
        val startRow = m.groupValues[2].toInt()
        val seedRaw = rawMap["$col$startRow"].orEmpty()
        val seedNum = seedRaw.toDoubleOrNull()

        val prevNum = rawMap["$col${startRow - 1}"]?.toDoubleOrNull()
        val step = if (seedNum != null && prevNum != null) seedNum - prevNum else 1.0

        for (i in 1..count.coerceAtLeast(1)) {
            val targetRef = "$col${startRow + i}"
            rawMap[targetRef] = if (seedNum != null) {
                val nextVal = seedNum + step * i
                if (nextVal % 1.0 == 0.0) nextVal.toLong().toString()
                else String.format(Locale.US, "%.2f", nextVal)
            } else {
                seedRaw
            }
        }
    }

    private fun evalValue(arg: String, rawMap: Map<String, String>, depth: Int): String {
        val t = arg.trim()
        if (t.startsWith("\"") && t.endsWith("\"") && t.length >= 2) {
            return t.substring(1, t.length - 1)
        }
        if (Regex("^[A-Za-z]+\\d+$").matches(t)) {
            return evaluateAdvanced(rawMap[t.uppercase(Locale.US)].orEmpty(), rawMap, depth + 1)
        }
        return if (t.startsWith("=")) evaluateAdvanced(t, rawMap, depth + 1)
        else evaluateAdvanced("=$t", rawMap, depth + 1).let { if (it.startsWith("#")) t else it }
    }

    private fun evalSimpleTruth(arg: String, rawMap: Map<String, String>, depth: Int): Boolean {
        val opMatch = Regex("(>=|<=|<>|!=|=|>|<)").find(arg)
        if (opMatch == null) {
            val v = evalValue(arg, rawMap, depth)
            return v.equals("TRUE", true) || (v.toDoubleOrNull() ?: 0.0) != 0.0
        }
        val op = opMatch.value
        val l = evalValue(arg.substring(0, opMatch.range.first), rawMap, depth)
        val r = evalValue(arg.substring(opMatch.range.last + 1), rawMap, depth)
        val ln = l.toDoubleOrNull()
        val rn = r.toDoubleOrNull()
        return if (ln != null && rn != null) {
            when (op) {
                ">" -> ln > rn
                "<" -> ln < rn
                ">=" -> ln >= rn
                "<=" -> ln <= rn
                "=" -> ln == rn
                "<>", "!=" -> ln != rn
                else -> false
            }
        } else {
            when (op) {
                "=" -> l.equals(r, true)
                "<>", "!=" -> !l.equals(r, true)
                else -> false
            }
        }
    }

    private fun expandRange2D(
        range: String,
        rawMap: Map<String, String>,
        depth: Int
    ): List<List<String>> {
        val m = Regex("^([A-Z]+)(\\d+):([A-Z]+)(\\d+)$", RegexOption.IGNORE_CASE).find(range.trim())
            ?: return emptyList()
        val c1 = m.groupValues[1].uppercase(Locale.US).first().code - 'A'.code
        val r1 = m.groupValues[2].toInt()
        val c2 = m.groupValues[3].uppercase(Locale.US).first().code - 'A'.code
        val r2 = m.groupValues[4].toInt()
        val rows = mutableListOf<List<String>>()
        for (r in min(r1, r2)..max(r1, r2)) {
            val row = mutableListOf<String>()
            for (c in min(c1, c2)..max(c1, c2)) {
                val key = "${('A' + c)}$r"
                row.add(evaluateAdvanced(rawMap[key].orEmpty(), rawMap, depth + 1))
            }
            rows.add(row)
        }
        return rows
    }

    private fun splitArgs(input: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var depth = 0
        for (ch in input) {
            when (ch) {
                '"' -> { inQuotes = !inQuotes; cur.append(ch) }
                '(' -> { if (!inQuotes) depth++; cur.append(ch) }
                ')' -> { if (!inQuotes && depth > 0) depth--; cur.append(ch) }
                ',' -> {
                    if (!inQuotes && depth == 0) {
                        result.add(cur.toString().trim())
                        cur.clear()
                    } else cur.append(ch)
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) result.add(cur.toString().trim())
        return result
    }
}
