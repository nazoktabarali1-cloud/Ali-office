package com.office.suite.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.office.suite.AppPalette
import kotlinx.coroutines.launch
import java.io.File

private val PdfAccent = Color(0xFFD93829)

@Composable
fun PdfScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    // وضعیت سند بازشده
    var currentUri by remember { mutableStateOf<Uri?>(null) }
    var docName by remember { mutableStateOf(if (isRtl) "بدون فایل" else "No PDF Open") }
    var docPassword by remember { mutableStateOf<String?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var metadata by remember { mutableStateOf<PdfDocMetadata?>(null) }

    // زوم و جابه‌جایی لمسی
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    // وضعیت ریبون و دیالوگ‌ها
    var activeTab by remember { mutableStateOf("View") }
    var busy by remember { mutableStateOf(false) }

    var showPasswordPrompt by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var showEncryptDialog by remember { mutableStateOf(false) }
    var showDecryptDialog by remember { mutableStateOf(false) }
    var showCreateTextPdfDialog by remember { mutableStateOf(false) }
    var showExtractedTextDialog by remember { mutableStateOf(false) }
    var extractedText by remember { mutableStateOf("") }
    var showMetadataDialog by remember { mutableStateOf(false) }

    fun sharePdfFile(file: File) {
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }

    fun loadPage(uri: Uri, index: Int, pwd: String?) {
        busy = true
        scope.launch {
            PdfHeavyEngine.renderPageToBitmap(
                context = context,
                uri = uri,
                pageIndex = index,
                scale = 2.0f,
                password = pwd
            ).onSuccess { bmp ->
                pageBitmap = bmp
            }.onFailure { err ->
                Toast.makeText(context, "Render error: ${err.message}", Toast.LENGTH_LONG).show()
            }
            busy = false
        }
    }

    fun openPdfUri(uri: Uri, pwd: String? = null) {
        busy = true
        scope.launch {
            PdfHeavyEngine.getPageCount(context, uri, pwd)
                .onSuccess { count ->
                    currentUri = uri
                    docPassword = pwd
                    docName = uri.lastPathSegment?.substringAfterLast('/') ?: "Document.pdf"
                    pageCount = count
                    currentPageIndex = 0
                    zoomScale = 1f
                    offsetX = 0f
                    offsetY = 0f
                    loadPage(uri, 0, pwd)

                    PdfHeavyEngine.readMetadata(context, uri, pwd).onSuccess { meta ->
                        metadata = meta
                    }
                }
                .onFailure { err ->
                    val msg = err.message.orEmpty().lowercase()
                    if (msg.contains("password")) {
                        currentUri = uri
                        showPasswordPrompt = true
                    } else {
                        Toast.makeText(context, "Error: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                    busy = false
                }
        }
    }

    // انتخاب یک فایل PDF
    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            openPdfUri(uri, null)
        }
    }

    // انتخاب چند فایل PDF برای ادغام (Merge)
    val mergePdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.size >= 2) {
            busy = true
            scope.launch {
                PdfHeavyEngine.mergePdfs(context, uris, "AliOffice_Merged_${System.currentTimeMillis() % 10000}")
                    .onSuccess { file ->
                        Toast.makeText(
                            context,
                            if (isRtl) "فایل‌ها ادغام شدند: ${file.name}" else "Merged: ${file.name}",
                            Toast.LENGTH_SHORT
                        ).show()
                        sharePdfFile(file)
                    }
                    .onFailure {
                        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                busy = false
            }
        } else if (uris.size == 1) {
            Toast.makeText(
                context,
                if (isRtl) "برای ادغام حداقل ۲ فایل PDF انتخاب کنید" else "Select at least 2 PDF files",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // نوار بالا
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.PictureAsPdf,
                    contentDescription = null,
                    tint = PdfAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = docName,
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "Open PDF", tint = palette.text, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { showCreateTextPdfDialog = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.NoteAdd, contentDescription = "New PDF", tint = PdfAccent, modifier = Modifier.size(18.dp))
                }
                if (currentUri != null) {
                    IconButton(
                        onClick = { showMetadataDialog = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = "Metadata", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PdfAccent)
        }

        // تب‌های ریبون
        val tabs = listOf("View", "Tools", "Security", "Text")
        val tabsFa = mapOf(
            "View" to "نمایش",
            "Tools" to "ابزارها",
            "Security" to "امنیت",
            "Text" to "متن و ساخت"
        )
        ScrollableTabRow(
            selectedTabIndex = tabs.indexOf(activeTab).coerceAtLeast(0),
            containerColor = palette.surface,
            contentColor = PdfAccent,
            edgePadding = 4.dp
        ) {
            tabs.forEach { tab ->
                val sel = activeTab == tab
                Tab(
                    selected = sel,
                    onClick = { activeTab = tab },
                    text = {
                        Text(
                            text = if (isRtl) tabsFa[tab] ?: tab else tab,
                            fontSize = 11.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) PdfAccent else palette.textMuted
                        )
                    }
                )
            }
        }

        // نوار ابزار ریبون
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (activeTab) {
                "View" -> {
                    PdfChip(if (isRtl) "بازکردن PDF" else "Open PDF", true, palette) {
                        openPdfLauncher.launch(arrayOf("application/pdf"))
                    }
                    PdfChip("−", false, palette) {
                        zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.75f)
                    }
                    PdfChip("${(zoomScale * 100).toInt()}%", false, palette) {
                        zoomScale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    }
                    PdfChip("+", false, palette) {
                        zoomScale = (zoomScale + 0.25f).coerceAtMost(3.0f)
                    }
                    PdfChip(if (isRtl) "اطلاعات فایل" else "Metadata", false, palette) {
                        if (currentUri != null) showMetadataDialog = true
                    }
                }
                "Tools" -> {
                    PdfChip(if (isRtl) "ادغام (Merge)" else "Merge PDFs", true, palette) {
                        mergePdfsLauncher.launch(arrayOf("application/pdf"))
                    }
                    PdfChip(if (isRtl) "تقسیم (Split)" else "Split Range", false, palette) {
                        if (currentUri != null) showSplitDialog = true
                        else Toast.makeText(context, if (isRtl) "ابتدا یک فایل PDF باز کنید" else "Open a PDF first", Toast.LENGTH_SHORT).show()
                    }
                    PdfChip(if (isRtl) "چرخش ۹۰°" else "Rotate 90°", false, palette) {
                        val uri = currentUri
                        if (uri != null) {
                            busy = true
                            scope.launch {
                                PdfHeavyEngine.rotateAllPages(context, uri, 90, "${docName.removeSuffix(".pdf")}_rot90")
                                    .onSuccess { file ->
                                        Toast.makeText(context, if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}", Toast.LENGTH_SHORT).show()
                                        sharePdfFile(file)
                                    }
                                    .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                                busy = false
                            }
                        }
                    }
                    PdfChip(if (isRtl) "واترمارک" else "Watermark", false, palette) {
                        if (currentUri != null) showWatermarkDialog = true
                        else Toast.makeText(context, if (isRtl) "ابتدا یک فایل PDF باز کنید" else "Open a PDF first", Toast.LENGTH_SHORT).show()
                    }
                }
                "Security" -> {
                    PdfChip(if (isRtl) "رمزگذاری AES-256" else "Encrypt AES-256", true, palette) {
                        if (currentUri != null) showEncryptDialog = true
                        else Toast.makeText(context, if (isRtl) "ابتدا یک فایل PDF باز کنید" else "Open a PDF first", Toast.LENGTH_SHORT).show()
                    }
                    PdfChip(if (isRtl) "حذف رمز عبور" else "Decrypt PDF", false, palette) {
                        if (currentUri != null) showDecryptDialog = true
                        else Toast.makeText(context, if (isRtl) "ابتدا یک فایل PDF باز کنید" else "Open a PDF first", Toast.LENGTH_SHORT).show()
                    }
                }
                "Text" -> {
                    PdfChip(if (isRtl) "استخراج کل متن" else "Extract Text", true, palette) {
                        val uri = currentUri
                        if (uri != null) {
                            busy = true
                            scope.launch {
                                PdfHeavyEngine.extractAllText(context, uri, docPassword)
                                    .onSuccess { txt ->
                                        extractedText = txt.ifBlank { if (isRtl) "متنی یافت نشد (ممکن است فایل اسکن‌شده باشد)." else "No embedded text found." }
                                        showExtractedTextDialog = true
                                    }
                                    .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                                busy = false
                            }
                        }
                    }
                    PdfChip(if (isRtl) "ساخت PDF از متن" else "Create from Text", false, palette) {
                        showCreateTextPdfDialog = true
                    }
                }
            }
        }

        // محیط نمایش صفحه PDF (موتور PDFium)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (palette.isDark) Color(0xFF09090B) else Color(0xFFE5E7EB))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (zoomScale * zoom).coerceIn(0.75f, 3.0f)
                        zoomScale = nextScale
                        if (nextScale > 1.0f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val bmp = pageBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF Page ${currentPageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = offsetX
                            translationY = offsetY
                        }
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = PdfAccent.copy(alpha = 0.75f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = if (isRtl) "یک فایل PDF باز کنید یا از متن فایل جدید بسازید" else "Open a PDF or create one from text",
                        color = palette.textMuted,
                        fontSize = 13.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                            colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                        ) { Text(if (isRtl) "بازکردن PDF" else "Open PDF") }
                        OutlinedButton(onClick = { showCreateTextPdfDialog = true }) {
                            Text(if (isRtl) "PDF جدید" else "New PDF", color = palette.text)
                        }
                    }
                }
            }
        }

        // نوار ناوبری صفحات پایین
        if (pageCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(1.dp, palette.border)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    enabled = currentPageIndex > 0 && !busy,
                    onClick = {
                        val next = currentPageIndex - 1
                        currentPageIndex = next
                        currentUri?.let { loadPage(it, next, docPassword) }
                    }
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Prev", tint = palette.text)
                }

                Text(
                    text = "${currentPageIndex + 1} / $pageCount",
                    color = palette.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )

                IconButton(
                    enabled = currentPageIndex < pageCount - 1 && !busy,
                    onClick = {
                        val next = currentPageIndex + 1
                        currentPageIndex = next
                        currentUri?.let { loadPage(it, next, docPassword) }
                    }
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = palette.text)
                }
            }
        }
    }

    // --- دیالوگ وارد کردن رمز عبور برای PDF قفل‌شده ---
    if (showPasswordPrompt) {
        var pwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasswordPrompt = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "فایل رمزدار است" else "Password Required", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text(if (isRtl) "رمز عبور PDF" else "PDF Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPasswordPrompt = false
                        currentUri?.let { openPdfUri(it, pwd) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "بازکردن" else "Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordPrompt = false }) { Text(if (isRtl) "انصراف" else "Cancel", color = palette.textMuted) }
            }
        )
    }

    // --- دیالوگ تقسیم بازه صفحات (Split) ---
    if (showSplitDialog) {
        var fromTxt by remember { mutableStateOf("1") }
        var toTxt by remember { mutableStateOf(pageCount.coerceAtLeast(1).toString()) }
        AlertDialog(
            onDismissRequest = { showSplitDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "تقسیم و استخراج صفحات" else "Split PDF Range", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fromTxt,
                        onValueChange = { fromTxt = it.filter(Char::isDigit) },
                        label = { Text(if (isRtl) "از صفحه" else "From") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = toTxt,
                        onValueChange = { toTxt = it.filter(Char::isDigit) },
                        label = { Text(if (isRtl) "تا صفحه" else "To") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = currentUri
                        val from = fromTxt.toIntOrNull() ?: 1
                        val to = toTxt.toIntOrNull() ?: pageCount
                        showSplitDialog = false
                        if (uri != null) {
                            busy = true
                            scope.launch {
                                PdfHeavyEngine.splitPdfRange(context, uri, from, to, "${docName.removeSuffix(".pdf")}_${from}_$to")
                                    .onSuccess { file ->
                                        Toast.makeText(context, if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}", Toast.LENGTH_SHORT).show()
                                        sharePdfFile(file)
                                    }
                                    .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                                busy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "استخراج" else "Extract") }
            },
            dismissButton = {
                TextButton(onClick = { showSplitDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    // --- دیالوگ واترمارک متنی ---
    if (showWatermarkDialog) {
        var wmText by remember { mutableStateOf("CONFIDENTIAL") }
        AlertDialog(
            onDismissRequest = { showWatermarkDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "افزودن واترمارک" else "Add Watermark", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = wmText,
                    onValueChange = { wmText = it },
                    label = { Text(if (isRtl) "متن واترمارک (لاتین)" else "Watermark text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = currentUri
                        showWatermarkDialog = false
                        if (uri != null && wmText.isNotBlank()) {
                            busy = true
                            scope.launch {
                                PdfHeavyEngine.addTextWatermark(context, uri, wmText.trim(), "${docName.removeSuffix(".pdf")}_wm")
                                    .onSuccess { file ->
                                        Toast.makeText(context, if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}", Toast.LENGTH_SHORT).show()
                                        sharePdfFile(file)
                                    }
                                    .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                                busy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "اعمال" else "Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showWatermarkDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    // --- دیالوگ رمزگذاری AES-256 ---
    if (showEncryptDialog) {
        var pwd by remember { mutableStateOf("") }
        var allowPrint by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showEncryptDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "رمزگذاری AES-256" else "Encrypt PDF (AES-256)", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { pwd = it },
                        label = { Text(if (isRtl) "رمز عبور جدید" else "New password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isRtl) "اجازه چاپ فایل" else "Allow Printing", color = palette.text, fontSize = 12.5.sp)
                        Switch(checked = allowPrint, onCheckedChange = { allowPrint = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = currentUri
                        showEncryptDialog = false
                        if (uri != null && pwd.isNotBlank()) {
                            busy = true
                            scope.launch {
                                PdfHeavyEngine.encryptPdfAes256(
                                    context = context,
                                    uri = uri,
                                    userPassword = pwd,
                                    allowPrinting = allowPrint,
                                    outputName = "${docName.removeSuffix(".pdf")}_locked"
                                ).onSuccess { file ->
                                    Toast.makeText(context, if (isRtl) "رمزگذاری شد: ${file.name}" else "Encrypted: ${file.name}", Toast.LENGTH_SHORT).show()
                                    sharePdfFile(file)
                                }.onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                                busy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "قفل کردن" else "Encrypt") }
            },
            dismissButton = {
                TextButton(onClick = { showEncryptDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    // --- دیالوگ حذف رمز عبور ---
    if (showDecryptDialog) {
        var pwd by remember { mutableStateOf(docPassword.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showDecryptDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "حذف رمز عبور PDF" else "Decrypt PDF", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text(if (isRtl) "رمز فعلی فایل" else "Current password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = currentUri
                        showDecryptDialog = false
                        if (uri != null && pwd.isNotBlank()) {
                            busy = true
                            scope.launch {
                                PdfHeavyEngine.decryptPdf(context, uri, pwd, "${docName.removeSuffix(".pdf")}_unlocked")
                                    .onSuccess { file ->
                                        Toast.makeText(context, if (isRtl) "رمز حذف شد: ${file.name}" else "Unlocked: ${file.name}", Toast.LENGTH_SHORT).show()
                                        sharePdfFile(file)
                                    }
                                    .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                                busy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "حذف رمز" else "Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showDecryptDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    // --- دیالوگ ساخت PDF از متن ---
    if (showCreateTextPdfDialog) {
        var titleTxt by remember { mutableStateOf("") }
        var bodyTxt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateTextPdfDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "ساخت PDF از متن" else "Create PDF from Text", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = titleTxt,
                        onValueChange = { titleTxt = it },
                        label = { Text(if (isRtl) "عنوان" else "Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bodyTxt,
                        onValueChange = { bodyTxt = it },
                        label = { Text(if (isRtl) "متن سند" else "Body text") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateTextPdfDialog = false
                        busy = true
                        scope.launch {
                            PdfHeavyEngine.createPdfFromText(
                                context = context,
                                title = titleTxt.ifBlank { "Document" },
                                body = bodyTxt,
                                outputName = titleTxt.ifBlank { "New_Document" }
                            ).onSuccess { file ->
                                Toast.makeText(context, if (isRtl) "PDF ساخته شد: ${file.name}" else "Created: ${file.name}", Toast.LENGTH_SHORT).show()
                                sharePdfFile(file)
                            }.onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                            busy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "ساخت و اشتراک" else "Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateTextPdfDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    // --- دیالوگ متن استخراج‌شده ---
    if (showExtractedTextDialog) {
        AlertDialog(
            onDismissRequest = { showExtractedTextDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "متن استخراج‌شده" else "Extracted Text", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(extractedText, color = palette.text, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(extractedText))
                        Toast.makeText(context, if (isRtl) "کپی شد" else "Copied", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PdfAccent)
                ) { Text(if (isRtl) "کپی همه" else "Copy All") }
            },
            dismissButton = {
                TextButton(onClick = { showExtractedTextDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }

    // --- دیالوگ متادیتا ---
    if (showMetadataDialog) {
        val meta = metadata
        AlertDialog(
            onDismissRequest = { showMetadataDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "مشخصات فایل PDF" else "PDF Metadata", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text((if (isRtl) "تعداد صفحات: " else "Pages: ") + "${meta?.pageCount ?: pageCount}", color = palette.text, fontSize = 12.5.sp)
                    Text((if (isRtl) "عنوان: " else "Title: ") + meta?.title.orEmpty().ifBlank { "—" }, color = palette.text, fontSize = 12.5.sp)
                    Text((if (isRtl) "نویسنده: " else "Author: ") + meta?.author.orEmpty().ifBlank { "—" }, color = palette.text, fontSize = 12.5.sp)
                    Text((if (isRtl) "موضوع: " else "Subject: ") + meta?.subject.orEmpty().ifBlank { "—" }, color = palette.text, fontSize = 12.5.sp)
                    Text((if (isRtl) "سازنده: " else "Creator: ") + meta?.creator.orEmpty().ifBlank { "—" }, color = palette.text, fontSize = 12.5.sp)
                    Text(
                        text = (if (isRtl) "رمزنگاری‌شده: " else "Encrypted: ") + if (meta?.isEncrypted == true) (if (isRtl) "بله" else "Yes") else (if (isRtl) "خیر" else "No"),
                        color = if (meta?.isEncrypted == true) PdfAccent else palette.textMuted,
                        fontSize = 12.5.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showMetadataDialog = false }) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
            }
        )
    }
}

@Composable
private fun PdfChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) PdfAccent.copy(alpha = if (palette.isDark) 0.35f else 0.16f) else palette.card,
        modifier = Modifier.border(1.dp, if (active) PdfAccent else palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = if (active) PdfAccent else palette.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}
