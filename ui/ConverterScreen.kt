package com.office.suite.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import kotlinx.coroutines.launch
import java.io.File

private val ConverterAccent = Color(0xFF7C3AED)
private val CloudAccent = Color(0xFF0EA5E9)

private enum class ConverterCategory(val labelFa: String, val labelEn: String) {
    ALL("همه", "All"),
    OFFICE("آفیس", "Office"),
    PDF("PDF و تصویر", "PDF & Image"),
    DATA("داده و متن", "Data & Text")
}

private enum class ConversionActionId {
    WORD_TO_PDF,
    EXCEL_TO_PDF,
    SLIDES_TO_PDF,
    EXCEL_TO_CSV,
    CSV_TO_XLSX,
    IMAGES_TO_PDF,
    PDF_TO_PNG,
    PDF_TO_JPG,
    PDF_TO_TXT,
    TXT_TO_PDF,
    MARKDOWN_TO_PDF,
    MARKDOWN_TO_HTML,
    HTML_TO_PDF
}

private data class ConversionToolItem(
    val id: ConversionActionId,
    val titleFa: String,
    val titleEn: String,
    val descFa: String,
    val descEn: String,
    val badge: String,
    val category: ConverterCategory,
    val color: Color,
    val icon: ImageVector,
    val supportsCloud: Boolean = false
)

private data class ConvertedOutputItem(
    val file: File,
    val mimeType: String,
    val label: String
)

@Composable
fun ConverterScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(ConverterCategory.ALL) }
    var pendingAction by remember { mutableStateOf<ConversionActionId?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }

    // حالت ترکیبی: وقتی روشن باشد، تبدیل‌های آفیس به PDF ابتدا با سرویس ابری (LibreOffice)
    // امتحان می‌شوند و در صورت خطا/آفلاین‌بودن، خودکار به موتور آفلاین سوئیچ می‌کنند.
    var useCloudWhenAvailable by remember { mutableStateOf(true) }
    var showCloudSettingsDialog by remember { mutableStateOf(false) }

    // دیالوگ ورودی متن مستقیم برای Markdown و HTML
    var showMarkdownDialog by remember { mutableStateOf(false) }
    var markdownOutputAsPdf by remember { mutableStateOf(true) }
    var showHtmlDialog by remember { mutableStateOf(false) }

    // تاریخچه خروجی‌های همین نشست
    val recentOutputs = remember { mutableStateListOf<ConvertedOutputItem>() }

    val tools = remember {
        listOf(
            ConversionToolItem(
                id = ConversionActionId.WORD_TO_PDF,
                titleFa = "Word به PDF",
                titleEn = "Word to PDF",
                descFa = "تبدیل فایل‌های DOCX و DOC با حفظ تیتر و جداول",
                descEn = "Convert DOCX/DOC preserving headings & tables",
                badge = "DOCX→PDF",
                category = ConverterCategory.OFFICE,
                color = Color(0xFF185ABD),
                icon = Icons.Default.Description,
                supportsCloud = true
            ),
            ConversionToolItem(
                id = ConversionActionId.EXCEL_TO_PDF,
                titleFa = "Excel به PDF",
                titleEn = "Excel to PDF",
                descFa = "تبدیل تمام شیت‌های XLSX/XLS به PDF افقی",
                descEn = "Convert XLSX/XLS sheets to landscape PDF",
                badge = "XLSX→PDF",
                category = ConverterCategory.OFFICE,
                color = Color(0xFF107C41),
                icon = Icons.Default.TableChart,
                supportsCloud = true
            ),
            ConversionToolItem(
                id = ConversionActionId.SLIDES_TO_PDF,
                titleFa = "PowerPoint به PDF",
                titleEn = "Slides to PDF",
                descFa = "تبدیل اسلایدهای PPTX و PPT به جزوه PDF",
                descEn = "Convert PPTX/PPT slides to PDF handout",
                badge = "PPTX→PDF",
                category = ConverterCategory.OFFICE,
                color = Color(0xFFC43E1C),
                icon = Icons.Default.Slideshow,
                supportsCloud = true
            ),
            ConversionToolItem(
                id = ConversionActionId.IMAGES_TO_PDF,
                titleFa = "تصاویر به PDF",
                titleEn = "Images to PDF",
                descFa = "ترکیب چند تصویر (JPG/PNG) در یک فایل PDF",
                descEn = "Combine multiple images into a single PDF",
                badge = "IMG→PDF",
                category = ConverterCategory.PDF,
                color = Color(0xFF0EA5E9),
                icon = Icons.Default.Collections
            ),
            ConversionToolItem(
                id = ConversionActionId.PDF_TO_PNG,
                titleFa = "PDF به تصاویر PNG",
                titleEn = "PDF to PNG",
                descFa = "رندر باکیفیت صفحات PDF با موتور PDFium",
                descEn = "Render PDF pages as crisp PNGs via PDFium",
                badge = "PDF→PNG",
                category = ConverterCategory.PDF,
                color = Color(0xFFD93829),
                icon = Icons.Default.Image
            ),
            ConversionToolItem(
                id = ConversionActionId.PDF_TO_JPG,
                titleFa = "PDF به تصاویر JPG",
                titleEn = "PDF to JPG",
                descFa = "تبدیل صفحات PDF به تصاویر فشرده JPG",
                descEn = "Export PDF pages as lightweight JPG images",
                badge = "PDF→JPG",
                category = ConverterCategory.PDF,
                color = Color(0xFFEA580C),
                icon = Icons.Default.PhotoLibrary
            ),
            ConversionToolItem(
                id = ConversionActionId.PDF_TO_TXT,
                titleFa = "PDF به متن (TXT)",
                titleEn = "PDF to TXT",
                descFa = "استخراج تمام متن قابل انتخاب از سند PDF",
                descEn = "Extract all embedded text from PDF to TXT",
                badge = "PDF→TXT",
                category = ConverterCategory.PDF,
                color = Color(0xFF64748B),
                icon = Icons.Default.TextSnippet
            ),
            ConversionToolItem(
                id = ConversionActionId.EXCEL_TO_CSV,
                titleFa = "Excel به CSV",
                titleEn = "Excel to CSV",
                descFa = "خروجی CSV استاندارد با UTF-8 BOM برای فارسی",
                descEn = "Export XLSX/XLS sheet as UTF-8 BOM CSV",
                badge = "XLSX→CSV",
                category = ConverterCategory.DATA,
                color = Color(0xFF059669),
                icon = Icons.Default.GridOn
            ),
            ConversionToolItem(
                id = ConversionActionId.CSV_TO_XLSX,
                titleFa = "CSV به Excel",
                titleEn = "CSV to XLSX",
                descFa = "تبدیل فایل CSV به فایل واقعی XLSX اکسل",
                descEn = "Convert CSV into a real XLSX workbook",
                badge = "CSV→XLSX",
                category = ConverterCategory.DATA,
                color = Color(0xFF16A34A),
                icon = Icons.Default.GridView
            ),
            ConversionToolItem(
                id = ConversionActionId.TXT_TO_PDF,
                titleFa = "فایل TXT به PDF",
                titleEn = "TXT to PDF",
                descFa = "تبدیل فایل‌های متنی ساده به سند PDF",
                descEn = "Convert plain text file to PDF document",
                badge = "TXT→PDF",
                category = ConverterCategory.DATA,
                color = Color(0xFF475569),
                icon = Icons.Default.Article
            ),
            ConversionToolItem(
                id = ConversionActionId.MARKDOWN_TO_PDF,
                titleFa = "Markdown به PDF",
                titleEn = "Markdown to PDF",
                descFa = "تبدیل متن Markdown (با جدول) به PDF",
                descEn = "Render Markdown (with GFM tables) to PDF",
                badge = "MD→PDF",
                category = ConverterCategory.DATA,
                color = Color(0xFF7C3AED),
                icon = Icons.Default.Code
            ),
            ConversionToolItem(
                id = ConversionActionId.MARKDOWN_TO_HTML,
                titleFa = "Markdown به HTML",
                titleEn = "Markdown to HTML",
                descFa = "ساخت صفحه وب HTML تمیز از Markdown",
                descEn = "Generate clean RTL/LTR HTML from Markdown",
                badge = "MD→HTML",
                category = ConverterCategory.DATA,
                color = Color(0xFF9333EA),
                icon = Icons.Default.Language
            ),
            ConversionToolItem(
                id = ConversionActionId.HTML_TO_PDF,
                titleFa = "HTML به PDF",
                titleEn = "HTML to PDF",
                descFa = "تبدیل کد HTML/CSS با موتور iText pdfHTML",
                descEn = "Convert HTML/CSS using iText 8 pdfHTML",
                badge = "HTML→PDF",
                category = ConverterCategory.DATA,
                color = Color(0xFF2563EB),
                icon = Icons.Default.Html
            )
        )
    }

    val filteredTools = remember(selectedCategory) {
        if (selectedCategory == ConverterCategory.ALL) tools
        else tools.filter { it.category == selectedCategory }
    }

    fun recordAndShare(file: File, mimeType: String, label: String) {
        recentOutputs.add(0, ConvertedOutputItem(file, mimeType, label))
        if (recentOutputs.size > 15) recentOutputs.removeAt(recentOutputs.lastIndex)
        statusMessage = if (isRtl) "انجام شد ($label): ${file.name}" else "Done ($label): ${file.name}"
        Toast.makeText(context, statusMessage, Toast.LENGTH_SHORT).show()
        ConverterHeavyEngine.shareFile(context, file, mimeType)
    }

    fun resolveDisplayName(uri: Uri, fallback: String): String =
        uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { fallback } ?: fallback

    /**
     * اجرای ترکیبی آفیس به PDF:
     * ۱) اگر حالت ابری روشن باشد، ابتدا با سرویس آنلاین LibreOffice تبدیل می‌شود.
     * ۲) در صورت خطا، قطع اینترنت یا تایم‌اوت، به‌صورت خودکار با موتور آفلاین اجرا می‌شود.
     */
    suspend fun convertOfficeHybrid(
        uri: Uri,
        fileName: String,
        labelBase: String,
        offlineConvert: suspend () -> Result<File>
    ) {
        if (useCloudWhenAvailable) {
            statusMessage = if (isRtl) "در حال رندر ابری (LibreOffice): $fileName..." else "Cloud rendering: $fileName..."
            val cloudResult = CloudRenderEngine.convertOfficeToPdfOnline(context, uri, fileName)
            if (cloudResult.isSuccess) {
                val file = cloudResult.getOrThrow()
                val tag = if (isRtl) "$labelBase • ابری" else "$labelBase • Cloud"
                recordAndShare(file, "application/pdf", tag)
                return
            } else {
                val errShort = cloudResult.exceptionOrNull()?.message?.take(60).orEmpty()
                statusMessage = if (isRtl) {
                    "سرویس ابری در دسترس نیست ($errShort)؛ سوییچ خودکار به موتور آفلاین..."
                } else {
                    "Cloud unavailable; switching to offline engine..."
                }
                Toast.makeText(
                    context,
                    if (isRtl) "عدم دسترسی به سرویس ابری — ادامه با موتور آفلاین" else "Falling back to offline engine",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            statusMessage = if (isRtl) "در حال تبدیل آفلاین: $fileName..." else "Offline converting: $fileName..."
        }

        offlineConvert()
            .onSuccess { file ->
                val tag = if (isRtl) "$labelBase • آفلاین" else "$labelBase • Offline"
                recordAndShare(file, "application/pdf", tag)
            }
            .onFailure {
                statusMessage = "Error: ${it.message}"
                Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
            }
    }

    // انتخاب تک‌فایل برای تبدیلات
    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val action = pendingAction ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult

        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val fileName = resolveDisplayName(uri, "document")
        busy = true
        statusMessage = if (isRtl) "در حال تبدیل $fileName..." else "Converting $fileName..."

        scope.launch {
            when (action) {
                ConversionActionId.WORD_TO_PDF -> {
                    convertOfficeHybrid(uri, fileName, "DOCX→PDF") {
                        ConverterHeavyEngine.wordToPdf(context, uri, fileName, isRtl)
                    }
                }
                ConversionActionId.EXCEL_TO_PDF -> {
                    convertOfficeHybrid(uri, fileName, "XLSX→PDF") {
                        ConverterHeavyEngine.excelToPdf(context, uri, fileName, isRtl)
                    }
                }
                ConversionActionId.SLIDES_TO_PDF -> {
                    convertOfficeHybrid(uri, fileName, "PPTX→PDF") {
                        ConverterHeavyEngine.slidesToPdf(context, uri, fileName, isRtl)
                    }
                }
                ConversionActionId.EXCEL_TO_CSV -> {
                    ConverterHeavyEngine.excelToCsv(context, uri, fileName)
                        .onSuccess { recordAndShare(it, "text/csv", "XLSX→CSV") }
                        .onFailure { statusMessage = "Error: ${it.message}"; Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show() }
                }
                ConversionActionId.CSV_TO_XLSX -> {
                    ConverterHeavyEngine.csvToXlsx(context, uri, fileName)
                        .onSuccess {
                            recordAndShare(
                                it,
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "CSV→XLSX"
                            )
                        }
                        .onFailure { statusMessage = "Error: ${it.message}"; Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show() }
                }
                ConversionActionId.PDF_TO_PNG, ConversionActionId.PDF_TO_JPG -> {
                    val asPng = action == ConversionActionId.PDF_TO_PNG
                    val mime = if (asPng) "image/png" else "image/jpeg"
                    val label = if (asPng) "PDF→PNG" else "PDF→JPG"
                    ConverterHeavyEngine.pdfToImages(
                        context = context,
                        uri = uri,
                        baseName = fileName.substringBeforeLast('.'),
                        asPng = asPng
                    ).onSuccess { files ->
                        files.forEach { f ->
                            recentOutputs.add(0, ConvertedOutputItem(f, mime, label))
                        }
                        while (recentOutputs.size > 15) recentOutputs.removeAt(recentOutputs.lastIndex)
                        statusMessage = if (isRtl) "${files.size} تصویر ساخته شد" else "Exported ${files.size} images"
                        Toast.makeText(context, statusMessage, Toast.LENGTH_SHORT).show()
                        files.firstOrNull()?.let { ConverterHeavyEngine.shareFile(context, it, mime) }
                    }.onFailure {
                        statusMessage = "Error: ${it.message}"
                        Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
                    }
                }
                ConversionActionId.PDF_TO_TXT -> {
                    ConverterHeavyEngine.pdfToTextFile(context, uri, fileName)
                        .onSuccess { recordAndShare(it, "text/plain", "PDF→TXT") }
                        .onFailure { statusMessage = "Error: ${it.message}"; Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show() }
                }
                ConversionActionId.TXT_TO_PDF -> {
                    ConverterHeavyEngine.textUriToPdf(context, uri, fileName)
                        .onSuccess { recordAndShare(it, "application/pdf", "TXT→PDF") }
                        .onFailure { statusMessage = "Error: ${it.message}"; Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show() }
                }
                else -> Unit
            }
            busy = false
        }
    }

    // انتخاب چند تصویر برای Images -> PDF
    val multiImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = true
        statusMessage = if (isRtl) "در حال ساخت PDF از ${uris.size} تصویر..." else "Building PDF from ${uris.size} images..."
        scope.launch {
            ConverterHeavyEngine.imagesToPdf(
                context = context,
                imageUris = uris,
                outputName = "Images_${System.currentTimeMillis() % 10000}"
            ).onSuccess {
                recordAndShare(it, "application/pdf", "IMG→PDF")
            }.onFailure {
                statusMessage = "Error: ${it.message}"
                Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
            }
            busy = false
        }
    }

    fun triggerAction(id: ConversionActionId) {
        pendingAction = id
        when (id) {
            ConversionActionId.IMAGES_TO_PDF -> multiImageLauncher.launch(arrayOf("image/*"))
            ConversionActionId.MARKDOWN_TO_PDF -> {
                markdownOutputAsPdf = true
                showMarkdownDialog = true
            }
            ConversionActionId.MARKDOWN_TO_HTML -> {
                markdownOutputAsPdf = false
                showMarkdownDialog = true
            }
            ConversionActionId.HTML_TO_PDF -> showHtmlDialog = true
            ConversionActionId.PDF_TO_PNG,
            ConversionActionId.PDF_TO_JPG,
            ConversionActionId.PDF_TO_TXT -> singleFileLauncher.launch(arrayOf("application/pdf"))
            ConversionActionId.TXT_TO_PDF -> singleFileLauncher.launch(arrayOf("text/plain"))
            ConversionActionId.CSV_TO_XLSX -> singleFileLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*"))
            else -> singleFileLauncher.launch(arrayOf("*/*"))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // نوار بالای صفحه
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ConverterAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = ConverterAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (isRtl) "مرکز تبدیلات ترکیبی" else "Hybrid File Converter",
                        color = palette.text,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isRtl) "ابری (LibreOffice) + آفلاین (POI • iText 8 • PDFium)"
                        else "Cloud LibreOffice + Offline Fallback",
                        color = palette.textMuted,
                        fontSize = 10.sp
                    )
                }
            }
            IconButton(
                onClick = { showCloudSettingsDialog = true },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Cloud Settings",
                    tint = if (useCloudWhenAvailable) CloudAccent else palette.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // نوار سوییچ ابری / آفلاین
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (useCloudWhenAvailable) CloudAccent.copy(alpha = if (palette.isDark) 0.14f else 0.08f)
                    else palette.card
                )
                .border(1.dp, palette.border)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = if (useCloudWhenAvailable) Icons.Default.CloudDone else Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = if (useCloudWhenAvailable) CloudAccent else palette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (useCloudWhenAvailable) {
                        if (isRtl) "حالت ابری روشن (با پشتیبان خودکار آفلاین)" else "Cloud Mode ON (Auto offline fallback)"
                    } else {
                        if (isRtl) "حالت فقط آفلاین (۱۰۰٪ بدون اینترنت)" else "Offline-Only Mode"
                    },
                    color = if (useCloudWhenAvailable) CloudAccent else palette.textMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Switch(
                checked = useCloudWhenAvailable,
                onCheckedChange = { useCloudWhenAvailable = it },
                colors = SwitchDefaults.colors(checkedTrackColor = CloudAccent)
            )
        }

        if (busy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = if (useCloudWhenAvailable) CloudAccent else ConverterAccent
            )
        }

        // فیلتر دسته‌بندی‌ها
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConverterCategory.entries.forEach { cat ->
                val active = selectedCategory == cat
                Surface(
                    onClick = { selectedCategory = cat },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) ConverterAccent else palette.card,
                    modifier = Modifier.border(
                        1.dp,
                        if (active) ConverterAccent else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                ) {
                    Text(
                        text = if (isRtl) cat.labelFa else cat.labelEn,
                        color = if (active) Color.White else palette.text,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (statusMessage.isNotBlank()) {
            Text(
                text = statusMessage,
                color = ConverterAccent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ConverterAccent.copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        // لیست ابزارهای تبدیل + خروجی‌های اخیر
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredTools, key = { it.id.name }) { tool ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .clickable(enabled = !busy) { triggerAction(tool.id) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tool.color.copy(alpha = if (palette.isDark) 0.24f else 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tool.icon,
                            contentDescription = null,
                            tint = tool.color,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isRtl) tool.titleFa else tool.titleEn,
                                color = palette.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (tool.supportsCloud && useCloudWhenAvailable) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.CloudQueue,
                                    contentDescription = "Hybrid Cloud",
                                    tint = CloudAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isRtl) tool.descFa else tool.descEn,
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = tool.color.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = tool.badge,
                            color = tool.color,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (recentOutputs.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isRtl) "فایل‌های تبدیل‌شده اخیر" else "Recent Converted Files",
                        color = palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                items(recentOutputs) { out ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .clickable { ConverterHeavyEngine.shareFile(context, out.file, out.mimeType) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = out.file.name,
                                color = palette.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${out.label} • ${(out.file.length() / 1024).coerceAtLeast(1)} KB",
                                color = palette.textMuted,
                                fontSize = 10.5.sp
                            )
                        }
                        Icon(
                            Icons.Default.Share,
                            contentDescription = "Share",
                            tint = ConverterAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    // دیالوگ تنظیمات و تست سلامت سرویس رندر ابری
    if (showCloudSettingsDialog) {
        var urlDraft by remember { mutableStateOf(CloudRenderEngine.baseUrl) }
        var pingStatus by remember { mutableStateOf("") }
        var pinging by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCloudSettingsDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = if (isRtl) "تنظیمات سرویس رندر ابری" else "Cloud Render Settings",
                    color = palette.text,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        label = { Text(if (isRtl) "آدرس سرویس Render (Gotenberg)" else "Gotenberg Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        enabled = !pinging && urlDraft.isNotBlank(),
                        onClick = {
                            CloudRenderEngine.baseUrl = urlDraft.trim()
                            pinging = true
                            pingStatus = if (isRtl) "در حال بررسی..." else "Checking..."
                            scope.launch {
                                val ok = CloudRenderEngine.pingHealth()
                                pingStatus = if (ok) {
                                    if (isRtl) "سرویس آنلاین و آماده است ✓" else "Server is online ✓"
                                } else {
                                    if (isRtl) "در دسترس نیست (ممکن است روی پلن رایگان خواب باشد)" else "Unavailable (may be sleeping)"
                                }
                                pinging = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isRtl) "تست اتصال (/health)" else "Test Connection", color = palette.text)
                    }
                    if (pingStatus.isNotBlank()) {
                        Text(pingStatus, color = CloudAccent, fontSize = 11.5.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        CloudRenderEngine.baseUrl = urlDraft.trim()
                        showCloudSettingsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CloudAccent)
                ) { Text(if (isRtl) "ذخیره" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCloudSettingsDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }

    // دیالوگ تبدیل Markdown به PDF یا HTML
    if (showMarkdownDialog) {
        var nameTxt by remember { mutableStateOf("Markdown_Doc") }
        var mdTxt by remember {
            mutableStateOf(
                if (isRtl) "# عنوان سند\n\nاین یک متن نمونه با **فونت ضخیم** است.\n\n| ستون ۱ | ستون ۲ |\n|---|---|\n| مقدار الف | مقدار ب |"
                else "# Document Title\n\nSample text with **bold styling**.\n\n| Col 1 | Col 2 |\n|---|---|\n| Value A | Value B |"
            )
        }
        AlertDialog(
            onDismissRequest = { showMarkdownDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = if (markdownOutputAsPdf) {
                        if (isRtl) "تبدیل Markdown به PDF" else "Markdown to PDF"
                    } else {
                        if (isRtl) "تبدیل Markdown به HTML" else "Markdown to HTML"
                    },
                    color = palette.text,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameTxt,
                        onValueChange = { nameTxt = it },
                        label = { Text(if (isRtl) "نام فایل خروجی" else "Output filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = mdTxt,
                        onValueChange = { mdTxt = it },
                        label = { Text("Markdown") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMarkdownDialog = false
                        busy = true
                        scope.launch {
                            if (markdownOutputAsPdf) {
                                ConverterHeavyEngine.markdownToPdf(context, mdTxt, nameTxt, isRtl)
                                    .onSuccess { recordAndShare(it, "application/pdf", "MD→PDF") }
                                    .onFailure { statusMessage = "Error: ${it.message}"; Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show() }
                            } else {
                                ConverterHeavyEngine.markdownToHtmlFile(context, mdTxt, nameTxt, isRtl)
                                    .onSuccess { recordAndShare(it, "text/html", "MD→HTML") }
                                    .onFailure { statusMessage = "Error: ${it.message}"; Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show() }
                            }
                            busy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConverterAccent)
                ) { Text(if (isRtl) "تبدیل" else "Convert") }
            },
            dismissButton = {
                TextButton(onClick = { showMarkdownDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }

    // دیالوگ تبدیل HTML به PDF
    if (showHtmlDialog) {
        var nameTxt by remember { mutableStateOf("Html_Report") }
        var htmlTxt by remember {
            mutableStateOf(
                "<html dir=\"${if (isRtl) "rtl" else "ltr"}\"><body><h1>${if (isRtl) "گزارش HTML" else "HTML Report"}</h1><p>${if (isRtl) "تبدیل‌شده با موتور iText 8 pdfHTML." else "Converted with iText 8 pdfHTML."}</p></body></html>"
            )
        }
        AlertDialog(
            onDismissRequest = { showHtmlDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = if (isRtl) "تبدیل HTML به PDF" else "HTML to PDF",
                    color = palette.text,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameTxt,
                        onValueChange = { nameTxt = it },
                        label = { Text(if (isRtl) "نام فایل خروجی" else "Output filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = htmlTxt,
                        onValueChange = { htmlTxt = it },
                        label = { Text("HTML / CSS") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showHtmlDialog = false
                        busy = true
                        scope.launch {
                            ConverterHeavyEngine.htmlToPdf(context, htmlTxt, nameTxt)
                                .onSuccess { recordAndShare(it, "application/pdf", "HTML→PDF") }
                                .onFailure { statusMessage = "Error: ${it.message}"; Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show() }
                            busy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConverterAccent)
                ) { Text(if (isRtl) "تبدیل به PDF" else "Convert to PDF") }
            },
            dismissButton = {
                TextButton(onClick = { showHtmlDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }
}
