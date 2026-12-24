package com.office.suite.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.io.File
import java.io.FileOutputStream

private val PdfMobAccent = Color(0xFFB91C1C)

/**
 * نشانک (Bookmark) برای پرش سریع به یک صفحه خاص
 */
data class PdfBookmark(
    val id: Long = System.nanoTime(),
    val pageIndex: Int,
    val title: String
)

/**
 * آیتم صفحه برای مدیریت ترتیب، چرخش و حذف صفحات
 */
data class PdfPageItem(
    val originalIndex: Int,
    val rotationDeg: Float = 0f,
    val thumbnail: Bitmap? = null
)

/**
 * تنظیمات مطالعه و نمایش PDF روی صفحه‌نمایش گوشی
 */
data class PdfReadingConfig(
    val colorMode: String = "normal", // normal | night | sepia | contrast
    val dimLevel: Float = 0f,         // 0.0 .. 0.55
    val fitWidth: Boolean = true,
    val showPageBadge: Boolean = true
) {
    fun buildColorFilter(): ColorFilter? = when (colorMode) {
        "night" -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        "sepia" -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.95f, 0f, 0f, 0f, 12f,
                    0f, 0.88f, 0f, 0f, 4f,
                    0f, 0f, 0.72f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        "contrast" -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1.35f, 0f, 0f, 0f, -45f,
                    0f, 1.35f, 0f, 0f, -45f,
                    0f, 0f, 1.35f, 0f, -45f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        else -> null
    }
}

/**
 * موتور آفلاین تقسیم (Split)، استخراج بازه و ذخیرهٔ PDF بازآرایی‌شده
 */
object PdfMergeSplitEngine {

    fun splitRangeToNewPdf(
        context: Context,
        sourceUri: Uri,
        outputBaseName: String,
        fromPage1Based: Int,
        toPage1Based: Int,
        isRtl: Boolean
    ) {
        try {
            val pfd = context.contentResolver.openFileDescriptor(sourceUri, "r") ?: return
            val doc = PdfDocument()

            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val total = renderer.pageCount
                    if (total == 0) return
                    val start = (fromPage1Based - 1).coerceIn(0, total - 1)
                    val end = (toPage1Based - 1).coerceIn(start, total - 1)

                    var outPageNum = 1
                    for (i in start..end) {
                        renderer.openPage(i).use { page ->
                            val bmp = Bitmap.createBitmap(
                                (page.width * 2).coerceAtMost(1800),
                                (page.height * 2).coerceAtMost(2400),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                            val info = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, outPageNum++).create()
                            val outPage = doc.startPage(info)
                            outPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                            doc.finishPage(outPage)
                            bmp.recycle()
                        }
                    }
                }
            }

            val safe = outputBaseName.removeSuffix(".pdf")
                .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
                .ifBlank { "Split" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safe}_p${fromPage1Based}-${toPage1Based}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(
                context,
                if (isRtl) "فایل جدید ساخته شد: ${outFile.name}" else "Created: ${outFile.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportReorderedPdf(
        context: Context,
        sourceUri: Uri,
        outputBaseName: String,
        pages: List<PdfPageItem>,
        isRtl: Boolean
    ) {
        if (pages.isEmpty()) return
        try {
            val pfd = context.contentResolver.openFileDescriptor(sourceUri, "r") ?: return
            val doc = PdfDocument()

            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    pages.forEachIndexed { idx, item ->
                        if (item.originalIndex !in 0 until renderer.pageCount) return@forEachIndexed
                        renderer.openPage(item.originalIndex).use { page ->
                            val rawBmp = Bitmap.createBitmap(
                                (page.width * 2).coerceAtMost(1600),
                                (page.height * 2).coerceAtMost(2200),
                                Bitmap.Config.ARGB_8888
                            )
                            rawBmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(rawBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                            val finalBmp = if (item.rotationDeg != 0f) {
                                val matrix = Matrix().apply { postRotate(item.rotationDeg) }
                                Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                                    .also { if (it !== rawBmp) rawBmp.recycle() }
                            } else rawBmp

                            val info = PdfDocument.PageInfo.Builder(finalBmp.width, finalBmp.height, idx + 1).create()
                            val outPage = doc.startPage(info)
                            val c: AndroidCanvas = outPage.canvas
                            c.drawBitmap(finalBmp, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                            doc.finishPage(outPage)
                            finalBmp.recycle()
                        }
                    }
                }
            }

            val safe = outputBaseName.removeSuffix(".pdf")
                .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
                .ifBlank { "Organized" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safe}_organized.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(
                context,
                if (isRtl) "نسخه مرتب‌شده ذخیره شد: ${outFile.name}" else "Saved: ${outFile.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * 1) دیالوگ مدیریت و مرتب‌سازی صفحات PDF (جابه‌جایی، چرخش، کپی، حذف و ذخیره)
 */
@Composable
fun PdfPageManagerDialog(
    pages: MutableList<PdfPageItem>,
    palette: AppPalette,
    isRtl: Boolean,
    onSelectPage: (Int) -> Unit,
    onExportOrganized: (List<PdfPageItem>) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "مدیریت صفحات (${pages.size} صفحه)" else "Manage Pages (${pages.size})",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            )
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 330.dp)
            ) {
                itemsIndexed(pages) { idx, item ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.75f)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.White)
                                .clickable {
                                    onSelectPage(item.originalIndex)
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.thumbnail != null) {
                                Image(
                                    bitmap = item.thumbnail.asImageBitmap(),
                                    contentDescription = "Page ${idx + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = "${item.originalIndex + 1}",
                                    color = PdfMobAccent,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = PdfMobAccent,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "↑",
                                color = if (idx > 0) palette.text else palette.textMuted.copy(alpha = 0.35f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(enabled = idx > 0) {
                                        val tmp = pages[idx]
                                        pages[idx] = pages[idx - 1]
                                        pages[idx - 1] = tmp
                                    }
                                    .padding(horizontal = 3.dp)
                            )
                            Text(
                                "↓",
                                color = if (idx < pages.lastIndex) palette.text else palette.textMuted.copy(alpha = 0.35f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(enabled = idx < pages.lastIndex) {
                                        val tmp = pages[idx]
                                        pages[idx] = pages[idx + 1]
                                        pages[idx + 1] = tmp
                                    }
                                    .padding(horizontal = 3.dp)
                            )
                            Text(
                                "↻",
                                color = PdfMobAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable {
                                        pages[idx] = item.copy(rotationDeg = (item.rotationDeg + 90f) % 360f)
                                    }
                                    .padding(horizontal = 3.dp)
                            )
                            Text(
                                "⧉",
                                color = palette.text,
                                fontSize = 11.5.sp,
                                modifier = Modifier
                                    .clickable {
                                        pages.add(idx + 1, item.copy())
                                    }
                                    .padding(horizontal = 3.dp)
                            )
                            Text(
                                "✕",
                                color = if (pages.size > 1) Color(0xFFEF4444) else palette.textMuted.copy(alpha = 0.35f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(enabled = pages.size > 1) {
                                        pages.removeAt(idx)
                                    }
                                    .padding(horizontal = 3.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onExportOrganized(pages.toList())
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PdfMobAccent)
            ) {
                Text(if (isRtl) "ذخیره نسخه جدید" else "Save Organized")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
            }
        }
    )
}

/**
 * 2) دیالوگ نشانک‌ها (Bookmarks)
 */
@Composable
fun PdfBookmarksDialog(
    bookmarks: MutableList<PdfBookmark>,
    currentPageIndex: Int,
    palette: AppPalette,
    isRtl: Boolean,
    onJumpToPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var titleDraft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "نشانک‌های صفحات" else "Bookmarks",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    singleLine = true,
                    label = {
                        Text(
                            if (isRtl) "عنوان برای صفحه ${currentPageIndex + 1}"
                            else "Label for page ${currentPageIndex + 1}"
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val label = titleDraft.trim().ifBlank {
                            if (isRtl) "صفحه ${currentPageIndex + 1}" else "Page ${currentPageIndex + 1}"
                        }
                        bookmarks.add(PdfBookmark(pageIndex = currentPageIndex, title = label))
                        titleDraft = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfMobAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isRtl) "+ نشانک‌گذاری صفحه فعلی" else "+ Bookmark Current Page")
                }

                if (bookmarks.isEmpty()) {
                    Text(
                        if (isRtl) "هنوز نشانکی ثبت نشده است." else "No bookmarks yet.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(max = 200.dp)
                    ) {
                        itemsIndexed(bookmarks) { idx, bm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surface)
                                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                    .clickable {
                                        onJumpToPage(bm.pageIndex)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bm.title,
                                        color = palette.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isRtl) "صفحه ${bm.pageIndex + 1}" else "Page ${bm.pageIndex + 1}",
                                        color = PdfMobAccent,
                                        fontSize = 10.5.sp
                                    )
                                }
                                Text(
                                    text = "✕",
                                    color = palette.textMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clickable { bookmarks.removeAt(idx) }
                                        .padding(horizontal = 6.dp)
                                )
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
 * 3) دیالوگ تنظیمات خواندن و راحتی چشم در گوشی
 */
@Composable
fun PdfReadingSettingsDialog(
    current: PdfReadingConfig,
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (PdfReadingConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var cfg by remember { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "تنظیمات مطالعه در گوشی" else "Mobile Reading Settings",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isRtl) "فیلتر رنگی:" else "Color Filter:", color = palette.textMuted, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "normal" to if (isRtl) "عادی" else "Normal",
                        "night" to if (isRtl) "شب" else "Night",
                        "sepia" to if (isRtl) "سپیا" else "Sepia",
                        "contrast" to if (isRtl) "کنتراست" else "Contrast"
                    ).forEach { (id, label) ->
                        val active = cfg.colorMode == id
                        Surface(
                            onClick = { cfg = cfg.copy(colorMode = id) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) PdfMobAccent.copy(alpha = 0.25f) else palette.surface,
                            modifier = Modifier.border(
                                1.dp,
                                if (active) PdfMobAccent else palette.border,
                                RoundedCornerShape(6.dp)
                            )
                        ) {
                            Text(
                                text = label,
                                color = if (active) PdfMobAccent else palette.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Text(
                    text = (if (isRtl) "کاهش نور صفحه: " else "Dim Overlay: ") + "${(cfg.dimLevel * 100).toInt()}%",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = cfg.dimLevel,
                    onValueChange = { cfg = cfg.copy(dimLevel = it) },
                    valueRange = 0f..0.55f,
                    colors = SliderDefaults.colors(thumbColor = PdfMobAccent, activeTrackColor = PdfMobAccent)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = cfg.fitWidth,
                        onCheckedChange = { cfg = cfg.copy(fitWidth = it) },
                        colors = CheckboxDefaults.colors(checkedColor = PdfMobAccent)
                    )
                    Text(if (isRtl) "تطبیق با عرض صفحه گوشی" else "Fit to screen width", color = palette.text, fontSize = 12.5.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = cfg.showPageBadge,
                        onCheckedChange = { cfg = cfg.copy(showPageBadge = it) },
                        colors = CheckboxDefaults.colors(checkedColor = PdfMobAccent)
                    )
                    Text(if (isRtl) "نمایش شماره صفحه روی سند" else "Show page number badge", color = palette.text, fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(cfg); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = PdfMobAccent)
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
 * 4) دیالوگ تقسیم / استخراج بازه‌ای از صفحات به یک فایل PDF جدید
 */
@Composable
fun PdfSplitDialog(
    pageCount: Int,
    palette: AppPalette,
    isRtl: Boolean,
    onSplit: (fromPage: Int, toPage: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var fromText by remember { mutableStateOf("1") }
    var toText by remember { mutableStateOf(pageCount.coerceAtLeast(1).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "تقسیم / استخراج صفحات" else "Split / Extract Pages",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isRtl) "کل صفحات فایل: $pageCount" else "Total pages: $pageCount",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fromText,
                        onValueChange = { fromText = it.filter(Char::isDigit) },
                        label = { Text(if (isRtl) "از صفحه" else "From") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = toText,
                        onValueChange = { toText = it.filter(Char::isDigit) },
                        label = { Text(if (isRtl) "تا صفحه" else "To") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val f = (fromText.toIntOrNull() ?: 1).coerceIn(1, pageCount.coerceAtLeast(1))
                    val t = (toText.toIntOrNull() ?: f).coerceIn(f, pageCount.coerceAtLeast(1))
                    onSplit(f, t)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PdfMobAccent)
            ) {
                Text(if (isRtl) "استخراج PDF" else "Extract PDF")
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
 * 5) دیالوگ اطلاعات فایل و قفل داخلی فقط‌خواندنی / رمز
 */
@Composable
fun PdfInfoAndLockDialog(
    fileName: String,
    pageCount: Int,
    markCount: Int,
    bookmarkCount: Int,
    isLocked: Boolean,
    palette: AppPalette,
    isRtl: Boolean,
    onToggleLock: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (isRtl) "اطلاعات سند و قفل" else "Document Info & Lock",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PdfMetaRow(if (isRtl) "نام فایل" else "File", fileName, palette)
                PdfMetaRow(if (isRtl) "تعداد صفحات" else "Pages", pageCount.toString(), palette)
                PdfMetaRow(if (isRtl) "علامت‌گذاری‌ها" else "Annotations", markCount.toString(), palette)
                PdfMetaRow(if (isRtl) "نشانک‌ها" else "Bookmarks", bookmarkCount.toString(), palette)
                HorizontalDivider(color = palette.border)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isRtl) "قفل ویرایش / فقط‌خواندنی" else "Read-only Lock",
                        color = palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = isLocked,
                        onCheckedChange = onToggleLock,
                        colors = SwitchDefaults.colors(checkedTrackColor = PdfMobAccent)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = PdfMobAccent)
            ) { Text(if (isRtl) "تأیید" else "OK") }
        }
    )
}

@Composable
private fun PdfMetaRow(label: String, value: String, palette: AppPalette) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = palette.textMuted, fontSize = 12.5.sp)
        Text(
            text = value,
            color = palette.text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
