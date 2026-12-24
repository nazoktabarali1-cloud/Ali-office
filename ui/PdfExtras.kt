package com.office.suite.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.io.File
import java.io.FileOutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val PdfExtraAccent = Color(0xFFB91C1C)

/**
 * مدل یک المان رسم‌شده روی صفحه PDF
 * tool: highlight | pen | rect | circle | line | arrow
 */
data class PdfExtraStroke(
    val tool: String,
    val color: Color,
    val strokeWidth: Float,
    val points: List<Offset>
)

/**
 * تنظیمات واترمارک حرفه‌ای PDF
 */
data class PdfWatermarkConfig(
    val text: String = "",
    val color: Color = Color(0xFFB91C1C),
    val alpha: Float = 0.16f,
    val angleDeg: Float = -32f
)

/**
 * لایهٔ حاشیه‌نویسی پیشرفته (هایلایت، قلم، مستطیل، بیضی، خط و فلش)
 */
@Composable
fun PdfMarkupOverlay(
    strokes: MutableList<PdfExtraStroke>,
    tool: String, // select | highlight | pen | rect | circle | line | arrow
    color: Color,
    strokeWidth: Float,
    onCanvasSizeChanged: (IntSize) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val isShape = tool in listOf("rect", "circle", "line", "arrow")
    val effectiveColor = if (tool == "highlight") color.copy(alpha = 0.40f) else color
    val effectiveWidth = if (tool == "highlight") (strokeWidth * 3.5f).coerceAtLeast(22f) else strokeWidth

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { onCanvasSizeChanged(it) }
            .then(
                if (tool != "select") {
                    Modifier.pointerInput(tool, effectiveColor, effectiveWidth) {
                        detectDragGestures(
                            onDragStart = { start ->
                                activePoints = listOf(start, start)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                activePoints = if (isShape) {
                                    listOf(activePoints.first(), change.position)
                                } else {
                                    activePoints + change.position
                                }
                            },
                            onDragEnd = {
                                if (activePoints.size >= 2) {
                                    strokes.add(
                                        PdfExtraStroke(
                                            tool = tool,
                                            color = effectiveColor,
                                            strokeWidth = effectiveWidth,
                                            points = activePoints
                                        )
                                    )
                                }
                                activePoints = emptyList()
                            }
                        )
                    }
                } else Modifier
            )
    ) {
        strokes.forEach { st -> drawExtraStroke(st) }
        if (activePoints.size >= 2) {
            drawExtraStroke(
                PdfExtraStroke(
                    tool = tool,
                    color = effectiveColor,
                    strokeWidth = effectiveWidth,
                    points = activePoints
                )
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawExtraStroke(st: PdfExtraStroke) {
    if (st.points.size < 2) return
    val p0 = st.points.first()
    val p1 = st.points.last()
    val strokeStyle = Stroke(
        width = st.strokeWidth,
        cap = if (st.tool == "highlight") StrokeCap.Square else StrokeCap.Round,
        join = StrokeJoin.Round
    )

    when (st.tool) {
        "rect" -> {
            val left = minOf(p0.x, p1.x)
            val top = minOf(p0.y, p1.y)
            drawRect(
                color = st.color,
                topLeft = Offset(left, top),
                size = Size(kotlin.math.abs(p1.x - p0.x), kotlin.math.abs(p1.y - p0.y)),
                style = strokeStyle
            )
        }
        "circle" -> {
            val left = minOf(p0.x, p1.x)
            val top = minOf(p0.y, p1.y)
            drawOval(
                color = st.color,
                topLeft = Offset(left, top),
                size = Size(kotlin.math.abs(p1.x - p0.x), kotlin.math.abs(p1.y - p0.y)),
                style = strokeStyle
            )
        }
        "line" -> {
            drawLine(color = st.color, start = p0, end = p1, strokeWidth = st.strokeWidth, cap = StrokeCap.Round)
        }
        "arrow" -> {
            drawLine(color = st.color, start = p0, end = p1, strokeWidth = st.strokeWidth, cap = StrokeCap.Round)
            val angle = atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())
            val headLen = 18f + st.strokeWidth * 2f
            val x1 = p1.x - (headLen * cos(angle - Math.PI / 6)).toFloat()
            val y1 = p1.y - (headLen * sin(angle - Math.PI / 6)).toFloat()
            val x2 = p1.x - (headLen * cos(angle + Math.PI / 6)).toFloat()
            val y2 = p1.y - (headLen * sin(angle + Math.PI / 6)).toFloat()
            drawLine(color = st.color, start = p1, end = Offset(x1, y1), strokeWidth = st.strokeWidth, cap = StrokeCap.Round)
            drawLine(color = st.color, start = p1, end = Offset(x2, y2), strokeWidth = st.strokeWidth, cap = StrokeCap.Round)
        }
        else -> {
            val path = Path().apply {
                moveTo(p0.x, p0.y)
                st.points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path = path, color = st.color, style = strokeStyle)
        }
    }
}

/**
 * ابزارهای خروجی واقعی PDF:
 * 1) ذخیرهٔ صفحهٔ PDF همراه با هایلایت‌ها، اشکال و واترمارک
 * 2) تبدیل چند تصویر به یک فایل PDF چندصفحه‌ای (با فیلتر اسکن سیاه‌وسفید)
 */
object PdfExportEngine {

    fun saveAnnotatedPageToPdf(
        context: Context,
        fileName: String,
        sourceBitmap: Bitmap,
        canvasSize: IntSize,
        strokes: List<PdfExtraStroke>,
        watermark: PdfWatermarkConfig,
        isRtl: Boolean
    ) {
        try {
            val doc = PdfDocument()
            val pageW = sourceBitmap.width
            val pageH = sourceBitmap.height
            val info = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
            val page = doc.startPage(info)
            val canvas: AndroidCanvas = page.canvas

            canvas.drawBitmap(sourceBitmap, 0f, 0f, null)

            val scaleX = if (canvasSize.width > 0) pageW.toFloat() / canvasSize.width else 1f
            val scaleY = if (canvasSize.height > 0) pageH.toFloat() / canvasSize.height else 1f

            strokes.forEach { st ->
                if (st.points.size < 2) return@forEach
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = st.color.toArgb()
                    style = Paint.Style.STROKE
                    strokeWidth = st.strokeWidth * ((scaleX + scaleY) / 2f)
                    strokeCap = if (st.tool == "highlight") Paint.Cap.SQUARE else Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val p0 = st.points.first()
                val p1 = st.points.last()
                when (st.tool) {
                    "rect" -> canvas.drawRect(
                        minOf(p0.x, p1.x) * scaleX,
                        minOf(p0.y, p1.y) * scaleY,
                        maxOf(p0.x, p1.x) * scaleX,
                        maxOf(p0.y, p1.y) * scaleY,
                        paint
                    )
                    "circle" -> canvas.drawOval(
                        RectF(
                            minOf(p0.x, p1.x) * scaleX,
                            minOf(p0.y, p1.y) * scaleY,
                            maxOf(p0.x, p1.x) * scaleX,
                            maxOf(p0.y, p1.y) * scaleY
                        ),
                        paint
                    )
                    "line", "arrow" -> {
                        canvas.drawLine(p0.x * scaleX, p0.y * scaleY, p1.x * scaleX, p1.y * scaleY, paint)
                        if (st.tool == "arrow") {
                            val angle = atan2(((p1.y - p0.y) * scaleY).toDouble(), ((p1.x - p0.x) * scaleX).toDouble())
                            val head = 24f + paint.strokeWidth * 2f
                            canvas.drawLine(
                                p1.x * scaleX, p1.y * scaleY,
                                p1.x * scaleX - (head * cos(angle - Math.PI / 6)).toFloat(),
                                p1.y * scaleY - (head * sin(angle - Math.PI / 6)).toFloat(),
                                paint
                            )
                            canvas.drawLine(
                                p1.x * scaleX, p1.y * scaleY,
                                p1.x * scaleX - (head * cos(angle + Math.PI / 6)).toFloat(),
                                p1.y * scaleY - (head * sin(angle + Math.PI / 6)).toFloat(),
                                paint
                            )
                        }
                    }
                    else -> {
                        val path = AndroidPath().apply {
                            moveTo(p0.x * scaleX, p0.y * scaleY)
                            st.points.drop(1).forEach { lineTo(it.x * scaleX, it.y * scaleY) }
                        }
                        canvas.drawPath(path, paint)
                    }
                }
            }

            if (watermark.text.isNotBlank()) {
                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = watermark.color.copy(alpha = watermark.alpha).toArgb()
                    textSize = (pageW * 0.08f).coerceAtLeast(36f)
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                canvas.save()
                canvas.rotate(watermark.angleDeg, pageW / 2f, pageH / 2f)
                canvas.drawText(watermark.text, pageW / 2f, pageH / 2f, wmPaint)
                canvas.restore()
            }

            doc.finishPage(page)
            val safe = fileName.removeSuffix(".pdf").replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Annotated" }
            val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safe}_marked.pdf")
            FileOutputStream(out).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${out.name}" else "Saved: ${out.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun imagesToMultiPagePdf(
        context: Context,
        outputName: String,
        bitmaps: List<Bitmap>,
        applyScanFilter: Boolean,
        isRtl: Boolean
    ) {
        if (bitmaps.isEmpty()) return
        try {
            val doc = PdfDocument()
            val pageW = 595
            val pageH = 842
            val margin = 24f

            val scanPaint = if (applyScanFilter) {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    val cm = AndroidColorMatrix().apply { setSaturation(0f) }
                    val contrast = 1.45f
                    val translate = (-.5f * contrast + .5f) * 255f
                    val contrastMatrix = AndroidColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    cm.postConcat(contrastMatrix)
                    colorFilter = ColorMatrixColorFilter(cm)
                }
            } else null

            bitmaps.forEachIndexed { idx, bmp ->
                val info = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                val page = doc.startPage(info)
                val canvas = page.canvas
                canvas.drawColor(android.graphics.Color.WHITE)

                val availW = pageW - margin * 2
                val availH = pageH - margin * 2
                val scale = minOf(availW / bmp.width, availH / bmp.height)
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val left = (pageW - drawW) / 2f
                val top = (pageH - drawH) / 2f

                canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), scanPaint)
                doc.finishPage(page)
            }

            val safe = outputName.removeSuffix(".pdf").replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Images_PDF" }
            val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.pdf")
            FileOutputStream(out).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(
                context,
                if (isRtl) "فایل PDF ساخته شد: ${out.name}" else "Created PDF: ${out.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * دیالوگ رسم امضای دیجیتال با انتخاب رنگ جوهر
 */
@Composable
fun PdfSignatureDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onConfirm: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    var inkColor by remember { mutableStateOf(Color(0xFF111827)) }
    val sigStrokes = remember { mutableStateListOf<List<Offset>>() }
    var activePts by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var boxSize by remember { mutableStateOf(IntSize(600, 260)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "رسم امضای دیجیتال" else "Draw Signature",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "رنگ جوهر:" else "Ink:", color = palette.textMuted, fontSize = 12.sp)
                    listOf(
                        Color(0xFF111827),
                        Color(0xFF1D4ED8),
                        Color(0xFFB91C1C),
                        Color(0xFF15803D)
                    ).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    if (inkColor == c) 2.dp else 1.dp,
                                    if (inkColor == c) PdfExtraAccent else palette.border,
                                    CircleShape
                                )
                                .clickable { inkColor = c }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { sigStrokes.clear() }) {
                        Text(if (isRtl) "پاک" else "Clear", fontSize = 12.sp, color = palette.textMuted)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .onSizeChanged { boxSize = it }
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { start -> activePts = listOf(start) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activePts = activePts + change.position
                                    },
                                    onDragEnd = {
                                        if (activePts.size > 1) sigStrokes.add(activePts)
                                        activePts = emptyList()
                                    }
                                )
                            }
                    ) {
                        sigStrokes.forEach { pts ->
                            val path = Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                pts.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(path, inkColor, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        if (activePts.size > 1) {
                            val path = Path().apply {
                                moveTo(activePts.first().x, activePts.first().y)
                                activePts.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(path, inkColor, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bmp = Bitmap.createBitmap(
                        boxSize.width.coerceAtLeast(300),
                        boxSize.height.coerceAtLeast(150),
                        Bitmap.Config.ARGB_8888
                    )
                    val c = AndroidCanvas(bmp)
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = inkColor.toArgb()
                        style = Paint.Style.STROKE
                        strokeWidth = 5f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    sigStrokes.forEach { pts ->
                        if (pts.size > 1) {
                            val path = AndroidPath().apply {
                                moveTo(pts.first().x, pts.first().y)
                                pts.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            c.drawPath(path, p)
                        }
                    }
                    onConfirm(bmp)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PdfExtraAccent)
            ) {
                Text(if (isRtl) "درج امضا" else "Insert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "انصراف" else "Cancel", color = palette.textMuted)
            }
        }
    )
}

/**
 * دیالوگ انتخاب مهر آماده یا ساخت مهر سفارشی
 */
@Composable
fun PdfStampDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf(
        "APPROVED", "CONFIDENTIAL", "DRAFT", "URGENT",
        "تأیید شد", "محرمانه", "کپی برابر اصل", "باطل شد"
    )
    var customText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "درج مهر روی سند" else "Insert Stamp",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.height(170.dp)
                ) {
                    items(presets) { label ->
                        Surface(
                            onClick = {
                                onSelect(label)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(6.dp),
                            color = PdfExtraAccent.copy(alpha = 0.1f),
                            modifier = Modifier.border(1.dp, PdfExtraAccent, RoundedCornerShape(6.dp))
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = PdfExtraAccent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = customText,
                    onValueChange = { customText = it },
                    label = { Text(if (isRtl) "متن مهر دلخواه" else "Custom stamp text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (customText.isNotBlank()) onSelect(customText.trim())
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PdfExtraAccent)
            ) { Text(if (isRtl) "درج" else "Insert") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
            }
        }
    )
}

/**
 * دیالوگ تنظیمات پیشرفته واترمارک (متن، رنگ، شفافیت، زاویه)
 */
@Composable
fun PdfWatermarkDialog(
    current: PdfWatermarkConfig,
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (PdfWatermarkConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(current.text) }
    var color by remember { mutableStateOf(current.color) }
    var alpha by remember { mutableStateOf(current.alpha) }
    var angle by remember { mutableStateOf(current.angleDeg) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "تنظیمات واترمارک" else "Watermark Settings",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (isRtl) "متن واترمارک" else "Watermark text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        Color(0xFFB91C1C),
                        Color(0xFF185ABD),
                        Color(0xFF374151),
                        Color(0xFF107C41)
                    ).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    if (color == c) 2.dp else 1.dp,
                                    if (color == c) Color.White else palette.border,
                                    CircleShape
                                )
                                .clickable { color = c }
                        )
                    }
                }
                Text(
                    text = (if (isRtl) "شفافیت: " else "Opacity: ") + "${(alpha * 100).toInt()}%",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = alpha,
                    onValueChange = { alpha = it },
                    valueRange = 0.05f..0.6f,
                    colors = SliderDefaults.colors(thumbColor = PdfExtraAccent, activeTrackColor = PdfExtraAccent)
                )
                Text(
                    text = (if (isRtl) "زاویه: " else "Angle: ") + "${angle.toInt()}°",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = angle,
                    onValueChange = { angle = it },
                    valueRange = -60f..60f,
                    colors = SliderDefaults.colors(thumbColor = PdfExtraAccent, activeTrackColor = PdfExtraAccent)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(PdfWatermarkConfig(text.trim(), color, alpha, angle))
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PdfExtraAccent)
            ) { Text(if (isRtl) "اعمال" else "Apply") }
        },
        dismissButton = {
            TextButton(onClick = {
                onApply(PdfWatermarkConfig(text = ""))
                onDismiss()
            }) { Text(if (isRtl) "حذف" else "Clear", color = palette.textMuted) }
        }
    )
}

/**
 * دیالوگ انتخاب سریع صفحه برای فایل‌های چندصفحه‌ای
 */
@Composable
fun PdfPageJumpDialog(
    pageCount: Int,
    currentPage: Int,
    palette: AppPalette,
    isRtl: Boolean,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "پرش به صفحه ($pageCount صفحه)" else "Jump to Page ($pageCount pages)",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            )
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 260.dp)
            ) {
                items((0 until pageCount).toList()) { idx ->
                    val active = idx == currentPage
                    Surface(
                        onClick = {
                            onSelectPage(idx)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) PdfExtraAccent else palette.surface,
                        modifier = Modifier.border(
                            1.dp,
                            if (active) PdfExtraAccent else palette.border,
                            RoundedCornerShape(8.dp)
                        )
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                color = if (active) Color.White else palette.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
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
