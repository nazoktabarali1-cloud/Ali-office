package com.office.suite.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PdfAccent = Color(0xFFB91C1C)

@Composable
fun PdfScreen(
    palette: AppPalette,
    isRtl: Boolean,
    initialUri: Uri? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeRibbonTab by remember { mutableStateOf("Home") }
    var currentUri by remember { mutableStateOf<Uri?>(initialUri) }
    var docName by remember { mutableStateOf(if (isRtl) "سند PDF" else "PDF Document") }
    var pageCount by remember { mutableStateOf(0) }
    var currentPageIndex by remember { mutableStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // View & Reading states
    var zoom by remember { mutableStateOf(1f) }
    var rotationDeg by remember { mutableStateOf(0f) }
    var fullScreen by remember { mutableStateOf(false) }
    var readingConfig by remember { mutableStateOf(PdfReadingConfig()) }
    var isLocked by remember { mutableStateOf(false) }
    var currentPdfPassword by remember { mutableStateOf("") }

    // Pro Suite states
    var proLayers by remember { mutableStateOf(PdfLayersState()) }
    var proSecurity by remember { mutableStateOf(PdfSecurityConfig()) }
    val proHistory = remember { mutableStateListOf<PdfHistoryEntry>() }
    val proFormFields = remember { mutableStateListOf<PdfProFormField>() }

    // Annotation states
    var toolMode by remember { mutableStateOf("select") } // select | highlight | pen | rect | circle | line | arrow | redact
    var strokeColor by remember { mutableStateOf(Color(0xFFFACC15)) }
    var strokeWidth by remember { mutableStateOf(6f) }
    val pageStrokesMap = remember { mutableStateMapOf<Int, MutableList<PdfExtraStroke>>() }
    val redoStrokesMap = remember { mutableStateMapOf<Int, MutableList<PdfExtraStroke>>() }
    var canvasSize by remember { mutableStateOf(IntSize(600, 800)) }

    // Extras: Watermark, Bookmarks, Header/Footer, Notes, Pages
    var watermarkConfig by remember { mutableStateOf(PdfWatermarkConfig()) }
    var headerText by remember { mutableStateOf("") }
    var footerText by remember { mutableStateOf("") }
    var showPageNumbers by remember { mutableStateOf(true) }
    var noteDraft by remember { mutableStateOf("") }
    val notesList = remember { mutableStateListOf<Pair<Int, String>>() }
    val bookmarks = remember { mutableStateListOf<PdfBookmark>() }
    val pageItems = remember { mutableStateListOf<PdfPageItem>() }
    var activeStamp by remember { mutableStateOf<String?>(null) }
    var signatureBmp by remember { mutableStateOf<Bitmap?>(null) }

    // Standard Dialog flags
    var showJumpDialog by remember { mutableStateOf(false) }
    var showPageMgrDialog by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showReadingDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var showStampDialog by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showHeaderFooterDialog by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var compressQuality by remember { mutableStateOf(72f) }

    // Pro Suite Dialog flags
    var showProMenu by remember { mutableStateOf(false) }
    var showCropDialog by remember { mutableStateOf(false) }
    var showCompareDialog by remember { mutableStateOf(false) }
    var showLayersDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showProFormsDialog by remember { mutableStateOf(false) }

    // Heavy Engine Dialog flags
    var showSearchDialog by remember { mutableStateOf(false) }
    var showOutlineDialog by remember { mutableStateOf(false) }
    var showEncryptDecryptDialog by remember { mutableStateOf(false) }
    var showAcroFormDialog by remember { mutableStateOf(false) }
    var showOcrDialog by remember { mutableStateOf(false) }

    fun addHistory(action: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        proHistory.add(PdfHistoryEntry(action = action, timestamp = ts))
    }

    LaunchedEffect(initialUri) {
        if (initialUri != null && initialUri != currentUri) {
            currentUri = initialUri
            currentPageIndex = 0
            addHistory(if (isRtl) "بازکردن فایل از سیستم" else "Opened from system")
        }
    }

    LaunchedEffect(currentUri, currentPageIndex) {
        val uri = currentUri ?: return@LaunchedEffect
        try {
            docName = uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                    if (pageItems.isEmpty() || pageItems.size != renderer.pageCount) {
                        pageItems.clear()
                        for (i in 0 until renderer.pageCount) {
                            pageItems.add(PdfPageItem(originalIndex = i))
                        }
                    }
                    if (renderer.pageCount > 0) {
                        val safeIdx = currentPageIndex.coerceIn(0, renderer.pageCount - 1)
                        currentPageIndex = safeIdx
                        renderer.openPage(safeIdx).use { page ->
                            val scale = 2.0f
                            val w = (page.width * scale).toInt().coerceIn(300, 1800)
                            val h = (page.height * scale).toInt().coerceIn(300, 2400)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pageBitmap = bmp
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            pageItems.clear()
            pageStrokesMap.clear()
            currentPageIndex = 0
            currentUri = uri
            addHistory(if (isRtl) "بازکردن PDF جدید" else "Opened PDF")
        }
    }

    val mergeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.size >= 2) {
            try {
                val outDoc = PdfDocument()
                var num = 1
                uris.forEach { u ->
                    context.contentResolver.openFileDescriptor(u, "r")?.use { pfd ->
                        PdfRenderer(pfd).use { r ->
                            for (i in 0 until r.pageCount) {
                                r.openPage(i).use { p ->
                                    val b = Bitmap.createBitmap(
                                        (p.width * 2).coerceAtMost(1600),
                                        (p.height * 2).coerceAtMost(2200),
                                        Bitmap.Config.ARGB_8888
                                    )
                                    b.eraseColor(android.graphics.Color.WHITE)
                                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    val info = PdfDocument.PageInfo.Builder(b.width, b.height, num++).create()
                                    val outPage = outDoc.startPage(info)
                                    outPage.canvas.drawBitmap(b, 0f, 0f, null)
                                    outDoc.finishPage(outPage)
                                    b.recycle()
                                }
                            }
                        }
                    }
                }
                val dir = context.getExternalFilesDir(null) ?: context.filesDir
                val outFile = File(dir, "merged_${System.currentTimeMillis()}.pdf")
                FileOutputStream(outFile).use { outDoc.writeTo(it) }
                outDoc.close()
                addHistory(if (isRtl) "ادغام ${uris.size} فایل PDF" else "Merged ${uris.size} PDFs")
                Toast.makeText(
                    context,
                    if (isRtl) "ادغام شد: ${outFile.name}" else "Merged: ${outFile.name}",
                    Toast.LENGTH_SHORT
                ).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun currentStrokes(): MutableList<PdfExtraStroke> =
        pageStrokesMap.getOrPut(currentPageIndex) { mutableStateListOf() }

    fun createBlankPdf() {
        try {
            val doc = PdfDocument()
            val info = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(info)
            val canvas: Canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.BLACK
                textSize = 20f
                isFakeBoldText = true
            }
            canvas.drawText(if (isRtl) "Ali Office — سند جدید PDF" else "Ali Office — New PDF", 48f, 80f, p)
            doc.finishPage(page)
            val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "New_Document.pdf")
            FileOutputStream(out).use { doc.writeTo(it) }
            doc.close()
            pageItems.clear()
            currentPageIndex = 0
            currentUri = Uri.fromFile(out)
            addHistory(if (isRtl) "ساخت PDF جدید" else "Created new PDF")
            Toast.makeText(context, if (isRtl) "سند جدید ساخته شد" else "Created New PDF", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun printCurrentPdf() {
        val uri = currentUri ?: return
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: android.os.Bundle?
            ) {
                val info = PrintDocumentInfo.Builder(docName)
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
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print("AliOffice-$docName", adapter, PrintAttributes.Builder().build())
    }

    fun exportCompressedPdf(quality: Int) {
        val uri = currentUri ?: return
        try {
            val outDoc = PdfDocument()
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val scale = (quality / 100f).coerceIn(0.45f, 1.0f) * 1.4f
                            val w = (page.width * scale).toInt().coerceAtLeast(300)
                            val h = (page.height * scale).toInt().coerceAtLeast(400)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val baos = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                            val compressedBytes = baos.toByteArray()
                            val compressedBmp = BitmapFactory.decodeByteArray(compressedBytes, 0, compressedBytes.size)
                            bmp.recycle()

                            val info = PdfDocument.PageInfo.Builder(compressedBmp.width, compressedBmp.height, i + 1).create()
                            val outPage = outDoc.startPage(info)
                            outPage.canvas.drawBitmap(compressedBmp, 0f, 0f, null)
                            outDoc.finishPage(outPage)
                            compressedBmp.recycle()
                        }
                    }
                }
            }
            val safe = docName.removeSuffix(".pdf").replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "doc" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safe}_compressed.pdf")
            FileOutputStream(outFile).use { outDoc.writeTo(it) }
            outDoc.close()
            addHistory(if (isRtl) "فشرده‌سازی ($quality%)" else "Compressed ($quality%)")
            Toast.makeText(
                context,
                if (isRtl) "فشرده شد: ${outFile.name}" else "Compressed: ${outFile.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportPageAsImage(format: Bitmap.CompressFormat, ext: String) {
        val bmp = pageBitmap ?: return
        try {
            val safe = docName.removeSuffix(".pdf").replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "page" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safe}_p${currentPageIndex + 1}.$ext")
            FileOutputStream(outFile).use { bmp.compress(format, 95, it) }
            addHistory(if (isRtl) "خروجی تصویر $ext" else "Exported $ext")
            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${outFile.name}" else "Saved: ${outFile.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val activeStrokes = currentStrokes()
    val totalMarksCount = pageStrokesMap.values.sumOf { it.size } + notesList.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        if (!fullScreen) {
            // Quick Access Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(1.dp, palette.border)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = docName,
                    color = palette.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showSearchDialog = true }, enabled = currentUri != null, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = palette.text, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Open", tint = palette.text, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            if (activeStrokes.isNotEmpty() && !isLocked) {
                                val r = redoStrokesMap.getOrPut(currentPageIndex) { mutableStateListOf() }
                                r.add(activeStrokes.removeAt(activeStrokes.lastIndex))
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Undo, contentDescription = "Undo", tint = palette.text, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { currentUri?.let { PdfProEngine.shareToCloudOrApp(context, it, docName, isRtl) } },
                        enabled = currentUri != null,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = palette.text, modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = {
                            val bmp = pageBitmap ?: return@IconButton
                            PdfExportEngine.saveAnnotatedPageToPdf(
                                context = context,
                                fileName = docName,
                                sourceBitmap = bmp,
                                canvasSize = canvasSize,
                                strokes = activeStrokes,
                                watermark = watermarkConfig,
                                isRtl = isRtl
                            )
                            addHistory(if (isRtl) "ذخیره صفحه حاشیه‌نویسی‌شده" else "Saved annotated page")
                        },
                        enabled = pageBitmap != null,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save", tint = PdfAccent, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { fullScreen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", tint = palette.text, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Ribbon Tabs
            val tabs = listOf("Home", "Annotate", "Pages", "Tools")
            val labelsFa = mapOf(
                "Home" to "خانه",
                "Annotate" to "حاشیه‌نویسی",
                "Pages" to "صفحات",
                "Tools" to "ابزارها"
            )
            TabRow(
                selectedTabIndex = tabs.indexOf(activeRibbonTab).coerceAtLeast(0),
                containerColor = palette.surface,
                contentColor = PdfAccent
            ) {
                tabs.forEach { tab ->
                    val selected = activeRibbonTab == tab
                    Tab(
                        selected = selected,
                        onClick = { activeRibbonTab = tab },
                        text = {
                            Text(
                                text = if (isRtl) labelsFa[tab] ?: tab else tab,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) PdfAccent else palette.textMuted
                            )
                        }
                    )
                }
            }

            // Ribbon Content
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.card)
                    .border(1.dp, palette.border)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (activeRibbonTab) {
                    "Home" -> {
                        PdfChip(if (isRtl) "بازکردن PDF" else "Open PDF", false, palette) {
                            openPdfLauncher.launch(arrayOf("application/pdf"))
                        }
                        PdfChip(if (isRtl) "ساخت PDF" else "New PDF", false, palette) { createBlankPdf() }
                        PdfChip(if (isRtl) "جستجوی متن" else "Search", false, palette) { showSearchDialog = true }
                        PdfChip(if (isRtl) "فهرست مطالب" else "Outline", false, palette) { showOutlineDialog = true }
                        PdfChip(if (isRtl) "نشانک‌ها" else "Bookmarks", bookmarks.isNotEmpty(), palette) { showBookmarksDialog = true }
                        PdfChip(if (isRtl) "حالت مطالعه" else "Reading", false, palette) { showReadingDialog = true }
                        PdfChip(if (isRtl) "پرش صفحه" else "Jump", false, palette) { showJumpDialog = true }
                        PdfChip(if (isRtl) "چاپ" else "Print", false, palette) { printCurrentPdf() }
                        PdfChip(if (isRtl) "اطلاعات/قفل" else "Info/Lock", isLocked, palette) { showInfoDialog = true }
                    }
                    "Annotate" -> {
                        PdfChip(if (isRtl) "انتخاب/سوایپ" else "Swipe", toolMode == "select", palette) { toolMode = "select" }
                        PdfChip(if (isRtl) "هایلایت" else "Highlight", toolMode == "highlight", palette) { toolMode = "highlight"; strokeColor = Color(0xFFFACC15) }
                        PdfChip(if (isRtl) "قلم" else "Pen", toolMode == "pen", palette) { toolMode = "pen"; strokeColor = Color(0xFFDC2626) }
                        PdfChip(if (isRtl) "مستطیل" else "Rect", toolMode == "rect", palette) { toolMode = "rect" }
                        PdfChip(if (isRtl) "بیضی" else "Oval", toolMode == "circle", palette) { toolMode = "circle" }
                        PdfChip(if (isRtl) "خط" else "Line", toolMode == "line", palette) { toolMode = "line" }
                        PdfChip(if (isRtl) "فلش" else "Arrow", toolMode == "arrow", palette) { toolMode = "arrow" }
                        PdfChip(if (isRtl) "سانسور (Redact)" else "Redact", toolMode == "redact", palette) { toolMode = "redact"; strokeColor = Color.Black }
                        PdfChip(if (isRtl) "امضا" else "Sign", false, palette) { showSignatureDialog = true }
                        PdfChip(if (isRtl) "مهر" else "Stamp", false, palette) { showStampDialog = true }
                        PdfChip(if (isRtl) "+ یادداشت" else "+ Note", false, palette) { showNoteDialog = true }
                        PdfChip(if (isRtl) "لایه‌ها" else "Layers", false, palette) { showLayersDialog = true }
                        PdfChip(if (isRtl) "پاک‌کردن صفحه" else "Clear Page", false, palette) { activeStrokes.clear() }
                    }
                    "Pages" -> {
                        PdfChip(if (isRtl) "مدیریت صفحات" else "Organize", false, palette) { showPageMgrDialog = true }
                        PdfChip(if (isRtl) "برش/تغییر اندازه" else "Crop/Resize", false, palette) { showCropDialog = true }
                        PdfChip(if (isRtl) "تقسیم/استخراج" else "Split", false, palette) { showSplitDialog = true }
                        PdfChip(if (isRtl) "ادغام PDFها" else "Merge", false, palette) { mergeLauncher.launch(arrayOf("application/pdf")) }
                        PdfChip(if (isRtl) "چرخش 90°" else "Rotate 90°", false, palette) { rotationDeg = (rotationDeg + 90f) % 360f }
                        PdfChip(if (isRtl) "سربرگ/پابرگ" else "Header/Footer", false, palette) { showHeaderFooterDialog = true }
                        PdfChip(if (isRtl) "شماره‌صفحه" else "Page #", showPageNumbers, palette) { showPageNumbers = !showPageNumbers }
                        PdfChip("−", false, palette) { zoom = (zoom - 0.2f).coerceAtLeast(0.7f) }
                        Text("${(zoom * 100).toInt()}%", color = palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        PdfChip("+", false, palette) { zoom = (zoom + 0.2f).coerceAtMost(2.5f) }
                    }
                    "Tools" -> {
                        PdfChip(if (isRtl) "OCR فارسی" else "Persian OCR", false, palette) { showOcrDialog = true }
                        PdfChip(if (isRtl) "رمزگذاری/حذف رمز" else "Encrypt/Unlock", false, palette) { showEncryptDecryptDialog = true }
                        PdfChip(if (isRtl) "فرم‌های AcroForm" else "AcroForm", false, palette) { showAcroFormDialog = true }
                        PdfChip(if (isRtl) "فرم‌ساز" else "Form Builder", proFormFields.isNotEmpty(), palette) { showProFormsDialog = true }
                        PdfChip(if (isRtl) "واترمارک" else "Watermark", watermarkConfig.text.isNotBlank(), palette) { showWatermarkDialog = true }
                        PdfChip(if (isRtl) "فشرده‌سازی" else "Compress", false, palette) { showCompressDialog = true }
                        PdfChip("TXT", false, palette) {
                            val uri = currentUri ?: return@PdfChip
                            scope.launch {
                                PdfHeavyEngine.exportPdfToTextOrHtml(context, uri, docName, false, currentPdfPassword)
                                    .onSuccess {
                                        addHistory(if (isRtl) "خروجی واقعی TXT" else "Exported TXT")
                                        Toast.makeText(context, if (isRtl) "ذخیره شد: ${it.name}" else "Saved: ${it.name}", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure {
                                        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        }
                        PdfChip("HTML", false, palette) {
                            val uri = currentUri ?: return@PdfChip
                            scope.launch {
                                PdfHeavyEngine.exportPdfToTextOrHtml(context, uri, docName, true, currentPdfPassword)
                                    .onSuccess {
                                        addHistory(if (isRtl) "خروجی واقعی HTML" else "Exported HTML")
                                        Toast.makeText(context, if (isRtl) "ذخیره شد: ${it.name}" else "Saved: ${it.name}", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure {
                                        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        }
                        PdfChip("PNG", false, palette) { exportPageAsImage(Bitmap.CompressFormat.PNG, "png") }
                        PdfChip("JPG", false, palette) { exportPageAsImage(Bitmap.CompressFormat.JPEG, "jpg") }
                        PdfChip(if (isRtl) "مقایسه ۲ PDF" else "Compare", false, palette) { showCompareDialog = true }
                        PdfChip(if (isRtl) "امکانات حرفه‌ای +" else "Pro Suite +", false, palette) { showProMenu = true }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${currentPageIndex + 1} / $pageCount", color = Color.White, fontSize = 12.sp)
                TextButton(onClick = { fullScreen = false }) {
                    Text(if (isRtl) "خروج از تمام‌صفحه" else "Exit Fullscreen", color = Color(0xFFFCA5A5))
                }
            }
        }

        // Main PDF Viewer Canvas with Swipe Page Turn
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (palette.isDark) Color(0xFF0A0A0C) else Color(0xFFE5E7EB))
                .then(
                    if (toolMode == "select" && pageCount > 1) {
                        var dragDelta = 0f
                        Modifier.pointerInput(currentPageIndex, pageCount) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragDelta = 0f },
                                onHorizontalDrag = { _, amount -> dragDelta += amount },
                                onDragEnd = {
                                    if (dragDelta < -70f && currentPageIndex < pageCount - 1) {
                                        currentPageIndex++
                                    } else if (dragDelta > 70f && currentPageIndex > 0) {
                                        currentPageIndex--
                                    }
                                }
                            )
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (pageBitmap == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = PdfAccent, modifier = Modifier.size(56.dp))
                    Text(
                        text = if (isRtl) "یک فایل PDF باز کنید یا از منوی Open with انتخاب نمایید"
                        else "Open a PDF file or pick Ali Office from Open with",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                        colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                    ) {
                        Text(if (isRtl) "انتخاب فایل PDF" else "Open PDF")
                    }
                }
            } else {
                val bmp = pageBitmap!!
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width((340 * zoom).dp)
                            .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                            .rotate(rotationDeg)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White)
                    ) {
                        if (proLayers.showBackground) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "PDF Page ${currentPageIndex + 1}",
                                contentScale = ContentScale.FillBounds,
                                colorFilter = readingConfig.buildColorFilter(),
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        if (readingConfig.dimLevel > 0f) {
                            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = readingConfig.dimLevel)))
                        }

                        if (proLayers.showHeaderFooter) {
                            if (headerText.isNotBlank()) {
                                Text(headerText, color = Color(0xFF374151), fontSize = 10.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
                            }
                            if (footerText.isNotBlank() || showPageNumbers) {
                                val ft = listOfNotNull(
                                    footerText.takeIf { it.isNotBlank() },
                                    if (showPageNumbers) "${currentPageIndex + 1} / $pageCount" else null
                                ).joinToString("  •  ")
                                Text(ft, color = Color(0xFF374151), fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
                            }
                        }

                        if (proLayers.showWatermark && watermarkConfig.text.isNotBlank()) {
                            Text(
                                text = watermarkConfig.text,
                                color = watermarkConfig.color.copy(alpha = watermarkConfig.alpha),
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.align(Alignment.Center).rotate(watermarkConfig.angleDeg)
                            )
                        }

                        if (proLayers.showAnnotations && activeStamp != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(16.dp)
                                    .rotate(-12f)
                                    .border(2.dp, PdfAccent, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(activeStamp!!, color = PdfAccent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }

                        if (proLayers.showAnnotations && signatureBmp != null) {
                            Image(
                                bitmap = signatureBmp!!.asImageBitmap(),
                                contentDescription = "Signature",
                                modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp).width(120.dp).height(50.dp)
                            )
                        }

                        if (proLayers.showAnnotations) {
                            PdfMarkupOverlay(
                                strokes = activeStrokes,
                                tool = if (isLocked) "select" else if (toolMode == "redact") "rect" else toolMode,
                                color = if (toolMode == "redact") Color.Black else strokeColor,
                                strokeWidth = if (toolMode == "redact") 28f else strokeWidth,
                                onCanvasSizeChanged = { canvasSize = it }
                            )
                        }
                    }
                }
            }
        }

        // Fixed Page Navigation Bar
        if (pageCount > 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(1.dp, palette.border)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                if (pageCount > 1) {
                    Slider(
                        value = currentPageIndex.toFloat(),
                        onValueChange = { currentPageIndex = it.toInt().coerceIn(0, pageCount - 1) },
                        valueRange = 0f..(pageCount - 1).toFloat(),
                        colors = SliderDefaults.colors(thumbColor = PdfAccent, activeTrackColor = PdfAccent),
                        modifier = Modifier.height(22.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { currentPageIndex = 0 }, enabled = currentPageIndex > 0, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.FirstPage, contentDescription = "First", tint = palette.text)
                        }
                        IconButton(onClick = { if (currentPageIndex > 0) currentPageIndex-- }, enabled = currentPageIndex > 0, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Prev", tint = palette.text)
                        }
                    }

                    Surface(
                        onClick = { showJumpDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        color = PdfAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (isRtl) "صفحه ${currentPageIndex + 1} از $pageCount  |  $totalMarksCount علامت"
                            else "Page ${currentPageIndex + 1} of $pageCount  |  $totalMarksCount marks",
                            color = PdfAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (currentPageIndex < pageCount - 1) currentPageIndex++ }, enabled = currentPageIndex < pageCount - 1, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Next", tint = palette.text)
                        }
                        IconButton(onClick = { currentPageIndex = pageCount - 1 }, enabled = currentPageIndex < pageCount - 1, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.LastPage, contentDescription = "Last", tint = palette.text)
                        }
                    }
                }
            }
        }
    }

    // Standard Dialogs
    if (showJumpDialog) {
        PdfPageJumpDialog(pageCount, currentPageIndex, palette, isRtl, { currentPageIndex = it }, { showJumpDialog = false })
    }
    if (showPageMgrDialog) {
        PdfPageManagerDialog(
            pages = pageItems,
            palette = palette,
            isRtl = isRtl,
            onSelectPage = { currentPageIndex = it },
            onExportOrganized = { organized ->
                currentUri?.let {
                    PdfMergeSplitEngine.exportReorderedPdf(context, it, docName, organized, isRtl)
                    addHistory(if (isRtl) "مرتب‌سازی و خروجی صفحات" else "Reordered pages")
                }
            },
            onDismiss = { showPageMgrDialog = false }
        )
    }
    if (showBookmarksDialog) {
        PdfBookmarksDialog(bookmarks, currentPageIndex, palette, isRtl, { currentPageIndex = it }, { showBookmarksDialog = false })
    }
    if (showReadingDialog) {
        PdfReadingSettingsDialog(readingConfig, palette, isRtl, { readingConfig = it }, { showReadingDialog = false })
    }
    if (showWatermarkDialog) {
        PdfWatermarkDialog(watermarkConfig, palette, isRtl, { watermarkConfig = it }, { showWatermarkDialog = false })
    }
    if (showSignatureDialog) {
        PdfSignatureDialog(palette, isRtl, { signatureBmp = it; addHistory(if (isRtl) "درج امضا" else "Signed") }, { showSignatureDialog = false })
    }
    if (showStampDialog) {
        PdfStampDialog(palette, isRtl, { activeStamp = it; addHistory(if (isRtl) "درج مهر" else "Stamped") }, { showStampDialog = false })
    }
    if (showSplitDialog) {
        PdfSplitDialog(
            pageCount = pageCount,
            palette = palette,
            isRtl = isRtl,
            onSplit = { f, t ->
                currentUri?.let {
                    PdfMergeSplitEngine.splitRangeToNewPdf(context, it, docName, f, t, isRtl)
                    addHistory(if (isRtl) "تقسیم صفحات $f تا $t" else "Split $f-$t")
                }
            },
            onDismiss = { showSplitDialog = false }
        )
    }
    if (showInfoDialog) {
        PdfInfoAndLockDialog(docName, pageCount, totalMarksCount, bookmarks.size, isLocked, palette, isRtl, { isLocked = it }, { showInfoDialog = false })
    }
    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "افزودن یادداشت صفحه ${currentPageIndex + 1}" else "Add Note", color = palette.text) },
            text = {
                OutlinedTextField(value = noteDraft, onValueChange = { noteDraft = it }, label = { Text(if (isRtl) "متن یادداشت" else "Note text") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteDraft.isNotBlank()) {
                            notesList.add(currentPageIndex to noteDraft.trim())
                            noteDraft = ""
                            addHistory(if (isRtl) "ثبت یادداشت" else "Added note")
                            Toast.makeText(context, if (isRtl) "یادداشت ثبت شد" else "Note saved", Toast.LENGTH_SHORT).show()
                        }
                        showNoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "ثبت" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted) }
            }
        )
    }
    if (showHeaderFooterDialog) {
        AlertDialog(
            onDismissRequest = { showHeaderFooterDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "سربرگ و پابرگ" else "Header & Footer", color = palette.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = headerText, onValueChange = { headerText = it }, label = { Text(if (isRtl) "سربرگ" else "Header") }, singleLine = true)
                    OutlinedTextField(value = footerText, onValueChange = { footerText = it }, label = { Text(if (isRtl) "پابرگ" else "Footer") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { showHeaderFooterDialog = false; addHistory(if (isRtl) "تنظیم سربرگ/پابرگ" else "Updated header/footer") }, colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)) {
                    Text(if (isRtl) "اعمال" else "Apply")
                }
            }
        )
    }
    if (showCompressDialog) {
        AlertDialog(
            onDismissRequest = { showCompressDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "فشرده‌سازی و کاهش حجم PDF" else "Compress PDF", color = palette.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text((if (isRtl) "کیفیت خروجی: " else "Quality: ") + "${compressQuality.toInt()}%", color = palette.textMuted)
                    Slider(value = compressQuality, onValueChange = { compressQuality = it }, valueRange = 35f..95f, colors = SliderDefaults.colors(thumbColor = PdfAccent, activeTrackColor = PdfAccent))
                }
            },
            confirmButton = {
                Button(onClick = { exportCompressedPdf(compressQuality.toInt()); showCompressDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)) {
                    Text(if (isRtl) "فشرده و ذخیره" else "Compress & Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCompressDialog = false }) { Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted) }
            }
        )
    }

    // Pro Suite Dialogs
    if (showProMenu) {
        PdfProSuiteMenuDialog(
            currentUri = currentUri,
            baseName = docName,
            palette = palette,
            isRtl = isRtl,
            onOpenCrop = { showCropDialog = true },
            onOpenCompare = { showCompareDialog = true },
            onOpenLayers = { showLayersDialog = true },
            onOpenSecurity = { showSecurityDialog = true },
            onOpenForms = { showProFormsDialog = true },
            onHistory = { addHistory(it) },
            onDismiss = { showProMenu = false }
        )
    }
    if (showCropDialog) {
        PdfCropResizeImageDialog(currentUri, docName, palette, isRtl, { addHistory(it) }, { showCropDialog = false })
    }
    if (showCompareDialog) {
        PdfCompareDialog(palette, isRtl) { showCompareDialog = false }
    }
    if (showLayersDialog) {
        PdfLayersAndHistoryDialog(proLayers, proHistory, palette, isRtl, { proLayers = it }, { showLayersDialog = false })
    }
    if (showSecurityDialog) {
        PdfSecurityDialog(proSecurity, currentUri, docName, palette, isRtl, { proSecurity = it }, { addHistory(it) }, { showSecurityDialog = false })
    }
    if (showProFormsDialog) {
        PdfProFormsDialog(proFormFields, docName, palette, isRtl) { showProFormsDialog = false }
    }

    // Heavy Engine Dialogs (PdfBox-Android & Tesseract4Android)
    if (showSearchDialog && currentUri != null) {
        var query by remember { mutableStateOf("") }
        var searching by remember { mutableStateOf(false) }
        var hits by remember { mutableStateOf<List<PdfSearchHit>>(emptyList()) }

        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "جستجوی واقعی در متن PDF" else "Search PDF Text", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text(if (isRtl) "عبارت..." else "Query...") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(
                            onClick = {
                                searching = true
                                scope.launch {
                                    hits = PdfHeavyEngine.searchText(context, currentUri!!, query, currentPdfPassword)
                                    searching = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                        ) { Text(if (isRtl) "بگرد" else "Go") }
                    }
                    if (searching) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PdfAccent)
                    } else if (hits.isEmpty() && query.isNotBlank()) {
                        Text(if (isRtl) "موردی پیدا نشد." else "No matches found.", color = palette.textMuted, fontSize = 12.sp)
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(hits) { hit ->
                            Surface(
                                onClick = {
                                    currentPageIndex = (hit.pageNumber1Based - 1).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                                    showSearchDialog = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surface,
                                modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(if (isRtl) "صفحه ${hit.pageNumber1Based}" else "Page ${hit.pageNumber1Based}", color = PdfAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Text(hit.snippet, color = palette.text, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    if (showOutlineDialog && currentUri != null) {
        var loading by remember { mutableStateOf(true) }
        var entries by remember { mutableStateOf<List<PdfOutlineEntry>>(emptyList()) }

        LaunchedEffect(currentUri) {
            entries = PdfHeavyEngine.readOutline(context, currentUri!!, currentPdfPassword)
            loading = false
        }

        AlertDialog(
            onDismissRequest = { showOutlineDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "فهرست مطالب داخلی PDF" else "PDF Outline / TOC", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PdfAccent)
                } else if (entries.isEmpty()) {
                    Text(if (isRtl) "این فایل فهرست مطالب داخلی ندارد." else "No internal outline found.", color = palette.textMuted, fontSize = 12.5.sp)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(entries) { e ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.surface)
                                    .clickable {
                                        currentPageIndex = e.pageIndex0Based.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                                        showOutlineDialog = false
                                    }
                                    .padding(start = (10 + e.level * 14).dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(e.title, color = palette.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${e.pageIndex0Based + 1}", color = PdfAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOutlineDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    if (showEncryptDecryptDialog && currentUri != null) {
        var userPass by remember { mutableStateOf("") }
        var ownerPass by remember { mutableStateOf("") }
        var allowPrint by remember { mutableStateOf(true) }
        var allowCopy by remember { mutableStateOf(true) }
        var allowEdit by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showEncryptDecryptDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "رمزگذاری و حذف رمز (AES-128)" else "Encrypt / Unlock PDF", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = userPass, onValueChange = { userPass = it }, label = { Text(if (isRtl) "رمز بازکردن (یا رمز فعلی)" else "User / Current Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ownerPass, onValueChange = { ownerPass = it }, label = { Text(if (isRtl) "رمز مدیریت (اختیاری)" else "Owner Password (opt)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isRtl) "اجازه چاپ" else "Allow Print", color = palette.text, fontSize = 12.sp)
                        Switch(checked = allowPrint, onCheckedChange = { allowPrint = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isRtl) "اجازه کپی" else "Allow Copy", color = palette.text, fontSize = 12.sp)
                        Switch(checked = allowCopy, onCheckedChange = { allowCopy = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isRtl) "اجازه ویرایش" else "Allow Edit", color = palette.text, fontSize = 12.sp)
                        Switch(checked = allowEdit, onCheckedChange = { allowEdit = it })
                    }
                    if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PdfAccent)
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && userPass.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val ow = ownerPass.ifBlank { userPass }
                            PdfHeavyEngine.encryptPdf(context, currentUri!!, docName, userPass, ow, allowPrint, allowCopy, allowEdit)
                                .onSuccess {
                                    addHistory(if (isRtl) "رمزگذاری AES-128" else "Encrypted AES-128")
                                    Toast.makeText(context, if (isRtl) "رمزگذاری شد: ${it.name}" else "Encrypted: ${it.name}", Toast.LENGTH_LONG).show()
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                            busy = false
                            showEncryptDecryptDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "رمزگذاری" else "Encrypt") }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy && userPass.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            PdfHeavyEngine.decryptPdf(context, currentUri!!, docName, userPass)
                                .onSuccess {
                                    currentPdfPassword = ""
                                    addHistory(if (isRtl) "حذف رمز PDF" else "Unlocked PDF")
                                    Toast.makeText(context, if (isRtl) "رمز حذف شد: ${it.name}" else "Unlocked: ${it.name}", Toast.LENGTH_LONG).show()
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                            busy = false
                            showEncryptDecryptDialog = false
                        }
                    }
                ) { Text(if (isRtl) "حذف رمز" else "Unlock", color = palette.textMuted) }
            }
        )
    }

    if (showAcroFormDialog && currentUri != null) {
        var loading by remember { mutableStateOf(true) }
        val fields = remember { mutableStateListOf<PdfAcroFieldInfo>() }
        val edits = remember { mutableStateMapOf<String, String>() }

        LaunchedEffect(currentUri) {
            val loaded = PdfHeavyEngine.readAcroFormFields(context, currentUri!!, currentPdfPassword)
            fields.clear()
            fields.addAll(loaded)
            loaded.forEach { edits[it.name] = it.value }
            loading = false
        }

        AlertDialog(
            onDismissRequest = { showAcroFormDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "فرم‌های استاندارد (AcroForm)" else "PDF AcroForm Fields", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PdfAccent)
                } else if (fields.isEmpty()) {
                    Text(if (isRtl) "این PDF فیلد فرم استاندارد ندارد. از فرم‌ساز استفاده کنید." else "No AcroForm fields in this PDF.", color = palette.textMuted, fontSize = 12.sp)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(fields) { _, f ->
                            if (f.type == "checkbox") {
                                val checked = edits[f.name].equals("true", true)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = checked, onCheckedChange = { edits[f.name] = it.toString() })
                                    Text(f.name, color = palette.text, fontSize = 12.sp)
                                }
                            } else {
                                OutlinedTextField(
                                    value = edits[f.name].orEmpty(),
                                    onValueChange = { edits[f.name] = it },
                                    label = { Text(f.name) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = fields.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            PdfHeavyEngine.fillAndSaveAcroForm(context, currentUri!!, docName, edits, currentPdfPassword)
                                .onSuccess {
                                    addHistory(if (isRtl) "پرکردن و ذخیره فرم AcroForm" else "Saved AcroForm")
                                    Toast.makeText(context, if (isRtl) "ذخیره شد: ${it.name}" else "Saved: ${it.name}", Toast.LENGTH_LONG).show()
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                            showAcroFormDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "ذخیره فرم" else "Save Form") }
            },
            dismissButton = {
                TextButton(onClick = { showAcroFormDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    if (showOcrDialog) {
        var lang by remember { mutableStateOf("fas+eng") }
        var running by remember { mutableStateOf(false) }
        var ocrResult by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { if (!running) showOcrDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "استخراج متن OCR (صفحه ${currentPageIndex + 1})" else "Offline OCR", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = lang == "fas+eng", onClick = { lang = "fas+eng" }, label = { Text("فارسی + EN", fontSize = 11.sp) })
                        FilterChip(selected = lang == "fas", onClick = { lang = "fas" }, label = { Text("فارسی", fontSize = 11.sp) })
                        FilterChip(selected = lang == "eng", onClick = { lang = "eng" }, label = { Text("English", fontSize = 11.sp) })
                    }
                    if (running) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PdfAccent)
                        Text(if (isRtl) "در حال بارگذاری داده زبان و خواندن متن..." else "Running OCR...", color = palette.textMuted, fontSize = 11.sp)
                    }
                    if (ocrResult.isNotBlank()) {
                        OutlinedTextField(
                            value = ocrResult,
                            onValueChange = { ocrResult = it },
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                        )
                    }
                }
            },
            confirmButton = {
                if (ocrResult.isNotBlank()) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("OCR", ocrResult))
                            Toast.makeText(context, if (isRtl) "متن کپی شد" else "Copied", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                    ) { Text(if (isRtl) "کپی متن" else "Copy") }
                } else {
                    Button(
                        enabled = !running && pageBitmap != null,
                        onClick = {
                            val bmp = pageBitmap ?: return@Button
                            running = true
                            scope.launch {
                                PdfHeavyEngine.runOcrOnBitmap(context, bmp, lang)
                                    .onSuccess {
                                        ocrResult = it
                                        addHistory(if (isRtl) "OCR صفحه ${currentPageIndex + 1}" else "OCR page ${currentPageIndex + 1}")
                                    }
                                    .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                                running = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                    ) { Text(if (isRtl) "شروع OCR" else "Run OCR") }
                }
            },
            dismissButton = {
                TextButton(enabled = !running, onClick = { showOcrDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }
}

@Composable
private fun PdfChip(label: String, active: Boolean, palette: AppPalette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) PdfAccent.copy(alpha = if (palette.isDark) 0.36f else 0.16f) else palette.card,
        modifier = Modifier.border(1.dp, if (active) PdfAccent else palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = if (active) PdfAccent else palette.text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
