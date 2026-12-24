package com.office.suite.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val ToolsExtraAccent = Color(0xFF0F766E)

enum class ExtraToolType(val titleFa: String, val titleEn: String) {
    DIFF("مقایسه متن", "Diff"),
    CSV_JSON("CSV↔JSON", "CSV↔JSON"),
    COLOR("مبدل رنگ", "Color"),
    HASH("هش (Hash)", "Hash"),
    URL("URL Encode", "URL"),
    UNITS("تبدیل واحد", "Units")
}

private fun copyExtraText(context: Context, text: String, isRtl: Boolean) {
    if (text.isEmpty()) return
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Ali Office", text))
    Toast.makeText(context, if (isRtl) "کپی شد" else "Copied", Toast.LENGTH_SHORT).show()
}

/**
 * 1) مقایسه خط‌به‌خط دو متن (Text Diff)
 */
@Composable
fun TextDiffToolCard(palette: AppPalette, isRtl: Boolean) {
    var textA by remember { mutableStateOf("خط اول\nخط دوم قدیمی\nخط سوم") }
    var textB by remember { mutableStateOf("خط اول\nخط دوم جدید\nخط سوم\nخط چهارم") }

    val diffLines = remember(textA, textB) {
        val a = textA.lines()
        val b = textB.lines()
        val maxLen = max(a.size, b.size)
        buildList {
            for (i in 0 until maxLen) {
                val la = a.getOrNull(i)
                val lb = b.getOrNull(i)
                when {
                    la == lb -> add(Triple("same", "  ${la.orEmpty()}", i + 1))
                    else -> {
                        if (la != null) add(Triple("rem", "- $la", i + 1))
                        if (lb != null) add(Triple("add", "+ $lb", i + 1))
                    }
                }
            }
        }
    }

    ExtraCardShell(
        title = if (isRtl) "مقایسه دو متن (Diff)" else "Text Diff Checker",
        subtitle = if (isRtl) "تفاوت‌های خط‌به‌خط را با رنگ سبز و قرمز نمایش می‌دهد" else "Highlights added and removed lines",
        palette = palette
    ) {
        ExtraEditor(value = textA, onValueChange = { textA = it }, palette = palette, minHeightDp = 85)
        ExtraEditor(value = textB, onValueChange = { textB = it }, palette = palette, minHeightDp = 85)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            diffLines.forEach { (kind, content, _) ->
                val bg = when (kind) {
                    "add" -> Color(0xFF16A34A).copy(alpha = if (palette.isDark) 0.25f else 0.14f)
                    "rem" -> Color(0xFFDC2626).copy(alpha = if (palette.isDark) 0.25f else 0.14f)
                    else -> Color.Transparent
                }
                val fg = when (kind) {
                    "add" -> Color(0xFF22C55E)
                    "rem" -> Color(0xFFEF4444)
                    else -> palette.textMuted
                }
                Text(
                    text = content,
                    color = fg,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(bg)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/**
 * 2) تبدیل دوطرفه CSV ↔ JSON
 */
@Composable
fun CsvJsonToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("name,role,score\nAli,Lead,98\nSara,Design,95") }
    var output by remember { mutableStateOf("") }

    ExtraCardShell(
        title = if (isRtl) "تبدیل دوطرفه CSV ↔ JSON" else "CSV ↔ JSON Converter",
        subtitle = if (isRtl) "مناسب برای تبادل داده بین اکسل و برنامه‌ها" else "Convert between spreadsheet CSV and JSON",
        palette = palette
    ) {
        ExtraEditor(value = input, onValueChange = { input = it }, palette = palette, minHeightDp = 100, mono = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExtraPrimaryBtn("CSV → JSON") {
                val lines = input.lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (lines.size < 2) {
                    output = ""
                } else {
                    val headers = lines[0].split(",").map { it.trim().removeSurrounding("\"") }
                    val arr = JSONArray()
                    lines.drop(1).forEach { line ->
                        val vals = line.split(",")
                        val obj = JSONObject()
                        headers.forEachIndexed { i, h ->
                            obj.put(h, vals.getOrNull(i)?.trim()?.removeSurrounding("\"").orEmpty())
                        }
                        arr.put(obj)
                    }
                    output = arr.toString(2)
                }
            }
            ExtraOutlineBtn("JSON → CSV", palette) {
                try {
                    val arr = JSONArray(input.trim())
                    if (arr.length() == 0) {
                        output = ""
                    } else {
                        val first = arr.getJSONObject(0)
                        val keys = first.keys().asSequence().toList()
                        val sb = StringBuilder()
                        sb.appendLine(keys.joinToString(","))
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            sb.appendLine(keys.joinToString(",") { k ->
                                "\"${obj.optString(k, "").replace("\"", "\"\"")}\""
                            })
                        }
                        output = sb.toString().trim()
                    }
                } catch (_: Exception) {
                    output = if (isRtl) "خطا: ساختار JSON معتبر نیست." else "Error: Invalid JSON array."
                }
            }
        }
        ExtraEditor(value = output, onValueChange = { output = it }, palette = palette, minHeightDp = 110, mono = true)
        ExtraCopyBtn(palette, isRtl) { copyExtraText(context, output, isRtl) }
    }
}

/**
 * 3) مبدل رنگ (HEX ↔ RGB ↔ HSL)
 */
@Composable
fun ColorConverterToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var hexInput by remember { mutableStateOf("#0F766E") }

    val parsed = remember(hexInput) {
        val clean = hexInput.trim().removePrefix("#")
        if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            val r = clean.substring(0, 2).toInt(16)
            val g = clean.substring(2, 4).toInt(16)
            val b = clean.substring(4, 6).toInt(16)
            val rn = r / 255f
            val gn = g / 255f
            val bn = b / 255f
            val maxC = maxOf(rn, gn, bn)
            val minC = minOf(rn, gn, bn)
            val d = maxC - minC
            val l = (maxC + minC) / 2f
            val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
            val h = when {
                d == 0f -> 0f
                maxC == rn -> 60f * (((gn - bn) / d) % 6f)
                maxC == gn -> 60f * (((bn - rn) / d) + 2f)
                else -> 60f * (((rn - gn) / d) + 4f)
            }.let { if (it < 0f) it + 360f else it }

            Triple(
                Color(r, g, b),
                "rgb($r, $g, $b)",
                "hsl(${h.roundToInt()}, ${(s * 100).roundToInt()}%, ${(l * 100).roundToInt()}%)"
            )
        } else null
    }

    ExtraCardShell(
        title = if (isRtl) "مبدل رنگ (HEX / RGB / HSL)" else "Color Converter",
        subtitle = if (isRtl) "کد هگز را وارد کنید تا خروجی RGB و HSL محاسبه شود" else "Enter a 6-digit hex color code",
        palette = palette
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(parsed?.first ?: palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
        )
        OutlinedTextField(
            value = hexInput,
            onValueChange = { hexInput = it },
            singleLine = true,
            label = { Text("HEX") },
            modifier = Modifier.fillMaxWidth()
        )
        if (parsed != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(parsed.second, color = palette.text, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                TextButton(onClick = { copyExtraText(context, parsed.second, isRtl) }) {
                    Text(if (isRtl) "کپی RGB" else "Copy RGB", color = ToolsExtraAccent)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(parsed.third, color = palette.text, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                TextButton(onClick = { copyExtraText(context, parsed.third, isRtl) }) {
                    Text(if (isRtl) "کپی HSL" else "Copy HSL", color = ToolsExtraAccent)
                }
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("#185ABD", "#107C41", "#C43E1C", "#B91C1C", "#0F766E", "#111827").forEach { preset ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(android.graphics.Color.parseColor(preset)))
                        .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                        .let { mod ->
                            mod.background(Color(android.graphics.Color.parseColor(preset)))
                        }
                ) {
                    TextButton(onClick = { hexInput = preset }, modifier = Modifier.fillMaxSize()) {}
                }
            }
        }
    }
}

/**
 * 4) تولید هش امنیتی (MD5 / SHA-1 / SHA-256)
 */
@Composable
fun HashToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var algo by remember { mutableStateOf("SHA-256") }

    val hashResult = remember(input, algo) {
        if (input.isEmpty()) ""
        else try {
            val bytes = MessageDigest.getInstance(algo).digest(input.toByteArray(Charsets.UTF_8))
            bytes.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            ""
        }
    }

    ExtraCardShell(
        title = if (isRtl) "تولید هش (Hash Generator)" else "Hash Generator",
        subtitle = if (isRtl) "تبدیل یک‌طرفه متن با الگوریتم‌های استاندارد" else "Compute MD5, SHA-1, or SHA-256 digests",
        palette = palette
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("MD5", "SHA-1", "SHA-256").forEach { name ->
                val active = algo == name
                Surface(
                    onClick = { algo = name },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) ToolsExtraAccent.copy(alpha = 0.25f) else palette.surface,
                    modifier = Modifier.border(
                        1.dp,
                        if (active) ToolsExtraAccent else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                ) {
                    Text(
                        text = name,
                        color = if (active) ToolsExtraAccent else palette.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
        ExtraEditor(value = input, onValueChange = { input = it }, palette = palette, minHeightDp = 90)
        ExtraEditor(value = hashResult, onValueChange = {}, palette = palette, minHeightDp = 70, mono = true)
        ExtraCopyBtn(palette, isRtl) { copyExtraText(context, hashResult, isRtl) }
    }
}

/**
 * 5) کدگذاری و رمزگشایی URL
 */
@Composable
fun UrlEncoderToolCard(palette: AppPalette, isRtl: Boolean) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }

    ExtraCardShell(
        title = if (isRtl) "کدگذاری URL (Encode / Decode)" else "URL Encoder / Decoder",
        subtitle = if (isRtl) "مناسب برای لینک‌های حاوی متن فارسی یا کاراکتر خاص" else "Safely encode or decode query strings",
        palette = palette
    ) {
        ExtraEditor(value = input, onValueChange = { input = it }, palette = palette, minHeightDp = 90)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExtraPrimaryBtn("Encode") {
                output = try { URLEncoder.encode(input, "UTF-8") } catch (_: Exception) { "" }
            }
            ExtraOutlineBtn("Decode", palette) {
                output = try { URLDecoder.decode(input, "UTF-8") } catch (_: Exception) { input }
            }
        }
        ExtraEditor(value = output, onValueChange = { output = it }, palette = palette, minHeightDp = 90, mono = true)
        ExtraCopyBtn(palette, isRtl) { copyExtraText(context, output, isRtl) }
    }
}

/**
 * 6) مبدل واحدهای پرکاربرد (طول، وزن، دما، حجم داده)
 */
@Composable
fun UnitConverterToolCard(palette: AppPalette, isRtl: Boolean) {
    var category by remember { mutableStateOf("data") } // data | temp | length | weight
    var valueText by remember { mutableStateOf("100") }
    val num = valueText.toDoubleOrNull() ?: 0.0

    val results = remember(category, num) {
        when (category) {
            "data" -> listOf(
                "MB → KB" to String.format(Locale.US, "%.2f KB", num * 1024.0),
                "MB → GB" to String.format(Locale.US, "%.4f GB", num / 1024.0),
                "GB → MB" to String.format(Locale.US, "%.2f MB", num * 1024.0)
            )
            "temp" -> listOf(
                "°C → °F" to String.format(Locale.US, "%.2f °F", num * 9.0 / 5.0 + 32.0),
                "°F → °C" to String.format(Locale.US, "%.2f °C", (num - 32.0) * 5.0 / 9.0),
                "°C → K" to String.format(Locale.US, "%.2f K", num + 273.15)
            )
            "length" -> listOf(
                "m → cm" to String.format(Locale.US, "%.2f cm", num * 100.0),
                "km → mile" to String.format(Locale.US, "%.3f mi", num * 0.621371),
                "inch → cm" to String.format(Locale.US, "%.2f cm", num * 2.54)
            )
            else -> listOf(
                "kg → g" to String.format(Locale.US, "%.1f g", num * 1000.0),
                "kg → lb" to String.format(Locale.US, "%.3f lb", num * 2.20462),
                "lb → kg" to String.format(Locale.US, "%.3f kg", num / 2.20462)
            )
        }
    }

    ExtraCardShell(
        title = if (isRtl) "مبدل واحدها" else "Unit Converter",
        subtitle = if (isRtl) "تبدیل سریع حجم فایل، دما، طول و وزن" else "Quick offline conversions",
        palette = palette
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "data" to if (isRtl) "حجم داده" else "Data",
                "temp" to if (isRtl) "دما" else "Temp",
                "length" to if (isRtl) "طول" else "Length",
                "weight" to if (isRtl) "وزن" else "Weight"
            ).forEach { (id, label) ->
                val active = category == id
                Surface(
                    onClick = { category = id },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) ToolsExtraAccent.copy(alpha = 0.25f) else palette.surface,
                    modifier = Modifier.border(
                        1.dp,
                        if (active) ToolsExtraAccent else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                ) {
                    Text(
                        text = label,
                        color = if (active) ToolsExtraAccent else palette.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
        OutlinedTextField(
            value = valueText,
            onValueChange = { valueText = it },
            singleLine = true,
            label = { Text(if (isRtl) "مقدار ورودی" else "Input value") },
            modifier = Modifier.fillMaxWidth()
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            results.forEach { (label, res) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(label, color = palette.textMuted, fontSize = 12.5.sp)
                    Text(res, color = ToolsExtraAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ExtraCardShell(
    title: String,
    subtitle: String,
    palette: AppPalette,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(text = title, color = palette.text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = palette.textMuted, fontSize = 12.sp)
        }
        content()
    }
}

@Composable
private fun ExtraEditor(
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    minHeightDp: Int,
    mono: Boolean = false
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        cursorBrush = SolidColor(ToolsExtraAccent),
        textStyle = TextStyle(
            color = palette.text,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
        ),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minHeightDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .padding(12.dp)
    )
}

@Composable
private fun ExtraPrimaryBtn(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = ToolsExtraAccent),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun ExtraOutlineBtn(label: String, palette: AppPalette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = palette.surface,
        modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(8.dp))
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ExtraCopyBtn(palette: AppPalette, isRtl: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, shape = RoundedCornerShape(8.dp)) {
        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = ToolsExtraAccent)
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (isRtl) "کپی خروجی" else "Copy", fontSize = 12.sp, color = palette.text)
    }
}
