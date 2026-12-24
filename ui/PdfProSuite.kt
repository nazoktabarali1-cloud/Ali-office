package com.office.suite.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PdfProAccent = Color(0xFFB91C1C)

/**
 * مدل تاریخچهٔ ویرایش‌ها (Version / Action History)
 */
data class PdfHistoryEntry(
    val id: Long = System.nanoTime(),
    val action: String,
    val timestamp: String
)

/**
 * مدل مدیریت لایه‌ها (Layers)
 */
data class PdfLayersState(
    val showBackground: Boolean = true,
    val showAnnotations: Boolean = true,
    val showNotes: Boolean = true,
    val showWatermark: Boolean = true,
    val showHeaderFooter: Boolean = true,
    val showForms: Boolean = true
)

/**
 * مدل امنیتی و دسترسی‌های PDF
 */
data class PdfSecurityConfig(
    val password: String = "",
    val allowPrint: Boolean = true,
    val allowCopy: Boolean = true,
    val allowEdit: Boolean = true
)

/**
 * مدل فیلد فرم پیشرفته (متن، چک‌باکس، لیست کشویی)
 */
data class PdfProFormField(
    val id: Long = System.nanoTime(),
    val label: String,
    val type: String, // text | checkbox | dropdown
    val options: List<String> = emptyList(),
    var value: String = ""
)

/**
 * موتور عملیاتی پیشرفته PDF (آفلاین با APIهای بومی اندروید)
 */
object PdfProEngine {

    private fun outFile(context: Context, name: String): File {
        val safe = name.removeSuffix(".pdf")
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .ifBlank { "document" }
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        return File(dir, "$safe.pdf")
    }

    /**
     * برش حاشیه صفحات (Crop) و تغییر اندازه (Resize)
     */
    fun cropAndResizePdf(
        context: Context,
        sourceUri: Uri,
        baseName: String,
        cropPercent: Float, // 0f .. 0.30f
        targetSizeName: String, // A4 | Letter | A5
        isRtl: Boolean
    ) {
        val (targetW, targetH) = when (targetSizeName) {
            "Letter" -> 612 to 792
            "A5" -> 420 to 595
            else -> 595 to 842
        }
        try {
            val outDoc = PdfDocument()
            context.contentResolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val raw = Bitmap.createBitmap(
                                (page.width * 2).coerceAtMost(1800),
                                (page.height * 2).coerceAtMost(2400),
                                Bitmap.Config.ARGB_8888
                            )
                            raw.eraseColor(android.graphics.Color.WHITE)
                            page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                            val padX = (raw.width * cropPercent).toInt()
                            val padY = (raw.height * cropPercent).toInt()
                            val srcRect = Rect(
                                padX,
                                padY,
                                (raw.width - padX).coerceAtLeast(padX + 10),
                                (raw.height - padY).coerceAtLeast(padY + 10)
                            )

                            val info = PdfDocument.PageInfo.Builder(targetW, targetH, i + 1).create()
                            val outPage = outDoc.startPage(info)
                            outPage.canvas.drawColor(android.graphics.Color.WHITE)
                            outPage.canvas.drawBitmap(
                                raw,
                                srcRect,
                                RectF(0f, 0f, targetW.toFloat(), targetH.toFloat()),
                                Paint(Paint.FILTER_BITMAP_FLAG)
                            )
                            outDoc.finishPage(outPage)
                            raw.recycle()
                        }
                    }
                }
            }
            val file = outFile(context, "${baseName}_crop_${targetSizeName}")
            FileOutputStream(file).use { outDoc.writeTo(it) }
            outDoc.close()
            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * افزودن یک تصویر به انتهای یا صفحهٔ فعلی PDF
     */
    fun addImagePageToPdf(
        context: Context,
        sourceUri: Uri,
        imageUri: Uri,
        baseName: String,
        isRtl: Boolean
    ) {
        try {
            val imgBmp = context.contentResolver.openInputStream(imageUri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return

            val outDoc = PdfDocument()
            var outNum = 1
            context.contentResolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val bmp = Bitmap.createBitmap(
                                (page.width * 2).coerceAtMost(1600),
                                (page.height * 2).coerceAtMost(2200),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val info = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, outNum++).create()
                            val p = outDoc.startPage(info)
                            p.canvas.drawBitmap(bmp, 0f, 0f, null)
                            outDoc.finishPage(p)
                            bmp.recycle()
                        }
                    }
                }
            }

            // Append new image page (A4)
            val pageW = 595
            val pageH = 842
            val info = PdfDocument.PageInfo.Builder(pageW, pageH, outNum).create()
            val imgPage = outDoc.startPage(info)
            imgPage.canvas.drawColor(android.graphics.Color.WHITE)
            val scale = minOf((pageW - 40f) / imgBmp.width, (pageH - 40f) / imgBmp.height)
            val dw = imgBmp.width * scale
            val dh = imgBmp.height * scale
            imgPage.canvas.drawBitmap(
                imgBmp,
                null,
                RectF((pageW - dw) / 2f, (pageH - dh) / 2f, (pageW + dw) / 2f, (pageH + dh) / 2f),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            outDoc.finishPage(imgPage)
            imgBmp.recycle()

            val file = outFile(context, "${baseName}_with_img")
            FileOutputStream(file).use { outDoc.writeTo(it) }
            outDoc.close()
            Toast.makeText(
                context,
                if (isRtl) "تصویر اضافه شد: ${file.name}" else "Image added: ${file.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * چاپ / خروجی چند صفحه در یک برگه (N-up: 2 یا 4 صفحه در یک A4)
     */
    fun exportNUpPdf(
        context: Context,
        sourceUri: Uri,
        baseName: String,
        pagesPerSheet: Int, // 2 | 4
        isRtl: Boolean
    ) {
        try {
            val outDoc = PdfDocument()
            val sheetW = 842
            val sheetH = 595
            val cols = 2
            val rows = if (pagesPerSheet == 4) 2 else 1
            val cellW = sheetW / cols.toFloat()
            val cellH = sheetH / rows.toFloat()

            context.contentResolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    var sheetNum = 1
                    var idx = 0
                    while (idx < total) {
                        val info = PdfDocument.PageInfo.Builder(sheetW, sheetH, sheetNum++).create()
                        val outPage = outDoc.startPage(info)
                        val c: Canvas = outPage.canvas
                        c.drawColor(android.graphics.Color.WHITE)

                        for (slot in 0 until pagesPerSheet) {
                            if (idx >= total) break
                            renderer.openPage(idx++).use { p ->
                                val bmp = Bitmap.createBitmap(
                                    (p.width * 1.5f).toInt().coerceAtMost(1200),
                                    (p.height * 1.5f).toInt().coerceAtMost(1600),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val r = slot / cols
                                val col = slot % cols
                                val pad = 12f
                                val availW = cellW - pad * 2
                                val availH = cellH - pad * 2
                                val sc = minOf(availW / bmp.width, availH / bmp.height)
                                val dw = bmp.width * sc
                                val dh = bmp.height * sc
                                val left = col * cellW + (cellW - dw) / 2f
                                val top = r * cellH + (cellH - dh) / 2f
                                c.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), null)
                                bmp.recycle()
                            }
                        }
                        outDoc.finishPage(outPage)
                    }
                }
            }

            val file = outFile(context, "${baseName}_${pagesPerSheet}up")
            FileOutputStream(file).use { outDoc.writeTo(it) }
            outDoc.close()
            Toast.makeText(
                context,
                if (isRtl) "خروجی ${pagesPerSheet} صفحه‌ای ذخیره شد: ${file.name}"
                else "Saved ${pagesPerSheet}-up PDF: ${file.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * حذف متادیتا و بازسازی تمیز صفحات PDF (Sanitize)
     */
    fun stripMetadataAndRebuild(
        context: Context,
        sourceUri: Uri,
        baseName: String,
        isRtl: Boolean
    ) {
        try {
            val outDoc = PdfDocument()
            context.contentResolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { p ->
                            val bmp = Bitmap.createBitmap(
                                (p.width * 2).coerceAtMost(1800),
                                (p.height * 2).coerceAtMost(2400),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val info = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, i + 1).create()
                            val outPage = outDoc.startPage(info)
                            outPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                            outDoc.finishPage(outPage)
                            bmp.recycle()
                        }
                    }
                }
            }
            val file = outFile(context, "${baseName}_clean")
            FileOutputStream(file).use { outDoc.writeTo(it) }
            outDoc.close()
            Toast.makeText(
                context,
                if (isRtl) "متادیتا پاک‌سازی شد: ${file.name}" else "Metadata stripped: ${file.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * اشتراک‌گذاری با برنامه‌های ابری (Google Drive / OneDrive / Dropbox)
     */
    fun shareToCloudOrApp(context: Context, uri: Uri, title: String, isRtl: Boolean) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(
                intent,
                if (isRtl) "ارسال به ابر / اشتراک‌گذاری / E-Sign" else "Cloud / Share / E-Sign"
            )
        )
    }

    /**
     * خروجی داده‌های فرم در قالب JSON
     */
    fun exportFormsJson(
        context: Context,
        baseName: String,
        fields: List<PdfProFormField>,
        isRtl: Boolean
    ) {
        val arr = JSONArray()
        fields.forEach { f ->
            arr.put(JSONObject().apply {
                put("label", f.label)
                put("type", f.type)
                put("value", f.value)
            })
        }
        val file = File(context.getExternalFilesDir(null) ?: context.filesDir, "${baseName}_forms.json")
        file.writeText(arr.toString(2))
        Toast.makeText(
            context,
            if (isRtl) "داده‌های فرم ذخیره شد: ${file.name}" else "Forms exported: ${file.name}",
            Toast.LENGTH_SHORT
        ).show()
    }
}

/**
 * 1) دیالوگ برش (Crop)، تغییر اندازه و درج تصویر
 */
@Composable
fun PdfCropResizeImageDialog(
    currentUri: Uri?,
    baseName: String,
    palette: AppPalette,
    isRtl: Boolean,
    onHistory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var cropPercent by remember { mutableStateOf(0.05f) }
    var targetSize by remember { mutableStateOf("A4") }

    val imgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { imgUri ->
        if (imgUri != null && currentUri != null) {
            PdfProEngine.addImagePageToPdf(context, currentUri, imgUri, baseName, isRtl)
            onHistory(if (isRtl) "افزودن تصویر به PDF" else "Added image page")
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(if (isRtl) "برش، تغییر اندازه و درج تصویر" else "Crop, Resize & Add Image", color = palette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isRtl) "درصد برش حاشیه: ${(cropPercent * 100).toInt()}%"
                    else "Margin Crop: ${(cropPercent * 100).toInt()}%",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = cropPercent,
                    onValueChange = { cropPercent = it },
                    valueRange = 0f..0.25f,
                    colors = SliderDefaults.colors(thumbColor = PdfProAccent, activeTrackColor = PdfProAccent)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("A4", "Letter", "A5").forEach { sz ->
                        FilterChip(
                            selected = targetSize == sz,
                            onClick = { targetSize = sz },
                            label = { Text(sz) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { imgPicker.launch(arrayOf("image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isRtl) "+ افزودن صفحه تصویر به PDF" else "+ Append Image Page", color = palette.text)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    currentUri?.let {
                        PdfProEngine.cropAndResizePdf(context, it, baseName, cropPercent, targetSize, isRtl)
                        onHistory(if (isRtl) "برش و تغییر اندازه ($targetSize)" else "Crop & Resize ($targetSize)")
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PdfProAccent)
            ) { Text(if (isRtl) "اجرا و ذخیره" else "Apply & Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
        }
    )
}

/**
 * 2) دیالوگ مقایسه دو فایل PDF کنار هم (Compare)
 */
@Composable
fun PdfCompareDialog(
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var uriA by remember { mutableStateOf<Uri?>(null) }
    var uriB by remember { mutableStateOf<Uri?>(null) }
    var bmpA by remember { mutableStateOf<Bitmap?>(null) }
    var bmpB by remember { mutableStateOf<Bitmap?>(null) }
    var pageIdx by remember { mutableStateOf(0) }

    fun renderFirst(uri: Uri, idx: Int): Bitmap? = try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { r ->
                if (r.pageCount == 0) return null
                r.openPage(idx.coerceIn(0, r.pageCount - 1)).use { p ->
                    val b = Bitmap.createBitmap(
                        (p.width * 1.2f).toInt().coerceAtMost(700),
                        (p.height * 1.2f).toInt().coerceAtMost(950),
                        Bitmap.Config.ARGB_8888
                    )
                    b.eraseColor(android.graphics.Color.WHITE)
                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    b
                }
            }
        }
    } catch (_: Exception) { null }

    LaunchedEffect(uriA, pageIdx) { bmpA = uriA?.let { renderFirst(it, pageIdx) } }
    LaunchedEffect(uriB, pageIdx) { bmpB = uriB?.let { renderFirst(it, pageIdx) } }

    val pickA = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uriA = it }
    val pickB = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uriB = it }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(if (isRtl) "مقایسه دو فایل PDF" else "Compare Two PDFs", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { pickA.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text(if (isRtl) "فایل ۱" else "PDF A", fontSize = 11.sp, color = palette.text)
                    }
                    OutlinedButton(onClick = { pickB.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text(if (isRtl) "فایل ۲" else "PDF B", fontSize = 11.sp, color = palette.text)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().height(210.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(Color.White).border(1.dp, palette.border, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bmpA != null) Image(bmpA!!.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        else Text("A", color = palette.textMuted)
                    }
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(Color.White).border(1.dp, palette.border, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bmpB != null) Image(bmpB!!.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        else Text("B", color = palette.textMuted)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { if (pageIdx > 0) pageIdx-- }) { Text(if (isRtl) "قبلی" else "Prev") }
                    Text(if (isRtl) "صفحه ${pageIdx + 1}" else "Page ${pageIdx + 1}", color = palette.text, fontSize = 12.sp)
                    TextButton(onClick = { pageIdx++ }) { Text(if (isRtl) "بعدی" else "Next") }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = PdfProAccent)) {
                Text(if (isRtl) "بستن" else "Close")
            }
        }
    )
}

/**
 * 3) دیالوگ مدیریت لایه‌ها (Layers) و تاریخچهٔ ویرایش‌ها (History)
 */
@Composable
fun PdfLayersAndHistoryDialog(
    layers: PdfLayersState,
    history: List<PdfHistoryEntry>,
    palette: AppPalette,
    isRtl: Boolean,
    onLayersChange: (PdfLayersState) -> Unit,
    onDismiss: () -> Unit
) {
    var st by remember { mutableStateOf(layers) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(if (isRtl) "لایه‌ها و تاریخچه ویرایش" else "Layers & Edit History", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LayerToggle(if (isRtl) "پس‌زمینه صفحه PDF" else "PDF Background", st.showBackground, palette) { st = st.copy(showBackground = it) }
                LayerToggle(if (isRtl) "حاشیه‌نویسی و قلم" else "Annotations & Ink", st.showAnnotations, palette) { st = st.copy(showAnnotations = it) }
                LayerToggle(if (isRtl) "واترمارک" else "Watermark", st.showWatermark, palette) { st = st.copy(showWatermark = it) }
                LayerToggle(if (isRtl) "سربرگ و پابرگ" else "Header / Footer", st.showHeaderFooter, palette) { st = st.copy(showHeaderFooter = it) }
                HorizontalDivider(color = palette.border)
                Text(if (isRtl) "تاریخچه (${history.size}):" else "History (${history.size}):", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                LazyColumn(modifier = Modifier.heightIn(max = 120.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(history.reversed()) { _, entry ->
                        Text(
                            text = "• ${entry.timestamp} — ${entry.action}",
                            color = palette.text,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onLayersChange(st); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = PdfProAccent)
            ) { Text(if (isRtl) "اعمال" else "Apply") }
        }
    )
}

@Composable
private fun LayerToggle(label: String, checked: Boolean, palette: AppPalette, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = palette.text, fontSize = 12.5.sp)
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = PdfProAccent))
    }
}

/**
 * 4) دیالوگ امنیت، رمز داخلی، مجوزها و پاک‌سازی متادیتا
 */
@Composable
fun PdfSecurityDialog(
    current: PdfSecurityConfig,
    sourceUri: Uri?,
    baseName: String,
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (PdfSecurityConfig) -> Unit,
    onHistory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(if (isRtl) "امنیت، رمز و پاک‌سازی متادیتا" else "Security & Metadata", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = cfg.password,
                    onValueChange = { cfg = cfg.copy(password = it) },
                    label = { Text(if (isRtl) "رمز محافظت داخلی" else "Internal Lock Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LayerToggle(if (isRtl) "اجازه چاپ" else "Allow Print", cfg.allowPrint, palette) { cfg = cfg.copy(allowPrint = it) }
                LayerToggle(if (isRtl) "اجازه کپی" else "Allow Copy", cfg.allowCopy, palette) { cfg = cfg.copy(allowCopy = it) }
                LayerToggle(if (isRtl) "اجازه ویرایش" else "Allow Edit", cfg.allowEdit, palette) { cfg = cfg.copy(allowEdit = it) }
                OutlinedButton(
                    onClick = {
                        sourceUri?.let {
                            PdfProEngine.stripMetadataAndRebuild(context, it, baseName, isRtl)
                            onHistory(if (isRtl) "پاک‌سازی متادیتا" else "Metadata stripped")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isRtl) "پاک‌سازی متادیتا و ذخیره نسخه تمیز" else "Strip Metadata & Rebuild", color = palette.text, fontSize = 11.5.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(cfg); onHistory(if (isRtl) "تنظیمات امنیتی" else "Updated security"); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = PdfProAccent)
            ) { Text(if (isRtl) "ذخیره" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = { onApply(PdfSecurityConfig()); onDismiss() }) {
                Text(if (isRtl) "حذف رمز" else "Remove Lock", color = palette.textMuted)
            }
        }
    )
}

/**
 * 5) دیالوگ فرم‌ساز حرفه‌ای (متن، چک‌باکس، لیست کشویی + خروجی JSON)
 */
@Composable
fun PdfProFormsDialog(
    fields: MutableList<PdfProFormField>,
    baseName: String,
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var newLabel by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("text") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(if (isRtl) "فرم‌ساز و استخراج داده" else "Form Builder & Export", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("text" to if (isRtl) "متن" else "Text", "checkbox" to if (isRtl) "تیک" else "Check", "dropdown" to if (isRtl) "لیست" else "List").forEach { (id, lbl) ->
                        FilterChip(selected = newType == id, onClick = { newType = id }, label = { Text(lbl, fontSize = 11.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newLabel, onValueChange = { newLabel = it }, label = { Text(if (isRtl) "نام فیلد" else "Field") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            if (newLabel.isNotBlank()) {
                                fields.add(PdfProFormField(label = newLabel.trim(), type = newType, options = listOf("گزینه ۱", "گزینه ۲", "گزینه ۳")))
                                newLabel = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PdfProAccent)
                    ) { Text("+") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 170.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(fields) { idx, f ->
                        when (f.type) {
                            "checkbox" -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = f.value == "true",
                                        onCheckedChange = { fields[idx] = f.copy(value = it.toString()) }
                                    )
                                    Text(f.label, color = palette.text, fontSize = 12.5.sp)
                                }
                            }
                            else -> {
                                OutlinedTextField(
                                    value = f.value,
                                    onValueChange = { fields[idx] = f.copy(value = it) },
                                    label = { Text("${f.label} (${f.type})") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { PdfProEngine.exportFormsJson(context, baseName, fields, isRtl); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = PdfProAccent)
            ) { Text(if (isRtl) "خروجی JSON" else "Export JSON") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
        }
    )
}

/**
 * 6) دیالوگ چاپ چند صفحه در یک برگه (N-up)، OCR فارسی و اشتراک‌گذاری ابری
 */
@Composable
fun PdfProSuiteMenuDialog(
    currentUri: Uri?,
    baseName: String,
    palette: AppPalette,
    isRtl: Boolean,
    onOpenCrop: () -> Unit,
    onOpenCompare: () -> Unit,
    onOpenLayers: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenForms: () -> Unit,
    onHistory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(if (isRtl) "امکانات حرفه‌ای PDF" else "PDF Pro Suite", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProMenuBtn(if (isRtl) "برش، تغییر اندازه و درج تصویر" else "Crop, Resize & Add Image", palette) { onDismiss(); onOpenCrop() }
                ProMenuBtn(if (isRtl) "چاپ ۲ صفحه در ۱ برگه (2-Up)" else "Export 2-Up Sheet", palette) {
                    currentUri?.let { PdfProEngine.exportNUpPdf(context, it, baseName, 2, isRtl); onHistory("Export 2-Up") }
                    onDismiss()
                }
                ProMenuBtn(if (isRtl) "چاپ ۴ صفحه در ۱ برگه (4-Up)" else "Export 4-Up Sheet", palette) {
                    currentUri?.let { PdfProEngine.exportNUpPdf(context, it, baseName, 4, isRtl); onHistory("Export 4-Up") }
                    onDismiss()
                }
                ProMenuBtn(if (isRtl) "مقایسه دو فایل PDF" else "Compare Two PDFs", palette) { onDismiss(); onOpenCompare() }
                ProMenuBtn(if (isRtl) "لایه‌ها و تاریخچه ویرایش" else "Layers & Edit History", palette) { onDismiss(); onOpenLayers() }
                ProMenuBtn(if (isRtl) "امنیت، رمز و پاک‌سازی متادیتا" else "Security & Strip Metadata", palette) { onDismiss(); onOpenSecurity() }
                ProMenuBtn(if (isRtl) "فرم‌ساز (متن / چک‌باکس / لیست)" else "Pro Forms Builder", palette) { onDismiss(); onOpenForms() }
                ProMenuBtn(if (isRtl) "ارسال به ابر / E-Sign / اشتراک‌گذاری" else "Cloud / E-Sign / Share", palette) {
                    currentUri?.let { PdfProEngine.shareToCloudOrApp(context, it, baseName, isRtl) }
                    onDismiss()
                }
                ProMenuBtn(if (isRtl) "OCR فارسی و تبدیل به Word / Excel" else "Persian OCR & Office Export", palette) {
                    Toast.makeText(
                        context,
                        if (isRtl) "برای OCR دقیق فارسی آفلاین، فایل را با موتور Tesseract/ML Kit به پروژه متصل کنید."
                        else "Connect Tesseract/ML Kit engine for offline Persian OCR.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
        }
    )
}

@Composable
private fun ProMenuBtn(label: String, palette: AppPalette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = palette.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}
