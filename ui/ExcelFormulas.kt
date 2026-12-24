package com.office.suite.ui

import java.util.Locale
import kotlin.math.*

/**
 * موتور محاسباتی پیشرفته اکسل — قابل فراخوانی از ExcelScreen.kt
 * توابع پشتیبانی‌شده:
 * ریاضی و آماری: SUM, AVERAGE, MIN, MAX, COUNT, COUNTA, PRODUCT, MEDIAN, ROUND, ABS, SQRT, POWER
 * شرطی: IF, SUMIF, COUNTIF
 * متنی: CONCAT, LEN, UPPER, LOWER, TRIM
 */
object ExcelFormulas {

    fun evaluate(
        expr: String,
        rawMap: Map<String, String>,
        depth: Int = 0
    ): String {
        if (depth > 10 || expr.isBlank()) return ""
        val trimmed = expr.trim()
        if (!trimmed.startsWith("=")) return trimmed

        val body = trimmed.drop(1).trim()
        return try {
            val upperBody = body.uppercase(Locale.US)

            // 1) IF(cond, trueVal, falseVal)
            if (upperBody.startsWith("IF(") && body.endsWith(")")) {
                val args = splitArgs(body.substring(3, body.length - 1))
                if (args.size >= 3) {
                    val cond = evalCondition(args[0], rawMap, depth + 1)
                    val branch = if (cond) args[1] else args[2]
                    return evalArgValue(branch, rawMap, depth + 1)
                }
                return "#VALUE!"
            }

            // 2) SUMIF(A1:A10, ">50") or COUNTIF(A1:A10, ">50")
            val condRangeMatch = Regex("^(SUMIF|COUNTIF)\\(([^,]+),(.+)\\)$", RegexOption.IGNORE_CASE).find(body)
            if (condRangeMatch != null) {
                val fn = condRangeMatch.groupValues[1].uppercase(Locale.US)
                val rangeStr = condRangeMatch.groupValues[2].trim()
                val criteria = condRangeMatch.groupValues[3].trim().removeSurrounding("\"")
                val values = expandRange(rangeStr, rawMap, depth + 1)
                val matched = values.filter { matchesCriteria(it, criteria) }
                return if (fn == "COUNTIF") {
                    matched.size.toString()
                } else {
                    formatNum(matched.mapNotNull { it.toDoubleOrNull() }.sum())
                }
            }

            // 3) Range functions: SUM, AVERAGE, MIN, MAX, COUNT, COUNTA, PRODUCT, MEDIAN
            val rangeMatch = Regex(
                "^(SUM|AVERAGE|MIN|MAX|COUNT|COUNTA|PRODUCT|MEDIAN)\\(([A-Z]+\\d+:[A-Z]+\\d+)\\)$",
                RegexOption.IGNORE_CASE
            ).find(body)
            if (rangeMatch != null) {
                val fn = rangeMatch.groupValues[1].uppercase(Locale.US)
                val rawVals = expandRange(rangeMatch.groupValues[2], rawMap, depth + 1)
                if (fn == "COUNTA") return rawVals.count { it.isNotBlank() }.toString()
                val nums = rawVals.mapNotNull { it.toDoubleOrNull() }
                if (fn == "COUNT") return nums.size.toString()
                if (nums.isEmpty()) return "0"
                val result = when (fn) {
                    "SUM" -> nums.sum()
                    "AVERAGE" -> nums.average()
                    "MIN" -> nums.minOrNull() ?: 0.0
                    "MAX" -> nums.maxOrNull() ?: 0.0
                    "PRODUCT" -> nums.fold(1.0) { acc, v -> acc * v }
                    "MEDIAN" -> {
                        val s = nums.sorted()
                        val mid = s.size / 2
                        if (s.size % 2 == 0) (s[mid - 1] + s[mid]) / 2.0 else s[mid]
                    }
                    else -> 0.0
                }
                return formatNum(result)
            }

            // 4) Single/Two-arg math functions: ROUND, ABS, SQRT, POWER
            val mathFnMatch = Regex("^(ROUND|ABS|SQRT|POWER)\\((.+)\\)$", RegexOption.IGNORE_CASE).find(body)
            if (mathFnMatch != null) {
                val fn = mathFnMatch.groupValues[1].uppercase(Locale.US)
                val args = splitArgs(mathFnMatch.groupValues[2])
                val v1 = evalArgValue(args[0], rawMap, depth + 1).toDoubleOrNull() ?: return "#VALUE!"
                val res = when (fn) {
                    "ABS" -> abs(v1)
                    "SQRT" -> if (v1 < 0) return "#NUM!" else sqrt(v1)
                    "POWER" -> {
                        val exp = args.getOrNull(1)?.let { evalArgValue(it, rawMap, depth + 1).toDoubleOrNull() } ?: return "#VALUE!"
                        v1.pow(exp)
                    }
                    "ROUND" -> {
                        val digits = args.getOrNull(1)?.let { evalArgValue(it, rawMap, depth + 1).toIntOrNull() } ?: 0
                        val factor = 10.0.pow(digits)
                        round(v1 * factor) / factor
                    }
                    else -> 0.0
                }
                return formatNum(res)
            }

            // 5) Text functions: CONCAT, LEN, UPPER, LOWER, TRIM
            val textFnMatch = Regex("^(CONCAT|LEN|UPPER|LOWER|TRIM)\\((.+)\\)$", RegexOption.IGNORE_CASE).find(body)
            if (textFnMatch != null) {
                val fn = textFnMatch.groupValues[1].uppercase(Locale.US)
                val args = splitArgs(textFnMatch.groupValues[2]).map { evalArgValue(it, rawMap, depth + 1) }
                return when (fn) {
                    "CONCAT" -> args.joinToString("")
                    "LEN" -> args.firstOrNull()?.length?.toString() ?: "0"
                    "UPPER" -> args.firstOrNull()?.uppercase(Locale.getDefault()).orEmpty()
                    "LOWER" -> args.firstOrNull()?.lowercase(Locale.getDefault()).orEmpty()
                    "TRIM" -> args.firstOrNull()?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
                    else -> ""
                }
            }

            // 6) Arithmetic expression with cell references (e.g. =A1+B1*2)
            val replaced = Regex("[A-Z]+\\d+").replace(upperBody) { m ->
                val refVal = evaluate(rawMap[m.value].orEmpty(), rawMap, depth + 1)
                refVal.toDoubleOrNull()?.toString() ?: "0"
            }
            val res = evalArithmetic(replaced)
            if (res.isNaN() || res.isInfinite()) "#DIV/0" else formatNum(res)
        } catch (_: Exception) {
            "#ERR"
        }
    }

    private fun evalArgValue(arg: String, rawMap: Map<String, String>, depth: Int): String {
        val t = arg.trim()
        if ((t.startsWith("\"") && t.endsWith("\"")) && t.length >= 2) {
            return t.substring(1, t.length - 1)
        }
        if (Regex("^[A-Za-z]+\\d+$").matches(t)) {
            return evaluate(rawMap[t.uppercase(Locale.US)].orEmpty(), rawMap, depth + 1)
        }
        return if (t.startsWith("=")) evaluate(t, rawMap, depth + 1) else evaluate("=$t", rawMap, depth + 1)
            .let { if (it.startsWith("#")) t else it }
    }

    private fun evalCondition(cond: String, rawMap: Map<String, String>, depth: Int): Boolean {
        val opMatch = Regex("(>=|<=|<>|!=|=|>|<)").find(cond) ?: return false
        val op = opMatch.value
        val leftStr = evalArgValue(cond.substring(0, opMatch.range.first), rawMap, depth + 1)
        val rightStr = evalArgValue(cond.substring(opMatch.range.last + 1), rawMap, depth + 1)
        val ln = leftStr.toDoubleOrNull()
        val rn = rightStr.toDoubleOrNull()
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
                "=" -> leftStr.equals(rightStr, ignoreCase = true)
                "<>", "!=" -> !leftStr.equals(rightStr, ignoreCase = true)
                else -> false
            }
        }
    }

    private fun matchesCriteria(value: String, criteria: String): Boolean {
        val opMatch = Regex("^(>=|<=|<>|!=|>|<|=)").find(criteria)
        val op = opMatch?.value ?: "="
        val target = if (opMatch != null) criteria.drop(op.length).trim() else criteria
        val vn = value.toDoubleOrNull()
        val tn = target.toDoubleOrNull()
        return if (vn != null && tn != null) {
            when (op) {
                ">" -> vn > tn
                "<" -> vn < tn
                ">=" -> vn >= tn
                "<=" -> vn <= tn
                "=" -> vn == tn
                "<>", "!=" -> vn != tn
                else -> false
            }
        } else {
            when (op) {
                "=" -> value.equals(target, ignoreCase = true)
                "<>", "!=" -> !value.equals(target, ignoreCase = true)
                else -> false
            }
        }
    }

    private fun expandRange(range: String, rawMap: Map<String, String>, depth: Int): List<String> {
        val m = Regex("^([A-Z]+)(\\d+):([A-Z]+)(\\d+)$", RegexOption.IGNORE_CASE).find(range.trim()) ?: return emptyList()
        val c1 = m.groupValues[1].uppercase(Locale.US).first().code - 'A'.code
        val r1 = m.groupValues[2].toInt()
        val c2 = m.groupValues[3].uppercase(Locale.US).first().code - 'A'.code
        val r2 = m.groupValues[4].toInt()
        val list = mutableListOf<String>()
        for (r in min(r1, r2)..max(r1, r2)) {
            for (c in min(c1, c2)..max(c1, c2)) {
                val key = "${('A' + c)}$r"
                list.add(evaluate(rawMap[key].orEmpty(), rawMap, depth + 1))
            }
        }
        return list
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

    private fun formatNum(v: Double): String {
        return if (v % 1.0 == 0.0 && abs(v) < 1e15) v.toLong().toString()
        else String.format(Locale.US, "%.2f", v)
    }

    private fun evalArithmetic(expr: String): Double {
        val clean = expr.replace(" ", "")
        if (clean.isEmpty()) return 0.0
        var pos = -1
        var ch = 0
        fun next() { pos++; ch = if (pos < clean.length) clean[pos].code else -1 }
        fun eat(target: Int): Boolean {
            while (ch == ' '.code) next()
            if (ch == target) { next(); return true }
            return false
        }
        fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            val start = pos
            return if (eat('('.code)) {
                val x = parseExpr()
                eat(')'.code)
                x
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) next()
                clean.substring(start, pos).toDouble()
            } else {
                throw IllegalArgumentException("Bad token")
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
        fun parseExpr(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }
        next()
        return parseExpr()
    }
}
