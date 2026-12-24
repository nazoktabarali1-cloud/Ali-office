package com.office.suite.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import java.io.File
import java.io.FileOutputStream

private val PdfAccent = Color(0xFFB91C1C)

private data class PdfStroke(
    val tool: String, // highlight | pen
    val color: Color,
    val strokeWidth: Float,
    val points: List<Offset>
)

@Composable
fun PdfScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    var activeRibbonTab by remember { mutableStateOf("Home") }
    var mode by remember { mutableStateOf("viewer") } // viewer | create
    var fileName by remember { mutableStateOf(if (isRtl) "سند جدید.pdf" else "Document.pdf") }

    // Real PDF Renderer state
    var pdfUri by remember { mutableStateOf<Uri?>(null) }
    var pageCount by remember { mutableStateOf(0) }
    var currentPageIndex by remember { mutableStateOf(0) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // View & Display state
    var nightInvert by remember { mutableStateOf(false) }
    var rotationDeg by remember { mutableStateOf(0f) }
    var watermarkText by remember { mutableStateOf("") }
    var showWmDialog by remember { mutableStateOf(false) }

    // Annotation state
    var drawTool by remember { mutableStateOf("select") } // select | highlight | pen
    var highlightColor by remember { mutableStateOf(Color(0x73FEF08A)) }
    var penColor by remember { mutableStateOf(Color(0xFFDC2626)) }
    val strokes = remember { mutableStateListOf<PdfStroke>() }
    var activeStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    // Sticky notes state
    val notes = remember { mutableStateListOf<String>() }
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }

    // Text-to-PDF Creator state
    var createText by remember {
        mutableStateOf(
            if (isRtl) "عنوان سند PDF\n\nمتن خود را اینجا بنویسید و روی ذخیره بزنید تا فایل PDF واقعی ساخته شود."
            else "PDF Document Title\n\nWrite your text here and tap Save to export a real .pdf file."
        )
    }

    // Load PDF page using Android PdfRenderer
    LaunchedEffect(pdfUri, currentPageIndex) {
        val uri = pdfUri ?: return@LaunchedEffect
        try {
            val pfd: ParcelFileDescriptor? = context.contentResolver.openFileDescriptor(uri, "r")
            pfd?.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    pageCount = renderer.pageCount
                    if (pageCount > 0) {
                        val safeIdx = currentPageIndex.coerceIn(0, pageCount - 1)
                        renderer.openPage(safeIdx).use { page ->
                            val bmp = Bitmap.createBitmap(
                                (page.width * 2).coerceAtMost(1800),
                                (page.height * 2).coerceAtMost(2400),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            renderedBitmap = bmp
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
            pdfUri = uri
            currentPageIndex = 0
            strokes.clear()
            mode = "viewer"
            fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
        }
    }

    fun exportTextToRealPdf() {
        try {
            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4
            val page = document.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.BLACK
                textSize = 14f
            }

            if (watermarkText.isNotBlank()) {
                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(36, 185, 28, 28)
                    textSize = 48f
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                canvas.save()
                canvas.rotate(-35f, 297f, 421f)
                canvas.drawText(watermarkText, 297f, 421f, wmPaint)
                canvas.restore()
            }

            var y = 60f
            createText.split("\n").forEach { line ->
                canvas.drawText(line, 44f, y, paint)
                y += 22f
                if (y > 800f) return@forEach
            }

            document.finishPage(page)
            val safeName = fileName.removeSuffix(".pdf")
                .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
                .ifBlank { "Document" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safeName.pdf")
            FileOutputStream(outFile).use { document.writeTo(it) }
            document.close()

            Toast.makeText(
                context,
                if (isRtl) "فایل PDF ساخته شد: ${outFile.name}" else "PDF saved: ${outFile.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val invertColorFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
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
            BasicTextField(
                value = fileName,
                onValueChange = { fileName = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(PdfAccent),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "Open PDF", tint = palette.text, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.Undo,
                        contentDescription = "Undo Ink",
                        tint = if (strokes.isNotEmpty()) palette.text else palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        if (mode == "create") exportTextToRealPdf()
                        else Toast.makeText(
                            context,
                            if (isRtl) "برای خروجی جدید به حالت ساخت PDF بروید" else "Switch to Create mode to export",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = "Save PDF", tint = PdfAccent, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Ribbon Tabs
        val tabs = listOf("Home", "Annotate", "Edit", "Tools", "View")
        val tabsFa = mapOf(
            "Home" to "خانه",
            "Annotate" to "حاشیه‌نویسی",
            "Edit" to "ویرایش",
            "Tools" to "ابزارها",
            "View" to "نما"
        )
        ScrollableTabRow(
            selectedTabIndex = tabs.indexOf(activeRibbonTab).coerceAtLeast(0),
            containerColor = palette.surface,
            contentColor = PdfAccent,
            edgePadding = 6.dp
        ) {
            tabs.forEach { tab ->
                val selected = activeRibbonTab == tab
                Tab(
                    selected = selected,
                    onClick = { activeRibbonTab = tab },
                    text = {
                        Text(
                            text = if (isRtl) tabsFa[tab] ?: tab else tab,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) PdfAccent else palette.textMuted
                        )
                    }
                )
            }
        }

        // Ribbon Toolbar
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
                    PdfActionChip(if (isRtl) "بازکردن PDF" else "Open PDF", palette) {
                        openPdfLauncher.launch(arrayOf("application/pdf"))
                    }
                    PdfToggleChip(if (isRtl) "ساخت PDF" else "Create PDF", mode == "create", palette) {
                        mode = if (mode == "create") "viewer" else "create"
                    }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    PdfToggleChip(if (isRtl) "هایلایت" else "Highlight", drawTool == "highlight", palette) {
                        drawTool = if (drawTool == "highlight") "select" else "highlight"
                    }
                    PdfActionChip(if (isRtl) "یادداشت +" else "Note +", palette) {
                        showNoteDialog = true
                    }
                }

                "Annotate" -> {
                    PdfToggleChip(if (isRtl) "انتخاب" else "Select", drawTool == "select", palette) { drawTool = "select" }
                    PdfToggleChip(if (isRtl) "هایلایت" else "Highlight", drawTool == "highlight", palette) { drawTool = "highlight" }
                    PdfToggleChip(if (isRtl) "قلم" else "Pen", drawTool == "pen", palette) { drawTool = "pen" }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    PdfColorDot(Color(0xFFFEF08A), highlightColor == Color(0x73FEF08A)) {
                        highlightColor = Color(0x73FEF08A)
                        drawTool = "highlight"
                    }
                    PdfColorDot(Color(0xFF86EFAC), highlightColor == Color(0x7386EFAC)) {
                        highlightColor = Color(0x7386EFAC)
                        drawTool = "highlight"
                    }
                    PdfColorDot(Color(0xFFF9A8D4), highlightColor == Color(0x73F9A8D4)) {
                        highlightColor = Color(0x73F9A8D4)
                        drawTool = "highlight"
                    }
                    PdfColorDot(Color(0xFFDC2626), penColor == Color(0xFFDC2626) && drawTool == "pen") {
                        penColor = Color(0xFFDC2626)
                        drawTool = "pen"
                    }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    PdfActionChip(if (isRtl) "پاک‌کردن" else "Clear Ink", palette) { strokes.clear() }
                }

                "Edit" -> {
                    PdfActionChip(if (isRtl) "حالت ویرایش A4" else "A4 Editor", palette) { mode = "create" }
                    PdfActionChip(if (isRtl) "ذخیره PDF واقعی" else "Export .pdf", palette) { exportTextToRealPdf() }
                    PdfActionChip(if (isRtl) "مهر تأیید" else "Stamp", palette) {
                        mode = "create"
                        createText += "\n\n[ تأیید شد / APPROVED ]"
                    }
                }

                "Tools" -> {
                    PdfActionChip(if (isRtl) "واترمارک" else "Watermark", palette) { showWmDialog = true }
                    PdfActionChip(if (isRtl) "یادداشت +" else "Add Note", palette) { showNoteDialog = true }
                    PdfActionChip(if (isRtl) "چرخش 90°" else "Rotate 90°", palette) {
                        rotationDeg = (rotationDeg + 90f) % 360f
                    }
                }

                "View" -> {
                    PdfToggleChip(if (isRtl) "حالت شب" else "Night Mode", nightInvert, palette) { nightInvert = !nightInvert }
                    PdfActionChip(if (isRtl) "چرخش" else "Rotate", palette) { rotationDeg = (rotationDeg + 90f) % 360f }
                    PdfActionChip(if (isRtl) "صفحه قبل" else "Prev", palette) {
                        if (currentPageIndex > 0) currentPageIndex--
                    }
                    PdfActionChip(if (isRtl) "صفحه بعد" else "Next", palette) {
                        if (currentPageIndex < pageCount - 1) currentPageIndex++
                    }
                }
            }
        }

        // Main Workspace
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(palette.bg)
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            if (mode == "create") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 560.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (nightInvert) Color(0xFF111114) else Color.White)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .padding(18.dp)
                ) {
                    if (watermarkText.isNotBlank()) {
                        Text(
                            text = watermarkText,
                            color = PdfAccent.copy(alpha = 0.14f),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .rotate(-30f)
                        )
                    }
                    BasicTextField(
                        value = createText,
                        onValueChange = { createText = it },
                        cursorBrush = SolidColor(PdfAccent),
                        textStyle = TextStyle(
                            color = if (nightInvert) Color.White else Color(0xFF111827),
                            fontSize = 14.5.sp,
                            lineHeight = 23.sp,
                            textAlign = if (isRtl) TextAlign.Right else TextAlign.Left
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 480.dp)
                    )
                }
            } else if (renderedBitmap == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(PdfAccent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("PDF", color = PdfAccent, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    }
                    Text(
                        text = if (isRtl) "فایل PDF را باز کنید یا یک PDF جدید بسازید" else "Open a PDF file or create a new one",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                            colors = ButtonDefaults.buttonColors(containerColor = PdfAccent),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (isRtl) "باز کردن PDF" else "Open PDF")
                        }
                        OutlinedButton(
                            onClick = { mode = "create" },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (isRtl) "ساخت PDF جدید" else "Create PDF", color = palette.text)
                        }
                    }
                }
            } else {
                val bmp = renderedBitmap!!
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                        .rotate(rotationDeg)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White)
                        .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF Page",
                        contentScale = ContentScale.Fit,
                        colorFilter = if (nightInvert) invertColorFilter else null,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (watermarkText.isNotBlank()) {
                        Text(
                            text = watermarkText,
                            color = PdfAccent.copy(alpha = 0.16f),
                            fontSize = 40.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .rotate(-30f)
                        )
                    }

                    // Annotation Drawing Canvas
                    ComposeCanvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (drawTool != "select") {
                                    Modifier.pointerInput(drawTool, highlightColor, penColor) {
                                        detectDragGestures(
                                            onDragStart = { offset -> activeStrokePoints = listOf(offset) },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                activeStrokePoints = activeStrokePoints + change.position
                                            },
                                            onDragEnd = {
                                                if (activeStrokePoints.size > 1) {
                                                    strokes.add(
                                                        PdfStroke(
                                                            tool = drawTool,
                                                            color = if (drawTool == "highlight") highlightColor else penColor,
                                                            strokeWidth = if (drawTool == "highlight") 28f else 6f,
                                                            points = activeStrokePoints
                                                        )
                                                    )
                                                }
                                                activeStrokePoints = emptyList()
                                            }
                                        )
                                    }
                                } else Modifier
                            )
                    ) {
                        strokes.forEach { st ->
                            val path = Path().apply {
                                moveTo(st.points.first().x, st.points.first().y)
                                st.points.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(
                                path = path,
                                color = st.color,
                                style = Stroke(
                                    width = st.strokeWidth,
                                    cap = if (st.tool == "highlight") StrokeCap.Square else StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                        if (activeStrokePoints.size > 1) {
                            val path = Path().apply {
                                moveTo(activeStrokePoints.first().x, activeStrokePoints.first().y)
                                activeStrokePoints.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(
                                path = path,
                                color = if (drawTool == "highlight") highlightColor else penColor,
                                style = Stroke(
                                    width = if (drawTool == "highlight") 28f else 6f,
                                    cap = if (drawTool == "highlight") StrokeCap.Square else StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }
            }
        }

        // Sticky Notes Strip
        if (notes.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(1.dp, palette.border)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                notes.forEachIndexed { idx, note ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFEF9C3))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(note, color = Color(0xFF713F12), fontSize = 11.5.sp)
                        Text(
                            "✕",
                            color = PdfAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { notes.removeAt(idx) }
                        )
                    }
                }
            }
        }

        // Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (mode == "viewer" && pageCount > 0) {
                    if (isRtl) "صفحه ${currentPageIndex + 1} از $pageCount  |  ${strokes.size} علامت"
                    else "Page ${currentPageIndex + 1} of $pageCount  |  ${strokes.size} marks"
                } else {
                    if (isRtl) "یادداشت‌ها: ${notes.size}  |  ابزار: $drawTool"
                    else "Notes: ${notes.size}  |  Tool: $drawTool"
                },
                fontSize = 11.sp,
                color = palette.textMuted
            )
            Text(text = "PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PdfAccent)
        }
    }

    // Add Sticky Note Dialog
    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "یادداشت جدید" else "New Sticky Note", color = palette.text) },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    label = { Text(if (isRtl) "متن یادداشت" else "Note text") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteDraft.isNotBlank()) notes.add(noteDraft.trim())
                        noteDraft = ""
                        showNoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "ثبت" else "Add") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) {
                    Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted)
                }
            }
        )
    }

    // Watermark Dialog
    if (showWmDialog) {
        AlertDialog(
            onDismissRequest = { showWmDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "متن واترمارک" else "Watermark Text", color = palette.text) },
            text = {
                OutlinedTextField(
                    value = watermarkText,
                    onValueChange = { watermarkText = it },
                    label = { Text(if (isRtl) "مثلاً: محرمانه" else "e.g. CONFIDENTIAL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = { showWmDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "تأیید" else "OK") }
            }
        )
    }
}

@Composable
private fun PdfToggleChip(label: String, active: Boolean, palette: AppPalette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) PdfAccent.copy(alpha = if (palette.isDark) 0.38f else 0.16f) else palette.surface,
        modifier = Modifier.border(1.dp, if (active) PdfAccent else palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = if (active) PdfAccent else palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun PdfActionChip(label: String, palette: AppPalette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = palette.surface,
        modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun PdfColorDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(color)
            .border(if (selected) 2.dp else 1.dp, if (selected) PdfAccent else Color.Gray, CircleShape)
            .clickable(onClick = onClick)
    )
}
